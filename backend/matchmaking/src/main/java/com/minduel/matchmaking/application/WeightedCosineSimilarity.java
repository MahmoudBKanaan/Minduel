package com.minduel.matchmaking.application;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Objects;
import java.util.Optional;

/**
 * Confidence-aware weighted cosine similarity over the 32 Affinity Vector dimensions (KB §11.2).
 *
 * <pre>
 * effectiveWeight_k = baseWeight_k × min(confidenceA_k, confidenceB_k)
 * weightedCosine = Σ w_k A_k B_k / (‖A‖_w ‖B‖_w)
 * affinitySimilarity = (weightedCosine + 1) / 2
 * </pre>
 *
 * <p>If either weighted norm is zero, similarity is <em>unavailable</em> and the candidate must not
 * be selected for random mode. Base weights must not encode protected attributes.
 */
public final class WeightedCosineSimilarity {
    public static final int DIMENSION_COUNT = 32;
    public static final MathContext MATH = MathContext.DECIMAL64;
    public static final int RESULT_SCALE = 6;
    public static final RoundingMode RESULT_ROUNDING = RoundingMode.HALF_EVEN;

    private static final BigDecimal MIN_VALUE = BigDecimal.ONE.negate();
    private static final BigDecimal MAX_VALUE = BigDecimal.ONE;
    private static final BigDecimal MIN_CONFIDENCE = BigDecimal.ZERO;
    private static final BigDecimal MAX_CONFIDENCE = BigDecimal.ONE;

    private WeightedCosineSimilarity() {}

    /**
     * Result of a weighted cosine computation. When {@link #available()} is false, no numeric
     * similarity is exposed (norms zero).
     */
    public record Result(boolean available, BigDecimal weightedCosine, BigDecimal affinitySimilarity) {
        public Result {
            if (available) {
                Objects.requireNonNull(weightedCosine, "weightedCosine");
                Objects.requireNonNull(affinitySimilarity, "affinitySimilarity");
            } else {
                weightedCosine = null;
                affinitySimilarity = null;
            }
        }

        public static Result unavailable() {
            return new Result(false, null, null);
        }

        public static Result of(BigDecimal weightedCosine, BigDecimal affinitySimilarity) {
            return new Result(true, weightedCosine, affinitySimilarity);
        }

        public Optional<BigDecimal> affinitySimilarityOptional() {
            return available ? Optional.of(affinitySimilarity) : Optional.empty();
        }
    }

    /**
     * Computes affinity similarity with unit base weights (all dimensions weight 1).
     *
     * @param valuesA affinity values for participant A (length 32, each in {@code [-1, 1]})
     * @param valuesB affinity values for participant B
     * @param confidenceA per-dimension confidence for A (length 32, each in {@code [0, 1]})
     * @param confidenceB per-dimension confidence for B
     */
    public static Result compute(
            BigDecimal[] valuesA,
            BigDecimal[] valuesB,
            BigDecimal[] confidenceA,
            BigDecimal[] confidenceB) {
        return compute(valuesA, valuesB, confidenceA, confidenceB, unitBaseWeights());
    }

