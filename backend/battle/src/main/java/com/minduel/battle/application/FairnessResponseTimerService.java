package com.minduel.battle.application;

import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.application.port.BattleDeadlineStore;
import com.minduel.battle.application.port.TimeoutCommandQueue;
import com.minduel.battle.application.port.TimeoutCommandQueue.TimeoutCommand;
import com.minduel.battle.config.BattleTimerConfiguration;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleCommand.FairnessVerdict;
import com.minduel.battle.domain.BattleCommand.SubmitFairnessResponse;
import com.minduel.battle.domain.BattleState;
import com.minduel.battle.domain.RoundState;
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
 * Fairness response timer (KB §14.2 / BR-021): {@code FAIRNESS_RESPONSE_SECONDS=20}.
 *
 * <p>Rule: <b>record NO_RESPONSE and no strike</b>. Exactly one timeout transition per
 * participant/round lease.
 */
@Service
public class FairnessResponseTimerService {
    private final BattleDeadlineCalculator calculator;
    private final BattleAggregatePort aggregates;
    private final BattleTimerScheduler scheduler;
    private final TimeoutCommandQueue queue;
    private final TimeProvider time;
    private final Map<String, FairnessLease> leases = new ConcurrentHashMap<>();

    public FairnessResponseTimerService(
            BattleDeadlineCalculator calculator,
            BattleAggregatePort aggregates,
            BattleTimerScheduler scheduler,
            TimeoutCommandQueue queue,
            TimeProvider time) {
        this.calculator = Objects.requireNonNull(calculator, "calculator");
        this.aggregates = Objects.requireNonNull(aggregates, "aggregates");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        this.queue = Objects.requireNonNull(queue, "queue");
        this.time = Objects.requireNonNull(time, "time");
    }

    public record FairnessLease(
            UUID battleId,
            int roundNumber,
            UUID accountId,
            Instant startedAt,
            Instant deadline,
            boolean responded,
            boolean timedOut,
            FairnessVerdict recordedVerdict,
            boolean strikeCreated,
            int timeoutTransitions) {}

    public record ScheduleResult(UUID battleId, int roundNumber, Instant deadline, String idempotencyKey) {}

    public record TickResult(
            boolean due,
            boolean timedOut,
            FairnessVerdict recordedVerdict,
            boolean strikeCreated,
            int timeoutTransitions,
            BattleState stateAfter,
            String detail) {}

    public ScheduleResult openLease(
            UUID battleId, int roundNumber, UUID accountId, Instant startedAt) {
        Objects.requireNonNull(battleId, "battleId");
        Objects.requireNonNull(accountId, "accountId");
        if (roundNumber < 1 || roundNumber > 10) {
            throw new IllegalArgumentException("roundNumber must be 1..10");
        }
        Instant start = startedAt == null ? time.now() : startedAt;
        Instant deadline = calculator.fairnessResponseDeadline(start);
        var scheduled = scheduler.schedule(new BattleTimerScheduler.ScheduleRequest(
                battleId, BattleTimeoutKind.FAIRNESS, roundNumber, deadline));
        leases.put(
                key(battleId, roundNumber, accountId),
                new FairnessLease(
                        battleId,
                        roundNumber,
                        accountId,
                        start,
                        deadline,
                        false,
                        false,
                        null,
                        false,
                        0));
        return new ScheduleResult(battleId, roundNumber, deadline, scheduled.idempotencyKey());
    }

    public void markResponded(UUID battleId, int roundNumber, UUID accountId, FairnessVerdict verdict) {
        leases.computeIfPresent(key(battleId, roundNumber, accountId), (k, lease) -> new FairnessLease(
                lease.battleId(),
                lease.roundNumber(),
                lease.accountId(),
                lease.startedAt(),
                lease.deadline(),
                true,
                lease.timedOut(),
                verdict,
                false,
                lease.timeoutTransitions()));
    }

    public Optional<FairnessLease> lease(UUID battleId, int roundNumber, UUID accountId) {
        return Optional.ofNullable(leases.get(key(battleId, roundNumber, accountId)));
    }

    public TickResult tick(UUID battleId, int roundNumber, UUID accountId) {
        FairnessLease lease = leases.get(key(battleId, roundNumber, accountId));
        if (lease == null) {
            throw new ObjectForbiddenException();
        }
        if (lease.responded()) {
            return new TickResult(
                    calculator.isDue(lease.deadline()),
                    false,
                    lease.recordedVerdict(),
                    false,
                    lease.timeoutTransitions(),
                    null,
                    "already responded");
        }
        if (calculator.isBeforeDeadline(lease.deadline())) {
            return new TickResult(false, false, null, false, 0, null, "before deadline");
        }
        if (lease.timedOut() || lease.timeoutTransitions() >= 1) {
            return new TickResult(
                    true,
                    true,
                    FairnessVerdict.NO_RESPONSE,
                    false,
                    lease.timeoutTransitions(),
                    aggregates.findById(battleId).map(BattleAggregate::state).orElse(null),
                    "already timed out");
        }

        Instant now = time.now();
        String idem = BattleTimerScheduler.idempotencyKey(
                battleId, BattleTimeoutKind.FAIRNESS, roundNumber, lease.deadline());
        queue.enqueueIdempotent(new TimeoutCommand(
                UUID.randomUUID(),
                battleId,
                BattleTimeoutKind.FAIRNESS,
                roundNumber,
                idem,
                lease.deadline(),
                now));

        boolean strike = false;
        BattleState stateAfter = null;
        Optional<BattleAggregate> found = aggregates.findById(battleId);
        if (found.isPresent()) {
            BattleAggregate agg = found.get();
            try {
                if (agg.currentRoundRuntime().map(r -> r.roundState() == RoundState.FAIRNESS).orElse(false)) {
                    agg.submitFairnessResponse(new SubmitFairnessResponse(
                            accountId,
                            battleId,
                            UUID.nameUUIDFromBytes(idem.getBytes()),
                            agg.sequence(),
                            now,
                            roundNumber,
                            FairnessVerdict.NO_RESPONSE));
                    aggregates.save(agg);
                }
            } catch (RuntimeException ignored) {
                // Policy still records NO_RESPONSE with no strike.
            }
            stateAfter = agg.state();
        }

        FairnessLease updated = new FairnessLease(
                lease.battleId(),
                lease.roundNumber(),
                lease.accountId(),
                lease.startedAt(),
                lease.deadline(),
                true,
                true,
                FairnessVerdict.NO_RESPONSE,
                false,
                1);
        leases.put(key(battleId, roundNumber, accountId), updated);

        return new TickResult(
                true,
                true,
                FairnessVerdict.NO_RESPONSE,
                strike,
                1,
                stateAfter,
                "record NO_RESPONSE and no strike");
    }

    private static String key(UUID battleId, int roundNumber, UUID accountId) {
        return battleId + ":fair:r" + roundNumber + ":" + accountId;
    }

    public static FairnessResponseTimerService createForTests(
            TimeProvider time,
            BattleAggregatePort aggregates,
            BattleDeadlineStore deadlines,
            TimeoutCommandQueue queue) {
        BattleDeadlineCalculator calc = BattleDeadlineCalculator.kbDefaults(time);
        Clock clock = AnswerTurnTimerService.timeProviderClock(time);
        BattleTimerScheduler scheduler = new BattleTimerScheduler(deadlines, queue, clock);
        return new FairnessResponseTimerService(calc, aggregates, scheduler, queue, time);
    }

    public int fairnessResponseSeconds() {
        return BattleTimerConfiguration.FAIRNESS_RESPONSE_SECONDS;
    }
}
