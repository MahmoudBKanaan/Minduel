package com.minduel.matchmaking.application;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Arrays;
import java.util.Objects;

/**
 * Pair centroid for competition recommendation (KB §12.1).
 *
 * <pre>
 * pairCentroid = normalize((vectorA + vectorB) / 2)
 * </pre>
 *
 * <p>Retains confidence context: per-dimension {@code min(confA, confB)} and recommendation weights
 * that are halved when either participant's confidence is below {@code 0.35}.
 */
public final class PairCentroidCalculator {
    public static final int DIMENSION_COUNT = 32;
    public static final MathContext MATH = MathContext.DECIMAL64;
    public static final int SCALE = 6;
    public static final RoundingMode ROUNDING = RoundingMode.HALF_EVEN;

    /** KB §12.1 confidence floor for full recommendation weight. */
    public static final BigDecimal LOW_CONFIDENCE_THRESHOLD = new BigDecimal("0.35");

    public static final BigDecimal LOW_CONFIDENCE_WEIGHT_FACTOR = new BigDecimal("0.5");

    private static final BigDecimal MIN = BigDecimal.ONE.negate();
    private static final BigDecimal MAX = BigDecimal.ONE;

    private PairCentroidCalculator() {}

    /**
     * Pair centroid with retained confidence context for downstream alignment weighting.
     *
     * @param valuesA affinity values A (length 32, each in {@code [-1, 1]})
     * @param valuesB affinity values B
     * @param confidenceA confidences A (length 32, each in {@code [0, 1]})
     * @param confidenceB confidences B
     */
    public static PairCentroid compute(
            BigDecimal[] valuesA, BigDecimal[] valuesB, BigDecimal[] confidenceA, BigDecimal[] confidenceB) {
        requireVector(valuesA, "valuesA", MIN, MAX);
        requireVector(valuesB, "valuesB", MIN, MAX);
        requireVector(confidenceA, "confidenceA", BigDecimal.ZERO, BigDecimal.ONE);
        requireVector(confidenceB, "confidenceB", BigDecimal.ZERO, BigDecimal.ONE);

        BigDecimal[] averaged = new BigDecimal[DIMENSION_COUNT];
        BigDecimal[] minConfidence = new BigDecimal[DIMENSION_COUNT];
        BigDecimal[] recommendationWeights = new BigDecimal[DIMENSION_COUNT];
        BigDecimal sumSquares = BigDecimal.ZERO;

        for (int i = 0; i < DIMENSION_COUNT; i++) {
            BigDecimal mean = valuesA[i].add(valuesB[i], MATH).divide(BigDecimal.valueOf(2), MATH);
            averaged[i] = mean;
            sumSquares = sumSquares.add(mean.multiply(mean, MATH), MATH);

            BigDecimal minConf = confidenceA[i].min(confidenceB[i]);
            minConfidence[i] = minConf.setScale(SCALE, ROUNDING);

            boolean low = confidenceA[i].compareTo(LOW_CONFIDENCE_THRESHOLD) < 0
                    || confidenceB[i].compareTo(LOW_CONFIDENCE_THRESHOLD) < 0;
            recommendationWeights[i] = (low ? LOW_CONFIDENCE_WEIGHT_FACTOR : BigDecimal.ONE).setScale(SCALE, ROUNDING);
        }

        BigDecimal[] centroid = normalize(averaged, sumSquares);
        return new PairCentroid(centroid, minConfidence, recommendationWeights);
    }

    /**
     * Normalized L2 centroid values, per-dimension min confidence, and recommendation weights
     * (1.0 or 0.5).
     */
    public record PairCentroid(BigDecimal[] values, BigDecimal[] minConfidence, BigDecimal[] recommendationWeights) {
        public PairCentroid {
            values = copyRequired(values, "values");
            minConfidence = copyRequired(minConfidence, "minConfidence");
            recommendationWeights = copyRequired(recommendationWeights, "recommendationWeights");
        }

        public BigDecimal valueAt(int dimensionId1Based) {
            requireDim(dimensionId1Based);
            return values[dimensionId1Based - 1];
        }

        public BigDecimal minConfidenceAt(int dimensionId1Based) {
            requireDim(dimensionId1Based);
            return minConfidence[dimensionId1Based - 1];
        }

        public BigDecimal recommendationWeightAt(int dimensionId1Based) {
            requireDim(dimensionId1Based);
            return recommendationWeights[dimensionId1Based - 1];
        }

        @Override
        public BigDecimal[] values() {
            return Arrays.copyOf(values, values.length);
        }

        @Override
        public BigDecimal[] minConfidence() {
            return Arrays.copyOf(minConfidence, minConfidence.length);
        }

        @Override
        public BigDecimal[] recommendationWeights() {
            return Arrays.copyOf(recommendationWeights, recommendationWeights.length);
        }

        private static void requireDim(int dimensionId1Based) {
            if (dimensionId1Based < 1 || dimensionId1Based > DIMENSION_COUNT) {
                throw new IllegalArgumentException("dimensionId must be 1..32");
            }
        }

        private static BigDecimal[] copyRequired(BigDecimal[] src, String name) {
            Objects.requireNonNull(src, name);
            if (src.length != DIMENSION_COUNT) {
                throw new IllegalArgumentException(name + " must have length 32");
            }
            return Arrays.copyOf(src, src.length);
        }
    }

    private static BigDecimal[] normalize(BigDecimal[] averaged, BigDecimal sumSquares) {
        BigDecimal[] out = new BigDecimal[DIMENSION_COUNT];
        if (sumSquares.signum() == 0) {
            Arrays.fill(out, BigDecimal.ZERO.setScale(SCALE, ROUNDING));
            return out;
        }
        double norm = Math.sqrt(sumSquares.doubleValue());
        if (norm == 0.0d || Double.isNaN(norm) || Double.isInfinite(norm)) {
            Arrays.fill(out, BigDecimal.ZERO.setScale(SCALE, ROUNDING));
            return out;
        }
        BigDecimal divisor = BigDecimal.valueOf(norm);
        for (int i = 0; i < DIMENSION_COUNT; i++) {
            out[i] = averaged[i].divide(divisor, MATH).setScale(SCALE, ROUNDING);
            // Clamp numerical drift into [-1, 1].
            if (out[i].compareTo(MIN) < 0) {
                out[i] = MIN.setScale(SCALE, ROUNDING);
            } else if (out[i].compareTo(MAX) > 0) {
                out[i] = MAX.setScale(SCALE, ROUNDING);
            }
        }
        return out;
    }

    private static void requireVector(BigDecimal[] values, String name, BigDecimal min, BigDecimal max) {
        Objects.requireNonNull(values, name);
        if (values.length != DIMENSION_COUNT) {
            throw new IllegalArgumentException(name + " must have length " + DIMENSION_COUNT);
        }
        for (int i = 0; i < DIMENSION_COUNT; i++) {
            BigDecimal v = Objects.requireNonNull(values[i], name + "[" + i + "]");
            if (v.compareTo(min) < 0 || v.compareTo(max) > 0) {
                throw new IllegalArgumentException(name + "[" + i + "] out of range");
            }
        }
    }
}
