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
        val phoneNumber: String,
        val isPrivate: Boolean = false,
        val privatePrefix: String = "#31#"
    ) : PendingAction() {
        override val title: String =
            if (isPrivate) "Apel cu număr privat ($privatePrefix)" else "Deschide apelare"
        override val description: String =
            if (isPrivate) {
                "Pregătesc apelatorul cu număr ascuns ($privatePrefix$phoneNumber) pentru $contactName. Ascunderea numărului depinde de operatorul mobil."
            } else {
                "Pregătesc apelatorul pentru $contactName ($phoneNumber)."
            }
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
        val requestedActionLabel: String,
        val needsRestart: Boolean = false
    ) : PendingAction() {
        override val title: String =
            if (needsRestart) "Repornește Accessibility" else "Activează Accessibility"
        override val description: String =
            if (needsRestart) {
                "Android arată JARVIS Accessibility ca BIFAT, dar nu l-a conectat după actualizare. Pentru „$requestedActionLabel”, intră în Setări → Accesibilitate → Aplicații instalate → JARVIS, OPREȘTE-L și REPORNEȘTE-L o dată. (Pe Samsung, dacă e gri, deschide Info aplicație → ⋮ → Permite setările restricționate.)"
            } else {
                "Pentru „$requestedActionLabel”, activează serviciul JARVIS în Setări → Accesibilitate → Aplicații instalate → JARVIS. Parolele nu sunt citite și nu sunt salvate."
            }
    }

    data class SetTimer(
        val durationSeconds: Int,
        val label: String
    ) : PendingAction() {
        override val title: String = "Pornește cronometru / timer"
        override val description: String =
            "Timer de ${formatDurationRo(durationSeconds)}" + if (label.isNotBlank()) " — „$label”" else ""
    }

    data class SetAlarm(
        val hour: Int,
        val minute: Int,
        val label: String
    ) : PendingAction() {
        override val title: String = "Setează alarmă"
        override val description: String =
            String.format(java.util.Locale.US, "Alarmă la %02d:%02d", hour, minute) +
                if (label.isNotBlank()) " — „$label”" else ""
    }

    data class AddCalendarEvent(
        val eventTitle: String,
        val beginMillis: Long,
        val friendlyWhen: String
    ) : PendingAction() {
        override val title: String = "Adaugă în calendar"
        override val description: String = "Eveniment „$eventTitle” — $friendlyWhen"
    }

    data class OpenMaps(
        val query: String
    ) : PendingAction() {
        override val title: String = "Caută / navighează pe hartă"
        override val description: String = "Deschid Google Maps / Waze pentru „$query”."
    }

    data class SearchYouTube(
        val query: String
    ) : PendingAction() {
        override val title: String = "Caută pe YouTube"
        override val description: String = "Deschid căutarea YouTube pentru „$query”."
    }

    data class OpenWhatsApp(
        val targetPhone: String,
        val messageBody: String
    ) : PendingAction() {
        override val title: String = "Deschide mesaj WhatsApp"
        override val description: String =
            if (targetPhone.isNotBlank()) "Către $targetPhone: „$messageBody”"
            else "Pregătesc mesajul WhatsApp: „$messageBody”"
    }

    data class ComposeEmail(
        val recipient: String,
        val subject: String,
        val body: String
    ) : PendingAction() {
        override val title: String = "Compune email"
        override val description: String =
            buildString {
                if (recipient.isNotBlank()) append("Către: $recipient\n")
                if (subject.isNotBlank()) append("Subiect: $subject\n")
                if (body.isNotBlank()) append(body)
            }.ifBlank { "Deschid aplicația de email." }
    }

    data class ShareText(
        val textToShare: String
    ) : PendingAction() {
        override val title: String = "Distribuie text"
        override val description: String = "Deschid meniul de distribuire pentru „${textToShare.take(80)}”."
    }

    data class StartGamePilot(
        val app: ResolvedApp?,
        val gameLabel: String,
        val goal: String = ""
    ) : PendingAction() {
        override val title: String = if (app != null) "Pilot AI: $gameLabel" else "Pilot AI pe ecranul activ"
        override val description: String =
            if (app != null) {
                "JARVIS va deschide „$gameLabel”, va analiza capturile de ecran prin AI și va face atingeri/glisări automate. Vei avea mereu butonul STOP sus. Plățile, Google Play și parolele sunt blocate automat."
            } else {
                "JARVIS va prelua controlul ecranului după 3 secunde, va analiza jocul cu AI și va apăsa/glisa automat. Treci pe joc imediat după confirmare. Poți opri oricând din bara STOP de sus."
            }
    }

    data class StartPhoneAgent(
        val goal: String
    ) : PendingAction() {
        override val title: String = "Agent Autonom AI"
        override val description: String =
            "JARVIS va vedea ecranul și va executa pași automați (deschidere aplicații, apăsări, scriere, glisare) pentru obiectivul: „$goal”. Parolele și aplicațiile bancare sunt blocate. Poți opri oricând din butonul STOP de sus."
    }
}

