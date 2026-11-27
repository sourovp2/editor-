package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.privacyDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "docugenius_local_preferences"
)

enum class ThemePreference(val key: String, val label: String) {
    SYSTEM("system", "System"),
    LIGHT("light", "Paper Light"),
    DARK("dark", "Vault Dark");

    companion object {
        fun fromKey(key: String?): ThemePreference =
            entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

/**
 * Local-only DataStore storing ONLY UI appearance and temporary cache auto-delete timer.
 * Zero user identity, zero document metadata, zero history, zero cloud sync.
 */
class PrivacyPreferences(private val context: Context) {

    companion object {
        private val KEY_RETENTION_MINUTES = intPreferencesKey("ephemeral_retention_minutes")
        private val KEY_THEME_MODE = stringPreferencesKey("ui_theme_mode")
        const val DEFAULT_RETENTION_MINUTES = 10
        const val RETENTION_ON_EXIT = 0
        val RETENTION_OPTIONS_MINUTES = listOf(0, 5, 10, 15, 30)
    }

    val retentionMinutesFlow: Flow<Int> = context.privacyDataStore.data.map { prefs ->
        prefs[KEY_RETENTION_MINUTES] ?: DEFAULT_RETENTION_MINUTES
    }

    val themePreferenceFlow: Flow<ThemePreference> = context.privacyDataStore.data.map { prefs ->
        ThemePreference.fromKey(prefs[KEY_THEME_MODE])
    }

    suspend fun setRetentionMinutes(minutes: Int) {
        val sanitized = if (minutes in RETENTION_OPTIONS_MINUTES) minutes else DEFAULT_RETENTION_MINUTES
        context.privacyDataStore.edit { prefs ->
            prefs[KEY_RETENTION_MINUTES] = sanitized
        }
    }

    suspend fun setThemePreference(preference: ThemePreference) {
        context.privacyDataStore.edit { prefs ->
            prefs[KEY_THEME_MODE] = preference.key
        }
    }
}
