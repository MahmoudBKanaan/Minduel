package com.minduel.core.designsystem.a11y

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ticket 2334. */
class TalkBackSemanticsTest {
    @Test
    fun coversControlsScoresTimersQuestionsTransitionsAndSafety() {
        val keys = TalkBackSemantics.requiredSemanticKeys()
        assertTrue(keys.contains("cd_mute"))
        assertTrue(keys.contains("cd_report"))
        assertTrue(keys.contains("a11y_score_value"))
        assertTrue(keys.contains("a11y_timer_value"))
        assertTrue(keys.contains("a11y_question_prompt"))
        assertTrue(keys.contains("a11y_phase_transition"))
        assertTrue(keys.contains("action_fair"))
    }

    @Test
    fun buildersSetArgsAndLiveRegion() {
        val score = TalkBackSemantics.forScore(8)
        assertEquals("a11y_score_value", score.key)
        assertEquals(listOf("8", "10"), score.args)

        val timer = TalkBackSemantics.forTimer(12)
        assertTrue(timer.liveRegion)
        assertEquals(listOf("12"), timer.args)

        val transition = TalkBackSemantics.forStateTransition("ACTIVE", "RESULT")
        assertTrue(transition.liveRegion)
        assertEquals(listOf("ACTIVE", "RESULT"), transition.args)
    }
}
