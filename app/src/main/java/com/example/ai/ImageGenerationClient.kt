package com.example.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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
import kotlin.random.Random

private const val TAG = "ImageGenerationClient"
private const val POLLINATIONS_TIMEOUT_MS = 38_000L
private const val HORDE_TOTAL_TIMEOUT_MS = 55_000L
private const val HORDE_BASE = "https://aihorde.net/api/v2"
private const val HORDE_ANON_KEY = "0000000000"

enum class ImageEngineOption(val id: String, val label: String, val description: String) {
    FLUX("flux", "Flux", "Pollinations Flux (gratuit)"),
    TURBO("turbo", "Turbo", "Pollinations Turbo (rapid)"),
    AI_HORDE("horde", "SD Horde", "AI Horde Stable Diffusion (gratuit)")
}

enum class ImageAspectOption(
    val id: String,
    val label: String,
    val width: Int,
    val height: Int,
    val hordeWidth: Int,
    val hordeHeight: Int
) {
    SQUARE("1:1", "1:1", 1024, 1024, 512, 512),
    LANDSCAPE("16:9", "16:9", 1024, 576, 512, 320),
    PORTRAIT("9:16", "9:16", 576, 1024, 320, 512)
}

enum class ImageStylePreset(val label: String, val promptSuffix: String) {
    AUTO("Automat", ""),
    PHOTOREAL("Fotorealist", ", ultra detailed photorealistic photography, cinematic lighting, natural textures"),
    CYBERPUNK("Cyberpunk", ", futuristic neon cyberpunk style, moody dramatic rain reflections, vivid glowing accents"),
    ANIME("Anime", ", vibrant high quality anime illustration, clean linework, rich expressive lighting"),
    RENDER_3D("3D Render", ", polished Pixar-grade 3D render, soft global illumination, sharp focus"),
    SKETCH("Schiță", ", expressive fine pencil and ink architectural sketch, artistic shading on textured paper"),
    LOGO("Logo HUD", ", clean minimalist futuristic vector logo emblem, balanced symmetry, crisp edges, dark background")
}

sealed interface ImageGenUiState {
    data object Idle : ImageGenUiState
    data class Loading(val prompt: String) : ImageGenUiState
    data class Success(
        val bitmap: Bitmap,
        val prompt: String,
        val modelLabel: String
    ) : ImageGenUiState
    data class Error(val message: String, val prompt: String) : ImageGenUiState
}

/**
 * Generator de imagini AI 100% NON-Gemini, gratuit, fără cheie API și fără Firebase Blaze:
 * 1. Pollinations.AI — model `flux` (calitate mare, gratuit)
 * 2. Pollinations.AI — model `turbo` (rapid, rezervă automată)
 * 3. AI Horde (Stable Diffusion) — cluster gratuit anonim (rezervă finală automată)
 *
 * Include traducere/optimizare automată a promptului din română în engleză (prin Pollinations text gratuit)
 * și mod „Remix din poză” (analizează fotografia aleasă cu viziune gratuită și generează varianta transformată).
 * Nu folosește niciodată imagini mock/procedurale: dacă toate motoarele eșuează, afișează eroarea reală.
 */
object ImageGenerationClient {

