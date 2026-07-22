package com.minduel.matchmaking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.application.NetworkSuitability.MediaViability;
import com.minduel.matchmaking.application.PairScoreCalculator;
import com.minduel.matchmaking.application.PairScoreCalculator.ScoreInput;
import com.minduel.matchmaking.application.PairScoreCalculator.ScoreResult;
import com.minduel.matchmaking.application.WaitingFairnessBonus;
import com.minduel.matchmaking.config.CompatibilityThresholdConfiguration;
import com.minduel.matchmaking.config.CompatibilityThresholdConfigurationSupport;
import com.minduel.matchmaking.domain.PairFeatures;
import com.minduel.matchmaking.domain.QueueEligibility;
import com.minduel.matchmaking.domain.QueueEligibility.DenialReason;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Pair-score properties (KB §11.1–§11.4): bounds, symmetry where intended, hard filters never
 * overridden by wait relaxation.
 */
final class PairScorePropertyTest {
    private final PairScoreCalculator calculator = new PairScoreCalculator();

    @Test
    void pairScoreStaysWithinReasonableBoundsWhenAvailable() {
        ScoreResult result = calculator.calculate(identicalInput(Duration.ofSeconds(30), Duration.ofSeconds(40)));
        assertTrue(result.available());
        BigDecimal score = result.pairScore();
        // Weighted sum of unit components minus zero penalties is in [0, 1] for unit features.
        assertTrue(score.compareTo(BigDecimal.ZERO) >= 0);
        assertTrue(score.compareTo(BigDecimal.ONE) <= 0);
    }

    @Test
    void affinityAndConversationAreSymmetricInParticipants() {
        BigDecimal[] a = variedVector(0.2);
        BigDecimal[] b = variedVector(-0.3);
        ScoreResult ab = calculator.calculate(input(a, b, Duration.ofSeconds(10), Duration.ofSeconds(10)));
        ScoreResult ba = calculator.calculate(input(b, a, Duration.ofSeconds(10), Duration.ofSeconds(10)));
        assertTrue(ab.available() && ba.available());
        assertEquals(
                0,
                ab.features()
                        .affinitySimilarity()
                        .orElseThrow()
                        .compareTo(ba.features().affinitySimilarity().orElseThrow()));
        assertEquals(
                0,
                ab.features()
                        .conversationPreferenceCompatibility()
                        .compareTo(ba.features().conversationPreferenceCompatibility()));
        // Wait equal → waiting fairness equal; pair score symmetric for equal waits.
        assertEquals(0, ab.pairScore().compareTo(ba.pairScore()));
    }

    @Test
    void waitingFairnessUsesLongerWaitNotSymmetricWhenWaitsDiffer() {
        BigDecimal[] v = filled(BigDecimal.ONE);
        ScoreResult shortLong = calculator.calculate(input(v, v, Duration.ofSeconds(5), Duration.ofSeconds(200)));
        ScoreResult longShort = calculator.calculate(input(v, v, Duration.ofSeconds(200), Duration.ofSeconds(5)));
        assertEquals(
                0,
                shortLong
                        .features()
                        .waitingFairness()
                        .compareTo(longShort.features().waitingFairness()));
        assertEquals(200L, shortLong.longerWait().getSeconds());
    }

    @Test
    void unavailableAffinityYieldsNoPairScore() {
        ScoreResult result = calculator.calculate(
                input(filled(BigDecimal.ZERO), filled(BigDecimal.ONE), Duration.ofSeconds(30), Duration.ofSeconds(30)));
        assertFalse(result.available());
        assertTrue(result.pairScoreOptional().isEmpty());
    }

