package com.minduel.core.designsystem.layout

import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ticket 2333. */
class StartEndLayoutTest {
    @Test
    fun paddingUsesStartEnd() {
        val padding = StartEndLayout.padding(start = 8.dp, end = 16.dp)
        // Compose resolves start/end against layout direction.
        assertEquals(8.dp, padding.calculateStartPadding(LayoutDirection.Ltr))
        assertEquals(16.dp, padding.calculateEndPadding(LayoutDirection.Ltr))
        assertEquals(8.dp, padding.calculateStartPadding(LayoutDirection.Rtl))
        assertEquals(16.dp, padding.calculateEndPadding(LayoutDirection.Rtl))
    }

    @Test
    fun resolvePhysicalMapsStartEndByDirection() {
        assertEquals(
            PhysicalSide.LEFT,
            StartEndLayout.resolvePhysical(Edge.START, LayoutDirection.Ltr),
        )
        assertEquals(
            PhysicalSide.RIGHT,
            StartEndLayout.resolvePhysical(Edge.START, LayoutDirection.Rtl),
        )
        assertEquals(
            PhysicalSide.LEFT,
            StartEndLayout.resolvePhysical(Edge.PHYSICAL_LEFT, LayoutDirection.Rtl),
        )
    }

    @Test
    fun logicalEdgesPreferred() {
        assertTrue(StartEndLayout.isLogicalEdge(Edge.START))
        assertTrue(StartEndLayout.isLogicalEdge(Edge.END))
        assertFalse(StartEndLayout.isLogicalEdge(Edge.PHYSICAL_LEFT))
        assertTrue(LayoutEdgeTokens.ForbiddenUiTokens.contains("paddingLeft"))
    }
}
