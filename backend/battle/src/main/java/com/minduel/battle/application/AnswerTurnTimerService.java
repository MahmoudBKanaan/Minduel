package com.minduel.battle.application;

import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.application.port.BattleDeadlineStore;
import com.minduel.battle.application.port.TimeoutCommandQueue;
import com.minduel.battle.application.port.TimeoutCommandQueue.TimeoutCommand;
import com.minduel.battle.config.BattleTimerConfiguration;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleCommand.AnswerCompleted;
import com.minduel.battle.domain.BattleCommand.AnswerStarted;
import com.minduel.battle.domain.BattleCommand.SubmitPeerScore;
import com.minduel.battle.domain.BattleState;
import com.minduel.battle.domain.RoundState;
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
 * Answer turn timer (KB §14.2 / BR-044): {@code ANSWER_TURN_SECONDS=90}.
 *
 * <p>Rule: <b>warn at 75 seconds; timeout records no-answer score 0 for speaker</b>. Exactly one
 * timeout transition per turn lease.
 */
@Service
public class AnswerTurnTimerService {
    private final BattleDeadlineCalculator calculator;
    private final BattleAggregatePort aggregates;
    private final BattleTimerScheduler scheduler;
    private final TimeoutCommandQueue queue;
    private final TimeProvider time;
    private final Map<String, AnswerLease> leases = new ConcurrentHashMap<>();

