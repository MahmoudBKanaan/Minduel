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
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

/**
 * Discussion soft timer (KB §14.2): {@code DISCUSSION_SOFT_SECONDS=60}.
 *
 * <p>Rule: <b>allow mutual extension to absolute maximum 180 seconds</b>. Soft deadline applies
 * unless both participants request extension, then effective deadline becomes start+180. Exactly one
 * timeout transition fires when the effective deadline is reached.
 */
@Service
public class DiscussionSoftTimerService {
    private final BattleDeadlineCalculator calculator;
    private final BattleAggregatePort aggregates;
    private final BattleTimerScheduler scheduler;
    private final TimeoutCommandQueue queue;
    private final HandleNextRoundReadyUseCase nextRoundReady;
    private final TimeProvider time;
    private final Map<String, DiscussionLease> leases = new ConcurrentHashMap<>();

    public DiscussionSoftTimerService(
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

    public record DiscussionLease(
            UUID battleId,
            int roundNumber,
            Instant startedAt,
            Instant softDeadline,
            Instant maxDeadline,
            Instant effectiveDeadline,
            Set<UUID> extensionRequests,
            boolean mutualExtensionApplied,
            boolean timedOut,
            int timeoutTransitions) {}

    public record ScheduleResult(
            UUID battleId,
            int roundNumber,
            Instant softDeadline,
            Instant maxDeadline,
            Instant effectiveDeadline,
            String idempotencyKey) {}

    public record TickResult(
            boolean due,
            boolean mutualExtensionApplied,
            Instant effectiveDeadline,
            boolean timedOut,
            int timeoutTransitions,
            BattleState stateAfter,
            String detail) {}

    public ScheduleResult openLease(UUID battleId, int roundNumber, Instant startedAt) {
        Objects.requireNonNull(battleId, "battleId");
        if (roundNumber < 1 || roundNumber > 10) {
            throw new IllegalArgumentException("roundNumber must be 1..10");
        }
        Instant start = startedAt == null ? time.now() : startedAt;
        Instant soft = calculator.discussionSoftDeadline(start);
        Instant max = calculator.discussionMaxDeadline(start);
        var scheduled = scheduler.schedule(new BattleTimerScheduler.ScheduleRequest(
                battleId, BattleTimeoutKind.DISCUSSION, roundNumber, soft));
        leases.put(
                key(battleId, roundNumber),
                new DiscussionLease(
                        battleId,
                        roundNumber,
                        start,
                        soft,
                        max,
                        soft,
                        Set.of(),
                        false,
                        false,
                        0));
        return new ScheduleResult(battleId, roundNumber, soft, max, soft, scheduled.idempotencyKey());
    }

    /**
     * Records an extension request. When both participants have requested, effective deadline moves
     * to absolute maximum (180s from start) and the persisted deadline is rescheduled.
     */
    public Instant requestExtension(UUID battleId, int roundNumber, UUID accountId) {
        Objects.requireNonNull(accountId, "accountId");
        DiscussionLease lease = leases.get(key(battleId, roundNumber));
        if (lease == null) {
            throw new ObjectForbiddenException();
        }
        Set<UUID> requests = new HashSet<>(lease.extensionRequests());
        requests.add(accountId);
        boolean mutual = requests.size() >= 2;
        Instant effective = calculator.discussionEffectiveDeadline(lease.startedAt(), mutual);
        if (mutual && !lease.mutualExtensionApplied()) {
            scheduler.schedule(new BattleTimerScheduler.ScheduleRequest(
                    battleId, BattleTimeoutKind.DISCUSSION, roundNumber, effective));
        }
        DiscussionLease updated = new DiscussionLease(
                lease.battleId(),
                lease.roundNumber(),
                lease.startedAt(),
                lease.softDeadline(),
                lease.maxDeadline(),
                effective,
                Set.copyOf(requests),
                mutual,
                lease.timedOut(),
                lease.timeoutTransitions());
        leases.put(key(battleId, roundNumber), updated);
        return effective;
    }

    public Optional<DiscussionLease> lease(UUID battleId, int roundNumber) {
        return Optional.ofNullable(leases.get(key(battleId, roundNumber)));
    }

    public TickResult tick(UUID battleId, int roundNumber) {
        DiscussionLease lease = leases.get(key(battleId, roundNumber));
        if (lease == null) {
            throw new ObjectForbiddenException();
        }
        Instant effective = lease.effectiveDeadline();
        if (calculator.isBeforeDeadline(effective)) {
            return new TickResult(
                    false,
                    lease.mutualExtensionApplied(),
                    effective,
                    false,
                    lease.timeoutTransitions(),
                    null,
                    lease.mutualExtensionApplied()
                            ? "mutual extension active until max 180s"
                            : "before soft deadline");
        }
        if (lease.timedOut() || lease.timeoutTransitions() >= 1) {
            return new TickResult(
                    true,
                    lease.mutualExtensionApplied(),
                    effective,
                    true,
                    lease.timeoutTransitions(),
                    aggregates.findById(battleId).map(BattleAggregate::state).orElse(null),
                    "already timed out");
        }

        Instant now = time.now();
        String idem = BattleTimerScheduler.idempotencyKey(
                battleId, BattleTimeoutKind.DISCUSSION, roundNumber, effective);
        queue.enqueueIdempotent(new TimeoutCommand(
                UUID.randomUUID(),
                battleId,
                BattleTimeoutKind.DISCUSSION,
                roundNumber,
                idem,
                effective,
                now));

        BattleState stateAfter = null;
        try {
            var result = nextRoundReady.resolveTimeout(
                    battleId, roundNumber, UUID.nameUUIDFromBytes(idem.getBytes()));
            stateAfter = result.battleState();
        } catch (RuntimeException ex) {
            stateAfter = aggregates.findById(battleId).map(BattleAggregate::state).orElse(null);
        }

        DiscussionLease updated = new DiscussionLease(
                lease.battleId(),
                lease.roundNumber(),
                lease.startedAt(),
                lease.softDeadline(),
                lease.maxDeadline(),
                effective,
                lease.extensionRequests(),
                lease.mutualExtensionApplied(),
                true,
                1);
        leases.put(key(battleId, roundNumber), updated);

        return new TickResult(
                true,
                lease.mutualExtensionApplied(),
                effective,
                true,
                1,
                stateAfter,
                lease.mutualExtensionApplied()
                        ? "timeout after mutual extension absolute maximum 180 seconds"
                        : "soft timeout; mutual extension was available up to absolute maximum 180 seconds");
    }

    private static String key(UUID battleId, int roundNumber) {
        return battleId + ":disc:r" + roundNumber;
    }

    public static DiscussionSoftTimerService createForTests(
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
        return new DiscussionSoftTimerService(calc, aggregates, scheduler, queue, next, time);
    }

    public int discussionSoftSeconds() {
        return BattleTimerConfiguration.DISCUSSION_SOFT_SECONDS;
    }

    public int discussionMaxSeconds() {
        return BattleTimerConfiguration.DISCUSSION_MAX_SECONDS;
    }
}
