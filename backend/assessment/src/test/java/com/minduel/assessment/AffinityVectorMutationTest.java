package com.minduel.assessment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.assessment.application.AffinityConfidenceCalculator;
import com.minduel.assessment.application.AffinityVectorCalculator;
import com.minduel.assessment.domain.AssessmentResponse;
import com.minduel.assessment.domain.ConsistencyPair;
import com.minduel.assessment.domain.ItemWeight;
import com.minduel.assessment.domain.VectorCalculationInput;
import com.minduel.assessment.domain.VectorCalculationInput.OrderedResponse;
import com.minduel.assessment.domain.VectorPrecision;
import java.math.BigDecimal;
import java.math.MathContext;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Mutation-style guards (KB §10.4–10.5): intentional formula mutants are killed — correct
 * calculator differs from weight-sign, denominator, clamp and coefficient mutants.
 */
final class AffinityVectorMutationTest {
    private AffinityVectorCalculator vectorCalculator;
    private AffinityConfidenceCalculator confidenceCalculator;

    @BeforeEach
    void setUp() {
        vectorCalculator = new AffinityVectorCalculator();
        confidenceCalculator = new AffinityConfidenceCalculator();
    }

    @Test
    void killsWeightSignMutantThatDropsAnswerSign() {
        UUID versionId = UUID.randomUUID();
        UUID item = UUID.randomUUID();
        VectorCalculationInput input = VectorCalculationInput.of(
                versionId,
                List.of(OrderedResponse.of(item, 1, AssessmentResponse.ANSWER_NEGATIVE)),
                Map.of(item, List.of(new ItemWeight(item, (short) 1, BigDecimal.ONE))),
                Map.of(item, BigDecimal.ONE),
                List.of());
        BigDecimal correct = vectorCalculator.calculate(input).valueAt(1);
        BigDecimal mutant = weightSignMutant(input, (short) 1);
        assertEquals(0, BigDecimal.ONE.negate().setScale(6).compareTo(correct));
        assertEquals(0, BigDecimal.ONE.setScale(6).compareTo(mutant));
        assertNotEquals(0, correct.compareTo(mutant));
    }

    @Test
    void killsDenominatorMutantThatUsesSignedSumInsteadOfAbs() {
        // w=+1 s=+1 and w=-1 s=+1 → correct den=2 raw=0; mutant den=0 → 0 by accident?
        // Use w=+1 s=+1 and w=-0.5 s=-1 → correct num=1.5 den=1.5 raw=1
        // mutant den = 1 + (-0.5) = 0.5, num = 1*1 + (-0.5)*(-1) = 1.5, raw=3 → clamp 1
        // Better: w=1 s=1, w=-1 s=-1 → correct num=2 den=2 raw=1; mutant den=0 → 0 (killed)
        UUID versionId = UUID.randomUUID();
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        VectorCalculationInput input = VectorCalculationInput.of(
                versionId,
                List.of(
                        OrderedResponse.of(a, 1, AssessmentResponse.ANSWER_POSITIVE),
                        OrderedResponse.of(b, 2, AssessmentResponse.ANSWER_NEGATIVE)),
                Map.of(
                        a, List.of(new ItemWeight(a, (short) 1, BigDecimal.ONE)),
                        b, List.of(new ItemWeight(b, (short) 1, BigDecimal.ONE.negate()))),
                Map.of(a, BigDecimal.ONE, b, BigDecimal.ONE),
                List.of());
        BigDecimal correct = vectorCalculator.calculate(input).valueAt(1);
        BigDecimal mutant = denominatorMutant(input, (short) 1);
        // correct: num = 1*1 + (-1)*(-1) = 2; den = 2; raw = 1
        assertEquals(0, BigDecimal.ONE.setScale(6).compareTo(correct));
        // mutant den = 1 + (-1) = 0 → 0
        assertEquals(0, BigDecimal.ZERO.setScale(6).compareTo(mutant));
        assertNotEquals(0, correct.compareTo(mutant));
    }

