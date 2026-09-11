package com.minduel.feature.consent

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConsentSelectionTest {
    @Test
    fun profilingAndMatchingAreRequiredToContinue() {
        val base = ConsentSelection(adult = true, terms = true, privacyCommunity = true)

        assertFalse(base.mandatoryAccepted)
        assertFalse(base.copy(profiling = true).mandatoryAccepted)
        assertTrue(base.copy(profiling = true, matching = true).mandatoryAccepted)
    }

    @Test
    fun analyticsRemainsOptional() {
        val required =
            ConsentSelection(
                adult = true,
                terms = true,
                privacyCommunity = true,
                profiling = true,
                matching = true,
            )

        assertTrue(required.mandatoryAccepted)
        assertFalse(required.allSelected)
        assertTrue(required.copy(analytics = true).allSelected)
    }
}
