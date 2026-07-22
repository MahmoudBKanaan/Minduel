package com.minduel.common.ratelimit;

import java.util.Objects;

/** Outcome of a rate-limit attempt. */
public record RateLimitDecision(boolean allowed, long currentCount, String source) {
    public RateLimitDecision {
        Objects.requireNonNull(source, "source");
        if (currentCount < 0) {
            throw new IllegalArgumentException("currentCount must be non-negative");
        }
    }

    public static RateLimitDecision allow(long currentCount, String source) {
        return new RateLimitDecision(true, currentCount, source);
    }

    public static RateLimitDecision deny(long currentCount, String source) {
        return new RateLimitDecision(false, currentCount, source);
    }
}
