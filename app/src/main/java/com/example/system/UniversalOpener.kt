package com.example.system

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings

sealed interface UniversalOpenTarget {
    data class InstalledApp(val app: ResolvedApp) : UniversalOpenTarget
    data class SystemSetting(val action: String, val labelRo: String) : UniversalOpenTarget
    data class SystemIntent(val intent: Intent, val labelRo: String) : UniversalOpenTarget
    data class Website(val url: String, val labelRo: String) : UniversalOpenTarget
    data class InternalScreen(val screen: InternalDestination, val labelRo: String) : UniversalOpenTarget
    data class NotFoundOfferSearch(val rawQuery: String, val googleUrl: String) : UniversalOpenTarget
}

enum class InternalDestination {
    LIVE_CAMERA,
    TAKE_PHOTO,
    TAKE_SELFIE,
    IMAGE_STUDIO,
    PRANK_PANEL,
    PHONE_AGENT,
    TOOLBOX_ACTIONS,
    TOOLBOX_SENSORS,
    TOOLBOX_TIMERS,
    TOOLBOX_UTILS
}

/**
 * Rezolvare universală pentru „Deschide ORICE” (fără QUERY_ALL_PACKAGES):
 * 1. Ecrane interne JARVIS
 * 2. Peste 30 de ecrane Setări Android & acțiuni sistem (Cameră, Alarmă, Descărcări, Galerie, Calendar, etc.)
 * 3. Potrivire fuzzy avansată (ROM/EN + greșeli vocale) pe toate aplicațiile instalate din launcher
 * 4. Site-uri și platforme web populare (deschide instant în browser dacă aplicația lipsește)
 * 5. Căutare Play Store / Google pentru orice alt nume
 */
object UniversalOpener {

    private val extendedSettings: List<Pair<List<String>, Pair<String, String>>> = listOf(
        listOf("wifi", "wi-fi", "wireless", "retea wifi") to (Settings.ACTION_WIFI_SETTINGS to "Setări Wi-Fi"),
        listOf("bluetooth", "bt", "casti bluetooth") to (Settings.ACTION_BLUETOOTH_SETTINGS to "Setări Bluetooth"),
        listOf("mod avion", "avion", "airplane", "flight") to (Settings.ACTION_AIRPLANE_MODE_SETTINGS to "Mod Avion"),
        listOf("hotspot", "tethering", "retea", "date mobile", "internet mobil", "mobile data") to (Settings.ACTION_WIRELESS_SETTINGS to "Rețea și Hotspot"),
        listOf("roaming") to (Settings.ACTION_DATA_ROAMING_SETTINGS to "Roaming Date"),
        listOf("vpn") to (Settings.ACTION_VPN_SETTINGS to "Setări VPN"),
        listOf("nfc", "plati contact") to (Settings.ACTION_NFC_SETTINGS to "Setări NFC"),
        listOf("cast", "screen share", "smart view", "oglinz", "oglinda ecran", "proiectare") to (Settings.ACTION_CAST_SETTINGS to "Oglindire Ecran / Cast"),
        listOf("sunet", "volum", "audio", "sonerie", "ton apel") to (Settings.ACTION_SOUND_SETTINGS to "Setări Sunet"),
        listOf("nu deranja", "dnd", "silentios") to (Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS to "Nu Deranja"),
        listOf("afisaj", "ecran", "luminozitate", "display", "mod intunecat", "dark mode", "tema intunecata") to (Settings.ACTION_DISPLAY_SETTINGS to "Setări Afișaj"),
        listOf("baterie", "battery", "economisire energie", "power saver") to (Settings.ACTION_BATTERY_SAVER_SETTINGS to "Economisire Baterie"),
        listOf("stocare", "spatiu", "memorie interna", "storage") to (Settings.ACTION_INTERNAL_STORAGE_SETTINGS to "Stocare Internă"),
        listOf("aplicatii implicite", "default apps") to (Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS to "Aplicații Implicite"),
        listOf("aplicatii", "apps", "manager aplicatii") to (Settings.ACTION_APPLICATION_SETTINGS to "Aplicații Instalate"),
        listOf("securitate", "security", "blocare ecran", "parola telefon") to (Settings.ACTION_SECURITY_SETTINGS to "Securitate"),
        listOf("confidentialitate", "privacy", "permisiuni sistem") to (Settings.ACTION_PRIVACY_SETTINGS to "Confidențialitate"),
        listOf("locatie", "gps", "location") to (Settings.ACTION_LOCATION_SOURCE_SETTINGS to "Locație / GPS"),
        listOf("limba", "language") to (Settings.ACTION_LOCALE_SETTINGS to "Limbă Sistem"),
        listOf("tastatura", "keyboard", "input") to (Settings.ACTION_INPUT_METHOD_SETTINGS to "Tastaturi"),
        listOf("data si ora", "data", "fus orar") to (Settings.ACTION_DATE_SETTINGS to "Dată și Oră"),
        listOf("accesibilitate", "accessibility") to (Settings.ACTION_ACCESSIBILITY_SETTINGS to "Accesibilitate"),
        listOf("dezvoltator", "developer", "optiuni dezvoltator") to (Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS to "Opțiuni Dezvoltator"),
        listOf("despre telefon", "about phone", "versiune android", "info telefon") to (Settings.ACTION_DEVICE_INFO_SETTINGS to "Despre Telefon"),
        listOf("conturi", "sincronizare", "accounts", "sync") to (Settings.ACTION_SYNC_SETTINGS to "Conturi și Sincronizare"),
        listOf("notificari jarvis", "notificari aplicatie", "notificari") to (Settings.ACTION_APP_NOTIFICATION_SETTINGS to "Notificări Aplicație"),
        listOf("tts", "voce", "sinteza vocala") to ("com.android.settings.TTS_SETTINGS" to "Setări Voce TTS"),
        listOf("print", "imprimanta", "printare") to (Settings.ACTION_PRINT_SETTINGS to "Printare"),
        listOf("fundal", "wallpaper", "poza ecran") to (Intent.ACTION_SET_WALLPAPER to "Schimbă Fundalul"),
        listOf("setari", "settings", "configurare") to (Settings.ACTION_SETTINGS to "Setări Telefon")
    )

