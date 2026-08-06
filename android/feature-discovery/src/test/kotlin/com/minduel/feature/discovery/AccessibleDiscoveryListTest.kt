package com.minduel.feature.discovery

import com.minduel.core.model.ContentLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ticket 2335. */
class AccessibleDiscoveryListTest {
    @Test
    fun everyCanvasCapabilityHasListEquivalent() {
        AccessibleDiscoveryList.allCapabilities().forEach { capability ->
            assertTrue(AccessibleDiscoveryList.supports(capability))
        }
        assertEquals(7, AccessibleDiscoveryList.allCapabilities().size)
    }

    @Test
    fun projectsSummariesToLinearListWithFilters() {
        val items =
            listOf(
                CompetitionSummary("c1", ContentLanguage.ENGLISH, true, "GENERAL"),
                CompetitionSummary("c2", ContentLanguage.ARABIC, true, "SCIENCE"),
            )
        val list =
            AccessibleDiscoveryList.fromSummaries(
                items,
                mapOf("c1" to "Debate", "c2" to "علوم"),
            )
        assertEquals(2, list.size)
        assertEquals("Debate", list.first { it.id == "c1" }.title)

        val filtered =
            AccessibleDiscoveryList.filter(
                list,
                query = "deb",
                language = ContentLanguage.ENGLISH,
            )
        assertEquals(1, filtered.size)
        assertEquals("c1", filtered.single().id)
    }
}