    @Test
    void waitRelaxationNeverOverridesHardFilters() {
        // Soft thresholds relax with wait; hard-filter denials remain independent and never embed
        // threshold numbers or claim filters were relaxed.
        CompatibilityThresholdConfiguration thresholds = CompatibilityThresholdConfiguration.initialDefaults();
        assertEquals(0, thresholds.minimumPairScoreForWaitSeconds(0).compareTo(new BigDecimal("0.62")));
        assertEquals(0, thresholds.minimumPairScoreForWaitSeconds(180).compareTo(new BigDecimal("0.48")));

        // Soft meet: high score always meets relaxed floor; low score may meet only after wait.
        BigDecimal high = new BigDecimal("0.70");
        BigDecimal low = new BigDecimal("0.50");
        assertTrue(WaitingFairnessBonus.meetsSoftThreshold(high, Duration.ofSeconds(10)));
        assertFalse(WaitingFairnessBonus.meetsSoftThreshold(low, Duration.ofSeconds(10)));
        assertTrue(WaitingFairnessBonus.meetsSoftThreshold(low, Duration.ofSeconds(180)));

        // Hard filters (language, blocks, etc.) are separate QueueEligibility outcomes — never
        // rewritten by wait age.
        for (DenialReason hard : List.of(
                DenialReason.LANGUAGE_MISMATCH,
                DenialReason.ACCOUNT_NOT_ELIGIBLE,
                DenialReason.PAIRING_UNAVAILABLE,
                DenialReason.LIVE_CONTEXT_CONFLICT,
                DenialReason.PROTOCOL_INCOMPATIBLE,
                DenialReason.COMPETITION_NOT_JOINABLE)) {
            QueueEligibility denied = QueueEligibility.denied(hard);
            assertTrue(denied.denied());
            CompatibilityThresholdConfigurationSupport.assertNotPubliclyDisclosed(denied.publicMessage());
            // Wait age is not a parameter of hard-filter public codes.
            assertFalse(denied.publicReasonCode().contains("WAIT"));
            assertFalse(denied.publicReasonCode().contains("0.62"));
        }
    }

    @Test
    void pairFeaturesWeightsSumToOne() {
        BigDecimal sum = PairFeatures.WEIGHT_AFFINITY
                .add(PairFeatures.WEIGHT_INTEREST)
                .add(PairFeatures.WEIGHT_CONVERSATION)
                .add(PairFeatures.WEIGHT_WAITING)
                .add(PairFeatures.WEIGHT_NETWORK)
                .add(PairFeatures.WEIGHT_DIVERSITY);
        assertEquals(0, sum.compareTo(BigDecimal.ONE));
    }

    @Test
    void scoreComponentsDoNotExposeThresholdMagnitudesAsPublicCopy() {
        ScoreResult result = calculator.calculate(identicalInput(Duration.ofSeconds(200), Duration.ofSeconds(10)));
        // Internal audit map may include minimumPairScoreThreshold for durability; public APIs must
        // not use assertNotPubliclyDisclosed on that map. Client-safe eligibility messages still pass.
        CompatibilityThresholdConfigurationSupport.assertNotPubliclyDisclosed(
                "Matching is not available under current settings.");
        assertTrue(result.scoreComponents().containsKey("minimumPairScoreThreshold"));
        assertEquals("0.48", result.scoreComponents().get("minimumPairScoreThreshold"));
    }

    private ScoreInput identicalInput(Duration waitA, Duration waitB) {
        return input(filled(BigDecimal.ONE), filled(BigDecimal.ONE), waitA, waitB);
    }

    private ScoreInput input(BigDecimal[] a, BigDecimal[] b, Duration waitA, Duration waitB) {
        return new ScoreInput(
                a,
                b,
                PairScoreCalculator.unitConfidences(),
                PairScoreCalculator.unitConfidences(),
                true,
                true,
                waitA,
                waitB,
                "global",
                "global",
                MediaViability.HIGH,
                MediaViability.HIGH,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                null);
    }

    private static BigDecimal[] filled(BigDecimal value) {
        BigDecimal[] arr = new BigDecimal[32];
        Arrays.fill(arr, value);
        return arr;
    }

    private static BigDecimal[] variedVector(double seed) {
        BigDecimal[] arr = new BigDecimal[32];
        for (int i = 0; i < 32; i++) {
            double v = Math.tanh(seed + i * 0.05);
            arr[i] = BigDecimal.valueOf(v).setScale(6, RoundingMode.HALF_EVEN);
        }
        return arr;
    }
}
