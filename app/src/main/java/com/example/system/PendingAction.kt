package com.example.system

import android.view.KeyEvent
import com.example.accessibility.GlobalControlAction
import com.example.accessibility.SwipeDirection
import org.json.JSONObject
import java.util.UUID

/**
 * Orice acțiune pe telefon necesită confirmarea EXPLICITĂ a utilizatorului înainte de execuție.
 */
sealed class PendingAction(val id: String = UUID.randomUUID().toString()) {
    abstract val title: String
    abstract val description: String

    data class DialContact(
        val contactName: String,
        val phoneNumber: String
    ) : PendingAction() {
        override val title: String = "Deschide apelare"
        override val description: String = "Pregătesc apelatorul pentru $contactName ($phoneNumber)."
    }

    data class ComposeSms(
        val contactName: String,
        val phoneNumber: String,
        val messageBody: String
    ) : PendingAction() {
        override val title: String = "Deschide mesaj SMS"
        override val description: String =
            if (messageBody.isBlank()) "Pregătesc un SMS pentru $contactName ($phoneNumber)."
            else "Către $contactName ($phoneNumber): „$messageBody”"
    }

    data class SelectContact(
        val query: String,
        val purpose: ContactActionPurpose,
        val smsBody: String = "",
        val matches: List<DeviceContactEntry>
    ) : PendingAction() {
        override val title: String = "Alege contactul (${matches.size} rezultate)"
        override val description: String =
            "Am găsit mai multe contacte pentru „$query”. Nu îmbin duplicatele — alege exact intrarea dorită:"
    }

    data class OpenApp(
        val app: ResolvedApp
    ) : PendingAction() {
        override val title: String = "Deschide aplicația"
        override val description: String = "Dorești să deschid ${app.label}?"
    }

    data class OpenSetting(
        val action: String,
        val settingLabel: String
    ) : PendingAction() {
        override val title: String = "Deschide setările"
        override val description: String = "Dorești să deschid $settingLabel?"
    }

    data class OpenWebsite(
        val url: String
    ) : PendingAction() {
        override val title: String = "Deschide site web"
        override val description: String = "Dorești să deschid $url în browser?"
    }

    data class ToggleFlashlight(
        val turnOn: Boolean
    ) : PendingAction() {
        override val title: String = if (turnOn) "Aprinde lanterna" else "Stinge lanterna"
        override val description: String =
            if (turnOn) "Dorești să aprind lanterna telefonului?"
            else "Dorești să sting lanterna telefonului?"
    }

    data class AdjustVolume(
        val volumeAction: VolumeAction
    ) : PendingAction() {
        override val title: String = volumeAction.labelRo
        override val description: String = "Confirmă pentru a ajusta volumul media al telefonului."
    }

    data class MediaControl(
        val keyCode: Int,
        val actionLabel: String
    ) : PendingAction() {
        override val title: String = actionLabel
        override val description: String = "Confirmă pentru a trimite comanda media către playerul activ."
    }

    data class CreateNote(
        val noteTitle: String,
        val noteContent: String
    ) : PendingAction() {
        override val title: String = "Salvează notiță locală"
        override val description: String = "Titlu: $noteTitle\n$noteContent"
    }

    data class CreateReminder(
        val reminderTitle: String,
        val triggerAtMillis: Long,
        val friendlyTime: String
    ) : PendingAction() {
        override val title: String = "Creează memento"
        override val description: String = "„$reminderTitle” — $friendlyTime"
    }

    data class RequestContactsPermission(
        val pendingQuery: String,
        val purpose: ContactActionPurpose,
        val smsBody: String = ""
    ) : PendingAction() {
        override val title: String = "Permisiune Contacte necesară"
        override val description: String =
            "Pentru a căuta „$pendingQuery” în agenda ta, JARVIS are nevoie de acces doar-citire la contacte. Nu modific și nu îmbin contactele."
    }

