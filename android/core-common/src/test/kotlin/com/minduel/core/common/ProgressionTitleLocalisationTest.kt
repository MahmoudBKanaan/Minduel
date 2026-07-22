package com.minduel.core.common

import java.nio.file.Files
import java.nio.file.Path
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Android localisation for progression titles 0..9 (tickets 1328–1346).
 *
 * Arabic copy is provisional pending final professional review (KB Appendix B).
 */
public class ProgressionTitleLocalisationTest {
    @Test
    public fun starterTitleIndex0EnglishAndArabic() {
        assertEquals("Starter", value("values/strings.xml", "progression_title_starter"))
        assertEquals("مبتدئ", value("values-ar/strings.xml", "progression_title_starter"))
    }

    @Test
    public fun explorerTitleIndex1EnglishAndArabic() {
        assertEquals("Explorer", value("values/strings.xml", "progression_title_explorer"))
        assertEquals("مستكشف", value("values-ar/strings.xml", "progression_title_explorer"))
    }

    @Test
    public fun conversationalistTitleIndex2EnglishAndArabic() {
        assertEquals(
            "Conversationalist",
            value("values/strings.xml", "progression_title_conversationalist"),
        )
        assertEquals("محاور", value("values-ar/strings.xml", "progression_title_conversationalist"))
    }

    @Test
    public fun challengerTitleIndex3EnglishAndArabic() {
        assertEquals("Challenger", value("values/strings.xml", "progression_title_challenger"))
        assertEquals("متحدٍ", value("values-ar/strings.xml", "progression_title_challenger"))
    }

    @Test
    public fun thinkerTitleIndex4EnglishAndArabic() {
        assertEquals("Thinker", value("values/strings.xml", "progression_title_thinker"))
        assertEquals("مفكر", value("values-ar/strings.xml", "progression_title_thinker"))
    }

    @Test
    public fun strategistTitleIndex5EnglishAndArabic() {
        assertEquals("Strategist", value("values/strings.xml", "progression_title_strategist"))
        assertEquals("استراتيجي", value("values-ar/strings.xml", "progression_title_strategist"))
    }

    @Test
    public fun scholarTitleIndex6EnglishAndArabic() {
        assertEquals("Scholar", value("values/strings.xml", "progression_title_scholar"))
        assertEquals("باحث", value("values-ar/strings.xml", "progression_title_scholar"))
    }

    @Test
    public fun expertPlayerTitleIndex7EnglishAndArabic() {
        assertEquals("Expert Player", value("values/strings.xml", "progression_title_expert_player"))
        assertEquals("لاعب خبير", value("values-ar/strings.xml", "progression_title_expert_player"))
    }

    @Test
    public fun championTitleIndex8EnglishAndArabic() {
        assertEquals("Champion", value("values/strings.xml", "progression_title_champion"))
        assertEquals("بطل", value("values-ar/strings.xml", "progression_title_champion"))
    }

    @Test
    public fun masterPlayerTitleIndex9EnglishAndArabic() {
        assertEquals("Master Player", value("values/strings.xml", "progression_title_master_player"))
        assertEquals(
            "اللاعب المتمكن",
            value("values-ar/strings.xml", "progression_title_master_player"),
        )
    }

    @Test
    public fun arabicResourcesDocumentPendingProfessionalReview() {
        val arabicXml = Files.readString(resourcePath("values-ar/strings.xml"))
        assertTrue(arabicXml.contains("PENDING_PROFESSIONAL_REVIEW"))
    }

    private fun value(relative: String, name: String): String {
        val document =
            DocumentBuilderFactory.newInstance()
                .newDocumentBuilder()
                .parse(resourcePath(relative).toFile())
        val nodes = document.getElementsByTagName("string")
        for (i in 0 until nodes.length) {
            val element = nodes.item(i) as org.w3c.dom.Element
            if (element.getAttribute("name") == name) {
                return element.textContent
            }
        }
        throw IllegalArgumentException("string resource not found: $name in $relative")
    }

    private fun resourcePath(relative: String): Path {
        var directory = Path.of(System.getProperty("user.dir")).toAbsolutePath()
        repeat(8) {
            val candidate = directory.resolve("src/main/res/$relative")
            if (Files.isRegularFile(candidate)) {
                return candidate
            }
            val moduleCandidate =
                directory.resolve("core-common/src/main/res/$relative")
            if (Files.isRegularFile(moduleCandidate)) {
                return moduleCandidate
            }
            val androidCandidate =
                directory.resolve("android/core-common/src/main/res/$relative")
            if (Files.isRegularFile(androidCandidate)) {
                return androidCandidate
            }
            directory = directory.parent ?: return@repeat
        }
        throw IllegalStateException("resource not found: $relative")
    }
}
