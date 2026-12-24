package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ai.FallbackProvider
import com.example.ui.theme.HolidayMode
import com.example.ui.theme.JarvisAccentTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "jarvis_settings"
)

data class JarvisSettings(
    val accentTheme: JarvisAccentTheme = JarvisAccentTheme.STARK_CYAN,
    val reduceAnimations: Boolean = false,
    val ttsEnabled: Boolean = true,
    val ttsSpeechRate: Float = 1.0f,
    val ttsPitch: Float = 1.0f,
    val continuousVoice: Boolean = false,
    val wakeWordEnabled: Boolean = false,
    val wakeWordPhrase: String = "Vasea",
    val backgroundListening: Boolean = false,
    val userName: String = "",
    val biometricLockEnabled: Boolean = true,
    val biometricLockPrivateTabs: Boolean = false,
    val liveInternetEnabled: Boolean = true,
    val detailedAnswersEnabled: Boolean = true,
    val holidayMode: HolidayMode = HolidayMode.AUTO,
    val dismissedHolidayKey: String = "",
    val fallbackAiEnabled: Boolean = true,
    val fallbackProvider: FallbackProvider = FallbackProvider.AUTO_POLLINATIONS,
    val fallbackEndpoint: String = "",
    val fallbackModel: String = "",
    val fallbackApiKey: String = "",
    val customPrankLinesJson: String = "",
    val prankVoicePresetId: String = "normal",
    val customRoutinesJson: String = ""
)

class SettingsRepository(private val context: Context) {
    private object Keys {
        val ACCENT_THEME = stringPreferencesKey("accent_theme")
        val REDUCE_ANIMATIONS = booleanPreferencesKey("reduce_animations")
        val TTS_ENABLED = booleanPreferencesKey("tts_enabled")
        val TTS_SPEECH_RATE = floatPreferencesKey("tts_speech_rate")
        val TTS_PITCH = floatPreferencesKey("tts_pitch")
        val CONTINUOUS_VOICE = booleanPreferencesKey("continuous_voice")
        val WAKE_WORD_ENABLED = booleanPreferencesKey("wake_word_enabled")
        val WAKE_WORD_PHRASE = stringPreferencesKey("wake_word_phrase")
        val BACKGROUND_LISTENING = booleanPreferencesKey("background_listening")
        val USER_NAME = stringPreferencesKey("user_name")
        val BIOMETRIC_LOCK_ENABLED = booleanPreferencesKey("biometric_lock_enabled")
        val BIOMETRIC_LOCK_PRIVATE_TABS = booleanPreferencesKey("biometric_lock_private_tabs")
        val LIVE_INTERNET_ENABLED = booleanPreferencesKey("live_internet_enabled")
        val DETAILED_ANSWERS_ENABLED = booleanPreferencesKey("detailed_answers_enabled")
        val HOLIDAY_MODE = stringPreferencesKey("holiday_mode")
        val DISMISSED_HOLIDAY_KEY = stringPreferencesKey("dismissed_holiday_key")
        val FALLBACK_AI_ENABLED = booleanPreferencesKey("fallback_ai_enabled")
        val FALLBACK_PROVIDER = stringPreferencesKey("fallback_provider")
        val FALLBACK_ENDPOINT = stringPreferencesKey("fallback_endpoint")
        val FALLBACK_MODEL = stringPreferencesKey("fallback_model")
        val FALLBACK_API_KEY = stringPreferencesKey("fallback_api_key")
        val CUSTOM_PRANK_LINES_JSON = stringPreferencesKey("custom_prank_lines_json")
        val PRANK_VOICE_PRESET_ID = stringPreferencesKey("prank_voice_preset_id")
        val CUSTOM_ROUTINES_JSON = stringPreferencesKey("custom_routines_json")
    }

