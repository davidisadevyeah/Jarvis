package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class RomanianSpeechManager(
    private val context: Context,
    private val onFinalResult: (String) -> Unit,
    private val onErrorMessage: (String) -> Unit
) {
    private var recognizer: SpeechRecognizer? = null

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _partialText = MutableStateFlow("")
    val partialText: StateFlow<String> = _partialText.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun startListening() {
        if (!isAvailable()) {
            onErrorMessage("Recunoașterea vocală nu este disponibilă pe acest dispozitiv. Verifică Google Speech Services.")
            return
        }
        stopListening()
        val sr = try {
            SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
        } catch (t: Throwable) {
            _isListening.value = false
            onErrorMessage("Nu am putut inițializa recunoașterea vocală: ${t.localizedMessage ?: "eroare sistem"}")
            return
        }
        recognizer = sr
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                _isListening.value = true
                _partialText.value = ""
            }

            override fun onBeginningOfSpeech() {}

            override fun onRmsChanged(rmsdB: Float) {
                val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                _rmsLevel.value = normalized
            }

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                _isListening.value = false
                _rmsLevel.value = 0f
            }

            override fun onError(error: Int) {
                _isListening.value = false
                _rmsLevel.value = 0f
                _partialText.value = ""
                val msg = when (error) {
                    SpeechRecognizer.ERROR_AUDIO -> "Eroare la captarea sunetului de la microfon."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Permisiunea de microfon lipsește."
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                        "Recunoașterea vocală necesită conexiune la internet sau pachet offline ro-RO."
                    SpeechRecognizer.ERROR_NO_MATCH -> "Nu am înțeles. Încearcă să vorbești mai clar."
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Nu s-a detectat voce."
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Microfonul este ocupat momentan."
                    else -> "Eroare recunoaștere vocală (cod $error)."
                }
                if (error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT &&
                    error != SpeechRecognizer.ERROR_NO_MATCH
                ) {
                    onErrorMessage(msg)
                }
            }

            override fun onResults(results: Bundle?) {
                _isListening.value = false
                _rmsLevel.value = 0f
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val best = matches?.firstOrNull().orEmpty().trim()
                _partialText.value = ""
                if (best.isNotBlank()) {
                    onFinalResult(best)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull().orEmpty()
                _partialText.value = partial
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ro-RO")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ro-RO")
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }

        try {
            sr.startListening(intent)
            _isListening.value = true
        } catch (t: Throwable) {
            _isListening.value = false
            onErrorMessage("Nu am putut porni microfonul: ${t.localizedMessage ?: "eroare"}")
        }
    }

    fun stopListening() {
        try {
            recognizer?.stopListening()
            recognizer?.cancel()
            recognizer?.destroy()
        } catch (_: Exception) {
        }
        recognizer = null
        _isListening.value = false
        _rmsLevel.value = 0f
        _partialText.value = ""
    }
}
