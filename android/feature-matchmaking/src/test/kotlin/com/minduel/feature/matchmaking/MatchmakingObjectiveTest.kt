package com.minduel.feature.matchmaking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class MatchmakingObjectiveTest {
    @Test
    fun exactKbWeightsAreApplied() {
        val signals = PairScoreSignals(
            affinitySimilarity = 1.0,
            interestSimilarity = 1.0,
            conversationPreferenceCompatibility = 1.0,
            waitingFairness = 1.0,
            networkSuitability = 1.0,
            controlledDiversity = 1.0,
            recentRematchPenalty = 0.10,
            safetyRiskPenalty = 0.20,
        )
        assertEquals(0.70, MatchmakingObjective.pairScore(signals), 0.000001)
    }

    @Test
    fun waitingThresholdsNeverRelaxBelowKbFloor() {
        assertEquals(0.62, MatchmakingObjective.minimumScore(0), 0.0)
        assertEquals(0.55, MatchmakingObjective.minimumScore(90), 0.0)
        assertEquals(0.48, MatchmakingObjective.minimumScore(180), 0.0)
    }

    @Test
    fun signalContractContainsNoProtectedAttributes() {
        val names = PairScoreSignals::class.java.declaredFields.map { it.name.lowercase() }
        assertFalse(names.any { it.contains("gender") || it.contains("ethnicity") || it.contains("religion") })
    }
}

