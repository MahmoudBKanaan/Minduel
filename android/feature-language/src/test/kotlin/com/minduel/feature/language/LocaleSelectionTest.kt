package com.minduel.feature.language

import com.minduel.core.model.ContentLanguage
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tickets 2324–2325. */
class LocaleSelectionTest {
    @Test
    fun parseExplicitAcceptsEnAndArOnly() {
        assertEquals(ContentLanguage.ENGLISH, LocaleSelection.parseExplicit("en"))
        assertEquals(ContentLanguage.ARABIC, LocaleSelection.parseExplicit("AR"))
    }

    @Test
    fun parseExplicitRejectsRegionalAndUnsupported() {
        assertThrows(IllegalArgumentException::class.java) {
            LocaleSelection.parseExplicit("en-US")
        }
        assertThrows(IllegalArgumentException::class.java) {
            LocaleSelection.parseExplicit("fr")
        }
    }

    @Test
    fun neverInfersFromDeviceLocale() {
        assertNull(LocaleSelection.fromDeviceLocale(Locale.US))
        assertNull(LocaleSelection.fromDeviceLocaleTag("ar-SA"))
        assertNull(ContentLanguage.fromDeviceLocaleTag("en-GB"))
    }

    @Test
    fun rtlTestBuildForcesArabicEffectiveLanguage() {
        val previous = RtlTestBuild.FORCE_ARABIC_RTL
        try {
            RtlTestBuild.FORCE_ARABIC_RTL = true
            assertTrue(RtlTestBuild.isRtlTestBuild())
            assertEquals(
                ContentLanguage.ARABIC,
                RtlTestBuild.effectiveContentLanguage(ContentLanguage.ENGLISH),
            )
            assertEquals(
                ContentDirection.RTL,
                LanguageLayoutPolicy.direction(ContentLanguage.ENGLISH, forceArabicRtl = true),
            )
        } finally {
            RtlTestBuild.FORCE_ARABIC_RTL = previous
        }
    }
}
