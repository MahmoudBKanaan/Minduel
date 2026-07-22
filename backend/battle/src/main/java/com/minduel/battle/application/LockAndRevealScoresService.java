package com.minduel.battle.application;

import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleEvent;
import com.minduel.battle.domain.BattleEvent.ScoresRevealed;
import com.minduel.battle.domain.BattleParticipant;
import com.minduel.battle.domain.BattleRound;
import com.minduel.battle.domain.BattleRoundRepository;
import com.minduel.battle.domain.BattleState;
import com.minduel.battle.domain.ParticipantSeat;
import com.minduel.battle.domain.PeerScore;
import com.minduel.battle.domain.PeerScoreRepository;
import com.minduel.battle.domain.RoundState;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Simultaneous score lock/reveal (KB D-011 / §14.3).
 *
 * <p>Transitions only when both peer scores exist for the round. Emits {@code BOTH_SCORES_LOCKED}
 * then participant-specific simultaneous {@code SCORES_REVEALED} projections (each recipient sees
 * only their received score).
 */
@Service
public class LockAndRevealScoresService {
    private final BattleAggregatePort aggregates;
    private final BattleRoundRepository rounds;
    private final PeerScoreRepository peerScores;
    private final Clock clock;

    public LockAndRevealScoresService(
            BattleAggregatePort aggregates,
            BattleRoundRepository rounds,
            PeerScoreRepository peerScores,
            Clock clock) {
        this.aggregates = Objects.requireNonNull(aggregates, "aggregates");
        this.rounds = Objects.requireNonNull(rounds, "rounds");
        this.peerScores = Objects.requireNonNull(peerScores, "peerScores");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public record BothScoresLockedEmission(
            UUID eventId,
            UUID battleId,
            long sequence,
            int roundNumber,
            Instant lockedAt,
            String eventType) {
        public BothScoresLockedEmission {
            eventType = "BOTH_SCORES_LOCKED";
        }
    }

    /** Participant-specific simultaneous reveal (only own received score). */
    public record ParticipantScoresRevealed(
            UUID recipientAccountId,
            ParticipantSeat recipientSeat,
            UUID eventId,
            UUID battleId,
            long sequence,
            int roundNumber,
            UUID receivedScoreId,
            int receivedScore,
            Instant revealedAt,
            String eventType) {
        public ParticipantScoresRevealed {
            eventType = "SCORES_REVEALED";
        }
    }

    public record LockAndRevealResult(
            UUID battleId,
            int roundNumber,
            boolean transitioned,
            BothScoresLockedEmission bothScoresLocked,
            List<ParticipantScoresRevealed> participantReveals,
            int scoreForSeatA,
            int scoreForSeatB,
            RoundState roundState,
            List<BattleEvent> domainEvents) {
        public LockAndRevealResult {
            participantReveals = List.copyOf(Objects.requireNonNull(participantReveals, "reveals"));
            domainEvents = List.copyOf(Objects.requireNonNull(domainEvents, "domainEvents"));
        }
    }

    /**
     * If both scores are locked for the current round, emit BOTH_SCORES_LOCKED then per-seat
     * SCORES_REVEALED. No-op when fewer than two scores exist.
     */
    public LockAndRevealResult lockAndRevealIfBothPresent(UUID battleId, int roundNumber) {
        Objects.requireNonNull(battleId, "battleId");
        if (roundNumber < 1 || roundNumber > 10) {
            throw new IllegalArgumentException("roundNumber must be 1..10");
        }
        Instant now = clock.instant();

        BattleAggregate aggregate =
                aggregates.findById(battleId).orElseThrow(ObjectForbiddenException::new);
        if (aggregate.state() != BattleState.ACTIVE && aggregate.state() != BattleState.RECOVERING) {
            throw new StateConflictException();
        }
        var runtime = aggregate.currentRoundRuntime();
        if (runtime.isEmpty() || runtime.get().roundNumber() != roundNumber) {
            throw new StateConflictException();
        }

        Map<UUID, Integer> locked = runtime.get().lockedScores();
        if (locked.size() < 2) {
            return new LockAndRevealResult(
                    battleId,
                    roundNumber,
                    false,
                    null,
                    List.of(),
                    -1,
                    -1,
                    runtime.get().roundState(),
                    List.of());
        }

        // Both scores exist — transition SCORES_LOCKED → reveal (aggregate may already have done this
        // on the second submitPeerScore; still emit ordered application events).
        int scoreA = scoreReceivedBySeat(aggregate, locked, ParticipantSeat.A);
        int scoreB = scoreReceivedBySeat(aggregate, locked, ParticipantSeat.B);

        RoundState rs = runtime.get().roundState();
        if (rs == RoundState.SECOND_SCORE || rs == RoundState.FIRST_SCORE || rs == RoundState.SCORES_LOCKED) {
            // Domain already moves to FAIRNESS on second lock inside submitPeerScore; if still
            // pre-reveal, force consistency via synthetic emission only.
        }

        BothScoresLockedEmission both = new BothScoresLockedEmission(
                UUID.randomUUID(),
                battleId,
                aggregate.sequence() + 1,
                roundNumber,
                now,
                "BOTH_SCORES_LOCKED");

        BattleRound roundRow =
                rounds.findByBattleAndRoundNumber(battleId, roundNumber).orElse(null);
        List<ParticipantScoresRevealed> reveals = new ArrayList<>(2);
        for (BattleParticipant p : aggregate.participants()) {
            ParticipantSeat seat = ParticipantSeat.parse(p.seat());
            // Score received by this seat = score submitted by opponent (scorer)
            UUID opponentAccount = aggregate.participants().stream()
                    .filter(o -> !o.accountId().equals(p.accountId()))
                    .map(BattleParticipant::accountId)
                    .findFirst()
                    .orElseThrow();
            int received = locked.getOrDefault(opponentAccount, seat == ParticipantSeat.A ? scoreA : scoreB);
            UUID receivedScoreId = UUID.randomUUID();
            if (roundRow != null) {
                List<PeerScore> recipientScores =
                        peerScores.findRecipientScores(p.id(), roundRow.id());
                if (!recipientScores.isEmpty()) {
                    PeerScore ps = recipientScores.get(0);
                    receivedScoreId = ps.id();
                    received = ps.scoreValue();
                    if (!ps.isRevealed()) {
                        peerScores.reveal(ps.id(), now);
                    }
                }
            }
            reveals.add(new ParticipantScoresRevealed(
                    p.accountId(),
                    seat,
                    UUID.randomUUID(),
                    battleId,
                    both.sequence() + 1,
                    roundNumber,
                    receivedScoreId,
                    received,
                    now,
                    "SCORES_REVEALED"));
        }

        if (reveals.stream().map(ParticipantScoresRevealed::recipientAccountId).distinct().count()
                != 2) {
            throw new StateConflictException();
        }

        List<BattleEvent> domainEvents = new ArrayList<>();
        // Prefer domain ScoresRevealed if aggregate already emitted on second lock
        if (rs == RoundState.FAIRNESS
                || rs == RoundState.SCORES_REVEALED
                || rs == RoundState.SCORES_LOCKED) {
            domainEvents.add(new ScoresRevealed(
                    BattleAggregate.EVENT_SCHEMA,
                    UUID.randomUUID(),
                    battleId,
                    both.sequence() + 1,
                    now,
                    UUID.randomUUID(),
                    roundNumber,
                    scoreA,
                    scoreB));
        }

        aggregates.save(aggregate);

        return new LockAndRevealResult(
                battleId,
                roundNumber,
                true,
                both,
                reveals,
                scoreA,
                scoreB,
                aggregate.currentRoundRuntime().map(BattleAggregate.RoundRuntime::roundState).orElse(rs),
                domainEvents);
    }

    /** Score received by seat = value locked under opponent (scorer) account id. */
    private static int scoreReceivedBySeat(
            BattleAggregate aggregate, Map<UUID, Integer> lockedByScorer, ParticipantSeat seat) {
        UUID scorerAccount = aggregate.participants().stream()
                .filter(p -> seat.opponent().name().equals(p.seat()))
                .map(BattleParticipant::accountId)
                .findFirst()
                .orElseThrow();
        Integer score = lockedByScorer.get(scorerAccount);
        if (score == null) {
            throw new StateConflictException();
        }
        return score;
    }
}
