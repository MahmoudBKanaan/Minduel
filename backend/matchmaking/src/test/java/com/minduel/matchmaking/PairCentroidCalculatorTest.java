package com.minduel.matchmaking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.application.PairCentroidCalculator;
import com.minduel.matchmaking.application.PairCentroidCalculator.PairCentroid;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

/**
 * Pair centroid normalisation and zero-vector handling (KB §12.1).
 */
final class PairCentroidCalculatorTest {

    @Test
    void normalisesNonZeroAverageToUnitLength() {
        BigDecimal[] a = filled(BigDecimal.ONE);
        BigDecimal[] b = filled(new BigDecimal("0.5"));
        PairCentroid centroid = PairCentroidCalculator.compute(
                a, b, filled(BigDecimal.ONE), filled(BigDecimal.ONE));
        double sumSq = 0;
        for (BigDecimal v : centroid.values()) {
            sumSq += v.doubleValue() * v.doubleValue();
        }
        assertEquals(1.0, sumSq, 1e-3);
        for (BigDecimal v : centroid.values()) {
            assertTrue(v.compareTo(BigDecimal.ZERO) > 0);
            assertTrue(v.compareTo(BigDecimal.ONE) <= 0);
        }
    }

    @Test
    void identicalUnitVectorsProduceEqualNormalisedComponents() {
        BigDecimal[] ones = filled(BigDecimal.ONE);
        PairCentroid centroid = PairCentroidCalculator.compute(
                ones, ones, filled(BigDecimal.ONE), filled(BigDecimal.ONE));
        BigDecimal first = centroid.values()[0];
        for (BigDecimal v : centroid.values()) {
            assertEquals(0, v.compareTo(first));
        }
        double expected = 1.0 / Math.sqrt(32);
        assertEquals(expected, first.doubleValue(), 1e-4);
    }

    @Test
    void oppositeVectorsAverageToZeroCentroid() {
        PairCentroid centroid = PairCentroidCalculator.compute(
                filled(BigDecimal.ONE),
                filled(BigDecimal.ONE.negate()),
                filled(BigDecimal.ONE),
                filled(BigDecimal.ONE));
        for (BigDecimal v : centroid.values()) {
            assertEquals(0, v.compareTo(BigDecimal.ZERO.setScale(6, RoundingMode.HALF_EVEN)));
        }
    }

    @Test
    void allZeroVectorsRemainZeroAfterNormalise() {
        PairCentroid centroid = PairCentroidCalculator.compute(
                filled(BigDecimal.ZERO),
                filled(BigDecimal.ZERO),
                filled(BigDecimal.ONE),
                filled(BigDecimal.ONE));
        for (BigDecimal v : centroid.values()) {
            assertEquals(0, v.signum());
        }
    }

    @Test
    void retainsConfidenceContextOnZeroAndNonZeroCentroids() {
        BigDecimal[] confA = filled(new BigDecimal("0.9"));
        BigDecimal[] confB = filled(new BigDecimal("0.2"));
        PairCentroid zero = PairCentroidCalculator.compute(
                filled(BigDecimal.ZERO), filled(BigDecimal.ZERO), confA, confB);
        assertEquals(0, zero.minConfidenceAt(1).compareTo(bd("0.200000")));
        assertEquals(0, zero.recommendationWeightAt(1).compareTo(bd("0.500000")));

        PairCentroid nonZero = PairCentroidCalculator.compute(
                filled(BigDecimal.ONE), filled(BigDecimal.ONE), confA, confB);
        assertEquals(0, nonZero.minConfidenceAt(1).compareTo(bd("0.200000")));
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