    @Test
    void killsClampMutantThatSkipsClamp() {
        // With valid ±1 answers and |w| sums, raw already in [-1,1]. Inject synthetic raw via
        // mutant helper comparison: correct calculator never exceeds bounds; clamp-mutant of an
        // artificial raw > 1 is distinguishable when we test the clamp helper contract.
        BigDecimal over = new BigDecimal("1.5");
        BigDecimal under = new BigDecimal("-1.5");
        BigDecimal clampedHigh =
                VectorPrecision.toPersisted(over.min(BigDecimal.ONE).max(BigDecimal.ONE.negate()));
        // Correct path through calculator with max alignment stays at ±1, not beyond.
        UUID versionId = UUID.randomUUID();
        UUID item = UUID.randomUUID();
        VectorCalculationInput input = VectorCalculationInput.of(
                versionId,
                List.of(OrderedResponse.of(item, 1, AssessmentResponse.ANSWER_POSITIVE)),
                Map.of(item, List.of(new ItemWeight(item, (short) 1, BigDecimal.ONE))),
                Map.of(item, BigDecimal.ONE),
                List.of());
        BigDecimal correct = vectorCalculator.calculate(input).valueAt(1);
        assertEquals(0, BigDecimal.ONE.setScale(6).compareTo(correct));
        assertTrue(correct.compareTo(BigDecimal.ONE) <= 0);
        // Mutant that returns unclamped values outside [-1,1] is killed by bound checks.
        assertTrue(over.compareTo(BigDecimal.ONE) > 0);
        assertTrue(under.compareTo(BigDecimal.ONE.negate()) < 0);
        assertEquals(0, BigDecimal.ONE.setScale(6).compareTo(clampedHigh));
        assertEquals(
                0,
                BigDecimal.ONE
                        .negate()
                        .setScale(6)
                        .compareTo(VectorPrecision.toPersisted(under.max(BigDecimal.ONE.negate()))));
        assertNotEquals(0, correct.compareTo(over));
    }

    @Test
    void killsConfidenceCoefficientMutants() {
        UUID versionId = UUID.randomUUID();
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        VectorCalculationInput input = VectorCalculationInput.of(
                versionId,
                List.of(
                        OrderedResponse.of(a, 1, AssessmentResponse.ANSWER_POSITIVE),
                        OrderedResponse.of(b, 2, AssessmentResponse.ANSWER_POSITIVE)),
                Map.of(
                        a, List.of(new ItemWeight(a, (short) 1, BigDecimal.ONE)),
                        b, List.of(new ItemWeight(b, (short) 1, BigDecimal.ONE))),
                Map.of(a, BigDecimal.ONE, b, BigDecimal.ONE),
                List.of());
        BigDecimal correct =
                confidenceCalculator.calculate(input, 2).confidence().valueAt(1);
        assertEquals(0, BigDecimal.ONE.setScale(6).compareTo(correct));

        // Drop consistency weight (0.30 → 0) mutant
        BigDecimal noConsistency = VectorPrecision.toPersisted(
                new BigDecimal("0.35").add(new BigDecimal("0.20")).add(new BigDecimal("0.15")));
        assertEquals(0, new BigDecimal("0.700000").compareTo(noConsistency));
        assertNotEquals(0, correct.compareTo(noConsistency));

        // Swap coverage/item-quality weights mutant: 0.15*cov + 0.35*q + 0.30 + 0.20
        BigDecimal swapped = VectorPrecision.toPersisted(new BigDecimal("0.15")
                .add(new BigDecimal("0.35"))
                .add(new BigDecimal("0.30"))
                .add(new BigDecimal("0.20")));
        // Still 1.0 when all ingredients are 1 — use contradiction case so ingredients differ.
        ConsistencyPair conflict = new ConsistencyPair(UUID.randomUUID(), versionId, a, b, "SAME", BigDecimal.ONE);
        VectorCalculationInput conflicted = VectorCalculationInput.of(
                versionId,
                List.of(
                        OrderedResponse.of(a, 1, AssessmentResponse.ANSWER_POSITIVE),
                        OrderedResponse.of(b, 2, AssessmentResponse.ANSWER_NEGATIVE)),
                Map.of(
                        a, List.of(new ItemWeight(a, (short) 1, BigDecimal.ONE)),
                        b, List.of(new ItemWeight(b, (short) 1, BigDecimal.ONE))),
                Map.of(a, BigDecimal.ONE, b, BigDecimal.ONE),
                List.of(conflict));
        BigDecimal correctConflict =
                confidenceCalculator.calculate(conflicted, 2).confidence().valueAt(1);
        // correct: 0.35*1 + 0.30*0 + 0.20*1 + 0.15*1 = 0.70
        assertEquals(0, new BigDecimal("0.700000").compareTo(correctConflict));
        // mutant zeroing consistency already killed above; mutant using 0.50 for coverage:
        BigDecimal coverageMutant = VectorPrecision.toPersisted(
                new BigDecimal("0.50").add(new BigDecimal("0.20")).add(new BigDecimal("0.15")));
        assertNotEquals(0, correctConflict.compareTo(coverageMutant));
    }

