package com.example.system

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

    /**
     * Detectare rapidă locală pentru comenzi directe clare în limba română.
     */
    fun parseLocalCommand(rawInput: String): ParsedCommand? {
        val text = rawInput.trim()
        val norm = RomanianTextUtils.normalizeForSearch(text)

        // Apelare: "sună-l pe Ion", "suna pe Maria", "apelează Mama"
        Regex("^(?:suna(?:-l|-o)?\\s+(?:pe\\s+)?|apeleaza(?:-l|-o)?\\s+(?:pe\\s+)?)(.+)$")
            .find(norm)?.let {
                val origTarget = text.substring(text.length - it.groupValues[1].length).trim()
                if (origTarget.isNotBlank()) return ParsedCommand("CALL_CONTACT", origTarget)
            }

        // SMS: "trimite sms lui Ion: ajung imediat"
        Regex("^(?:trimite\\s+(?:un\\s+)?(?:sms|mesaj)\\s+(?:lui|catre|la)\\s+)([^:]+?)(?::\\s*(.+)|\\s+ca\\s+(.+))?$")
            .find(norm)?.let { m ->
                val targetLen = m.groupValues[1].trim()
                val body = (m.groupValues[2].ifBlank { m.groupValues[3] }).trim()
                if (targetLen.isNotBlank()) return ParsedCommand("SEND_SMS", targetLen, body)
            }

        // Căutare contact
        Regex("^(?:cauta\\s+(?:in\\s+contacte\\s+)?|gaseste\\s+contact(?:ul)?\\s+)(.+)$")
            .find(norm)?.let {
                val query = text.substring(text.length - it.groupValues[1].length).trim()
                if (query.isNotBlank()) return ParsedCommand("SEARCH_CONTACT", query)
            }

        // Notiță directă
        Regex("^(?:noteaza|creeaza\\s+o\\s+notita|salveaza\\s+notita)\\s*[:\\-]\\s*(.+)$")
            .find(norm)?.let {
                val content = text.substring(text.length - it.groupValues[1].length).trim()
                if (content.isNotBlank()) return ParsedCommand("CREATE_NOTE", "Notiță rapidă", content)
            }

        // Deschide setări
        if (norm.startsWith("deschide setarile") || norm.startsWith("deschide setari") ||
            norm == "setari wifi" || norm == "deschide wifi" || norm == "deschide bluetooth"
        ) {
            return ParsedCommand("OPEN_SETTINGS", norm)
        }

        // Deschide website
        Regex("^deschide\\s+(?:site-ul\\s+)?((?:https?://)?[a-z0-9\\-]+\\.[a-z]{2,}(?:/\\S*)?)$")
            .find(norm)?.let {
                return ParsedCommand("OPEN_WEBSITE", it.groupValues[1])
            }

        // Deschide aplicație
        Regex("^deschide\\s+(?:aplicatia\\s+)?(.+)$")
            .find(norm)?.let {
                val target = text.substring(text.length - it.groupValues[1].length).trim()
                if (target.isNotBlank() && !target.contains(".")) {
                    return ParsedCommand("OPEN_APP", target)
                }
            }

        return null
    }
}
