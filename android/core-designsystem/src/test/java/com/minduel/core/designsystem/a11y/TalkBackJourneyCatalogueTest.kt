package com.minduel.core.designsystem.a11y

import com.minduel.core.model.ContentLanguage
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Ticket 2348 — TalkBack journey scripts for first-run, assessment, queue, battle,
 * report/block, privacy and deletion in both languages.
 */
class TalkBackJourneyCatalogueTest {
    private val mainRes: File =
        File("src/main/res").takeIf { it.isDirectory }
            ?: File("../core-designsystem/src/main/res").takeIf { it.isDirectory }
            ?: error("res missing")

    @Test
    fun coversRequiredJourneysInBothLanguages() {
        val pairs = TalkBackJourneyCatalogue.allJourneysBothLanguages()
        assertEquals(TalkBackJourney.entries.size * 2, pairs.size)
        TalkBackJourney.entries.forEach { journey ->
            assertTrue(TalkBackJourneyCatalogue.steps(journey).isNotEmpty())
        }
    }

    @Test
    fun stepsDoNotLeakHiddenStrikes() {
        TalkBackJourney.entries.forEach { journey ->
            TalkBackJourneyCatalogue.steps(journey).forEach { step ->
                assertTrue(
                    "strike leak in ${journey.id}/${step.screen.id}",
                    TalkBackJourneyCatalogue.assertNoHiddenStrikeLeak(step),
                )
            }
        }
    }

    @Test
    fun announcementKeysExistInEnAndArResources() {
        val en = parseNames(File(mainRes, "values/strings.xml"))
        val ar = parseNames(File(mainRes, "values-ar/strings.xml"))
        TalkBackJourney.entries.forEach { journey ->
            TalkBackJourneyCatalogue.steps(journey).forEach { step ->
                (step.announcementKeys + step.focusTargetKeys).forEach { key ->
                    assertTrue("missing EN $key", en.contains(key))
                    assertTrue("missing AR $key", ar.contains(key))
                }
            }
        }
        // languages covered structurally
        assertTrue(ContentLanguage.entries.size == 2)
    }

    private fun parseNames(file: File): Set<String> =
        Regex("""name\s*=\s*"([^"]+)"""").findAll(file.readText()).map { it.groupValues[1] }.toSet()
}
