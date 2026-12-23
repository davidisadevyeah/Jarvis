package com.example.system

import android.content.Context
import android.os.Build
import android.util.Log
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val CRASH_FILE_NAME = "last_crash.txt"
private const val TAG = "JarvisCrashLogger"

/**
 * Logger local simplu pentru capturarea excepțiilor neprinse pe dispozitive reale
 * (fără trimitere automată către servere externe).
 */
object CrashLogger {

    @Volatile
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        installed = true
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                writeCrashReport(appContext, thread, throwable)
            }.onFailure {
                Log.e(TAG, "Nu am putut salva raportul de crash", it)
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    private fun writeCrashReport(context: Context, thread: Thread, throwable: Throwable) {
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        val fullTrace = sw.toString().lineSequence().take(32).joinToString("\n")
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val report = buildString {
            appendLine("Data: $stamp")
            appendLine("Dispozitiv: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, SDK ${Build.VERSION.SDK_INT})")
            appendLine("Thread: ${thread.name}")
            appendLine("Eroare: ${throwable.javaClass.name}: ${throwable.message.orEmpty()}")
            appendLine("---")
            append(fullTrace)
        }
        File(context.filesDir, CRASH_FILE_NAME).writeText(report.take(6000))
    }

    fun readLastCrash(context: Context): String? = runCatching {
        val file = File(context.filesDir, CRASH_FILE_NAME)
        if (!file.exists()) return@runCatching null
        file.readText().takeIf { it.isNotBlank() }
    }.getOrNull()

    fun clearLastCrash(context: Context) {
        runCatching {
            val file = File(context.filesDir, CRASH_FILE_NAME)
            if (file.exists()) file.delete()
        }
    }
}
