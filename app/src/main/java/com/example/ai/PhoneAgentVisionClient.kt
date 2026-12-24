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

private const val TAG = "PhoneAgentVision"
private const val AGENT_TIMEOUT_MS = 20_000L

sealed class AgentStepAction(val reason: String) {
    class ClickText(val text: String, reason: String) : AgentStepAction(reason)
    class Tap(val x: Float, val y: Float, reason: String) : AgentStepAction(reason)
    class DoubleTap(val x: Float, val y: Float, reason: String) : AgentStepAction(reason)
    class Swipe(
        val x1: Float,
        val y1: Float,
        val x2: Float,
        val y2: Float,
        val durationMs: Long,
        reason: String
    ) : AgentStepAction(reason)
    class TypeText(val text: String, reason: String) : AgentStepAction(reason)
    class OpenApp(val appName: String, reason: String) : AgentStepAction(reason)
    class GlobalAction(val name: String, reason: String) : AgentStepAction(reason)
    class Speak(val message: String, reason: String) : AgentStepAction(reason)
    class Wait(val delayMs: Long, reason: String) : AgentStepAction(reason)
    class Done(reason: String) : AgentStepAction(reason)
}

data class AgentStepDecision(
    val action: AgentStepAction,
    val engineLabel: String
)

/**
 * Creierul multimodal al Agentului Autonom JARVIS:
 * vede ecranul telefonului + textele vizibile + aplicațiile disponibile
 * și decide următorul pas concret pentru a îndeplini orice obiectiv cerut de utilizator.
 */
object PhoneAgentVisionClient {

    suspend fun decideNextStep(
        screenshot: Bitmap,
        goal: String,
        activePackage: String,
        visibleTextHints: String,
        availableAppNames: List<String>,
        recentSteps: List<String>,
        stepNumber: Int,
        maxSteps: Int,
        fallbackConfig: FallbackAiConfig
    ): Result<AgentStepDecision> = withContext(Dispatchers.IO) {
        val prompt = buildPrompt(
            goal = goal,
            activePackage = activePackage,
            visibleTextHints = visibleTextHints,
            availableAppNames = availableAppNames,
            recentSteps = recentSteps,
            stepNumber = stepNumber,
            maxSteps = maxSteps
        )

        val geminiRes = callGemini(screenshot, prompt)
        if (geminiRes.isSuccess) return@withContext geminiRes
        Log.w(TAG, "Gemini Agent indisponibil; încerc fallback vision", geminiRes.exceptionOrNull())

        if (fallbackConfig.enabled) {
            val base64 = encodeJpeg(screenshot)
            val fbRes = callOpenAiFallback(base64, prompt, fallbackConfig)
            if (fbRes.isSuccess) return@withContext fbRes
        }

        Result.failure(
            geminiRes.exceptionOrNull()
                ?: IllegalStateException("Niciun model AI cu viziune nu a răspuns pentru Agentul Autonom.")
        )
    }

