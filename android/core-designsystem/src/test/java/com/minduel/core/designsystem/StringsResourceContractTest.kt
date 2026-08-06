package com.minduel.core.designsystem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Structural contract for design-system strings (ticket 2318).
 * Does not run Android lint; verifies EN/AR resource files and key parity.
 */
class StringsResourceContractTest {

    private val mainRes: File =
        File("src/main/res").takeIf { it.isDirectory }
            ?: File("../core-designsystem/src/main/res").takeIf { it.isDirectory }
            ?: error("designsystem res directory not found")

    @Test
    fun englishAndArabicStringFilesExist() {
        assertTrue(File(mainRes, "values/strings.xml").isFile)
        assertTrue(File(mainRes, "values-ar/strings.xml").isFile)
    }

    @Test
    fun enAndArKeysAreInParity() {
        val en = parseStringNames(File(mainRes, "values/strings.xml"))
        val ar = parseStringNames(File(mainRes, "values-ar/strings.xml"))
        assertEquals("missing in ar: ${en - ar}; extra in ar: ${ar - en}", en, ar)
        assertTrue("expected core UI keys", en.contains("app_name"))
        assertTrue(en.contains("action_continue"))
        assertTrue(en.contains("nav_home"))
        // Ticket 2334 TalkBack keys
        assertTrue(en.contains("a11y_score_value"))
        assertTrue(en.contains("a11y_timer_value"))
        assertTrue(en.contains("a11y_question_prompt"))
        assertTrue(en.contains("a11y_phase_transition"))
        assertTrue(en.contains("a11y_discovery_list"))
        // Ticket 2343 live events
        assertTrue(en.contains("a11y_match_found"))
        assertTrue(en.contains("a11y_score_reveal"))
        assertTrue(en.contains("a11y_reconnect_countdown"))
        assertTrue(en.contains("a11y_round_transition"))
        assertTrue(en.contains("a11y_battle_result"))
    }

    @Test
    fun pluralResourcesExistForEnAndAr() {
        assertTrue(File(mainRes, "values/plurals.xml").isFile)
        assertTrue(File(mainRes, "values-ar/plurals.xml").isFile)
        val ar = File(mainRes, "values-ar/plurals.xml").readText()
        assertTrue(ar.contains("quantity=\"few\""))
        assertTrue(ar.contains("quantity=\"many\""))
    }

    @Test
    fun lintXmlTreatsHardcodedTextAsError() {
        val lint = File(mainRes.parentFile, "lint.xml").takeIf { it.isFile }
            ?: File("lint.xml")
        assertTrue(lint.isFile)
        val text = lint.readText()
        assertTrue(text.contains("HardcodedText"))
        assertTrue(text.contains("severity=\"error\"") || text.contains("severity='error'"))
    }

    private fun parseStringNames(file: File): Set<String> {
        val regex = Regex("""name\s*=\s*"([^"]+)"""")
        return regex.findAll(file.readText()).map { it.groupValues[1] }.toSet()
    }
}