    data class GlobalSystemAction(
        val globalAction: GlobalControlAction
    ) : PendingAction() {
        override val title: String = globalAction.labelRo
        override val description: String =
            "Confirmă pentru a executa comanda de sistem „${globalAction.labelRo}” prin Accessibility."
    }

    data class GestureSwipe(
        val direction: SwipeDirection
    ) : PendingAction() {
        override val title: String = direction.labelRo
        override val description: String =
            "Confirmă pentru a efectua gestul „${direction.labelRo}” pe ecran."
    }

    data class ClickOnScreen(
        val targetText: String
    ) : PendingAction() {
        override val title: String = "Apasă pe ecran"
        override val description: String =
            "Confirmă pentru a apăsa pe elementul „$targetText” vizibil pe ecranul activ."
    }

    data class TypeOnScreen(
        val text: String
    ) : PendingAction() {
        override val title: String = "Scrie în câmpul activ"
        override val description: String =
            "Confirmă pentru a scrie „$text” în câmpul selectat (câmpurile de parolă sunt blocate)."
    }

    data object ReadScreen : PendingAction() {
        override val title: String = "Citește ecranul"
        override val description: String =
            "Confirmă pentru a citi textul vizibil pe ecranul curent (parolele sunt ignorate)."
    }

    data class EnableAccessibility(
        val requestedActionLabel: String
    ) : PendingAction() {
        override val title: String = "Activează Accessibility"
        override val description: String =
            "Pentru „$requestedActionLabel”, activează serviciul JARVIS în Setări → Accesibilitate → Aplicații instalate → JARVIS. Parolele nu sunt citite și nu sunt salvate."
    }
}

enum class ContactActionPurpose {
    CALL, SMS, SEARCH_ONLY
}

data class ParsedCommand(
    val type: String,
    val target: String,
    val body: String = "",
    val timeMinutes: Int = 0
)

object CommandParser {

    fun parseFromJson(jsonText: String): ParsedCommand? {
        return try {
            val obj = JSONObject(jsonText)
            val type = obj.optString("type").trim().uppercase()
            val target = obj.optString("target").trim()
            val body = obj.optString("body").trim()
            val timeMinutes = obj.optInt("timeMinutes", 0)
            if (type.isBlank()) null else ParsedCommand(type, target, body, timeMinutes)
        } catch (_: Exception) {
            null
        }
    }

    fun isPhoneNumber(raw: String): Boolean {
        val cleaned = raw.trim()
        val digits = cleaned.filter { it.isDigit() }
        val allowedChars = cleaned.all { it.isDigit() || it in "+- ()./" }
        return allowedChars && digits.length >= 4
    }

    private fun stripCommandWrappers(raw: String): String {
        var s = raw.trim().trimEnd('.', '!', '?', ',')
        val leadingPrefixes = listOf(
            Regex("^(?:hei|salut|ok|hey)?[\\s,]*(?:jarvis|vasea)[\\s,:-]+", RegexOption.IGNORE_CASE),
            Regex("^(?:te rog|vă rog|va rog)[\\s,]+", RegexOption.IGNORE_CASE),
            Regex("^(?:poți să|poti sa|poți sa|poti să|aș vrea să|as vrea sa|vreau să|vreau sa)\\s+", RegexOption.IGNORE_CASE),
            Regex("^(?:îmi poți|imi poti|fă-mi|fa-mi)\\s+", RegexOption.IGNORE_CASE)
        )
        repeat(3) {
            for (rx in leadingPrefixes) {
                s = rx.replaceFirst(s, "").trim()
            }
        }
        s = s.replace(Regex("[\\s,]+(?:te rog|vă rog|va rog|ms|mersi)$", RegexOption.IGNORE_CASE), "")
            .trim().trimEnd('.', '!', '?', ',')
        return s
    }

    private fun safeSuffixAfter(original: String, matchEndInNorm: Int, matchedTargetNorm: String): String {
        val len = matchedTargetNorm.length.coerceAtMost(original.length)
        val candidate = if (matchEndInNorm > 0 && original.length >= len) {
            original.takeLast(len).trim()
        } else {
            matchedTargetNorm.trim()
        }
        return candidate.trimEnd('.', '!', '?', ',')
    }

