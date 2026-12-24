package com.example.system

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.SystemClock
import android.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Unelte reale suplimentare pentru JARVIS (100% locale / native Android, fără permisiuni extra).
 */
object ToolboxHelpers {

    private val rng = SecureRandom()
    private var sosJob: Job? = null

    private val morseMap: Map<Char, String> = mapOf(
        'A' to ".-", 'B' to "-...", 'C' to "-.-.", 'D' to "-..", 'E' to ".",
        'F' to "..-.", 'G' to "--.", 'H' to "....", 'I' to "..", 'J' to ".---",
        'K' to "-.-", 'L' to ".-..", 'M' to "--", 'N' to "-.", 'O' to "---",
        'P' to ".--.", 'Q' to "--.-", 'R' to ".-.", 'S' to "...", 'T' to "-",
        'U' to "..-", 'V' to "...-", 'W' to ".--", 'X' to "-..-", 'Y' to "-.--",
        'Z' to "--..",
        '0' to "-----", '1' to ".----", '2' to "..---", '3' to "...--", '4' to "....-",
        '5' to ".....", '6' to "-....", '7' to "--...", '8' to "---..", '9' to "----."
    )

    fun toMorse(input: String): String {
        val norm = RomanianTextUtils.normalizeForSearch(input).uppercase(Locale.US)
        return norm.trim().split(Regex("\\s+")).joinToString(" / ") { word ->
            word.mapNotNull { morseMap[it] }.joinToString(" ")
        }.ifBlank { "—" }
    }

