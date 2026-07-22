package com.minduel.matchmaking.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.application.WeightedCosineSimilarity.Result;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

final class WeightedCosineSimilarityTest {

    @Test
    void identicalVectorsWithFullConfidenceYieldUnitAffinity() {
        BigDecimal[] values = filled(BigDecimal.ONE);
        BigDecimal[] conf = filled(BigDecimal.ONE);
        Result result = WeightedCosineSimilarity.compute(values, values, conf, conf);
        assertTrue(result.available());
        assertEquals(
                0,
                result.affinitySimilarity().compareTo(bd("1.000000")));
        assertEquals(0, result.weightedCosine().compareTo(bd("1.000000")));
    }

    @Test
    void oppositeVectorsYieldZeroAffinity() {
        BigDecimal[] a = filled(BigDecimal.ONE);
        BigDecimal[] b = filled(BigDecimal.ONE.negate());
        BigDecimal[] conf = filled(BigDecimal.ONE);
        Result result = WeightedCosineSimilarity.compute(a, b, conf, conf);
        assertTrue(result.available());
        assertEquals(0, result.affinitySimilarity().compareTo(bd("0.000000")));
    }

    @Test
    void returnsUnavailableWhenEitherWeightedNormIsZero() {
        BigDecimal[] values = filled(BigDecimal.ONE);
        BigDecimal[] zeroConf = filled(BigDecimal.ZERO);
        BigDecimal[] fullConf = filled(BigDecimal.ONE);

        Result noConf = WeightedCosineSimilarity.compute(values, values, zeroConf, fullConf);
        assertFalse(noConf.available());
        assertTrue(noConf.affinitySimilarityOptional().isEmpty());

        BigDecimal[] zeros = filled(BigDecimal.ZERO);
        Result zeroValues = WeightedCosineSimilarity.compute(zeros, values, fullConf, fullConf);
        assertFalse(zeroValues.available());
    }

    @Test
    void confidenceWeightsDownUncertainDimensions() {
        BigDecimal[] a = filled(BigDecimal.ZERO);
        BigDecimal[] b = filled(BigDecimal.ZERO);
        a[0] = BigDecimal.ONE;
        b[0] = BigDecimal.ONE;
        a[1] = BigDecimal.ONE;
        b[1] = BigDecimal.ONE.negate();

        BigDecimal[] confA = filled(BigDecimal.ONE);
        BigDecimal[] confB = filled(BigDecimal.ONE);
        // Zero confidence on disagreeing dimension → effective weight 0 there.
        confA[1] = BigDecimal.ZERO;
        confB[1] = BigDecimal.ZERO;

        Result result = WeightedCosineSimilarity.compute(a, b, confA, confB);
        assertTrue(result.available());
        assertEquals(0, result.affinitySimilarity().compareTo(bd("1.000000")));
    }

    @Test
    void requiresExactly32DimensionsInRange() {
        assertThrows(
                IllegalArgumentException.class,
                () -> WeightedCosineSimilarity.compute(
                        new BigDecimal[] {BigDecimal.ONE},
                        filled(BigDecimal.ONE),
                        filled(BigDecimal.ONE),
                        filled(BigDecimal.ONE)));
        BigDecimal[] bad = filled(BigDecimal.ONE);
        bad[0] = bd("1.5");
        assertThrows(
                IllegalArgumentException.class,
                () -> WeightedCosineSimilarity.compute(
                        bad, filled(BigDecimal.ONE), filled(BigDecimal.ONE), filled(BigDecimal.ONE)));
    }

    @Test
    void baseWeightsMustBeNonNegative() {
        BigDecimal[] weights = WeightedCosineSimilarity.unitBaseWeights();
        weights[0] = bd("-0.1");
        assertThrows(
                IllegalArgumentException.class,
                () -> WeightedCosineSimilarity.compute(
                        filled(BigDecimal.ONE),
                        filled(BigDecimal.ONE),
                        filled(BigDecimal.ONE),
                        filled(BigDecimal.ONE),
                        weights));
    }

    private static BigDecimal[] filled(BigDecimal value) {
        BigDecimal[] arr = new BigDecimal[WeightedCosineSimilarity.DIMENSION_COUNT];
        Arrays.fill(arr, value);
        return arr;
    }

    private static BigDecimal bd(String v) {
        return new BigDecimal(v).setScale(6, RoundingMode.HALF_EVEN);
    }
}
