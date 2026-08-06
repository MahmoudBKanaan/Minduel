package com.minduel.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.minduel.core.model.ContentLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.minduelPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(name = "minduel_preferences")

public class MinduelPreferences(context: Context) {
    private val dataStore: DataStore<Preferences> = context.applicationContext.minduelPreferencesDataStore

    public val language: Flow<ContentLanguage?> = dataStore.data.map { preferences ->
        preferences[LanguageKey]?.let(ContentLanguage::fromWireName)
    }

    public val onboardingComplete: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[OnboardingKey] ?: false
    }

    public suspend fun setLanguage(language: ContentLanguage): Unit {
        dataStore.edit { it[LanguageKey] = language.wireName }
    }

    public suspend fun setOnboardingComplete(complete: Boolean): Unit {
        dataStore.edit { it[OnboardingKey] = complete }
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

    private companion object {
        val LanguageKey: Preferences.Key<String> = stringPreferencesKey(PreferenceNames.Language)
        val OnboardingKey: Preferences.Key<Boolean> = booleanPreferencesKey(PreferenceNames.OnboardingComplete)
        val InstallationIdKey: Preferences.Key<String> = stringPreferencesKey(PreferenceNames.InstallationId)
    }
}
