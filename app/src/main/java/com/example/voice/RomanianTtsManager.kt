package com.example.voice

import android.content.Context
import android.media.AudioManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

class RomanianTtsManager(
    context: Context,
    private val onSpeechFinished: () -> Unit = {}
) {
    private var tts: TextToSpeech? = null
    private var isInitialized = false
    private var speechRate = 1.0f
    private var speechPitch = 1.0f

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _romanianVoiceAvailable = MutableStateFlow<Boolean?>(null)
    val romanianVoiceAvailable: StateFlow<Boolean?> = _romanianVoiceAvailable.asStateFlow()

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                isInitialized = true
                val roLocale = Locale.forLanguageTag("ro-RO")
                val langResult = tts?.setLanguage(roLocale) ?: TextToSpeech.LANG_NOT_SUPPORTED
                val available = langResult != TextToSpeech.LANG_MISSING_DATA &&
                    langResult != TextToSpeech.LANG_NOT_SUPPORTED
                _romanianVoiceAvailable.value = available
                tts?.setSpeechRate(speechRate)
                tts?.setPitch(speechPitch)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _isSpeaking.value = true
                    }

                    override fun onDone(utteranceId: String?) {
                        _isSpeaking.value = false
                        onSpeechFinished()
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _isSpeaking.value = false
                    }

                    override fun onStop(utteranceId: String?, interrupted: Boolean) {
                        _isSpeaking.value = false
                    }
                })
            } else {
                _romanianVoiceAvailable.value = false
            }
        }
    }

    fun updateVoiceParams(rate: Float, pitch: Float) {
        speechRate = rate.coerceIn(0.6f, 1.6f)
        speechPitch = pitch.coerceIn(0.7f, 1.4f)
        tts?.setSpeechRate(speechRate)
        tts?.setPitch(speechPitch)
    }

    fun speak(
        text: String,
        forceSpeakerStream: Boolean = false,
        overrideRate: Float? = null,
        overridePitch: Float? = null
    ) {
        if (!isInitialized || text.isBlank()) return
        val cleanedForSpeech = text
            .replace(Regex("[*#_`~]+"), "")
            .replace(Regex("https?://\\S+"), "link web")
            .trim()
        if (cleanedForSpeech.isBlank()) return
        tts?.setSpeechRate((overrideRate ?: speechRate).coerceIn(0.55f, 1.85f))
        tts?.setPitch((overridePitch ?: speechPitch).coerceIn(0.5f, 1.8f))
        val utteranceId = UUID.randomUUID().toString()
        val params = if (forceSpeakerStream) {
            Bundle().apply {
                putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC)
                putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
            }
        } else {
            null
        }
        tts?.speak(cleanedForSpeech, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
    }

    fun stop() {
        tts?.stop()
        _isSpeaking.value = false
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        isInitialized = false
    }
}
