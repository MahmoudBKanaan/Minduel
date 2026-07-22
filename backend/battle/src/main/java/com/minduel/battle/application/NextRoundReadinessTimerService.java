package com.minduel.battle.application;

import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.application.port.BattleDeadlineStore;
import com.minduel.battle.application.port.TimeoutCommandQueue;
import com.minduel.battle.application.port.TimeoutCommandQueue.TimeoutCommand;
import com.minduel.battle.config.BattleTimerConfiguration;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleState;
import com.minduel.common.time.TimeProvider;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

/**
 * Next-round readiness timer (KB §14.2 / BR-046): {@code NEXT_ROUND_READINESS_SECONDS=60}.
 *
 * <p>Rule: <b>remind then unresponsive handling; no strike</b>. Exactly one hard-timeout transition
 * advances the round without creating a strike.
 */
@Service
public class NextRoundReadinessTimerService {
    private final BattleDeadlineCalculator calculator;
    private final BattleAggregatePort aggregates;
    private final BattleTimerScheduler scheduler;
    private final TimeoutCommandQueue queue;
    private final HandleNextRoundReadyUseCase nextRoundReady;
    private final TimeProvider time;
    private final Map<String, ReadinessLease> leases = new ConcurrentHashMap<>();

    public NextRoundReadinessTimerService(
            BattleDeadlineCalculator calculator,
            BattleAggregatePort aggregates,
            BattleTimerScheduler scheduler,
            TimeoutCommandQueue queue,
            HandleNextRoundReadyUseCase nextRoundReady,
            TimeProvider time) {
        this.calculator = Objects.requireNonNull(calculator, "calculator");
        this.aggregates = Objects.requireNonNull(aggregates, "aggregates");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        this.queue = Objects.requireNonNull(queue, "queue");
        this.nextRoundReady = Objects.requireNonNull(nextRoundReady, "nextRoundReady");
        this.time = Objects.requireNonNull(time, "time");
    }

    public record ReadinessLease(
            UUID battleId,
            int completedRoundNumber,
            Instant startedAt,
            Instant reminderAt,
            Instant deadline,
            boolean bothReady,
            boolean reminded,
            boolean unresponsiveApplied,
            boolean strikeCreated,
            int timeoutTransitions) {}

    public record ScheduleResult(
            UUID battleId,
            int completedRoundNumber,
            Instant reminderAt,
            Instant deadline,
            String idempotencyKey) {}

    public record TickResult(
            boolean reminderDue,
            boolean hardDue,
            boolean reminded,
            boolean remindedThisTick,
            boolean unresponsiveApplied,
            boolean strikeCreated,
            int timeoutTransitions,
            BattleState stateAfter,
            String detail) {}

    public ScheduleResult openLease(UUID battleId, int completedRoundNumber, Instant startedAt) {
        Objects.requireNonNull(battleId, "battleId");
        if (completedRoundNumber < 1 || completedRoundNumber > 10) {
            throw new IllegalArgumentException("completedRoundNumber must be 1..10");
        }
        Instant start = startedAt == null ? time.now() : startedAt;
        Instant reminderAt = calculator.nextRoundReadinessReminderAt(start);
        Instant deadline = calculator.nextRoundReadinessDeadline(start);
        var scheduled = scheduler.schedule(new BattleTimerScheduler.ScheduleRequest(
                battleId, BattleTimeoutKind.READINESS, completedRoundNumber, deadline));
        leases.put(
                key(battleId, completedRoundNumber),
                new ReadinessLease(
                        battleId,
                        completedRoundNumber,
                        start,
                        reminderAt,
                        deadline,
                        false,
                        false,
                        false,
                        false,
                        0));
        return new ScheduleResult(
                battleId, completedRoundNumber, reminderAt, deadline, scheduled.idempotencyKey());
    }

    public void markBothReady(UUID battleId, int completedRoundNumber) {
        leases.computeIfPresent(key(battleId, completedRoundNumber), (k, lease) -> new ReadinessLease(
                lease.battleId(),
                lease.completedRoundNumber(),
                lease.startedAt(),
                lease.reminderAt(),
                lease.deadline(),
                true,
                lease.reminded(),
                lease.unresponsiveApplied(),
                false,
                lease.timeoutTransitions()));
    }

    public Optional<ReadinessLease> lease(UUID battleId, int completedRoundNumber) {
        return Optional.ofNullable(leases.get(key(battleId, completedRoundNumber)));
    }

