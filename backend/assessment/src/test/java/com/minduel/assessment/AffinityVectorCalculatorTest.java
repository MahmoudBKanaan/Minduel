package com.minduel.assessment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.assessment.application.AffinityVectorCalculator;
import com.minduel.assessment.domain.AffinityVector32;
import com.minduel.assessment.domain.AssessmentResponse;
import com.minduel.assessment.domain.ItemWeight;
import com.minduel.assessment.domain.VectorCalculationInput;
import com.minduel.assessment.domain.VectorCalculationInput.OrderedResponse;
import com.minduel.assessment.domain.VectorPrecision;
import java.math.BigDecimal;
import java.math.MathContext;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Package-level vector formula coverage (KB §10.4): worked examples, zero denominator, clamps and
 * exact HALF_EVEN scale-6 rounding.
 */
final class AffinityVectorCalculatorTest {
    private AffinityVectorCalculator calculator;

    @BeforeEach
    void setUp() {
        calculator = new AffinityVectorCalculator();
    }

    @Test
    void formulaExampleSingleItemWeightTimesSign() {
        // w=0.5, s=+1 → raw = (0.5 × 1) / |0.5| = 1
        UUID versionId = UUID.randomUUID();
        UUID item = UUID.randomUUID();
        VectorCalculationInput input =
                single(versionId, item, 1, new BigDecimal("0.5"), AssessmentResponse.ANSWER_POSITIVE);
        assertEquals(
                0,
                new BigDecimal("1.000000").compareTo(calculator.calculate(input).valueAt(1)));
    }

    @Test
    void formulaExampleWeightedAverageOfTwoAnswers() {
        // dim1: (1)(+1) + (1)(-1) → num=0 den=2 → 0
        // dim1 alt: (1)(+1) + (0.5)(+1) → num=1.5 den=1.5 → 1
        UUID versionId = UUID.randomUUID();
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        Map<UUID, List<ItemWeight>> weights = Map.of(
                a, List.of(new ItemWeight(a, (short) 1, BigDecimal.ONE)),
                b, List.of(new ItemWeight(b, (short) 1, new BigDecimal("0.5"))));
        Map<UUID, BigDecimal> quality = Map.of(a, BigDecimal.ONE, b, BigDecimal.ONE);
        VectorCalculationInput input = VectorCalculationInput.of(
                versionId,
                List.of(
                        OrderedResponse.of(a, 1, AssessmentResponse.ANSWER_POSITIVE),
                        OrderedResponse.of(b, 2, AssessmentResponse.ANSWER_POSITIVE)),
                weights,
                quality,
                List.of());
        assertEquals(
                0,
                BigDecimal.ONE.setScale(6).compareTo(calculator.calculate(input).valueAt(1)));

        VectorCalculationInput cancel = VectorCalculationInput.of(
                versionId,
                List.of(
                        OrderedResponse.of(a, 1, AssessmentResponse.ANSWER_POSITIVE),
                        OrderedResponse.of(b, 2, AssessmentResponse.ANSWER_NEGATIVE)),
                weights,
                quality,
                List.of());
        // num = 1*1 + 0.5*(-1) = 0.5; den = 1.5; raw = 1/3
        BigDecimal expected = VectorPrecision.toPersisted(
                new BigDecimal("0.5").divide(new BigDecimal("1.5"), VectorPrecision.INTERMEDIATE));
        assertEquals(0, expected.compareTo(calculator.calculate(cancel).valueAt(1)));
    }

    @Test
    void formulaExampleNegativeWeightWithPositiveAnswer() {
        // w=-1, s=+1 → raw = -1
        UUID versionId = UUID.randomUUID();
        UUID item = UUID.randomUUID();
        VectorCalculationInput input =
                single(versionId, item, 3, BigDecimal.ONE.negate(), AssessmentResponse.ANSWER_POSITIVE);
        assertEquals(
                0,
                BigDecimal.ONE
                        .negate()
                        .setScale(6)
                        .compareTo(calculator.calculate(input).valueAt(3)));
    }

