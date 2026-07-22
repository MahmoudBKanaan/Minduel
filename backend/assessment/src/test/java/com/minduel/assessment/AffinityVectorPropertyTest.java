package com.minduel.assessment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.assessment.application.AffinityConfidenceCalculator;
import com.minduel.assessment.application.AffinityVectorCalculator;
import com.minduel.assessment.domain.AffinityConfidence32;
import com.minduel.assessment.domain.AffinityVector32;
import com.minduel.assessment.domain.AssessmentResponse;
import com.minduel.assessment.domain.ItemWeight;
import com.minduel.assessment.domain.VectorCalculationInput;
import com.minduel.assessment.domain.VectorCalculationInput.OrderedResponse;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Property-style checks for affinity calculation (KB §10.4): determinism, answer-order independence
 * for the vector formula, and dimension bounds.
 */
final class AffinityVectorPropertyTest {
    private AffinityVectorCalculator vectorCalculator;
    private AffinityConfidenceCalculator confidenceCalculator;
    private final Random random = new Random(42_042L);

    @BeforeEach
    void setUp() {
        vectorCalculator = new AffinityVectorCalculator();
        confidenceCalculator = new AffinityConfidenceCalculator();
    }

    @Test
    void calculationIsDeterministicAcrossRepeatedInvocations() {
        VectorCalculationInput input = randomInput(16, 2026);
        AffinityVector32 first = vectorCalculator.calculate(input);
        AffinityVector32 second = vectorCalculator.calculate(input);
        AffinityVector32 third = vectorCalculator.calculate(input);
        assertEquals(first, second);
        assertEquals(second, third);
        AffinityConfidence32 c1 = confidenceCalculator.calculate(input, 16);
        AffinityConfidence32 c2 = confidenceCalculator.calculate(input, 16);
        assertEquals(c1, c2);
    }

    @Test
    void vectorIsIndependentOfAnswerListingOrderWhenOrdinalsAreReSortedByCalculatorInputContract() {
        // Vector formula sums over answered items; equal multiset of (item, answer, weights) yields
        // the same vector. We build two inputs with the same pairs but opposite construction order,
        // then sort ordinals ascending (required by VectorCalculationInput).
        UUID versionId = UUID.randomUUID();
        List<ItemSpec> specs = new ArrayList<>();
        for (int i = 1; i <= 10; i++) {
            UUID id = UUID.randomUUID();
            short answer = random.nextBoolean()
                    ? AssessmentResponse.ANSWER_POSITIVE
                    : AssessmentResponse.ANSWER_NEGATIVE;
            BigDecimal w = random.nextBoolean() ? BigDecimal.ONE : new BigDecimal("0.5");
            if (random.nextBoolean()) {
                w = w.negate();
            }
            int dim = 1 + random.nextInt(32);
            specs.add(new ItemSpec(id, i, dim, w, answer));
        }

        VectorCalculationInput forward = toInput(versionId, specs);
        List<ItemSpec> reversedConstruction = new ArrayList<>(specs);
        Collections.reverse(reversedConstruction);
        // Re-assign ordinals 1..n in reversed construction order so input is valid but item/answer
        // multiset for weights is identical — wait, ordinals change doesn't affect vector formula.
        // Actually vector only uses itemId+answer+weights; ordinal order in list must be strictly
        // increasing. Rebuild with same itemId/answer/weights but different list order via ordinals.
        List<ItemSpec> reordered = new ArrayList<>(specs);
        Collections.shuffle(reordered, new Random(7));
        for (int i = 0; i < reordered.size(); i++) {
            ItemSpec s = reordered.get(i);
            reordered.set(i, new ItemSpec(s.itemId(), i + 1, s.dimension(), s.weight(), s.answer()));
        }
        VectorCalculationInput shuffled = toInput(versionId, reordered);

        AffinityVector32 v1 = vectorCalculator.calculate(forward);
        AffinityVector32 v2 = vectorCalculator.calculate(shuffled);
        for (int d = 1; d <= 32; d++) {
            assertEquals(0, v1.valueAt(d).compareTo(v2.valueAt(d)), "dim " + d);
        }
    }

