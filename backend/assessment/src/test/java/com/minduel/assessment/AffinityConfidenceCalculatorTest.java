package com.minduel.assessment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.assessment.application.AffinityConfidenceCalculator;
import com.minduel.assessment.application.AffinityConfidenceCalculator.ConfidenceBreakdown;
import com.minduel.assessment.domain.AffinityConfidence32;
import com.minduel.assessment.domain.AssessmentResponse;
import com.minduel.assessment.domain.ConsistencyPair;
import com.minduel.assessment.domain.ItemWeight;
import com.minduel.assessment.domain.VectorCalculationInput;
import com.minduel.assessment.domain.VectorCalculationInput.OrderedResponse;
import com.minduel.assessment.domain.VectorPrecision;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Package-level confidence coverage (KB §10.5): each blend coefficient, contradictions, missing
 * coverage and [0,1] bounds.
 */
final class AffinityConfidenceCalculatorTest {
    private AffinityConfidenceCalculator calculator;

    @BeforeEach
    void setUp() {
        calculator = new AffinityConfidenceCalculator();
    }

    @Test
    void fullCoefficientsYieldOneWhenAllIngredientsAreOne() {
        // coverage=1, consistency=1, answeredRatio=1, itemQuality=1
        // conf = 0.35+0.30+0.20+0.15 = 1.00
        UUID versionId = UUID.randomUUID();
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        Map<UUID, List<ItemWeight>> weights = Map.of(
                a, List.of(new ItemWeight(a, (short) 1, BigDecimal.ONE)),
                b, List.of(new ItemWeight(b, (short) 1, BigDecimal.ONE)));
        VectorCalculationInput input = VectorCalculationInput.of(
                versionId,
                List.of(
                        OrderedResponse.of(a, 1, AssessmentResponse.ANSWER_POSITIVE),
                        OrderedResponse.of(b, 2, AssessmentResponse.ANSWER_POSITIVE)),
                weights,
                Map.of(a, BigDecimal.ONE, b, BigDecimal.ONE),
                List.of());
        ConfidenceBreakdown breakdown = calculator.calculate(input, 2);
        assertEquals(0, BigDecimal.ONE.setScale(6).compareTo(breakdown.answeredRatio()));
        assertEquals(0, BigDecimal.ONE.setScale(6).compareTo(breakdown.consistency()));
        assertEquals(
                0,
                BigDecimal.ONE
                        .setScale(6)
                        .compareTo(breakdown.coverageByDimension().get(1)));
        assertEquals(
                0,
                BigDecimal.ONE
                        .setScale(6)
                        .compareTo(breakdown.itemQualityByDimension().get(1)));
        assertEquals(
                0, BigDecimal.ONE.setScale(6).compareTo(breakdown.confidence().valueAt(1)));
        assertEquals(0, AffinityConfidenceCalculator.WEIGHT_COVERAGE.compareTo(new BigDecimal("0.35")));
        assertEquals(0, AffinityConfidenceCalculator.WEIGHT_CONSISTENCY.compareTo(new BigDecimal("0.30")));
        assertEquals(0, AffinityConfidenceCalculator.WEIGHT_ANSWERED_RATIO.compareTo(new BigDecimal("0.20")));
        assertEquals(0, AffinityConfidenceCalculator.WEIGHT_ITEM_QUALITY.compareTo(new BigDecimal("0.15")));
    }

    @Test
    void answeredRatioCoefficientAffectsConfidence() {
        UUID versionId = UUID.randomUUID();
        UUID item = UUID.randomUUID();
        VectorCalculationInput input = oneItem(versionId, item, BigDecimal.ONE, BigDecimal.ONE);
        // expected=2 → answered_ratio=0.5; conf = 0.35+0.30+0.20*0.5+0.15 = 0.90
        ConfidenceBreakdown half = calculator.calculate(input, 2);
        assertEquals(0, new BigDecimal("0.500000").compareTo(half.answeredRatio()));
        assertEquals(0, new BigDecimal("0.900000").compareTo(half.confidence().valueAt(1)));
    }