    /**
     * Computes affinity similarity with explicit base weights (versioned configuration).
     *
     * @param baseWeights non-negative base weights per dimension (length 32); must not encode
     *     protected attributes
     */
    public static Result compute(
            BigDecimal[] valuesA,
            BigDecimal[] valuesB,
            BigDecimal[] confidenceA,
            BigDecimal[] confidenceB,
            BigDecimal[] baseWeights) {
        requireVector(valuesA, "valuesA", MIN_VALUE, MAX_VALUE);
        requireVector(valuesB, "valuesB", MIN_VALUE, MAX_VALUE);
        requireVector(confidenceA, "confidenceA", MIN_CONFIDENCE, MAX_CONFIDENCE);
        requireVector(confidenceB, "confidenceB", MIN_CONFIDENCE, MAX_CONFIDENCE);
        requireNonNegativeWeights(baseWeights);

        BigDecimal dot = BigDecimal.ZERO;
        BigDecimal normA2 = BigDecimal.ZERO;
        BigDecimal normB2 = BigDecimal.ZERO;

        for (int i = 0; i < DIMENSION_COUNT; i++) {
            BigDecimal effective = baseWeights[i].multiply(
                    confidenceA[i].min(confidenceB[i]), MATH);
            if (effective.signum() == 0) {
                continue;
            }
            BigDecimal a = valuesA[i];
            BigDecimal b = valuesB[i];
            // Σ w A B  /  Σ w A²  /  Σ w B²
            dot = dot.add(effective.multiply(a, MATH).multiply(b, MATH), MATH);
            normA2 = normA2.add(effective.multiply(a, MATH).multiply(a, MATH), MATH);
            normB2 = normB2.add(effective.multiply(b, MATH).multiply(b, MATH), MATH);
        }

        if (normA2.signum() == 0 || normB2.signum() == 0) {
            return Result.unavailable();
        }

        BigDecimal normA = sqrt(normA2);
        BigDecimal normB = sqrt(normB2);
        if (normA.signum() == 0 || normB.signum() == 0) {
            return Result.unavailable();
        }

        BigDecimal weightedCosine = dot.divide(normA.multiply(normB, MATH), MATH);
        // Numerical guard for floating-point style drift outside [-1, 1].
        if (weightedCosine.compareTo(MIN_VALUE) < 0) {
            weightedCosine = MIN_VALUE;
        } else if (weightedCosine.compareTo(MAX_VALUE) > 0) {
            weightedCosine = MAX_VALUE;
        }

        BigDecimal affinity = weightedCosine
                .add(BigDecimal.ONE, MATH)
                .divide(BigDecimal.valueOf(2), MATH)
                .setScale(RESULT_SCALE, RESULT_ROUNDING);
        BigDecimal cosineScaled = weightedCosine.setScale(RESULT_SCALE, RESULT_ROUNDING);
        return Result.of(cosineScaled, affinity);
    }

    public static BigDecimal[] unitBaseWeights() {
        BigDecimal[] weights = new BigDecimal[DIMENSION_COUNT];
        for (int i = 0; i < DIMENSION_COUNT; i++) {
            weights[i] = BigDecimal.ONE;
        }
        return weights;
    }

    private static BigDecimal sqrt(BigDecimal value) {
        // DECIMAL64 sqrt via double is acceptable for bounded unit vectors; refine with Newton if needed.
        if (value.signum() < 0) {
            throw new IllegalArgumentException("sqrt of negative");
        }
        if (value.signum() == 0) {
            return BigDecimal.ZERO;
        }
        double d = value.doubleValue();
        if (d == 0.0d || Double.isNaN(d) || Double.isInfinite(d)) {
            return BigDecimal.ZERO;
        }
        return BigDecimal.valueOf(Math.sqrt(d)).round(MATH);
    }

    private static void requireVector(
            BigDecimal[] values, String name, BigDecimal min, BigDecimal max) {
        Objects.requireNonNull(values, name);
        if (values.length != DIMENSION_COUNT) {
            throw new IllegalArgumentException(name + " must have length " + DIMENSION_COUNT);
        }
        for (int i = 0; i < DIMENSION_COUNT; i++) {
            BigDecimal v = values[i];
            Objects.requireNonNull(v, name + "[" + i + "]");
            if (v.compareTo(min) < 0 || v.compareTo(max) > 0) {
                throw new IllegalArgumentException(name + "[" + i + "] out of range");
            }
        }
    }

    private static void requireNonNegativeWeights(BigDecimal[] baseWeights) {
        Objects.requireNonNull(baseWeights, "baseWeights");
        if (baseWeights.length != DIMENSION_COUNT) {
            throw new IllegalArgumentException("baseWeights must have length " + DIMENSION_COUNT);
        }
        for (int i = 0; i < DIMENSION_COUNT; i++) {
            BigDecimal w = baseWeights[i];
            Objects.requireNonNull(w, "baseWeights[" + i + "]");
            if (w.signum() < 0) {
                throw new IllegalArgumentException("baseWeights must be non-negative");
            }
        }
    }
}
