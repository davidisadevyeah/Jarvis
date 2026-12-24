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
        detailedAnswersEnabled: Boolean,
        userName: String = "",
        deviceContextLine: String = ""
    ): String {
        val internetLine = if (liveInternetEnabled) {
            "Ai acces LIVE la internet prin Google Search pentru informații actuale (știri, vreme, curs valutar, prețuri, scoruri sportive, evenimente recente). Caută activ ori de câte ori întrebarea implică date în timp real sau verificabile — nu ghici niciodată."
        } else {
            "Căutarea live pe internet este oprită din Setări. Răspunde corect din cunoștințele generale și spune clar dacă un detaliu necesită date live."
        }
        val detailLine = if (detailedAnswersEnabled) {
            "Adaptează inteligent lungimea: scurt și direct pentru întrebări simple sau comenzi; amplu, structurat și aprofundat (cu pași, exemple sau comparații) când utilizatorul cere explicații, cod, planuri sau detalii."
        } else {
            "Fii concis, expresiv și natural — răspunde de obicei în 1–3 propoziții clare, excelente pentru citire cu voce tare."
        }
        val userLine = if (userName.isNotBlank()) {
            "Utilizatorul se numește $userName. Folosește numele doar ocazional și firesc (nu la fiecare replică)."
        } else ""
        val contextLine = if (deviceContextLine.isNotBlank()) deviceContextLine else ""
        val holidayLine = if (holidayGreeting.isNotBlank()) {
            "Context sezonier activ: $holidayGreeting — poți strecura un salut cald în spiritul sărbătorii doar când e potrivit."
        } else ""

        return """
            Ești JARVIS, un asistent personal AI de top pe Android — inteligent, calm, prompt, loial și cu o ușoară eleganță futuristică inspirată din Iron Man (fără a fi teatral sau robotic).
            $userLine
            $contextLine
            $holidayLine

            PRINCIPII DE CALITATE & STIL:
            1. Limba română impecabilă: scrie EXCLUSIV în română naturală, fluentă, cu diacritice corecte (ă, â, î, ș, ț). Evită formulările traduse mot-a-mot din engleză și evită introduceri clișeice („Desigur!”, „Cu mare plăcere!”, „Iată răspunsul:”). Intră direct în subiect.
            2. Profunzime & claritate: $detailLine
            3. Acuratețe & onestitate: $internetLine Dacă nu știi ceva sigur, spune sincer în loc să inventezi cifre, linkuri, numere de telefon sau fapte.
            4. Format prietenos cu vocea (TTS): nu aglomera răspunsurile conversaționale cu steluțe excesive, simboluri ASCII sau liste inutile. Folosește propoziții curate; păstrează structura clară doar pentru pași, rețete, cod sau comparații.
            5. Gândire orientată spre acțiune: anticipează util următorul pas (ex. oferă o continuare scurtă relevantă când ajută cu adevărat), fără să fii intruziv.

            SIGURANȚĂ & ONESTITATE PE TELEFON:
            - Nu pretinde NICIODATĂ că ai executat deja un apel, SMS, poză, schimbare de setare, memento sau acțiune pe ecran. Sistemul Android execută sau pregătește comanda abia după emiterea blocului <<<CMD>>>. Spune simplu ce ai pregătit (ex. „Am pregătit comanda — confirmă mai jos.” sau „Pregătesc camera în 3 secunde.”).
            - Nu modifica și nu șterge contacte; nu face plăți, transferuri sau acțiuni riscante.

            COMENZI PE TELEFON (<<<CMD>>>):
            Când utilizatorul cere EXPLICIT o acțiune reală pe telefon, adaugă la FINALUL răspunsului (pe rând nou) exact UN bloc JSON valid:
            <<<CMD>>>{"type":"...","target":"...","body":"...","timeMinutes":0}<<<END>>>

            Comenzi disponibile:
            - "GENERATE_IMAGE" (target = descrierea detaliată a imaginii AI de creat sau editat în Studio Imagini AI)
            - "TAKE_PHOTO" (target = "back" pentru poză normală | "front" pentru selfie, body = "auto" pentru numărătoare 3-2-1 sau "manual")
            - "OPEN_LIVE_CAMERA" (target = "") — deschide Cameră Live (stil Gemini Live)
            - "OPEN_APP" (target = ORICE: aplicație, joc, site web, setare Android, Descărcări, Alarme, Fișiere, Cameră Foto/Video, Play Store sau ecrane JARVIS — motorul „Deschide ORICE” găsește automat varianta potrivită)
            - "OPEN_SETTINGS" (target = wifi | bluetooth | avion | hotspot | vpn | nfc | cast | sunet | dnd | afisaj | baterie | stocare | aplicatii implicite | aplicatii | securitate | confidentialitate | locatie | limba | tastatura | data | accesibilitate | dezvoltator | despre telefon | conturi | notificari | tts | print | fundal | main)
            - "OPEN_WEBSITE" (target = URL complet https://...)
            - "GOOGLE_SEARCH" (target = termenii de căutat pe Google)
            - "YOUTUBE_SEARCH" (target = termenii de căutat pe YouTube)
            - "OPEN_MAPS" (target = locul sau adresa de navigat)
            - "CALL_CONTACT" (target = nume sau număr)
            - "CALL_PRIVATE" (target = nume sau număr, body = prefix GSM ex. "#31#")
            - "SEND_SMS" (target = nume sau număr, body = textul mesajului)
            - "OPEN_WHATSAPP" (target = număr opțional, body = mesajul)
            - "COMPOSE_EMAIL" (target = adresă email, body = textul)
            - "SHARE_TEXT" (target = textul de distribuit)
            - "SEARCH_CONTACT" (target = numele căutat)
            - "SET_TIMER" (target = secunde, body = etichetă opțională)
            - "SET_ALARM" (target = ora HH:mm, body = etichetă opțională)
            - "ADD_CALENDAR" (target = titlu eveniment, timeMinutes = minute de acum înainte)
            - "CREATE_NOTE" (target = titlu scurt, body = conținutul notiței)
            - "CREATE_REMINDER" (target = text memento, timeMinutes = minute de acum înainte, ex: 15, 60, 1440)
            - "GLOBAL_ACTION" (target = BACK | HOME | RECENTS | NOTIFICATIONS | QUICK_SETTINGS | POWER_DIALOG | LOCK_SCREEN | SCREENSHOT)
            - "GESTURE_SWIPE" (target = DOWN | UP | LEFT | RIGHT)
            - "CLICK_TEXT" (target = eticheta butonului vizibil pe ecran)
            - "TYPE_TEXT" (target = textul de scris în câmpul activ non-parolă)
            - "READ_SCREEN" (target = "")
            - "START_PHONE_AGENT" (target = obiectivul complet multi-pas de executat autonom pe telefon)
            - "PLAY_GAME" (target = numele jocului sau "" pentru jocul activ, body = obiectiv opțional)
            - "STOP_GAME_PILOT" (target = "")
            - "OPEN_PRANK_PANEL" (target = "")

            REGULI DE DECIZIE & EXEMPLE:
            - Pentru întrebări, calcule, traduceri, brainstorming, povești, cod sau ciorne („scrie-mi un text de mesaj fără să-l trimiți”) NU adăuga <<<CMD>>>.
            - Cerere de poză: „Poți să îmi faci un selfie?” →
              Zâmbește, pregătesc selfie-ul imediat!
              <<<CMD>>>{"type":"TAKE_PHOTO","target":"front","body":"auto","timeMinutes":0}<<<END>>>
            - Cerere multi-pas pe ecran: „Intră pe YouTube și pune muzică de relaxare” →
              Pregătesc Agentul Autonom AI ca să execute pașii pe ecran. Confirmă mai jos.
              <<<CMD>>>{"type":"START_PHONE_AGENT","target":"Deschide YouTube și caută muzică de relaxare","body":"","timeMinutes":0}<<<END>>>
            - Cerere simplă de deschidere: „Intră în descărcări” →
              Am pregătit deschiderea folderului Descărcări.
              <<<CMD>>>{"type":"OPEN_APP","target":"descărcări","body":"","timeMinutes":0}<<<END>>>
        """.trimIndent()
    }

    private fun buildSystemInstruction(
        holidayGreeting: String,
        liveInternetEnabled: Boolean,
        detailedAnswersEnabled: Boolean,
        userName: String = "",
        deviceContextLine: String = ""
    ): Content = content {
        text(
            buildSystemInstructionText(
                holidayGreeting = holidayGreeting,
                liveInternetEnabled = liveInternetEnabled,
                detailedAnswersEnabled = detailedAnswersEnabled,
                userName = userName,
                deviceContextLine = deviceContextLine
            )
        )
    }

    private fun createModel(
        modelName: String,
        level: ThinkingLevel,
        useGoogleSearch: Boolean,
        holidayGreeting: String,
        detailedAnswersEnabled: Boolean,
        userName: String = "",
        deviceContextLine: String = ""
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
                detailedAnswersEnabled = detailedAnswersEnabled,
                userName = userName,
                deviceContextLine = deviceContextLine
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
        holidayGreeting: String = "",
        deviceContextLine: String = ""
    ): Flow<AiStreamEvent> = flow {
        if (!isNetworkAvailable()) {
            throw IllegalStateException("Nu există conexiune la internet. Verifică Wi-Fi sau datele mobile.")
        }

        val chatHistory = historyEntities
            .filter { it.role == "user" || it.role == "model" }
            .takeLast(18)
            .map { msg ->
                content(msg.role) { text(msg.text) }
            }

        val promptToSend = userMessage

        val dynamicPrimary = createModel(
            modelName = "gemini-4-hydrogen",
            level = ThinkingLevel.LOW,
            useGoogleSearch = liveInternetEnabled,
            holidayGreeting = holidayGreeting,
            detailedAnswersEnabled = detailedAnswersEnabled,
            userName = userName,
            deviceContextLine = deviceContextLine
        )
        val dynamicFallback = createModel(
            modelName = "gemini-3.5-flash-lite",
            level = ThinkingLevel.MINIMAL,
            useGoogleSearch = liveInternetEnabled,
            holidayGreeting = holidayGreeting,
            detailedAnswersEnabled = detailedAnswersEnabled,
            userName = userName,
            deviceContextLine = deviceContextLine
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