    suspend fun generateOrEdit(
        prompt: String,
        stylePreset: ImageStylePreset = ImageStylePreset.AUTO,
        aspectOption: ImageAspectOption = ImageAspectOption.SQUARE,
        preferredEngine: ImageEngineOption = ImageEngineOption.FLUX,
        sourceBitmap: Bitmap? = null
    ): Result<Pair<Bitmap, String>> = withContext(Dispatchers.IO) {
        val trimmed = prompt.trim()
        if (trimmed.isBlank()) {
            return@withContext Result.failure(
                IllegalArgumentException("Scrie descrierea imaginii pe care vrei să o creezi.")
            )
        }

        // 1. Dacă utilizatorul a selectat o poză pentru remix, o descriem rapid gratuit ca să păstrăm contextul vizual
        val combinedRo = if (sourceBitmap != null) {
            val photoDesc = describeBitmapWithPollinations(sourceBitmap)
            if (!photoDesc.isNullOrBlank()) {
                "Based on this photo ($photoDesc), apply this transformation: $trimmed"
            } else {
                trimmed
            }
        } else {
            trimmed
        }

        // 2. Optimizăm/traducem promptul în engleză pentru calitate mult mai bună pe Flux / Stable Diffusion
        val englishCore = translatePromptToEnglish(combinedRo) ?: combinedRo
        val finalPrompt = (englishCore.trim() + stylePreset.promptSuffix).take(600)

        val order = when (preferredEngine) {
            ImageEngineOption.FLUX -> listOf(ImageEngineOption.FLUX, ImageEngineOption.TURBO, ImageEngineOption.AI_HORDE)
            ImageEngineOption.TURBO -> listOf(ImageEngineOption.TURBO, ImageEngineOption.FLUX, ImageEngineOption.AI_HORDE)
            ImageEngineOption.AI_HORDE -> listOf(ImageEngineOption.AI_HORDE, ImageEngineOption.FLUX, ImageEngineOption.TURBO)
        }

        var lastError: Throwable? = null
        for (engine in order) {
            val attempt = when (engine) {
                ImageEngineOption.FLUX -> runCatching {
                    withTimeout(POLLINATIONS_TIMEOUT_MS) {
                        fetchPollinationsImage(finalPrompt, "flux", aspectOption.width, aspectOption.height)
                    } to "Pollinations Flux (Gratuit)"
                }
                ImageEngineOption.TURBO -> runCatching {
                    withTimeout(POLLINATIONS_TIMEOUT_MS) {
                        fetchPollinationsImage(finalPrompt, "turbo", aspectOption.width, aspectOption.height)
                    } to "Pollinations Turbo (Gratuit)"
                }
                ImageEngineOption.AI_HORDE -> runCatching {
                    withTimeout(HORDE_TOTAL_TIMEOUT_MS) {
                        fetchAiHordeImage(finalPrompt, aspectOption.hordeWidth, aspectOption.hordeHeight)
                    } to "AI Horde • SD (Gratuit)"
                }
            }

            attempt.onSuccess { pair ->
                return@withContext Result.success(pair)
            }.onFailure { err ->
                if (err is CancellationException && err !is kotlinx.coroutines.TimeoutCancellationException) {
                    throw err
                }
                lastError = err
                Log.w(TAG, "Motorul ${engine.label} a eșuat; încerc următorul fallback gratuit", err)
            }
        }

        Result.failure(
            IllegalStateException(
                "Toate motoarele gratuite (Pollinations Flux, Turbo și AI Horde) sunt ocupate momentan. " +
                    "Detaliu: ${lastError?.localizedMessage ?: "fără răspuns"}. Încearcă din nou peste câteva secunde."
            )
        )
    }

