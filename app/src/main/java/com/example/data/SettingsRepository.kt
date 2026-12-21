package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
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
    val userName: String = ""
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
            userName = prefs[Keys.USER_NAME] ?: ""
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
}
