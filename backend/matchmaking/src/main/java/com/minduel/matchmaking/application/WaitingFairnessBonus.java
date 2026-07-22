package com.minduel.matchmaking.application;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.Objects;

/**
 * Monotonic waiting-fairness bonus (KB §11.3–§11.4).
 *
 * <p>Based on the longer-waiting participant. Never overrides hard filters; only contributes the
 * soft {@code waitingFairness} component in {@code [0, 1]}. Queue-age bands also define the
 * minimum pair-score threshold for candidate acceptance (soft thresholds only):
 *
 * <ul>
 *   <li>0–89 seconds — prefer high compatibility (min pair score 0.62)
 *   <li>90–179 seconds — relax soft similarity (min pair score 0.55)
 *   <li>180+ seconds — broaden set while preserving hard filters (min pair score 0.48)
 * </ul>
 */
public final class WaitingFairnessBonus {
    public static final MathContext MATH = MathContext.DECIMAL64;
    public static final int SCALE = 6;
    public static final RoundingMode ROUNDING = RoundingMode.HALF_EVEN;

    /** End of first band (inclusive). */
    public static final long BAND1_MAX_SECONDS = 89L;
    /** Start of second band. */
    public static final long BAND2_MIN_SECONDS = 90L;
    /** End of second band (inclusive). */
    public static final long BAND2_MAX_SECONDS = 179L;
    /** Start of third band. */
    public static final long BAND3_MIN_SECONDS = 180L;

    public static final BigDecimal MIN_PAIR_SCORE_BAND1 = bd("0.62");
    public static final BigDecimal MIN_PAIR_SCORE_BAND2 = bd("0.55");
    public static final BigDecimal MIN_PAIR_SCORE_BAND3 = bd("0.48");

    /** Fairness bonus floor/ceiling per band (monotonic across bands). */
    private static final BigDecimal BAND1_BONUS_START = bd("0.00");
    private static final BigDecimal BAND1_BONUS_END = bd("0.33");
    private static final BigDecimal BAND2_BONUS_START = bd("0.33");
    private static final BigDecimal BAND2_BONUS_END = bd("0.66");
    private static final BigDecimal BAND3_BONUS_START = bd("0.66");
    private static final BigDecimal BAND3_BONUS_END = bd("1.00");
    /** Caps continuous growth within the 180+ band after this additional wait. */
    private static final long BAND3_RAMP_SECONDS = 180L;

    public enum WaitBand {
        ZERO_TO_89,
        NINETY_TO_179,
        ONE_EIGHTY_PLUS
    }

    private WaitingFairnessBonus() {}

    /**
     * Bonus from two participants' queue ages; uses the longer wait (KB longer-waiting
     * participant).
     */
    public static BigDecimal bonusForPair(Duration waitA, Duration waitB) {
        Objects.requireNonNull(waitA, "waitA");
        Objects.requireNonNull(waitB, "waitB");
        Duration longer = waitA.compareTo(waitB) >= 0 ? waitA : waitB;
        return bonusForWait(longer);
    }

    /** Monotonic unit-interval bonus for a single wait duration (non-negative). */
    public static BigDecimal bonusForWait(Duration wait) {
        Objects.requireNonNull(wait, "wait");
        if (wait.isNegative()) {
            throw new IllegalArgumentException("wait must be non-negative");
        }
        long seconds = wait.getSeconds();
        return bonusForWaitSeconds(seconds);
    }

    public static BigDecimal bonusForWaitSeconds(long waitSeconds) {
        if (waitSeconds < 0) {
            throw new IllegalArgumentException("waitSeconds must be non-negative");
        }
        return switch (bandForSeconds(waitSeconds)) {
            case ZERO_TO_89 -> interpolate(
                    waitSeconds, 0, BAND1_MAX_SECONDS, BAND1_BONUS_START, BAND1_BONUS_END);
            case NINETY_TO_179 -> interpolate(
                    waitSeconds,
                    BAND2_MIN_SECONDS,
                    BAND2_MAX_SECONDS,
                    BAND2_BONUS_START,
                    BAND2_BONUS_END);
            case ONE_EIGHTY_PLUS -> interpolate(
                    Math.min(waitSeconds, BAND3_MIN_SECONDS + BAND3_RAMP_SECONDS),
                    BAND3_MIN_SECONDS,
                    BAND3_MIN_SECONDS + BAND3_RAMP_SECONDS,
                    BAND3_BONUS_START,
                    BAND3_BONUS_END);
        };
    }

    public static WaitBand bandFor(Duration wait) {
        Objects.requireNonNull(wait, "wait");
        if (wait.isNegative()) {
            throw new IllegalArgumentException("wait must be non-negative");
        }
        return bandForSeconds(wait.getSeconds());
    }

    public static WaitBand bandForSeconds(long waitSeconds) {
        if (waitSeconds < 0) {
            throw new IllegalArgumentException("waitSeconds must be non-negative");
        }
        if (waitSeconds <= BAND1_MAX_SECONDS) {
            return WaitBand.ZERO_TO_89;
        }
        if (waitSeconds <= BAND2_MAX_SECONDS) {
            return WaitBand.NINETY_TO_179;
        }
        return WaitBand.ONE_EIGHTY_PLUS;
    }

    /**
     * Soft minimum pair score for the longer wait. Hard filters are never relaxed by these
     * thresholds.
     */
    public static BigDecimal minimumPairScoreForWait(Duration wait) {
        return minimumPairScoreForBand(bandFor(wait));
    }

    public static BigDecimal minimumPairScoreForBand(WaitBand band) {
        Objects.requireNonNull(band, "band");
        return switch (band) {
            case ZERO_TO_89 -> MIN_PAIR_SCORE_BAND1;
            case NINETY_TO_179 -> MIN_PAIR_SCORE_BAND2;
            case ONE_EIGHTY_PLUS -> MIN_PAIR_SCORE_BAND3;
        };
    }

    /** True when {@code pairScore} meets the soft threshold for the given wait band. */
    public static boolean meetsSoftThreshold(BigDecimal pairScore, Duration longerWait) {
        Objects.requireNonNull(pairScore, "pairScore");
        return pairScore.compareTo(minimumPairScoreForWait(longerWait)) >= 0;
    }

    private static BigDecimal interpolate(
            long x, long x0, long x1, BigDecimal y0, BigDecimal y1) {
        if (x1 <= x0) {
            return y1.setScale(SCALE, ROUNDING);
        }
        if (x <= x0) {
            return y0.setScale(SCALE, ROUNDING);
        }
        if (x >= x1) {
            return y1.setScale(SCALE, ROUNDING);
        }
        BigDecimal t = BigDecimal.valueOf(x - x0)
                .divide(BigDecimal.valueOf(x1 - x0), MATH);
        return y0.add(y1.subtract(y0, MATH).multiply(t, MATH), MATH).setScale(SCALE, ROUNDING);
    }

    private static BigDecimal bd(String value) {
        return new BigDecimal(value);
    }
}
