package com.example.ai

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

private const val TAG = "LiveCameraVisionClient"
private const val PRIMARY_TIMEOUT_MS = 20_000L
private const val FALLBACK_TIMEOUT_MS = 28_000L

sealed interface LiveVisionEvent {
    data class Partial(val textSoFar: String, val engineLabel: String) : LiveVisionEvent
    data class Completed(val finalText: String, val engineLabel: String) : LiveVisionEvent
}

/**
 * Client multimodal în timp real pentru modul „Cameră Live” (stil Gemini Live).
 * Streaming cu Gemini Vision (gemini-4-hydrogen -> failover gemini-3.5-flash-lite)
 * și rezervă automată non-Gemini OpenAI-compatible vision.
 */
object LiveCameraVisionClient {

    private fun buildLiveSystemPrompt(userName: String): String {
        val who = if (userName.isNotBlank()) "Utilizatorul se numește $userName." else ""
        return """
            Ești JARVIS în modul Cameră Live (ca Gemini Live), văzând prin camera telefonului în timp real.
            $who
            Reguli obligatorii:
            1. Răspunde EXCLUSIV în română naturală, fluentă, cu diacritice corecte (ă, â, î, ș, ț).
            2. Stil vocal firesc: intră direct în subiect în 1–3 propoziții clare și ușor de ascultat (detaliază doar dacă utilizatorul cere expres).
            3. Fii strict fidel cadrului: descrie doar ce vezi cu adevărat și folosește repere spațiale simple (stânga, dreapta, centru, în spate). Dacă imaginea e neclară, întunecată sau tăiată, spune-o direct și recomandă un unghi mai bun ori lanterna.
            4. La texte și traduceri: citește exact textul vizibil înainte să îl traduci sau rezumi. La teme, formule sau reparații: ghidează clar pas cu pas, începând cu primul pas concret.
            5. Nu inventa ingrediente, doze medicale, coduri sau prețuri care nu se văd lizibil. Fără markdown cu steluțe, pentru că răspunsul este rostit cu voce tare.
        """.trimIndent()
    }

    private fun createGeminiVisionModel(
        modelName: String,
        level: ThinkingLevel,
        userName: String
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            temperature = 0.5f
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = content { text(buildLiveSystemPrompt(userName)) }
    )

