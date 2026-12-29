package com.accessai.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.accessai.app.BuildConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "accessai_settings")

/**
 * Persists user accessibility preferences, language, speech rate, and backend URL
 * asynchronously using Android DataStore.
 */
class SettingsDataStore(context: Context) {

    private val appContext = context.applicationContext

    val settingsFlow: Flow<UserSettings> = appContext.settingsDataStore.data.map { prefs ->
        UserSettings(
            languageCode = normalizeLanguage(prefs[KEY_LANGUAGE] ?: "en"),
            speechRate = (prefs[KEY_SPEECH_RATE] ?: 1.0f).coerceIn(0.7f, 1.6f),
            highContrastMode = prefs[KEY_HIGH_CONTRAST] ?: false,
            largeTextMode = prefs[KEY_LARGE_TEXT] ?: false,
            saveHistoryEnabled = prefs[KEY_SAVE_HISTORY] ?: true,
            handsFreeVoiceEnabled = prefs[KEY_HANDS_FREE_VOICE] ?: true,
            backendBaseUrl = prefs[KEY_BACKEND_URL]?.takeIf { it.isNotBlank() }
                ?: BuildConfig.DEFAULT_BACKEND_URL,
            caregiverName = prefs[KEY_CAREGIVER_NAME] ?: "",
            caregiverPhone = prefs[KEY_CAREGIVER_PHONE] ?: "",
        )
    }

    suspend fun getCurrent(): UserSettings = settingsFlow.first()

    suspend fun setLanguage(code: String) {
        appContext.settingsDataStore.edit { it[KEY_LANGUAGE] = normalizeLanguage(code) }
    }

    suspend fun setSpeechRate(rate: Float) {
        appContext.settingsDataStore.edit { it[KEY_SPEECH_RATE] = rate.coerceIn(0.7f, 1.6f) }
    }

    suspend fun setHighContrast(enabled: Boolean) {
        appContext.settingsDataStore.edit { it[KEY_HIGH_CONTRAST] = enabled }
    }

    suspend fun setLargeText(enabled: Boolean) {
        appContext.settingsDataStore.edit { it[KEY_LARGE_TEXT] = enabled }
    }

    suspend fun setSaveHistory(enabled: Boolean) {
        appContext.settingsDataStore.edit { it[KEY_SAVE_HISTORY] = enabled }
    }

    suspend fun setHandsFreeVoice(enabled: Boolean) {
        appContext.settingsDataStore.edit { it[KEY_HANDS_FREE_VOICE] = enabled }
    }

    suspend fun setBackendUrl(url: String) {
        val cleaned = url.trim().ifBlank { BuildConfig.DEFAULT_BACKEND_URL }
        appContext.settingsDataStore.edit { it[KEY_BACKEND_URL] = cleaned }
    }

    suspend fun setCaregiverContact(name: String, phone: String) {
        appContext.settingsDataStore.edit {
            it[KEY_CAREGIVER_NAME] = name.trim()
            it[KEY_CAREGIVER_PHONE] = phone.trim()
        }
    }

    companion object {
        private val KEY_LANGUAGE = stringPreferencesKey("language_code")
        private val KEY_SPEECH_RATE = floatPreferencesKey("speech_rate")
        private val KEY_HIGH_CONTRAST = booleanPreferencesKey("high_contrast_mode")
        private val KEY_LARGE_TEXT = booleanPreferencesKey("large_text_mode")
        private val KEY_SAVE_HISTORY = booleanPreferencesKey("save_history_enabled")
        private val KEY_HANDS_FREE_VOICE = booleanPreferencesKey("hands_free_voice_enabled")
        private val KEY_BACKEND_URL = stringPreferencesKey("backend_base_url")
        private val KEY_CAREGIVER_NAME = stringPreferencesKey("caregiver_name")
        private val KEY_CAREGIVER_PHONE = stringPreferencesKey("caregiver_phone")

        fun normalizeLanguage(code: String): String {
            val lower = code.trim().lowercase()
            return if (lower == "hi" || lower == "mr") lower else "en"
        }
    }
}
