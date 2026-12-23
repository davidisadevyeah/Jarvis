package com.example.ui.screens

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PhoneCallback
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.SentimentVerySatisfied
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.system.PhoneActions
import com.example.system.PrankEffectsHelper
import com.example.ui.JarvisViewModel
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.JarvisTokens
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class ActivePrankOverlay {
    NONE, FAKE_CALL, FAKE_UPDATE, COFFEE_BREAK, CRACKED_SCREEN, LOW_BATTERY, LIE_DETECTOR
}

@Composable
fun PrankPanelScreen(
    viewModel: JarvisViewModel,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = JarvisTokens.colors
    val scope = rememberCoroutineScope()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val customLines by viewModel.customPrankLines.collectAsStateWithLifecycle()
    val floatingTtsActive by viewModel.floatingTtsBarActive.collectAsStateWithLifecycle()
    var overlayError by remember { mutableStateOf<String?>(null) }

    // Stare Apel Privat (#31#)
    var privateNumber by remember { mutableStateOf("") }
    var selectedPrefix by remember { mutableStateOf("#31#") }
    var useCountdown321 by remember { mutableStateOf(true) }
    var privateError by remember { mutableStateOf<String?>(null) }

    // Stare Apel Farsă Simulat
    var fakeCallerName by remember { mutableStateOf("Șeful") }
    var fakeCallerSubtitle by remember { mutableStateOf("Număr Privat") }
    var fakeDelaySeconds by remember { mutableIntStateOf(5) }
    var fakeAnswerLine by remember {
        mutableStateOf("Alo! Te sun de la sediul central al farselor. Ai fost prins cu zâmbetul pe buze!")
    }

    // Text replică nouă (folosit și în bara plutitoare)
    var customPrankLine by remember { mutableStateOf("") }

    // Stare overlay-uri, countdown 3-2-1 și notificare fantomă
    var activeOverlay by remember { mutableStateOf(ActivePrankOverlay.NONE) }
    var countdownSeconds by remember { mutableIntStateOf(0) }
    var countdownLabel by remember { mutableStateOf("") }
    var countdownJob by remember { mutableStateOf<Job?>(null) }
    var ghostNotifJob by remember { mutableStateOf<Job?>(null) }

    fun cancelCountdown() {
        countdownJob?.cancel()
        countdownJob = null
        countdownSeconds = 0
        countdownLabel = ""
    }

    fun startCountdown(seconds: Int, label: String, speakEach: Boolean, onFinished: () -> Unit) {
        cancelCountdown()
        if (seconds <= 0) {
            onFinished()
            return
        }
        countdownLabel = label
        countdownJob = scope.launch {
            for (s in seconds downTo 1) {
                countdownSeconds = s
                if (speakEach && s <= 3) {
                    val word = when (s) {
                        3 -> "Trei"
                        2 -> "Doi"
                        else -> "Unu"
                    }
                    viewModel.speakPrankLine(word)
                }
                PrankEffectsHelper.playCountdownBeep(finalBeep = s == 1)
                delay(1000L)
            }
            countdownSeconds = 0
            countdownLabel = ""
            onFinished()
        }
    }

    fun scheduleGhostNotification(seconds: Int) {
        ghostNotifJob?.cancel()
        viewModel.showStatusMessage("Notificarea fantomă sună și vibrează peste ${seconds}s!")
        ghostNotifJob = scope.launch {
            delay(seconds * 1000L)
            PrankEffectsHelper.playGhostNotificationChime(context)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            cancelCountdown()
            ghostNotifJob?.cancel()
            PrankEffectsHelper.stopAllEffects(context)
        }
    }

    BackHandler {
        when {
            activeOverlay != ActivePrankOverlay.NONE -> activeOverlay = ActivePrankOverlay.NONE
            countdownSeconds > 0 -> cancelCountdown()
            else -> onClose()
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = colors.accent,
        unfocusedBorderColor = colors.glassBorder,
        focusedTextColor = colors.textPrimary,
        unfocusedTextColor = colors.textPrimary,
        focusedContainerColor = colors.glassSurfaceSubtle,
        unfocusedContainerColor = colors.glassSurfaceSubtle,
        cursorColor = colors.accent
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(colors.backdropTop, colors.backdropBottom)))
            .testTag("prank_panel_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header fix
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
                        Icons.Rounded.SentimentVerySatisfied,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Panou de Farse",
                            style = MaterialTheme.typography.headlineSmall,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Apel privat • Bara TTS • Voce • Replicile tale • Glume",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                    }
                }
                Surface(
                    onClick = {
                        cancelCountdown()
                        ghostNotifJob?.cancel()
                        PrankEffectsHelper.stopAllEffects(context)
                        onClose()
                    },
                    shape = CircleShape,
                    color = colors.glassSurface,
                    border = BorderStroke(1.dp, colors.glassBorder),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("close_prank_panel_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Close, contentDescription = "Închide Panoul de Farse", tint = colors.textPrimary)
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. Apel cu Număr Privat (#31#)
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth(), strongBorder = true) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.VisibilityOff, contentDescription = null, tint = colors.accent)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Apel cu Număr Privat", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                            }
                            StatusPill(label = selectedPrefix, dotColor = colors.accent)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Deschide apelatorul telefonului cu prefixul GSM adăugat automat (ex: #31#07...). Tu confirmi apelul final. Ascunderea numărului depinde de operatorul mobil.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            listOf(
                                "#31#" to "#31# (RO/MD/EU)",
                                "*67" to "*67 (US/CA)",
                                "*31#" to "*31# (Afișează)"
                            ).forEach { (code, label) ->
                                val active = selectedPrefix == code
                                Surface(
                                    onClick = { selectedPrefix = code },
                                    shape = RoundedCornerShape(50),
                                    color = if (active) colors.accent.copy(alpha = 0.22f) else colors.glassSurfaceSubtle,
                                    border = BorderStroke(1.dp, if (active) colors.accent else colors.glassBorder),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
                                        Text(label, style = MaterialTheme.typography.labelMedium, color = if (active) colors.accent else colors.textPrimary)
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = privateNumber,
                            onValueChange = {
                                privateNumber = it
                                privateError = null
                            },
                            label = { Text("Număr de telefon (fără urgențe)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            colors = fieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("private_number_input")
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Numărătoare inversă vocală (3, 2, 1)",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = useCountdown321,
                                onCheckedChange = { useCountdown321 = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                    checkedTrackColor = colors.accent
                                )
                            )
                        }
                        privateError?.let { err ->
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(text = err, style = MaterialTheme.typography.bodySmall, color = colors.statusError)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = {
                                val target = privateNumber.trim()
                                if (target.filter { it.isDigit() }.length < 4) {
                                    privateError = "Introdu un număr valid (minim 4 cifre)."
                                    return@Button
                                }
                                privateError = null
                                startCountdown(
                                    seconds = if (useCountdown321) 3 else 0,
                                    label = "Deschid apel privat ($selectedPrefix) în…",
                                    speakEach = true
                                ) {
                                    PhoneActions.openPrivateDialer(context, target, selectedPrefix)
                                        .onSuccess { viewModel.showStatusMessage("Apelator privat deschis: $selectedPrefix$target") }
                                        .onFailure { privateError = it.localizedMessage ?: "Nu am putut deschide apelatorul." }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("launch_private_call_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.accent)
                        ) {
                            Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Deschide apel privat ($selectedPrefix)", color = MaterialTheme.colorScheme.onPrimary)
                        }
                    }
                }

                // 2. Apel real + TTS pe DIFUZOR (Mini-bară plutitoare peste apel)
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth(), strongBorder = floatingTtsActive) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.PhoneInTalk, contentDescription = null, tint = colors.accent)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Apel + TTS pe Difuzor", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                            }
                            StatusPill(
                                label = if (floatingTtsActive) "ACTIVĂ" else "OPRITĂ",
                                dotColor = if (floatingTtsActive) colors.statusOnline else colors.textMuted,
                                pulsing = floatingTtsActive
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Afișează mini-bara mutabilă cu replicile tale salvate (★) și vocea TTS selectată. Pune apelul pe DIFUZOR — microfonul preia vocea lui JARVIS. (Android nu permite injectarea directă pe linia SIM.)",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                        overlayError?.let { err ->
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(text = err, style = MaterialTheme.typography.bodySmall, color = colors.statusError)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    if (floatingTtsActive) {
                                        viewModel.hideFloatingTtsOverlay()
                                        overlayError = null
                                    } else {
                                        viewModel.showFloatingTtsOverlay(customPrankLine)
                                            .onSuccess { msg ->
                                                overlayError = null
                                                viewModel.showStatusMessage(msg)
                                            }
                                            .onFailure { err -> overlayError = err.localizedMessage }
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("toggle_floating_tts_bar_button"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (floatingTtsActive) colors.statusError else colors.accent
                                )
                            ) {
                                Text(
                                    text = if (floatingTtsActive) "Oprește bara" else "Pornește bara TTS",
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    val target = privateNumber.trim()
                                    if (target.filter { it.isDigit() }.length < 4) {
                                        overlayError = "Introdu mai întâi un număr sus, la Apel Privat."
                                        return@OutlinedButton
                                    }
                                    viewModel.showFloatingTtsOverlay(customPrankLine)
                                        .onSuccess {
                                            overlayError = null
                                            PhoneActions.openPrivateDialer(context, target, selectedPrefix)
                                                .onFailure { err -> overlayError = err.localizedMessage }
                                        }
                                        .onFailure { err -> overlayError = err.localizedMessage }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("call_private_with_tts_button"),
                                border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.7f))
                            ) {
                                Text("Sună + Bară", color = colors.accent)
                            }
                        }
                        if (overlayError != null) {
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedButton(
                                onClick = { viewModel.openAccessibilitySettings() },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                border = BorderStroke(1.dp, colors.glassBorder)
                            ) {
                                Text("Deschide Accesibilitate", color = colors.textPrimary)
                            }
                        }
                    }
                }

                // 3. Modificator Voce + Adaugă Replici Proprii + Soundboard Categorizat
                item {
                    PrankSoundboardCard(
                        customLines = customLines,
                        selectedVoicePresetId = settings.prankVoicePresetId,
                        customInputText = customPrankLine,
                        onCustomInputChange = { customPrankLine = it },
                        useCountdown321 = useCountdown321,
                        onSelectVoicePreset = { viewModel.setPrankVoicePreset(it) },
                        onAddCustomLine = { label, text, cat ->
                            viewModel.addCustomPrankLine(label, text, cat)
                        },
                        onDeleteCustomLine = { id -> viewModel.deleteCustomPrankLine(id) },
                        onSpeakLine = { viewModel.speakPrankLine(it) },
                        onSpeakWithCountdown = { text ->
                            startCountdown(
                                seconds = if (useCountdown321) 3 else 0,
                                label = "JARVIS rostește replica în…",
                                speakEach = false
                            ) {
                                viewModel.speakPrankLine(text)
                            }
                        },
                        onStopVoice = { viewModel.stopSpeaking() },
                        onStatusMessage = { viewModel.showStatusMessage(it) }
                    )
                }

                // 4. Apel Farsă Simulat (Fake Incoming Call)
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.PhoneCallback, contentDescription = null, tint = colors.accent)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Apel Farsă Simulat", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Pornește un ecran fals de apel intrat cu sonerie și vibrație reale, plus replică rostită când cineva răspunde.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            listOf(
                                "Șeful" to "Număr Privat",
                                "Curierul" to "Colet misterios",
                                "Pizza Express" to "Comanda #99",
                                "Moș Crăciun" to "Polul Nord",
                                "Poliția Farselor" to "Apel Glumă",
                                "Directorul" to "Birou Etaj 3",
                                "NASA" to "Houston, TX"
                            ).forEach { (name, sub) ->
                                val selected = fakeCallerName == name
                                Surface(
                                    onClick = {
                                        fakeCallerName = name
                                        fakeCallerSubtitle = sub
                                    },
                                    shape = RoundedCornerShape(50),
                                    color = if (selected) colors.accent.copy(alpha = 0.2f) else colors.glassSurfaceSubtle,
                                    border = BorderStroke(1.dp, if (selected) colors.accent else colors.glassBorder),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
                                        Text(name, style = MaterialTheme.typography.labelMedium, color = if (selected) colors.accent else colors.textPrimary)
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = fakeCallerName,
                            onValueChange = { fakeCallerName = it },
                            label = { Text("Nume afișat apelant") },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = fakeAnswerLine,
                            onValueChange = { fakeAnswerLine = it },
                            label = { Text("Replica vocală când răspunde") },
                            maxLines = 2,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text("Întârziere înainte să sune", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            listOf(0 to "Acum", 3 to "3s", 5 to "5s", 10 to "10s", 30 to "30s").forEach { (sec, label) ->
                                val active = fakeDelaySeconds == sec
                                Surface(
                                    onClick = { fakeDelaySeconds = sec },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (active) colors.accent.copy(alpha = 0.2f) else colors.glassSurfaceSubtle,
                                    border = BorderStroke(1.dp, if (active) colors.accent else colors.glassBorder),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
                                        Text(label, style = MaterialTheme.typography.labelMedium, color = if (active) colors.accent else colors.textPrimary)
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = {
                                startCountdown(
                                    seconds = fakeDelaySeconds,
                                    label = "Apelul fals „${fakeCallerName.ifBlank { "Necunoscut" }}” pornește în…",
                                    speakEach = fakeDelaySeconds in 1..3
                                ) {
                                    activeOverlay = ActivePrankOverlay.FAKE_CALL
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("start_fake_call_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.statusOnline)
                        ) {
                            Icon(Icons.Rounded.PhoneCallback, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (fakeDelaySeconds == 0) "Pornește apelul fals acum" else "Programează apel fals (${fakeDelaySeconds}s)",
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }

                // 5. Efecte Sunet/Vibrație, Notificare Fantomă & Ecrane Glumă
                item {
                    PrankEffectsCard(
                        onLaunchFakeUpdate = { activeOverlay = ActivePrankOverlay.FAKE_UPDATE },
                        onLaunchCoffeeBreak = { activeOverlay = ActivePrankOverlay.COFFEE_BREAK },
                        onLaunchCrackedScreen = { activeOverlay = ActivePrankOverlay.CRACKED_SCREEN },
                        onLaunchLowBattery = { activeOverlay = ActivePrankOverlay.LOW_BATTERY },
                        onLaunchLieDetector = { activeOverlay = ActivePrankOverlay.LIE_DETECTOR },
                        onScheduleGhostNotification = { seconds -> scheduleGhostNotification(seconds) }
                    )
                }
            }
        }

        // Overlay-uri peste Panoul de Farse
        if (countdownSeconds > 0) {
            PrankCountdownOverlay(
                secondsLeft = countdownSeconds,
                label = countdownLabel,
                onCancel = { cancelCountdown() }
            )
        }
        when (activeOverlay) {
            ActivePrankOverlay.FAKE_CALL -> FakeIncomingCallOverlay(
                callerName = fakeCallerName,
                callerSubtitle = fakeCallerSubtitle,
                spokenLineOnAnswer = fakeAnswerLine,
                onSpeakLine = { viewModel.speakPrankLine(it) },
                onStopVoice = { viewModel.stopSpeaking() },
                onDismiss = { activeOverlay = ActivePrankOverlay.NONE }
            )
            ActivePrankOverlay.FAKE_UPDATE -> FakeUpdateOverlay(
                onDismiss = { activeOverlay = ActivePrankOverlay.NONE }
            )
            ActivePrankOverlay.COFFEE_BREAK -> FakeCoffeeBreakOverlay(
                onDismiss = { activeOverlay = ActivePrankOverlay.NONE }
            )
            ActivePrankOverlay.CRACKED_SCREEN -> FakeCrackedScreenOverlay(
                onDismiss = { activeOverlay = ActivePrankOverlay.NONE }
            )
            ActivePrankOverlay.LOW_BATTERY -> FakeLowBatteryOverlay(
                onDismiss = { activeOverlay = ActivePrankOverlay.NONE }
            )
            ActivePrankOverlay.LIE_DETECTOR -> FakeLieDetectorOverlay(
                onSpeak = { viewModel.speakPrankLine(it) },
                onDismiss = { activeOverlay = ActivePrankOverlay.NONE }
            )
            ActivePrankOverlay.NONE -> Unit
        }
    }
}
