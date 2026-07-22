package com.minduel.battle.application;

import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleCommand.NextRoundReady;
import com.minduel.battle.domain.BattleEvent;
import com.minduel.battle.domain.BattleEvent.RoundCompleted;
import com.minduel.battle.domain.BattleRoundRepository;
import com.minduel.battle.domain.BattleState;
import com.minduel.battle.domain.RoundState;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Advances the battle once both participants are ready, or when readiness timeout policy resolves
 * (KB §14.2 / FR-028 / BR-046).
 *
 * <p><b>Never creates a strike</b> for readiness delay or timeout — only reminders / unresponsive
 * handling apply at the orchestration layer.
 */
@Service
public class HandleNextRoundReadyUseCase {
    public static final Duration READINESS_TIMER = BattleAggregate.DEFAULT_READINESS_TIMER;

    private final BattleAggregatePort aggregates;
    private final BattleRoundRepository rounds;
    private final Clock clock;

    public HandleNextRoundReadyUseCase(
            BattleAggregatePort aggregates, BattleRoundRepository rounds, Clock clock) {
        this.aggregates = Objects.requireNonNull(aggregates, "aggregates");
        this.rounds = Objects.requireNonNull(rounds, "rounds");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public record NextRoundReadyCommand(
            UUID battleId,
            int completedRoundNumber,
            boolean ready,
            UUID clientCommandId,
            long expectedSequence) {
        public NextRoundReadyCommand {
            Objects.requireNonNull(battleId, "battleId");
            if (completedRoundNumber < 1 || completedRoundNumber > 10) {
                throw new IllegalArgumentException("completedRoundNumber must be 1..10");
            }
            Objects.requireNonNull(clientCommandId, "clientCommandId");
            if (expectedSequence < 0) {
                throw new IllegalArgumentException("expectedSequence must be non-negative");
            }
        }
    }

    public record NextRoundReadyResult(
            UUID battleId,
            int completedRoundNumber,
            boolean advanced,
            boolean timeoutResolved,
            boolean strikeCreated,
            int currentRound,
            BattleState battleState,
            RoundState priorRoundStateOrNull,
            Instant readinessDeadline,
            List<BattleEvent> events) {
        public NextRoundReadyResult {
            events = List.copyOf(Objects.requireNonNull(events, "events"));
            // Hard product rule: readiness path never creates a strike (BR-046).
            if (strikeCreated) {
                throw new IllegalArgumentException("readiness must never create a strike");
            }
        }
    }

    public NextRoundReadyResult handle(NextRoundReadyCommand command, ActorContext actor) {
        if (command == null || actor == null || actor.correlationId() == null) {
            throw new IllegalArgumentException("Command and actor context are required");
        }
        if (actor.accountId().isEmpty()) {
            throw new AuthenticationFailureException();
        }
        if (!command.ready()) {
            throw new StateConflictException();
        }
        UUID accountId = actor.accountId().orElseThrow();
        Instant now = clock.instant();

        BattleAggregate aggregate = aggregates
                .findById(command.battleId())
                .orElseThrow(ObjectForbiddenException::new);

        if (aggregate.state() != BattleState.ACTIVE && aggregate.state() != BattleState.RECOVERING) {
            throw new StateConflictException();
        }

        boolean participant = aggregate.participants().stream()
                .anyMatch(p -> p.accountId().equals(accountId));
        if (!participant) {
            throw new ObjectForbiddenException();
        }

        var runtime = aggregate.currentRoundRuntime();
        if (runtime.isEmpty() || runtime.get().roundNumber() != command.completedRoundNumber()) {
            throw new StateConflictException();
        }
        RoundState rs = runtime.get().roundState();
        if (rs != RoundState.READINESS && rs != RoundState.DISCUSSION) {
            throw new StateConflictException();
        }

        Instant readinessDeadline = runtime.get().readinessDeadline();
        try {
            aggregate.nextRoundReady(new NextRoundReady(
                    accountId,
                    command.battleId(),
                    command.clientCommandId(),
                    command.expectedSequence(),
                    now,
                    command.completedRoundNumber()));
        } catch (IllegalStateException | IllegalArgumentException ex) {
            throw new StateConflictException();
        }

        return finish(aggregate, command.completedRoundNumber(), now, false);
    }

    /**
     * Resolves readiness timeout policy (BR-046): advances the round once without creating a
     * strike. Callable by a timer/orchestrator after reminders.
     */
    public NextRoundReadyResult resolveTimeout(
            UUID battleId, int completedRoundNumber, UUID correlationId) {
        if (battleId == null || correlationId == null) {
            throw new IllegalArgumentException("battleId and correlationId required");
        }
        if (completedRoundNumber < 1 || completedRoundNumber > 10) {
            throw new IllegalArgumentException("completedRoundNumber must be 1..10");
        }
        Instant now = clock.instant();
        BattleAggregate aggregate =
                aggregates.findById(battleId).orElseThrow(ObjectForbiddenException::new);
        if (aggregate.state() != BattleState.ACTIVE && aggregate.state() != BattleState.RECOVERING) {
            throw new StateConflictException();
        }
        var runtime = aggregate.currentRoundRuntime();
        if (runtime.isEmpty() || runtime.get().roundNumber() != completedRoundNumber) {
            throw new StateConflictException();
        }
        try {
            aggregate.resolveReadinessTimeout(completedRoundNumber, now, correlationId);
        } catch (IllegalStateException | IllegalArgumentException ex) {
            throw new StateConflictException();
        }
        return finish(aggregate, completedRoundNumber, now, true);
    }

    private NextRoundReadyResult finish(
            BattleAggregate aggregate, int completedRoundNumber, Instant now, boolean timeoutResolved) {
        List<BattleEvent> events = aggregate.pullEvents();
        boolean advanced = events.stream().anyMatch(e -> e instanceof RoundCompleted)
                || aggregate.currentRound() != completedRoundNumber
                || aggregate.state() == BattleState.COMPLETED
                || aggregate.state() == BattleState.FINALISING;

        rounds.findByBattleAndRoundNumber(aggregate.battleId(), completedRoundNumber)
                .ifPresent(round -> rounds.transition(
                        round.id(),
                        round.state(),
                        advanced ? "COMPLETED" : "READY",
                        round.startedAt() == null ? now : round.startedAt(),
                        advanced ? now : null,
                        round.answerDeadline(),
                        round.scoreDeadline(),
                        round.fairnessDeadline(),
                        round.discussionDeadline(),
                        round.readinessDeadline() != null
                                ? round.readinessDeadline()
                                : now.plus(READINESS_TIMER)));

        aggregates.save(aggregate);

        Instant deadline = aggregate.currentRoundRuntime()
                .filter(r -> r.roundNumber() == completedRoundNumber)
                .map(BattleAggregate.RoundRuntime::readinessDeadline)
                .orElse(null);

        return new NextRoundReadyResult(
                aggregate.battleId(),
                completedRoundNumber,
                advanced,
                timeoutResolved,
                false, // never a strike (BR-046)
                aggregate.currentRound(),
                aggregate.state(),
                aggregate.currentRoundRuntime().map(BattleAggregate.RoundRuntime::roundState).orElse(null),
                deadline,
                events);
    }
}
