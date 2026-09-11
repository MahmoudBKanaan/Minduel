package com.minduel.core.designsystem.a11y

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ticket 2342. */
class FontScaleLayoutPolicyTest {
    @Test
    fun clampsAndSupportsDeclaredScaleRange() {
        assertEquals(1.0f, FontScaleLayoutPolicy.clampFontScale(0.5f))
        assertEquals(2.0f, FontScaleLayoutPolicy.clampFontScale(3.0f))
        assertTrue(FontScaleLayoutPolicy.isSupportedFontScale(1.0f))
        assertTrue(FontScaleLayoutPolicy.isSupportedFontScale(2.0f))
        assertFalse(FontScaleLayoutPolicy.isSupportedFontScale(2.1f))
    }

    @Test
    fun interactiveTargetsNeverBelow48dp() {
        assertTrue(FontScaleLayoutPolicy.minInteractiveSize(1.0f).value >= 48f)
        assertTrue(FontScaleLayoutPolicy.minInteractiveSize(2.0f).value >= 48f)
    }

    @Test
    fun safetyChromeGrowsWithoutOverlap() {
        val h1 = FontScaleLayoutPolicy.safetyChromeMinHeight(1.0f, 4).value
        val h2 = FontScaleLayoutPolicy.safetyChromeMinHeight(2.0f, 4).value
        assertTrue(h2 >= h1)
        assertTrue(FontScaleLayoutPolicy.safetyControlSpacing(2.0f).value >= 8f)
    }

    @Test
    fun detectsClipRiskAndScrollNeed() {
        assertTrue(FontScaleLayoutPolicy.wouldClipSafetyControls(40f, 2.0f, 4))
        assertFalse(FontScaleLayoutPolicy.wouldClipSafetyControls(400f, 1.0f, 4))
        assertTrue(FontScaleLayoutPolicy.scrollRequiredWhenScaled(500f, 400f, 1.5f))
    }
}
