package com.minduel.progression.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("1319 Experience value object")
final class ExperienceTest {

    @Test
    void acceptsScaleTwoInRange() {
        assertEquals(new BigDecimal("0.00"), Experience.zero().value());
        assertEquals(new BigDecimal("12.50"), Experience.of("12.50").value());
        assertEquals(
                new BigDecimal("1000.00"),
                Experience.of(new BigDecimal("1000.00")).value());
        assertEquals(2, Experience.of("1.00").value().scale());
    }

    @ParameterizedTest
    @ValueSource(strings = {"-0.01", "1000.01", "1001.00", "-1.00"})
    void rejectsOutOfRange(String raw) {
        assertThrows(IllegalArgumentException.class, () -> Experience.of(raw));
    }

    @Test
    void rejectsNonScaleTwoFractions() {
        assertThrows(IllegalArgumentException.class, () -> Experience.of(new BigDecimal("1.001")));
        assertThrows(IllegalArgumentException.class, () -> Experience.of("12.345"));
    }

    @Test
    void addExactSucceedsWithinCap() {
        Experience sum = Experience.of("10.00").addExact(Experience.of("0.50"));
        assertEquals(Experience.of("10.50"), sum);
    }

    @Test
    void addExactRejectsOverflow() {
        assertThrows(
                IllegalArgumentException.class, () -> Experience.of("999.50").addExact(Experience.of("1.00")));
    }

    @Test
    void addClampedCapsAtOneThousand() {
        Experience capped = Experience.of("999.50").addClamped(Experience.of("1.00"));
        assertEquals(Experience.of("1000.00"), capped);
        assertTrue(capped.isAtCap());
    }

    @Test
    void clampedDeltaRespectsRemainingRoom() {
        Experience previous = Experience.of("999.70");
        Experience gain = Experience.of("0.80");
        Experience applied = previous.clampedDelta(gain);
        assertEquals(Experience.of("0.30"), applied);
        assertEquals(Experience.of("1000.00"), previous.addExact(applied));
    }

    @Test
    void remainingToCapAtBoundaries() {
        assertEquals(Experience.of("1000.00"), Experience.zero().remainingToCap());
        assertEquals(Experience.zero(), Experience.of("1000.00").remainingToCap());
        assertFalse(Experience.of("0.01").isZero());
    }

    @Test
    void equalityUsesNumericCompare() {
        assertEquals(Experience.of("1.00"), Experience.of(new BigDecimal("1.0").setScale(2)));
        assertEquals(Experience.of("1.00").hashCode(), Experience.of("1.00").hashCode());
    }
}
