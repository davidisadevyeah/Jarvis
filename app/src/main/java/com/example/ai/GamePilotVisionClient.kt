package com.example.ai

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

private const val TAG = "GamePilotVisionClient"
private const val VISION_TIMEOUT_MS = 18_000L

sealed class GameAction(val reason: String) {
    class Tap(val x: Float, val y: Float, reason: String) : GameAction(reason)
    class DoubleTap(val x: Float, val y: Float, reason: String) : GameAction(reason)
    class Swipe(
        val x1: Float,
        val y1: Float,
        val x2: Float,
        val y2: Float,
        val durationMs: Long,
        reason: String
    ) : GameAction(reason)
    class Back(reason: String) : GameAction(reason)
    class Wait(val delayMs: Long, reason: String) : GameAction(reason)
    class Done(reason: String) : GameAction(reason)
}

data class GameDecision(
    val action: GameAction,
    val engineLabel: String
)

/**
 * Motor multimodal (cu viziune) pentru Pilotul de Jocuri AI.
 * Analizează captura reală a ecranului și întoarce următoarea atingere/glisare.
 * Încearcă întâi Gemini Vision (Firebase AI Logic), apoi providerul non-Gemini configurat (dacă suportă imagini).
 */
object GamePilotVisionClient {

    suspend fun decideNextMove(
        screenshot: Bitmap,
        gameLabel: String,
        goal: String,
        visibleTextHints: String,
        recentActions: List<String>,
        fallbackConfig: FallbackAiConfig
    ): Result<GameDecision> = withContext(Dispatchers.IO) {
        val prompt = buildVisionPrompt(
            gameLabel = gameLabel,
            goal = goal,
            visibleTextHints = visibleTextHints,
            recentActions = recentActions
        )

        // 1. Încercăm Google Gemini Vision prin Firebase AI Logic
        val geminiRes = callGeminiVision(screenshot, prompt)
        if (geminiRes.isSuccess) return@withContext geminiRes
        Log.w(TAG, "Gemini Vision indisponibil; încerc fallback vision", geminiRes.exceptionOrNull())

        // 2. Fallback non-Gemini OpenAI-compatible cu suport imagine base64
        if (fallbackConfig.enabled) {
            val jpegBase64 = encodeBitmapToBase64Jpeg(screenshot)
            val customRes = callOpenAiVisionFallback(jpegBase64, prompt, fallbackConfig)
            if (customRes.isSuccess) return@withContext customRes
        }

        Result.failure(
            geminiRes.exceptionOrNull()
                ?: IllegalStateException("Niciun model AI cu viziune nu a răspuns pentru analiza jocului.")
        )
    }

    private fun buildVisionPrompt(
        gameLabel: String,
        goal: String,
        visibleTextHints: String,
        recentActions: List<String>
    ): String {
        val recentBlock = if (recentActions.isEmpty()) "Niciuna încă."
        else recentActions.takeLast(6).joinToString(" | ")
        val goalLine = goal.ifBlank { "Joacă inteligent, avansează în nivel și colectează puncte." }
        val textBlock = visibleTextHints.take(500).ifBlank { "(joc grafic / fără text detectabil)" }
        return """
            Ești un pilot AI autonom pentru jocuri pe telefonul Android al utilizatorului.
            Joc țintă: $gameLabel
            Obiectiv: $goalLine
            Text vizibil pe ecran (non-parolă): $textBlock
            Ultimele acțiuni executate: $recentBlock

            Analizează atent captura de ecran și alege O SINGURĂ acțiune optimă imediată.
            Coordonatele sunt normalizate între 0.0 și 1.0:
            - x = 0.0 (stânga ecranului), x = 1.0 (dreapta)
            - y = 0.0 (sus), y = 1.0 (jos)

            Reguli de siguranță OBLIGATORII:
            - NU apăsa niciodată pe butoane de cumpărare cu bani reali (Buy, Pay, €, $, RON, Subscribe, Plătește, Install, Cumpără), pe reclame externe sau pe câmpuri de parolă.
            - Evită zona îngustă din marginea de sus centrală (y < 0.08) unde se află butonul STOP al pilotului.
            - Dacă ecranul e într-o reclamă sau meniu nedorit, încearcă "back" sau butonul X de închidere.
            - Dacă pare că jocul se încarcă, folosește "wait".
            - Dacă ai repetat aceeași acțiune și ecranul nu se schimbă, încearcă alt buton/direcție.

            Răspunde STRICT cu UN SINGUR obiect JSON valid, fără text în afara lui:
            Variante permise:
            {"action":"tap","x":0.50,"y":0.72,"reason":"Apăs butonul Play"}
            {"action":"double_tap","x":0.50,"y":0.50,"reason":"Ating dublu ținta"}
            {"action":"swipe","x1":0.50,"y1":0.75,"x2":0.50,"y2":0.25,"durationMs":260,"reason":"Glisez piesa în sus"}
            {"action":"back","reason":"Inchid meniul/reclama"}
            {"action":"wait","delayMs":1800,"reason":"Aștept animația jocului"}
            {"action":"done","reason":"Runda s-a terminat sau e nevoie de intervenția ta"}
        """.trimIndent()
    }

