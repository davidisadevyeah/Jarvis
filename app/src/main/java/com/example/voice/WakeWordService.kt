package com.example.voice

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

private const val TAG = "WakeWordService"

/**
 * Serviciu de prim-plan (foregroundServiceType="microphone") pentru ascultarea
 * cuvântului de activare „Vasea” cu indicator vizibil și buton de oprire imediată.
 * Protejat împotriva crash-urilor Android 14/15/16 (SecurityException, ForegroundServiceType, ikon).
 */
class WakeWordService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var wakePhrase: String = "Vasea"
    private var isStopping = false
    private var consecutiveErrors = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelfCleanly()
            return START_NOT_STICKY
        }

        // 1. Verificăm permisiunea RECORD_AUDIO ÎNAINTE de startForeground(MICROPHONE)
        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            WakeWordBridge.emitError("Permisiunea de microfon lipsește. Acordă acces la microfon și încearcă din nou.")
            WakeWordBridge.setServiceRunning(false)
            stopSelf()
            return START_NOT_STICKY
        }

        wakePhrase = intent?.getStringExtra(EXTRA_PHRASE)?.takeIf { it.isNotBlank() } ?: "Vasea"
        isStopping = false
        consecutiveErrors = 0

        try {
            ensureNotificationChannel()
            val notification = buildNotification(wakePhrase)
            val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, serviceType)
        } catch (t: Throwable) {
            Log.e(TAG, "Eroare la pornirea serviciului foreground de microfon", t)
            WakeWordBridge.emitError(
                "Android a blocat pornirea ascultării în fundal: ${t.localizedMessage ?: t.javaClass.simpleName}."
            )
            WakeWordBridge.setServiceRunning(false)
            stopSelf()
            return START_NOT_STICKY
        }

        WakeWordBridge.clearError()
        WakeWordBridge.setServiceRunning(true)

        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            WakeWordBridge.emitError(
                "Serviciul de recunoaștere vocală lipsește pe dispozitiv. Verifică Google Speech Services."
            )
            stopSelfCleanly()
            return START_NOT_STICKY
        }

        scheduleRestart(450L)
        return START_NOT_STICKY
    }

    private fun scheduleRestart(delayMs: Long) {
        if (isStopping) return
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ startDetectionCycle() }, delayMs)
    }

    private fun startDetectionCycle() {
        if (isStopping) return
        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            WakeWordBridge.emitError("Permisiunea de microfon a fost revocată. Opresc wake-word.")
            stopSelfCleanly()
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            WakeWordBridge.emitError("Recunoașterea vocală nu este disponibilă momentan.")
            stopSelfCleanly()
            return
        }

        destroyRecognizer()
        val sr = try {
            SpeechRecognizer.createSpeechRecognizer(applicationContext)
        } catch (t: Throwable) {
            Log.e(TAG, "Nu s-a putut crea SpeechRecognizer", t)
            WakeWordBridge.emitError("Nu s-a putut inițializa motorul vocal local.")
            stopSelfCleanly()
            return
        }
        recognizer = sr
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                consecutiveErrors = 0
            }

            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}

            override fun onError(error: Int) {
                if (isStopping) return
                when (error) {
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                        WakeWordBridge.emitError("Permisiunea de microfon lipsește pentru wake-word.")
                        stopSelfCleanly()
                    }
                    SpeechRecognizer.ERROR_CLIENT -> {
                        consecutiveErrors++
                        if (consecutiveErrors >= 5) {
                            WakeWordBridge.emitError("Motorul vocal a returnat erori repetate. Opresc ascultarea.")
                            stopSelfCleanly()
                        } else {
                            scheduleRestart(2200L)
                        }
                    }
                    else -> {
                        val backoff = if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 2800L else 1500L
                        scheduleRestart(backoff)
                    }
                }
            }

            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                handleTranscripts(matches)
                scheduleRestart(1000L)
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
        } catch (t: Throwable) {
            Log.w(TAG, "Eroare startListening wake-word", t)
            scheduleRestart(2800L)
        }
    }

    private fun handleTranscripts(matches: List<String>) {
        val text = matches.joinToString(" ")
        if (text.isNotBlank()) {
            WakeWordBridge.updateHeardPreview(text.takeLast(60))
            if (WakeWordBridge.matchesWakePhrase(text, wakePhrase)) {
                WakeWordBridge.emitWakeDetected(wakePhrase)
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
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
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
            .setSmallIcon(R.drawable.ic_notification_mic)
            .setContentTitle("JARVIS — Microfon activ")
            .setContentText("Ascult local fraza de activare „$phrase”.")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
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

        fun start(context: Context, phrase: String): Result<Unit> = runCatching {
            val hasMic = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasMic) {
                throw SecurityException("Acordă mai întâi permisiunea de microfon pentru wake-word.")
            }
            val intent = Intent(context, WakeWordService::class.java).apply {
                putExtra(EXTRA_PHRASE, phrase.trim().ifBlank { "Vasea" })
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (t: Throwable) {
                throw IllegalStateException(
                    "Android a refuzat pornirea serviciului microfon: ${t.localizedMessage ?: t.javaClass.simpleName}",
                    t
                )
            }
        }.onFailure { err ->
            Log.e(TAG, "Nu s-a putut porni WakeWordService", err)
            WakeWordBridge.emitError(
                err.localizedMessage ?: "Nu s-a putut porni serviciul wake-word."
            )
            WakeWordBridge.setServiceRunning(false)
        }

        fun stop(context: Context) {
            runCatching {
                val intent = Intent(context, WakeWordService::class.java).apply {
                    action = ACTION_STOP
                }
                context.stopService(intent)
            }
            WakeWordBridge.setServiceRunning(false)
        }
    }
}
