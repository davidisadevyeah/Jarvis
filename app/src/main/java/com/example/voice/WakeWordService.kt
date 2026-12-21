package com.example.voice

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

/**
 * Serviciu de prim-plan (foregroundServiceType="microphone") pentru ascultarea
 * cuvântului de activare „Vasea” cu indicator vizibil și buton de oprire imediată.
 */
class WakeWordService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var wakePhrase: String = "Vasea"
    private var isStopping = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelfCleanly()
            return START_NOT_STICKY
        }
        wakePhrase = intent?.getStringExtra(EXTRA_PHRASE)?.takeIf { it.isNotBlank() } ?: "Vasea"
        isStopping = false
        ensureNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification(wakePhrase))
        WakeWordBridge.setServiceRunning(true)
        scheduleRestart(300L)
        return START_STICKY
    }

    private fun scheduleRestart(delayMs: Long) {
        if (isStopping) return
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ startDetectionCycle() }, delayMs)
    }

    private fun startDetectionCycle() {
        if (isStopping || !SpeechRecognizer.isRecognitionAvailable(this)) return
        destroyRecognizer()
        val sr = SpeechRecognizer.createSpeechRecognizer(applicationContext)
        recognizer = sr
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}

            override fun onError(error: Int) {
                if (!isStopping) {
                    val backoff = if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 2500L else 1400L
                    scheduleRestart(backoff)
                }
            }

            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                handleTranscripts(matches)
                scheduleRestart(900L)
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                handleTranscripts(matches)
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ro-RO")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }
        try {
            sr.startListening(intent)
        } catch (_: Exception) {
            scheduleRestart(2500L)
        }
    }

    private fun handleTranscripts(matches: List<String>) {
        val text = matches.joinToString(" ")
        if (text.isNotBlank()) {
            WakeWordBridge.updateHeardPreview(text.takeLast(60))
            if (WakeWordBridge.matchesWakePhrase(text, wakePhrase)) {
                WakeWordBridge.emitWakeDetected(wakePhrase)
                // Reîmprospătăm aplicația în prim-plan la detectare dacă e posibil
                val launch = Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    putExtra(EXTRA_WAKE_TRIGGERED, true)
                }
                runCatching { startActivity(launch) }
            }
        }
    }

    private fun destroyRecognizer() {
        try {
            recognizer?.cancel()
            recognizer?.destroy()
        } catch (_: Exception) {
        }
        recognizer = null
    }

    private fun stopSelfCleanly() {
        isStopping = true
        handler.removeCallbacksAndMessages(null)
        destroyRecognizer()
        WakeWordBridge.setServiceRunning(false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        isStopping = true
        handler.removeCallbacksAndMessages(null)
        destroyRecognizer()
        WakeWordBridge.setServiceRunning(false)
        super.onDestroy()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.wake_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.wake_channel_desc)
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(phrase: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = Intent(this, WakeWordService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("JARVIS — Microfon activ")
            .setContentText("Ascult local fraza de activare „$phrase”.")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openPending)
            .addAction(0, "Oprește", stopPending)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "jarvis_wake_word"
        const val NOTIFICATION_ID = 4201
        const val ACTION_STOP = "com.example.voice.ACTION_STOP_WAKE"
        const val EXTRA_PHRASE = "extra_wake_phrase"
        const val EXTRA_WAKE_TRIGGERED = "extra_wake_triggered"

        fun start(context: Context, phrase: String) {
            val intent = Intent(context, WakeWordService::class.java).apply {
                putExtra(EXTRA_PHRASE, phrase)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, WakeWordService::class.java).apply {
                action = ACTION_STOP
            }
            context.stopService(intent)
            WakeWordBridge.setServiceRunning(false)
        }
    }
}
