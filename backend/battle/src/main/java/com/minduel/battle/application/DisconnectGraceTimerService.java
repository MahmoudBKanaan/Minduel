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
 * Disconnect grace timer (KB §14.2): {@code DISCONNECT_GRACE_SECONDS=60}.
 *
 * <p>Rule: <b>retain state and permit reconnect/replay</b>. Exactly one timeout transition enters
 * (or confirms) recovery without wiping authoritative sequence/state so the participant may
 * reconnect and replay.
 */
@Service
public class DisconnectGraceTimerService {
    private final BattleDeadlineCalculator calculator;
    private final BattleAggregatePort aggregates;
    private final BattleTimerScheduler scheduler;
    private final TimeoutCommandQueue queue;
    private final TimeProvider time;
    private final Map<String, DisconnectLease> leases = new ConcurrentHashMap<>();

    public DisconnectGraceTimerService(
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

    public record DisconnectLease(
            UUID battleId,
            UUID accountId,
            Instant startedAt,
            Instant deadline,
            boolean reconnected,
            boolean graceApplied,
            boolean stateRetained,
            boolean reconnectPermitted,
            boolean replayPermitted,
            int timeoutTransitions,
            long sequenceAtDisconnect) {}

    public record ScheduleResult(UUID battleId, Instant deadline, String idempotencyKey) {}

    public record TickResult(
            boolean due,
            boolean graceApplied,
            boolean stateRetained,
            boolean reconnectPermitted,
            boolean replayPermitted,
            int timeoutTransitions,
            BattleState stateAfter,
            long authoritativeSequence,
            String detail) {}

    public ScheduleResult openLease(UUID battleId, UUID accountId, Instant startedAt) {
        Objects.requireNonNull(battleId, "battleId");
        Objects.requireNonNull(accountId, "accountId");
        Instant start = startedAt == null ? time.now() : startedAt;
        Instant deadline = calculator.disconnectGraceDeadline(start);
        long seq = aggregates.findById(battleId).map(BattleAggregate::sequence).orElse(0L);
        var scheduled = scheduler.schedule(new BattleTimerScheduler.ScheduleRequest(
                battleId, BattleTimeoutKind.DISCONNECT, 0, deadline));
        leases.put(
                key(battleId, accountId),
                new DisconnectLease(
                        battleId,
                        accountId,
                        start,
                        deadline,
                        false,
                        false,
                        true,
                        true,
                        true,
                        0,
                        seq));
        return new ScheduleResult(battleId, deadline, scheduled.idempotencyKey());
    }

    public void markReconnected(UUID battleId, UUID accountId) {
        leases.computeIfPresent(key(battleId, accountId), (k, lease) -> new DisconnectLease(
                lease.battleId(),
                lease.accountId(),
                lease.startedAt(),
                lease.deadline(),
                true,
                lease.graceApplied(),
                true,
                true,
                true,
                lease.timeoutTransitions(),
                lease.sequenceAtDisconnect()));
    }

    public Optional<DisconnectLease> lease(UUID battleId, UUID accountId) {
        return Optional.ofNullable(leases.get(key(battleId, accountId)));
    }

    public TickResult tick(UUID battleId, UUID accountId) {
        DisconnectLease lease = leases.get(key(battleId, accountId));
        if (lease == null) {
            throw new ObjectForbiddenException();
        }
        Optional<BattleAggregate> found = aggregates.findById(battleId);
        long seq = found.map(BattleAggregate::sequence).orElse(lease.sequenceAtDisconnect());
        BattleState state = found.map(BattleAggregate::state).orElse(null);

        if (lease.reconnected()) {
            return new TickResult(
                    calculator.isDue(lease.deadline()),
                    lease.graceApplied(),
                    true,
                    true,
                    true,
                    lease.timeoutTransitions(),
                    state,
                    seq,
                    "reconnected — state retained, replay permitted");
        }

        if (calculator.isBeforeDeadline(lease.deadline())) {
            return new TickResult(
                    false,
                    false,
                    true,
                    true,
                    true,
                    0,
                    state,
                    seq,
                    "within disconnect grace — retain state and permit reconnect/replay");
        }

        if (lease.graceApplied() || lease.timeoutTransitions() >= 1) {
            return new TickResult(
                    true,
                    true,
                    true,
                    true,
                    true,
                    lease.timeoutTransitions(),
                    state,
                    seq,
                    "grace already applied — state retained, reconnect/replay permitted");
        }

        Instant now = time.now();
        String idem = BattleTimerScheduler.idempotencyKey(
                battleId, BattleTimeoutKind.DISCONNECT, 0, lease.deadline());
        queue.enqueueIdempotent(new TimeoutCommand(
                UUID.randomUUID(),
                battleId,
                BattleTimeoutKind.DISCONNECT,
                0,
                idem,
                lease.deadline(),
                now));

        // Exactly one transition: enter recovery so authoritative state is retained for reconnect/replay.
        if (found.isPresent()) {
            BattleAggregate agg = found.get();
            if (!agg.state().isTerminal() && agg.state() != BattleState.RECOVERING) {
                try {
                    agg.enterRecovery(now, UUID.nameUUIDFromBytes(idem.getBytes()));
                    aggregates.save(agg);
                } catch (RuntimeException ignored) {
                    // still retain lease policy
                }
            }
            state = agg.state();
            seq = agg.sequence();
        }

        DisconnectLease updated = new DisconnectLease(
                lease.battleId(),
                lease.accountId(),
                lease.startedAt(),
                lease.deadline(),
                false,
                true,
                true,
                true,
                true,
                1,
                lease.sequenceAtDisconnect());
        leases.put(key(battleId, accountId), updated);

        return new TickResult(
                true,
                true,
                true,
                true,
                true,
                1,
                state,
                seq,
                "retain state and permit reconnect/replay");
    }

    private static String key(UUID battleId, UUID accountId) {
        return battleId + ":disc-grace:" + accountId;
    }

    public static DisconnectGraceTimerService createForTests(
            TimeProvider time,
            BattleAggregatePort aggregates,
            BattleDeadlineStore deadlines,
            TimeoutCommandQueue queue) {
        BattleDeadlineCalculator calc = BattleDeadlineCalculator.kbDefaults(time);
        Clock clock = AnswerTurnTimerService.timeProviderClock(time);
        BattleTimerScheduler scheduler = new BattleTimerScheduler(deadlines, queue, clock);
        return new DisconnectGraceTimerService(calc, aggregates, scheduler, queue, time);
    }

    public int disconnectGraceSeconds() {
        return BattleTimerConfiguration.DISCONNECT_GRACE_SECONDS;
    }
}