private fun formatDurationRo(seconds: Int): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return buildList {
        if (h > 0) add("$h h")
        if (m > 0) add("$m min")
        if (s > 0 || isEmpty()) add("$s sec")
    }.joinToString(" ")
}

enum class ContactActionPurpose {
    CALL, CALL_PRIVATE, SMS, SEARCH_ONLY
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

            norm in listOf(
                "opreste jocul", "stop joc", "stop pilot", "opreste pilotul", "opreste pilot",
                "opreste ai-ul din joc", "gata jocul", "nu mai juca", "inchide pilotul"
            ) -> return ParsedCommand("STOP_GAME_PILOT", "")

            norm in listOf(
                "selfie", "fa un selfie", "fa-mi un selfie", "poza selfie",
                "fa o poza cu camera din fata", "fa poza cu camera din fata",
                "poza cu fata", "fa o poza cu fata"
            ) -> return ParsedCommand("TAKE_PHOTO", "front", "auto")

            norm in listOf(
                "fa o poza", "fa poza", "fa-mi o poza", "fa o fotografie", "fa fotografie",
                "pozeaza", "trage o poza", "captureaza o poza", "fa o poza cu camera din spate",
                "fa poza cu camera din spate", "fotografiaza", "fa-mi o fotografie"
            ) -> return ParsedCommand("TAKE_PHOTO", "back", "auto")

            norm in listOf(
                "camera live", "deschide camera live", "porneste camera live", "mod live",
                "modul live", "vezi cu camera", "uita-te cu camera", "uita-te la asta",
                "ce vezi", "arata la camera", "gemini live", "jarvis live"
            ) -> return ParsedCommand("OPEN_LIVE_CAMERA", "")

            norm in listOf(
                "joaca ecranul", "joaca ecranul curent", "joaca acest joc", "preia jocul",
                "joaca jocul activ", "joaca singur", "porneste pilotul de jocuri", "joaca in locul meu"
            ) -> return ParsedCommand("PLAY_GAME", "")

            norm in listOf(
                "studio imagini", "deschide studio imagini", "imagini ai",
                "generator imagini", "generator de imagini", "creeaza imagini", "genereaza imagini"
            ) -> return ParsedCommand("GENERATE_IMAGE", "")