    private val phoneticAliases: Map<String, List<String>> = mapOf(
        "whatsapp" to listOf("whatsapp", "uatsap", "watsap", "whatsap", "wa"),
        "youtube" to listOf("youtube", "iutub", "yt", "you tube"),
        "yt music" to listOf("youtube music", "yt music", "muzica youtube"),
        "tiktok" to listOf("tiktok", "tik tok", "tic toc", "tictoc"),
        "instagram" to listOf("instagram", "insta", "ig"),
        "facebook" to listOf("facebook", "fb", "feisbuc", "face book"),
        "messenger" to listOf("messenger", "mesenger"),
        "telegram" to listOf("telegram", "tg"),
        "discord" to listOf("discord", "discort"),
        "snapchat" to listOf("snapchat", "snap"),
        "spotify" to listOf("spotify", "spoteifai", "muzica"),
        "netflix" to listOf("netflix", "netfliks"),
        "disney" to listOf("disney", "disney plus"),
        "twitch" to listOf("twitch", "tuici"),
        "chrome" to listOf("chrome", "crom", "browser", "google chrome", "internet"),
        "firefox" to listOf("firefox", "mozilla"),
        "brave" to listOf("brave"),
        "opera" to listOf("opera"),
        "gmail" to listOf("gmail", "g mail", "email", "mail", "posta"),
        "maps" to listOf("maps", "google maps", "harti", "harta", "navigatie", "waze"),
        "waze" to listOf("waze", "ueiz"),
        "uber" to listOf("uber"),
        "bolt" to listOf("bolt"),
        "glovo" to listOf("glovo"),
        "emag" to listOf("emag", "e mag"),
        "olx" to listOf("olx"),
        "aliexpress" to listOf("aliexpress", "ali express"),
        "temu" to listOf("temu"),
        "amazon" to listOf("amazon"),
        "chatgpt" to listOf("chatgpt", "chat gpt", "openai"),
        "gemini" to listOf("gemini"),
        "capcut" to listOf("capcut", "cap cut"),
        "canva" to listOf("canva"),
        "duolingo" to listOf("duolingo"),
        "shazam" to listOf("shazam"),
        "reddit" to listOf("reddit"),
        "pinterest" to listOf("pinterest"),
        "twitter" to listOf("twitter", "x"),
        "roblox" to listOf("roblox", "rob loc", "roblocs"),
        "minecraft" to listOf("minecraft", "mine craft", "maincraft"),
        "brawl stars" to listOf("brawl stars", "brawl", "brol stars"),
        "clash royale" to listOf("clash royale", "clash"),
        "pubg" to listOf("pubg", "pub g"),
        "free fire" to listOf("free fire", "freefire"),
        "subway" to listOf("subway surfers", "subway"),
        "stumble" to listOf("stumble guys", "stumble"),
        "among us" to listOf("among us", "among"),
        "geometry dash" to listOf("geometry dash", "geometry"),
        "chess" to listOf("chess", "sah"),
        "fifa" to listOf("fc mobile", "fifa", "ea sports fc"),
        "camera" to listOf("camera", "foto", "aparat foto"),
        "galerie" to listOf("gallery", "galerie", "poze", "photos", "google photos"),
        "ceas" to listOf("clock", "ceas", "alarma", "alarme"),
        "calculator" to listOf("calculator", "calc"),
        "calendar" to listOf("calendar", "agenda zilei"),
        "contacte" to listOf("contacts", "contacte", "agenda"),
        "mesaje" to listOf("messages", "mesaje", "sms"),
        "telefon" to listOf("phone", "telefon", "apelator", "dialer"),
        "magazin" to listOf("play store", "magazin play", "google play", "play", "magazin"),
        "fisiere" to listOf("files", "fisiere", "my files", "fisierele mele", "manager fisiere"),
        "notite" to listOf("notes", "notite", "keep", "samsung notes")
    )

