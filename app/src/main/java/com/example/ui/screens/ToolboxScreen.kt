package com.example.ui.screens

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SentimentVerySatisfied
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VolumeDown
import androidx.compose.material.icons.rounded.VolumeMute
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.system.PhoneActions
import com.example.system.ToolboxHelpers
import com.example.system.UniversalOpener
import com.example.system.VolumeAction
import com.example.ui.JarvisViewModel
import com.example.ui.components.GlassCard
import com.example.ui.theme.JarvisTokens
import com.example.ui.theme.SeasonalHolidayManager

enum class ToolboxTab(val label: String) {
    ACTIONS("Acțiuni"),
    SENSORS("Senzori"),
    TIMERS("Timere"),
    UTILS("Unelte")
}

@Composable
fun ToolboxScreen(
    viewModel: JarvisViewModel,
    initialTab: ToolboxTab = ToolboxTab.ACTIONS,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = JarvisTokens.colors
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    var currentTab by remember(initialTab) { mutableStateOf(initialTab) }
    var torchModeLabel by remember { mutableStateOf("Oprită") }
    var deviceReport by remember { mutableStateOf("") }
    var openAnythingQuery by remember { mutableStateOf("") }
    var openAnythingStatus by remember { mutableStateOf("") }

    DisposableEffect(Unit) {
        onDispose {
            if (torchModeLabel == "SOS" || torchModeLabel == "Stroboscop") {
                ToolboxHelpers.stopTorchEffect(context)
            }
        }
    }

    BackHandler { onClose() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(colors.backdropTop, colors.backdropBottom)))
            .testTag("toolbox_screen")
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
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = colors.accent, modifier = Modifier.size(28.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text("Centru de Comandă", style = MaterialTheme.typography.headlineSmall, color = colors.textPrimary)
                        Text("Rutine • Lanternă SOS • Busolă • Pomodoro • Unelte", style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
                    }
                }
                Surface(
                    onClick = onClose,
                    shape = CircleShape,
                    color = colors.glassSurface,
                    border = BorderStroke(1.dp, colors.glassBorder),
                    modifier = Modifier.size(48.dp).testTag("close_toolbox_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Close, contentDescription = "Închide Centrul de Comandă", tint = colors.textPrimary)
                    }
                }
            }

            // Tab chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ToolboxTab.entries.forEach { tab ->
                    val selected = currentTab == tab
                    Surface(
                        onClick = { currentTab = tab },
                        shape = RoundedCornerShape(50),
                        color = if (selected) colors.accent.copy(alpha = 0.22f) else colors.glassSurfaceSubtle,
                        border = BorderStroke(1.dp, if (selected) colors.accent else colors.glassBorder),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("toolbox_tab_${tab.name.lowercase()}")
                    ) {
                        Box(modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) colors.accent else colors.textPrimary
                            )
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(top = 10.dp, bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when (currentTab) {
                    ToolboxTab.ACTIONS -> {
                        item {
                            val quickOpenItems = remember {
                                listOf(
                                    "Poză", "Selfie", "Descărcări", "Alarme", "Fișiere", "Mod Avion",
                                    "Stocare", "Bluetooth", "Despre Telefon", "Camera Foto"
                                )
                            }
                            GlassCard(modifier = Modifier.fillMaxWidth(), strongBorder = true) {
                                Text("Deschide ORICE", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    "Aplicații, jocuri (cu potrivire inteligentă), 30+ setări Android, descărcări, alarme, fișiere, site-uri sau căutare Google / Play Store.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = openAnythingQuery,
                                    onValueChange = { openAnythingQuery = it },
                                    singleLine = true,
                                    label = { Text("Ce vrei să deschizi?") },
                                    placeholder = { Text("ex: tiktok, mod avion, alarme, emag.ro") },
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                    keyboardActions = KeyboardActions(
                                        onGo = {
                                            viewModel.openAnythingDirect(openAnythingQuery)
                                                .onSuccess { openAnythingStatus = it }
                                                .onFailure { openAnythingStatus = it.localizedMessage ?: "Nu am putut deschide." }
                                        }
                                    ),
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
                                        .testTag("open_anything_input")
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(
                                        onClick = {
                                            viewModel.openAnythingDirect(openAnythingQuery)
                                                .onSuccess { openAnythingStatus = it }
                                                .onFailure { openAnythingStatus = it.localizedMessage ?: "Nu am putut deschide." }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("open_anything_button"),
                                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent)
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Deschide", color = MaterialTheme.colorScheme.onPrimary)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            UniversalOpener.openPlayStoreSearch(context, openAnythingQuery)
                                                .onSuccess {
                                                    openAnythingStatus = if (openAnythingQuery.isBlank()) {
                                                        "Am deschis Google Play Store."
                                                    } else {
                                                        "Am căutat „${openAnythingQuery.trim()}” în Play Store."
                                                    }
                                                }
                                                .onFailure {
                                                    openAnythingStatus = it.localizedMessage ?: "Nu am putut deschide Play Store."
                                                }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("open_anything_playstore_button"),
                                        border = BorderStroke(1.dp, colors.glassBorder)
                                    ) {
                                        Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.textPrimary)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Play Store", color = colors.textPrimary)
                                    }
                                }
                                if (openAnythingStatus.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = openAnythingStatus,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.accent
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    quickOpenItems.forEach { label ->
                                        Surface(
                                            onClick = {
                                                openAnythingQuery = label
                                                viewModel.openAnythingDirect(label)
                                                    .onSuccess { openAnythingStatus = it }
                                                    .onFailure { openAnythingStatus = it.localizedMessage ?: "Nu am putut deschide." }
                                            },
                                            shape = RoundedCornerShape(50),
                                            color = colors.glassSurfaceSubtle,
                                            border = BorderStroke(1.dp, colors.glassBorder),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("quick_open_${label.lowercase().replace(" ", "_")}")
                                        ) {
                                            Box(
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(label, style = MaterialTheme.typography.labelMedium, color = colors.textPrimary)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            GlassCard(modifier = Modifier.fillMaxWidth(), strongBorder = true) {
                                Text("Lanternă & Semnalizare", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                Spacer(modifier = Modifier.height(6.dp))
                                Text("Stare curentă: $torchModeLabel", style = MaterialTheme.typography.labelSmall, color = colors.accent)
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(
                                        onClick = {
                                            ToolboxHelpers.stopTorchEffect(context)
                                            PhoneActions.setFlashlight(context, true)
                                                .onSuccess { torchModeLabel = "Aprinsă" }
                                                .onFailure { viewModel.showStatusMessage(it.localizedMessage ?: "Eroare lanternă.") }
                                        },
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent)
                                    ) {
                                        Icon(Icons.Rounded.FlashlightOn, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("ON", color = MaterialTheme.colorScheme.onPrimary)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            ToolboxHelpers.stopTorchEffect(context)
                                            torchModeLabel = "Oprită"
                                        },
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                        border = BorderStroke(1.dp, colors.glassBorder)
                                    ) {
                                        Icon(Icons.Rounded.FlashlightOff, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.textPrimary)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("OFF", color = colors.textPrimary)
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    OutlinedButton(
                                        onClick = {
                                            ToolboxHelpers.startTorchMorse(context, scope, "SOS") { active ->
                                                torchModeLabel = if (active) "SOS" else "Oprită"
                                            }
                                        },
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                        border = BorderStroke(1.dp, colors.statusError.copy(alpha = 0.7f))
                                    ) { Text("Blitz SOS", color = colors.statusError) }
                                    OutlinedButton(
                                        onClick = {
                                            ToolboxHelpers.startTorchStrobe(context, scope, 180L) { active ->
                                                torchModeLabel = if (active) "Stroboscop" else "Oprită"
                                            }
                                        },
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                        border = BorderStroke(1.dp, colors.statusWarning.copy(alpha = 0.7f))
                                    ) { Text("Stroboscop", color = colors.statusWarning) }
                                }
                            }
                        }

                        item {
                            GlassCard(modifier = Modifier.fillMaxWidth()) {
                                Text("Control Volum & Media", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    OutlinedButton(
                                        onClick = { PhoneActions.adjustVolume(context, VolumeAction.DOWN) },
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                        border = BorderStroke(1.dp, colors.glassBorder)
                                    ) { Icon(Icons.Rounded.VolumeDown, contentDescription = "Volum mai încet", tint = colors.textPrimary) }
                                    OutlinedButton(
                                        onClick = { PhoneActions.adjustVolume(context, VolumeAction.MUTE) },
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                        border = BorderStroke(1.dp, colors.glassBorder)
                                    ) { Icon(Icons.Rounded.VolumeMute, contentDescription = "Mut", tint = colors.statusError) }
                                    OutlinedButton(
                                        onClick = { PhoneActions.adjustVolume(context, VolumeAction.UP) },
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                        border = BorderStroke(1.dp, colors.glassBorder)
                                    ) { Icon(Icons.Rounded.VolumeUp, contentDescription = "Volum mai tare", tint = colors.accent) }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    OutlinedButton(
                                        onClick = { PhoneActions.dispatchMediaControl(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS, "Anterior") },
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                        border = BorderStroke(1.dp, colors.glassBorder)
                                    ) { Icon(Icons.Rounded.SkipPrevious, contentDescription = "Melodia anterioară", tint = colors.textPrimary) }
                                    OutlinedButton(
                                        onClick = { PhoneActions.dispatchMediaControl(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, "Play/Pauză") },
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                        border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.7f))
                                    ) { Icon(Icons.Rounded.Pause, contentDescription = "Play / Pauză", tint = colors.accent) }
                                    OutlinedButton(
                                        onClick = { PhoneActions.dispatchMediaControl(context, KeyEvent.KEYCODE_MEDIA_NEXT, "Următor") },
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                        border = BorderStroke(1.dp, colors.glassBorder)
                                    ) { Icon(Icons.Rounded.SkipNext, contentDescription = "Melodia următoare", tint = colors.textPrimary) }
                                }
                            }
                        }

                        item {
                            GlassCard(modifier = Modifier.fillMaxWidth()) {
                                Text("Rutine Rapide & Diagnostic", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(
                                        onClick = {
                                            val holiday = SeasonalHolidayManager.resolve(settings.holidayMode).greetingRo
                                            val briefing = ToolboxHelpers.buildMorningBriefing(context, settings.userName, holiday)
                                            deviceReport = briefing
                                            viewModel.speakPrankLine(briefing, useSelectedPreset = false)
                                        },
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent)
                                    ) {
                                        Icon(Icons.Rounded.WbSunny, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Briefing", color = MaterialTheme.colorScheme.onPrimary)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            deviceReport = ToolboxHelpers.buildExtendedDeviceReport(context)
                                        },
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                        border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.7f))
                                    ) {
                                        Icon(Icons.Rounded.Memory, contentDescription = null, tint = colors.accent, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Diagnostic", color = colors.accent)
                                    }
                                }
                                if (deviceReport.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(deviceReport, style = MaterialTheme.typography.bodySmall, color = colors.textPrimary)
                                }
                            }
                        }

                        item {
                            GlassCard(modifier = Modifier.fillMaxWidth()) {
                                Text("Module Speciale JARVIS", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                Spacer(modifier = Modifier.height(8.dp))
                                Button(
                                    onClick = { onClose(); viewModel.openImageStudio() },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.accentSecondary)
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Studio Imagini AI (Creează / Editează)", color = MaterialTheme.colorScheme.onPrimary)
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Button(
                                    onClick = { onClose(); viewModel.openPhoneAgent() },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent)
                                ) {
                                    Text("Agent Autonom AI (Fă ORICE) & Rutine", color = MaterialTheme.colorScheme.onPrimary)
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    OutlinedButton(
                                        onClick = { onClose(); viewModel.openLiveCamera() },
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                        border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.7f))
                                    ) {
                                        Icon(Icons.Rounded.Videocam, contentDescription = null, tint = colors.accent, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Cameră Live", color = colors.accent)
                                    }
                                    OutlinedButton(
                                        onClick = { onClose(); viewModel.openPrankPanel() },
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                        border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.7f))
                                    ) {
                                        Icon(Icons.Rounded.SentimentVerySatisfied, contentDescription = null, tint = colors.accent, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Farse", color = colors.accent)
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = { onClose(); viewModel.queueGamePilotCurrentScreen() },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                    border = BorderStroke(1.dp, colors.glassBorder)
                                ) {
                                    Icon(Icons.Rounded.SportsEsports, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Pornește Pilot Jocuri pe ecran", color = colors.textPrimary)
                                }
                            }
                        }
                    }
                    ToolboxTab.SENSORS -> item { ToolboxSensorsTab() }
                    ToolboxTab.TIMERS -> item {
                        ToolboxTimersTab(
                            onSpeak = { viewModel.speakPrankLine(it, useSelectedPreset = false) }
                        )
                    }
                    ToolboxTab.UTILS -> item {
                        ToolboxUtilsTab(
                            onSpeak = { viewModel.speakPrankLine(it, useSelectedPreset = false) },
                            onStatusMessage = { viewModel.showStatusMessage(it) }
                        )
                    }
                }
            }
        }
    }
}
