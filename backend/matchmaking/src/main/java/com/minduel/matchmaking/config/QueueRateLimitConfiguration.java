package com.minduel.matchmaking.config;

import java.time.Duration;
import java.util.Objects;

/**
 * Typed matchmaking queue rate limits (KB §16.2 initial configurable limits).
 *
 * <p>Thresholds are operational security configuration — not public promises. Clients receive only
 * safe cooldown messaging without numeric threshold disclosure (FR-054).
 *
 * <ul>
 *   <li>Queue join: 20 / 10 minutes per account
 *   <li>Queue cancel: 15 / 10 minutes per account
 *   <li>Match decline/timeout: 5 / hour per account
 * </ul>
 */
public record QueueRateLimitConfiguration(
        ActionLimit queueJoin, ActionLimit queueCancel, ActionLimit matchDeclineOrTimeout) {

    public static final String CONFIG_KEY = "matchmaking.queue.rate-limits";
    public static final int SCHEMA_VERSION = 1;
    public static final String TYPE_NAME = "QueueRateLimitConfiguration";

    /** KB §16.2 initial join limit: 20 per 10 minutes. */
    public static final int INITIAL_JOIN_MAX = 20;

    public static final Duration INITIAL_JOIN_WINDOW = Duration.ofMinutes(10);

    /** KB §16.2 initial cancel limit: 15 per 10 minutes. */
    public static final int INITIAL_CANCEL_MAX = 15;

    public static final Duration INITIAL_CANCEL_WINDOW = Duration.ofMinutes(10);

    /** KB §16.2 initial decline/timeout limit: 5 per hour. */
    public static final int INITIAL_DECLINE_TIMEOUT_MAX = 5;

    public static final Duration INITIAL_DECLINE_TIMEOUT_WINDOW = Duration.ofHours(1);

    public QueueRateLimitConfiguration {
        Objects.requireNonNull(queueJoin, "queueJoin");
        Objects.requireNonNull(queueCancel, "queueCancel");
        Objects.requireNonNull(matchDeclineOrTimeout, "matchDeclineOrTimeout");
    }

    /** KB initial defaults for all environments until overridden by runtime configuration. */
    public static QueueRateLimitConfiguration initialDefaults() {
        return new QueueRateLimitConfiguration(
                new ActionLimit(INITIAL_JOIN_MAX, INITIAL_JOIN_WINDOW.toSeconds()),
                new ActionLimit(INITIAL_CANCEL_MAX, INITIAL_CANCEL_WINDOW.toSeconds()),
                new ActionLimit(INITIAL_DECLINE_TIMEOUT_MAX, INITIAL_DECLINE_TIMEOUT_WINDOW.toSeconds()));
    }

    public Duration queueJoinWindow() {
        return Duration.ofSeconds(queueJoin.windowSeconds());
    }

    public Duration queueCancelWindow() {
        return Duration.ofSeconds(queueCancel.windowSeconds());
    }

    public Duration matchDeclineOrTimeoutWindow() {
        return Duration.ofSeconds(matchDeclineOrTimeout.windowSeconds());
    }

    /**
     * One sliding-window action limit.
     *
     * @param maxActions maximum admitted actions in the window (strictly positive)
     * @param windowSeconds sliding window length in seconds (strictly positive, max 24h)
     */
    public record ActionLimit(int maxActions, long windowSeconds) {
        public ActionLimit {
            if (maxActions < 1 || maxActions > 1_000_000) {
                throw new IllegalArgumentException("maxActions out of range");
            }
            if (windowSeconds < 1 || windowSeconds > Duration.ofHours(24).toSeconds()) {
                throw new IllegalArgumentException("windowSeconds out of range");
            }
        }

        public Duration window() {
            return Duration.ofSeconds(windowSeconds);
        }
    }
}