    private val knownWebsites: Map<String, String> = mapOf(
        "youtube" to "https://www.youtube.com",
        "google" to "https://www.google.com",
        "facebook" to "https://www.facebook.com",
        "instagram" to "https://www.instagram.com",
        "tiktok" to "https://www.tiktok.com",
        "whatsapp" to "https://web.whatsapp.com",
        "telegram" to "https://web.telegram.org",
        "discord" to "https://discord.com/app",
        "spotify" to "https://open.spotify.com",
        "netflix" to "https://www.netflix.com",
        "twitch" to "https://www.twitch.tv",
        "reddit" to "https://www.reddit.com",
        "twitter" to "https://x.com",
        "x" to "https://x.com",
        "wikipedia" to "https://ro.wikipedia.org",
        "chatgpt" to "https://chatgpt.com",
        "gemini" to "https://gemini.google.com",
        "github" to "https://github.com",
        "emag" to "https://www.emag.ro",
        "olx" to "https://www.olx.ro",
        "amazon" to "https://www.amazon.com",
        "aliexpress" to "https://www.aliexpress.com",
        "temu" to "https://www.temu.com",
        "maps" to "https://maps.google.com",
        "translate" to "https://translate.google.com",
        "traducere" to "https://translate.google.com",
        "gmail" to "https://mail.google.com",
        "drive" to "https://drive.google.com",
        "speedtest" to "https://www.speedtest.net",
        "vremea" to "https://www.google.com/search?q=vremea",
        "stiri" to "https://news.google.com/?hl=ro&gl=RO",
        "magazin play" to "https://play.google.com/store",
        "play store" to "https://play.google.com/store"
    )