    public TickResult tick(UUID battleId, int completedRoundNumber) {
        ReadinessLease lease = leases.get(key(battleId, completedRoundNumber));
        if (lease == null) {
            throw new ObjectForbiddenException();
        }
        if (lease.bothReady()) {
            return new TickResult(
                    calculator.isDue(lease.reminderAt()),
                    calculator.isDue(lease.deadline()),
                    lease.reminded(),
                    false,
                    false,
                    false,
                    lease.timeoutTransitions(),
                    null,
                    "both ready — no unresponsive");
        }

        boolean reminderDue = calculator.isDue(lease.reminderAt());
        boolean hardDue = calculator.isDue(lease.deadline());
        boolean remindedThisTick = false;

        if (reminderDue && !hardDue && !lease.reminded()) {
            lease = withReminded(lease);
            leases.put(key(battleId, completedRoundNumber), lease);
            remindedThisTick = true;
            return new TickResult(
                    true, false, true, true, false, false, 0, null, "remind then unresponsive handling");
        }

        if (!hardDue) {
            return new TickResult(
                    reminderDue,
                    false,
                    lease.reminded(),
                    false,
                    false,
                    false,
                    lease.timeoutTransitions(),
                    null,
                    reminderDue ? "in reminder window" : "before reminder");
        }

        if (lease.unresponsiveApplied() || lease.timeoutTransitions() >= 1) {
            return new TickResult(
                    true,
                    true,
                    lease.reminded(),
                    false,
                    true,
                    false,
                    lease.timeoutTransitions(),
                    aggregates.findById(battleId).map(BattleAggregate::state).orElse(null),
                    "already unresponsive; no strike");
        }

        if (!lease.reminded()) {
            lease = withReminded(lease);
        }

        Instant now = time.now();
        String idem = BattleTimerScheduler.idempotencyKey(
                battleId, BattleTimeoutKind.READINESS, completedRoundNumber, lease.deadline());
        queue.enqueueIdempotent(new TimeoutCommand(
                UUID.randomUUID(),
                battleId,
                BattleTimeoutKind.READINESS,
                completedRoundNumber,
                idem,
                lease.deadline(),
                now));

        BattleState stateAfter = null;
        try {
            var advanced = nextRoundReady.resolveTimeout(
                    battleId, completedRoundNumber, UUID.nameUUIDFromBytes(idem.getBytes()));
            stateAfter = advanced.battleState();
            // resolveTimeout never creates a strike (BR-046)
        } catch (RuntimeException ex) {
            stateAfter = aggregates.findById(battleId).map(BattleAggregate::state).orElse(null);
        }

        ReadinessLease updated = new ReadinessLease(
                lease.battleId(),
                lease.completedRoundNumber(),
                lease.startedAt(),
                lease.reminderAt(),
                lease.deadline(),
                false,
                true,
                true,
                false,
                1);
        leases.put(key(battleId, completedRoundNumber), updated);

        return new TickResult(
                true,
                true,
                true,
                remindedThisTick,
                true,
                false,
                1,
                stateAfter,
                "unresponsive handling; no strike");
    }

    private static ReadinessLease withReminded(ReadinessLease lease) {
        return new ReadinessLease(
                lease.battleId(),
                lease.completedRoundNumber(),
                lease.startedAt(),
                lease.reminderAt(),
                lease.deadline(),
                lease.bothReady(),
                true,
                lease.unresponsiveApplied(),
                false,
                lease.timeoutTransitions());
    }

    private static String key(UUID battleId, int completedRoundNumber) {
        return battleId + ":ready:r" + completedRoundNumber;
    }

    public static NextRoundReadinessTimerService createForTests(
            TimeProvider time,
            BattleAggregatePort aggregates,
            BattleDeadlineStore deadlines,
            TimeoutCommandQueue queue) {
        BattleDeadlineCalculator calc = BattleDeadlineCalculator.kbDefaults(time);
        Clock clock = AnswerTurnTimerService.timeProviderClock(time);
        BattleTimerScheduler scheduler = new BattleTimerScheduler(deadlines, queue, clock);
        HandleNextRoundReadyUseCase next = new HandleNextRoundReadyUseCase(
                aggregates,
                new com.minduel.battle.domain.BattleRoundRepository() {
                    @Override
                    public com.minduel.battle.domain.BattleRound create(
                            com.minduel.battle.domain.BattleRound round) {
                        return round;
                    }

                    @Override
                    public Optional<com.minduel.battle.domain.BattleRound> findByBattleAndRoundNumber(
                            UUID battleId, int roundNumber) {
                        return Optional.empty();
                    }

                    @Override
                    public java.util.List<com.minduel.battle.domain.BattleRound> findBattleRounds(
                            UUID battleId) {
                        return java.util.List.of();
                    }

                    @Override
                    public boolean transition(
                            UUID roundId,
                            String expectedState,
                            String nextState,
                            Instant startedAt,
                            Instant completedAt,
                            Instant answerDeadline,
                            Instant scoreDeadline,
                            Instant fairnessDeadline,
                            Instant discussionDeadline,
                            Instant readinessDeadline) {
                        return false;
                    }
                },
                clock);
        return new NextRoundReadinessTimerService(calc, aggregates, scheduler, queue, next, time);
    }

    public int nextRoundReadinessSeconds() {
        return BattleTimerConfiguration.NEXT_ROUND_READINESS_SECONDS;
    }
}
