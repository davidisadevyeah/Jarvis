package com.example.ai

import android.net.Uri
import android.util.Log
import com.example.data.ChatMessageEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

private const val TAG = "FallbackAiClient"

enum class FallbackProvider(
    val id: String,
    val labelRo: String,
    val defaultEndpoint: String,
    val defaultModel: String,
    val requiresKey: Boolean
) {
    AUTO_POLLINATIONS(
        id = "POLLINATIONS",
        labelRo = "Pollinations AI (gratuit, fără cheie)",
        defaultEndpoint = "https://text.pollinations.ai/openai",
        defaultModel = "openai",
        requiresKey = false
    ),
    GROQ(
        id = "GROQ",
        labelRo = "Groq (Llama 3.3 / rapid)",
        defaultEndpoint = "https://api.groq.com/openai/v1/chat/completions",
        defaultModel = "llama-3.3-70b-versatile",
        requiresKey = true
    ),
    OPENROUTER(
        id = "OPENROUTER",
        labelRo = "OpenRouter (modele gratuite & pro)",
        defaultEndpoint = "https://openrouter.ai/api/v1/chat/completions",
        defaultModel = "meta-llama/llama-3.3-70b-instruct:free",
        requiresKey = true
    ),
    CUSTOM(
        id = "CUSTOM",
        labelRo = "Server personalizat / Ollama",
        defaultEndpoint = "",
        defaultModel = "llama3.2",
        requiresKey = false
    );

    companion object {
        fun fromId(id: String): FallbackProvider =
            entries.firstOrNull { it.id == id } ?: AUTO_POLLINATIONS
    }
}

data class FallbackAiConfig(
    val enabled: Boolean = true,
    val provider: FallbackProvider = FallbackProvider.AUTO_POLLINATIONS,
    val customEndpoint: String = "",
    val modelName: String = "",
    val apiKey: String = ""
)

data class FallbackAiResult(
    val text: String,
    val engineLabel: String
)

/**
 * Client AI non-Gemini de rezervă:
 * 1. Provider OpenAI-compatible configurat de utilizator (Groq, OpenRouter, Ollama, Custom)
 * 2. Pollinations.AI (gratuit, non-Gemini, fără cheie API necesară)
 * 3. Wikipedia RO REST API live (pentru întrebări enciclopedice/fapte)
 */
object FallbackAiClient {