    fun resolve(context: Context, rawQuery: String): UniversalOpenTarget {
        val clean = rawQuery.trim()
            .replace(Regex("^(aplicatia|app|site-ul|site|jocul|programul|sectiunea)\\s+", RegexOption.IGNORE_CASE), "")
            .trim()
        val norm = RomanianTextUtils.normalizeForSearch(clean)

        // 1. Ecrane interne JARVIS
        when {
            "studio imagini" in norm || "generator imagini" in norm || "imagini ai" in norm ->
                return UniversalOpenTarget.InternalScreen(InternalDestination.IMAGE_STUDIO, "Studio Imagini AI")
            "selfie" in norm ->
                return UniversalOpenTarget.InternalScreen(InternalDestination.TAKE_SELFIE, "Selfie JARVIS")
            norm in listOf("poza", "fa poza", "fa o poza", "fotografie", "fa o fotografie", "pozeaza") ->
                return UniversalOpenTarget.InternalScreen(InternalDestination.TAKE_PHOTO, "Foto JARVIS")
            "camera live" in norm || "gemini live" in norm ->
                return UniversalOpenTarget.InternalScreen(InternalDestination.LIVE_CAMERA, "Cameră Live JARVIS")
            "farse" in norm || "prank" in norm ->
                return UniversalOpenTarget.InternalScreen(InternalDestination.PRANK_PANEL, "Panou de Farse")
            "agent" in norm || "rutine" in norm ->
                return UniversalOpenTarget.InternalScreen(InternalDestination.PHONE_AGENT, "Agent Autonom AI")
            "busola" in norm || "nivela" in norm || "boloboc" in norm || "luxmetru" in norm || "senzori" == norm ->
                return UniversalOpenTarget.InternalScreen(InternalDestination.TOOLBOX_SENSORS, "Senzori Live")
            "pomodoro" in norm || "cronometru" in norm || "focus" in norm ->
                return UniversalOpenTarget.InternalScreen(InternalDestination.TOOLBOX_TIMERS, "Timere & Pomodoro")
            "unelte" in norm || "toolbox" in norm || "centru de comanda" in norm ->
                return UniversalOpenTarget.InternalScreen(InternalDestination.TOOLBOX_ACTIONS, "Centru de Comandă")
        }

        // 2. URL direct (ex: youtube.com, example.ro)
        if (Regex("^(https?://)?[a-z0-9\\-]+\\.[a-z]{2,}(/\\S*)?$", RegexOption.IGNORE_CASE).matches(clean)) {
            val url = if (clean.startsWith("http://") || clean.startsWith("https://")) clean else "https://$clean"
            return UniversalOpenTarget.Website(url, clean)
        }

        // 3. Acțiuni directe de sistem (Cameră foto/video, Descărcări, Alarme, Play Store)
        resolveSystemIntent(norm)?.let { return it }

        // 4. Potrivire aplicație instalată reală (cu aliasuri + potrivire fuzzy)
        findAppSmart(context, norm)?.let { return UniversalOpenTarget.InstalledApp(it) }

        // 5. Ecran Setări Android (peste 30 secțiuni)
        if (!norm.contains("site")) {
            for ((keywords, pair) in extendedSettings) {
                if (keywords.any { norm == it || (it.length >= 5 && norm.contains(it)) }) {
                    val (action, label) = pair
                    return when (action) {
                        Intent.ACTION_SET_WALLPAPER ->
                            UniversalOpenTarget.SystemIntent(Intent(Intent.ACTION_SET_WALLPAPER), label)
                        Settings.ACTION_APP_NOTIFICATION_SETTINGS ->
                            UniversalOpenTarget.SystemIntent(
                                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                },
                                label
                            )
                        else -> UniversalOpenTarget.SystemSetting(action, label)
                    }
                }
            }
        }

        // 6. Site web popular (dacă aplicația nu este instalată)
        for ((key, url) in knownWebsites) {
            if (norm == key || norm.contains(key)) {
                return UniversalOpenTarget.Website(url, key.replaceFirstChar { it.uppercase() })
            }
        }

