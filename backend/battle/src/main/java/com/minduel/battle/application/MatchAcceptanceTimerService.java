package com.minduel.battle.application;

import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.application.port.BattleDeadlineStore;
import com.minduel.battle.application.port.TimeoutCommandQueue;
import com.minduel.battle.application.port.TimeoutCommandQueue.TimeoutCommand;
import com.minduel.battle.config.BattleTimerConfiguration;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleState;
import com.minduel.common.time.TimeProvider;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

/**
 * Match acceptance timer (KB §14.2): {@code MATCH_ACCEPTANCE_SECONDS=20}.
 *
 * <p>Rule: <b>release reservation unless both accepted</b>. Exactly one timeout transition is
 * applied per reservation/battle deadline (idempotent).
 */
@Service
public class MatchAcceptanceTimerService {
    private final BattleDeadlineCalculator calculator;
    private final BattleAggregatePort aggregates;
    private final BattleTimerScheduler scheduler;
    private final TimeoutCommandQueue queue;
    private final BattleTimeoutHandler timeoutHandler;
    private final TimeProvider time;
    private final Map<UUID, AcceptanceLease> leases = new ConcurrentHashMap<>();

    public MatchAcceptanceTimerService(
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

    public record AcceptanceLease(
            UUID battleId,
            Instant startedAt,
            Instant deadline,
            boolean accountAAccepted,
            boolean accountBAccepted,
            boolean released,
            int timeoutTransitions) {}

    public record ScheduleResult(UUID battleId, Instant deadline, String idempotencyKey) {}

    public record TickResult(
            boolean due,
            boolean bothAccepted,
            boolean released,
            int timeoutTransitions,
            BattleState stateAfter,
            String detail) {}

    /** Opens a 20s acceptance lease and persists the deadline via the timer scheduler. */
    public ScheduleResult openLease(UUID battleId, Instant startedAt) {
        Objects.requireNonNull(battleId, "battleId");
        Instant start = startedAt == null ? time.now() : startedAt;
        Instant deadline = calculator.matchAcceptanceDeadline(start);
        var scheduled = scheduler.schedule(new BattleTimerScheduler.ScheduleRequest(
                battleId, BattleTimeoutKind.MATCH_ACCEPTANCE, 0, deadline));
        leases.put(
                battleId,
                new AcceptanceLease(battleId, start, deadline, false, false, false, 0));
        return new ScheduleResult(battleId, deadline, scheduled.idempotencyKey());
    }

    public void markAccepted(UUID battleId, boolean seatA) {
        leases.computeIfPresent(battleId, (id, lease) -> new AcceptanceLease(
                lease.battleId(),
                lease.startedAt(),
                lease.deadline(),
                seatA || lease.accountAAccepted(),
                !seatA || lease.accountBAccepted(),
                lease.released(),
                lease.timeoutTransitions()));
    }

    public Optional<AcceptanceLease> lease(UUID battleId) {
        return Optional.ofNullable(leases.get(battleId));
    }

    /**
     * Deterministic evaluation at the server clock. Before the deadline, no release. At/after the
     * deadline, if both have accepted the reservation is retained; otherwise released exactly once.
     */
    public TickResult tick(UUID battleId) {
        AcceptanceLease lease = leases.get(battleId);
        if (lease == null) {
            throw new ObjectForbiddenException();
        }
        boolean both = lease.accountAAccepted() && lease.accountBAccepted();
        if (calculator.isBeforeDeadline(lease.deadline())) {
            return new TickResult(false, both, lease.released(), lease.timeoutTransitions(), null, "before deadline");
        }
        if (both) {
            return new TickResult(
                    true, true, false, lease.timeoutTransitions(), null, "both accepted — keep reservation");
        }
        if (lease.released() || lease.timeoutTransitions() >= 1) {
            return new TickResult(
                    true,
                    false,
                    true,
                    lease.timeoutTransitions(),
                    aggregates.findById(battleId).map(BattleAggregate::state).orElse(null),
                    "already released");
        }

        // Exactly one timeout transition: enqueue + handle MATCH_ACCEPTANCE.
        String key = BattleTimerScheduler.idempotencyKey(
                battleId, BattleTimeoutKind.MATCH_ACCEPTANCE, 0, lease.deadline());
        TimeoutCommand cmd = new TimeoutCommand(
                UUID.randomUUID(),
                battleId,
                BattleTimeoutKind.MATCH_ACCEPTANCE,
                0,
                key,
                lease.deadline(),
                time.now());
        queue.enqueueIdempotent(cmd);
        BattleTimeoutHandler.TimeoutResult handled = timeoutHandler.handle(cmd);

        // If no aggregate yet (pure reservation), still mark released for policy bookkeeping.
        boolean applied = handled.outcome() == BattleTimeoutHandler.Outcome.APPLIED
                || handled.outcome() == BattleTimeoutHandler.Outcome.NOT_FOUND
                || handled.outcome() == BattleTimeoutHandler.Outcome.IGNORED_STATE;
        if (handled.outcome() == BattleTimeoutHandler.Outcome.NOT_FOUND) {
            // Reservation-only path without battle row: record release without aggregate mutation.
            applied = true;
        }

        int transitions = lease.timeoutTransitions() == 0 && applied ? 1 : lease.timeoutTransitions();
        AcceptanceLease updated = new AcceptanceLease(
                lease.battleId(),
                lease.startedAt(),
                lease.deadline(),
                lease.accountAAccepted(),
                lease.accountBAccepted(),
                true,
                transitions);
        leases.put(battleId, updated);

        BattleState stateAfter = handled.stateAfter();
        if (stateAfter == null) {
            stateAfter = aggregates.findById(battleId).map(BattleAggregate::state).orElse(null);
        }
        return new TickResult(
                true,
                false,
                true,
                updated.timeoutTransitions(),
                stateAfter,
                "release reservation unless both accepted");
    }

    public static MatchAcceptanceTimerService createForTests(
            TimeProvider time,
            BattleAggregatePort aggregates,
            BattleDeadlineStore deadlines,
            TimeoutCommandQueue queue) {
        BattleDeadlineCalculator calc = BattleDeadlineCalculator.kbDefaults(time);
        java.time.Clock clock = new java.time.Clock() {
            @Override
            public java.time.ZoneId getZone() {
                return java.time.ZoneOffset.UTC;
            }

            @Override
            public java.time.Clock withZone(java.time.ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return time.now();
            }
        };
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
        // Fix scheduler to follow TimeProvider for scans
        BattleTimerScheduler liveScheduler = new BattleTimerScheduler(deadlines, queue, clock);
        return new MatchAcceptanceTimerService(
                calc, aggregates, liveScheduler, queue, handler, time);
    }

    public int matchAcceptanceSeconds() {
        return BattleTimerConfiguration.MATCH_ACCEPTANCE_SECONDS;
    }
}
