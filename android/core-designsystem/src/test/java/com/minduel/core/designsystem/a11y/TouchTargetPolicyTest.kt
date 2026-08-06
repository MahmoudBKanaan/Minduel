package com.minduel.core.designsystem.a11y

import com.minduel.core.designsystem.MinduelDesignTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ticket 2336. */
class TouchTargetPolicyTest {
    @Test
    fun androidMinimumIs48Dp() {
        assertEquals(48, MinduelDesignTokens.MinimumTouchTargetDp)
        assertTrue(TouchTargetPolicy.meetsAndroidMinimum(48f, 48f))
        assertFalse(TouchTargetPolicy.meetsAndroidMinimum(40f, 48f))
        assertFalse(TouchTargetPolicy.meetsAndroidMinimum(48f, 40f))
    }

    @Test
    fun adminWebMinimumIs44CssPx() {
        assertEquals(44, TouchTargetPolicy.MinimumAdminWebCssPx)
        assertEquals(44, MinduelDesignTokens.MinimumAdminTargetCssPx)
        assertTrue(TouchTargetPolicy.meetsAdminWebMinimum(44f, 44f))
        assertFalse(TouchTargetPolicy.meetsAdminWebMinimum(32f, 44f))
    }
}
