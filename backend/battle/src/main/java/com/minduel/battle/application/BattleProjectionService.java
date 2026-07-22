package com.minduel.battle.application;

import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleParticipant;
import com.minduel.battle.domain.BattleState;
import com.minduel.battle.domain.ParticipantSeat;
import com.minduel.battle.domain.RoundState;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Builds participant-specific battle projections (KB D-017 / §14 / FR privacy).
 *
 * <p>Produces separate Seat A and Seat B views. Live strike totals, opponent private identity
 * fields, and unreceived (concealed) peer scores are never included.
 */
@Service
public class BattleProjectionService {
    /** Fields that must never appear on wire projections. */
    public static final Set<String> OMITTED_SENSITIVE_FIELDS = Set.of(
            "strikeTotal",
            "strikes",
            "liveStrikeTotals",
            "strikeTotals",
            "email",
            "phone",
            "privateIdentity",
            "rawVector",
            "affinityVector",
            "opponentSubmittedScore",
            "concealedPeerScore",
            "unreceivedScore");

    private final BattleAggregatePort aggregates;

    public BattleProjectionService(BattleAggregatePort aggregates) {
        this.aggregates = Objects.requireNonNull(aggregates, "aggregates");
    }

    public enum RevealState {
        NOT_SUBMITTED,
        OWN_SUBMITTED,
        BOTH_LOCKED,
        REVEALED
    }

    public record SelfView(
            UUID accountId,
            ParticipantSeat seat,
            String publicAlias,
            UUID avatarId,
            boolean connected,
            boolean ready,
            boolean submittedCurrentAction) {}

    public record SafeOpponentView(
            UUID accountId,
            ParticipantSeat seat,
            String publicAlias,
            UUID avatarId,
            boolean connected,
            boolean ready) {}

    public record ScoreView(
            RevealState revealState,
            Integer ownSubmittedScore,
            Integer receivedScore) {}

    /**
     * Seat-specific projection. Explicitly omits live strike totals, opponent private fields, and
     * unreceived scores (receivedScore is null until both locked and revealed).
     */
    public record SeatProjection(
            UUID battleId,
            ParticipantSeat recipientSeat,
            BattleState battleState,
            long sequence,
            int currentRound,
            RoundState roundState,
            ParticipantSeat firstSpeakerSeat,
            SelfView self,
            SafeOpponentView opponent,
            ScoreView scores,
            Instant answerDeadline,
            Instant discussionDeadline,
            Instant readinessDeadline,
            Map<String, Object> publicFields) {
        public SeatProjection {
            publicFields = Map.copyOf(Objects.requireNonNull(publicFields, "publicFields"));
            for (String prohibited : OMITTED_SENSITIVE_FIELDS) {
                if (publicFields.containsKey(prohibited)) {
                    throw new IllegalArgumentException("projection must omit " + prohibited);
                }
            }
        }
    }

    public record DualSeatProjections(SeatProjection seatA, SeatProjection seatB) {
        public DualSeatProjections {
            Objects.requireNonNull(seatA, "seatA");
            Objects.requireNonNull(seatB, "seatB");
            if (seatA.recipientSeat() != ParticipantSeat.A || seatB.recipientSeat() != ParticipantSeat.B) {
                throw new IllegalArgumentException("dual projections must be ordered A then B");
            }
        }
    }

    public DualSeatProjections projectBothSeats(UUID battleId) {
        BattleAggregate aggregate =
                aggregates.findById(battleId).orElseThrow(ObjectForbiddenException::new);
        return new DualSeatProjections(
                projectForSeat(aggregate, ParticipantSeat.A),
                projectForSeat(aggregate, ParticipantSeat.B));
    }

    public SeatProjection projectForAccount(UUID battleId, UUID accountId) {
        BattleAggregate aggregate =
                aggregates.findById(battleId).orElseThrow(ObjectForbiddenException::new);
        BattleParticipant self = aggregate.participants().stream()
                .filter(p -> p.accountId().equals(accountId))
                .findFirst()
                .orElseThrow(ObjectForbiddenException::new);
        return projectForSeat(aggregate, ParticipantSeat.parse(self.seat()));
    }

