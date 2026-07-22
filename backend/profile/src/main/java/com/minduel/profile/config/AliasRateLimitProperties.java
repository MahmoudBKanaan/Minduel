package com.minduel.profile.config;

import java.time.Duration;
import java.util.Objects;

/**
 * Typed alias change rate limit (KB FR-054 / alias change 3 per 30 days). Values are production
 * maxima; clients only receive a coarse cooldown timestamp, never remaining quota.
 */
public final class AliasRateLimitProperties {
    public static final int DEFAULT_MAX_CHANGES = 3;
    public static final Duration DEFAULT_WINDOW = Duration.ofDays(30);
    /** Client-facing cooldown resolution — do not expose finer residual quota timing. */
    public static final Duration CLIENT_COARSE_RESOLUTION = Duration.ofHours(1);

    private final int maxChanges;
    private final Duration window;
    private final Duration clientCoarseResolution;

    public AliasRateLimitProperties(int maxChanges, Duration window, Duration clientCoarseResolution) {
        if (maxChanges < 1) {
            throw new IllegalArgumentException("maxChanges must be >= 1");
        }
        this.maxChanges = maxChanges;
        this.window = requirePositive(window, "window");
        this.clientCoarseResolution = requirePositive(clientCoarseResolution, "clientCoarseResolution");
    }

    public static AliasRateLimitProperties productionDefaults() {
        return new AliasRateLimitProperties(
                DEFAULT_MAX_CHANGES, DEFAULT_WINDOW, CLIENT_COARSE_RESOLUTION);
    }

    public int maxChanges() {
        return maxChanges;
    }

    public Duration window() {
        return window;
    }

    public Duration clientCoarseResolution() {
        return clientCoarseResolution;
    }

    private static Duration requirePositive(Duration value, String name) {
        Objects.requireNonNull(value, name);
        if (value.isZero() || value.isNegative()) {
            throw new IllegalArgumentException(name + " must be positive");
        }
        return value;
    }
}
