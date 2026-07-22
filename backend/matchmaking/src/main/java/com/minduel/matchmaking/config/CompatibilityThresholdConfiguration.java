package com.minduel.matchmaking.config;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Soft pair-score acceptance thresholds (KB §11.4).
 *
 * <p>Initial compatibility threshold is {@code 0.62}; after full wait relaxation (180s+) the minimum
 * is {@code 0.48}. Intermediate band (90–179s) uses {@code 0.55}. These values are operational
 * configuration — <strong>never</strong> exposed in public client error text (FR-054 / matching
 * objective). Hard filters are never relaxed by these thresholds.
 */
public record CompatibilityThresholdConfiguration(
        BigDecimal initialMinPairScore,
        BigDecimal intermediateMinPairScore,
        BigDecimal minimumAfterWaitRelaxation) {

    public static final String CONFIG_KEY = "matchmaking.pair-score.thresholds";
    public static final int SCHEMA_VERSION = 1;
    public static final String TYPE_NAME = "CompatibilityThresholdConfiguration";

    /** KB §11.4 queue age 0–89s. */
    public static final BigDecimal INITIAL_MIN_PAIR_SCORE = new BigDecimal("0.62");
    /** KB §11.4 queue age 90–179s. */
    public static final BigDecimal INTERMEDIATE_MIN_PAIR_SCORE = new BigDecimal("0.55");
    /** KB §11.4 queue age 180s+ (full wait relaxation floor). */
    public static final BigDecimal MINIMUM_AFTER_WAIT_RELAXATION = new BigDecimal("0.48");

    public CompatibilityThresholdConfiguration {
        Objects.requireNonNull(initialMinPairScore, "initialMinPairScore");
        Objects.requireNonNull(intermediateMinPairScore, "intermediateMinPairScore");
        Objects.requireNonNull(minimumAfterWaitRelaxation, "minimumAfterWaitRelaxation");
        requireUnitInterval(initialMinPairScore, "initialMinPairScore");
        requireUnitInterval(intermediateMinPairScore, "intermediateMinPairScore");
        requireUnitInterval(minimumAfterWaitRelaxation, "minimumAfterWaitRelaxation");
        if (initialMinPairScore.compareTo(intermediateMinPairScore) < 0
                || intermediateMinPairScore.compareTo(minimumAfterWaitRelaxation) < 0) {
            throw new IllegalArgumentException(
                    "thresholds must be non-increasing with wait relaxation");
        }
    }

    public static CompatibilityThresholdConfiguration initialDefaults() {
        return new CompatibilityThresholdConfiguration(
                INITIAL_MIN_PAIR_SCORE,
                INTERMEDIATE_MIN_PAIR_SCORE,
                MINIMUM_AFTER_WAIT_RELAXATION);
    }

    /**
     * Soft minimum for the longer participant wait. Does not override hard filters.
     *
     * @param waitSeconds non-negative queue age in seconds
     */
    public BigDecimal minimumPairScoreForWaitSeconds(long waitSeconds) {
        if (waitSeconds < 0) {
            throw new IllegalArgumentException("waitSeconds must be non-negative");
        }
        if (waitSeconds <= 89) {
            return initialMinPairScore;
        }
        if (waitSeconds <= 179) {
            return intermediateMinPairScore;
        }
        return minimumAfterWaitRelaxation;
    }

    private static void requireUnitInterval(BigDecimal value, String name) {
        if (value.compareTo(BigDecimal.ZERO) < 0 || value.compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException(name + " must be in [0, 1]");
        }
    }
}
