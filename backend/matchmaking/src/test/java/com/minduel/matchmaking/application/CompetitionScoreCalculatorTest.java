package com.minduel.matchmaking.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.application.CompetitionScoreCalculator.AvailabilityBucket;
import com.minduel.matchmaking.application.CompetitionScoreCalculator.CompetitionScoreInput;
import com.minduel.matchmaking.application.CompetitionScoreCalculator.CompetitionScoreResult;
import com.minduel.matchmaking.application.PairCentroidCalculator.PairCentroid;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Arrays;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class CompetitionScoreCalculatorTest {

    @Test
    void combinesAlignmentInterestsNoveltyQualityAndBucketedAvailability() {
        CompetitionScoreResult result = CompetitionScoreCalculator.calculate(
                input(false, false, 12, BigDecimal.ZERO, true, true, AvailabilityBucket.HIGH));
        assertTrue(result.eligible());
        assertTrue(result.competitionScore().compareTo(BigDecimal.ZERO) > 0);
        assertTrue(result.competitionScore().compareTo(BigDecimal.ONE) <= 0);
        assertTrue(result.components().containsKey("combinedInterestRelevance"));
        assertTrue(result.components().containsKey("novelty"));
        assertTrue(result.components().containsKey("historicalQuality"));
        assertTrue(result.components().containsKey("currentAvailability"));
        assertEquals("HIGH", result.components().get("availabilityBucket"));
        assertEquals(0, result.currentAvailability().compareTo(bd("1.000000")));
    }

    @Test
    void hardSafetyFilterMakesIneligible() {
        CompetitionScoreResult result = CompetitionScoreCalculator.calculate(
                input(false, true, 12, BigDecimal.ZERO, true, true, AvailabilityBucket.MEDIUM));
        assertFalse(result.eligible());
        assertEquals("SAFETY_EXCLUDED", result.ineligibilityReason());
        assertTrue(result.scoreOptional().isEmpty());
    }

    @Test
    void hardBoundaryFilterMakesIneligible() {
        CompetitionScoreResult result = CompetitionScoreCalculator.calculate(
                input(true, false, 12, BigDecimal.ZERO, true, true, AvailabilityBucket.MEDIUM));
        assertFalse(result.eligible());
        assertEquals("BOUNDARY_EXCLUDED", result.ineligibilityReason());
    }

    @Test
    void requiresAtLeastTenEligibleQuestions() {
        CompetitionScoreResult result = CompetitionScoreCalculator.calculate(
                input(false, false, 9, BigDecimal.ZERO, true, true, AvailabilityBucket.MEDIUM));
        assertFalse(result.eligible());
        assertEquals("INSUFFICIENT_QUESTIONS", result.ineligibilityReason());
    }

    @Test
    void availabilityIsBucketedWithoutIndividualPresence() {
        assertEquals(
                0,
                CompetitionScoreCalculator.availabilityScore(AvailabilityBucket.EMPTY)
                        .compareTo(bd("0.000000")));
        assertEquals(
                0,
                CompetitionScoreCalculator.availabilityScore(AvailabilityBucket.LOW)
                        .compareTo(bd("0.350000")));
        assertEquals(
                0,
                CompetitionScoreCalculator.availabilityScore(AvailabilityBucket.MEDIUM)
                        .compareTo(bd("0.700000")));
        assertEquals(
                0,
                CompetitionScoreCalculator.availabilityScore(AvailabilityBucket.HIGH)
                        .compareTo(bd("1.000000")));
    }

    @Test
    void seenPenaltyReducesScore() {
        CompetitionScoreResult clean = CompetitionScoreCalculator.calculate(
                input(false, false, 12, BigDecimal.ZERO, true, true, AvailabilityBucket.MEDIUM));
        CompetitionScoreResult penalised = CompetitionScoreCalculator.calculate(
                input(false, false, 12, bd("0.20"), true, true, AvailabilityBucket.MEDIUM));
        assertTrue(clean.eligible() && penalised.eligible());
        assertTrue(clean.competitionScore().compareTo(penalised.competitionScore()) > 0);
    }

    @Test
    void unconsentedInterestsDoNotContribute() {
        CompetitionScoreResult consented = CompetitionScoreCalculator.calculate(
                input(false, false, 12, BigDecimal.ZERO, true, true, AvailabilityBucket.MEDIUM));
        CompetitionScoreResult noConsent = CompetitionScoreCalculator.calculate(
                input(false, false, 12, BigDecimal.ZERO, false, false, AvailabilityBucket.MEDIUM));
        assertTrue(consented.combinedInterestRelevance().compareTo(noConsent.combinedInterestRelevance()) >= 0);
        assertEquals(0, noConsent.combinedInterestRelevance().compareTo(bd("0.000000")));
    }

    @Test
    void weightsMatchKnowledgeBase() {
        assertEquals(0, CompetitionScoreCalculator.WEIGHT_ALIGNMENT.compareTo(new BigDecimal("0.60")));
        assertEquals(0, CompetitionScoreCalculator.WEIGHT_INTEREST.compareTo(new BigDecimal("0.15")));
        assertEquals(0, CompetitionScoreCalculator.WEIGHT_NOVELTY.compareTo(new BigDecimal("0.10")));
        assertEquals(0, CompetitionScoreCalculator.WEIGHT_HISTORICAL.compareTo(new BigDecimal("0.10")));
        assertEquals(0, CompetitionScoreCalculator.WEIGHT_AVAILABILITY.compareTo(new BigDecimal("0.05")));
        assertEquals(10, CompetitionScoreCalculator.MIN_ELIGIBLE_QUESTIONS);
    }

    private static CompetitionScoreInput input(
            boolean boundary,
            boolean safety,
            int questions,
            BigDecimal seen,
            boolean consentA,
            boolean consentB,
            AvailabilityBucket availability) {
        PairCentroid centroid = PairCentroidCalculator.compute(
                filled(BigDecimal.ONE), filled(BigDecimal.ONE), filled(BigDecimal.ONE), filled(BigDecimal.ONE));
        return new CompetitionScoreInput(
                centroid,
                filled(BigDecimal.ONE),
                filled(BigDecimal.ONE),
                filled(BigDecimal.ONE),
                consentA,
                consentB,
                bd("0.8"),
                bd("0.8"),
                availability,
                seen,
                boundary,
                safety,
                questions,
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