    @Test
    void allVectorDimensionsAreBoundedInClosedUnitInterval() {
        for (int trial = 0; trial < 25; trial++) {
            VectorCalculationInput input = randomInput(12, 1000 + trial);
            AffinityVector32 vector = vectorCalculator.calculate(input);
            for (int d = 1; d <= 32; d++) {
                BigDecimal v = vector.valueAt(d);
                assertTrue(v.compareTo(BigDecimal.ONE.negate()) >= 0, "dim " + d + " < -1");
                assertTrue(v.compareTo(BigDecimal.ONE) <= 0, "dim " + d + " > 1");
                assertEquals(6, v.scale());
            }
        }
    }

    @Test
    void allConfidenceDimensionsAreBoundedInUnitInterval() {
        for (int trial = 0; trial < 15; trial++) {
            VectorCalculationInput input = randomInput(10, 2000 + trial);
            AffinityConfidence32 confidence = confidenceCalculator.calculate(input, 10);
            for (int d = 1; d <= 32; d++) {
                BigDecimal c = confidence.valueAt(d);
                assertTrue(c.compareTo(BigDecimal.ZERO) >= 0);
                assertTrue(c.compareTo(BigDecimal.ONE) <= 0);
                assertEquals(6, c.scale());
            }
        }
    }

    @Test
    void zeroWeightCatalogueLeavesUnaffectedDimensionsAtZero() {
        UUID versionId = UUID.randomUUID();
        UUID item = UUID.randomUUID();
        VectorCalculationInput input = VectorCalculationInput.of(
                versionId,
                List.of(OrderedResponse.of(item, 1, AssessmentResponse.ANSWER_POSITIVE)),
                Map.of(item, List.of(new ItemWeight(item, (short) 5, BigDecimal.ONE))),
                Map.of(item, BigDecimal.ONE),
                List.of());
        AffinityVector32 vector = vectorCalculator.calculate(input);
        for (int d = 1; d <= 32; d++) {
            if (d == 5) {
                assertEquals(0, BigDecimal.ONE.setScale(6).compareTo(vector.valueAt(d)));
            } else {
                assertEquals(0, BigDecimal.ZERO.setScale(6).compareTo(vector.valueAt(d)));
            }
        }
    }

    private VectorCalculationInput randomInput(int n, int seed) {
        Random rng = new Random(seed);
        UUID versionId = UUID.randomUUID();
        List<ItemSpec> specs = new ArrayList<>();
        for (int i = 1; i <= n; i++) {
            UUID id = UUID.randomUUID();
            short answer = rng.nextBoolean()
                    ? AssessmentResponse.ANSWER_POSITIVE
                    : AssessmentResponse.ANSWER_NEGATIVE;
            BigDecimal w = rng.nextBoolean() ? BigDecimal.ONE : new BigDecimal("0.5");
            if (rng.nextBoolean()) {
                w = w.negate();
            }
            int dim = 1 + rng.nextInt(32);
            specs.add(new ItemSpec(id, i, dim, w, answer));
        }
        return toInput(versionId, specs);
    }

    private static VectorCalculationInput toInput(UUID versionId, List<ItemSpec> specs) {
        List<OrderedResponse> responses = new ArrayList<>();
        Map<UUID, List<ItemWeight>> weights = new LinkedHashMap<>();
        Map<UUID, BigDecimal> quality = new LinkedHashMap<>();
        List<ItemSpec> ordered = new ArrayList<>(specs);
        ordered.sort((a, b) -> Integer.compare(a.ordinal(), b.ordinal()));
        for (ItemSpec s : ordered) {
            responses.add(OrderedResponse.of(s.itemId(), s.ordinal(), s.answer()));
            weights.put(s.itemId(), List.of(new ItemWeight(s.itemId(), (short) s.dimension(), s.weight())));
            quality.put(s.itemId(), BigDecimal.ONE);
        }
        return VectorCalculationInput.of(versionId, responses, weights, quality, List.of());
    }

    private record ItemSpec(UUID itemId, int ordinal, int dimension, BigDecimal weight, short answer) {}
}