    private fun isTransient(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val m = e.message.orEmpty().lowercase()
            if ("app check" in m || "403" in m || "401" in m || "400" in m) return false
            return "429" in m || "503" in m || "504" in m || "quota" in m || "unavailable" in m || "overloaded" in m
        }
        return false
    }

    fun analyzeFrameStream(
        frame: Bitmap,
        userPrompt: String,
        recentTurns: List<Pair<String, String>>,
        userName: String,
        fallbackConfig: FallbackAiConfig
    ): Flow<LiveVisionEvent> = flow {
        val question = userPrompt.trim().ifBlank {
            "Descrie scurt și util ce vezi acum în fața camerei."
        }
        val historyText = if (recentTurns.isEmpty()) "" else {
            "\nContext recent conversație live:\n" + recentTurns.takeLast(4).joinToString("\n") { (u, a) ->
                "Utilizator: $u\nJARVIS: $a"
            }
        }
        val fullPrompt = "$question$historyText"

        // 1. Gemini Vision streaming (primary -> transient fallback gemini-3.5-flash-lite)
        val geminiError: Exception? = try {
            val primary = createGeminiVisionModel("gemini-4-hydrogen", ThinkingLevel.LOW, userName)
            val secondary = createGeminiVisionModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, userName)

            val resultText = try {
                withTimeout(PRIMARY_TIMEOUT_MS) {
                    val buf = StringBuilder()
                    primary.generateContentStream(content {
                        image(frame)
                        text(fullPrompt)
                    }).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buf.append(delta)
                            emit(LiveVisionEvent.Partial(buf.toString().trim(), "Gemini Live"))
                        }
                    }
                    buf.toString().trim()
                }
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                Log.w(TAG, "Gemini Live primary timeout; trec la gemini-3.5-flash-lite", e)
                withTimeout(FALLBACK_TIMEOUT_MS) {
                    val buf = StringBuilder()
                    secondary.generateContentStream(content {
                        image(frame)
                        text(fullPrompt)
                    }).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buf.append(delta)
                            emit(LiveVisionEvent.Partial(buf.toString().trim(), "Gemini Lite"))
                        }
                    }
                    buf.toString().trim()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isTransient(e)) throw e
                Log.w(TAG, "Eroare temporară Gemini Live; trec la gemini-3.5-flash-lite", e)
                withTimeout(FALLBACK_TIMEOUT_MS) {
                    val buf = StringBuilder()
                    secondary.generateContentStream(content {
                        image(frame)
                        text(fullPrompt)
                    }).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buf.append(delta)
                            emit(LiveVisionEvent.Partial(buf.toString().trim(), "Gemini Lite"))
                        }
                    }
                    buf.toString().trim()
                }
            }

            if (resultText.isNotBlank()) {
                emit(LiveVisionEvent.Completed(resultText, "Gemini Live"))
                return@flow
            }
            IllegalStateException("Gemini a returnat un răspuns gol.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini Live Vision indisponibil; încerc fallback non-Gemini", e)
            e
        }

        // 2. Fallback non-Gemini OpenAI-compatible vision
        if (fallbackConfig.enabled) {
            val fbRes = callOpenAiVision(frame, buildLiveSystemPrompt(userName), fullPrompt, fallbackConfig)
            val ok = fbRes.getOrNull()
            if (ok != null) {
                emit(LiveVisionEvent.Completed(ok.first, ok.second))
                return@flow
            }
        }

        throw geminiError ?: IllegalStateException("Nu am putut analiza imaginea de la cameră.")
    }.flowOn(Dispatchers.IO)

    private fun callOpenAiVision(
        bitmap: Bitmap,
        systemPrompt: String,
        userPrompt: String,
        config: FallbackAiConfig
    ): Result<Pair<String, String>> = runCatching {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 76, out)
        val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)

        val endpoint = if (config.provider == FallbackProvider.AUTO_POLLINATIONS) {
            FallbackProvider.AUTO_POLLINATIONS.defaultEndpoint
        } else {
            config.customEndpoint.trim().ifBlank { config.provider.defaultEndpoint }
        }
        val model = if (config.provider == FallbackProvider.AUTO_POLLINATIONS) {
            "openai"
        } else {
            config.modelName.trim().ifBlank { config.provider.defaultModel }
        }
        val apiKey = if (config.provider == FallbackProvider.AUTO_POLLINATIONS) "" else config.apiKey.trim()
        require(endpoint.startsWith("http")) { "Endpoint vision invalid." }

        val url = URL(endpoint)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 28_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Accept", "application/json")
            if (apiKey.isNotBlank()) setRequestProperty("Authorization", "Bearer $apiKey")
        }
        try {
            val payload = JSONObject().apply {
                put("model", model)
                put("temperature", 0.5)
                put("messages", JSONArray().apply {
                    put(JSONObject().apply {
                        put("role", "system")
                        put("content", systemPrompt)
                    })
                    put(JSONObject().apply {
                        put("role", "user")
                        put("content", JSONArray().apply {
                            put(JSONObject().apply {
                                put("type", "text")
                                put("text", userPrompt)
                            })
                            put(JSONObject().apply {
                                put("type", "image_url")
                                put("image_url", JSONObject().apply {
                                    put("url", "data:image/jpeg;base64,$b64")
                                })
                            })
                        })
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
                throw IllegalStateException("HTTP $code fallback vision")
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
            if (text.isBlank()) throw IllegalStateException("Răspuns gol fallback vision.")
            val label = if (config.provider == FallbackProvider.AUTO_POLLINATIONS) {
                "Pollinations Vision"
            } else {
                "${config.provider.labelRo.substringBefore(" (")} Vision"
            }
            text to label
        } finally {
            conn.disconnect()
        }
    }
}
