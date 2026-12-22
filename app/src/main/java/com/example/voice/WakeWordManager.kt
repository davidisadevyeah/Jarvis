package com.example.voice

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

data class SherpaModelStatus(
    val hasEncoder: Boolean,
    val hasDecoder: Boolean,
    val hasJoiner: Boolean,
    val hasTokens: Boolean,
    val hasKeywords: Boolean,
    val modelDirectoryPath: String,
    val nativeLibraryLoaded: Boolean
) {
    val allFilesPresent: Boolean
        get() = hasEncoder && hasDecoder && hasJoiner && hasTokens && hasKeywords

    val summaryRo: String
        get() = when {
            allFilesPresent && nativeLibraryLoaded ->
                "Motor local sherpa-onnx pregătit și activ."
            allFilesPresent && !nativeLibraryLoaded ->
                "Modelele sherpa-onnx sunt importate local, însă biblioteca nativă libsherpa-onnx-jni.so nu este inclusă în acest APK. Se folosește detectarea locală alternativă."
            else -> {
                val missing = buildList {
                    if (!hasEncoder) add("encoder.onnx")
                    if (!hasDecoder) add("decoder.onnx")
                    if (!hasJoiner) add("joiner.onnx")
                    if (!hasTokens) add("tokens.txt")
                    if (!hasKeywords) add("keywords.txt")
                }
                "Configurare necesară sherpa-onnx — lipsesc: ${missing.joinToString(", ")}. Activ modul local alternativ pe dispozitiv pentru „Vasea”."
            }
        }
}

/**
 * Bridge global sigur între serviciul de ascultare în fundal și interfața JARVIS.
 * Nu încarcă niciodată fișiere .so / .dex dinamic (conform politicilor Google Play).
 */
object WakeWordBridge {
    private val _isServiceRunning = MutableStateFlow(false)
    val isServiceRunning: StateFlow<Boolean> = _isServiceRunning.asStateFlow()

    private val _wakeEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val wakeEvents: SharedFlow<String> = _wakeEvents.asSharedFlow()

    private val _lastHeardPreview = MutableStateFlow("")
    val lastHeardPreview: StateFlow<String> = _lastHeardPreview.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    fun setServiceRunning(running: Boolean) {
        _isServiceRunning.value = running
    }

    fun emitWakeDetected(phrase: String) {
        _wakeEvents.tryEmit(phrase)
    }

    fun updateHeardPreview(text: String) {
        _lastHeardPreview.value = text
    }

    fun emitError(message: String) {
        _lastError.value = message
    }

    fun clearError() {
        _lastError.value = null
    }

    fun getSherpaDirectory(context: Context): File =
        File(context.filesDir, "sherpa_kws").apply { mkdirs() }

    fun inspectSherpaModels(context: Context): SherpaModelStatus {
        val dir = getSherpaDirectory(context)
        val nativeLoaded = try {
            System.loadLibrary("sherpa-onnx-jni")
            true
        } catch (_: UnsatisfiedLinkError) {
            false
        }
        return SherpaModelStatus(
            hasEncoder = File(dir, "encoder.onnx").exists(),
            hasDecoder = File(dir, "decoder.onnx").exists(),
            hasJoiner = File(dir, "joiner.onnx").exists(),
            hasTokens = File(dir, "tokens.txt").exists(),
            hasKeywords = File(dir, "keywords.txt").exists(),
            modelDirectoryPath = dir.absolutePath,
            nativeLibraryLoaded = nativeLoaded
        )
    }

    /**
     * Importă în siguranță fișiere de date (.onnx / .txt) prin Android SAF (fără permisiuni largi de stocare).
     */
    fun importModelFile(context: Context, uri: Uri, displayFileName: String): Result<String> = runCatching {
        val allowedNames = setOf("encoder.onnx", "decoder.onnx", "joiner.onnx", "tokens.txt", "keywords.txt")
        val lowerName = displayFileName.lowercase()
        val targetName = when {
            lowerName in allowedNames -> lowerName
            lowerName.contains("encoder") && lowerName.endsWith(".onnx") -> "encoder.onnx"
            lowerName.contains("decoder") && lowerName.endsWith(".onnx") -> "decoder.onnx"
            lowerName.contains("joiner") && lowerName.endsWith(".onnx") -> "joiner.onnx"
            lowerName.contains("token") && lowerName.endsWith(".txt") -> "tokens.txt"
            lowerName.contains("keyword") && lowerName.endsWith(".txt") -> "keywords.txt"
            else -> throw IllegalArgumentException(
                "Fișier necunoscut. Accept doar: encoder.onnx, decoder.onnx, joiner.onnx, tokens.txt sau keywords.txt."
            )
        }
        val destFile = File(getSherpaDirectory(context), targetName)
        context.contentResolver.openInputStream(uri)?.use { input ->
            destFile.outputStream().use { output ->
                input.copyTo(output)
            }
        } ?: throw IllegalStateException("Nu s-a putut citi fișierul selectat.")
        targetName
    }

    /**
     * Scrie automat fișierul keywords.txt pentru fraza de activare aleasă (ex. „Vasea”).
     */
    fun saveKeywordsFile(context: Context, phrase: String): File {
        val file = File(getSherpaDirectory(context), "keywords.txt")
        val cleaned = phrase.trim().ifBlank { "Vasea" }
        file.writeText("$cleaned @${cleaned.lowercase()}\n")
        return file
    }

    /**
     * Verifică dacă transcrierea conține cuvântul de activare „Vasea” sau variații fonetice apropiate.
     */
    fun matchesWakePhrase(transcript: String, configuredPhrase: String): Boolean {
        val t = com.example.system.RomanianTextUtils.normalizeForSearch(transcript)
        val target = com.example.system.RomanianTextUtils.normalizeForSearch(configuredPhrase)
        if (target.isBlank()) return false
        if (t.contains(target)) return true
        // Variații fonetice frecvente în română pentru „Vasea”
        if (target == "vasea") {
            return listOf("vasea", "vase", "va sea", "vacea", "basia", "vasia", "hei vasea")
                .any { t.contains(it) }
        }
        return false
    }
}
