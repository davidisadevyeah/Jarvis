package com.example.system

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.Settings

data class ResolvedApp(
    val label: String,
    val packageName: String,
    val launchIntent: Intent
)

enum class VolumeAction(val labelRo: String) {
    UP("Mărește volumul"),
    DOWN("Scade volumul"),
    MUTE("Pune pe silențios / mut")
}

object PhoneActions {

    private val emergencyNumbers = setOf("112", "911", "999", "110", "119", "000", "101", "102", "103")

    fun openDialer(context: Context, phoneNumber: String): Result<Unit> = runCatching {
        val clean = phoneNumber.trim()
        require(clean.isNotBlank()) { "Numărul de telefon este gol." }
        val intent = Intent(Intent.ACTION_DIAL).apply {
            data = Uri.parse("tel:${Uri.encode(clean)}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun openPrivateDialer(
        context: Context,
        phoneNumber: String,
        prefix: String = "#31#"
    ): Result<Unit> = runCatching {
        val clean = phoneNumber.trim().replace(Regex("[\\s\\-()]"), "")
        require(clean.isNotBlank()) { "Introdu un număr de telefon valid." }
        val digitsOnly = clean.filter { it.isDigit() }
        require(digitsOnly.length >= 4) { "Numărul introdus este prea scurt." }
        require(digitsOnly !in emergencyNumbers) {
            "Din motive de siguranță, numerele de urgență nu pot fi apelate cu număr privat."
        }
        val cleanPrefix = prefix.trim().ifBlank { "#31#" }
        val alreadyPrefixed = clean.startsWith("#31#") || clean.startsWith("*67") || clean.startsWith("*31#")
        val dialTarget = if (alreadyPrefixed) clean else "$cleanPrefix$clean"
        val intent = Intent(Intent.ACTION_DIAL).apply {
            // Uri.encode transformă '#' în '%23' ca dialer-ul Android să păstreze codul #31# intact
            data = Uri.parse("tel:${Uri.encode(dialTarget)}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun openSmsComposer(context: Context, phoneNumber: String, messageBody: String): Result<Unit> =
        runCatching {
            val clean = phoneNumber.trim()
            val intent = Intent(Intent.ACTION_SENDTO).apply {
                data = Uri.parse("smsto:${Uri.encode(clean)}")
                if (messageBody.isNotBlank()) {
                    putExtra("sms_body", messageBody)
                }
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(intent)
            } catch (_: android.content.ActivityNotFoundException) {
                val fallback = Intent(Intent.ACTION_SENDTO).apply {
                    data = Uri.parse("sms:${Uri.encode(clean)}")
                    if (messageBody.isNotBlank()) {
                        putExtra("sms_body", messageBody)
                    }
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallback)
            }
        }

    fun dispatchMediaControl(context: Context, keyCode: Int, labelRo: String): Result<String> =
        runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val down = android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, keyCode)
            val up = android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, keyCode)
            am.dispatchMediaKeyEvent(down)
            am.dispatchMediaKeyEvent(up)
            labelRo
        }

    fun listInstalledApps(context: Context): List<ResolvedApp> {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolvedList = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(mainIntent, 0)
        }
        return resolvedList.mapNotNull { info ->
            val pkg = info.activityInfo.packageName
            if (pkg == context.packageName) return@mapNotNull null
            val launch = pm.getLaunchIntentForPackage(pkg) ?: return@mapNotNull null
            ResolvedApp(
                label = info.loadLabel(pm).toString(),
                packageName = pkg,
                launchIntent = launch
            )
        }.distinctBy { it.packageName }
            .sortedBy { RomanianTextUtils.normalizeForSearch(it.label) }
    }

    fun findInstalledApp(context: Context, query: String): ResolvedApp? {
        val normalizedQuery = RomanianTextUtils.normalizeForSearch(query)
        val aliases = mapOf(
            "camera" to listOf("camera", "foto", "poze"),
            "harti" to listOf("maps", "harti", "navigatie", "waze"),
            "mesaje" to listOf("messages", "mesaje", "sms"),
            "telefon" to listOf("phone", "telefon", "apel", "dialer"),
            "ceas" to listOf("clock", "ceas", "alarma"),
            "calculator" to listOf("calculator"),
            "browser" to listOf("chrome", "browser", "firefox", "edge", "brave"),
            "magazin" to listOf("play store", "magazin play", "play"),
            "muzica" to listOf("spotify", "music", "muzica", "yt music"),
            "galerie" to listOf("gallery", "galerie", "photos", "foto"),
            "calendar" to listOf("calendar"),
            "youtube" to listOf("youtube"),
            "whatsapp" to listOf("whatsapp"),
            "telegram" to listOf("telegram"),
            "tiktok" to listOf("tiktok"),
            "instagram" to listOf("instagram"),
            "facebook" to listOf("facebook"),
            "gmail" to listOf("gmail", "mail", "email"),
            "setari" to listOf("settings", "setari")
        )

        val candidateTerms = mutableListOf(normalizedQuery)
        aliases.forEach { (key, list) ->
            if (normalizedQuery.contains(key) || list.any { normalizedQuery.contains(it) }) {
                candidateTerms.addAll(list)
            }
        }

        val apps = listInstalledApps(context)
        val scored = apps.mapNotNull { app ->
            val normLabel = RomanianTextUtils.normalizeForSearch(app.label)
            val normPkg = app.packageName.lowercase()
            val score = when {
                normLabel == normalizedQuery -> 100
                normLabel.startsWith(normalizedQuery) && normalizedQuery.length >= 2 -> 85
                candidateTerms.any { it.length >= 3 && normLabel == it } -> 80
                candidateTerms.any { it.length >= 3 && normLabel.contains(it) } -> 65
                candidateTerms.any { it.length >= 4 && normPkg.contains(it) } -> 45
                else -> 0
            }
            if (score > 0) score to app else null
        }

        return scored.maxByOrNull { it.first }?.second
    }

    fun launchApp(context: Context, app: ResolvedApp): Result<Unit> = runCatching {
        app.launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(app.launchIntent)
    }

    /**
     * Aprinde sau stinge lanterna folosind CameraManager (fără permisiune CAMERA pe Android 6+).
     */
    fun setFlashlight(context: Context, turnOn: Boolean): Result<Unit> = runCatching {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val cameraId = cm.cameraIdList.firstOrNull { id ->
            val chars = cm.getCameraCharacteristics(id)
            chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: throw IllegalStateException("Telefonul nu are lanternă disponibilă.")
        cm.setTorchMode(cameraId, turnOn)
    }

    /**
     * Ajustează volumul media al telefonului fără permisiuni suplimentare.
     */
    fun adjustVolume(context: Context, action: VolumeAction): Result<String> = runCatching {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        when (action) {
            VolumeAction.UP -> {
                am.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    AudioManager.ADJUST_RAISE,
                    AudioManager.FLAG_SHOW_UI
                )
                "Am mărit volumul media."
            }
            VolumeAction.DOWN -> {
                am.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    AudioManager.ADJUST_LOWER,
                    AudioManager.FLAG_SHOW_UI
                )
                "Am scăzut volumul media."
            }
            VolumeAction.MUTE -> {
                am.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    AudioManager.ADJUST_MUTE,
                    AudioManager.FLAG_SHOW_UI
                )
                "Am pus volumul media pe mut."
            }
        }
    }

    fun resolveSettingAction(target: String): Pair<String, String> {
        val norm = RomanianTextUtils.normalizeForSearch(target)
        return when {
            "wifi" in norm || "wi-fi" in norm || "wireless" in norm ->
                Settings.ACTION_WIFI_SETTINGS to "Setări Wi-Fi"
            "bluetooth" in norm ->
                Settings.ACTION_BLUETOOTH_SETTINGS to "Setări Bluetooth"
            "sunet" in norm || "volum" in norm || "audio" in norm ->
                Settings.ACTION_SOUND_SETTINGS to "Setări Sunet"
            "afisaj" in norm || "ecran" in norm || "luminozitate" in norm || "display" in norm ->
                Settings.ACTION_DISPLAY_SETTINGS to "Setări Afișaj"
            "baterie" in norm || "battery" in norm || "energie" in norm ->
                Settings.ACTION_BATTERY_SAVER_SETTINGS to "Setări Baterie"
            "aplicatii" in norm || "apps" in norm ->
                Settings.ACTION_APPLICATION_SETTINGS to "Aplicații instalate"
            "locatie" in norm || "gps" in norm || "location" in norm ->
                Settings.ACTION_LOCATION_SOURCE_SETTINGS to "Setări Locație"
            "retea" in norm || "date" in norm || "mobil" in norm || "network" in norm ->
                Settings.ACTION_WIRELESS_SETTINGS to "Rețea și internet"
            "data" in norm || "ora" in norm || "ceas" in norm ->
                Settings.ACTION_DATE_SETTINGS to "Dată și oră"
            "accesibilitate" in norm || "accessibility" in norm ->
                Settings.ACTION_ACCESSIBILITY_SETTINGS to "Accesibilitate"
            "notificari" in norm || "notifications" in norm ->
                Settings.ACTION_APP_NOTIFICATION_SETTINGS to "Notificări aplicație"
            "tts" in norm || "voce" in norm || "sintez" in norm ->
                "com.android.settings.TTS_SETTINGS" to "Setări Voce (Text-to-Speech)"
            else ->
                Settings.ACTION_SETTINGS to "Setări telefon"
        }
    }

    fun openSystemSetting(context: Context, action: String): Result<Unit> = runCatching {
        val intent = Intent(action).apply {
            if (action == Settings.ACTION_APP_NOTIFICATION_SETTINGS) {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun openWebsite(context: Context, rawUrl: String): Result<Unit> = runCatching {
        val cleaned = rawUrl.trim()
        val finalUrl = if (cleaned.startsWith("http://") || cleaned.startsWith("https://")) {
            cleaned
        } else {
            "https://$cleaned"
        }
        val uri = Uri.parse(finalUrl)
        require(uri.scheme == "https" || uri.scheme == "http") { "Adresă URL invalidă." }
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun searchGoogle(context: Context, query: String): Result<Unit> = runCatching {
        val url = "https://www.google.com/search?q=${Uri.encode(query.trim())}"
        openWebsite(context, url).getOrThrow()
    }

    fun searchYouTube(context: Context, query: String): Result<Unit> = runCatching {
        val url = "https://www.youtube.com/results?search_query=${Uri.encode(query.trim())}"
        openWebsite(context, url).getOrThrow()
    }

    fun openMapsSearch(context: Context, query: String): Result<Unit> = runCatching {
        val geoUri = Uri.parse("geo:0,0?q=${Uri.encode(query.trim())}")
        val mapIntent = Intent(Intent.ACTION_VIEW, geoUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(mapIntent)
        } catch (_: Exception) {
            openWebsite(context, "https://www.google.com/maps/search/?api=1&query=${Uri.encode(query.trim())}")
                .getOrThrow()
        }
    }

    fun setTimer(context: Context, seconds: Int, label: String): Result<Unit> = runCatching {
        val safeSec = seconds.coerceAtLeast(1)
        val intent = Intent(android.provider.AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(android.provider.AlarmClock.EXTRA_LENGTH, safeSec)
            putExtra(android.provider.AlarmClock.EXTRA_MESSAGE, label.ifBlank { "Timer JARVIS" })
            putExtra(android.provider.AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun setAlarm(context: Context, hour: Int, minute: Int, label: String): Result<Unit> = runCatching {
        val intent = Intent(android.provider.AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(android.provider.AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
            putExtra(android.provider.AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
            putExtra(android.provider.AlarmClock.EXTRA_MESSAGE, label.ifBlank { "Alarmă JARVIS" })
            putExtra(android.provider.AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun addCalendarEvent(context: Context, title: String, beginMillis: Long): Result<Unit> = runCatching {
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = android.provider.CalendarContract.Events.CONTENT_URI
            putExtra(android.provider.CalendarContract.Events.TITLE, title.ifBlank { "Eveniment JARVIS" })
            putExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME, beginMillis)
            putExtra(android.provider.CalendarContract.EXTRA_EVENT_END_TIME, beginMillis + 3_600_000L)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun openWhatsAppMessage(context: Context, phoneDigits: String, message: String): Result<Unit> = runCatching {
        val cleaned = phoneDigits.filter { it.isDigit() }
        val url = if (cleaned.length >= 6) {
            "https://wa.me/$cleaned?text=${Uri.encode(message)}"
        } else {
            "https://api.whatsapp.com/send?text=${Uri.encode(message)}"
        }
        openWebsite(context, url).getOrThrow()
    }

    fun openEmailComposer(context: Context, to: String, subject: String, body: String): Result<Unit> = runCatching {
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:")
            if (to.isNotBlank()) putExtra(Intent.EXTRA_EMAIL, arrayOf(to.trim()))
            if (subject.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, subject.trim())
            if (body.isNotBlank()) putExtra(Intent.EXTRA_TEXT, body.trim())
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun shareText(context: Context, text: String): Result<Unit> = runCatching {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(sendIntent, "Distribuie prin…").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    fun openAppPermissionSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun openBatteryOptimizationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
            .onFailure { openAppPermissionSettings(context) }
    }

    fun openTtsSettings(context: Context) {
        val intent = Intent("com.android.settings.TTS_SETTINGS").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
            .onFailure { openSystemSetting(context, Settings.ACTION_SETTINGS) }
    }
}