    private fun buildPrompt(
        goal: String,
        activePackage: String,
        visibleTextHints: String,
        availableAppNames: List<String>,
        recentSteps: List<String>,
        stepNumber: Int,
        maxSteps: Int
    ): String {
        val appsPreview = availableAppNames.take(45).joinToString(", ").ifBlank { "(indisponibil)" }
        val stepsBlock = if (recentSteps.isEmpty()) "Niciun pas încă." else recentSteps.takeLast(7).joinToString(" | ")
        val textBlock = visibleTextHints.take(900).ifBlank { "(ecran grafic / fără text accesibil)" }

        return """
            Ești JARVIS, un agent autonom Android care îndeplinește obiective reale pe telefonul utilizatorului.
            Pasul curent: $stepNumber din $maxSteps
            Obiectivul utilizatorului: "$goal"
            Aplicația activă (package): ${activePackage.ifBlank { "necunoscut" }}
            Text vizibil pe ecran (non-parolă): $textBlock
            Aplicații instalate disponibile: $appsPreview
            Pașii anteriori executați: $stepsBlock

            Alege O SINGURĂ acțiune imediată optimă care te apropie direct de obiectiv:
            - Folosește "open_app" pentru aplicații, jocuri, site-uri populare sau secțiuni Setări Android (ex: "Wi-Fi", "Bluetooth", "YouTube", "Descărcări", "Alarme").
            - Preferă "click_text" când eticheta unui buton este vizibilă clar în textul de pe ecran.
            - Altfel folosește "tap" cu coordonate normalizate (0.0–1.0; păstrează y > 0.09 ca să eviți bara STOP de sus).
            - Dacă ultimii 2 pași nu au schimbat ecranul, NU repeta aceeași acțiune: încearcă "swipe" (derulare), alt buton vizibil sau "global":"BACK".
            - Dacă un câmp de căutare este deja selectat, folosește "type" și apoi apasă Enter/Caută.

            Reguli OBLIGATORII de siguranță:
            - NU efectua plăți, transferuri bancare, cumpărături reale, dezinstalări sau resetări de sistem.
            - NU introduce și NU citi parole, coduri PIN sau date de card.
            - Dacă ești blocat real sau obiectivul este îndeplinit, întoarce "done" cu un rezumat clar în română.

            Răspunde STRICT cu UN SINGUR obiect JSON valid, fără text extra:
            Variante permise:
            {"action":"open_app","app":"YouTube","reason":"Deschid YouTube"}
            {"action":"click_text","text":"Căutare","reason":"Apăs pe lupa de căutare"}
            {"action":"tap","x":0.50,"y":0.60,"reason":"Apăs butonul dorit"}
            {"action":"double_tap","x":0.50,"y":0.50,"reason":"Ating dublu elementul"}
            {"action":"swipe","x1":0.50,"y1":0.75,"x2":0.50,"y2":0.25,"durationMs":300,"reason":"Derulez în jos"}
            {"action":"type","text":"muzică relaxare","reason":"Scriu căutarea în câmpul activ"}
            {"action":"global","name":"HOME","reason":"Merg la ecranul principal"} (BACK, HOME, RECENTS, NOTIFICATIONS, QUICK_SETTINGS, SCREENSHOT)
            {"action":"speak","message":"Am găsit rezultatele!","reason":"Anunț utilizatorul"}
            {"action":"wait","delayMs":1600,"reason":"Aștept încărcarea ecranului"}
            {"action":"done","reason":"Am terminat sarcina!"}
        """.trimIndent()
    }

    private suspend fun callGemini(bitmap: Bitmap, prompt: String): Result<AgentStepDecision> = runCatching {
        val modelNames = listOf("gemini-4-hydrogen", "gemini-3.5-flash-lite")
        var lastError: Exception? = null
        for (modelName in modelNames) {
            try {
                val model = Firebase.ai.generativeModel(
                    modelName = modelName,
                    generationConfig = generationConfig {
                        temperature = 0.2f
                        thinkingConfig = thinkingConfig {
                            thinkingLevel = if (modelName == "gemini-3.5-flash-lite") {
                                ThinkingLevel.MINIMAL
                            } else {
                                ThinkingLevel.LOW
                            }
                        }
                    }
                )
                val input = content {
                    image(bitmap)
                    text(prompt)
                }
                val resp = withTimeout(AGENT_TIMEOUT_MS) { model.generateContent(input) }
                val raw = resp.text.orEmpty().trim()
                val action = parseAction(raw)
                    ?: throw IllegalStateException("JSON agent invalid de la $modelName: ${raw.take(120)}")
                return@runCatching AgentStepDecision(action, "Gemini Agent")
            } catch (e: Exception) {
                lastError = e
                Log.w(TAG, "Eroare $modelName agent", e)
            }
        }
        throw lastError ?: IllegalStateException("Gemini Agent a eșuat.")
    }

