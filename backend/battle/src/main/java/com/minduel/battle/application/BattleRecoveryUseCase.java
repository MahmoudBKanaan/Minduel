package com.minduel.battle.application;

import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleParticipant;
import com.minduel.battle.domain.BattleState;
import com.minduel.battle.domain.BattleStateEvent;
import com.minduel.battle.domain.BattleStateEventRepository;
import com.minduel.battle.config.BattleTimerConfiguration;
import com.minduel.battle.domain.ParticipantSeat;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Connection recovery (KB S-19 / §14.2 disconnect grace): returns a participant-specific snapshot
 * and durable replay of events after the last acknowledged sequence.
 */
@Service
public class BattleRecoveryUseCase {
    public static final Duration DISCONNECT_GRACE =
            Duration.ofSeconds(BattleTimerConfiguration.DISCONNECT_GRACE_SECONDS);

    private final BattleAggregatePort aggregates;
    private final BattleStateEventRepository events;
    private final Clock clock;

    public BattleRecoveryUseCase(
            BattleAggregatePort aggregates, BattleStateEventRepository events, Clock clock) {
        this.aggregates = Objects.requireNonNull(aggregates, "aggregates");
        this.events = Objects.requireNonNull(events, "events");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public record RecoveryCommand(
            UUID battleId, long lastAcknowledgedSequence, boolean enterRecoveryIfDisconnected) {
        public RecoveryCommand {
            Objects.requireNonNull(battleId, "battleId");
            if (lastAcknowledgedSequence < -1) {
                throw new IllegalArgumentException("lastAcknowledgedSequence must be >= -1");
            }
        }
    }

    public record ParticipantView(
            UUID accountId,
            ParticipantSeat seat,
            String publicAlias,
            UUID avatarId,
            boolean connected) {}

    public record RecoverySnapshot(
            UUID battleId,
            BattleState state,
            long sequence,
            int currentRound,
            String language,
            UUID competitionVersionId,
            ParticipantView self,
            ParticipantView opponent,
            Instant disconnectGraceDeadline) {}

    public record ReplayEvent(
            long sequence, String eventType, String payloadJson, Instant occurredAt, UUID correlationId) {}

    public record RecoveryResult(
            RecoverySnapshot snapshot,
            List<ReplayEvent> replayEvents,
            long lastAcknowledgedSequence,
            long authoritativeSequence,
            boolean recoveryEntered) {
        public RecoveryResult {
            Objects.requireNonNull(snapshot, "snapshot");
            replayEvents = List.copyOf(Objects.requireNonNull(replayEvents, "replayEvents"));
        }
    }

    public RecoveryResult recover(RecoveryCommand command, ActorContext actor) {
        if (command == null || actor == null || actor.correlationId() == null) {
            throw new IllegalArgumentException("Command and actor context are required");
        }
        if (actor.accountId().isEmpty()) {
            throw new AuthenticationFailureException();
        }
        UUID accountId = actor.accountId().orElseThrow();
        Instant now = clock.instant();

        BattleAggregate aggregate = aggregates
                .findById(command.battleId())
                .orElseThrow(ObjectForbiddenException::new);

        BattleParticipant self = aggregate.participants().stream()
                .filter(p -> p.accountId().equals(accountId))
                .findFirst()
                .orElseThrow(ObjectForbiddenException::new);
        BattleParticipant opponent = aggregate.participants().stream()
                .filter(p -> !p.accountId().equals(accountId))
                .findFirst()
                .orElseThrow(StateConflictException::new);

        boolean recoveryEntered = false;
        if (command.enterRecoveryIfDisconnected()
                && !aggregate.state().isTerminal()
                && aggregate.state() != BattleState.RECOVERING) {
            try {
                aggregate.enterRecovery(now, actor.correlationId());
                aggregates.save(aggregate);
                recoveryEntered = true;
            } catch (IllegalStateException ex) {
                throw new StateConflictException();
            }
        }

        long after = command.lastAcknowledgedSequence();
        List<BattleStateEvent> durable = events.replayAfter(command.battleId(), after);
        // Filter any gaps / non-monotonic rows defensively
        List<ReplayEvent> replay = durable.stream()
                .filter(e -> e.sequence() > after)
                .map(e -> new ReplayEvent(
                        e.sequence(),
                        e.eventType(),
                        e.payloadJson(),
                        e.occurredAt(),
                        e.correlationId()))
                .toList();

        Instant graceDeadline = now.plus(DISCONNECT_GRACE);
        RecoverySnapshot snapshot = new RecoverySnapshot(
                aggregate.battleId(),
                aggregate.state(),
                aggregate.sequence(),
                aggregate.currentRound(),
                aggregate.language(),
                aggregate.competitionVersionId(),
                toView(self),
                toView(opponent),
                graceDeadline);

        return new RecoveryResult(
                snapshot, replay, after, aggregate.sequence(), recoveryEntered);
    }

    private static ParticipantView toView(BattleParticipant p) {
        return new ParticipantView(
                p.accountId(),
                ParticipantSeat.parse(p.seat()),
                p.publicAliasSnapshot(),
                p.avatarSnapshot(),
                p.connected());
    }

    /** Lookup retained for callers that only need replay without recovery transition. */
    public Optional<List<ReplayEvent>> peekReplay(UUID battleId, long afterSequence) {
        if (battleId == null || afterSequence < -1) {
            return Optional.empty();
        }
        return Optional.of(events.replayAfter(battleId, afterSequence).stream()
                .map(e -> new ReplayEvent(
                        e.sequence(),
                        e.eventType(),
                        e.payloadJson(),
                        e.occurredAt(),
                        e.correlationId()))
                .toList());
    }
}