    private fun fetchPollinationsImage(
        prompt: String,
        model: String,
        width: Int,
        height: Int
    ): Bitmap {
        val seed = Random.nextInt(1, 9_999_999)
        val encoded = Uri.encode(prompt)
        val urlStr = "https://image.pollinations.ai/prompt/$encoded?model=$model&width=$width&height=$height&nologo=true&enhance=true&seed=$seed"
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = true
            connectTimeout = 15_000
            readTimeout = 35_000
            setRequestProperty("User-Agent", "JARVIS-Android/2.7")
            setRequestProperty("Accept", "image/*")
        }
        try {
            val code = conn.responseCode
            val contentType = conn.contentType.orEmpty().lowercase()
            if (code !in 200..299) {
                throw IllegalStateException("Pollinations $model HTTP $code")
            }
            val bytes = conn.inputStream.use { it.readBytes() }
            if (bytes.size < 2048 || (contentType.isNotBlank() && !contentType.contains("image"))) {
                throw IllegalStateException("Răspuns invalid de la Pollinations $model")
            }
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                ?: throw IllegalStateException("Nu am putut decoda imaginea Pollinations $model")
            if (bmp.width < 64 || bmp.height < 64) {
                throw IllegalStateException("Imagine prea mică returnată de Pollinations $model")
            }
            return bmp
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun fetchAiHordeImage(
        prompt: String,
        width: Int,
        height: Int
    ): Bitmap {
        // 1. Submit async job (anonymous key 0000000000)
        val submitPayload = JSONObject().apply {
            put("prompt", prompt)
            put("params", JSONObject().apply {
                put("width", width)
                put("height", height)
                put("steps", 20)
                put("cfg_scale", 7.0)
                put("sampler_name", "k_euler_a")
                put("n", 1)
            })
            put("nsfw", false)
            put("censor_nsfw", true)
            put("r2", true)
        }
        val submitRaw = httpRequest(
            urlStr = "$HORDE_BASE/generate/async",
            method = "POST",
            body = submitPayload.toString(),
            timeoutMs = 15_000
        )
        val jobId = JSONObject(submitRaw).optString("id")
        if (jobId.isBlank()) {
            throw IllegalStateException("AI Horde nu a returnat ID de job.")
        }

        // 2. Poll until done
        var done = false
        for (attempt in 0 until 24) {
            delay(2_200L)
            val checkRaw = httpRequest(
                urlStr = "$HORDE_BASE/generate/check/$jobId",
                method = "GET",
                body = null,
                timeoutMs = 12_000
            )
            val checkJson = JSONObject(checkRaw)
            if (checkJson.optBoolean("faulted", false)) {
                throw IllegalStateException("AI Horde a raportat o eroare de generare.")
            }
            if (checkJson.optBoolean("done", false)) {
                done = true
                break
            }
        }
        if (!done) {
            throw IllegalStateException("Coada gratuită AI Horde durează prea mult momentan.")
        }

        // 3. Fetch final status & image bytes
        val statusRaw = httpRequest(
            urlStr = "$HORDE_BASE/generate/status/$jobId",
            method = "GET",
            body = null,
            timeoutMs = 15_000
        )
        val generations = JSONObject(statusRaw).optJSONArray("generations")
            ?: throw IllegalStateException("AI Horde nu a returnat imagini.")
        if (generations.length() == 0) {
            throw IllegalStateException("AI Horde a returnat listă goală.")
        }
        val imgField = generations.getJSONObject(0).optString("img")
        if (imgField.isBlank()) {
            throw IllegalStateException("Imagine goală de la AI Horde.")
        }

        val bytes = if (imgField.startsWith("http://") || imgField.startsWith("https://")) {
            val conn = (URL(imgField).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12_000
                readTimeout = 20_000
                setRequestProperty("User-Agent", "JARVIS-Android/2.7")
            }
            try {
                if (conn.responseCode !in 200..299) {
                    throw IllegalStateException("Descărcare imagine AI Horde HTTP ${conn.responseCode}")
                }
                conn.inputStream.use { it.readBytes() }
            } finally {
                conn.disconnect()
            }
        } else {
            Base64.decode(imgField, Base64.DEFAULT)
        }

        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            ?: throw IllegalStateException("Nu am putut decoda imaginea AI Horde.")
    }

    private fun httpRequest(
        urlStr: String,
        method: String,
        body: String?,
        timeoutMs: Int
    ): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            setRequestProperty("Accept", "application/json")
            setRequestProperty("apikey", HORDE_ANON_KEY)
            setRequestProperty("Client-Agent", "JARVIS-Android:2.7:anonymous")
            setRequestProperty("User-Agent", "JARVIS-Android/2.7")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
        }
        try {
            if (body != null) {
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use {
                    it.write(body)
                    it.flush()
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText() }.orEmpty()
            if (code !in 200..299) {
                throw IllegalStateException("AI Horde HTTP $code: ${text.take(120)}")
            }
            return text
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Traduce/rafinează scurt promptul românesc în engleză prin Pollinations text gratuit (fără cheie),
     * astfel încât Flux / Stable Diffusion să ofere rezultate mult mai fidele.
     */
    private fun translatePromptToEnglish(prompt: String): String? = runCatching {
        val conn = (URL("https://text.pollinations.ai/openai").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 6_000
            readTimeout = 8_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Accept", "application/json")
        }
        try {
            val payload = JSONObject().apply {
                put("model", "openai")
                put("temperature", 0.2)
                put("messages", JSONArray().apply {
                    put(JSONObject().apply {
                        put("role", "system")
                        put(
                            "content",
                            "Translate the user's image prompt into concise, vivid English suitable for Flux image generation. Output ONLY the English prompt, nothing else."
                        )
                    })
                    put(JSONObject().apply {
                        put("role", "user")
                        put("content", prompt)
                    })
                })
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use {
                it.write(payload.toString())
                it.flush()
            }
            if (conn.responseCode !in 200..299) return@runCatching null
            val raw = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).readText()
            JSONObject(raw)
                .optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                ?.trim()
                ?.takeIf { it.isNotBlank() && it.length <= 500 }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    /**
     * Descrie scurt fotografia aleasă de utilizator folosind Pollinations Vision gratuit,
     * pentru modul „Remix din poză” (fără Gemini / fără Blaze).
     */
    private fun describeBitmapWithPollinations(bitmap: Bitmap): String? = runCatching {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 70, out)
        val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)

        val conn = (URL("https://text.pollinations.ai/openai").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 8_000
            readTimeout = 14_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Accept", "application/json")
        }
        try {
            val payload = JSONObject().apply {
                put("model", "openai")
                put("temperature", 0.2)
                put("messages", JSONArray().apply {
                    put(JSONObject().apply {
                        put("role", "user")
                        put("content", JSONArray().apply {
                            put(JSONObject().apply {
                                put("type", "text")
                                put("text", "Describe the main subject, pose, clothing, objects, and setting of this photo in 1-2 short English sentences for image remixing.")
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
            if (conn.responseCode !in 200..299) return@runCatching null
            val raw = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).readText()
            JSONObject(raw)
                .optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                ?.trim()
                ?.takeIf { it.isNotBlank() }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()
}