    private fun callOpenAiFallback(
        jpegBase64: String,
        prompt: String,
        config: FallbackAiConfig
    ): Result<AgentStepDecision> = runCatching {
        val endpoint = when (config.provider) {
            FallbackProvider.AUTO_POLLINATIONS -> FallbackProvider.AUTO_POLLINATIONS.defaultEndpoint
            else -> config.customEndpoint.trim().ifBlank { config.provider.defaultEndpoint }
        }
        val model = when (config.provider) {
            FallbackProvider.AUTO_POLLINATIONS -> "openai"
            else -> config.modelName.trim().ifBlank { config.provider.defaultModel }
        }
        val apiKey = if (config.provider == FallbackProvider.AUTO_POLLINATIONS) "" else config.apiKey.trim()
        require(endpoint.startsWith("http")) { "Endpoint agent invalid." }
        if (config.provider.requiresKey && apiKey.isBlank()) {
            throw IllegalStateException("Lipsește cheia API pentru ${config.provider.labelRo}.")
        }

        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 25_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Accept", "application/json")
            if (apiKey.isNotBlank()) setRequestProperty("Authorization", "Bearer $apiKey")
        }
        try {
            val contentArr = JSONArray().apply {
                put(JSONObject().apply {
                    put("type", "text")
                    put("text", prompt)
                })
                put(JSONObject().apply {
                    put("type", "image_url")
                    put("image_url", JSONObject().apply { put("url", "data:image/jpeg;base64,$jpegBase64") })
                })
            }
            val payload = JSONObject().apply {
                put("model", model)
                put("temperature", 0.2)
                put("messages", JSONArray().apply {
                    put(JSONObject().apply {
                        put("role", "user")
                        put("content", contentArr)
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
            if (code !in 200..299) throw IllegalStateException("HTTP $code agent fallback.")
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
            val action = parseAction(text) ?: throw IllegalStateException("Fallback agent JSON invalid.")
            val label = when (config.provider) {
                FallbackProvider.AUTO_POLLINATIONS -> "Pollinations Agent"
                else -> "${config.provider.labelRo.substringBefore(" (")} Agent"
            }
            AgentStepDecision(action, label)
        } finally {
            conn.disconnect()
        }
    }

    private fun encodeJpeg(bitmap: Bitmap): String {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 72, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    internal fun parseAction(raw: String): AgentStepAction? {
        val cleaned = raw.replace("```json", "").replace("```", "").trim()
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return try {
            val obj = JSONObject(cleaned.substring(start, end + 1))
            val action = obj.optString("action").trim().lowercase()
            val reason = obj.optString("reason").trim().ifBlank { "Pas AI" }.take(80)
            when (action) {
                "click_text" -> {
                    val t = obj.optString("text").trim()
                    if (t.isBlank()) null else AgentStepAction.ClickText(t, reason)
                }
                "tap", "click" -> AgentStepAction.Tap(
                    x = obj.optDouble("x", 0.5).toFloat().coerceIn(0.02f, 0.98f),
                    y = obj.optDouble("y", 0.5).toFloat().coerceIn(0.09f, 0.98f),
                    reason = reason
                )
                "double_tap", "doubletap" -> AgentStepAction.DoubleTap(
                    x = obj.optDouble("x", 0.5).toFloat().coerceIn(0.02f, 0.98f),
                    y = obj.optDouble("y", 0.5).toFloat().coerceIn(0.09f, 0.98f),
                    reason = reason
                )
                "swipe", "drag" -> AgentStepAction.Swipe(
                    x1 = obj.optDouble("x1", 0.5).toFloat().coerceIn(0.03f, 0.97f),
                    y1 = obj.optDouble("y1", 0.72).toFloat().coerceIn(0.09f, 0.97f),
                    x2 = obj.optDouble("x2", 0.5).toFloat().coerceIn(0.03f, 0.97f),
                    y2 = obj.optDouble("y2", 0.28).toFloat().coerceIn(0.09f, 0.97f),
                    durationMs = obj.optLong("durationMs", 280L).coerceIn(80L, 900L),
                    reason = reason
                )
                "type", "input" -> {
                    val t = obj.optString("text")
                    if (t.isBlank()) null else AgentStepAction.TypeText(t, reason)
                }
                "open_app", "launch" -> {
                    val app = obj.optString("app").trim()
                    if (app.isBlank()) null else AgentStepAction.OpenApp(app, reason)
                }
                "global" -> {
                    val name = obj.optString("name").trim().uppercase()
                    if (name.isBlank()) null else AgentStepAction.GlobalAction(name, reason)
                }
                "speak", "say" -> {
                    val msg = obj.optString("message").trim()
                    if (msg.isBlank()) null else AgentStepAction.Speak(msg, reason)
                }
                "wait", "sleep" -> AgentStepAction.Wait(
                    delayMs = obj.optLong("delayMs", 1500L).coerceIn(600L, 5000L),
                    reason = reason
                )
                "done", "stop", "finish" -> AgentStepAction.Done(reason)
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }
}
