package com.minduel.matchmaking.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.math.RoundingMode;
import org.junit.jupiter.api.Test;

final class PairFeaturesTest {

    @Test
    void holdsAllPairScoreComponents() {
        PairFeatures features = PairFeatures.builder()
                .affinitySimilarity(bd("0.80"))
                .interestSimilarity(bd("0.50"))
                .conversationPreferenceCompatibility(bd("0.70"))
                .waitingFairness(bd("0.40"))
                .networkSuitability(bd("0.90"))
                .controlledDiversity(bd("0.30"))
                .recentRematchPenalty(bd("0.05"))
                .safetyRiskPenalty(bd("0.02"))
                .build();

        assertTrue(features.affinityAvailable());
        assertEquals(bd("0.80"), features.affinitySimilarity().orElseThrow());
        assertEquals(bd("0.50"), features.interestSimilarity());
        assertEquals(bd("0.70"), features.conversationPreferenceCompatibility());
        assertEquals(bd("0.40"), features.waitingFairness());
        assertEquals(bd("0.90"), features.networkSuitability());
        assertEquals(bd("0.30"), features.controlledDiversity());
        assertEquals(bd("0.05"), features.recentRematchPenalty());
        assertEquals(bd("0.02"), features.safetyRiskPenalty());
    }

    @Test
    void pairScoreUsesKbWeightsAndPenalties() {
        PairFeatures features = PairFeatures.builder()
                .affinitySimilarity(bd("1.0"))
                .interestSimilarity(bd("1.0"))
                .conversationPreferenceCompatibility(bd("1.0"))
                .waitingFairness(bd("1.0"))
                .networkSuitability(bd("1.0"))
                .controlledDiversity(bd("1.0"))
                .recentRematchPenalty(bd("0.10"))
                .safetyRiskPenalty(bd("0.05"))
                .build();
        // 0.55+0.15+0.10+0.10+0.05+0.05 - 0.10 - 0.05 = 0.85
        assertEquals(
                bd("0.850000"),
                features.pairScore().orElseThrow().setScale(6, RoundingMode.HALF_EVEN));
    }

    @Test
    void pairScoreUnavailableWhenAffinityUnavailable() {
        PairFeatures features = PairFeatures.builder()
                .affinityUnavailable()
                .interestSimilarity(bd("1.0"))
                .build();
        assertFalse(features.affinityAvailable());
        assertTrue(features.affinitySimilarity().isEmpty());
        assertTrue(features.pairScore().isEmpty());
    }

    @Test
    void rejectsOutOfRangeUnitScoresAndNegativePenalties() {
        assertThrows(
                IllegalArgumentException.class,
                () -> PairFeatures.builder().affinitySimilarity(bd("1.1")));
        assertThrows(
                IllegalArgumentException.class,
                () -> PairFeatures.builder().recentRematchPenalty(bd("-0.1")));
    }

    @Test
    void weightsMatchMatchingObjective() {
        assertEquals(0, PairFeatures.WEIGHT_AFFINITY.compareTo(bd("0.55")));
        assertEquals(0, PairFeatures.WEIGHT_INTEREST.compareTo(bd("0.15")));
        assertEquals(0, PairFeatures.WEIGHT_CONVERSATION.compareTo(bd("0.10")));
        assertEquals(0, PairFeatures.WEIGHT_WAITING.compareTo(bd("0.10")));
        assertEquals(0, PairFeatures.WEIGHT_NETWORK.compareTo(bd("0.05")));
        assertEquals(0, PairFeatures.WEIGHT_DIVERSITY.compareTo(bd("0.05")));
    }

    private static BigDecimal bd(String v) {
        return new BigDecimal(v);
    }
}
