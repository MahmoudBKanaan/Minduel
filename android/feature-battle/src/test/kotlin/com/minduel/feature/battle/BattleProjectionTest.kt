package com.minduel.feature.battle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test

class BattleProjectionTest {
    @Test
    fun staleServerProjectionCannotReplaceNewerState() {
        val current = projection(sequence = 8)
        val stale = projection(sequence = 7)
        assertSame(current, BattleProjectionReducer.accept(current, stale))
    }

    @Test
    fun liveBattleCannotRevealScoreOrStrikeTotals() {
        val active = projection(sequence = 1)
        assertNull(active.receivedScore)
        assertNull(active.ownFinalStrikeCount)
        assertThrows(IllegalArgumentException::class.java) {
            active.copy(receivedScore = 7)
        }
        assertThrows(IllegalArgumentException::class.java) {
            active.copy(ownFinalStrikeCount = 1)
        }
    }

    @Test
    fun resultProjectionMayRevealServerProvidedValues() {
        val result =
            projection(sequence = 10).copy(
                phase = BattlePhase.RESULT,
                receivedScore = 8,
                ownFinalStrikeCount = 1,
                opponentFinalStrikeCount = 2,
            )
        assertEquals(8, result.receivedScore)
        assertEquals(2, result.opponentFinalStrikeCount)
    }

    private fun projection(sequence: Long) =
        BattleProjection(
            battleId = "battle-1",
            serverSequence = sequence,
            phase = BattlePhase.ACTIVE,
            roundNumber = 1,
        )
}
