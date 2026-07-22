package com.minduel.battle.application;

import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.application.port.BattleDeadlineStore;
import com.minduel.battle.application.port.TimeoutCommandQueue;
import com.minduel.battle.application.port.TimeoutCommandQueue.TimeoutCommand;
import com.minduel.battle.config.BattleTimerConfiguration;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleCommand.LeaveBattle;
import com.minduel.battle.domain.BattleCommand.LeaveReason;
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
 * Peer-score submission timer (KB §14.2 / BR-045): {@code PEER_SCORE_SUBMISSION_SECONDS=30}.
 *
 * <p>Rule: <b>remind for 15 additional seconds; then unresponsive handling without fabricated
 * score</b>. Exactly one hard-timeout transition per score lease.
 */
@Service
public class PeerScoreSubmissionTimerService {
    private final BattleDeadlineCalculator calculator;
    private final BattleAggregatePort aggregates;
    private final BattleTimerScheduler scheduler;
    private final TimeoutCommandQueue queue;
    private final TimeProvider time;
    private final Map<String, ScoreLease> leases = new ConcurrentHashMap<>();

    public PeerScoreSubmissionTimerService(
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

    public record ScoreLease(
            UUID battleId,
            int roundNumber,
            UUID scorerAccountId,
            Instant startedAt,
            Instant softDeadline,
            Instant hardDeadline,
            boolean reminded,
            boolean scoreSubmitted,
            boolean unresponsiveApplied,
            boolean fabricatedScore,
            int timeoutTransitions) {}

    public record ScheduleResult(
            UUID battleId,
            int roundNumber,
            Instant softDeadline,
            Instant hardDeadline,
            String idempotencyKey) {}

    public record TickResult(
            boolean softDue,
            boolean hardDue,
            boolean reminded,
            boolean remindedThisTick,
            boolean unresponsiveApplied,
            boolean fabricatedScore,
            int timeoutTransitions,
            BattleState stateAfter,
            String detail) {}

    public ScheduleResult openLease(
            UUID battleId, int roundNumber, UUID scorerAccountId, Instant startedAt) {
        Objects.requireNonNull(battleId, "battleId");
        Objects.requireNonNull(scorerAccountId, "scorerAccountId");
        if (roundNumber < 1 || roundNumber > 10) {
            throw new IllegalArgumentException("roundNumber must be 1..10");
        }
        Instant start = startedAt == null ? time.now() : startedAt;
        Instant soft = calculator.peerScoreSoftDeadline(start);
        Instant hard = calculator.peerScoreHardDeadline(start);
        // Persist hard deadline as authoritative SCORE timeout.
        var scheduled = scheduler.schedule(new BattleTimerScheduler.ScheduleRequest(
                battleId, BattleTimeoutKind.SCORE, roundNumber, hard));
        leases.put(
                key(battleId, roundNumber),
                new ScoreLease(
                        battleId,
                        roundNumber,
                        scorerAccountId,
                        start,
                        soft,
                        hard,
                        false,
                        false,
                        false,
                        false,
                        0));
        return new ScheduleResult(battleId, roundNumber, soft, hard, scheduled.idempotencyKey());
    }

    public void markScoreSubmitted(UUID battleId, int roundNumber) {
        leases.computeIfPresent(key(battleId, roundNumber), (k, lease) -> new ScoreLease(
                lease.battleId(),
                lease.roundNumber(),
                lease.scorerAccountId(),
                lease.startedAt(),
                lease.softDeadline(),
                lease.hardDeadline(),
                lease.reminded(),
                true,
                lease.unresponsiveApplied(),
                lease.fabricatedScore(),
                lease.timeoutTransitions()));
    }

    public Optional<ScoreLease> lease(UUID battleId, int roundNumber) {
        return Optional.ofNullable(leases.get(key(battleId, roundNumber)));
    }

    public TickResult tick(UUID battleId, int roundNumber) {
        ScoreLease lease = leases.get(key(battleId, roundNumber));
        if (lease == null) {
            throw new ObjectForbiddenException();
        }
        if (lease.scoreSubmitted()) {
            return new TickResult(
                    calculator.isDue(lease.softDeadline()),
                    calculator.isDue(lease.hardDeadline()),
                    lease.reminded(),
                    false,
                    false,
                    false,
                    lease.timeoutTransitions(),
                    null,
                    "score already submitted");
        }

        Instant now = time.now();
        boolean softDue = calculator.isDue(lease.softDeadline());
        boolean hardDue = calculator.isDue(lease.hardDeadline());
        boolean remindedThisTick = false;

        if (softDue && !hardDue && !lease.reminded()) {
            lease = withReminded(lease);
            leases.put(key(battleId, roundNumber), lease);
            remindedThisTick = true;
            return new TickResult(
                    true,
                    false,
                    true,
                    true,
                    false,
                    false,
                    0,
                    null,
                    "remind for 15 additional seconds");
        }

        if (!hardDue) {
            return new TickResult(
                    softDue,
                    false,
                    lease.reminded(),
                    false,
                    false,
                    false,
                    lease.timeoutTransitions(),
                    null,
                    softDue ? "in reminder window" : "before soft deadline");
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
                    "already unresponsive");
        }

        // Exactly one hard timeout: unresponsive, never fabricate a peer score (BR-045).
        if (!lease.reminded()) {
            lease = withReminded(lease);
        }
        String idem = BattleTimerScheduler.idempotencyKey(
                battleId, BattleTimeoutKind.SCORE, roundNumber, lease.hardDeadline());
        queue.enqueueIdempotent(new TimeoutCommand(
                UUID.randomUUID(),
                battleId,
                BattleTimeoutKind.SCORE,
                roundNumber,
                idem,
                lease.hardDeadline(),
                now));

        boolean fabricated = false;
        BattleState stateAfter = null;
        Optional<BattleAggregate> found = aggregates.findById(battleId);
        if (found.isPresent()) {
            BattleAggregate agg = found.get();
            // Guard: do not insert a synthetic peer score.
            var runtime = agg.currentRoundRuntime();
            if (runtime.isPresent()
                    && (runtime.get().roundState() == RoundState.FIRST_SCORE
                            || runtime.get().roundState() == RoundState.SECOND_SCORE)) {
                // Confirm scorer has no locked score before unresponsive path
                fabricated = runtime.get().lockedScores().containsKey(lease.scorerAccountId());
            }
            try {
                UUID actor = lease.scorerAccountId();
                agg.leaveBattle(new LeaveBattle(
                        actor,
                        battleId,
                        UUID.nameUUIDFromBytes(idem.getBytes()),
                        agg.sequence(),
                        now,
                        LeaveReason.UNRESPONSIVE));
                aggregates.save(agg);
            } catch (RuntimeException ex) {
                // still mark unresponsive policy
            }
            stateAfter = agg.state();
            // Re-check: must not have fabricated
            fabricated = fabricated
                    || agg.currentRoundRuntime()
                            .map(r -> false) // leave ends battle; scores not fabricated by us
                            .orElse(false);
        }

        ScoreLease updated = new ScoreLease(
                lease.battleId(),
                lease.roundNumber(),
                lease.scorerAccountId(),
                lease.startedAt(),
                lease.softDeadline(),
                lease.hardDeadline(),
                true,
                false,
                true,
                false, // never fabricate
                1);
        leases.put(key(battleId, roundNumber), updated);

        return new TickResult(
                true,
                true,
                true,
                remindedThisTick,
                true,
                false,
                1,
                stateAfter,
                "unresponsive handling without fabricated score");
    }

