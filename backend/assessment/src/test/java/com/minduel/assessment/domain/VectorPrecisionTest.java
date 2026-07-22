package com.minduel.assessment.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import org.junit.jupiter.api.Test;

final class VectorPrecisionTest {

    @Test
    void intermediateIsDecimal64() {
        assertSame(MathContext.DECIMAL64, VectorPrecision.INTERMEDIATE);
        assertEquals(16, VectorPrecision.INTERMEDIATE.getPrecision());
        assertEquals(RoundingMode.HALF_EVEN, VectorPrecision.INTERMEDIATE.getRoundingMode());
    }

    @Test
    void persistedUsesSixDecimalsHalfEven() {
        assertEquals(6, VectorPrecision.PERSISTED_SCALE);
        assertEquals(RoundingMode.HALF_EVEN, VectorPrecision.PERSISTED_ROUNDING);

        // Banker's rounding at scale 6: half toward even
        assertEquals(
                new BigDecimal("0.123456"),
                VectorPrecision.toPersisted(new BigDecimal("0.1234565")));
        assertEquals(
                new BigDecimal("0.123458"),
                VectorPrecision.toPersisted(new BigDecimal("0.1234575")));
        assertEquals(
                new BigDecimal("1.000000"),
                VectorPrecision.toPersisted(BigDecimal.ONE));
        assertEquals(VectorPrecision.zeroPersisted(), VectorPrecision.toPersisted(BigDecimal.ZERO));
    }

    @Test
    void domainTypesApplyPersistedRounding() {
        AffinityVector32 vector = AffinityVector32.of(fill(new BigDecimal("0.1234565")));
        assertEquals(0, new BigDecimal("0.123456").compareTo(vector.valueAt(1)));

        AffinityConfidence32 confidence = AffinityConfidence32.of(fill(new BigDecimal("0.1234575")));
        assertEquals(0, new BigDecimal("0.123458").compareTo(confidence.valueAt(1)));
    }

    private static java.util.List<BigDecimal> fill(BigDecimal value) {
        java.util.List<BigDecimal> list = new java.util.ArrayList<>(32);
        for (int i = 0; i < 32; i++) {
            list.add(value);
        }
        return list;
    }
}