    @Test
    void itemQualityCoefficientUsesWeightedMeanOfContributors() {
        UUID versionId = UUID.randomUUID();
        UUID low = UUID.randomUUID();
        UUID high = UUID.randomUUID();
        Map<UUID, List<ItemWeight>> weights = Map.of(
                low, List.of(new ItemWeight(low, (short) 1, BigDecimal.ONE)),
                high, List.of(new ItemWeight(high, (short) 1, BigDecimal.ONE)));
        VectorCalculationInput input = VectorCalculationInput.of(
                versionId,
                List.of(
                        OrderedResponse.of(low, 1, AssessmentResponse.ANSWER_POSITIVE),
                        OrderedResponse.of(high, 2, AssessmentResponse.ANSWER_POSITIVE)),
                weights,
                Map.of(low, BigDecimal.ZERO, high, BigDecimal.ONE),
                List.of());
        ConfidenceBreakdown breakdown = calculator.calculate(input, 2);
        // item_quality = 0.5; conf = 0.35+0.30+0.20+0.15*0.5 = 0.925
        assertEquals(
                0,
                new BigDecimal("0.500000")
                        .compareTo(breakdown.itemQualityByDimension().get(1)));
        assertEquals(
                0, new BigDecimal("0.925000").compareTo(breakdown.confidence().valueAt(1)));
    }

    @Test
    void contradictionsReduceConsistencyCoefficient() {
        UUID versionId = UUID.randomUUID();
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        Map<UUID, List<ItemWeight>> weights = Map.of(
                a, List.of(new ItemWeight(a, (short) 1, BigDecimal.ONE)),
                b, List.of(new ItemWeight(b, (short) 1, BigDecimal.ONE)));
        ConsistencyPair sameConflict = new ConsistencyPair(UUID.randomUUID(), versionId, a, b, "SAME", BigDecimal.ONE);
        VectorCalculationInput input = VectorCalculationInput.of(
                versionId,
                List.of(
                        OrderedResponse.of(a, 1, AssessmentResponse.ANSWER_POSITIVE),
                        OrderedResponse.of(b, 2, AssessmentResponse.ANSWER_NEGATIVE)),
                weights,
                Map.of(a, BigDecimal.ONE, b, BigDecimal.ONE),
                List.of(sameConflict));
        ConfidenceBreakdown breakdown = calculator.calculate(input, 2);
        assertEquals(0, BigDecimal.ONE.setScale(6).compareTo(breakdown.weightedContradictionRate()));
        assertEquals(0, BigDecimal.ZERO.setScale(6).compareTo(breakdown.consistency()));
        // conf = 0.35*1 + 0 + 0.20 + 0.15 = 0.70
        assertEquals(
                0, new BigDecimal("0.700000").compareTo(breakdown.confidence().valueAt(1)));
    }

    @Test
    void opposedPairContradictionWhenAnswersAgree() {
        UUID versionId = UUID.randomUUID();
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        Map<UUID, List<ItemWeight>> weights = Map.of(
                a, List.of(new ItemWeight(a, (short) 1, BigDecimal.ONE)),
                b, List.of(new ItemWeight(b, (short) 1, BigDecimal.ONE)));
        ConsistencyPair opposed = new ConsistencyPair(UUID.randomUUID(), versionId, a, b, "OPPOSED", BigDecimal.ONE);
        VectorCalculationInput input = VectorCalculationInput.of(
                versionId,
                List.of(
                        OrderedResponse.of(a, 1, AssessmentResponse.ANSWER_POSITIVE),
                        OrderedResponse.of(b, 2, AssessmentResponse.ANSWER_POSITIVE)),
                weights,
                Map.of(a, BigDecimal.ONE, b, BigDecimal.ONE),
                List.of(opposed));
        ConfidenceBreakdown breakdown = calculator.calculate(input, 2);
        assertEquals(0, BigDecimal.ONE.setScale(6).compareTo(breakdown.weightedContradictionRate()));
        assertEquals(0, BigDecimal.ZERO.setScale(6).compareTo(breakdown.consistency()));
    }