            norm in listOf(
                "prank panel", "deschide prank panel", "panou farse", "panoul de farse",
                "deschide panoul de farse", "deschide farse", "farse", "mod farse",
                "apel fals", "farsa", "fa o farsa"
            ) -> return ParsedCommand("OPEN_PRANK_PANEL", "")
        }

        Regex("^(?:creeaza(?:-mi)?|genereaza(?:-mi)?|fa(?:-mi)?|deseneaza(?:-mi)?|picteaza(?:-mi)?)\\s+(?:o\\s+|un\\s+)?(?:imagine|poza\\s+ai|desen|tablou|ilustratie|logo|wallpaper|fundal)(?:\\s+(?:cu|de|in\\s+care))?\\s+(.+)$")
            .find(norm)?.let { m ->
                val imgPrompt = safeSuffixAfter(text, m.range.last, m.groupValues[1].trim())
                if (imgPrompt.isNotBlank()) return ParsedCommand("GENERATE_IMAGE", imgPrompt)
            }

        Regex("^deseneaza(?:-mi)?\\s+(.+)$")
            .find(norm)?.let { m ->
                val imgPrompt = safeSuffixAfter(text, m.range.last, m.groupValues[1].trim())
                if (imgPrompt.isNotBlank()) return ParsedCommand("GENERATE_IMAGE", imgPrompt)
            }

        Regex("^(?:joaca-mi|joaca|preia\\s+jocul|porneste\\s+pilot(?:ul)?\\s+(?:pentru|pe))\\s+(?:jocul\\s+|aplicatia\\s+)?(.+)$")
            .find(norm)?.let { m ->
                val gameNameNorm = m.groupValues[1].trim()
                if (gameNameNorm.isNotBlank() && gameNameNorm !in listOf("un joc", "joc", "ceva")) {
                    val gameName = safeSuffixAfter(text, m.range.last, gameNameNorm)
                    return ParsedCommand("PLAY_GAME", gameName)
                }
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

        // 4b. Apel cu număr privat (#31# / ascuns / privat)
        val privateCallPatterns = listOf(
            Regex("^(?:suna(?:-l|-o)?|apeleaza(?:-l|-o)?|da(?:-i)?\\s+(?:un\\s+)?(?:telefon|apel))\\s+(?:cu\\s+)?(?:numar\\s+)?(?:privat|ascuns|anonim|#31#|31)\\s+(?:pe\\s+|la\\s+|lui\\s+)?(.+)$"),
            Regex("^(?:suna(?:-l|-o)?|apeleaza(?:-l|-o)?)\\s+(?:pe\\s+|la\\s+|lui\\s+)?(.+?)\\s+(?:cu\\s+)?(?:numar\\s+)?(?:privat|ascuns|anonim|#31#)$")
        )
        for (rx in privateCallPatterns) {
            rx.find(norm)?.let { m ->
                val targetNorm = m.groupValues[1].trim()
                if (targetNorm.isNotBlank()) {
                    val target = safeSuffixAfter(text, m.range.last, targetNorm)
                    return ParsedCommand("CALL_PRIVATE", target, "#31#")
                }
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

        // 6. Căutare pe YouTube
        Regex("^(?:cauta\\s+pe\\s+youtube|pune\\s+pe\\s+youtube|youtube)\\s+(.+)$")
            .find(norm)?.let { m ->
                val q = safeSuffixAfter(text, m.range.last, m.groupValues[1].trim())
                if (q.isNotBlank()) return ParsedCommand("YOUTUBE_SEARCH", q)
            }

        // 6b. Hartă / Navigație
        Regex("^(?:navigheaza\\s+(?:la|catre|spre)|arata\\s+pe\\s+harta|cauta\\s+pe\\s+harta|drum(?:ul)?\\s+spre|unde\\s+este)\\s+(.+)$")
            .find(norm)?.let { m ->
                val q = safeSuffixAfter(text, m.range.last, m.groupValues[1].trim())
                if (q.isNotBlank()) return ParsedCommand("OPEN_MAPS", q)
            }

        // 6c. Timer / Cronometru: "pune timer 5 minute", "cronometru 30 secunde"
        Regex("^(?:pune\\s+(?:un\\s+)?(?:timer|cronometru)|timer|cronometru)\\s+(?:de\\s+)?(\\d+)\\s*(secunde|secunda|sec|s|minute|minut|min|m|ore|ora|h)?(?:\\s+(.+))?$")
            .find(norm)?.let { m ->
                val amount = m.groupValues[1].toIntOrNull() ?: 1
                val unit = m.groupValues[2].lowercase()
                val label = m.groupValues[3].trim()
                val seconds = when {
                    unit.startsWith("h") || unit.startsWith("or") -> amount * 3600
                    unit.startsWith("s") -> amount
                    else -> amount * 60
                }
                return ParsedCommand("SET_TIMER", seconds.toString(), label)
            }

        // 6d. Alarmă: "pune alarmă la 7:30", "trezește-mă la 8"
        Regex("^(?:pune\\s+(?:o\\s+)?alarma|seteaza\\s+(?:o\\s+)?alarma|alarma|trezeste-ma)\\s+la\\s+(\\d{1,2})(?:[:.](\\d{2}))?(?:\\s+(.+))?$")
            .find(norm)?.let { m ->
                val hour = (m.groupValues[1].toIntOrNull() ?: 8).coerceIn(0, 23)
                val minute = (m.groupValues[2].toIntOrNull() ?: 0).coerceIn(0, 59)
                val label = m.groupValues[3].trim()
                return ParsedCommand("SET_ALARM", String.format(java.util.Locale.US, "%02d:%02d", hour, minute), label)
            }

        // 6e. Calendar: "adaugă în calendar ..."
        Regex("^(?:adauga\\s+in\\s+calendar|creeaza\\s+eveniment|eveniment\\s+in\\s+calendar)\\s*[:\\-]?\\s+(.+)$")
            .find(norm)?.let { m ->
                val title = safeSuffixAfter(text, m.range.last, m.groupValues[1].trim())
                if (title.isNotBlank()) return ParsedCommand("ADD_CALENDAR", title)
            }

        // 6f. WhatsApp: "trimite pe whatsapp la 07... salut" / "mesaj pe whatsapp: salut"
        Regex("^(?:trimite\\s+(?:un\\s+)?(?:mesaj\\s+)?pe\\s+whatsapp|mesaj\\s+(?:pe\\s+)?whatsapp|whatsapp)\\s+(?:la\\s+([+0-9][0-9\\s-]{5,})\\s+)?[:\\-]?\\s*(.+)$")
            .find(norm)?.let { m ->
                val phone = m.groupValues[1].trim()
                val msg = m.groupValues[2].trim()
                if (msg.isNotBlank()) return ParsedCommand("OPEN_WHATSAPP", phone, msg)
            }

        // 6g. Email: "trimite email la test@mail.com mesaj"
        Regex("^(?:trimite\\s+(?:un\\s+)?email|compune\\s+email|email)\\s+(?:la|catre)\\s+(\\S+@\\S+)(?:\\s+(.+))?$")
            .find(norm)?.let { m ->
                val to = m.groupValues[1].trim()
                val body = m.groupValues[2].trim()
                return ParsedCommand("COMPOSE_EMAIL", to, body)
            }

        // 6h. Distribuie text
        Regex("^(?:distribuie|share|trimite\\s+mai\\s+departe)\\s*[:\\-]?\\s+(.+)$")
            .find(norm)?.let { m ->
                val content = safeSuffixAfter(text, m.range.last, m.groupValues[1].trim())
                if (content.isNotBlank()) return ParsedCommand("SHARE_TEXT", content)
            }

        // 6i. Căutare pe Google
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
        Regex("^(?:deschide(?:-mi)?|porneste(?:-mi)?|intra\\s+pe|acceseaza)\\s+(?:site-ul\\s+)?((?:https?://)?[a-z0-9\\-]+\\.[a-z]{2,}(?:/\\S*)?)$")
            .find(norm)?.let {
                return ParsedCommand("OPEN_WEBSITE", it.groupValues[1])
            }

        // 12. Deschide / pornește / lansează / intră în / mergi la / accesează / dă drumul la [orice]
        Regex("^(?:deschide(?:-mi)?|porneste(?:-mi)?|lanseaza|intra\\s+pe|intra\\s+in|mergi\\s+la|acceseaza|da\\s+drumul\\s+la)\\s+(?:aplicatia\\s+|jocul\\s+|sectiunea\\s+)?(.+)$")
            .find(norm)?.let { m ->
                val targetNorm = m.groupValues[1].trim()
                if (targetNorm.isNotBlank()) {
                    val target = safeSuffixAfter(text, m.range.last, targetNorm)
                    return ParsedCommand("OPEN_APP", target)
                }
            }

        return null
    }
}
