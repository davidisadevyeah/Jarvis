package com.example.system

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaActionSound
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.core.content.ContextCompat
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private const val TAG = "PhotoCaptureHelper"

data class CapturedPhoto(
    val uri: Uri,
    val displayName: String,
    val savedInGallery: Boolean
)

/**
 * Helper pentru fotografii reale salvate prin CameraX + MediaStore (fără permisiuni de stocare pe Android 10+).
 */
object PhotoCaptureHelper {

    fun capturePhoto(
        context: Context,
        imageCapture: ImageCapture,
        isSelfie: Boolean = false,
        onSaved: (CapturedPhoto) -> Unit,
        onError: (String) -> Unit
    ) {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val prefix = if (isSelfie) "JARVIS_SELFIE" else "JARVIS_FOTO"
        val fileName = "${prefix}_$timestamp.jpg"

        val metadata = ImageCapture.Metadata().apply {
            isReversedHorizontal = isSelfie
        }

        val outputOptions: ImageCapture.OutputFileOptions
        val savedInGallery: Boolean

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/JARVIS")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            outputOptions = ImageCapture.OutputFileOptions.Builder(
                context.contentResolver,
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                values
            ).setMetadata(metadata).build()
            savedInGallery = true
        } else {
            val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.filesDir
            val folder = File(baseDir, "JARVIS").apply { mkdirs() }
            val file = File(folder, fileName)
            outputOptions = ImageCapture.OutputFileOptions.Builder(file)
                .setMetadata(metadata)
                .build()
            savedInGallery = false
        }

        imageCapture.takePicture(
            outputOptions,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    val savedUri = outputFileResults.savedUri
                    if (savedUri == null) {
                        onError("Nu am putut obține adresa pozei salvate.")
                        return
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && savedInGallery) {
                        runCatching {
                            val ready = ContentValues().apply {
                                put(MediaStore.Images.Media.IS_PENDING, 0)
                            }
                            context.contentResolver.update(savedUri, ready, null, null)
                        }
                    }
                    playShutterSoundSafely()
                    onSaved(
                        CapturedPhoto(
                            uri = savedUri,
                            displayName = fileName,
                            savedInGallery = savedInGallery
                        )
                    )
                }

                override fun onError(exception: ImageCaptureException) {
                    Log.e(TAG, "Eroare la salvarea fotografiei", exception)
                    onError(exception.localizedMessage ?: "Nu am putut salva fotografia.")
                }
            }
        )
    }

    private fun playShutterSoundSafely() {
        runCatching {
            val sound = MediaActionSound()
            sound.play(MediaActionSound.SHUTTER_CLICK)
        }
    }

    fun saveBitmapToGallery(
        context: Context,
        bitmap: Bitmap,
        prefix: String = "JARVIS_AI"
    ): Result<CapturedPhoto> = runCatching {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "${prefix}_$timestamp.jpg"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/JARVIS")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Nu am putut crea fișierul în Galerie.")
            try {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 92, stream)) {
                        throw IllegalStateException("Nu am putut compresa imaginea.")
                    }
                } ?: throw IllegalStateException("Nu am putut deschide fișierul pentru salvare.")
                val ready = ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }
                context.contentResolver.update(uri, ready, null, null)
                CapturedPhoto(uri = uri, displayName = fileName, savedInGallery = true)
            } catch (t: Throwable) {
                runCatching { context.contentResolver.delete(uri, null, null) }
                throw t
            }
        } else {
            val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.filesDir
            val folder = File(baseDir, "JARVIS").apply { mkdirs() }
            val file = File(folder, fileName)
            file.outputStream().use { stream ->
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 92, stream)) {
                    throw IllegalStateException("Nu am putut compresa imaginea.")
                }
            }
            CapturedPhoto(uri = Uri.fromFile(file), displayName = fileName, savedInGallery = false)
        }
    }

    fun openPhotoInGallery(context: Context, photo: CapturedPhoto): Result<Unit> = runCatching {
        require(photo.savedInGallery || photo.uri.scheme == "content") {
            "Poza este salvată privat în aplicație pe această versiune Android."
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(photo.uri, "image/jpeg")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun sharePhoto(context: Context, photo: CapturedPhoto): Result<Unit> = runCatching {
        require(photo.savedInGallery || photo.uri.scheme == "content") {
            "Distribuirea directă este disponibilă pe Android 10+ (poza a rămas salvată în aplicație)."
        }
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, photo.uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(sendIntent, "Distribuie fotografia").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    fun decodePreviewBitmap(context: Context, uri: Uri, maxSide: Int = 960): Bitmap? = try {
        val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream)
        } ?: return null

        val orientation = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                } else {
                    ExifInterface.ORIENTATION_NORMAL
                }
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

        val rotated = rotateBitmap(raw, orientation)
        val largest = maxOf(rotated.width, rotated.height)
        if (largest > maxSide) {
            val scale = maxSide.toFloat() / largest.toFloat()
            val w = (rotated.width * scale).roundToInt().coerceAtLeast(1)
            val h = (rotated.height * scale).roundToInt().coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(rotated, w, h, true)
            if (scaled !== rotated) rotated.recycle()
            scaled
        } else {
            rotated
        }
    } catch (t: Throwable) {
        Log.w(TAG, "Eroare la citirea pozei capturate", t)
        null
    }

    private fun rotateBitmap(source: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            else -> return source
        }
        return runCatching {
            val out = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
            if (out !== source) source.recycle()
            out
        }.getOrDefault(source)
    }
}
