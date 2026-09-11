package com.minduel.safety.config;

import java.time.Duration;
import java.util.Objects;

/**
 * Report creation rate limits (KB anti-abuse table: report creation 10/day; severe emergency path
 * separately protected).
 *
 * <p>These values are security configuration for server-side enforcement only. They must never
 * appear in user-facing copy, problem details, notifications or client analytics (KB FR-054 /
 * VAL-008 / exact-threshold rule).
 */
public final class ReportRateLimitProperties {
    /** Ordinary report path maximum submissions per window (production default). */
    public static final int DEFAULT_ORDINARY_LIMIT_PER_WINDOW = 10;
    /** Rolling window for ordinary path (production default = 1 day). */
    public static final Duration DEFAULT_ORDINARY_WINDOW = Duration.ofDays(1);
    /**
     * Critical-threat path maximum per window. Separate bucket so emergency reports remain possible
     * when the ordinary path is saturated.
     */
    public static final int DEFAULT_CRITICAL_THREAT_LIMIT_PER_WINDOW = 10;

    public static final Duration DEFAULT_CRITICAL_THREAT_WINDOW = Duration.ofDays(1);
    /** Coarse resolution for any client-visible cooldown hint (never residual quota). */
    public static final Duration CLIENT_COARSE_RESOLUTION = Duration.ofHours(1);

    private final int ordinaryLimitPerWindow;
    private final Duration ordinaryWindow;
    private final int criticalThreatLimitPerWindow;
    private final Duration criticalThreatWindow;
    private final Duration clientCoarseResolution;

    public ReportRateLimitProperties(
            int ordinaryLimitPerWindow,
            Duration ordinaryWindow,
            int criticalThreatLimitPerWindow,
            Duration criticalThreatWindow,
            Duration clientCoarseResolution) {
        if (ordinaryLimitPerWindow < 1 || criticalThreatLimitPerWindow < 1) {
            throw new IllegalArgumentException("limits must be >= 1");
        }
        this.ordinaryLimitPerWindow = ordinaryLimitPerWindow;
        this.ordinaryWindow = requirePositive(ordinaryWindow, "ordinaryWindow");
        this.criticalThreatLimitPerWindow = criticalThreatLimitPerWindow;
        this.criticalThreatWindow = requirePositive(criticalThreatWindow, "criticalThreatWindow");
        this.clientCoarseResolution = requirePositive(clientCoarseResolution, "clientCoarseResolution");
    }

    public static ReportRateLimitProperties productionDefaults() {
        return new ReportRateLimitProperties(
                DEFAULT_ORDINARY_LIMIT_PER_WINDOW,
                DEFAULT_ORDINARY_WINDOW,
                DEFAULT_CRITICAL_THREAT_LIMIT_PER_WINDOW,
                DEFAULT_CRITICAL_THREAT_WINDOW,
                CLIENT_COARSE_RESOLUTION);
    }

    public int ordinaryLimitPerWindow() {
        return ordinaryLimitPerWindow;
    }

    public Duration ordinaryWindow() {
        return ordinaryWindow;
    }

    public int criticalThreatLimitPerWindow() {
        return criticalThreatLimitPerWindow;
    }

    public Duration criticalThreatWindow() {
        return criticalThreatWindow;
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
