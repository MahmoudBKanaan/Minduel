package com.minduel.core.designsystem.a11y

import com.minduel.core.model.ContentLanguage
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Ticket 2344 — Android accessibility scanner / Compose semantics matrix for S-01..S-27 in EN and AR.
 *
 * Runs as unit tests (no device required): validates catalogue completeness, bilingual resource
 * coverage for required semantic keys, and no forbidden live strike tokens in required keys.
 */
class ScreenA11yCatalogueTest {
    private val mainRes: File =
        File("src/main/res").takeIf { it.isDirectory }
            ?: File("../core-designsystem/src/main/res").takeIf { it.isDirectory }
            ?: error("designsystem res directory not found")

    @Test
    fun catalogueContainsExactlyS01ThroughS27() {
        assertTrue(MinduelScreen.requireCompleteCatalogue())
        assertEquals(27, MinduelScreen.entries.size)
        assertEquals("S-01", MinduelScreen.entries.first().id)
        assertEquals("S-27", MinduelScreen.entries.last().id)
        MinduelScreen.entries.forEachIndexed { index, screen ->
            val expected = "S-%02d".format(index + 1)
            assertEquals(expected, screen.id)
        }
    }

    @Test
    fun expectationsCoverBothLanguages() {
        val all = ScreenA11yCatalogue.allLanguageExpectations()
        assertEquals(54, all.size) // 27 screens × 2 languages
        assertEquals(27, all.count { it.language == ContentLanguage.ENGLISH })
        assertEquals(27, all.count { it.language == ContentLanguage.ARABIC })
    }

    @Test
    fun requiredSemanticKeysExistInEnAndArStringResources() {
        val en = parseStringNames(File(mainRes, "values/strings.xml"))
        val ar = parseStringNames(File(mainRes, "values-ar/strings.xml"))
        ScreenA11yCatalogue.allLanguageExpectations().forEach { expectation ->
            expectation.requiredSemanticKeys.forEach { key ->
                assertTrue(
                    "missing EN key $key for ${expectation.screen.id}",
                    en.contains(key),
                )
                assertTrue(
                    "missing AR key $key for ${expectation.screen.id}",
                    ar.contains(key),
                )
            }
        }
    }

    @Test
    fun liveScreensDoNotRequireHiddenStrikeSemantics() {
        val forbidden = ScreenA11yCatalogue.forbiddenLiveTokens()
        ScreenA11yCatalogue.expectations(ContentLanguage.ENGLISH).forEach { expectation ->
            expectation.requiredSemanticKeys.forEach { key ->
                forbidden.forEach { token ->
                    assertFalse(
                        "${expectation.screen.id} key $key must not include $token",
                        key.lowercase().contains(token),
                    )
                }
            }
            assertTrue(expectation.mustNotExposeHiddenStrikes)
        }
    }

    @Test
    fun battleAndRecoveryAnnounceLiveEventsWithoutStrikes() {
        val s15 = ScreenA11yCatalogue.expectations(ContentLanguage.ENGLISH)
            .first { it.screen == MinduelScreen.S15 }
        val s18 = ScreenA11yCatalogue.expectations(ContentLanguage.ARABIC)
            .first { it.screen == MinduelScreen.S18 }
        val s19 = ScreenA11yCatalogue.expectations(ContentLanguage.ENGLISH)
            .first { it.screen == MinduelScreen.S19 }
        val s20 = ScreenA11yCatalogue.expectations(ContentLanguage.ARABIC)
            .first { it.screen == MinduelScreen.S20 }
        assertTrue(s15.requiredSemanticKeys.contains("a11y_match_found"))
        assertTrue(s18.requiredSemanticKeys.contains("a11y_score_value"))
        assertTrue(s19.requiredSemanticKeys.contains("a11y_reconnect_countdown"))
        assertTrue(s20.requiredSemanticKeys.contains("a11y_battle_result"))
    }

    private fun parseStringNames(file: File): Set<String> {
        val regex = Regex("""name\s*=\s*"([^"]+)"""")
        return regex.findAll(file.readText()).map { it.groupValues[1] }.toSet()
    }
}