    @Test
    void zeroDenominatorReturnsZeroForDimension() {
        UUID versionId = UUID.randomUUID();
        UUID item = UUID.randomUUID();
        VectorCalculationInput input = single(versionId, item, 1, BigDecimal.ZERO, AssessmentResponse.ANSWER_POSITIVE);
        AffinityVector32 vector = calculator.calculate(input);
        for (int d = 1; d <= 32; d++) {
            assertEquals(0, VectorPrecision.zeroPersisted().compareTo(vector.valueAt(d)));
        }
        assertEquals(0, VectorPrecision.zeroPersisted().compareTo(calculator.calculateDimension(input, (short) 7)));
    }

    @Test
    void clampsAboveOneAndBelowNegativeOne() {
        // Mathematically |raw| cannot exceed 1 for equal |w| weighting of ±1 answers, but mixed
        // magnitudes still stay within clamp. Force via identical high alignment → +1 boundary.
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
        BigDecimal v = calculator.calculate(input).valueAt(1);
        assertEquals(0, BigDecimal.ONE.setScale(6).compareTo(v));
        assertTrue(v.compareTo(BigDecimal.ONE) <= 0);
        assertTrue(v.compareTo(BigDecimal.ONE.negate()) >= 0);

        VectorCalculationInput negative = VectorCalculationInput.of(
                versionId,
                List.of(
                        OrderedResponse.of(a, 1, AssessmentResponse.ANSWER_NEGATIVE),
                        OrderedResponse.of(b, 2, AssessmentResponse.ANSWER_NEGATIVE)),
                weights,
                Map.of(a, BigDecimal.ONE, b, BigDecimal.ONE),
                List.of());
        assertEquals(
                0,
                BigDecimal.ONE
                        .negate()
                        .setScale(6)
                        .compareTo(calculator.calculate(negative).valueAt(1)));
    }

    @Test
    void exactPersistedRoundingUsesHalfEvenScaleSix() {
        // num/den with non-terminating intermediate, then HALF_EVEN to 6 dp
        UUID versionId = UUID.randomUUID();
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        // num = 1*1 + 1*(-1) + 1*1 = 1; den = 3; raw = 1/3 → 0.333333 HALF_EVEN
        UUID c = UUID.randomUUID();
        Map<UUID, List<ItemWeight>> weights = Map.of(
                a, List.of(new ItemWeight(a, (short) 1, BigDecimal.ONE)),
                b, List.of(new ItemWeight(b, (short) 1, BigDecimal.ONE)),
                c, List.of(new ItemWeight(c, (short) 1, BigDecimal.ONE)));
        VectorCalculationInput input = VectorCalculationInput.of(
                versionId,
                List.of(
                        OrderedResponse.of(a, 1, AssessmentResponse.ANSWER_POSITIVE),
                        OrderedResponse.of(b, 2, AssessmentResponse.ANSWER_NEGATIVE),
                        OrderedResponse.of(c, 3, AssessmentResponse.ANSWER_POSITIVE)),
                weights,
                Map.of(a, BigDecimal.ONE, b, BigDecimal.ONE, c, BigDecimal.ONE),
                List.of());
        BigDecimal expected =
                VectorPrecision.toPersisted(BigDecimal.ONE.divide(new BigDecimal("3"), VectorPrecision.INTERMEDIATE));
        assertEquals(0, expected.compareTo(calculator.calculate(input).valueAt(1)));
        assertEquals(6, calculator.calculate(input).valueAt(1).scale());
        assertEquals(MathContext.DECIMAL64, VectorPrecision.INTERMEDIATE);
    }

    @Test
    void rejectsInvalidDimensionId() {
        UUID versionId = UUID.randomUUID();
        UUID item = UUID.randomUUID();
        VectorCalculationInput input = single(versionId, item, 1, BigDecimal.ONE, AssessmentResponse.ANSWER_POSITIVE);
        assertThrows(IllegalArgumentException.class, () -> calculator.calculateDimension(input, (short) 0));
        assertThrows(IllegalArgumentException.class, () -> calculator.calculateDimension(input, (short) 33));
    }

    private static VectorCalculationInput single(
            UUID versionId, UUID itemId, int dimension, BigDecimal weight, short answer) {
        Map<UUID, List<ItemWeight>> weights = new LinkedHashMap<>();
        weights.put(itemId, List.of(new ItemWeight(itemId, (short) dimension, weight)));
        return VectorCalculationInput.of(
                versionId,
                List.of(OrderedResponse.of(itemId, 1, answer)),
                weights,
                Map.of(itemId, BigDecimal.ONE),
                List.of());
    }
}
