package com.minduel.core.designsystem.a11y

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ticket 2349 — safety controls within two actions at max font scale. */
class BattleSafetyReachabilityTest {
    @Test
    fun allScalesKeepSafetyWithinTwoActions() {
        listOf(1.0f, 1.3f, 2.0f).forEach { scale ->
            assertTrue(BattleSafetyReachability.allWithinTwoActions(scale))
            assertTrue(BattleSafetyReachability.maxActionsRequired(scale) <= 2)
        }
    }

    @Test
    fun atMaximumScaleMuteAndLeaveAreImmediate() {
        val plan = BattleSafetyReachability.plan(2.0f)
        val mute = plan.first { it.control == BattleSafetyReachability.SafetyControl.MUTE }
        val leave = plan.first { it.control == BattleSafetyReachability.SafetyControl.LEAVE }
        assertEquals(0, mute.actionsRequired)
        assertEquals(0, leave.actionsRequired)
        val block = plan.first { it.control == BattleSafetyReachability.SafetyControl.BLOCK }
        assertTrue(block.actionsRequired <= 2)
    }
}
