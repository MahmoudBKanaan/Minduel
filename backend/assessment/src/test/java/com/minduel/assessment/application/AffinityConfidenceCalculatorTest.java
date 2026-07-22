package com.minduel.assessment.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.assessment.application.AffinityConfidenceCalculator.ConfidenceBreakdown;
import com.minduel.assessment.domain.AffinityConfidence32;
import com.minduel.assessment.domain.AssessmentResponse;
import com.minduel.assessment.domain.ConsistencyPair;
import com.minduel.assessment.domain.ItemWeight;
import com.minduel.assessment.domain.VectorCalculationInput;
import com.minduel.assessment.domain.VectorCalculationInput.OrderedResponse;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class AffinityConfidenceCalculatorTest {
    private AffinityConfidenceCalculator calculator;

    @BeforeEach
    void setUp() {
        calculator = new AffinityConfidenceCalculator();
    }

    @Test
    void blendsCoverageConsistencyAnsweredRatioAndItemQuality() {
        UUID versionId = UUID.randomUUID();
        UUID item1 = UUID.randomUUID();
        UUID item2 = UUID.randomUUID();

        // Full catalogue of 2 items both answered for dim1 with equal |w| and quality 1.
        Map<UUID, List<ItemWeight>> weights = new LinkedHashMap<>();
        weights.put(item1, List.of(new ItemWeight(item1, (short) 1, BigDecimal.ONE)));
        weights.put(item2, List.of(new ItemWeight(item2, (short) 1, BigDecimal.ONE)));
        Map<UUID, BigDecimal> quality = Map.of(item1, BigDecimal.ONE, item2, BigDecimal.ONE);
        List<OrderedResponse> responses = List.of(
                OrderedResponse.of(item1, 1, AssessmentResponse.ANSWER_POSITIVE),
                OrderedResponse.of(item2, 2, AssessmentResponse.ANSWER_POSITIVE));

        VectorCalculationInput input = VectorCalculationInput.of(versionId, responses, weights, quality, List.of());
        ConfidenceBreakdown breakdown = calculator.calculate(input, 2);

        // coverage_1=1, consistency=1 (no pairs), answeredRatio=1, itemQuality=1
        // conf = 0.35+0.30+0.20+0.15 = 1.0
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
    }

    @Test
    void consistencyUsesWeightedContradictionRate() {
        UUID versionId = UUID.randomUUID();
        UUID item1 = UUID.randomUUID();
        UUID item2 = UUID.randomUUID();
        Map<UUID, List<ItemWeight>> weights = Map.of(
                item1, List.of(new ItemWeight(item1, (short) 1, BigDecimal.ONE)),
                item2, List.of(new ItemWeight(item2, (short) 1, BigDecimal.ONE)));
        Map<UUID, BigDecimal> quality = Map.of(item1, BigDecimal.ONE, item2, BigDecimal.ONE);
        List<OrderedResponse> responses = List.of(
                OrderedResponse.of(item1, 1, AssessmentResponse.ANSWER_POSITIVE),
                OrderedResponse.of(item2, 2, AssessmentResponse.ANSWER_NEGATIVE));
        ConsistencyPair samePair =
                new ConsistencyPair(UUID.randomUUID(), versionId, item1, item2, "SAME", BigDecimal.ONE);

        VectorCalculationInput input =
                VectorCalculationInput.of(versionId, responses, weights, quality, List.of(samePair));
        ConfidenceBreakdown breakdown = calculator.calculate(input, 2);

        // contradiction rate = 1, consistency = 0
        assertEquals(0, BigDecimal.ONE.setScale(6).compareTo(breakdown.weightedContradictionRate()));
        assertEquals(0, BigDecimal.ZERO.setScale(6).compareTo(breakdown.consistency()));

        // conf = 0.35*1 + 0.30*0 + 0.20*1 + 0.15*1 = 0.70
        assertEquals(
                0, new BigDecimal("0.700000").compareTo(breakdown.confidence().valueAt(1)));
    }

    @Test
    void answeredRatioUsesExpectedItems() {
        UUID versionId = UUID.randomUUID();
        UUID item = UUID.randomUUID();
        VectorCalculationInput input = VectorCalculationInput.of(
                versionId,
                List.of(OrderedResponse.of(item, 1, AssessmentResponse.ANSWER_POSITIVE)),
                Map.of(item, List.of(new ItemWeight(item, (short) 1, BigDecimal.ONE))),
                Map.of(item, BigDecimal.ONE),
                List.of());
        ConfidenceBreakdown half = calculator.calculate(input, 2);
        assertEquals(0, new BigDecimal("0.500000").compareTo(half.answeredRatio()));

        // conf = 0.35*1 + 0.30*1 + 0.20*0.5 + 0.15*1 = 0.90
        assertEquals(0, new BigDecimal("0.900000").compareTo(half.confidence().valueAt(1)));
    }

    @Test
    void zeroCatalogueWeightYieldsZeroConfidenceForDimension() {
        UUID versionId = UUID.randomUUID();
        UUID item = UUID.randomUUID();
        // Only dim 1 has weight; dim 2 catalogue abs = 0
        VectorCalculationInput input = VectorCalculationInput.of(
                versionId,
                List.of(OrderedResponse.of(item, 1, AssessmentResponse.ANSWER_POSITIVE)),
                Map.of(item, List.of(new ItemWeight(item, (short) 1, BigDecimal.ONE))),
                Map.of(item, BigDecimal.ONE),
                List.of());
        AffinityConfidence32 confidence = calculator.calculate(input);
        assertEquals(0, BigDecimal.ZERO.setScale(6).compareTo(confidence.valueAt(2)));
        assertTrue(confidence.valueAt(1).compareTo(BigDecimal.ZERO) > 0);
    }

    @Test
    void clampsConfidenceToUnitInterval() {
        UUID versionId = UUID.randomUUID();
        UUID item = UUID.randomUUID();
        VectorCalculationInput input = VectorCalculationInput.of(
                versionId,
                List.of(OrderedResponse.of(item, 1, AssessmentResponse.ANSWER_POSITIVE)),
                Map.of(item, List.of(new ItemWeight(item, (short) 1, BigDecimal.ONE))),
                Map.of(item, BigDecimal.ONE),
                List.of());
        ConfidenceBreakdown full = calculator.calculate(input, 1);
        for (int d = 1; d <= 32; d++) {
            BigDecimal c = full.confidence().valueAt(d);
            assertTrue(c.compareTo(BigDecimal.ZERO) >= 0);
            assertTrue(c.compareTo(BigDecimal.ONE) <= 0);
        }
        // expected=1, all ingredients 1 for dim1 → conf 1.0
        assertEquals(0, BigDecimal.ONE.setScale(6).compareTo(full.confidence().valueAt(1)));
    }

    @Test
    void weightedItemQualityUsesAnsweredAbsoluteWeights() {
        UUID versionId = UUID.randomUUID();
        UUID lowQ = UUID.randomUUID();
        UUID highQ = UUID.randomUUID();
        Map<UUID, List<ItemWeight>> weights = Map.of(
                lowQ, List.of(new ItemWeight(lowQ, (short) 1, BigDecimal.ONE)),
                highQ, List.of(new ItemWeight(highQ, (short) 1, BigDecimal.ONE)));
        Map<UUID, BigDecimal> quality = Map.of(lowQ, new BigDecimal("0.0"), highQ, new BigDecimal("1.0"));
        List<OrderedResponse> responses = List.of(
                OrderedResponse.of(lowQ, 1, AssessmentResponse.ANSWER_POSITIVE),
                OrderedResponse.of(highQ, 2, AssessmentResponse.ANSWER_POSITIVE));
        ConfidenceBreakdown breakdown =
                calculator.calculate(VectorCalculationInput.of(versionId, responses, weights, quality, List.of()), 2);
        // item_quality_1 = (1*0 + 1*1) / 2 = 0.5
        assertEquals(
                0,
                new BigDecimal("0.500000")
                        .compareTo(breakdown.itemQualityByDimension().get(1)));
        // conf = 0.35 + 0.30 + 0.20 + 0.15*0.5 = 0.925
        assertEquals(
                0, new BigDecimal("0.925000").compareTo(breakdown.confidence().valueAt(1)));
    }

    @Test
    void rejectsInvalidExpectedItems() {
        UUID versionId = UUID.randomUUID();
        UUID item = UUID.randomUUID();
        VectorCalculationInput input = VectorCalculationInput.of(
                versionId,
                List.of(OrderedResponse.of(item, 1, AssessmentResponse.ANSWER_POSITIVE)),
                Map.of(item, List.of(new ItemWeight(item, (short) 1, BigDecimal.ONE))),
                Map.of(item, BigDecimal.ONE),
                List.of());
        assertThrows(IllegalArgumentException.class, () -> calculator.calculate(input, 0));
        assertThrows(NullPointerException.class, () -> calculator.calculate(null));
    }
}
