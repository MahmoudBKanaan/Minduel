package com.minduel.feature.history

import org.junit.Assert.assertFalse
import org.junit.Test

class BattleHistoryPrivacyBoundaryTest {
    @Test
    fun `history projection excludes prohibited private and audio fields`() {
        val exposedNames = BattleHistoryEntry::class.java.declaredFields
            .map { it.name.lowercase() }

        listOf("audio", "recording", "opponentid", "email", "phone", "rawanswer", "vectorvalues", "reportnotes")
            .forEach { prohibited ->
                assertFalse("History exposes $prohibited", exposedNames.any { prohibited in it })
            }
    }

    @Test(expected = IllegalArgumentException::class)
    fun `page rejects duplicate battle records`() {
        val entry = entry()
        BattleHistoryPage(entries = listOf(entry, entry), nextCursor = null)
    }

    private fun entry() = BattleHistoryEntry(
        battleId = "battle-1",
        completedAtUtc = "2026-07-18T07:00:00Z",
        language = "ar",
        competitionTitle = "Conversation",
        outcome = HistoricalBattleOutcome.TIE,
        totalRounds = 10,
        ruleVersions = HistoricalRuleVersions(
            "a1", "v1", "m1", "r1", "q1", "b1", "s1", "f1", "o1", "p1",
        ),
    )
}
