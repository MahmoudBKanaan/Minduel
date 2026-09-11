package com.minduel.core.designsystem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class NavigationIconContractTest {
    @Test
    fun bottomNavigationContainsTheFiveDesignedDestinations() {
        assertEquals(
            listOf(
                MinduelNavigationItem.DISCOVER,
                MinduelNavigationItem.MATCH,
                MinduelNavigationItem.COMMUNITY,
                MinduelNavigationItem.HISTORY,
                MinduelNavigationItem.PROFILE,
            ),
            MinduelNavigationItem.entries,
        )
    }

    @Test
    fun everyDestinationUsesItsOwnReferenceIcon() {
        val glyphs = MinduelNavigationItem.entries.map(::navigationGlyph)

        assertEquals(MinduelGlyph.COMPASS, navigationGlyph(MinduelNavigationItem.DISCOVER))
        assertEquals(MinduelGlyph.SHUFFLE, navigationGlyph(MinduelNavigationItem.MATCH))
        assertEquals(MinduelGlyph.COMMUNITY, navigationGlyph(MinduelNavigationItem.COMMUNITY))
        assertEquals(MinduelGlyph.HISTORY, navigationGlyph(MinduelNavigationItem.HISTORY))
        assertEquals(MinduelGlyph.PROFILE, navigationGlyph(MinduelNavigationItem.PROFILE))
        assertEquals(glyphs.size, glyphs.distinct().size)
        assertNotEquals(MinduelGlyph.SEARCH, navigationGlyph(MinduelNavigationItem.DISCOVER))
    }
}
