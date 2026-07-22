package com.minduel.matchmaking.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

final class InterestSimilarityTest {

    @Test
    void usesOnlyInterestDimensions23To30() {
        for (int d = 1; d <= 32; d++) {
            boolean interest = d >= 23 && d <= 30;
            assertEquals(interest, InterestSimilarity.isInterestDimension(d));
        }
        assertEquals(8, InterestSimilarity.INTEREST_DIMENSION_COUNT);
    }

    @Test
    void returnsZeroWithoutMatchingConsentOnEitherSide() {
        BigDecimal[] a = zeros();
        BigDecimal[] b = zeros();
        // Strong interest overlap — still unused without consent.
        for (int d = 23; d <= 30; d++) {
            a[d - 1] = BigDecimal.ONE;
            b[d - 1] = BigDecimal.ONE;
        }
        assertEquals(0, InterestSimilarity.compute(a, b, false, true).compareTo(zero()));
        assertEquals(0, InterestSimilarity.compute(a, b, true, false).compareTo(zero()));
        assertEquals(0, InterestSimilarity.compute(a, b, false, false).compareTo(zero()));
    }

    @Test
    void identicalConsentedInterestsYieldUnitSimilarity() {
        BigDecimal[] a = zeros();
        BigDecimal[] b = zeros();
        for (int d = 23; d <= 30; d++) {
            a[d - 1] = BigDecimal.ONE;
            b[d - 1] = BigDecimal.ONE;
        }
        // Non-interest dimensions differ — must not affect score.
        a[0] = BigDecimal.ONE;
        b[0] = BigDecimal.ONE.negate();
        BigDecimal score = InterestSimilarity.compute(a, b, true, true);
        assertEquals(0, score.compareTo(bd("1.000000")));
    }

    @Test
    void oppositeConsentedInterestsYieldZeroSimilarity() {
        BigDecimal[] a = zeros();
        BigDecimal[] b = zeros();
        for (int d = 23; d <= 30; d++) {
            a[d - 1] = BigDecimal.ONE;
            b[d - 1] = BigDecimal.ONE.negate();
        }
        assertEquals(0, InterestSimilarity.compute(a, b, true, true).compareTo(zero()));
    }

    @Test
    void zeroInterestNormsReturnZero() {
        assertEquals(0, InterestSimilarity.compute(zeros(), zeros(), true, true).compareTo(zero()));
    }

    @Test
    void rejectsWrongLengthVectors() {
        assertThrows(
                IllegalArgumentException.class,
                () -> InterestSimilarity.compute(
                        new BigDecimal[] {BigDecimal.ONE}, zeros(), true, true));
    }

    private static BigDecimal[] zeros() {
        BigDecimal[] v = new BigDecimal[32];
        Arrays.fill(v, BigDecimal.ZERO);
        return v;
    }

    private static BigDecimal zero() {
        return BigDecimal.ZERO.setScale(6, RoundingMode.HALF_EVEN);
    }

    private static BigDecimal bd(String v) {
        return new BigDecimal(v).setScale(6, RoundingMode.HALF_EVEN);
    }
}