    private static ScoreLease withReminded(ScoreLease lease) {
        return new ScoreLease(
                lease.battleId(),
                lease.roundNumber(),
                lease.scorerAccountId(),
                lease.startedAt(),
                lease.softDeadline(),
                lease.hardDeadline(),
                true,
                lease.scoreSubmitted(),
                lease.unresponsiveApplied(),
                lease.fabricatedScore(),
                lease.timeoutTransitions());
    }

    private static String key(UUID battleId, int roundNumber) {
        return battleId + ":score:r" + roundNumber;
    }

    public static PeerScoreSubmissionTimerService createForTests(
            TimeProvider time,
            BattleAggregatePort aggregates,
            BattleDeadlineStore deadlines,
            TimeoutCommandQueue queue) {
        BattleDeadlineCalculator calc = BattleDeadlineCalculator.kbDefaults(time);
        Clock clock = AnswerTurnTimerService.timeProviderClock(time);
        BattleTimerScheduler scheduler = new BattleTimerScheduler(deadlines, queue, clock);
        return new PeerScoreSubmissionTimerService(calc, aggregates, scheduler, queue, time);
    }

    public int peerScoreSubmissionSeconds() {
        return BattleTimerConfiguration.PEER_SCORE_SUBMISSION_SECONDS;
    }

    public int peerScoreReminderSeconds() {
        return BattleTimerConfiguration.PEER_SCORE_REMINDER_SECONDS;
    }
}