    suspend fun generateReply(
        userMessage: String,
        history: List<ChatMessageEntity>,
        systemPrompt: String,
        config: FallbackAiConfig
    ): Result<FallbackAiResult> = withContext(Dispatchers.IO) {
        if (!config.enabled) {
            return@withContext Result.failure(IllegalStateException("Modelul de rezervă este oprit din Setări."))
        }

        // 1. Dacă utilizatorul a configurat Groq / OpenRouter / Custom, încercăm întâi acel provider
        if (config.provider != FallbackProvider.AUTO_POLLINATIONS) {
            val endpoint = config.customEndpoint.trim().ifBlank { config.provider.defaultEndpoint }
            val model = config.modelName.trim().ifBlank { config.provider.defaultModel }
            val canTryCustom = endpoint.startsWith("http") && (!config.provider.requiresKey || config.apiKey.isNotBlank())
            if (canTryCustom) {
                val res = callOpenAiCompatible(
                    endpointUrl = endpoint,
                    model = model,
                    apiKey = config.apiKey.trim(),
                    systemPrompt = systemPrompt,
                    history = history,
                    userMessage = userMessage,
                    engineLabel = "${config.provider.labelRo.substringBefore(" (")} ($model)"
                )
                if (res.isSuccess) return@withContext res
                Log.w(TAG, "Providerul custom a eșuat; trec la Pollinations gratuit", res.exceptionOrNull())
            }
        }

        // 2. Fallback gratuit, non-Gemini, fără cheie API: Pollinations.AI (OpenAI-compatible)
        val pollRes = callOpenAiCompatible(
            endpointUrl = FallbackProvider.AUTO_POLLINATIONS.defaultEndpoint,
            model = "openai",
            apiKey = "",
            systemPrompt = systemPrompt,
            history = history,
            userMessage = userMessage,
            engineLabel = "Fallback AI (Pollinations)"
        )
        if (pollRes.isSuccess) return@withContext pollRes

        // 3. Fallback alternativ GET direct Pollinations (unele rețele filtrează ruta /openai)
        val plainRes = callPollinationsSimpleGet(userMessage, systemPrompt)
        if (plainRes.isSuccess) return@withContext plainRes

        // 4. Fallback factual: Wikipedia RO live
        val wikiRes = queryWikipediaRomanian(userMessage)
        if (wikiRes.isSuccess) return@withContext wikiRes

        Result.failure(
            pollRes.exceptionOrNull()
                ?: Exception("Niciun model de rezervă (non-Gemini) nu a răspuns momentan.")
        )
    }

    private fun callOpenAiCompatible(
        endpointUrl: String,
        model: String,
        apiKey: String,
        systemPrompt: String,
        history: List<ChatMessageEntity>,
        userMessage: String,
        engineLabel: String
    ): Result<FallbackAiResult> = runCatching {
        val url = URL(endpointUrl)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 30_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Accept", "application/json")
            if (apiKey.isNotBlank()) {
                setRequestProperty("Authorization", "Bearer $apiKey")
            }
        }

        try {
            val messages = JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "system")
                    put("content", systemPrompt)
                })
                history.filter { it.role == "user" || it.role == "model" }.takeLast(8).forEach { msg ->
                    put(JSONObject().apply {
                        put("role", if (msg.role == "model") "assistant" else "user")
                        put("content", msg.text)
                    })
                }
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", userMessage)
                })
            }

            val payload = JSONObject().apply {
                put("model", model)
                put("messages", messages)
                put("temperature", 0.7)
            }

            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload.toString())
                writer.flush()
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText() }.orEmpty()
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code de la $engineLabel: ${raw.take(180)}")
            }

            val text = try {
                val json = JSONObject(raw)
                val choices = json.optJSONArray("choices")
                choices?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content")
                    ?.trim()
                    .orEmpty()
            } catch (_: Exception) {
                raw.trim()
            }

            if (text.isBlank()) throw IllegalStateException("Răspuns gol de la $engineLabel.")
            FallbackAiResult(text = text, engineLabel = engineLabel)
        } finally {
            conn.disconnect()
        }
    }

    private fun callPollinationsSimpleGet(userMessage: String, systemPrompt: String): Result<FallbackAiResult> =
        runCatching {
            val encodedPrompt = Uri.encode(userMessage)
            val encodedSys = Uri.encode(systemPrompt.take(500))
            val url = URL("https://text.pollinations.ai/$encodedPrompt?system=$encodedSys&model=openai")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12_000
                readTimeout = 25_000
            }
            try {
                val code = conn.responseCode
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).readText().trim()
                if (code !in 200..299 || body.isBlank()) {
                    throw IllegalStateException("Pollinations GET a returnat HTTP $code.")
                }
                FallbackAiResult(text = body, engineLabel = "Fallback AI (Pollinations)")
            } finally {
                conn.disconnect()
            }
        }

    suspend fun queryWikipediaRomanian(rawQuery: String): Result<FallbackAiResult> = withContext(Dispatchers.IO) {
        runCatching {
            val cleaned = rawQuery
                .replace(Regex("^(?:ce este|cine este|spune-mi despre|cauta pe wikipedia|wikipedia|despre)\\s+", RegexOption.IGNORE_CASE), "")
                .trim()
                .trimEnd('?', '.', '!')
            require(cleaned.length >= 2) { "Întrebare prea scurtă pentru Wikipedia." }

            // 1. Căutăm titlul exact pe Wikipedia RO
            val searchUrl = URL(
                "https://ro.wikipedia.org/w/api.php?action=opensearch&limit=1&format=json&search=${Uri.encode(cleaned)}"
            )
            val searchConn = (searchUrl.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 12_000
                setRequestProperty("User-Agent", "JARVIS-Android/1.5")
            }
            val bestTitle = try {
                val raw = searchConn.inputStream.bufferedReader(Charsets.UTF_8).readText()
                val arr = JSONArray(raw)
                val titles = arr.optJSONArray(1)
                if (titles != null && titles.length() > 0) titles.getString(0) else cleaned
            } finally {
                searchConn.disconnect()
            }

            // 2. Luăm rezumatul articolului
            val slug = Uri.encode(bestTitle.replace(' ', '_'))
            val summaryUrl = URL("https://ro.wikipedia.org/api/rest_v1/page/summary/$slug")
            val sumConn = (summaryUrl.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 12_000
                setRequestProperty("User-Agent", "JARVIS-Android/1.5")
            }
            try {
                if (sumConn.responseCode !in 200..299) {
                    throw IllegalStateException("Nu am găsit articolul „$cleaned” pe Wikipedia RO.")
                }
                val json = JSONObject(sumConn.inputStream.bufferedReader(Charsets.UTF_8).readText())
                val title = json.optString("title", bestTitle)
                val extract = json.optString("extract").trim()
                val pageUrl = json.optJSONObject("content_urls")
                    ?.optJSONObject("desktop")
                    ?.optString("page")
                    .orEmpty()
                if (extract.isBlank()) throw IllegalStateException("Rezumat gol de la Wikipedia RO.")
                val text = buildString {
                    append("$title: $extract")
                    if (pageUrl.startsWith("http")) {
                        append("\n\nSurse web:\n• Wikipedia — $title: $pageUrl")
                    }
                }
                FallbackAiResult(text = text, engineLabel = "Wikipedia RO")
            } finally {
                sumConn.disconnect()
            }
        }
    }
}
