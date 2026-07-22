package com.minduel.feature.history

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class BattleHistoryTest {
    @Test
    fun `history entry retains all governing rule versions`() {
        val entry = historyEntry()

        assertEquals(10, entry.ruleVersions.all().size)
        assertFalse(entry.ruleVersions.all().any(String::isBlank))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `history requires a supported single language`() {
        historyEntry(language = "fr")
    }

    @Test(expected = IllegalArgumentException::class)
    fun `history requires ten rounds`() {
        historyEntry(totalRounds = 9)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `history requires UTC completion time`() {
        historyEntry(completedAtUtc = "2026-07-18T10:00:00+03:00")
    }

    private fun historyEntry(
        language: String = "en",
        totalRounds: Int = 10,
        completedAtUtc: String = "2026-07-18T07:00:00Z",
    ) = BattleHistoryEntry(
        battleId = "battle-1",
        completedAtUtc = completedAtUtc,
        language = language,
        competitionTitle = "Shared interests",
        outcome = HistoricalBattleOutcome.WIN,
        totalRounds = totalRounds,
        ruleVersions = ruleVersions(),
    )

    private fun ruleVersions() = HistoricalRuleVersions(
        assessment = "assessment-v1",
        vector = "vector-v1",
        matching = "matching-v1",
        recommendation = "recommendation-v1",
        questionSelection = "question-selection-v1",
        battle = "battle-v1",
        peerScoring = "peer-scoring-v1",
        strike = "strike-v1",
        result = "result-v1",
        progression = "progression-v1",
    )
}