    val settingsFlow: Flow<JarvisSettings> = context.settingsDataStore.data.map { prefs ->
        JarvisSettings(
            accentTheme = JarvisAccentTheme.fromId(prefs[Keys.ACCENT_THEME] ?: JarvisAccentTheme.STARK_CYAN.id),
            reduceAnimations = prefs[Keys.REDUCE_ANIMATIONS] ?: false,
            ttsEnabled = prefs[Keys.TTS_ENABLED] ?: true,
            ttsSpeechRate = prefs[Keys.TTS_SPEECH_RATE] ?: 1.0f,
            ttsPitch = prefs[Keys.TTS_PITCH] ?: 1.0f,
            continuousVoice = prefs[Keys.CONTINUOUS_VOICE] ?: false,
            wakeWordEnabled = prefs[Keys.WAKE_WORD_ENABLED] ?: false,
            wakeWordPhrase = prefs[Keys.WAKE_WORD_PHRASE] ?: "Vasea",
            backgroundListening = prefs[Keys.BACKGROUND_LISTENING] ?: false,
            userName = prefs[Keys.USER_NAME] ?: "",
            biometricLockEnabled = prefs[Keys.BIOMETRIC_LOCK_ENABLED] ?: true,
            biometricLockPrivateTabs = prefs[Keys.BIOMETRIC_LOCK_PRIVATE_TABS] ?: false,
            liveInternetEnabled = prefs[Keys.LIVE_INTERNET_ENABLED] ?: true,
            detailedAnswersEnabled = prefs[Keys.DETAILED_ANSWERS_ENABLED] ?: true,
            holidayMode = HolidayMode.fromId(prefs[Keys.HOLIDAY_MODE] ?: HolidayMode.AUTO.id),
            dismissedHolidayKey = prefs[Keys.DISMISSED_HOLIDAY_KEY] ?: "",
            fallbackAiEnabled = prefs[Keys.FALLBACK_AI_ENABLED] ?: true,
            fallbackProvider = FallbackProvider.fromId(prefs[Keys.FALLBACK_PROVIDER] ?: FallbackProvider.AUTO_POLLINATIONS.id),
            fallbackEndpoint = prefs[Keys.FALLBACK_ENDPOINT] ?: "",
            fallbackModel = prefs[Keys.FALLBACK_MODEL] ?: "",
            fallbackApiKey = prefs[Keys.FALLBACK_API_KEY] ?: "",
            customPrankLinesJson = prefs[Keys.CUSTOM_PRANK_LINES_JSON] ?: "",
            prankVoicePresetId = prefs[Keys.PRANK_VOICE_PRESET_ID] ?: "normal",
            customRoutinesJson = prefs[Keys.CUSTOM_ROUTINES_JSON] ?: ""
        )
    }

    suspend fun setAccentTheme(theme: JarvisAccentTheme) {
        context.settingsDataStore.edit { it[Keys.ACCENT_THEME] = theme.id }
    }

    suspend fun setReduceAnimations(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.REDUCE_ANIMATIONS] = enabled }
    }

    suspend fun setTtsEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.TTS_ENABLED] = enabled }
    }

    suspend fun setTtsSpeechRate(rate: Float) {
        context.settingsDataStore.edit { it[Keys.TTS_SPEECH_RATE] = rate.coerceIn(0.6f, 1.6f) }
    }

    suspend fun setTtsPitch(pitch: Float) {
        context.settingsDataStore.edit { it[Keys.TTS_PITCH] = pitch.coerceIn(0.7f, 1.4f) }
    }

    suspend fun setContinuousVoice(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.CONTINUOUS_VOICE] = enabled }
    }

    suspend fun setWakeWordEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.WAKE_WORD_ENABLED] = enabled }
    }

    suspend fun setWakeWordPhrase(phrase: String) {
        val cleaned = phrase.trim().ifBlank { "Vasea" }
        context.settingsDataStore.edit { it[Keys.WAKE_WORD_PHRASE] = cleaned }
    }

    suspend fun setBackgroundListening(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.BACKGROUND_LISTENING] = enabled }
    }

    suspend fun setUserName(name: String) {
        context.settingsDataStore.edit { it[Keys.USER_NAME] = name.trim() }
    }

    suspend fun setBiometricLockEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.BIOMETRIC_LOCK_ENABLED] = enabled }
    }

    suspend fun setBiometricLockPrivateTabs(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.BIOMETRIC_LOCK_PRIVATE_TABS] = enabled }
    }

    suspend fun setLiveInternetEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.LIVE_INTERNET_ENABLED] = enabled }
    }

    suspend fun setDetailedAnswersEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.DETAILED_ANSWERS_ENABLED] = enabled }
    }

    suspend fun setHolidayMode(mode: HolidayMode) {
        context.settingsDataStore.edit { it[Keys.HOLIDAY_MODE] = mode.id }
    }

    suspend fun setDismissedHolidayKey(key: String) {
        context.settingsDataStore.edit { it[Keys.DISMISSED_HOLIDAY_KEY] = key }
    }

    suspend fun setFallbackAiEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.FALLBACK_AI_ENABLED] = enabled }
    }

    suspend fun setFallbackProvider(provider: FallbackProvider) {
        context.settingsDataStore.edit { it[Keys.FALLBACK_PROVIDER] = provider.id }
    }

    suspend fun setFallbackEndpoint(endpoint: String) {
        context.settingsDataStore.edit { it[Keys.FALLBACK_ENDPOINT] = endpoint.trim() }
    }

    suspend fun setFallbackModel(model: String) {
        context.settingsDataStore.edit { it[Keys.FALLBACK_MODEL] = model.trim() }
    }

    suspend fun setFallbackApiKey(apiKey: String) {
        context.settingsDataStore.edit { it[Keys.FALLBACK_API_KEY] = apiKey.trim() }
    }

    suspend fun setCustomPrankLinesJson(json: String) {
        context.settingsDataStore.edit { it[Keys.CUSTOM_PRANK_LINES_JSON] = json }
    }

    suspend fun setPrankVoicePresetId(presetId: String) {
        context.settingsDataStore.edit { it[Keys.PRANK_VOICE_PRESET_ID] = presetId }
    }

    suspend fun setCustomRoutinesJson(json: String) {
        context.settingsDataStore.edit { it[Keys.CUSTOM_ROUTINES_JSON] = json }
    }
}
