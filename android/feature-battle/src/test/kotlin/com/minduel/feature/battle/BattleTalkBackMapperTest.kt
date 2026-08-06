package com.minduel.feature.battle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ticket 2334 — battle surface TalkBack mapping. */
class BattleTalkBackMapperTest {
    @Test
    fun activePhaseExposesLiveControlsAndSafety() {
        val controls = BattleTalkBackMapper.controlsForPhase(BattlePhase.ACTIVE)
        assertTrue(controls.any { it.name == "MUTE" })
        assertTrue(controls.any { it.name == "REPORT" })
        assertTrue(controls.any { it.name == "SUBMIT_SCORE" })
    }

    @Test
    fun announcesProjectionScoreAndPhaseChange() {
        val projection =
            BattleProjection(
                battleId = "b1",
                serverSequence = 3,
                phase = BattlePhase.ACTIVE,
                roundNumber = 2,
            )
        val announcement = BattleTalkBackMapper.announceProjection(projection)
        assertEquals("a11y_round_state", announcement.key)
        assertTrue(announcement.liveRegion)

        val score = BattleTalkBackMapper.announceScore(9)
        assertEquals(listOf("9", "10"), score.args)

        val transition =
            BattleTalkBackMapper.announcePhaseChange(BattlePhase.ACTIVE, BattlePhase.RESULT)
        assertEquals(listOf("ACTIVE", "RESULT"), transition.args)
    }
}