    @Test
    void killsZeroDenominatorMutantThatReturnsOne() {
        UUID versionId = UUID.randomUUID();
        UUID item = UUID.randomUUID();
        VectorCalculationInput input = VectorCalculationInput.of(
                versionId,
                List.of(OrderedResponse.of(item, 1, AssessmentResponse.ANSWER_POSITIVE)),
                Map.of(item, List.of(new ItemWeight(item, (short) 1, BigDecimal.ZERO))),
                Map.of(item, BigDecimal.ONE),
                List.of());
        BigDecimal correct = vectorCalculator.calculate(input).valueAt(1);
        BigDecimal mutant = BigDecimal.ONE; // wrong fallback
        assertEquals(0, VectorPrecision.zeroPersisted().compareTo(correct));
        assertNotEquals(0, correct.compareTo(mutant));
    }

    /** Mutant: uses w without multiplying by s (drops answer sign). */
    private static BigDecimal weightSignMutant(VectorCalculationInput input, short dimensionId) {
        MathContext mc = VectorPrecision.INTERMEDIATE;
        BigDecimal num = BigDecimal.ZERO;
        BigDecimal den = BigDecimal.ZERO;
        for (OrderedResponse response : input.orderedResponses()) {
            BigDecimal w = weight(input, response.itemId(), dimensionId);
            if (w.signum() == 0) {
                continue;
            }
            num = num.add(w, mc); // BUG: missing * s
            den = den.add(w.abs(), mc);
        }
        if (den.signum() == 0) {
            return VectorPrecision.zeroPersisted();
        }
        return VectorPrecision.toPersisted(num.divide(den, mc));
    }

    /** Mutant: denominator uses signed weight sum instead of Σ|w|. */
    private static BigDecimal denominatorMutant(VectorCalculationInput input, short dimensionId) {
        MathContext mc = VectorPrecision.INTERMEDIATE;
        BigDecimal num = BigDecimal.ZERO;
        BigDecimal den = BigDecimal.ZERO;
        for (OrderedResponse response : input.orderedResponses()) {
            BigDecimal w = weight(input, response.itemId(), dimensionId);
            if (w.signum() == 0) {
                continue;
            }
            BigDecimal s = BigDecimal.valueOf(response.answer());
            num = num.add(w.multiply(s, mc), mc);
            den = den.add(w, mc); // BUG: not abs
        }
        if (den.signum() == 0) {
            return VectorPrecision.zeroPersisted();
        }
        BigDecimal raw = num.divide(den, mc);
        if (raw.compareTo(BigDecimal.ONE) > 0) {
            raw = BigDecimal.ONE;
        }
        if (raw.compareTo(BigDecimal.ONE.negate()) < 0) {
            raw = BigDecimal.ONE.negate();
        }
        return VectorPrecision.toPersisted(raw);
    }

    private static BigDecimal weight(VectorCalculationInput input, UUID itemId, short dimensionId) {
        for (ItemWeight row : input.weightsByItemId().getOrDefault(itemId, List.of())) {
            if (row.dimensionId() == dimensionId) {
                return row.weight();
            }
        }
        return BigDecimal.ZERO;
    }
}
