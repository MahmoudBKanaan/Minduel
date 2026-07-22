package com.minduel.matchmaking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.application.WeightedCosineSimilarity;
import com.minduel.matchmaking.application.WeightedCosineSimilarity.Result;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

/**
 * Confidence-weighted cosine (KB §11.2): identical / opposite vectors, low confidence, zero norm,
 * numeric precision.
 */
final class WeightedCosineSimilarityTest {

    @Test
    void identicalVectorsWithFullConfidenceYieldUnitAffinity() {
        BigDecimal[] values = filled(BigDecimal.ONE);
        BigDecimal[] conf = filled(BigDecimal.ONE);
        Result result = WeightedCosineSimilarity.compute(values, values, conf, conf);
        assertTrue(result.available());
        assertEquals(0, result.affinitySimilarity().compareTo(bd("1.000000")));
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
        assertEquals(0, result.weightedCosine().compareTo(bd("-1.000000")));
    }

    @Test
    void lowConfidenceDimsAreDownWeighted() {
        BigDecimal[] a = filled(BigDecimal.ZERO);
        BigDecimal[] b = filled(BigDecimal.ZERO);
        a[0] = BigDecimal.ONE;
        b[0] = BigDecimal.ONE;
        a[1] = BigDecimal.ONE;
        b[1] = BigDecimal.ONE.negate();

        BigDecimal[] confA = filled(BigDecimal.ONE);
        BigDecimal[] confB = filled(BigDecimal.ONE);
        // Disagreeing dimension has near-zero shared confidence → negligible weight.
        confA[1] = new BigDecimal("0.01");
        confB[1] = new BigDecimal("0.01");

        Result result = WeightedCosineSimilarity.compute(a, b, confA, confB);
        assertTrue(result.available());
        // Affinity remains high because the only high-confidence dimension agrees.
        assertTrue(result.affinitySimilarity().compareTo(bd("0.900000")) > 0);
    }

    @Test
    void zeroNormWhenAllConfidencesZeroIsUnavailable() {
        Result result = WeightedCosineSimilarity.compute(
                filled(BigDecimal.ONE),
                filled(BigDecimal.ONE),
                filled(BigDecimal.ZERO),
                filled(BigDecimal.ONE));
        assertFalse(result.available());
        assertTrue(result.affinitySimilarityOptional().isEmpty());
    }

    @Test
    void zeroNormWhenAllValuesZeroIsUnavailable() {
        Result result = WeightedCosineSimilarity.compute(
                filled(BigDecimal.ZERO),
                filled(BigDecimal.ONE),
                filled(BigDecimal.ONE),
                filled(BigDecimal.ONE));
        assertFalse(result.available());
    }

    @Test
    void numericPrecisionUsesSixDecimalHalfEvenAffinity() {
        BigDecimal[] a = filled(BigDecimal.ZERO);
        BigDecimal[] b = filled(BigDecimal.ZERO);
        a[0] = new BigDecimal("0.3");
        b[0] = new BigDecimal("0.4");
        a[1] = new BigDecimal("0.5");
        b[1] = new BigDecimal("0.6");
        for (int i = 2; i < 32; i++) {
            a[i] = BigDecimal.ZERO;
            b[i] = BigDecimal.ZERO;
        }
        Result result = WeightedCosineSimilarity.compute(
                a, b, filled(BigDecimal.ONE), filled(BigDecimal.ONE));
        assertTrue(result.available());
        assertEquals(6, result.affinitySimilarity().scale());
        assertEquals(RoundingMode.HALF_EVEN, WeightedCosineSimilarity.RESULT_ROUNDING);
        assertEquals(MathContext.DECIMAL64.getPrecision(), WeightedCosineSimilarity.MATH.getPrecision());
        // Affinity in (0,1) for acute angle.
        assertTrue(result.affinitySimilarity().compareTo(BigDecimal.ZERO) > 0);
        assertTrue(result.affinitySimilarity().compareTo(BigDecimal.ONE) < 0);
    }

    @Test
    void rejectsOutOfRangeValuesAndWrongLength() {
        BigDecimal[] bad = filled(BigDecimal.ONE);
        bad[0] = new BigDecimal("1.5");
        assertThrows(
                IllegalArgumentException.class,
                () -> WeightedCosineSimilarity.compute(
                        bad, filled(BigDecimal.ONE), filled(BigDecimal.ONE), filled(BigDecimal.ONE)));
        assertThrows(
                IllegalArgumentException.class,
                () -> WeightedCosineSimilarity.compute(
                        new BigDecimal[] {BigDecimal.ONE},
                        filled(BigDecimal.ONE),
                        filled(BigDecimal.ONE),
                        filled(BigDecimal.ONE)));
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