    public SeatProjection projectForSeat(BattleAggregate aggregate, ParticipantSeat seat) {
        Objects.requireNonNull(aggregate, "aggregate");
        Objects.requireNonNull(seat, "seat");

        BattleParticipant selfP = findSeat(aggregate, seat);
        BattleParticipant oppP = findSeat(aggregate, seat.opponent());

        var runtime = aggregate.currentRoundRuntime();
        RoundState roundState = runtime.map(BattleAggregate.RoundRuntime::roundState).orElse(null);
        ParticipantSeat firstSpeaker = runtime
                .map(BattleAggregate.RoundRuntime::firstSpeaker)
                .orElseGet(() -> aggregate.currentRound() >= 1
                        ? ParticipantSeat.firstSpeakerForRound(Math.max(1, aggregate.currentRound()))
                        : null);

        ScoreView scores = buildScoreView(aggregate, selfP.accountId(), oppP.accountId(), roundState);
        boolean ready = runtime
                .map(r -> r.readinessAccounts().contains(selfP.accountId()))
                .orElse(false);
        boolean submitted = scores.ownSubmittedScore() != null
                || scores.revealState() == RevealState.OWN_SUBMITTED
                || scores.revealState() == RevealState.BOTH_LOCKED
                || scores.revealState() == RevealState.REVEALED;

        SelfView self = new SelfView(
                selfP.accountId(),
                seat,
                selfP.publicAliasSnapshot(),
                selfP.avatarSnapshot(),
                selfP.connected(),
                ready,
                submitted);
        SafeOpponentView opponent = new SafeOpponentView(
                oppP.accountId(),
                seat.opponent(),
                oppP.publicAliasSnapshot(),
                oppP.avatarSnapshot(),
                oppP.connected(),
                runtime.map(r -> r.readinessAccounts().contains(oppP.accountId())).orElse(false));

        Map<String, Object> publicFields = new LinkedHashMap<>();
        publicFields.put("battleId", aggregate.battleId().toString());
        publicFields.put("language", aggregate.language());
        publicFields.put("battleState", aggregate.state().name());
        publicFields.put("currentRound", aggregate.currentRound());
        publicFields.put("sequence", aggregate.sequence());
        publicFields.put("recipientSeat", seat.name());
        // Explicitly do NOT put strike totals, private identity, or concealed scores.

        return new SeatProjection(
                aggregate.battleId(),
                seat,
                aggregate.state(),
                aggregate.sequence(),
                aggregate.currentRound(),
                roundState,
                firstSpeaker,
                self,
                opponent,
                scores,
                runtime.map(BattleAggregate.RoundRuntime::answerDeadline).orElse(null),
                runtime.map(BattleAggregate.RoundRuntime::discussionDeadline).orElse(null),
                runtime.map(BattleAggregate.RoundRuntime::readinessDeadline).orElse(null),
                publicFields);
    }

    /**
     * Score projection rules (KB §14.3):
     *
     * <ul>
     *   <li>Own submitted score is visible to self once locked
     *   <li>Received score is omitted until simultaneous reveal
     *   <li>Never includes strike totals
     * </ul>
     */
    private static ScoreView buildScoreView(
            BattleAggregate aggregate, UUID selfAccountId, UUID opponentAccountId, RoundState roundState) {
        Optional<BattleAggregate.RoundRuntime> runtime = aggregate.currentRoundRuntime();
        if (runtime.isEmpty() || roundState == null) {
            return new ScoreView(RevealState.NOT_SUBMITTED, null, null);
        }
        Map<UUID, Integer> locked = runtime.get().lockedScores();
        Integer ownSubmitted = locked.get(selfAccountId);
        boolean selfLocked = ownSubmitted != null;
        boolean bothLocked = locked.size() >= 2
                || roundState == RoundState.SCORES_LOCKED
                || roundState == RoundState.SCORES_REVEALED
                || roundState == RoundState.FAIRNESS
                || roundState == RoundState.DISCUSSION
                || roundState == RoundState.READINESS
                || roundState == RoundState.COMPLETED;

        if (roundState == RoundState.SCORES_REVEALED
                || roundState == RoundState.FAIRNESS
                || roundState == RoundState.DISCUSSION
                || roundState == RoundState.READINESS
                || roundState == RoundState.COMPLETED) {
            // Score received by self is the score the opponent submitted for self.
            Integer received = locked.get(opponentAccountId);
            return new ScoreView(RevealState.REVEALED, ownSubmitted, received);
        }
        if (bothLocked) {
            // Both locked but not yet revealed to clients — still omit received.
            return new ScoreView(RevealState.BOTH_LOCKED, ownSubmitted, null);
        }
        if (selfLocked) {
            return new ScoreView(RevealState.OWN_SUBMITTED, ownSubmitted, null);
        }
        return new ScoreView(RevealState.NOT_SUBMITTED, null, null);
    }

    private static BattleParticipant findSeat(BattleAggregate aggregate, ParticipantSeat seat) {
        return aggregate.participants().stream()
                .filter(p -> seat.name().equals(p.seat()))
                .findFirst()
                .orElseThrow(() -> new StateConflictException());
    }

    /** Test helper: assert a map has none of the prohibited sensitive keys. */
    public static void assertNoSensitiveFields(Map<String, Object> fields) {
        for (String key : OMITTED_SENSITIVE_FIELDS) {
            if (fields.containsKey(key)) {
                throw new AssertionError("sensitive field leaked: " + key);
            }
        }
    }
}
