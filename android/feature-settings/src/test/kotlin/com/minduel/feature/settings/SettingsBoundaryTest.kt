package com.minduel.feature.settings

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsBoundaryTest {
    @Test
    fun `settings model excludes secrets and sensitive notification content`() {
        val fields = sequenceOf(
            UserSettings::class.java,
            NotificationSettings::class.java,
            AudioSettings::class.java,
        ).flatMap { it.declaredFields.asSequence() }.map { it.name.lowercase() }.toList()

        listOf("token", "password", "reportnotes", "vector", "strike", "opponentidentity")
            .forEach { prohibited ->
                assertFalse("Settings expose $prohibited", fields.any { prohibited in it })
            }
    }

    @Test
    fun `account settings link to privacy session and deletion controls`() {
        val destinations = AccountSettingsDestination.entries.toSet()

        assertTrue(AccountSettingsDestination.PRIVACY_AND_DATA in destinations)
        assertTrue(AccountSettingsDestination.SESSION_SECURITY in destinations)
        assertTrue(AccountSettingsDestination.DELETE_ACCOUNT in destinations)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `settings update requires idempotency identifier`() {
        UpdateSettingsCommand(defaultSettings(), "")
    }

    private fun defaultSettings() = UserSettings(
        language = SupportedLanguage.ENGLISH,
        notifications = NotificationSettings(NotificationCategory.entries.toSet()),
        accessibility = AccessibilitySettings(false, 1.0f, true),
        audio = AudioSettings(PreferredAudioRoute.SYSTEM_DEFAULT),
    )
}
