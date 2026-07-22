package com.minduel.assessment.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

final class AffinityConfidence32Test {

    @Test
    void storesExactlyThirtyTwoImmutableValuesInUnitInterval() {
        List<BigDecimal> source = ramp();
        AffinityConfidence32 confidence = AffinityConfidence32.of(source);
        assertEquals(32, confidence.size());
        assertEquals(0, BigDecimal.ZERO.setScale(6).compareTo(confidence.valueAt(1)));
        assertEquals(0, BigDecimal.ONE.setScale(6).compareTo(confidence.valueAt(32)));
    }

    @Test
    void providesIndexedAccessByDimensionId() {
        List<BigDecimal> values = zeros();
        values.set(3, new BigDecimal("0.350000"));
        AffinityConfidence32 confidence = AffinityConfidence32.of(values);
        assertEquals(0, new BigDecimal("0.350000").compareTo(confidence.valueAt((short) 4)));
        assertEquals(0, BigDecimal.ZERO.setScale(6).compareTo(confidence.valueAt(1)));
    }

    @Test
    void zerosAndOnesFactories() {
        AffinityConfidence32 z = AffinityConfidence32.zeros();
        AffinityConfidence32 o = AffinityConfidence32.ones();
        for (int d = 1; d <= 32; d++) {
            assertEquals(0, BigDecimal.ZERO.setScale(6).compareTo(z.valueAt(d)));
            assertEquals(0, BigDecimal.ONE.setScale(6).compareTo(o.valueAt(d)));
        }
    }

    @Test
    void rejectsWrongLengthAndOutOfRange() {
        assertThrows(IllegalArgumentException.class, () -> AffinityConfidence32.of(List.of(BigDecimal.ONE)));
        List<BigDecimal> negative = zeros();
        negative.set(0, new BigDecimal("-0.01"));
        assertThrows(IllegalArgumentException.class, () -> AffinityConfidence32.of(negative));
        List<BigDecimal> above = zeros();
        above.set(10, new BigDecimal("1.000001"));
        assertThrows(IllegalArgumentException.class, () -> AffinityConfidence32.of(above));
    }

    @Test
    void rejectsInvalidDimensionId() {
        AffinityConfidence32 confidence = AffinityConfidence32.zeros();
        assertThrows(IllegalArgumentException.class, () -> confidence.valueAt(0));
        assertThrows(IllegalArgumentException.class, () -> confidence.valueAt(33));
    }

    @Test
    void defensiveCopiesPreserveImmutability() {
        List<BigDecimal> source = zeros();
        source.set(0, new BigDecimal("0.42"));
        AffinityConfidence32 confidence = AffinityConfidence32.of(source);
        source.set(0, BigDecimal.ONE);
        assertEquals(0, new BigDecimal("0.420000").compareTo(confidence.valueAt(1)));
        BigDecimal[] array = confidence.toArray();
        assertNotSame(array, confidence.toArray());
        array[0] = BigDecimal.ZERO;
        assertEquals(0, new BigDecimal("0.420000").compareTo(confidence.valueAt(1)));
    }

    @Test
    void acceptsBoundaryZeroAndOne() {
        List<BigDecimal> values = zeros();
        values.set(0, BigDecimal.ZERO);
        values.set(1, BigDecimal.ONE);
        AffinityConfidence32 confidence = AffinityConfidence32.of(values);
        assertEquals(0, BigDecimal.ZERO.setScale(6).compareTo(confidence.valueAt(1)));
        assertEquals(0, BigDecimal.ONE.setScale(6).compareTo(confidence.valueAt(2)));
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
            values.add(BigDecimal.valueOf(i / 31.0));
        }
        return values;
    }
}
