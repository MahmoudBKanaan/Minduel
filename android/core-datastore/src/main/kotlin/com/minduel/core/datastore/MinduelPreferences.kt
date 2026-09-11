package com.minduel.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.minduel.core.model.ContentLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.minduelPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(name = "minduel_preferences")

public data class AccessibilityPreferences(
    val fontScale: Float = 1f,
    val highContrast: Boolean = false,
    val reduceMotion: Boolean = false,
)

public data class NotificationPreferences(
    val enabled: Boolean = true,
    val battleReminders: Boolean = true,
)

public class MinduelPreferences(
    context: Context,
) {
    private val dataStore: DataStore<Preferences> = context.applicationContext.minduelPreferencesDataStore
    @Volatile private var cachedAuthenticationDeviceId: String? = null

    public val language: Flow<ContentLanguage?> =
        dataStore.data.map { preferences ->
            preferences[LanguageKey]?.let(ContentLanguage::fromWireName)
        }

    public val onboardingComplete: Flow<Boolean> =
        dataStore.data.map { preferences ->
            preferences[OnboardingKey] ?: false
        }

    public val accessibility: Flow<AccessibilityPreferences> =
        dataStore.data.map { preferences ->
            AccessibilityPreferences(
                fontScale = (preferences[FontScaleKey] ?: 1f).coerceIn(0.85f, 1.5f),
                highContrast = preferences[HighContrastKey] ?: false,
                reduceMotion = preferences[ReduceMotionKey] ?: false,
            )
        }

    public val notifications: Flow<NotificationPreferences> =
        dataStore.data.map { preferences ->
            NotificationPreferences(
                enabled = preferences[NotificationsEnabledKey] ?: true,
                battleReminders = preferences[BattleRemindersEnabledKey] ?: true,
            )
        }

    public val hapticsEnabled: Flow<Boolean> = dataStore.data.map { it[HapticsEnabledKey] ?: true }

    public suspend fun setLanguage(language: ContentLanguage) {
        dataStore.edit { it[LanguageKey] = language.wireName }
    }

    public suspend fun setOnboardingComplete(complete: Boolean) {
        dataStore.edit { it[OnboardingKey] = complete }
    }

    public suspend fun setAccessibility(value: AccessibilityPreferences) {
        dataStore.edit {
            it[FontScaleKey] = value.fontScale.coerceIn(0.85f, 1.5f)
            it[HighContrastKey] = value.highContrast
            it[ReduceMotionKey] = value.reduceMotion
        }
    }

    public suspend fun setNotifications(value: NotificationPreferences) {
        dataStore.edit {
            it[NotificationsEnabledKey] = value.enabled
            it[BattleRemindersEnabledKey] = value.battleReminders
        }
    }

    public suspend fun setHapticsEnabled(enabled: Boolean) {
        dataStore.edit { it[HapticsEnabledKey] = enabled }
    }

    /** Returns an app-scoped random identifier; it is not derived from hardware. */
    public suspend fun getOrCreateInstallationId(): String {
        dataStore.data.first()[InstallationIdKey]?.let { return it }
        val generated = UUID.randomUUID().toString()
        var resolved = generated
        dataStore.edit { preferences ->
            resolved = preferences[InstallationIdKey] ?: generated
            preferences[InstallationIdKey] = resolved
        }
        return resolved
    }

    public suspend fun authenticationDeviceId(): String {
        cachedAuthenticationDeviceId?.let { return it }
        return (dataStore.data.first()[AuthenticationDeviceIdKey] ?: getOrCreateInstallationId()).also {
            cachedAuthenticationDeviceId = it
        }
    }

    /** Non-blocking credential-refresh lookup, populated during application startup. */
    public fun cachedAuthenticationDeviceId(): String? = cachedAuthenticationDeviceId

    public suspend fun setAuthenticationDeviceId(value: String) {
        dataStore.edit { it[AuthenticationDeviceIdKey] = value }
        cachedAuthenticationDeviceId = value
    }

    private companion object {
        val AuthenticationDeviceIdKey: Preferences.Key<String> = stringPreferencesKey("authentication_device_id")
        val LanguageKey: Preferences.Key<String> = stringPreferencesKey(PreferenceNames.Language)
        val OnboardingKey: Preferences.Key<Boolean> = booleanPreferencesKey(PreferenceNames.OnboardingComplete)
        val InstallationIdKey: Preferences.Key<String> = stringPreferencesKey(PreferenceNames.InstallationId)
        val FontScaleKey: Preferences.Key<Float> = floatPreferencesKey(PreferenceNames.FontScale)
        val HighContrastKey: Preferences.Key<Boolean> = booleanPreferencesKey(PreferenceNames.HighContrast)
        val ReduceMotionKey: Preferences.Key<Boolean> = booleanPreferencesKey(PreferenceNames.ReduceMotion)
        val NotificationsEnabledKey: Preferences.Key<Boolean> = booleanPreferencesKey(PreferenceNames.NotificationsEnabled)
        val BattleRemindersEnabledKey: Preferences.Key<Boolean> =
            booleanPreferencesKey(PreferenceNames.BattleRemindersEnabled)
        val HapticsEnabledKey: Preferences.Key<Boolean> = booleanPreferencesKey(PreferenceNames.HapticsEnabled)
    }
}
