package com.minduel.matchmaking.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.application.PairCentroidCalculator.PairCentroid;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

final class PairCentroidCalculatorTest {

    @Test
    void averagesAndNormalisesIdenticalVectors() {
        BigDecimal[] a = filled(BigDecimal.ONE);
        BigDecimal[] conf = filled(BigDecimal.ONE);
        PairCentroid centroid = PairCentroidCalculator.compute(a, a, conf, conf);
        // normalize(ones) is unit vector in positive orthant.
        double sumSq = 0;
        for (BigDecimal v : centroid.values()) {
            sumSq += v.doubleValue() * v.doubleValue();
        }
        assertEquals(1.0, sumSq, 1e-4);
        for (BigDecimal v : centroid.values()) {
            assertTrue(v.compareTo(BigDecimal.ZERO) > 0);
        }
    }

    @Test
    void averagesOppositeVectorsTowardZeroThenNormaliseHandlesZero() {
        BigDecimal[] a = filled(BigDecimal.ONE);
        BigDecimal[] b = filled(BigDecimal.ONE.negate());
        PairCentroid centroid = PairCentroidCalculator.compute(
                a, b, filled(BigDecimal.ONE), filled(BigDecimal.ONE));
        for (BigDecimal v : centroid.values()) {
            assertEquals(0, v.compareTo(BigDecimal.ZERO.setScale(6, RoundingMode.HALF_EVEN)));
        }
    }

    @Test
    void retainsMinConfidenceContext() {
        BigDecimal[] values = filled(new BigDecimal("0.5"));
        BigDecimal[] confA = filled(new BigDecimal("0.9"));
        BigDecimal[] confB = filled(new BigDecimal("0.4"));
        confB[0] = new BigDecimal("0.2");
        PairCentroid centroid = PairCentroidCalculator.compute(values, values, confA, confB);
        assertEquals(0, centroid.minConfidenceAt(1).compareTo(bd("0.200000")));
        assertEquals(0, centroid.minConfidenceAt(2).compareTo(bd("0.400000")));
    }

    @Test
    void halvesRecommendationWeightWhenEitherConfidenceBelow035() {
        BigDecimal[] values = filled(new BigDecimal("0.5"));
        BigDecimal[] confA = filled(BigDecimal.ONE);
        BigDecimal[] confB = filled(BigDecimal.ONE);
        confA[0] = new BigDecimal("0.34"); // below 0.35
        confB[1] = new BigDecimal("0.10");
        PairCentroid centroid = PairCentroidCalculator.compute(values, values, confA, confB);
        assertEquals(0, centroid.recommendationWeightAt(1).compareTo(bd("0.500000")));
        assertEquals(0, centroid.recommendationWeightAt(2).compareTo(bd("0.500000")));
        assertEquals(0, centroid.recommendationWeightAt(3).compareTo(bd("1.000000")));
    }

    @Test
    void rejectsInvalidLengthsAndRanges() {
        assertThrows(
                IllegalArgumentException.class,
                () -> PairCentroidCalculator.compute(
                        new BigDecimal[] {BigDecimal.ONE},
                        filled(BigDecimal.ONE),
                        filled(BigDecimal.ONE),
                        filled(BigDecimal.ONE)));
        BigDecimal[] bad = filled(BigDecimal.ONE);
        bad[0] = new BigDecimal("1.5");
        assertThrows(
                IllegalArgumentException.class,
                () -> PairCentroidCalculator.compute(
                        bad, filled(BigDecimal.ONE), filled(BigDecimal.ONE), filled(BigDecimal.ONE)));
    }

    private static BigDecimal[] filled(BigDecimal v) {
        BigDecimal[] a = new BigDecimal[32];
        Arrays.fill(a, v);
        return a;
    }

    private static BigDecimal bd(String v) {
        return new BigDecimal(v).setScale(6, RoundingMode.HALF_EVEN);
    }
}
