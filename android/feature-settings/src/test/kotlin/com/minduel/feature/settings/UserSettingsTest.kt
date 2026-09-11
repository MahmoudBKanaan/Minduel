package com.minduel.feature.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UserSettingsTest {
    @Test
    fun `Arabic selects RTL layout direction`() {
        assertTrue(SupportedLanguage.ARABIC.usesRtl)
        assertFalse(SupportedLanguage.ENGLISH.usesRtl)
    }

    @Test
    fun `only English and Arabic are supported`() {
        assertTrue(SupportedLanguage.entries.map { it.tag }.toSet() == setOf("en", "ar"))
        assertEquals(SupportedLanguage.ENGLISH, SupportedLanguage.parseExplicit("en"))
        assertEquals(SupportedLanguage.ARABIC, SupportedLanguage.parseExplicit("ar"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects regional device locale tags`() {
        SupportedLanguage.parseExplicit("en-US")
    }

    @Test
    fun `never infers language from device locale`() {
        assertEquals(null, SupportedLanguage.fromDeviceLocaleTag("ar-SA"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `sensitive notification preview cannot be enabled`() {
        NotificationSettings(emptySet(), showSensitivePreview = true)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `microphone cannot be enabled by default`() {
        AudioSettings(PreferredAudioRoute.SYSTEM_DEFAULT, microphoneEnabledByDefault = true)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `text scaling outside supported accessibility range is rejected`() {
        AccessibilitySettings(reduceMotion = false, textScale = 2.1f, talkBackOptimisedNavigation = true)
    }
}
