package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.util.Log
import android.view.HapticFeedbackConstants
import android.view.Surface
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.RemoveRedEye
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.system.CapturedPhoto
import com.example.system.PhotoCaptureHelper
import com.example.ui.JarvisViewModel
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.JarvisTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private const val TAG = "LiveCameraScreen"

@Composable
fun LiveCameraScreen(
    viewModel: JarvisViewModel,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val colors = JarvisTokens.colors

    val liveState by viewModel.liveCameraState.collectAsStateWithLifecycle()
    val isListening by viewModel.isListening.collectAsStateWithLifecycle()
    val partialSpeech by viewModel.partialSpeechText.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    var lensFacing by remember(liveState.initialLensFront) {
        mutableIntStateOf(
            if (liveState.initialLensFront) CameraSelector.LENS_FACING_FRONT
            else CameraSelector.LENS_FACING_BACK
        )
    }
    var torchOn by remember { mutableStateOf(false) }
    var autoWatch by remember { mutableStateOf(false) }
    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    var imageCaptureRef by remember { mutableStateOf<ImageCapture?>(null) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var isTakingPhoto by remember { mutableStateOf(false) }
    var flashVisible by remember { mutableStateOf(false) }
    var countdownSeconds by remember { mutableIntStateOf(0) }
    var lastCapturedPhoto by remember { mutableStateOf<CapturedPhoto?>(null) }
    var lastCapturedThumb by remember { mutableStateOf<Bitmap?>(null) }
    var photoStatusNote by remember { mutableStateOf<String?>(null) }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        hasCameraPermission = result[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        hasMicPermission = result[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun requestPermissionsSafely(perms: Array<String>) {
        runCatching {
            permissionsLauncher.launch(perms)
        }.onFailure { err ->
            Log.e(TAG, "Eroare la lansarea cererii de permisiuni cameră", err)
            cameraError = "Nu am putut cere permisiunea: ${err.localizedMessage ?: "deschide Setări → Aplicații → JARVIS → Permisiuni."}"
        }
    }

    BackHandler {
        autoWatch = false
        onClose()
    }

    fun captureCurrentFrame(maxSide: Int = 720): Bitmap? = try {
        val raw = previewViewRef?.bitmap ?: return null
        if (raw.isRecycled || raw.width <= 0 || raw.height <= 0) return null
        val largest = maxOf(raw.width, raw.height)
        if (largest > maxSide) {
            val scale = maxSide.toFloat() / largest.toFloat()
            val w = (raw.width * scale).roundToInt().coerceAtLeast(1)
            val h = (raw.height * scale).roundToInt().coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(raw, w, h, true)
            if (scaled === raw) raw.copy(Bitmap.Config.ARGB_8888, false) else scaled
        } else {
            raw.copy(Bitmap.Config.ARGB_8888, false)
        }
    } catch (t: Throwable) {
        Log.w(TAG, "Eroare la captura cadrului din cameră", t)
        null
    }

    // Conectăm rezultatele vocale live la analizorul camerei
    LaunchedEffect(Unit) {
        viewModel.registerLiveCameraFrameProvider { captureCurrentFrame() }
    }
    DisposableEffect(Unit) {
        onDispose {
            viewModel.registerLiveCameraFrameProvider(null)
            runCatching { cameraRef?.cameraControl?.enableTorch(false) }
        }
    }

    // Bind CameraX când permisiunea e acordată sau când schimbăm camera (față/spate)
    DisposableEffect(hasCameraPermission, lensFacing, previewViewRef) {
        val previewView = previewViewRef
        var boundProvider: ProcessCameraProvider? = null
        if (hasCameraPermission && previewView != null) {
            try {
                val future = ProcessCameraProvider.getInstance(context)
                future.addListener({
                    try {
                        val provider = future.get()
                        boundProvider = provider
                        provider.unbindAll()
                        val preferred = CameraSelector.Builder()
                            .requireLensFacing(lensFacing)
                            .build()
                        val selector = when {
                            provider.hasCamera(preferred) -> preferred
                            provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) -> CameraSelector.DEFAULT_BACK_CAMERA
                            provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) -> CameraSelector.DEFAULT_FRONT_CAMERA
                            else -> throw IllegalStateException("Nu a fost detectată nicio cameră disponibilă.")
                        }
                        val preview = Preview.Builder().build().also {
                            it.surfaceProvider = previewView.surfaceProvider
                        }
                        val rotation = view.display?.rotation ?: Surface.ROTATION_0
                        val imageCapture = ImageCapture.Builder()
                            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                            .setTargetRotation(rotation)
                            .build()
                        val cam = provider.bindToLifecycle(lifecycleOwner, selector, preview, imageCapture)
                        cameraRef = cam
                        imageCaptureRef = imageCapture
                        cameraError = null
                        if (lensFacing != CameraSelector.LENS_FACING_BACK) {
                            torchOn = false
                        }
                    } catch (t: Throwable) {
                        Log.e(TAG, "Eroare pornire CameraX", t)
                        cameraError = "Nu am putut porni camera: ${t.localizedMessage ?: "eroare hardware"}"
                    }
                }, ContextCompat.getMainExecutor(context))
            } catch (t: Throwable) {
                Log.e(TAG, "Eroare inițializare ProcessCameraProvider", t)
                cameraError = "Nu am putut inițializa camera: ${t.localizedMessage ?: "eroare sistem"}"
            }
        }
        onDispose {
            imageCaptureRef = null
            runCatching {
                cameraRef?.cameraControl?.enableTorch(false)
                boundProvider?.unbindAll()
            }
        }
    }

    fun triggerTakePhoto() {
        val capture = imageCaptureRef
        if (capture == null || isTakingPhoto) return
        isTakingPhoto = true
        photoStatusNote = null
        view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        scope.launch {
            flashVisible = true
            delay(130L)
            flashVisible = false
        }
        PhotoCaptureHelper.capturePhoto(
            context = context,
            imageCapture = capture,
            isSelfie = lensFacing == CameraSelector.LENS_FACING_FRONT,
            onSaved = { saved ->
                isTakingPhoto = false
                lastCapturedPhoto = saved
                photoStatusNote = if (saved.savedInGallery) {
                    "Poză salvată în Galerie (Pictures/JARVIS)."
                } else {
                    "Poză salvată în memoria aplicației JARVIS."
                }
                viewModel.showStatusMessage(photoStatusNote.orEmpty())
                scope.launch {
                    lastCapturedThumb = withContext(Dispatchers.IO) {
                        PhotoCaptureHelper.decodePreviewBitmap(context, saved.uri, maxSide = 320)
                    }
                }
            },
            onError = { err ->
                isTakingPhoto = false
                cameraError = err
            }
        )
    }

    // Numărătoare inversă automată când camera a fost deschisă vocal cu „fă o poză” / „fă un selfie”
    LaunchedEffect(liveState.autoCapturePhoto, hasCameraPermission, imageCaptureRef) {
        if (liveState.autoCapturePhoto && hasCameraPermission && imageCaptureRef != null) {
            viewModel.consumeAutoCapturePhoto()
            for (sec in 3 downTo 1) {
                countdownSeconds = sec
                delay(900L)
            }
            countdownSeconds = 0
            triggerTakePhoto()
        }
    }

    // Mod Auto-Watch (stil Gemini Live — analizează cadrul la ~5s cât timp e liniște)
    LaunchedEffect(autoWatch, hasCameraPermission) {
        if (!autoWatch || !hasCameraPermission) return@LaunchedEffect
        while (autoWatch) {
            if (!liveState.isAnalyzing && !isSpeaking && !isListening) {
                val frame = captureCurrentFrame()
                if (frame != null) {
                    viewModel.analyzeCameraFrame(
                        frame = frame,
                        userPrompt = "Uită-te la cadrul curent și spune scurt în română ce observi important sau dacă s-a schimbat ceva.",
                        isAutoWatch = true
                    )
                }
            }
            delay(5000L)
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "live_reticle")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
        label = "pulse_alpha"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("live_camera_screen")
    ) {
        if (hasCameraPermission) {
            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        previewViewRef = this
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            // Stare fără permisiune cameră
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.backdropTop),
                contentAlignment = Alignment.Center
            ) {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    strongBorder = true
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Rounded.Videocam,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Mod Cameră Live",
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "JARVIS are nevoie de acces la cameră (și opțional la microfon) pentru a vedea și a-ți răspunde live, ca Gemini Live.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = {
                                requestPermissionsSafely(
                                    arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("grant_camera_live_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.accent)
                        ) {
                            Text("Permite camera și microfonul", color = MaterialTheme.colorScheme.onPrimary)
                        }
                    }
                }
            }
        }

        // Gradient fin sus/jos pentru lizibilitate HUD
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.58f),
                        0.28f to Color.Transparent,
                        0.60f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.85f)
                    )
                )
        )

        // Vizor / colțuri futuriste animate în centru
        if (hasCameraPermission) {
            val activeColor = when {
                liveState.isAnalyzing -> colors.accent
                isListening -> colors.statusError
                isSpeaking -> colors.statusOnline
                else -> colors.accent.copy(alpha = 0.65f)
            }
            Canvas(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(210.dp)
            ) {
                val len = 30.dp.toPx()
                val stroke = 2.8.dp.toPx()
                val alpha = if (liveState.isAnalyzing || isListening || isSpeaking) pulseAlpha else 0.55f
                val c = activeColor.copy(alpha = alpha)
                val w = size.width
                val h = size.height
                // Stânga-sus
                drawLine(c, Offset(0f, 0f), Offset(len, 0f), stroke, StrokeCap.Round)
                drawLine(c, Offset(0f, 0f), Offset(0f, len), stroke, StrokeCap.Round)
                // Dreapta-sus
                drawLine(c, Offset(w, 0f), Offset(w - len, 0f), stroke, StrokeCap.Round)
                drawLine(c, Offset(w, 0f), Offset(w, len), stroke, StrokeCap.Round)
                // Stânga-jos
                drawLine(c, Offset(0f, h), Offset(len, h), stroke, StrokeCap.Round)
                drawLine(c, Offset(0f, h), Offset(0f, h - len), stroke, StrokeCap.Round)
                // Dreapta-jos
                drawLine(c, Offset(w, h), Offset(w - len, h), stroke, StrokeCap.Round)
                drawLine(c, Offset(w, h), Offset(w, h - len), stroke, StrokeCap.Round)
            }
        }

        // Numărătoare inversă 3-2-1 la poză vocală
        if (countdownSeconds > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(124.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.68f))
                    .border(3.dp, colors.accent, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = countdownSeconds.toString(),
                    fontSize = 54.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }

        // Flash alb scurt la declanșare
        AnimatedVisibility(
            visible = flashVisible,
            enter = fadeIn(tween(40)),
            exit = fadeOut(tween(180))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = 0.85f))
            )
        }

        // Conținut HUD cu WindowInsets sigure
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Bara de sus: LIVE + engine + lanteră + schimbă camera + închide
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(
                        label = when {
                            liveState.isAnalyzing -> "ANALIZEZ"
                            isListening -> "ASCULT"
                            isSpeaking -> "VORBESC"
                            autoWatch -> "AUTO LIVE"
                            else -> "LIVE"
                        },
                        dotColor = when {
                            isListening -> colors.statusError
                            isSpeaking -> colors.statusOnline
                            liveState.isAnalyzing -> colors.accent
                            else -> colors.statusOnline
                        },
                        pulsing = liveState.isAnalyzing || isListening || isSpeaking || autoWatch,
                        modifier = Modifier.testTag("live_camera_status_pill")
                    )
                    if (liveState.engineLabel.isNotBlank()) {
                        StatusPill(
                            label = if (liveState.engineLabel.contains("Gemini", true)) "GEMINI" else "FALLBACK",
                            dotColor = colors.accent
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (hasCameraPermission && lensFacing == CameraSelector.LENS_FACING_BACK) {
                        Surface(
                            onClick = {
                                val next = !torchOn
                                torchOn = next
                                runCatching { cameraRef?.cameraControl?.enableTorch(next) }
                            },
                            shape = CircleShape,
                            color = if (torchOn) colors.accent.copy(alpha = 0.35f) else Color.Black.copy(alpha = 0.45f),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (torchOn) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                                    contentDescription = "Lanternă cameră",
                                    tint = if (torchOn) colors.accent else Color.White
                                )
                            }
                        }
                    }
                    if (hasCameraPermission) {
                        Surface(
                            onClick = {
                                lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                                    CameraSelector.LENS_FACING_FRONT
                                } else {
                                    CameraSelector.LENS_FACING_BACK
                                }
                            },
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.45f),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Cameraswitch,
                                    contentDescription = "Schimbă camera",
                                    tint = Color.White
                                )
                            }
                        }
                    }
                    Surface(
                        onClick = {
                            autoWatch = false
                            onClose()
                        },
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.55f),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("close_live_camera_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Închide camera live",
                                tint = Color.White
                            )
                        }
                    }
                }
            }

            // Zona de jos: subtitrări live + sugestii + controale principale
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                cameraError?.let { err ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.statusError.copy(alpha = 0.28f),
                        border = BorderStroke(1.dp, colors.statusError)
                    ) {
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                // Card previzualizare pentru ultima poză făcută (Galerie / Distribuie / Analizează AI)
                val savedPhoto = lastCapturedPhoto
                if (savedPhoto != null) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color.Black.copy(alpha = 0.78f),
                        border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("captured_photo_preview_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                val thumb = lastCapturedThumb
                                if (thumb != null) {
                                    Image(
                                        bitmap = thumb.asImageBitmap(),
                                        contentDescription = "Ultima poză salvată",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(56.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .border(1.dp, colors.accent, RoundedCornerShape(10.dp))
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = photoStatusNote ?: "Fotografie salvată!",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White
                                    )
                                    Text(
                                        text = savedPhoto.displayName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.accent,
                                        maxLines = 1
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        lastCapturedPhoto = null
                                        lastCapturedThumb = null
                                    },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "Ascunde previzualizarea",
                                        tint = Color.White
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        PhotoCaptureHelper.openPhotoInGallery(context, savedPhoto)
                                            .onFailure { cameraError = it.localizedMessage }
                                    },
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.4f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Galerie", style = MaterialTheme.typography.labelSmall, color = Color.White)
                                }
                                OutlinedButton(
                                    onClick = {
                                        PhotoCaptureHelper.sharePhoto(context, savedPhoto)
                                            .onFailure { cameraError = it.localizedMessage }
                                    },
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.4f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Trimite", style = MaterialTheme.typography.labelSmall, color = Color.White)
                                }
                                Button(
                                    onClick = {
                                        scope.launch {
                                            val bmp = withContext(Dispatchers.IO) {
                                                PhotoCaptureHelper.decodePreviewBitmap(context, savedPhoto.uri, maxSide = 960)
                                            }
                                            if (bmp != null) {
                                                viewModel.analyzeCameraFrame(
                                                    frame = bmp,
                                                    userPrompt = "Analizează detaliat această fotografie și spune-mi clar în română ce se vede.",
                                                    isAutoWatch = false
                                                )
                                            }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                ) {
                                    Text("AI", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimary)
                                }
                            }
                        }
                    }
                }

                // Răspuns / transcript live
                val displayText = when {
                    isListening && partialSpeech.isNotBlank() -> "Tu: „$partialSpeech”"
                    liveState.streamingText.isNotBlank() -> liveState.streamingText
                    !liveState.error.isNullOrBlank() -> liveState.error.orEmpty()
                    else -> "Apasă butonul Poză pentru fotografie în Galerie, microfonul sau Ochi pentru analiză live."
                }
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.Black.copy(alpha = 0.62f),
                    border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        if (liveState.lastUserPrompt.isNotBlank() && !isListening) {
                            Text(
                                text = "„${liveState.lastUserPrompt}”",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.accent,
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                        }
                        Text(
                            text = displayText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (!liveState.error.isNullOrBlank() && liveState.streamingText.isBlank()) {
                                colors.statusError
                            } else {
                                Color.White
                            }
                        )
                    }
                }

                // Sugestii rapide live
                val livePrompts = listOf(
                    "Ce vezi acum?",
                    "Citește textul",
                    "Traduce în română",
                    "Explică / rezolvă",
                    "Ce obiect este acesta?"
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    livePrompts.forEach { prompt ->
                        Surface(
                            onClick = {
                                val frame = captureCurrentFrame()
                                if (frame != null) {
                                    viewModel.analyzeCameraFrame(frame, prompt, isAutoWatch = false)
                                }
                            },
                            enabled = hasCameraPermission && !liveState.isAnalyzing,
                            shape = RoundedCornerShape(50),
                            color = Color.Black.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.5f)),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = prompt,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Bara de acțiuni live: Auto-Watch • Microfon mare • Vezi acum • Stop voice
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Toggle Auto-Watch 5s
                    Surface(
                        onClick = { autoWatch = !autoWatch },
                        enabled = hasCameraPermission,
                        shape = RoundedCornerShape(24.dp),
                        color = if (autoWatch) colors.accent.copy(alpha = 0.30f) else Color.Black.copy(alpha = 0.55f),
                        border = BorderStroke(
                            1.dp,
                            if (autoWatch) colors.accent else Color.White.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("live_camera_auto_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = if (autoWatch) colors.accent else Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (autoWatch) "Auto ON" else "Auto",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (autoWatch) colors.accent else Color.White
                            )
                        }
                    }

                    // Buton Foto real (salvează în Galerie Pictures/JARVIS)
                    Surface(
                        onClick = { triggerTakePhoto() },
                        enabled = hasCameraPermission && !isTakingPhoto && imageCaptureRef != null,
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.22f),
                        border = BorderStroke(2.dp, Color.White),
                        modifier = Modifier
                            .size(56.dp)
                            .testTag("live_camera_shutter_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.PhotoCamera,
                                contentDescription = "Fă o poză",
                                tint = Color.White,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }

                    // Buton mare central Microfon Live
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    if (isListening) listOf(colors.statusError, colors.statusWarning)
                                    else listOf(colors.accent, colors.accentSecondary)
                                )
                            )
                            .border(2.dp, Color.White.copy(alpha = 0.6f), CircleShape)
                            .clickable(enabled = hasCameraPermission) {
                                if (isListening) {
                                    viewModel.stopVoiceInput()
                                } else if (hasMicPermission) {
                                    viewModel.startLiveCameraVoiceTurn()
                                } else {
                                    requestPermissionsSafely(arrayOf(Manifest.permission.RECORD_AUDIO))
                                }
                            }
                            .testTag("live_camera_mic_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                            contentDescription = "Vorbește cu camera live",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(32.dp)
                        )
                    }

                    // Buton Ochi („Analizează cadrul acum”)
                    AnimatedVisibility(
                        visible = !isSpeaking,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        Surface(
                            onClick = {
                                val frame = captureCurrentFrame()
                                if (frame != null) {
                                    viewModel.analyzeCameraFrame(
                                        frame = frame,
                                        userPrompt = "Descrie scurt și clar ce vezi acum în fața camerei.",
                                        isAutoWatch = false
                                    )
                                }
                            },
                            enabled = hasCameraPermission && !liveState.isAnalyzing,
                            shape = RoundedCornerShape(24.dp),
                            color = Color.Black.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("live_camera_snap_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Rounded.RemoveRedEye,
                                    contentDescription = "Analizează acum",
                                    tint = colors.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Vezi",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White
                                )
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = isSpeaking,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        IconButton(
                            onClick = { viewModel.stopSpeaking() },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(colors.statusError.copy(alpha = 0.35f))
                        ) {
                            Icon(
                                Icons.Rounded.VolumeOff,
                                contentDescription = "Oprește vocea",
                                tint = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}
