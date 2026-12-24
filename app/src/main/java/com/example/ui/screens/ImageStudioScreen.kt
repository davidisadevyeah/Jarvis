package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.ImageAspectOption
import com.example.ai.ImageEngineOption
import com.example.ai.ImageGenUiState
import com.example.ai.ImageStylePreset
import com.example.system.CapturedPhoto
import com.example.system.PhotoCaptureHelper
import com.example.ui.JarvisViewModel
import com.example.ui.components.GlassCard
import com.example.ui.theme.JarvisTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ImageStudioScreen(
    viewModel: JarvisViewModel,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = JarvisTokens.colors

    val genState by viewModel.imageGenState.collectAsStateWithLifecycle()
    val initialPrompt by viewModel.imageStudioPrompt.collectAsStateWithLifecycle()
    val history by viewModel.imageGenHistory.collectAsStateWithLifecycle()

    var promptText by remember(initialPrompt) { mutableStateOf(initialPrompt) }
    var selectedStyle by remember { mutableStateOf(ImageStylePreset.AUTO) }
    var selectedAspect by remember { mutableStateOf(ImageAspectOption.SQUARE) }
    var selectedEngine by remember { mutableStateOf(ImageEngineOption.FLUX) }
    var referenceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var savedPhotoInfo by remember { mutableStateOf<CapturedPhoto?>(null) }
    var elapsedSec by remember { mutableIntStateOf(0) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val bmp = withContext(Dispatchers.IO) {
                    PhotoCaptureHelper.decodePreviewBitmap(context, uri, maxSide = 1024)
                }
                if (bmp != null) {
                    referenceBitmap = bmp
                } else {
                    viewModel.showStatusMessage("Nu am putut încărca imaginea selectată.")
                }
            }
        }
    }

    LaunchedEffect(genState) {
        if (genState is ImageGenUiState.Loading) {
            savedPhotoInfo = null
            elapsedSec = 0
            while (true) {
                delay(1000L)
                elapsedSec++
            }
        }
    }

    BackHandler { onClose() }

    val shimmerTransition = rememberInfiniteTransition(label = "img_shimmer")
    val shimmerAlpha by shimmerTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.65f,
        animationSpec = infiniteRepeatable(tween(950), RepeatMode.Reverse),
        label = "shimmer_alpha"
    )

    fun startGeneration() {
        viewModel.generateAiImage(
            prompt = promptText,
            stylePreset = selectedStyle,
            aspectOption = selectedAspect,
            preferredEngine = selectedEngine,
            sourceBitmap = referenceBitmap
        )
    }

    val inspirationPrompts = remember {
        listOf(
            "Mașină sport futuristă noaptea în București",
            "Pisică astronaut pe Lună privind Pământul",
            "Costum Iron Man argintiu cu LED-uri cyan",
            "Castel magic plutind printre nori la apus",
            "Peisaj montan din Carpați stil pictură digitală",
            "Logo gaming minimalist cu lup electric"
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(colors.backdropTop, colors.backdropBottom)))
            .testTag("image_studio_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text("Studio Imagini AI", style = MaterialTheme.typography.headlineSmall, color = colors.textPrimary)
                        Text(
                            text = "${selectedEngine.description} • fără Blaze",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.accent
                        )
                    }
                }
                Surface(
                    onClick = onClose,
                    shape = CircleShape,
                    color = colors.glassSurface,
                    border = BorderStroke(1.dp, colors.glassBorder),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("close_image_studio_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Close, contentDescription = "Închide Studio Imagini AI", tint = colors.textPrimary)
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(top = 6.dp, bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Card principal prompt + stil + raport + generare
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth(), strongBorder = true) {
                        OutlinedTextField(
                            value = promptText,
                            onValueChange = { promptText = it },
                            label = {
                                Text(
                                    if (referenceBitmap != null) "Cum vrei să modifici imaginea?"
                                    else "Descrie imaginea dorită"
                                )
                            },
                            placeholder = { Text("ex: un robot simpatic pe plajă la apus") },
                            minLines = 2,
                            maxLines = 4,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { startGeneration() }),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = colors.accent,
                                unfocusedBorderColor = colors.glassBorder,
                                focusedTextColor = colors.textPrimary,
                                unfocusedTextColor = colors.textPrimary,
                                focusedLabelColor = colors.accent,
                                unfocusedLabelColor = colors.textSecondary,
                                cursorColor = colors.accent
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("image_studio_prompt_input")
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        // Imagine sursă (editare opțională prin Photo Picker)
                        val ref = referenceBitmap
                        if (ref != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Image(
                                    bitmap = ref.asImageBitmap(),
                                    contentDescription = "Imagine sursă pentru editare",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(1.dp, colors.accent, RoundedCornerShape(10.dp))
                                )
                                Text(
                                    text = "Mod Remix gratuit — JARVIS descrie poza și o recreează transformată.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.accent,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { referenceBitmap = null },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Elimină imaginea sursă", tint = colors.textPrimary)
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }

                        // Stiluri artistice
                        Text("Stil", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ImageStylePreset.entries.forEach { preset ->
                                val active = selectedStyle == preset
                                Surface(
                                    onClick = { selectedStyle = preset },
                                    shape = RoundedCornerShape(50),
                                    color = if (active) colors.accent.copy(alpha = 0.22f) else colors.glassSurfaceSubtle,
                                    border = BorderStroke(1.dp, if (active) colors.accent else colors.glassBorder),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = preset.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (active) colors.accent else colors.textPrimary
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Raport
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ImageAspectOption.entries.forEach { opt ->
                                val active = selectedAspect == opt
                                Surface(
                                    onClick = { selectedAspect = opt },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (active) colors.accent.copy(alpha = 0.22f) else colors.glassSurfaceSubtle,
                                    border = BorderStroke(1.dp, if (active) colors.accent else colors.glassBorder),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = opt.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (active) colors.accent else colors.textPrimary
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Motor gratuit (non-Gemini, fără Blaze)
                        Text("Motor gratuit (non-Gemini)", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ImageEngineOption.entries.forEach { engine ->
                                val active = selectedEngine == engine
                                Surface(
                                    onClick = { selectedEngine = engine },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (active) colors.accentSecondary.copy(alpha = 0.24f) else colors.glassSurfaceSubtle,
                                    border = BorderStroke(1.dp, if (active) colors.accentSecondary else colors.glassBorder),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("image_engine_${engine.id}")
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = engine.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (active) colors.accentSecondary else colors.textPrimary
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                border = BorderStroke(1.dp, colors.glassBorder),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("image_studio_pick_photo_button")
                            ) {
                                Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Editează poză", color = colors.textPrimary)
                            }
                            Button(
                                onClick = { startGeneration() },
                                enabled = genState !is ImageGenUiState.Loading && promptText.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("image_studio_generate_button")
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (referenceBitmap != null) "Transformă" else "Creează",
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }
                    }
                }

                // Zona rezultat / loading / eroare
                item {
                    when (val state = genState) {
                        is ImageGenUiState.Idle -> {
                            GlassCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 22.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = colors.accent.copy(alpha = 0.7f),
                                        modifier = Modifier.size(44.dp)
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = "Scrie o idee sau alege una din sugestiile de mai jos și apasă „Creează”.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.textSecondary,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                        is ImageGenUiState.Loading -> {
                            GlassCard(modifier = Modifier.fillMaxWidth(), strongBorder = true) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(
                                            when (selectedAspect) {
                                                ImageAspectOption.LANDSCAPE -> 16f / 9f
                                                ImageAspectOption.PORTRAIT -> 9f / 14f
                                                ImageAspectOption.SQUARE -> 1f
                                            }
                                        )
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(colors.accent.copy(alpha = shimmerAlpha * 0.25f))
                                        .border(1.dp, colors.accent.copy(alpha = shimmerAlpha), RoundedCornerShape(16.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.padding(20.dp)
                                    ) {
                                        CircularProgressIndicator(color = colors.accent)
                                        Spacer(modifier = Modifier.height(14.dp))
                                        Text(
                                            text = "Sintetizez imaginea… (${elapsedSec}s)",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = colors.textPrimary
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "De obicei durează 25–60 secunde.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary
                                        )
                                    }
                                }
                            }
                        }
                        is ImageGenUiState.Error -> {
                            GlassCard(modifier = Modifier.fillMaxWidth(), strongBorder = true) {
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.ErrorOutline,
                                        contentDescription = null,
                                        tint = colors.statusError,
                                        modifier = Modifier.size(26.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Nu am putut genera imaginea",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = colors.statusError
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = state.message,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textPrimary
                                        )
                                    }
                                }
                            }
                        }
                        is ImageGenUiState.Success -> {
                            GlassCard(modifier = Modifier.fillMaxWidth(), strongBorder = true) {
                                Image(
                                    bitmap = state.bitmap.asImageBitmap(),
                                    contentDescription = state.prompt,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .testTag("generated_image_view")
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "${state.modelLabel} • „${state.prompt}”",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.accent
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            scope.launch {
                                                val res = withContext(Dispatchers.IO) {
                                                    PhotoCaptureHelper.saveBitmapToGallery(context, state.bitmap, "JARVIS_AI")
                                                }
                                                res.onSuccess { saved ->
                                                    savedPhotoInfo = saved
                                                    viewModel.showStatusMessage(
                                                        if (saved.savedInGallery) "Salvată în Galerie (Pictures/JARVIS)!"
                                                        else "Salvată în memoria aplicației."
                                                    )
                                                }.onFailure { err ->
                                                    viewModel.showStatusMessage(err.localizedMessage ?: "Eroare salvare.")
                                                }
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("save_generated_image_button")
                                    ) {
                                        Icon(Icons.Rounded.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Salvează", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimary)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            referenceBitmap = state.bitmap
                                            viewModel.showStatusMessage("Imagine încărcată pentru editare. Scrie modificarea dorită.")
                                        },
                                        border = BorderStroke(1.dp, colors.glassBorder),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.textPrimary)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Editează", style = MaterialTheme.typography.labelSmall, color = colors.textPrimary)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            scope.launch {
                                                val saved = savedPhotoInfo ?: withContext(Dispatchers.IO) {
                                                    PhotoCaptureHelper.saveBitmapToGallery(context, state.bitmap, "JARVIS_AI").getOrNull()
                                                }
                                                if (saved != null) {
                                                    savedPhotoInfo = saved
                                                    PhotoCaptureHelper.sharePhoto(context, saved)
                                                        .onFailure { viewModel.showStatusMessage(it.localizedMessage ?: "Eroare distribuire.") }
                                                }
                                            }
                                        },
                                        border = BorderStroke(1.dp, colors.glassBorder),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.textPrimary)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Trimite", style = MaterialTheme.typography.labelSmall, color = colors.textPrimary)
                                    }
                                }
                                savedPhotoInfo?.let { info ->
                                    Spacer(modifier = Modifier.height(6.dp))
                                    OutlinedButton(
                                        onClick = {
                                            PhotoCaptureHelper.openPhotoInGallery(context, info)
                                                .onFailure { viewModel.showStatusMessage(it.localizedMessage ?: "Nu pot deschide Galeria.") }
                                        },
                                        border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.5f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.accent)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Deschide în Galerie", color = colors.accent)
                                    }
                                }
                            }
                        }
                    }
                }

                // Istoric sesiune
                if (history.size > 1) {
                    item {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text("Generate recent", style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                history.forEach { entry ->
                                    Image(
                                        bitmap = entry.bitmap.asImageBitmap(),
                                        contentDescription = entry.prompt,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(72.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .border(1.dp, colors.glassBorder, RoundedCornerShape(12.dp))
                                            .clickable {
                                                savedPhotoInfo = null
                                                viewModel.selectHistoryImage(entry)
                                                promptText = entry.prompt
                                            }
                                    )
                                }
                            }
                        }
                    }
                }

                // Sugestii de inspirație
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text("Idei rapide", style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                        Spacer(modifier = Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            inspirationPrompts.forEach { idea ->
                                Surface(
                                    onClick = { promptText = idea },
                                    shape = RoundedCornerShape(14.dp),
                                    color = colors.glassSurfaceSubtle,
                                    border = BorderStroke(1.dp, colors.glassBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        Text(idea, style = MaterialTheme.typography.bodySmall, color = colors.textPrimary)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
