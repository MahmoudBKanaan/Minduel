package com.minduel.matchmaking.application;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Interest-family similarity using only consented interest dimensions 23–30 (KB §10.2 / §11.3).
 *
 * <p>Dimensions outside the interest family are ignored. If either participant has not granted
 * matching-use consent for interests, similarity is {@code 0} (component contributes nothing) rather
 * than leaking unconsented profile detail into ranking.
 */
public final class InterestSimilarity {
    /** Interest family dimension IDs (1-based KB numbering). */
    public static final int FIRST_INTEREST_DIMENSION = 23;
    public static final int LAST_INTEREST_DIMENSION = 30;
    public static final int INTEREST_DIMENSION_COUNT =
            LAST_INTEREST_DIMENSION - FIRST_INTEREST_DIMENSION + 1;

    public static final int VECTOR_DIMENSION_COUNT = 32;
    public static final MathContext MATH = MathContext.DECIMAL64;
    public static final int RESULT_SCALE = 6;
    public static final RoundingMode RESULT_ROUNDING = RoundingMode.HALF_EVEN;

    private static final BigDecimal MIN = BigDecimal.ONE.negate();
    private static final BigDecimal MAX = BigDecimal.ONE;

    private InterestSimilarity() {}

    /**
     * Cosine-style overlap on interest dimensions only, mapped to {@code [0, 1]}.
     *
     * @param valuesA full 32-d affinity values for A
     * @param valuesB full 32-d affinity values for B
     * @param matchingConsentA whether A consented to interest matching use
     * @param matchingConsentB whether B consented to interest matching use
     * @return unit-interval similarity; {@code 0} when either side lacks consent or norms are zero
     */
    public static BigDecimal compute(
            BigDecimal[] valuesA,
            BigDecimal[] valuesB,
            boolean matchingConsentA,
            boolean matchingConsentB) {
        requireFullVector(valuesA, "valuesA");
        requireFullVector(valuesB, "valuesB");

        if (!matchingConsentA || !matchingConsentB) {
            return zero();
        }

        BigDecimal dot = BigDecimal.ZERO;
        BigDecimal normA2 = BigDecimal.ZERO;
        BigDecimal normB2 = BigDecimal.ZERO;

        for (int dim = FIRST_INTEREST_DIMENSION; dim <= LAST_INTEREST_DIMENSION; dim++) {
            int idx = dim - 1;
            BigDecimal a = valuesA[idx];
            BigDecimal b = valuesB[idx];
            dot = dot.add(a.multiply(b, MATH), MATH);
            normA2 = normA2.add(a.multiply(a, MATH), MATH);
            normB2 = normB2.add(b.multiply(b, MATH), MATH);
        }

        if (normA2.signum() == 0 || normB2.signum() == 0) {
            return zero();
        }

        double na = Math.sqrt(normA2.doubleValue());
        double nb = Math.sqrt(normB2.doubleValue());
        if (na == 0.0d || nb == 0.0d) {
            return zero();
        }

        BigDecimal cosine = dot.divide(BigDecimal.valueOf(na * nb), MATH);
        if (cosine.compareTo(MIN) < 0) {
            cosine = MIN;
        } else if (cosine.compareTo(MAX) > 0) {
            cosine = MAX;
        }
        // Map cosine [-1,1] → [0,1] for pair-score unit interval.
        return cosine.add(BigDecimal.ONE, MATH)
                .divide(BigDecimal.valueOf(2), MATH)
                .setScale(RESULT_SCALE, RESULT_ROUNDING);
    }

    /** Returns true when the 1-based dimension id is an interest-family dimension. */
    public static boolean isInterestDimension(int dimensionId1Based) {
        return dimensionId1Based >= FIRST_INTEREST_DIMENSION
                && dimensionId1Based <= LAST_INTEREST_DIMENSION;
    }

    private static BigDecimal zero() {
        return BigDecimal.ZERO.setScale(RESULT_SCALE, RESULT_ROUNDING);
    }

    private static void requireFullVector(BigDecimal[] values, String name) {
        Objects.requireNonNull(values, name);
        if (values.length != VECTOR_DIMENSION_COUNT) {
            throw new IllegalArgumentException(name + " must have length " + VECTOR_DIMENSION_COUNT);
        }
        for (int i = 0; i < VECTOR_DIMENSION_COUNT; i++) {
            BigDecimal v = Objects.requireNonNull(values[i], name + "[" + i + "]");
            if (v.compareTo(MIN) < 0 || v.compareTo(MAX) > 0) {
                throw new IllegalArgumentException(name + "[" + i + "] out of range");
            }
        }
    }
}