    /**
     * Detectare rapidă locală în limba română naturală (funcționează 100% offline, fără Firebase AI).
     */
    fun parseLocalCommand(rawInput: String): ParsedCommand? {
        val text = stripCommandWrappers(rawInput)
        if (text.isBlank()) return null
        val norm = RomanianTextUtils.normalizeForSearch(text)

        // 1. Lanternă
        if ("lanterna" in norm || "blitz" in norm || "blit" in norm) {
            if ("stinge" in norm || "opreste" in norm || "inchide" in norm || "off" in norm || "dezactiveaza" in norm) {
                return ParsedCommand("FLASHLIGHT", "OFF")
            }
            if ("aprinde" in norm || "porneste" in norm || "deschide" in norm || "activeaza" in norm || "on" in norm || norm == "lanterna") {
                return ParsedCommand("FLASHLIGHT", "ON")
            }
        }

        // 2. Control media (play/pause/next/prev — fără permisiuni)
        when {
            norm in listOf("pauza", "opreste muzica", "pune pauza") || "opreste muzica" in norm ->
                return ParsedCommand("MEDIA", KeyEvent.KEYCODE_MEDIA_PAUSE.toString(), "Pauză muzică")
            norm in listOf("reda muzica", "porneste muzica", "continua muzica", "play") || "porneste muzica" in norm ->
                return ParsedCommand("MEDIA", KeyEvent.KEYCODE_MEDIA_PLAY.toString(), "Pornește muzica")
            "urmatoarea melodie" in norm || "melodia urmatoare" in norm || norm == "next" ->
                return ParsedCommand("MEDIA", KeyEvent.KEYCODE_MEDIA_NEXT.toString(), "Melodia următoare")
            "melodia anterioara" in norm || "precedenta melodie" in norm || norm == "previous" ->
                return ParsedCommand("MEDIA", KeyEvent.KEYCODE_MEDIA_PREVIOUS.toString(), "Melodia anterioară")
        }

        // 3. Volum
        if ("volum" in norm || norm == "mut" || norm == "silentios" || "da mai tare" in norm || "da mai incet" in norm || "fara sunet" in norm || "opreste sunetul" in norm) {
            return when {
                "mut" in norm || "silentios" in norm || "opreste sunetul" in norm || "fara sunet" in norm ->
                    ParsedCommand("VOLUME", "MUTE")
                "jos" in norm || "incet" in norm || "scade" in norm || "micsoreaza" in norm || "minim" in norm ->
                    ParsedCommand("VOLUME", "DOWN")
                else -> ParsedCommand("VOLUME", "UP")
            }
        }

        // 3b. Control complet telefon prin Accessibility (global actions, gesturi, click, scriere, citire ecran)
        when {
            norm in listOf("inapoi", "da inapoi", "mergi inapoi", "butonul inapoi", "back") ->
                return ParsedCommand("GLOBAL_ACTION", "BACK")
            norm in listOf("acasa", "mergi acasa", "ecran principal", "ecranul principal", "home", "du-ma acasa") ->
                return ParsedCommand("GLOBAL_ACTION", "HOME")
            norm in listOf("recente", "aplicatii recente", "aplicatiile recente", "task-uri", "taskuri", "recents", "deschide recente") ->
                return ParsedCommand("GLOBAL_ACTION", "RECENTS")
            norm in listOf(
                "notificari", "notificarile", "arata notificarile", "arata notificari",
                "deschide notificarile", "trage notificarile", "bara de notificari", "vezi notificarile"
            ) -> return ParsedCommand("GLOBAL_ACTION", "NOTIFICATIONS")
            norm in listOf("setari rapide", "panou rapid", "panoul rapid", "comenzi rapide", "quick settings", "deschide setari rapide") ->
                return ParsedCommand("GLOBAL_ACTION", "QUICK_SETTINGS")
            norm in listOf("meniu oprire", "meniul de oprire", "meniu power", "power menu", "opreste telefonul", "inchide telefonul") ->
                return ParsedCommand("GLOBAL_ACTION", "POWER_DIALOG")
            norm in listOf("blocheaza ecranul", "blocheaza telefonul", "lock screen", "inchide ecranul") ->
                return ParsedCommand("GLOBAL_ACTION", "LOCK_SCREEN")
            norm in listOf(
                "captura de ecran", "fa captura de ecran", "fa o captura de ecran",
                "screenshot", "fa un screenshot", "fa poza la ecran", "print screen"
            ) -> return ParsedCommand("GLOBAL_ACTION", "SCREENSHOT")

            norm in listOf("deruleaza in jos", "deruleaza jos", "da mai jos", "scroll jos", "scroll down", "da in jos") ->
                return ParsedCommand("GESTURE_SWIPE", "DOWN")
            norm in listOf("deruleaza in sus", "deruleaza sus", "da mai sus", "scroll sus", "scroll up", "da in sus") ->
                return ParsedCommand("GESTURE_SWIPE", "UP")
            norm in listOf("gliseaza la stanga", "gliseaza stanga", "swipe stanga", "swipe left", "da la stanga") ->
                return ParsedCommand("GESTURE_SWIPE", "LEFT")
            norm in listOf("gliseaza la dreapta", "gliseaza dreapta", "swipe dreapta", "swipe right", "da la dreapta") ->
                return ParsedCommand("GESTURE_SWIPE", "RIGHT")

            norm in listOf("citeste ecranul", "ce este pe ecran", "ce e pe ecran", "ce scrie pe ecran", "arata ce e pe ecran") ->
                return ParsedCommand("READ_SCREEN", "")
        }

        Regex("^(?:scrie\\s+textul|scrie\\s+aici|scrie\\s+pe\\s+ecran|tasteaza|introdu\\s+textul)\\s*[:\\-]?\\s+(.+)$")
            .find(norm)?.let { m ->
                val toType = safeSuffixAfter(text, m.range.last, m.groupValues[1].trim())
                if (toType.isNotBlank()) return ParsedCommand("TYPE_TEXT", toType)
            }

        Regex("^(?:apasa\\s+pe|apasati\\s+pe|click\\s+pe|da\\s+click\\s+pe|selecteaza|atinge)\\s+(.+)$")
            .find(norm)?.let { m ->
                val target = safeSuffixAfter(text, m.range.last, m.groupValues[1].trim())
                if (target.isNotBlank()) return ParsedCommand("CLICK_TEXT", target)
            }

        // 4. SMS / Mesaj (multe formulări românești naturale)
        val smsPatterns = listOf(
            Regex("^(?:trimite(?:-i)?\\s+(?:un\\s+)?(?:sms|mesaj)|da(?:-i)?\\s+(?:un\\s+)?(?:sms|mesaj)|scrie(?:-i)?)\\s+(?:lui|catre|la|pe)\\s+([^:,]+?)(?:[:,-]\\s*(.+)|\\s+(?:ca|cu\\s+textul)\\s+(.+))?$"),
            Regex("^(?:trimite|da)\\s+(?:un\\s+)?(?:sms|mesaj)\\s+([+0-9][0-9\\s-]{3,})(?:[:,-]?\\s+(.+))?$")
        )
        for (rx in smsPatterns) {
            rx.find(norm)?.let { m ->
                val rawTarget = m.groupValues[1].trim()
                val body = m.groupValues.drop(2).firstOrNull { it.isNotBlank() }.orEmpty().trim()
                if (rawTarget.isNotBlank()) return ParsedCommand("SEND_SMS", rawTarget, body)
            }
        }

        // 5. Apelare (sună, sun-o, sună-l, apelează, dă telefon, dă un apel)
        val callPatterns = listOf(
            Regex("^(?:suna(?:-l|-o)?|sun-o|sun-l|suni?\\s+(?:pe|la)|apeleaza(?:-l|-o)?|da(?:-i)?\\s+(?:un\\s+)?(?:telefon|apel)\\s+(?:lui|la|pe)|suna)\\s+(?:pe\\s+|la\\s+|lui\\s+)?(.+)$")
        )
        for (rx in callPatterns) {
            rx.find(norm)?.let { m ->
                val targetNorm = m.groupValues[1].trim()
                if (targetNorm.isNotBlank()) {
                    val target = safeSuffixAfter(text, m.range.last, targetNorm)
                    return ParsedCommand("CALL_CONTACT", target)
                }
            }
        }

        // 6. Căutare pe Google
        Regex("^(?:cauta\\s+pe\\s+(?:google|internet|net)\\s+)(.+)$")
            .find(norm)?.let { m ->
                val q = safeSuffixAfter(text, m.range.last, m.groupValues[1].trim())
                if (q.isNotBlank()) return ParsedCommand("GOOGLE_SEARCH", q)
            }

        // 7. Căutare contact
        Regex("^(?:cauta\\s+(?:in\\s+contacte\\s+|contact(?:ul)?\\s+)|gaseste\\s+contact(?:ul)?\\s+)(.+)$")
            .find(norm)?.let { m ->
                val query = safeSuffixAfter(text, m.range.last, m.groupValues[1].trim())
                if (query.isNotBlank()) return ParsedCommand("SEARCH_CONTACT", query)
            }

        // 8. Notiță directă
        Regex("^(?:noteaza|creeaza\\s+o\\s+notita|salveaza\\s+notita)\\s*[:\\-\\s]\\s*(.+)$")
            .find(norm)?.let { m ->
                val content = safeSuffixAfter(text, m.range.last, m.groupValues[1].trim())
                if (content.isNotBlank()) return ParsedCommand("CREATE_NOTE", "Notiță rapidă", content)
            }

        // 9. Memento rapid: "amintește-mi peste 10 minute să ..."
        Regex("^aminteste(?:-mi)?\\s+peste\\s+(\\d+)\\s*(?:min|minute|minut)?\\s*(?:sa\\s+)?(.+)$")
            .find(norm)?.let { m ->
                val mins = m.groupValues[1].toIntOrNull() ?: 15
                val title = safeSuffixAfter(text, m.range.last, m.groupValues[2].trim())
                if (title.isNotBlank()) return ParsedCommand("CREATE_REMINDER", title, "", mins)
            }

        // 10. Setări sistem
        val settingsKeywords = listOf(
            "setari", "setarile", "wifi", "wi-fi", "bluetooth", "luminozitate",
            "afisaj", "baterie", "locatie", "gps", "date mobile", "notificari", "sunet"
        )
        if (settingsKeywords.any { kw ->
                norm.contains("deschide $kw") ||
                    norm.contains("porneste $kw") ||
                    norm.contains("activeaza $kw") ||
                    norm.contains("mergi la $kw") ||
                    norm.contains("intra in $kw") ||
                    norm == kw ||
                    norm == "setari $kw"
            }
        ) {
            return ParsedCommand("OPEN_SETTINGS", norm)
        }

        // 11. Deschide website
        Regex("^(?:deschide|porneste|intra\\s+pe)\\s+(?:site-ul\\s+)?((?:https?://)?[a-z0-9\\-]+\\.[a-z]{2,}(?:/\\S*)?)$")
            .find(norm)?.let {
                return ParsedCommand("OPEN_WEBSITE", it.groupValues[1])
            }

        // 12. Deschide / pornește / lansează / intră în / dă drumul la [aplicație]
        Regex("^(?:deschide(?:-mi)?|porneste(?:-mi)?|lanseaza|intra\\s+pe|intra\\s+in|da\\s+drumul\\s+la)\\s+(?:aplicatia\\s+)?(.+)$")
            .find(norm)?.let { m ->
                val targetNorm = m.groupValues[1].trim()
                if (targetNorm.isNotBlank() && !targetNorm.contains(".")) {
                    val target = safeSuffixAfter(text, m.range.last, targetNorm)
                    return ParsedCommand("OPEN_APP", target)
                }
            }

        return null
    }
}
