package com.minduel.matchmaking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.application.CompetitionAlignment;
import com.minduel.matchmaking.application.CompetitionScoreCalculator;
import com.minduel.matchmaking.application.CompetitionScoreCalculator.AvailabilityBucket;
import com.minduel.matchmaking.application.CompetitionScoreCalculator.CompetitionScoreInput;
import com.minduel.matchmaking.application.CompetitionScoreCalculator.CompetitionScoreResult;
import com.minduel.matchmaking.application.PairCentroidCalculator;
import com.minduel.matchmaking.application.PairCentroidCalculator.PairCentroid;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Arrays;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Competition scoring: low-confidence dimension weighting, hard boundaries/safety, no private
 * attribute inputs (KB §12.1–§12.2).
 */
final class CompetitionScoreCalculatorTest {

    @Test
    void lowConfidenceHalvesDimensionContributionInAlignment() {
        BigDecimal[] centroid = filled(BigDecimal.ZERO);
        BigDecimal[] competition = filled(BigDecimal.ZERO);
        centroid[0] = BigDecimal.ONE;
        competition[0] = BigDecimal.ONE;
        centroid[1] = BigDecimal.ONE;
        competition[1] = BigDecimal.ONE.negate();

        BigDecimal[] full = filled(BigDecimal.ONE);
        BigDecimal[] lowOnDisagreement = filled(BigDecimal.ONE);
        lowOnDisagreement[1] = new BigDecimal("0.20");

        var fullAlign =
                CompetitionAlignment.align(centroid, competition, full, full);
        var lowAlign = CompetitionAlignment.align(
                centroid, competition, lowOnDisagreement, lowOnDisagreement);
        assertTrue(fullAlign.available() && lowAlign.available());
        assertTrue(lowAlign.unitIntervalScore().compareTo(fullAlign.unitIntervalScore()) > 0);
    }

    @Test
    void hardBoundaryAndSafetyExclusionsMakeIneligible() {
        assertEquals(
                "BOUNDARY_EXCLUDED",
                CompetitionScoreCalculator.calculate(input(true, false)).ineligibilityReason());
        assertEquals(
                "SAFETY_EXCLUDED",
                CompetitionScoreCalculator.calculate(input(false, true)).ineligibilityReason());
        assertFalse(CompetitionScoreCalculator.calculate(input(true, true)).eligible());
    }

    @Test
    void eligibleScoreHasNoPrivateAttributeFields() {
        CompetitionScoreResult result = CompetitionScoreCalculator.calculate(input(false, false));
        assertTrue(result.eligible());
        String blob = result.components().toString().toLowerCase();
        assertFalse(blob.contains("nationality"));
        assertFalse(blob.contains("ethnicity"));
        assertFalse(blob.contains("exact_location"));
        assertFalse(blob.contains("gps"));
        assertFalse(blob.contains("affinityvector"));
        assertTrue(
                java.util.Arrays.stream(CompetitionScoreInput.class.getRecordComponents())
                        .noneMatch(c -> {
                            String n = c.getName().toLowerCase();
                            return n.contains("national")
                                    || n.contains("ethnic")
                                    || n.contains("location")
                                    || n.contains("race");
                        }));
    }

    @Test
    void availabilityBucketsDoNotEncodeIndividualPresence() {
        assertEquals(
                0,
                CompetitionScoreCalculator.availabilityScore(AvailabilityBucket.EMPTY)
                        .compareTo(bd("0.000000")));
        assertEquals(
                0,
                CompetitionScoreCalculator.availabilityScore(AvailabilityBucket.HIGH)
                        .compareTo(bd("1.000000")));
        assertTrue(
                java.util.Arrays.stream(AvailabilityBucket.values())
                        .noneMatch(b -> b.name().contains("USER") || b.name().contains("ACCOUNT")));
    }

    private static CompetitionScoreInput input(boolean boundary, boolean safety) {
        PairCentroid centroid = PairCentroidCalculator.compute(
                filled(BigDecimal.ONE),
                filled(BigDecimal.ONE),
                filled(BigDecimal.ONE),
                filled(BigDecimal.ONE));
        return new CompetitionScoreInput(
                centroid,
                filled(BigDecimal.ONE),
                filled(BigDecimal.ONE),
                filled(BigDecimal.ONE),
                true,
                true,
                bd("0.8"),
                bd("0.8"),
                AvailabilityBucket.MEDIUM,
                BigDecimal.ZERO,
                boundary,
                safety,
                12,
                UUID.randomUUID());
    }

    private static BigDecimal[] filled(BigDecimal v) {
        BigDecimal[] a = new BigDecimal[32];
        Arrays.fill(a, v);
        return a;
    }

    private static BigDecimal bd(String v) {
        return new BigDecimal(v).setScale(6, RoundingMode.HALF_EVEN);
    }
}
