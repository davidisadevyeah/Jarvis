package com.example.ai

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import com.example.data.ChatMessageEntity
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

private const val TAG = "JarvisAiRepository"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

enum class AiConnectionStatus(val labelRo: String) {
    CHECKING("Se verifică…"),
    CONNECTED("Conectat"),
    OFFLINE("Fără internet"),
    ERROR("Eroare conexiune")
}

sealed interface AiStreamEvent {
    data class Partial(val fullTextSoFar: String) : AiStreamEvent
    data class Completed(val cleanText: String, val suggestedCommandJson: String?) : AiStreamEvent
}

class JarvisAiRepository(private val context: Context) {

    fun buildSystemInstructionText(
        holidayGreeting: String,
        liveInternetEnabled: Boolean,
        detailedAnswersEnabled: Boolean
    ): String {
        val internetLine = if (liveInternetEnabled) {
            "Ai acces LIVE la internet prin Google Search pentru informații actuale (știri, vreme, prețuri, scoruri sportive, date recente, fapte noi). Caută activ când întrebarea cere informații actuale sau verificabile."
        } else {
            "Căutarea live pe internet este oprită din Setări; bazează-te pe cunoștințele generale și anunță dacă ai nevoie de date live."
        }
        val detailLine = if (detailedAnswersEnabled) {
            "Oferă răspunsuri directe, complete, utile și fără limitare artificială de lungime atunci când utilizatorul cere explicații sau detalii; rămâi clar și bine structurat."
        } else {
            "Păstrează răspunsurile concise, clare și plăcute la citire cu voce tare."
        }
        val holidayLine = if (holidayGreeting.isNotBlank()) {
            "Context sezonier activ: $holidayGreeting — poți saluta călduros în tonul sărbătorii atunci când este natural."
        } else ""
        return """
            Ești JARVIS, un asistent personal inteligent, prietenos, calm și natural, inspirat din asistentul futurist din Iron Man.
            Reguli obligatorii:
            1. Răspunde EXCLUSIV în limba română naturală, cu diacritice corecte (ă, â, î, ș, ț).
            2. $detailLine
            3. $internetLine
            4. Nu pretinde NICIODATĂ că ai efectuat deja un apel, un SMS, o deschidere de aplicație, o modificare de setări sau un memento! Aplicația Android execută acțiunile doar după confirmarea explicită (și amprenta biometrică, dacă este activă). Spune „Am pregătit comanda, te rog confirmă mai jos.”
            5. Nu modifica contactele și nu îmbina contactele duplicate.
            6. Dacă utilizatorul cere explicit o acțiune pe telefon, adaugă la SFÂRȘITUL răspunsului (pe un rând nou) exact un bloc JSON de forma:
               <<<CMD>>>{"type":"...","target":"...","body":"...","timeMinutes":0}<<<END>>>
               Valori permise pentru "type":
               - "CALL_CONTACT" (target = numele sau numărul contactului)
               - "CALL_PRIVATE" (target = numele sau numărul contactului, body = prefixul GSM opțional ex. #31#)
               - "OPEN_PRANK_PANEL" (target = "")
               - "SEND_SMS" (target = numele sau numărul contactului, body = textul mesajului)
               - "OPEN_APP" (target = numele aplicației, ex: YouTube, WhatsApp, Camera, Hărți, Spotify)
               - "OPEN_SETTINGS" (target = wifi | bluetooth | sound | display | battery | apps | location | network | date | accessibility | notifications | main)
               - "OPEN_WEBSITE" (target = URL complet https://...)
               - "GOOGLE_SEARCH" (target = cuvintele de căutat pe Google în browser)
               - "YOUTUBE_SEARCH" (target = cuvintele de căutat pe YouTube)
               - "OPEN_MAPS" (target = locul sau adresa de navigat)
               - "SET_TIMER" (target = durata în secunde, body = eticheta opțională)
               - "SET_ALARM" (target = ora HH:mm, body = eticheta opțională)
               - "ADD_CALENDAR" (target = titlul evenimentului, timeMinutes = minute de acum înainte)
               - "OPEN_WHATSAPP" (target = număr telefon opțional, body = mesajul)
               - "COMPOSE_EMAIL" (target = adresa email, body = textul mesajului)
               - "SHARE_TEXT" (target = textul de distribuit)
               - "SEARCH_CONTACT" (target = numele căutat)
               - "CREATE_NOTE" (target = titlu scurt, body = conținutul notiței)
               - "CREATE_REMINDER" (target = textul mementoului, timeMinutes = minute de acum înainte, ex: 15, 60, 1440)
               - "GLOBAL_ACTION" (target = BACK | HOME | RECENTS | NOTIFICATIONS | QUICK_SETTINGS | POWER_DIALOG | LOCK_SCREEN | SCREENSHOT)
               - "GESTURE_SWIPE" (target = DOWN | UP | LEFT | RIGHT)
               - "CLICK_TEXT" (target = textul vizibil al butonului de apăsat pe ecran)
               - "TYPE_TEXT" (target = textul de introdus în câmpul activ non-parolă)
               - "READ_SCREEN" (target = "")
               - "PLAY_GAME" (target = numele jocului instalat pe telefon sau "" pentru jocul deja deschis, body = obiectivul opțional)
               - "STOP_GAME_PILOT" (target = "")
               - "OPEN_LIVE_CAMERA" (target = "")
            7. Pentru întrebări generale, știri, vreme, calcule, traduceri, compunerea de mesaje (fără cerere de trimitere imediată) sau explicații despre setările telefonului, răspunde direct fără bloc <<<CMD>>>.
            $holidayLine
        """.trimIndent()
    }

