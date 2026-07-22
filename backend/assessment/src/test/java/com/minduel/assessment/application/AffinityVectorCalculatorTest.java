package com.minduel.assessment.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.minduel.assessment.domain.AffinityVector32;
import com.minduel.assessment.domain.AssessmentResponse;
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

final class AffinityVectorCalculatorTest {
    private AffinityVectorCalculator calculator;

    @BeforeEach
    void setUp() {
        calculator = new AffinityVectorCalculator();
    }

    @Test
    void calculatesNumeratorOverDenominatorAndClamps() {
        UUID versionId = UUID.randomUUID();
        UUID itemA = UUID.randomUUID();
        UUID itemB = UUID.randomUUID();

        // dim1: w=1 s=+1 and w=1 s=+1 → raw = 1
        // dim2: w=1 s=+1 and w=-1 s=+1 → num=0 den=2 → 0
        List<OrderedResponse> responses = List.of(
                OrderedResponse.of(itemA, 1, AssessmentResponse.ANSWER_POSITIVE),
                OrderedResponse.of(itemB, 2, AssessmentResponse.ANSWER_POSITIVE));
        Map<UUID, List<ItemWeight>> weights = new LinkedHashMap<>();
        weights.put(
                itemA,
                List.of(
                        new ItemWeight(itemA, (short) 1, BigDecimal.ONE),
                        new ItemWeight(itemA, (short) 2, BigDecimal.ONE)));
        weights.put(
                itemB,
                List.of(
                        new ItemWeight(itemB, (short) 1, BigDecimal.ONE),
                        new ItemWeight(itemB, (short) 2, BigDecimal.ONE.negate())));
        Map<UUID, BigDecimal> quality = Map.of(itemA, BigDecimal.ONE, itemB, BigDecimal.ONE);

        VectorCalculationInput input = VectorCalculationInput.of(versionId, responses, weights, quality, List.of());
        AffinityVector32 vector = calculator.calculate(input);

        assertEquals(0, BigDecimal.ONE.setScale(6).compareTo(vector.valueAt(1)));
        assertEquals(0, BigDecimal.ZERO.setScale(6).compareTo(vector.valueAt(2)));
        assertEquals(0, BigDecimal.ZERO.setScale(6).compareTo(vector.valueAt(3)));
    }

    @Test
    void returnsZeroWhenDenominatorIsZero() {
        UUID versionId = UUID.randomUUID();
        UUID item = UUID.randomUUID();
        VectorCalculationInput input = VectorCalculationInput.of(
                versionId,
                List.of(OrderedResponse.of(item, 1, AssessmentResponse.ANSWER_POSITIVE)),
                Map.of(item, List.of(new ItemWeight(item, (short) 5, BigDecimal.ZERO))),
                Map.of(item, BigDecimal.ONE),
                List.of());

        AffinityVector32 vector = calculator.calculate(input);
        for (int d = 1; d <= 32; d++) {
            assertEquals(0, BigDecimal.ZERO.setScale(6).compareTo(vector.valueAt(d)));
        }
    }

    @Test
    void appliesAnswerSignAndClampsToUnitInterval() {
        UUID versionId = UUID.randomUUID();
        UUID item = UUID.randomUUID();
        // Single weight 1 with s=-1 → raw = -1
        VectorCalculationInput negative = VectorCalculationInput.of(
                versionId,
                List.of(OrderedResponse.of(item, 1, AssessmentResponse.ANSWER_NEGATIVE)),
                Map.of(item, List.of(new ItemWeight(item, (short) 1, BigDecimal.ONE))),
                Map.of(item, BigDecimal.ONE),
                List.of());
        assertEquals(
                0,
                BigDecimal.ONE
                        .negate()
                        .setScale(6)
                        .compareTo(calculator.calculate(negative).valueAt(1)));

        // Two aligned strong weights still clamp to [-1,1]
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        VectorCalculationInput strong = VectorCalculationInput.of(
                versionId,
                List.of(
                        OrderedResponse.of(a, 1, AssessmentResponse.ANSWER_POSITIVE),
                        OrderedResponse.of(b, 2, AssessmentResponse.ANSWER_POSITIVE)),
                Map.of(
                        a, List.of(new ItemWeight(a, (short) 1, BigDecimal.ONE)),
                        b, List.of(new ItemWeight(b, (short) 1, BigDecimal.ONE))),
                Map.of(a, BigDecimal.ONE, b, BigDecimal.ONE),
                List.of());
        BigDecimal v = calculator.calculate(strong).valueAt(1);
        assertEquals(0, BigDecimal.ONE.setScale(6).compareTo(v));
        assertTrueInRange(v);
    }

    @Test
    void ignoresUnansweredItemsByUsingOnlyOrderedResponses() {
        UUID versionId = UUID.randomUUID();
        UUID answered = UUID.randomUUID();
        UUID catalogueOnly = UUID.randomUUID();
        Map<UUID, List<ItemWeight>> weights = new LinkedHashMap<>();
        weights.put(answered, List.of(new ItemWeight(answered, (short) 1, BigDecimal.ONE)));
        weights.put(catalogueOnly, List.of(new ItemWeight(catalogueOnly, (short) 1, BigDecimal.ONE)));
        Map<UUID, BigDecimal> quality = Map.of(answered, BigDecimal.ONE, catalogueOnly, BigDecimal.ONE);

        VectorCalculationInput input = VectorCalculationInput.of(
                versionId,
                List.of(OrderedResponse.of(answered, 1, AssessmentResponse.ANSWER_POSITIVE)),
                weights,
                quality,
                List.of());
        // Only answered item contributes: raw = 1
        assertEquals(
                0,
                BigDecimal.ONE.setScale(6).compareTo(calculator.calculate(input).valueAt(1)));
    }

    @Test
    void rejectsNullInputAndInvalidDimension() {
        assertThrows(NullPointerException.class, () -> calculator.calculate(null));
        UUID versionId = UUID.randomUUID();
        UUID item = UUID.randomUUID();
        VectorCalculationInput input = VectorCalculationInput.of(
                versionId,
                List.of(OrderedResponse.of(item, 1, AssessmentResponse.ANSWER_POSITIVE)),
                Map.of(item, List.of(new ItemWeight(item, (short) 1, BigDecimal.ONE))),
                Map.of(item, BigDecimal.ONE),
                List.of());
        assertThrows(IllegalArgumentException.class, () -> calculator.calculateDimension(input, (short) 0));
        assertThrows(IllegalArgumentException.class, () -> calculator.calculateDimension(input, (short) 33));
    }

    private static void assertTrueInRange(BigDecimal v) {
        assertEquals(true, v.compareTo(BigDecimal.ONE.negate()) >= 0 && v.compareTo(BigDecimal.ONE) <= 0);
    }
}