    @Test
    void missingCoverageYieldsZeroConfidenceForEmptyDimension() {
        UUID versionId = UUID.randomUUID();
        UUID item = UUID.randomUUID();
        // only dimension 1 has mass
        VectorCalculationInput input = oneItem(versionId, item, BigDecimal.ONE, BigDecimal.ONE);
        AffinityConfidence32 confidence = calculator.calculate(input, 1).confidence();
        assertTrue(confidence.valueAt(1).compareTo(BigDecimal.ZERO) > 0);
        assertEquals(0, VectorPrecision.zeroPersisted().compareTo(confidence.valueAt(2)));
        assertEquals(0, VectorPrecision.zeroPersisted().compareTo(confidence.valueAt(32)));
    }

    @Test
    void partialCoverageReducesCoverageCoefficient() {
        UUID versionId = UUID.randomUUID();
        UUID answered = UUID.randomUUID();
        UUID unanswered = UUID.randomUUID();
        Map<UUID, List<ItemWeight>> weights = new LinkedHashMap<>();
        weights.put(answered, List.of(new ItemWeight(answered, (short) 1, BigDecimal.ONE)));
        weights.put(unanswered, List.of(new ItemWeight(unanswered, (short) 1, BigDecimal.ONE)));
        VectorCalculationInput input = VectorCalculationInput.of(
                versionId,
                List.of(OrderedResponse.of(answered, 1, AssessmentResponse.ANSWER_POSITIVE)),
                weights,
                Map.of(answered, BigDecimal.ONE, unanswered, BigDecimal.ONE),
                List.of());
        ConfidenceBreakdown breakdown = calculator.calculate(input, 2);
        // coverage = 0.5; answered_ratio = 0.5; conf = 0.35*0.5 + 0.30 + 0.20*0.5 + 0.15*1 = 0.725
        assertEquals(
                0,
                new BigDecimal("0.500000")
                        .compareTo(breakdown.coverageByDimension().get(1)));
        assertEquals(
                0, new BigDecimal("0.725000").compareTo(breakdown.confidence().valueAt(1)));
    }

    @Test
    void confidenceBoundsAreUnitIntervalForAllDimensions() {
        UUID versionId = UUID.randomUUID();
        UUID item = UUID.randomUUID();
        AffinityConfidence32 confidence = calculator
                .calculate(oneItem(versionId, item, BigDecimal.ONE, BigDecimal.ONE), 1)
                .confidence();
        for (int d = 1; d <= 32; d++) {
            BigDecimal c = confidence.valueAt(d);
            assertTrue(c.compareTo(BigDecimal.ZERO) >= 0);
            assertTrue(c.compareTo(BigDecimal.ONE) <= 0);
            assertEquals(6, c.scale());
        }
    }

    @Test
    void rejectsNonPositiveExpectedItems() {
        UUID versionId = UUID.randomUUID();
        UUID item = UUID.randomUUID();
        VectorCalculationInput input = oneItem(versionId, item, BigDecimal.ONE, BigDecimal.ONE);
        assertThrows(IllegalArgumentException.class, () -> calculator.calculate(input, 0));
    }

    private static VectorCalculationInput oneItem(UUID versionId, UUID itemId, BigDecimal weight, BigDecimal quality) {
        return VectorCalculationInput.of(
                versionId,
                List.of(OrderedResponse.of(itemId, 1, AssessmentResponse.ANSWER_POSITIVE)),
                Map.of(itemId, List.of(new ItemWeight(itemId, (short) 1, weight))),
                Map.of(itemId, quality),
                List.of());
    }
}
