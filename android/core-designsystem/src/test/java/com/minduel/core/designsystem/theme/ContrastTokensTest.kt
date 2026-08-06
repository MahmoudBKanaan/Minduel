package com.minduel.core.designsystem.theme

import org.junit.Assert.assertTrue
import org.junit.Test

/** Ticket 2341. */
class ContrastTokensTest {
    @Test
    fun tokenisedPairsMeetWcagAaIntent() {
        val results = ContrastTokens.verifyAll()
        assertTrue(results.isNotEmpty())
        results.forEach { (pair, ratio) ->
            val ok = ContrastTokens.meetsAa(pair)
            assertTrue(
                "pair ${pair.foreground.name}/${pair.background.name} role=${pair.role} ratio=$ratio",
                ok,
            )
            assertTrue(ratio > 1.0)
        }
    }

    @Test
    fun aaMinimumsMatchRoles() {
        assertTrue(ContrastTokens.aaMinimum(ContrastRole.NORMAL_TEXT) >= 4.5)
        assertTrue(ContrastTokens.aaMinimum(ContrastRole.LARGE_TEXT) >= 3.0)
        assertTrue(ContrastTokens.aaMinimum(ContrastRole.CONTROL) >= 3.0)
        assertTrue(ContrastTokens.aaMinimum(ContrastRole.FOCUS) >= 3.0)
        assertTrue(ContrastTokens.aaMinimum(ContrastRole.ERROR) >= 4.5)
    }
}
