package com.example.system

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings

data class ResolvedApp(
    val label: String,
    val packageName: String,
    val launchIntent: Intent
)

object PhoneActions {

    /**
     * Deschide aplicația Telefon (ACTION_DIAL) fără a iniția apelul automat.
     * Utilizatorul confirmă manual în dialer.
     */
    fun openDialer(context: Context, phoneNumber: String): Result<Unit> = runCatching {
        val clean = phoneNumber.trim()
        require(clean.isNotBlank()) { "Numărul de telefon este gol." }
        val intent = Intent(Intent.ACTION_DIAL).apply {
            data = Uri.parse("tel:${Uri.encode(clean)}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    /**
     * Deschide aplicația de mesaje (ACTION_SENDTO smsto:) cu destinatarul și textul pregătite.
     * Nu trimite niciodată SMS în tăcere.
     */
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
            context.startActivity(intent)
        }

    /**
     * Găsește o aplicație instalată pe baza interogării din <queries> (fără QUERY_ALL_PACKAGES).
     */
    fun findInstalledApp(context: Context, query: String): ResolvedApp? {
        val pm = context.packageManager
        val normalizedQuery = RomanianTextUtils.normalizeForSearch(query)
        val aliases = mapOf(
            "camera" to listOf("camera", "foto", "poze"),
            "harti" to listOf("maps", "harti", "navigatie"),
            "mesaje" to listOf("messages", "mesaje", "sms"),
            "telefon" to listOf("phone", "telefon", "apel"),
            "ceas" to listOf("clock", "ceas", "alarma"),
            "calculator" to listOf("calculator"),
            "browser" to listOf("chrome", "browser", "firefox", "edge"),
            "magazin" to listOf("play store", "magazin play", "play"),
            "muzica" to listOf("spotify", "music", "muzica", "yt music"),
            "galerie" to listOf("gallery", "galerie", "photos", "foto"),
            "calendar" to listOf("calendar"),
            "youtube" to listOf("youtube"),
            "whatsapp" to listOf("whatsapp"),
            "gmail" to listOf("gmail", "mail", "email"),
            "setari" to listOf("settings", "setari")
        )

        val candidateTerms = mutableListOf(normalizedQuery)
        aliases.forEach { (key, list) ->
            if (normalizedQuery.contains(key) || list.any { normalizedQuery.contains(it) }) {
                candidateTerms.addAll(list)
            }
        }

        val mainIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }

        val resolvedList = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(mainIntent, 0)
        }

        val scored = resolvedList.mapNotNull { info ->
            val pkg = info.activityInfo.packageName
            if (pkg == context.packageName) return@mapNotNull null
            val label = info.loadLabel(pm).toString()
            val normLabel = RomanianTextUtils.normalizeForSearch(label)
            val normPkg = pkg.lowercase()
            val score = when {
                normLabel == normalizedQuery -> 100
                normLabel.startsWith(normalizedQuery) && normalizedQuery.length >= 2 -> 85
                candidateTerms.any { it.length >= 3 && normLabel == it } -> 80
                candidateTerms.any { it.length >= 3 && normLabel.contains(it) } -> 65
                candidateTerms.any { it.length >= 4 && normPkg.contains(it) } -> 45
                else -> 0
            }
            if (score > 0) {
                val launch = pm.getLaunchIntentForPackage(pkg)
                if (launch != null) score to ResolvedApp(label, pkg, launch) else null
            } else null
        }

        return scored.maxByOrNull { it.first }?.second
    }

    fun launchApp(context: Context, app: ResolvedApp): Result<Unit> = runCatching {
        app.launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(app.launchIntent)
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
