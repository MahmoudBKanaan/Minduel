package com.minduel.assessment.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

final class AffinityVector32Test {

    @Test
    void storesExactlyThirtyTwoImmutableDecimals() {
        List<BigDecimal> source = ramp();
        AffinityVector32 vector = AffinityVector32.of(source);
        assertEquals(32, vector.size());
        assertEquals(AffinityVector32.DIMENSION_COUNT, vector.asList().size());
        assertEquals(0, new BigDecimal("-1.000000").compareTo(vector.valueAt((short) 1)));
        assertEquals(0, new BigDecimal("1.000000").compareTo(vector.valueAt(32)));
    }

    @Test
    void providesIndexedAccessByDimensionId() {
        AffinityVector32 vector = AffinityVector32.zeros();
        List<BigDecimal> values = new ArrayList<>(zeros());
        values.set(0, new BigDecimal("0.5"));
        values.set(31, new BigDecimal("-0.25"));
        vector = AffinityVector32.of(values);

        assertEquals(0, new BigDecimal("0.500000").compareTo(vector.valueAt(1)));
        assertEquals(0, new BigDecimal("-0.250000").compareTo(vector.valueAt((short) 32)));
        assertEquals(0, BigDecimal.ZERO.setScale(6).compareTo(vector.valueAt(16)));
    }

    @Test
    void rejectsWrongLengthAndOutOfRange() {
        assertThrows(IllegalArgumentException.class, () -> AffinityVector32.of(List.of(BigDecimal.ONE)));
        List<BigDecimal> tooHigh = zeros();
        tooHigh.set(0, new BigDecimal("1.000001"));
        assertThrows(IllegalArgumentException.class, () -> AffinityVector32.of(tooHigh));
        List<BigDecimal> tooLow = zeros();
        tooLow.set(5, new BigDecimal("-1.1"));
        assertThrows(IllegalArgumentException.class, () -> AffinityVector32.of(tooLow));
        assertThrows(NullPointerException.class, () -> AffinityVector32.of((List<BigDecimal>) null));
    }

    @Test
    void rejectsInvalidDimensionId() {
        AffinityVector32 vector = AffinityVector32.zeros();
        assertThrows(IllegalArgumentException.class, () -> vector.valueAt(0));
        assertThrows(IllegalArgumentException.class, () -> vector.valueAt(33));
        assertThrows(IllegalArgumentException.class, () -> vector.valueAt((short) 0));
    }

    @Test
    void defensiveCopiesPreserveImmutability() {
        List<BigDecimal> source = zeros();
        source.set(0, new BigDecimal("0.1"));
        AffinityVector32 vector = AffinityVector32.of(source);
        source.set(0, new BigDecimal("0.9"));
        assertEquals(0, new BigDecimal("0.100000").compareTo(vector.valueAt(1)));

        BigDecimal[] array = vector.toArray();
        assertNotSame(array, vector.toArray());
        array[0] = BigDecimal.ONE;
        assertEquals(0, new BigDecimal("0.100000").compareTo(vector.valueAt(1)));
        assertTrue(vector.asList().getFirst().compareTo(new BigDecimal("0.1")) == 0);
    }

    @Test
    void acceptsBoundaryValuesNegativeOneAndOne() {
        List<BigDecimal> values = zeros();
        values.set(0, BigDecimal.ONE.negate());
        values.set(1, BigDecimal.ONE);
        AffinityVector32 vector = AffinityVector32.of(values);
        assertEquals(0, BigDecimal.ONE.negate().setScale(6).compareTo(vector.valueAt(1)));
        assertEquals(0, BigDecimal.ONE.setScale(6).compareTo(vector.valueAt(2)));
    }

    private static List<BigDecimal> zeros() {
        List<BigDecimal> values = new ArrayList<>(32);
        for (int i = 0; i < 32; i++) {
            values.add(BigDecimal.ZERO);
        }
        return values;
    }

    private static List<BigDecimal> ramp() {
        List<BigDecimal> values = new ArrayList<>(32);
        for (int i = 0; i < 32; i++) {
            // Map i=0..31 to [-1, 1]
            double t = (i / 31.0) * 2.0 - 1.0;
            values.add(BigDecimal.valueOf(t));
        }
        return values;
    }
}