        // 7. Fallback universal: caută pe Google sau în Magazin Play!
        val playIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=${Uri.encode(clean)}")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if ("joc" in norm || "aplicatie" in norm || "descarca" in norm || "instaleaza" in norm) {
            return UniversalOpenTarget.SystemIntent(playIntent, "Caută „$clean” în Google Play")
        }
        val googleUrl = "https://www.google.com/search?q=${Uri.encode(clean)}"
        return UniversalOpenTarget.NotFoundOfferSearch(clean, googleUrl)
    }

    fun execute(context: Context, target: UniversalOpenTarget, openInternal: (InternalDestination) -> Unit): Result<String> =
        when (target) {
            is UniversalOpenTarget.InstalledApp ->
                PhoneActions.launchApp(context, target.app).map { "Am deschis ${target.app.label}." }
            is UniversalOpenTarget.SystemSetting ->
                PhoneActions.openSystemSetting(context, target.action).map { "Am deschis ${target.labelRo}." }
            is UniversalOpenTarget.SystemIntent -> runCatching {
                val intent = Intent(target.intent).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                context.startActivity(intent)
                "Am deschis ${target.labelRo}."
            }
            is UniversalOpenTarget.Website ->
                PhoneActions.openWebsite(context, target.url).map { "Am deschis ${target.labelRo} în browser." }
            is UniversalOpenTarget.InternalScreen -> {
                openInternal(target.screen)
                Result.success("Am deschis ${target.labelRo}.")
            }
            is UniversalOpenTarget.NotFoundOfferSearch ->
                PhoneActions.openWebsite(context, target.googleUrl).map { "Nu am găsit aplicația „${target.rawQuery}” — am deschis căutarea pe Google." }
        }

    fun openPlayStoreSearch(context: Context, query: String): Result<Unit> = runCatching {
        val trimmed = query.trim()
        if (trimmed.isBlank()) {
            val launch = context.packageManager.getLaunchIntentForPackage("com.android.vending")
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launch)
                return@runCatching
            }
            PhoneActions.openWebsite(context, "https://play.google.com/store").getOrThrow()
            return@runCatching
        }
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=${Uri.encode(trimmed)}")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(market)
        } catch (_: Exception) {
            PhoneActions.openWebsite(context, "https://play.google.com/store/search?q=${Uri.encode(trimmed)}&c=apps")
                .getOrThrow()
        }
    }

    private fun resolveSystemIntent(norm: String): UniversalOpenTarget? = when (norm) {
        "descarcari", "downloads", "download" ->
            UniversalOpenTarget.SystemIntent(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS), "Descărcări")
        "alarma", "alarme", "ceas alarma" ->
            UniversalOpenTarget.SystemIntent(Intent(AlarmClock.ACTION_SHOW_ALARMS), "Alarme")
        "camera foto", "camera", "aparat foto" ->
            UniversalOpenTarget.SystemIntent(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), "Camera Foto")
        "camera video", "filmeaza", "video camera" ->
            UniversalOpenTarget.SystemIntent(Intent(MediaStore.INTENT_ACTION_VIDEO_CAMERA), "Camera Video")
        "telefon", "apelator", "dialer", "tastatura apel" ->
            UniversalOpenTarget.SystemIntent(Intent(Intent.ACTION_DIAL), "Apelator Telefon")
        "fisiere", "file manager", "manager fisiere" ->
            UniversalOpenTarget.SystemIntent(
                Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                },
                "Manager Fișiere"
            )
        "magazin play", "play store", "google play" ->
            UniversalOpenTarget.SystemIntent(
                Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=")),
                "Google Play Store"
            )
        else -> null
    }

    private fun findAppSmart(context: Context, normQuery: String): ResolvedApp? {
        if (normQuery.isBlank()) return null
        val expandedTerms = mutableSetOf(normQuery)
        phoneticAliases.forEach { (canonical, aliases) ->
            if (normQuery == canonical || aliases.any { normQuery == it || (it.length >= 4 && normQuery.contains(it)) }) {
                expandedTerms.add(canonical)
                expandedTerms.addAll(aliases)
            }
        }

        val apps = PhoneActions.listInstalledApps(context)
        val queryTokens = normQuery.split(" ").filter { it.length >= 2 }

        val best = apps.mapNotNull { app ->
            val label = RomanianTextUtils.normalizeForSearch(app.label)
            val pkg = app.packageName.lowercase()
            val score = when {
                label == normQuery -> 120
                expandedTerms.any { it.length >= 2 && label == it } -> 110
                label.startsWith(normQuery) && normQuery.length >= 2 -> 95
                expandedTerms.any { it.length >= 3 && label.startsWith(it) } -> 88
                expandedTerms.any { it.length >= 3 && label.contains(it) } -> 75
                expandedTerms.any { it.length >= 4 && pkg.contains(it.replace(" ", "")) } -> 65
                queryTokens.isNotEmpty() && queryTokens.all { label.contains(it) } -> 72
                normQuery.length >= 4 && levenshtein(label.take(normQuery.length + 2), normQuery) <= 1 -> 60
                else -> 0
            }
            if (score > 0) score to app else null
        }.maxByOrNull { it.first }

        return best?.second
    }

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        val dp = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = dp[0]
            dp[0] = i
            for (j in 1..b.length) {
                val temp = dp[j]
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[j] = minOf(dp[j] + 1, dp[j - 1] + 1, prev + cost)
                prev = temp
            }
        }
        return dp[b.length]
    }
}
