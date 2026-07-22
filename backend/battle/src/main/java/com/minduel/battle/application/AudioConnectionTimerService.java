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
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

/**
 * Audio connection timer (KB §14.2): {@code AUDIO_CONNECTION_SECONDS=15}.
 *
 * <p>Rule: <b>show recovery state and retry within match/battle policy</b> — enters {@link
 * BattleState#RECOVERING} once; does not immediately forfeit so reconnection remains possible.
 */
@Service
public class AudioConnectionTimerService {
    private final BattleDeadlineCalculator calculator;
    private final BattleAggregatePort aggregates;
    private final BattleTimerScheduler scheduler;
    private final TimeoutCommandQueue queue;
    private final BattleTimeoutHandler timeoutHandler;
    private final TimeProvider time;
    private final Map<UUID, AudioLease> leases = new ConcurrentHashMap<>();

    public AudioConnectionTimerService(
            BattleDeadlineCalculator calculator,
            BattleAggregatePort aggregates,
            BattleTimerScheduler scheduler,
            TimeoutCommandQueue queue,
            BattleTimeoutHandler timeoutHandler,
            TimeProvider time) {
        this.calculator = Objects.requireNonNull(calculator, "calculator");
        this.aggregates = Objects.requireNonNull(aggregates, "aggregates");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        this.queue = Objects.requireNonNull(queue, "queue");
        this.timeoutHandler = Objects.requireNonNull(timeoutHandler, "timeoutHandler");
        this.time = Objects.requireNonNull(time, "time");
    }

    public record AudioLease(
            UUID battleId,
            Instant startedAt,
            Instant deadline,
            boolean mediaReady,
            boolean recoveryShown,
            int timeoutTransitions) {}

    public record ScheduleResult(UUID battleId, Instant deadline, String idempotencyKey) {}

    public record TickResult(
            boolean due,
            boolean recoveryShown,
            boolean retryAllowed,
            int timeoutTransitions,
            BattleState stateAfter,
            String detail) {}

    public ScheduleResult openLease(UUID battleId, Instant startedAt) {
        Objects.requireNonNull(battleId, "battleId");
        Instant start = startedAt == null ? time.now() : startedAt;
        Instant deadline = calculator.audioConnectionDeadline(start);
        var scheduled = scheduler.schedule(new BattleTimerScheduler.ScheduleRequest(
                battleId, BattleTimeoutKind.MEDIA_CONNECTION, 0, deadline));
        leases.put(battleId, new AudioLease(battleId, start, deadline, false, false, 0));
        return new ScheduleResult(battleId, deadline, scheduled.idempotencyKey());
    }

    public void markMediaReady(UUID battleId) {
        leases.computeIfPresent(battleId, (id, lease) -> new AudioLease(
                lease.battleId(),
                lease.startedAt(),
                lease.deadline(),
                true,
                lease.recoveryShown(),
                lease.timeoutTransitions()));
    }

    public Optional<AudioLease> lease(UUID battleId) {
        return Optional.ofNullable(leases.get(battleId));
    }

    /**
     * Before deadline: no recovery. At/after deadline: if media not ready, enter recovery exactly
     * once and leave retry allowed under battle policy.
     */
    public TickResult tick(UUID battleId) {
        AudioLease lease = leases.get(battleId);
        if (lease == null) {
            throw new ObjectForbiddenException();
        }
        if (calculator.isBeforeDeadline(lease.deadline())) {
            return new TickResult(
                    false, false, true, lease.timeoutTransitions(), null, "before deadline");
        }
        if (lease.mediaReady()) {
            return new TickResult(
                    true, false, true, lease.timeoutTransitions(), null, "media ready — no recovery");
        }
        if (lease.recoveryShown() || lease.timeoutTransitions() >= 1) {
            return new TickResult(
                    true,
                    true,
                    true,
                    lease.timeoutTransitions(),
                    aggregates.findById(battleId).map(BattleAggregate::state).orElse(BattleState.RECOVERING),
                    "recovery already shown; retry within policy");
        }

        String key = BattleTimerScheduler.idempotencyKey(
                battleId, BattleTimeoutKind.MEDIA_CONNECTION, 0, lease.deadline());
        TimeoutCommand cmd = new TimeoutCommand(
                UUID.randomUUID(),
                battleId,
                BattleTimeoutKind.MEDIA_CONNECTION,
                0,
                key,
                lease.deadline(),
                time.now());
        queue.enqueueIdempotent(cmd);
        BattleTimeoutHandler.TimeoutResult handled = timeoutHandler.handle(cmd);

        AudioLease updated = new AudioLease(
                lease.battleId(),
                lease.startedAt(),
                lease.deadline(),
                lease.mediaReady(),
                true,
                1);
        leases.put(battleId, updated);

        BattleState stateAfter = handled.stateAfter() != null
                ? handled.stateAfter()
                : aggregates.findById(battleId).map(BattleAggregate::state).orElse(BattleState.RECOVERING);

        return new TickResult(
                true,
                true,
                true, // retry allowed within match/battle policy
                1,
                stateAfter,
                "show recovery state and retry within match/battle policy");
    }

    public static AudioConnectionTimerService createForTests(
            TimeProvider time,
            BattleAggregatePort aggregates,
            BattleDeadlineStore deadlines,
            TimeoutCommandQueue queue) {
        BattleDeadlineCalculator calc = BattleDeadlineCalculator.kbDefaults(time);
        Clock clock = new Clock() {
            @Override
            public ZoneId getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return time.now();
            }
        };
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
        BattleTimeoutHandler handler = new BattleTimeoutHandler(aggregates, next, clock);
        return new AudioConnectionTimerService(calc, aggregates, scheduler, queue, handler, time);
    }

    public int audioConnectionSeconds() {
        return BattleTimerConfiguration.AUDIO_CONNECTION_SECONDS;
    }
}