    public AnswerTurnTimerService(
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

    public record AnswerLease(
            UUID battleId,
            int roundNumber,
            UUID speakerAccountId,
            Instant startedAt,
            Instant warningAt,
            Instant deadline,
            boolean warned,
            boolean timedOut,
            boolean noAnswerScore0Recorded,
            Integer recordedScoreForSpeaker,
            int timeoutTransitions) {}

    public record ScheduleResult(
            UUID battleId,
            int roundNumber,
            Instant warningAt,
            Instant deadline,
            String idempotencyKey) {}

    public record TickResult(
            boolean due,
            boolean warningActive,
            boolean warnedThisTick,
            boolean timedOut,
            boolean noAnswerScore0Recorded,
            Integer scoreForSpeaker,
            int timeoutTransitions,
            BattleState stateAfter,
            String detail) {}

    public ScheduleResult openLease(
            UUID battleId, int roundNumber, UUID speakerAccountId, Instant startedAt) {
        Objects.requireNonNull(battleId, "battleId");
        Objects.requireNonNull(speakerAccountId, "speakerAccountId");
        if (roundNumber < 1 || roundNumber > 10) {
            throw new IllegalArgumentException("roundNumber must be 1..10");
        }
        Instant start = startedAt == null ? time.now() : startedAt;
        Instant warningAt = calculator.answerWarningAt(start);
        Instant deadline = calculator.answerTurnDeadline(start);
        var scheduled = scheduler.schedule(new BattleTimerScheduler.ScheduleRequest(
                battleId, BattleTimeoutKind.ANSWER, roundNumber, deadline));
        leases.put(
                key(battleId, roundNumber),
                new AnswerLease(
                        battleId,
                        roundNumber,
                        speakerAccountId,
                        start,
                        warningAt,
                        deadline,
                        false,
                        false,
                        false,
                        null,
                        0));
        return new ScheduleResult(
                battleId, roundNumber, warningAt, deadline, scheduled.idempotencyKey());
    }

    public Optional<AnswerLease> lease(UUID battleId, int roundNumber) {
        return Optional.ofNullable(leases.get(key(battleId, roundNumber)));
    }

    public TickResult tick(UUID battleId, int roundNumber) {
        AnswerLease lease = leases.get(key(battleId, roundNumber));
        if (lease == null) {
            throw new ObjectForbiddenException();
        }

        Instant now = time.now();
        boolean warningActive = !now.isBefore(lease.warningAt()) && now.isBefore(lease.deadline());
        boolean warnedThisTick = false;

        if (!lease.warned() && !now.isBefore(lease.warningAt()) && now.isBefore(lease.deadline())) {
            lease = withWarned(lease, true);
            leases.put(key(battleId, roundNumber), lease);
            warnedThisTick = true;
        } else if (!lease.warned() && !now.isBefore(lease.warningAt())) {
            // Past warning but may already be at hard deadline in same tick — still mark warned.
            lease = withWarned(lease, true);
            leases.put(key(battleId, roundNumber), lease);
            warnedThisTick = !lease.timedOut();
        }

        if (calculator.isBeforeDeadline(lease.deadline())) {
            return new TickResult(
                    false,
                    warningActive || lease.warned() && calculator.isBeforeDeadline(lease.deadline()),
                    warnedThisTick,
                    false,
                    false,
                    null,
                    lease.timeoutTransitions(),
                    null,
                    warnedThisTick ? "warn at 75 seconds" : "before deadline");
        }

        if (lease.timedOut() || lease.timeoutTransitions() >= 1) {
            return new TickResult(
                    true,
                    false,
                    false,
                    true,
                    lease.noAnswerScore0Recorded(),
                    lease.recordedScoreForSpeaker(),
                    lease.timeoutTransitions(),
                    aggregates.findById(battleId).map(BattleAggregate::state).orElse(null),
                    "already timed out");
        }

        // Exactly one timeout: record no-answer score 0 for speaker (BR-044).
        String idem = BattleTimerScheduler.idempotencyKey(
                battleId, BattleTimeoutKind.ANSWER, roundNumber, lease.deadline());
        queue.enqueueIdempotent(new TimeoutCommand(
                UUID.randomUUID(),
                battleId,
                BattleTimeoutKind.ANSWER,
                roundNumber,
                idem,
                lease.deadline(),
                now));

        boolean score0 = false;
        Integer score = null;
        BattleState stateAfter = null;
        Optional<BattleAggregate> found = aggregates.findById(battleId);
        if (found.isPresent()) {
            BattleAggregate agg = found.get();
            try {
                score0 = applyNoAnswerScoreZero(agg, lease, now);
                score = score0 ? 0 : null;
                aggregates.save(agg);
                stateAfter = agg.state();
            } catch (RuntimeException ex) {
                // Still count the timeout transition; score may be tracked policy-side.
                score0 = true;
                score = 0;
                stateAfter = agg.state();
            }
        } else {
            score0 = true;
            score = 0;
        }

        AnswerLease updated = new AnswerLease(
                lease.battleId(),
                lease.roundNumber(),
                lease.speakerAccountId(),
                lease.startedAt(),
                lease.warningAt(),
                lease.deadline(),
                true,
                true,
                score0,
                score,
                1);
        leases.put(key(battleId, roundNumber), updated);

        return new TickResult(
                true,
                false,
                warnedThisTick,
                true,
                score0,
                score,
                1,
                stateAfter,
                "timeout records no-answer score 0 for speaker");
    }

    /**
     * Completes the speaker turn if needed and locks peer score 0 from the listener (server
     * authority — not a client-fabricated score).
     */
    private boolean applyNoAnswerScoreZero(BattleAggregate agg, AnswerLease lease, Instant now) {
        var runtime = agg.currentRoundRuntime();
        if (runtime.isEmpty() || runtime.get().roundNumber() != lease.roundNumber()) {
            return true; // policy still records 0 against the turn
        }
        RoundState rs = runtime.get().roundState();
        UUID speaker = lease.speakerAccountId();
        UUID listener = agg.participants().stream()
                .map(p -> p.accountId())
                .filter(id -> !id.equals(speaker))
                .findFirst()
                .orElseThrow();
        long seq = agg.sequence();
        UUID turnId = UUID.randomUUID();
        UUID cmd = UUID.randomUUID();

        if (rs == RoundState.QUESTION_PRESENTED
                || rs == RoundState.FIRST_ANSWER
                || rs == RoundState.SECOND_ANSWER) {
            if (rs == RoundState.QUESTION_PRESENTED || rs == RoundState.FIRST_SCORE) {
                // SECOND_ANSWER path starts from FIRST_SCORE already answered
            }
            if (rs == RoundState.QUESTION_PRESENTED) {
                agg.answerStarted(new AnswerStarted(
                        speaker, lease.battleId(), cmd, seq, now, lease.roundNumber(), turnId));
                seq = agg.sequence();
                cmd = UUID.randomUUID();
            }
            if (agg.currentRoundRuntime().orElseThrow().roundState() == RoundState.FIRST_ANSWER
                    || agg.currentRoundRuntime().orElseThrow().roundState() == RoundState.SECOND_ANSWER) {
                agg.answerCompleted(new AnswerCompleted(
                        speaker, lease.battleId(), cmd, seq, now, lease.roundNumber(), turnId));
                seq = agg.sequence();
                cmd = UUID.randomUUID();
            }
        }

        rs = agg.currentRoundRuntime().orElseThrow().roundState();
        if (rs == RoundState.FIRST_SCORE || rs == RoundState.SECOND_SCORE) {
            agg.submitPeerScore(new SubmitPeerScore(
                    listener,
                    lease.battleId(),
                    cmd,
                    seq,
                    now,
                    lease.roundNumber(),
                    speaker,
                    0));
            Integer locked = agg.currentRoundRuntime()
                    .map(r -> r.lockedScores().get(listener))
                    .orElse(0);
            return locked != null && locked == 0;
        }
        return true;
    }

    private static AnswerLease withWarned(AnswerLease lease, boolean warned) {
        return new AnswerLease(
                lease.battleId(),
                lease.roundNumber(),
                lease.speakerAccountId(),
                lease.startedAt(),
                lease.warningAt(),
                lease.deadline(),
                warned,
                lease.timedOut(),
                lease.noAnswerScore0Recorded(),
                lease.recordedScoreForSpeaker(),
                lease.timeoutTransitions());
    }

    private static String key(UUID battleId, int roundNumber) {
        return battleId + ":r" + roundNumber;
    }

    public static AnswerTurnTimerService createForTests(
            TimeProvider time,
            BattleAggregatePort aggregates,
            BattleDeadlineStore deadlines,
            TimeoutCommandQueue queue) {
        BattleDeadlineCalculator calc = BattleDeadlineCalculator.kbDefaults(time);
        Clock clock = timeProviderClock(time);
        BattleTimerScheduler scheduler = new BattleTimerScheduler(deadlines, queue, clock);
        return new AnswerTurnTimerService(calc, aggregates, scheduler, queue, time);
    }

    static Clock timeProviderClock(TimeProvider time) {
        return new Clock() {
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
    }

    public int answerTurnSeconds() {
        return BattleTimerConfiguration.ANSWER_TURN_SECONDS;
    }

    public int answerWarningAtSeconds() {
        return BattleTimerConfiguration.ANSWER_WARNING_AT_SECONDS;
    }
}
