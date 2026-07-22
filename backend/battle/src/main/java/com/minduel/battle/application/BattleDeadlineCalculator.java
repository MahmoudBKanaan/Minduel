package com.minduel.battle.application;

import com.minduel.battle.config.BattleTimerConfiguration;
import com.minduel.common.time.TimeProvider;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * Server-authoritative deadline calculation using {@link TimeProvider} and versioned {@link
 * BattleTimerConfiguration} (KB §14.2 / D-017).
 */
public final class BattleDeadlineCalculator {
    private final BattleTimerConfiguration timers;
    private final TimeProvider time;

    public BattleDeadlineCalculator(BattleTimerConfiguration timers, TimeProvider time) {
        this.timers = Objects.requireNonNull(timers, "timers");
        this.time = Objects.requireNonNull(time, "time");
    }

    public static BattleDeadlineCalculator kbDefaults(TimeProvider time) {
        return new BattleDeadlineCalculator(BattleTimerConfiguration.initialDefaults(), time);
    }

    public BattleTimerConfiguration configuration() {
        return timers;
    }

    public TimeProvider timeProvider() {
        return time;
    }

    public Instant now() {
        return time.now();
    }

    public Instant matchAcceptanceDeadline(Instant startedAt) {
        return require(startedAt).plus(timers.matchAcceptance());
    }

    public Instant matchAcceptanceDeadlineFromNow() {
        return matchAcceptanceDeadline(time.now());
    }

    public Instant audioConnectionDeadline(Instant startedAt) {
        return require(startedAt).plus(timers.audioConnection());
    }

    public Instant audioConnectionDeadlineFromNow() {
        return audioConnectionDeadline(time.now());
    }

    public Instant answerTurnDeadline(Instant startedAt) {
        return require(startedAt).plus(timers.answerTurn());
    }

    public Instant answerTurnDeadlineFromNow() {
        return answerTurnDeadline(time.now());
    }

    public Instant answerWarningAt(Instant startedAt) {
        return require(startedAt).plus(timers.answerWarning());
    }

    public Instant peerScoreSoftDeadline(Instant startedAt) {
        return require(startedAt).plus(timers.peerScoreSubmission());
    }

    public Instant peerScoreHardDeadline(Instant startedAt) {
        return require(startedAt).plus(timers.peerScoreHard());
    }

    public Instant peerScoreSoftDeadlineFromNow() {
        return peerScoreSoftDeadline(time.now());
    }

    public Instant peerScoreHardDeadlineFromNow() {
        return peerScoreHardDeadline(time.now());
    }

    /** Fairness response deadline ({@code FAIRNESS_RESPONSE_SECONDS}). */
    public Instant fairnessResponseDeadline(Instant startedAt) {
        return require(startedAt).plus(timers.fairnessResponse());
    }

    public Instant fairnessResponseDeadlineFromNow() {
        return fairnessResponseDeadline(time.now());
    }

    /** Discussion soft deadline ({@code DISCUSSION_SOFT_SECONDS}). */
    public Instant discussionSoftDeadline(Instant startedAt) {
        return require(startedAt).plus(timers.discussionSoft());
    }

    /** Absolute maximum discussion deadline (start + 180s). */
    public Instant discussionMaxDeadline(Instant startedAt) {
        return require(startedAt).plus(timers.discussionMax());
    }

    public Instant discussionSoftDeadlineFromNow() {
        return discussionSoftDeadline(time.now());
    }

    public Instant discussionMaxDeadlineFromNow() {
        return discussionMaxDeadline(time.now());
    }

    /**
     * Effective discussion deadline: soft unless mutual extension applies, then absolute max (never
     * beyond max).
     */
    public Instant discussionEffectiveDeadline(Instant startedAt, boolean mutualExtensionApplied) {
        Instant soft = discussionSoftDeadline(startedAt);
        Instant max = discussionMaxDeadline(startedAt);
        return mutualExtensionApplied ? max : soft;
    }

    /** Next-round readiness hard deadline ({@code NEXT_ROUND_READINESS_SECONDS}). */
    public Instant nextRoundReadinessDeadline(Instant startedAt) {
        return require(startedAt).plus(timers.nextRoundReadiness());
    }

    /** Reminder instant inside the readiness window. */
    public Instant nextRoundReadinessReminderAt(Instant startedAt) {
        return require(startedAt).plus(timers.nextRoundReadinessReminderAt());
    }

    public Instant nextRoundReadinessDeadlineFromNow() {
        return nextRoundReadinessDeadline(time.now());
    }

    /** Disconnect grace deadline ({@code DISCONNECT_GRACE_SECONDS}). */
    public Instant disconnectGraceDeadline(Instant startedAt) {
        return require(startedAt).plus(timers.disconnectGrace());
    }

    public Instant disconnectGraceDeadlineFromNow() {
        return disconnectGraceDeadline(time.now());
    }

    public boolean isDue(Instant deadline) {
        Objects.requireNonNull(deadline, "deadline");
        return !time.now().isBefore(deadline);
    }

    public boolean isBeforeDeadline(Instant deadline) {
        Objects.requireNonNull(deadline, "deadline");
        return time.now().isBefore(deadline);
    }

    public Duration remaining(Instant deadline) {
        Objects.requireNonNull(deadline, "deadline");
        Duration d = Duration.between(time.now(), deadline);
        return d.isNegative() ? Duration.ZERO : d;
    }

    private static Instant require(Instant startedAt) {
        return Objects.requireNonNull(startedAt, "startedAt");
    }
}