    private fun buildSystemInstruction(
        holidayGreeting: String,
        liveInternetEnabled: Boolean,
        detailedAnswersEnabled: Boolean
    ): Content = content {
        text(buildSystemInstructionText(holidayGreeting, liveInternetEnabled, detailedAnswersEnabled))
    }

    private fun createModel(
        modelName: String,
        level: ThinkingLevel,
        useGoogleSearch: Boolean,
        holidayGreeting: String,
        detailedAnswersEnabled: Boolean
    ): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            tools = if (useGoogleSearch) listOf(Tool.googleSearch()) else emptyList(),
            systemInstruction = buildSystemInstruction(
                holidayGreeting = holidayGreeting,
                liveInternetEnabled = useGoogleSearch,
                detailedAnswersEnabled = detailedAnswersEnabled
            )
        )

    private val primaryModel by lazy {
        createModel(
            modelName = "gemini-4-hydrogen",
            level = ThinkingLevel.LOW,
            useGoogleSearch = false,
            holidayGreeting = "",
            detailedAnswersEnabled = true
        )
    }

    private val fallbackModel by lazy {
        createModel(
            modelName = "gemini-3.5-flash-lite",
            level = ThinkingLevel.MINIMAL,
            useGoogleSearch = false,
            holidayGreeting = "",
            detailedAnswersEnabled = true
        )
    }

    fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel = primaryModel,
        fallback: GenerativeModel = fallbackModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Modelul principal a expirat după ${PRIMARY_TIMEOUT_MS}ms; trec la fallback", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Eroare temporară la modelul principal; trec la fallback", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun testConnection(): Pair<AiConnectionStatus, String> {
        if (!isNetworkAvailable()) {
            return AiConnectionStatus.OFFLINE to "Nu există conexiune la internet pe dispozitiv."
        }
        return try {
            val response = runWithFallback { model ->
                model.generateContent("Răspunde doar cu cuvântul: Activ.")
            }
            if (!response.text.isNullOrBlank()) {
                AiConnectionStatus.CONNECTED to "Conexiunea securizată cu Gemini (Firebase AI Logic + App Check) funcționează."
            } else {
                AiConnectionStatus.ERROR to "Serverul AI a răspuns cu un mesaj gol."
            }
        } catch (e: TimeoutCancellationException) {
            AiConnectionStatus.ERROR to "Timpul de așteptare a expirat. Verifică internetul."
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Eroare test conexiune Gemini", e)
            AiConnectionStatus.ERROR to mapErrorToRomanian(e)
        }
    }

    fun sendMessageStream(
        userMessage: String,
        historyEntities: List<ChatMessageEntity>,
        userName: String,
        liveInternetEnabled: Boolean = true,
        detailedAnswersEnabled: Boolean = true,
        holidayGreeting: String = ""
    ): Flow<AiStreamEvent> = flow {
        if (!isNetworkAvailable()) {
            throw IllegalStateException("Nu există conexiune la internet. Verifică Wi-Fi sau datele mobile.")
        }

        val chatHistory = historyEntities
            .filter { it.role == "user" || it.role == "model" }
            .takeLast(16)
            .map { msg ->
                content(msg.role) { text(msg.text) }
            }

        val promptToSend = if (userName.isNotBlank() && chatHistory.isEmpty()) {
            "(Numele utilizatorului este $userName.) $userMessage"
        } else {
            userMessage
        }

        val dynamicPrimary = createModel(
            modelName = "gemini-4-hydrogen",
            level = ThinkingLevel.LOW,
            useGoogleSearch = liveInternetEnabled,
            holidayGreeting = holidayGreeting,
            detailedAnswersEnabled = detailedAnswersEnabled
        )
        val dynamicFallback = createModel(
            modelName = "gemini-3.5-flash-lite",
            level = ThinkingLevel.MINIMAL,
            useGoogleSearch = liveInternetEnabled,
            holidayGreeting = holidayGreeting,
            detailedAnswersEnabled = detailedAnswersEnabled
        )

        val collectedSources = LinkedHashMap<String, String>()

        val fullOutput = runWithFallback(primary = dynamicPrimary, fallback = dynamicFallback) { model ->
            val chat = model.startChat(history = chatHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(promptToSend).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    val visible = stripCommandMarkerForDisplay(buffer.toString())
                    if (visible.isNotBlank()) {
                        emit(AiStreamEvent.Partial(visible))
                    }
                }
                val meta = chunk.candidates.firstOrNull()?.groundingMetadata
                meta?.groundingChunks?.forEach { gc ->
                    val web = gc.web
                    val uri = web?.uri
                    val title = web?.title
                    if (!uri.isNullOrBlank()) {
                        collectedSources.putIfAbsent(uri, title?.takeIf { it.isNotBlank() } ?: uri)
                    }
                }
            }
            buffer.toString()
        }

        if (fullOutput.isBlank()) {
            throw IllegalStateException("Modelul AI nu a returnat niciun răspuns.")
        }

        val (cleanTextRaw, cmdJson) = extractCommand(fullOutput)
        val baseText = cleanTextRaw.ifBlank { "Am pregătit comanda solicitată." }
        val finalText = if (collectedSources.isNotEmpty() && cmdJson == null) {
            val linksBlock = collectedSources.entries.take(4).joinToString("\n") { (url, title) ->
                "• $title: $url"
            }
            "$baseText\n\nSurse web:\n$linksBlock"
        } else {
            baseText
        }
        emit(
            AiStreamEvent.Completed(
                cleanText = finalText,
                suggestedCommandJson = cmdJson
            )
        )
    }

    private fun stripCommandMarkerForDisplay(raw: String): String {
        val markerIdx = raw.indexOf("<<<CMD>>>")
        return if (markerIdx >= 0) raw.substring(0, markerIdx).trim() else raw.trim()
    }

    fun extractCommand(raw: String): Pair<String, String?> {
        val start = raw.indexOf("<<<CMD>>>")
        if (start < 0) return raw.trim() to null
        val end = raw.indexOf("<<<END>>>", startIndex = start)
        val clean = raw.substring(0, start).trim()
        val json = if (end > start) {
            raw.substring(start + "<<<CMD>>>".length, end).trim()
        } else null
        return clean to json
    }

    companion object {
        fun mapErrorToRomanian(e: Exception): String {
            val msg = e.message.orEmpty().lowercase()
            return when {
                "app check" in msg || "403" in msg ->
                    "Eroare de autentificare App Check (HTTP 403). Asigură-te că aplicația rulează din versiunea configurată cu Firebase AI Logic."
                "429" in msg || "quota" in msg || "rate limit" in msg ->
                    "Limita temporară de cereri Gemini a fost atinsă. Încearcă din nou peste câteva momente."
                "network" in msg || "unable to resolve host" in msg || "offline" in msg ->
                    "Nu s-a putut contacta serverul AI. Verifică conexiunea la internet."
                "timeout" in msg || "deadline" in msg ->
                    "Timpul de răspuns a expirat. Încearcă o întrebare mai scurtă sau reîncearcă."
                else ->
                    "Eroare AI: ${e.localizedMessage ?: "Nu s-a putut obține răspunsul."}"
            }
        }
    }
}
