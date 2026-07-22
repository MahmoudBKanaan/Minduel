package com.minduel.assessment.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class AssessmentItemTest {

    @Test
    void modelsStableIdOrdinalReverseKeyQualityAndThirtyTwoSignedWeights() {
        UUID id = UUID.randomUUID();
        UUID versionId = UUID.randomUUID();
        List<BigDecimal> weights = fullWeights();
        AssessmentItem item = AssessmentItem.withWeights(
                AssessmentItem.metadata(
                        id, versionId, "item.stable.01", 7, true, new BigDecimal("0.85000"), "DRAFT"),
                weights);

        assertEquals(id, item.id());
        assertEquals("item.stable.01", item.stableId());
        assertEquals(7, item.ordinal());
        assertTrue(item.reverseKey());
        assertEquals(0, new BigDecimal("0.85000").compareTo(item.qualityCoefficient()));
        assertTrue(item.hasFullWeightVector());
        assertEquals(AssessmentItem.DIMENSION_COUNT, item.signedWeights().size());
        assertEquals(0, BigDecimal.ONE.negate().compareTo(item.weightForDimension(1)));
        assertEquals(0, BigDecimal.ONE.compareTo(item.weightForDimension(32)));
    }

    @Test
    void activeItemsRequireFullWeightVector() {
        assertThrows(
                IllegalArgumentException.class,
                () -> AssessmentItem.metadata(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "item.x",
                        1,
                        false,
                        BigDecimal.ONE,
                        "ACTIVE"));
        AssessmentItem active = AssessmentItem.withWeights(
                AssessmentItem.metadata(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "item.y",
                        1,
                        false,
                        BigDecimal.ONE,
                        "DRAFT"),
                fullWeights());
        AssessmentItem activated = AssessmentItem.withWeights(
                AssessmentItem.metadata(
                        active.id(),
                        active.assessmentVersionId(),
                        active.stableKey(),
                        active.ordinal(),
                        active.reverseKey(),
                        active.itemQuality(),
                        "ACTIVE"),
                active.signedWeights());
        assertEquals("ACTIVE", activated.lifecycle());
        assertTrue(activated.hasFullWeightVector());
    }

    @Test
    void rejectsInvalidOrdinalQualityAndWeightRanges() {
        assertThrows(
                IllegalArgumentException.class,
                () -> AssessmentItem.metadata(
                        UUID.randomUUID(), UUID.randomUUID(), "k", 0, false, BigDecimal.ONE, "DRAFT"));
        assertThrows(
                IllegalArgumentException.class,
                () -> AssessmentItem.metadata(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "k",
                        1,
                        false,
                        new BigDecimal("1.1"),
                        "DRAFT"));
        List<BigDecimal> bad = fullWeights();
        bad = new ArrayList<>(bad);
        bad.set(0, new BigDecimal("1.5"));
        List<BigDecimal> finalBad = bad;
        assertThrows(
                IllegalArgumentException.class,
                () -> AssessmentItem.withWeights(
                        AssessmentItem.metadata(
                                UUID.randomUUID(),
                                UUID.randomUUID(),
                                "k",
                                1,
                                false,
                                BigDecimal.ONE,
                                "DRAFT"),
                        finalBad));
        assertFalse(AssessmentItem.metadata(
                        UUID.randomUUID(), UUID.randomUUID(), "k", 1, false, BigDecimal.ZERO, "DRAFT")
                .hasFullWeightVector());
    }

    private static List<BigDecimal> fullWeights() {
        List<BigDecimal> weights = new ArrayList<>(32);
        for (int i = 0; i < 32; i++) {
            weights.add(i == 0 ? BigDecimal.ONE.negate() : (i == 31 ? BigDecimal.ONE : BigDecimal.ZERO));
        }
        return weights;
    }
}
