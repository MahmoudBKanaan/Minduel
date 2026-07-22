package com.minduel.battle.application;

import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleCommand.LeaveBattle;
import com.minduel.battle.domain.BattleCommand.LeaveReason;
import com.minduel.battle.domain.BattleEvent;
import com.minduel.battle.domain.BattleEvent.BattleTerminated;
import com.minduel.battle.domain.BattleEvent.ParticipantLeft;
import com.minduel.battle.domain.BattleState;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

/**
 * Immediate unilateral leave (KB FR-039 / D-024 / BR-040).
 *
 * <p>Does not require opponent consent. Terminates or records forfeit according to reason and
 * current state, and retains report context so a report can be submitted after leave.
 */
@Service
public class LeaveBattleUseCase {
    private final BattleAggregatePort aggregates;
    private final Clock clock;
    /** battleId → retained report context after leave (BR-040). */
    private final Map<UUID, ReportContext> reportContexts = new ConcurrentHashMap<>();

    public LeaveBattleUseCase(BattleAggregatePort aggregates, Clock clock) {
        this.aggregates = Objects.requireNonNull(aggregates, "aggregates");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public record LeaveCommand(
            UUID battleId,
            LeaveReason reason,
            boolean reportIntent,
            String reportReasonCode,
            String reportNotes,
            UUID clientCommandId,
            long expectedSequence) {
        public LeaveCommand {
            Objects.requireNonNull(battleId, "battleId");
            Objects.requireNonNull(reason, "reason");
            Objects.requireNonNull(clientCommandId, "clientCommandId");
            if (expectedSequence < 0) {
                throw new IllegalArgumentException("expectedSequence must be non-negative");
            }
        }
    }

    /**
     * Retained after leave so FR-040 / BR-040 post-leave reporting has battle context without
     * requiring the live session.
     */
    public record ReportContext(
            UUID battleId,
            UUID leaverAccountId,
            LeaveReason leaveReason,
            boolean reportIntent,
            String reportReasonCode,
            String reportNotes,
            Instant leftAt,
            String terminationReason,
            BattleState stateAtLeave,
            int currentRoundAtLeave) {}

    public record LeaveResult(
            UUID battleId,
            UUID leaverAccountId,
            LeaveReason reason,
            boolean reportIntent,
            BattleState state,
            String terminationReason,
            boolean forfeited,
            ReportContext reportContext,
            List<BattleEvent> events) {
        public LeaveResult {
            events = List.copyOf(Objects.requireNonNull(events, "events"));
            Objects.requireNonNull(reportContext, "reportContext");
        }
    }

    public LeaveResult leave(LeaveCommand command, ActorContext actor) {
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

        boolean participant = aggregate.participants().stream()
                .anyMatch(p -> p.accountId().equals(accountId));
        if (!participant) {
            throw new ObjectForbiddenException();
        }

        if (aggregate.state().isTerminal()) {
            // Already terminal — still retain/return report context if present or create one.
            ReportContext existing = reportContexts.get(command.battleId());
            if (existing != null) {
                return new LeaveResult(
                        command.battleId(),
                        accountId,
                        command.reason(),
                        command.reportIntent(),
                        aggregate.state(),
                        aggregate.terminationReason(),
                        isForfeit(command.reason()),
                        existing,
                        List.of());
            }
            throw new StateConflictException();
        }

        BattleState stateAtLeave = aggregate.state();
        int roundAtLeave = aggregate.currentRound();

        try {
            aggregate.leaveBattle(new LeaveBattle(
                    accountId,
                    command.battleId(),
                    command.clientCommandId(),
                    command.expectedSequence(),
                    now,
                    command.reason()));
        } catch (IllegalStateException | IllegalArgumentException ex) {
            throw new StateConflictException();
        }

        aggregates.save(aggregate);
        List<BattleEvent> events = aggregate.pullEvents();
        String termination = aggregate.terminationReason();
        if (termination == null) {
            termination = events.stream()
                    .filter(e -> e instanceof BattleTerminated)
                    .map(e -> ((BattleTerminated) e).reasonCode())
                    .findFirst()
                    .orElse("PARTICIPANT_LEFT");
        }

        ReportContext context = new ReportContext(
                command.battleId(),
                accountId,
                command.reason(),
                command.reportIntent(),
                command.reportReasonCode(),
                command.reportNotes(),
                now,
                termination,
                stateAtLeave,
                roundAtLeave);
        reportContexts.put(command.battleId(), context);

        boolean leftEvent = events.stream().anyMatch(e -> e instanceof ParticipantLeft);
        if (!leftEvent && events.isEmpty()) {
            // idempotent leave
        }

        return new LeaveResult(
                command.battleId(),
                accountId,
                command.reason(),
                command.reportIntent(),
                aggregate.state(),
                termination,
                isForfeit(command.reason()),
                context,
                events);
    }

    public Optional<ReportContext> reportContext(UUID battleId) {
        return Optional.ofNullable(reportContexts.get(battleId));
    }

    private static boolean isForfeit(LeaveReason reason) {
        return reason == LeaveReason.USER_LEFT || reason == LeaveReason.UNRESPONSIVE;
    }
}
