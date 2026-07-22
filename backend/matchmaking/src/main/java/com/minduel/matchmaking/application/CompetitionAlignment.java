package com.minduel.matchmaking.application;

import com.minduel.matchmaking.application.PairCentroidCalculator.PairCentroid;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Objects;
import java.util.Optional;

/**
 * Cosine alignment of the pair centroid to a competition affinity vector (KB §12.1–§12.2).
 *
 * <p>Dimension contribution is halved when either participant's confidence on that dimension is
 * below {@code 0.35} (via centroid recommendation weights or explicit confidences).
 */
public final class CompetitionAlignment {
    public static final int DIMENSION_COUNT = 32;
    public static final MathContext MATH = MathContext.DECIMAL64;
    public static final int SCALE = 6;
    public static final RoundingMode ROUNDING = RoundingMode.HALF_EVEN;
    public static final BigDecimal LOW_CONFIDENCE_THRESHOLD =
            PairCentroidCalculator.LOW_CONFIDENCE_THRESHOLD;

    private static final BigDecimal MIN = BigDecimal.ONE.negate();
    private static final BigDecimal MAX = BigDecimal.ONE;

    private CompetitionAlignment() {}

    public record AlignmentResult(boolean available, BigDecimal cosine, BigDecimal unitIntervalScore) {
        public AlignmentResult {
            if (available) {
                Objects.requireNonNull(cosine, "cosine");
                Objects.requireNonNull(unitIntervalScore, "unitIntervalScore");
            } else {
                cosine = null;
                unitIntervalScore = null;
            }
        }

        public static AlignmentResult unavailable() {
            return new AlignmentResult(false, null, null);
        }

        public Optional<BigDecimal> unitIntervalOptional() {
            return available ? Optional.of(unitIntervalScore) : Optional.empty();
        }
    }

    /**
     * Weighted cosine between pair centroid and competition vector using recommendation weights
     * already encoding the 0.35 confidence rule.
     */
    public static AlignmentResult align(PairCentroid pairCentroid, BigDecimal[] competitionVector) {
        Objects.requireNonNull(pairCentroid, "pairCentroid");
        requireCompetitionVector(competitionVector);
        return weightedCosine(
                pairCentroid.values(), competitionVector, pairCentroid.recommendationWeights());
    }

    /**
     * Weighted cosine using raw participant confidences: weight_k = 0.5 when either conf &lt; 0.35,
     * else 1.0.
     */
    public static AlignmentResult align(
            BigDecimal[] pairCentroidValues,
            BigDecimal[] competitionVector,
            BigDecimal[] confidenceA,
            BigDecimal[] confidenceB) {
        requireAffinity(pairCentroidValues, "pairCentroidValues");
        requireCompetitionVector(competitionVector);
        requireConfidence(confidenceA, "confidenceA");
        requireConfidence(confidenceB, "confidenceB");

        BigDecimal[] weights = new BigDecimal[DIMENSION_COUNT];
        for (int i = 0; i < DIMENSION_COUNT; i++) {
            boolean low = confidenceA[i].compareTo(LOW_CONFIDENCE_THRESHOLD) < 0
                    || confidenceB[i].compareTo(LOW_CONFIDENCE_THRESHOLD) < 0;
            weights[i] = low ? PairCentroidCalculator.LOW_CONFIDENCE_WEIGHT_FACTOR : BigDecimal.ONE;
        }
        return weightedCosine(pairCentroidValues, competitionVector, weights);
    }

    private static AlignmentResult weightedCosine(
            BigDecimal[] centroid, BigDecimal[] competition, BigDecimal[] weights) {
        // Σ w c k / (sqrt(Σ w c²) × sqrt(Σ w k²)); w is 0.5 when either conf < 0.35.
        BigDecimal dot = BigDecimal.ZERO;
        BigDecimal nC = BigDecimal.ZERO;
        BigDecimal nK = BigDecimal.ZERO;
        for (int i = 0; i < DIMENSION_COUNT; i++) {
            BigDecimal w = weights[i];
            if (w.signum() == 0) {
                continue;
            }
            BigDecimal c = centroid[i];
            BigDecimal k = competition[i];
            dot = dot.add(w.multiply(c, MATH).multiply(k, MATH), MATH);
            nC = nC.add(w.multiply(c, MATH).multiply(c, MATH), MATH);
            nK = nK.add(w.multiply(k, MATH).multiply(k, MATH), MATH);
        }

        if (nC.signum() == 0 || nK.signum() == 0) {
            return AlignmentResult.unavailable();
        }
        double nc = Math.sqrt(nC.doubleValue());
        double nk = Math.sqrt(nK.doubleValue());
        if (nc == 0.0d || nk == 0.0d) {
            return AlignmentResult.unavailable();
        }
        BigDecimal cosine = dot.divide(BigDecimal.valueOf(nc * nk), MATH);
        if (cosine.compareTo(MIN) < 0) {
            cosine = MIN;
        } else if (cosine.compareTo(MAX) > 0) {
            cosine = MAX;
        }
        BigDecimal unit = cosine.add(BigDecimal.ONE, MATH)
                .divide(BigDecimal.valueOf(2), MATH)
                .setScale(SCALE, ROUNDING);
        return new AlignmentResult(true, cosine.setScale(SCALE, ROUNDING), unit);
    }

    private static void requireCompetitionVector(BigDecimal[] competitionVector) {
        requireAffinity(competitionVector, "competitionVector");
    }

    private static void requireAffinity(BigDecimal[] values, String name) {
        Objects.requireNonNull(values, name);
        if (values.length != DIMENSION_COUNT) {
            throw new IllegalArgumentException(name + " must have length 32");
        }
        for (int i = 0; i < DIMENSION_COUNT; i++) {
            BigDecimal v = Objects.requireNonNull(values[i], name + "[" + i + "]");
            if (v.compareTo(MIN) < 0 || v.compareTo(MAX) > 0) {
                throw new IllegalArgumentException(name + "[" + i + "] out of range");
            }
        }
    }

    private static void requireConfidence(BigDecimal[] values, String name) {
        Objects.requireNonNull(values, name);
        if (values.length != DIMENSION_COUNT) {
            throw new IllegalArgumentException(name + " must have length 32");
        }
        for (int i = 0; i < DIMENSION_COUNT; i++) {
            BigDecimal v = Objects.requireNonNull(values[i], name + "[" + i + "]");
            if (v.compareTo(BigDecimal.ZERO) < 0 || v.compareTo(BigDecimal.ONE) > 0) {
                throw new IllegalArgumentException(name + "[" + i + "] out of range");
            }
        }
    }
}
