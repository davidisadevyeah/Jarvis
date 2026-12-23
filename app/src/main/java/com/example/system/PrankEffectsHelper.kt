package com.example.system

import android.content.Context
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log

private const val TAG = "PrankEffectsHelper"

/**
 * Efecte audio și vibrație locale, inofensive, pentru Panoul de Farse JARVIS.
 * Folosește doar API-uri native Android (ToneGenerator, RingtoneManager, Vibrator) fără fișiere externe.
 */
object PrankEffectsHelper {

    private var activeRingtone: Ringtone? = null

    fun playTone(toneType: Int, durationMs: Int = 450, volume: Int = 85) {
        runCatching {
            val tg = ToneGenerator(AudioManager.STREAM_MUSIC, volume.coerceIn(10, 100))
            tg.startTone(toneType, durationMs)
            Thread {
                runCatching { Thread.sleep(durationMs.toLong() + 120L) }
                runCatching { tg.release() }
            }.start()
        }.onFailure { Log.w(TAG, "Nu s-a putut reda tonul", it) }
    }

    fun playCountdownBeep(finalBeep: Boolean) {
        if (finalBeep) {
            playTone(ToneGenerator.TONE_PROP_ACK, 380, 90)
        } else {
            playTone(ToneGenerator.TONE_PROP_BEEP, 180, 80)
        }
    }

    fun playRadarBeep() = playTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 650, 90)

    fun playFakeAlarmBurst() = playTone(ToneGenerator.TONE_CDMA_EMERGENCY_RINGBACK, 900, 90)

    fun playSystemAlert() = playTone(ToneGenerator.TONE_SUP_ERROR, 520, 88)

    fun vibratePulse(context: Context, pattern: LongArray = longArrayOf(0, 180, 100, 180)) {
        runCatching {
            val vibrator = getVibrator(context) ?: return@runCatching
            if (!vibrator.hasVibrator()) return@runCatching
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(pattern, -1)
            }
        }.onFailure { Log.w(TAG, "Nu s-a putut porni vibrația", it) }
    }

    fun startIncomingCallRing(context: Context) {
        stopIncomingCallRing(context)
        runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            if (uri != null) {
                val ringtone = RingtoneManager.getRingtone(context.applicationContext, uri)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    ringtone?.isLooping = true
                }
                ringtone?.play()
                activeRingtone = ringtone
            }
        }.onFailure { Log.w(TAG, "Nu s-a putut porni soneria falsă", it) }

        runCatching {
            val vibrator = getVibrator(context) ?: return@runCatching
            if (!vibrator.hasVibrator()) return@runCatching
            val pattern = longArrayOf(0, 700, 600, 700, 600)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(pattern, 0)
            }
        }.onFailure { Log.w(TAG, "Nu s-a putut porni vibrația apelului fals", it) }
    }

    fun stopIncomingCallRing(context: Context) {
        runCatching { activeRingtone?.stop() }
        activeRingtone = null
        runCatching { getVibrator(context)?.cancel() }
    }

    private fun getVibrator(context: Context): Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
}
