package com.minduel.core.datastore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PreferenceNamesTest {
    @Test fun invariantHolds() {
        assertEquals("content_language", PreferenceNames.Language)
        assertTrue(PreferenceNames.FontScale.isNotBlank())
        assertTrue(PreferenceNames.HighContrast.isNotBlank())
        assertTrue(PreferenceNames.ReduceMotion.isNotBlank())
        assertTrue(PreferenceNames.NotificationsEnabled.isNotBlank())
        assertTrue(PreferenceNames.BattleRemindersEnabled.isNotBlank())
    }
}
