package com.minduel.core.designsystem.a11y

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ticket 2340. */
class NonColorStatusSemanticsTest {
    @Test
    fun everyStatusHasIconAndText() {
        assertTrue(NonColorStatusSemantics.allKindsProvideNonColorCue())
        StatusKind.entries.forEach { kind ->
            val p = NonColorStatusSemantics.presentation(kind)
            assertTrue(p.iconToken.isNotBlank())
            assertTrue(p.textLabelKey.isNotBlank())
            assertFalse(p.usesColourAlone())
        }
    }
}
