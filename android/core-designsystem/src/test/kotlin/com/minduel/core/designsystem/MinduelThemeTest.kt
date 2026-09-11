package com.minduel.core.designsystem

import com.minduel.core.model.ContentLanguage
import org.junit.Assert.assertEquals
import org.junit.Test

class MinduelThemeTest {
    @Test
    fun invariantHolds() {
        assertEquals(48, MinduelDesignTokens.MinimumTouchTargetDp)
    }

    @Test
    fun `Arabic typography is ten percent smaller while English is unchanged`() {
        assertEquals(0.9f, languageFontScaleMultiplier(ContentLanguage.ARABIC), 0f)
        assertEquals(1f, languageFontScaleMultiplier(ContentLanguage.ENGLISH), 0f)
    }
}