    fun startTorchMorse(
        context: Context,
        scope: CoroutineScope,
        message: String,
        onStateChange: (Boolean) -> Unit
    ) {
        stopTorchEffect(context)
        val morse = toMorse(message.ifBlank { "SOS" })
        sosJob = scope.launch {
            onStateChange(true)
            try {
                while (isActive) {
                    for (ch in morse) {
                        when (ch) {
                            '.' -> {
                                PhoneActions.setFlashlight(context, true)
                                delay(160L)
                                PhoneActions.setFlashlight(context, false)
                                delay(140L)
                            }
                            '-' -> {
                                PhoneActions.setFlashlight(context, true)
                                delay(420L)
                                PhoneActions.setFlashlight(context, false)
                                delay(140L)
                            }
                            ' ' -> delay(260L)
                            '/' -> delay(520L)
                        }
                    }
                    delay(1200L)
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                PhoneActions.setFlashlight(context, false)
                onStateChange(false)
            }
        }
    }

    fun startTorchStrobe(
        context: Context,
        scope: CoroutineScope,
        intervalMs: Long = 180L,
        onStateChange: (Boolean) -> Unit
    ) {
        stopTorchEffect(context)
        sosJob = scope.launch {
            onStateChange(true)
            try {
                var on = false
                while (isActive) {
                    on = !on
                    PhoneActions.setFlashlight(context, on)
                    delay(intervalMs.coerceIn(110L, 1000L))
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                PhoneActions.setFlashlight(context, false)
                onStateChange(false)
            }
        }
    }

    fun stopTorchEffect(context: Context) {
        sosJob?.cancel()
        sosJob = null
        PhoneActions.setFlashlight(context, false)
    }

    fun vibrateMorse(context: Context, message: String) {
        val morse = toMorse(message.ifBlank { "SOS" })
        val pattern = buildList<Long> {
            add(0L)
            morse.take(28).forEach { ch ->
                when (ch) {
                    '.' -> { add(110L); add(90L) }
                    '-' -> { add(310L); add(90L) }
                    ' ' -> { add(0L); add(220L) }
                    '/' -> { add(0L); add(380L) }
                }
            }
        }.toLongArray()
        PrankEffectsHelper.vibratePulse(context, pattern)
    }

    fun copyToClipboard(context: Context, label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    fun readClipboardText(context: Context): String? = runCatching {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val item = cm?.primaryClip?.getItemAt(0)
        item?.coerceToText(context)?.toString()?.trim()?.takeIf { it.isNotBlank() }
    }.getOrNull()

    fun encodeBase64(text: String): String =
        Base64.encodeToString(text.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)

    fun decodeBase64(encoded: String): Result<String> = runCatching {
        val bytes = Base64.decode(encoded.trim(), Base64.DEFAULT)
        String(bytes, Charsets.UTF_8)
    }

    fun textStats(text: String): String {
        val chars = text.length
        val noSpaces = text.count { !it.isWhitespace() }
        val words = text.trim().split(Regex("\\s+")).count { it.isNotBlank() }
        val readSec = if (words == 0) 0 else ((words * 60) / 200).coerceAtLeast(1)
        return "Caractere: $chars ($noSpaces fără spații) • Cuvinte: $words • Citire: ~${readSec}s"
    }

    fun generatePin(digits: Int = 4): String {
        val safe = digits.coerceIn(4, 8)
        return buildString {
            repeat(safe) { append(rng.nextInt(10)) }
        }
    }

    fun formatUptime(): String {
        val totalSec = SystemClock.elapsedRealtime() / 1000L
        val days = totalSec / 86400
        val hours = (totalSec % 86400) / 3600
        val mins = (totalSec % 3600) / 60
        return buildString {
            if (days > 0) append("${days}z ")
            append("${hours}h ${mins}m")
        }
    }

    fun buildMorningBriefing(context: Context, userName: String, holidayGreeting: String): String {
        val now = Date()
        val timeStr = SimpleDateFormat("HH:mm", Locale.forLanguageTag("ro-RO")).format(now)
        val dateStr = SimpleDateFormat("EEEE, d MMMM yyyy", Locale.forLanguageTag("ro-RO")).format(now)
        val bi = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = bi?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = bi?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100 / scale) else -1
        val namePart = if (userName.isNotBlank()) ", $userName" else ""
        val holidayPart = if (holidayGreeting.isNotBlank()) "\n$holidayGreeting" else ""
        val batPart = if (pct >= 0) "\nBateria este la $pct%." else ""
        return "Bună ziua$namePart! Este ora $timeStr, $dateStr.$batPart\nTelefonul funcționează de ${formatUptime()}.$holidayPart"
    }

    fun buildExtendedDeviceReport(context: Context): String {
        val dm = context.resources.displayMetrics
        val base = LocalUtilities.readPhoneStatusReport(context)
        return "$base\n• Timp activ (uptime): ${formatUptime()}\n• Ecran: ${dm.widthPixels}×${dm.heightPixels} px (${dm.densityDpi} dpi)\n• Android: ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})"
    }

    fun calculateTip(bill: Double, tipPercent: Double, people: Int): String {
        val safePeople = people.coerceAtLeast(1)
        val tip = bill * (tipPercent / 100.0)
        val total = bill + tip
        val perPerson = total / safePeople
        return String.format(
            Locale.US,
            "Bacșiș (%.0f%%): %.2f\nTotal: %.2f\nDe persoană (%d): %.2f",
            tipPercent, tip, total, safePeople, perPerson
        )
    }

    fun calculateDiscount(price: Double, discountPercent: Double): String {
        val saved = price * (discountPercent / 100.0)
        val finalPrice = (price - saved).coerceAtLeast(0.0)
        return String.format(
            Locale.US,
            "Economisești (%.0f%%): %.2f\nPreț final: %.2f",
            discountPercent, saved, finalPrice
        )
    }

    fun pickRandomOption(raw: String): String {
        val parts = raw.split(Regex("[,;\\n]|\\s+sau\\s+")).map { it.trim() }.filter { it.isNotBlank() }
        if (parts.isEmpty()) return "Scrie cel puțin două opțiuni separate prin virgulă."
        val choice = parts[rng.nextInt(parts.size)]
        return "Am ales: „$choice”!"
    }

    private val magic8Answers = listOf(
        "Cu siguranță da!",
        "Toate semnele indică da.",
        "Da, e un moment bun.",
        "Foarte probabil!",
        "Mai bine mai aștepți puțin.",
        "Întreabă din nou mai târziu.",
        "Nu sunt sigur încă — verifică detaliile.",
        "Mai degrabă nu.",
        "Nu conta pe asta acum.",
        "Răspunsul e chiar în fața ta — zâmbește!"
    )

    private val jokesRo = listOf(
        "De ce nu se ceartă niciodată calculatoarele între ele? Pentru că au deja prea multe ferestre deschise.",
        "Cum salută un programator dimineața? Hello, Coffee!",
        "Ce îi spune bateria încărcătorului? Fără tine sunt pe 1%.",
        "De ce a mers Wi-Fi-ul la doctor? Pentru că avea semnal slab la emoții.",
        "Ce zice un telefon care cade pe covor? Uf, ce noroc de aterizare moale!",
        "Cum se numesc doi roboți care fac glume? Byte și Giggle!"
    )

    private val factsRo = listOf(
        "Caracatițele au trei inimi și sânge de culoare albastră.",
        "Mierea naturală nu expiră niciodată dacă este păstrată etanș.",
        "Lumina Soarelui ajunge pe Pământ în aproximativ 8 minute și 20 de secunde.",
        "O zi pe planeta Venus este mai lungă decât un an pe Venus.",
        "Inima umană bate de aproximativ 100.000 de ori într-o singură zi.",
        "Bambusul este una dintre cele mai rapide plante din lume — poate crește aproape 1 metru într-o zi."
    )

    private val quotesRo = listOf(
        "Pașii mici făcuți în fiecare zi construiesc cele mai mari reușite.",
        "Nu trebuie să știi tot drumul ca să faci primul pas.",
        "Curiozitatea este motorul oricărei descoperiri grozave.",
        "Concentrează-te pe ce poți îmbunătăți azi — restul vine pas cu pas.",
        "Un zâmbet sincer schimbă atmosfera întregii zile."
    )

    fun magic8Ball(): String = "Sfera Magică spune: ${magic8Answers[rng.nextInt(magic8Answers.size)]}"
    fun randomJoke(): String = jokesRo[rng.nextInt(jokesRo.size)]
    fun randomFact(): String = "Știai că: ${factsRo[rng.nextInt(factsRo.size)]}"
    fun randomQuote(): String = quotesRo[rng.nextInt(quotesRo.size)]
}