    private suspend fun callGeminiVision(
        bitmap: Bitmap,
        prompt: String
    ): Result<GameDecision> = runCatching {
        val modelNames = listOf("gemini-4-hydrogen", "gemini-3.5-flash-lite")
        var lastError: Exception? = null
        for (modelName in modelNames) {
            try {
                val model = Firebase.ai.generativeModel(
                    modelName = modelName,
                    generationConfig = generationConfig {
                        temperature = 0.25f
                        thinkingConfig = thinkingConfig {
                            thinkingLevel = if (modelName == "gemini-3.5-flash-lite") {
                                ThinkingLevel.MINIMAL
                            } else {
                                ThinkingLevel.LOW
                            }
                        }
                    }
                )
                val inputContent = content {
                    image(bitmap)
                    text(prompt)
                }
                val response = withTimeout(VISION_TIMEOUT_MS) {
                    model.generateContent(inputContent)
                }
                val raw = response.text.orEmpty().trim()
                val action = parseActionJson(raw)
                    ?: throw IllegalStateException("Răspuns JSON invalid de la $modelName: ${raw.take(120)}")
                return@runCatching GameDecision(action = action, engineLabel = "Gemini Vision")
            } catch (e: Exception) {
                lastError = e
                Log.w(TAG, "Eroare $modelName vision", e)
            }
        }
        throw lastError ?: IllegalStateException("Gemini Vision a eșuat.")
    }

    private fun callOpenAiVisionFallback(
        jpegBase64: String,
        prompt: String,
        config: FallbackAiConfig
    ): Result<GameDecision> = runCatching {
        val endpoint = when (config.provider) {
            FallbackProvider.AUTO_POLLINATIONS -> FallbackProvider.AUTO_POLLINATIONS.defaultEndpoint
            else -> config.customEndpoint.trim().ifBlank { config.provider.defaultEndpoint }
        }
        val model = when (config.provider) {
            FallbackProvider.AUTO_POLLINATIONS -> "openai"
            else -> config.modelName.trim().ifBlank { config.provider.defaultModel }
        }
        val apiKey = if (config.provider == FallbackProvider.AUTO_POLLINATIONS) "" else config.apiKey.trim()
        require(endpoint.startsWith("http")) { "Endpoint vision invalid." }
        if (config.provider.requiresKey && apiKey.isBlank()) {
            throw IllegalStateException("Lipsește cheia API pentru providerul ${config.provider.labelRo}.")
        }

        val url = URL(endpoint)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 25_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Accept", "application/json")
            if (apiKey.isNotBlank()) setRequestProperty("Authorization", "Bearer $apiKey")
        }
        try {
            val contentArray = JSONArray().apply {
                put(JSONObject().apply {
                    put("type", "text")
                    put("text", prompt)
                })
                put(JSONObject().apply {
                    put("type", "image_url")
                    put("image_url", JSONObject().apply {
                        put("url", "data:image/jpeg;base64,$jpegBase64")
                    })
                })
            }
            val payload = JSONObject().apply {
                put("model", model)
                put("temperature", 0.25)
                put("messages", JSONArray().apply {
                    put(JSONObject().apply {
                        put("role", "user")
                        put("content", contentArray)
                    })
                })
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use {
                it.write(payload.toString())
                it.flush()
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText() }.orEmpty()
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code vision fallback: ${raw.take(150)}")
            }
            val text = try {
                JSONObject(raw)
                    .optJSONArray("choices")
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content")
                    ?.trim()
                    .orEmpty()
            } catch (_: Exception) {
                raw.trim()
            }
            val action = parseActionJson(text)
                ?: throw IllegalStateException("Fallback vision nu a returnat JSON valid.")
            val label = when (config.provider) {
                FallbackProvider.AUTO_POLLINATIONS -> "Pollinations Vision"
                else -> "${config.provider.labelRo.substringBefore(" (")} Vision"
            }
            GameDecision(action = action, engineLabel = label)
        } finally {
            conn.disconnect()
        }
    }

    private fun encodeBitmapToBase64Jpeg(bitmap: Bitmap): String {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 72, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    internal fun parseActionJson(raw: String): GameAction? {
        val stripped = raw
            .replace("```json", "")
            .replace("```", "")
            .trim()
        val start = stripped.indexOf('{')
        val end = stripped.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val jsonStr = stripped.substring(start, end + 1)
        return try {
            val obj = JSONObject(jsonStr)
            val action = obj.optString("action").trim().lowercase()
            val reason = obj.optString("reason").trim().ifBlank { "Mișcare AI" }.take(60)
            when (action) {
                "tap", "click" -> {
                    val x = obj.optDouble("x", 0.5).toFloat().coerceIn(0.02f, 0.98f)
                    val y = obj.optDouble("y", 0.5).toFloat().coerceIn(0.09f, 0.98f)
                    GameAction.Tap(x, y, reason)
                }
                "double_tap", "doubletap" -> {
                    val x = obj.optDouble("x", 0.5).toFloat().coerceIn(0.02f, 0.98f)
                    val y = obj.optDouble("y", 0.5).toFloat().coerceIn(0.09f, 0.98f)
                    GameAction.DoubleTap(x, y, reason)
                }
                "swipe", "drag" -> {
                    val x1 = obj.optDouble("x1", 0.5).toFloat().coerceIn(0.03f, 0.97f)
                    val y1 = obj.optDouble("y1", 0.7).toFloat().coerceIn(0.09f, 0.97f)
                    val x2 = obj.optDouble("x2", 0.5).toFloat().coerceIn(0.03f, 0.97f)
                    val y2 = obj.optDouble("y2", 0.3).toFloat().coerceIn(0.09f, 0.97f)
                    val dur = obj.optLong("durationMs", 260L).coerceIn(80L, 900L)
                    GameAction.Swipe(x1, y1, x2, y2, dur, reason)
                }
                "back" -> GameAction.Back(reason)
                "wait", "sleep" -> {
                    val delay = obj.optLong("delayMs", 1500L).coerceIn(600L, 5000L)
                    GameAction.Wait(delay, reason)
                }
                "done", "stop" -> GameAction.Done(reason)
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }
}
