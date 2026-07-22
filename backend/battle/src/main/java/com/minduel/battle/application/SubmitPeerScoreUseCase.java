package com.minduel.battle.application;

import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.application.port.BattleCommandIdempotencyPort;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleCommand.SubmitPeerScore;
import com.minduel.battle.domain.BattleEvent;
import com.minduel.battle.domain.BattleEvent.PeerScoreLocked;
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
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Submits and locks a peer score (KB §14.3 / BR-017 / D-011).
 *
 * <p>Validates membership, designated listener, current round/state, opponent answer, integer range
 * 0..10, uniqueness, and command idempotency before locking.
 */
@Service
public class SubmitPeerScoreUseCase {
    private final BattleAggregatePort aggregates;
    private final BattleRoundRepository rounds;
    private final PeerScoreRepository peerScores;
    private final BattleCommandIdempotencyPort idempotency;
    private final Clock clock;

    public SubmitPeerScoreUseCase(
            BattleAggregatePort aggregates,
            BattleRoundRepository rounds,
            PeerScoreRepository peerScores,
            BattleCommandIdempotencyPort idempotency,
            Clock clock) {
        this.aggregates = Objects.requireNonNull(aggregates, "aggregates");
        this.rounds = Objects.requireNonNull(rounds, "rounds");
        this.peerScores = Objects.requireNonNull(peerScores, "peerScores");
        this.idempotency = Objects.requireNonNull(idempotency, "idempotency");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public record SubmitPeerScoreCommand(
            UUID battleId,
            int roundNumber,
            UUID scoredAccountId,
            int score,
            UUID answerTurnId,
            UUID clientCommandId,
            long expectedSequence) {
        public SubmitPeerScoreCommand {
            Objects.requireNonNull(battleId, "battleId");
            if (roundNumber < 1 || roundNumber > 10) {
                throw new IllegalArgumentException("roundNumber must be 1..10");
            }
            Objects.requireNonNull(scoredAccountId, "scoredAccountId");
            if (score < PeerScore.MIN_SCORE || score > PeerScore.MAX_SCORE) {
                throw new IllegalArgumentException("score must be 0..10");
            }
            Objects.requireNonNull(answerTurnId, "answerTurnId");
            Objects.requireNonNull(clientCommandId, "clientCommandId");
            if (expectedSequence < 0) {
                throw new IllegalArgumentException("expectedSequence must be non-negative");
            }
        }
    }

    public record SubmitPeerScoreResult(
            UUID battleId,
            int roundNumber,
            UUID peerScoreId,
            UUID scorerAccountId,
            UUID recipientAccountId,
            int score,
            boolean bothScoresLocked,
            boolean duplicate,
            RoundState roundState,
            List<BattleEvent> events) {
        public SubmitPeerScoreResult {
            events = List.copyOf(Objects.requireNonNull(events, "events"));
        }
    }

    public SubmitPeerScoreResult submit(SubmitPeerScoreCommand command, ActorContext actor) {
        if (command == null || actor == null || actor.correlationId() == null) {
            throw new IllegalArgumentException("Command and actor context are required");
        }
        if (actor.accountId().isEmpty()) {
            throw new AuthenticationFailureException();
        }
        UUID scorerAccountId = actor.accountId().orElseThrow();
        Instant now = clock.instant();

        Optional<String> prior = idempotency.findResult(scorerAccountId, command.clientCommandId());
        if (prior.isPresent()) {
            return new SubmitPeerScoreResult(
                    command.battleId(),
                    command.roundNumber(),
                    UUID.fromString(prior.get()),
                    scorerAccountId,
                    command.scoredAccountId(),
                    command.score(),
                    false,
                    true,
                    RoundState.FIRST_SCORE,
                    List.of());
        }

        BattleAggregate aggregate = aggregates.findById(command.battleId()).orElseThrow(ObjectForbiddenException::new);

        if (aggregate.state() != BattleState.ACTIVE && aggregate.state() != BattleState.RECOVERING) {
            throw new StateConflictException();
        }

        BattleParticipant scorer = aggregate.participants().stream()
                .filter(p -> p.accountId().equals(scorerAccountId))
                .findFirst()
                .orElseThrow(ObjectForbiddenException::new);

        boolean scoredIsParticipant =
                aggregate.participants().stream().anyMatch(p -> p.accountId().equals(command.scoredAccountId()));
        if (!scoredIsParticipant) {
            throw new ObjectForbiddenException();
        }
        if (scorerAccountId.equals(command.scoredAccountId())) {
            throw new StateConflictException();
        }

        var runtime = aggregate.currentRoundRuntime();
        if (runtime.isEmpty() || runtime.get().roundNumber() != command.roundNumber()) {
            throw new StateConflictException();
        }
        RoundState rs = runtime.get().roundState();
        boolean firstScore = rs == RoundState.FIRST_SCORE;
        boolean secondScore = rs == RoundState.SECOND_SCORE;
        if (!firstScore && !secondScore) {
            throw new StateConflictException();
        }

        ParticipantSeat scorerSeat = ParticipantSeat.parse(scorer.seat());
        // After first answer: first speaker is scored by second seat (listener).
        // After second answer: second speaker is scored by first seat.
        ParticipantSeat legalListener = firstScore
                ? ParticipantSeat.secondSpeakerForRound(command.roundNumber())
                : ParticipantSeat.firstSpeakerForRound(command.roundNumber());
        if (scorerSeat != legalListener) {
            throw new StateConflictException();
        }

        UUID expectedRecipient = aggregate.participants().stream()
                .filter(p -> legalListener.opponent().name().equals(p.seat()))
                .map(BattleParticipant::accountId)
                .findFirst()
                .orElseThrow(StateConflictException::new);
        if (!expectedRecipient.equals(command.scoredAccountId())) {
            throw new StateConflictException();
        }

        BattleRound roundRow = rounds.findByBattleAndRoundNumber(command.battleId(), command.roundNumber())
                .orElse(null);

        // Uniqueness: one score per scorer per round (repository + aggregate)
        if (roundRow != null) {
            Optional<PeerScore> existing =
                    peerScores.findByRoundAndScorer(command.battleId(), roundRow.id(), scorer.id());
            if (existing.isPresent()) {
                throw new StateConflictException();
            }
        }

        try {
            aggregate.submitPeerScore(new SubmitPeerScore(
                    scorerAccountId,
                    command.battleId(),
                    command.clientCommandId(),
                    command.expectedSequence(),
                    now,
                    command.roundNumber(),
                    command.scoredAccountId(),
                    command.score()));
        } catch (IllegalStateException | IllegalArgumentException ex) {
            throw new StateConflictException();
        }

        UUID peerScoreId = UUID.randomUUID();
        if (roundRow != null) {
            PeerScore locked = PeerScore.lock(
                    peerScoreId,
                    command.battleId(),
                    roundRow.id(),
                    command.answerTurnId(),
                    scorer.id(),
                    aggregate.participants().stream()
                            .filter(p -> p.accountId().equals(command.scoredAccountId()))
                            .map(BattleParticipant::id)
                            .findFirst()
                            .orElse(command.scoredAccountId()),
                    command.score(),
                    command.clientCommandId(),
                    now);
            peerScores.submit(locked);
        }

        aggregates.save(aggregate);
        List<BattleEvent> events = aggregate.pullEvents();
        boolean bothLocked = events.stream().anyMatch(e -> e instanceof BattleEvent.ScoresRevealed)
                || aggregate
                        .currentRoundRuntime()
                        .map(r -> r.lockedScores().size() >= 2
                                || r.roundState() == RoundState.FAIRNESS
                                || r.roundState() == RoundState.SCORES_REVEALED
                                || r.roundState() == RoundState.SCORES_LOCKED)
                        .orElse(false);

        boolean lockedEvent = events.stream().anyMatch(e -> e instanceof PeerScoreLocked);
        if (!lockedEvent && events.isEmpty()) {
            // idempotent aggregate path
        }

        idempotency.putResult(scorerAccountId, command.clientCommandId(), peerScoreId.toString());

        return new SubmitPeerScoreResult(
                command.battleId(),
                command.roundNumber(),
                peerScoreId,
                scorerAccountId,
                command.scoredAccountId(),
                command.score(),
                bothLocked,
                false,
                aggregate
                        .currentRoundRuntime()
                        .map(BattleAggregate.RoundRuntime::roundState)
                        .orElse(rs),
                events);
    }
}
