package com.minduel.core.designsystem.a11y

import com.minduel.core.model.ContentLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ticket 2337. */
class FocusOrderPolicyTest {
    @Test
    fun readingDirectionMatchesLanguage() {
        assertEquals(
            FocusOrderPolicy.ReadingDirection.LTR,
            FocusOrderPolicy.readingDirection(ContentLanguage.ENGLISH),
        )
        assertEquals(
            FocusOrderPolicy.ReadingDirection.RTL,
            FocusOrderPolicy.readingDirection(ContentLanguage.ARABIC),
        )
    }

    @Test
    fun orderedFocusKeepsLogicalSequenceInRtl() {
        val order =
            FocusOrderPolicy.orderedFocusIds(
                ContentLanguage.ARABIC,
                primaryActions = listOf("continue"),
                contentItems = listOf("item1", "item2"),
                secondaryActions = listOf("cancel"),
            )
        assertEquals(listOf("continue", "item1", "item2", "cancel"), order)
        assertTrue(FocusOrderPolicy.isLogicalOrder(order, order))
        assertFalse(FocusOrderPolicy.isLogicalOrder(order, order.reversed()))
    }

    @Test
    fun battleAndAdminOrdersAreDefined() {
        assertTrue(FocusOrderPolicy.battleLiveControlOrder().contains("submit_score"))
        assertEquals("skip_to_main", FocusOrderPolicy.adminShellOrder().first())
    }
}
