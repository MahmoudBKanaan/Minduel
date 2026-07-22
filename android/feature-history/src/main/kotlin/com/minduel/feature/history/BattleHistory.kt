package com.minduel.feature.history

enum class HistoricalBattleOutcome {
    WIN,
    LOSS,
    TIE,
    DOUBLE_DISQUALIFICATION,
}

/** Immutable identifiers for every rule family that governed a historical battle. */
data class HistoricalRuleVersions(
    val assessment: String,
    val vector: String,
    val matching: String,
    val recommendation: String,
    val questionSelection: String,
    val battle: String,
    val peerScoring: String,
    val strike: String,
    val result: String,
    val progression: String,
) {
    init {
        require(all().all(String::isNotBlank))
    }

    fun all(): List<String> = listOf(
        assessment,
        vector,
        matching,
        recommendation,
        questionSelection,
        battle,
        peerScoring,
        strike,
        result,
        progression,
    )
}

/**
 * A deliberately minimised client projection. It contains no audio reference,
 * private opponent identity, raw answers, vector values, or moderation notes.
 */
data class BattleHistoryEntry(
    val battleId: String,
    val completedAtUtc: String,
    val language: String,
    val competitionTitle: String,
    val outcome: HistoricalBattleOutcome,
    val totalRounds: Int,
    val ruleVersions: HistoricalRuleVersions,
) {
    init {
        require(battleId.isNotBlank())
        require(completedAtUtc.endsWith("Z"))
        require(language in setOf("en", "ar"))
        require(competitionTitle.isNotBlank())
        require(totalRounds == 10)
    }
}

data class BattleHistoryPage(
    val entries: List<BattleHistoryEntry>,
    val nextCursor: String?,
) {
    init {
        require(nextCursor == null || nextCursor.isNotBlank())
        require(entries.map(BattleHistoryEntry::battleId).distinct().size == entries.size)
    }
}
