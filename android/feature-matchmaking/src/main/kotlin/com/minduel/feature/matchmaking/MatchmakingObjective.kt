package com.minduel.feature.matchmaking

data class PairScoreSignals(
    val affinitySimilarity: Double,
    val interestSimilarity: Double,
    val conversationPreferenceCompatibility: Double,
    val waitingFairness: Double,
    val networkSuitability: Double,
    val controlledDiversity: Double,
    val recentRematchPenalty: Double,
    val safetyRiskPenalty: Double,
) {
    init {
        listOf(
            affinitySimilarity,
            interestSimilarity,
            conversationPreferenceCompatibility,
            waitingFairness,
            networkSuitability,
            controlledDiversity,
        ).forEach { require(it in 0.0..1.0) }
        require(recentRematchPenalty >= 0.0)
        require(safetyRiskPenalty >= 0.0)
    }
}

object MatchmakingObjective {
    fun pairScore(signals: PairScoreSignals): Double =
        0.55 * signals.affinitySimilarity +
            0.15 * signals.interestSimilarity +
            0.10 * signals.conversationPreferenceCompatibility +
            0.10 * signals.waitingFairness +
            0.05 * signals.networkSuitability +
            0.05 * signals.controlledDiversity -
            signals.recentRematchPenalty -
            signals.safetyRiskPenalty

    fun minimumScore(queueAgeSeconds: Long): Double = when {
        queueAgeSeconds < 0 -> throw IllegalArgumentException("Queue age cannot be negative")
        queueAgeSeconds < 90 -> 0.62
        queueAgeSeconds < 180 -> 0.55
        else -> 0.48
    }
}

