package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ai.AiConnectionStatus
import com.example.data.ChatMessageEntity
import com.example.security.BiometricAuthHelper
import com.example.security.findFragmentActivity
import com.example.ui.AiTurnState
import com.example.ui.CoreVisualState
import com.example.ui.JarvisViewModel
import com.example.ui.components.GlassCard
import com.example.ui.components.JarvisCoreCanvas
import com.example.ui.components.PendingActionCard
import com.example.ui.components.StatusPill
import com.example.ui.components.TypingIndicatorBubble
import com.example.ui.theme.ActiveHoliday
import com.example.ui.theme.HolidayMode
import com.example.ui.theme.JarvisTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AssistantScreen(
    viewModel: JarvisViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findFragmentActivity() }
    val colors = JarvisTokens.colors
    val holiday = JarvisTokens.holiday

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val aiTurnState by viewModel.aiTurnState.collectAsStateWithLifecycle()
    val connectionStatus by viewModel.connectionStatus.collectAsStateWithLifecycle()
    val pendingAction by viewModel.pendingAction.collectAsStateWithLifecycle()
    val isListening by viewModel.isListening.collectAsStateWithLifecycle()
    val partialSpeech by viewModel.partialSpeechText.collectAsStateWithLifecycle()
    val rmsLevel by viewModel.rmsLevel.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
    val wakeRunning by viewModel.wakeServiceRunning.collectAsStateWithLifecycle()
    val accessibilityConnected by viewModel.accessibilityConnected.collectAsStateWithLifecycle()
    val activeAiEngine by viewModel.activeAiEngine.collectAsStateWithLifecycle()
    val gamePilotState by viewModel.gamePilotState.collectAsStateWithLifecycle()
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
    val inputText by viewModel.inputText.collectAsStateWithLifecycle()

    val listState = rememberLazyListState()
    var showMicRationale by remember { mutableStateOf(false) }
    var showGamePickerDialog by remember { mutableStateOf(false) }
    var gameSearchQuery by remember { mutableStateOf("") }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        showMicRationale = false
        if (granted) {
            viewModel.startVoiceInput()
        }
    }

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.onContactsPermissionGrantedForPending()
        }
    }

    val coreState = when {
        isListening -> CoreVisualState.LISTENING
        aiTurnState is AiTurnState.Thinking || aiTurnState is AiTurnState.Streaming -> CoreVisualState.THINKING
        isSpeaking -> CoreVisualState.SPEAKING
        aiTurnState is AiTurnState.Error -> CoreVisualState.ERROR
        wakeRunning -> CoreVisualState.WAKE_ACTIVE
        else -> CoreVisualState.IDLE
    }

    LaunchedEffect(messages.size, aiTurnState, pendingAction) {
        val total = messages.size + (if (aiTurnState !is AiTurnState.Idle) 1 else 0) + (if (pendingAction != null) 1 else 0)
        if (total > 0) {
            listState.animateScrollToItem(total)
        }
    }

    val statusDotColor = when (connectionStatus) {
        AiConnectionStatus.CONNECTED -> colors.statusOnline
        AiConnectionStatus.CHECKING -> colors.statusWarning
        AiConnectionStatus.OFFLINE -> colors.statusWarning
        AiConnectionStatus.ERROR -> colors.statusError
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Header HUD
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp)
                .padding(top = 12.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = stringResource(R.string.brand_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.textPrimary
                )
                Text(
                    text = when {
                        holiday.isActive && settings.userName.isNotBlank() -> "${holiday.greetingRo} ${settings.userName}"
                        holiday.isActive -> holiday.greetingRo
                        settings.userName.isNotBlank() -> "Bună, ${settings.userName}"
                        else -> "Asistent Personal AI • RO"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (holiday.isActive) colors.accentSecondary else colors.textSecondary
                )
            }

            Row(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .padding(start = 8.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (holiday.isActive) {
                    StatusPill(
                        label = holiday.badgeText,
                        dotColor = colors.accentSecondary,
                        modifier = Modifier.testTag("holiday_status_badge")
                    )
                }
                if (gamePilotState.isRunning) {
                    StatusPill(
                        label = if (gamePilotState.isPaused) "PAUZĂ" else "PILOT",
                        dotColor = if (gamePilotState.isPaused) colors.statusWarning else colors.statusOnline,
                        pulsing = !gamePilotState.isPaused,
                        modifier = Modifier.testTag("game_pilot_status_badge")
                    )
                }
                if (accessibilityConnected) {
                    StatusPill(
                        label = "ACC",
                        dotColor = colors.accent,
                        modifier = Modifier.testTag("accessibility_status_badge")
                    )
                }
                if (isListening || wakeRunning) {
                    StatusPill(
                        label = if (isListening) "MIC" else "VASEA",
                        dotColor = if (isListening) colors.accent else colors.statusOnline,
                        pulsing = true,
                        modifier = Modifier.testTag("mic_status_indicator")
                    )
                }
                val shortEngine = when {
                    activeAiEngine.startsWith("Gemini", ignoreCase = true) -> "GEMINI"
                    activeAiEngine.contains("Wikipedia", ignoreCase = true) -> "WIKI"
                    activeAiEngine.equals("Local", ignoreCase = true) -> "LOCAL"
                    activeAiEngine.contains("Groq", ignoreCase = true) -> "GROQ"
                    activeAiEngine.contains("OpenRouter", ignoreCase = true) -> "ROUTER"
                    else -> "FALLBACK"
                }
                StatusPill(
                    label = shortEngine,
                    dotColor = when (shortEngine) {
                        "GEMINI" -> colors.accent
                        "LOCAL" -> colors.statusOnline
                        "WIKI" -> colors.accentSecondary
                        else -> colors.statusWarning
                    },
                    modifier = Modifier.testTag("active_ai_engine_badge")
                )
                StatusPill(
                    label = when (connectionStatus) {
                        AiConnectionStatus.CONNECTED -> stringResource(R.string.status_online)
                        AiConnectionStatus.CHECKING -> stringResource(R.string.status_checking)
                        AiConnectionStatus.OFFLINE -> stringResource(R.string.status_offline)
                        AiConnectionStatus.ERROR -> stringResource(R.string.status_error)
                    },
                    dotColor = statusDotColor,
                    pulsing = connectionStatus == AiConnectionStatus.CHECKING,
                    modifier = Modifier.testTag("ai_connection_badge")
                )
            }
        }

        // Card sezonier Update Sărbători de Iarnă / Crăciun
        AnimatedVisibility(
            visible = holiday.isActive && settings.dismissedHolidayKey != holiday.badgeText
        ) {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
                    .padding(vertical = 6.dp)
                    .testTag("holiday_update_banner"),
                strongBorder = true
            ) {
                Text(
                    text = holiday.updateTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.accentSecondary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = holiday.updateSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (holiday.holiday == ActiveHoliday.WINTER_COUNTDOWN) {
                        Surface(
                            onClick = { viewModel.setHolidayMode(HolidayMode.CHRISTMAS) },
                            shape = RoundedCornerShape(12.dp),
                            color = colors.accent,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("preview_christmas_theme_button")
                        ) {
                            Box(Modifier.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    "Temă Crăciun",
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                    Surface(
                        onClick = { viewModel.dismissHolidayBanner(holiday.badgeText) },
                        shape = RoundedCornerShape(12.dp),
                        color = colors.glassSurfaceSubtle,
                        border = BorderStroke(1.dp, colors.glassBorder),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("dismiss_holiday_banner_button")
                    ) {
                        Box(Modifier.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                            Text("OK", color = colors.textPrimary, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        // Banner live Pilot Jocuri AI (control autonom pe telefon)
        AnimatedVisibility(visible = gamePilotState.isRunning) {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
                    .padding(vertical = 6.dp)
                    .testTag("game_pilot_live_banner"),
                strongBorder = true
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.SportsEsports, contentDescription = null, tint = colors.accent)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Pilot AI: ${gamePilotState.targetAppLabel} (#${gamePilotState.movesCount})",
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary,
                                maxLines = 1
                            )
                            Text(
                                text = gamePilotState.lastMoveReason.ifBlank { "Pregătire…" },
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.accent,
                                maxLines = 1
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        IconButton(
                            onClick = { viewModel.toggleGamePilotPause() },
                            modifier = Modifier.testTag("game_pilot_pause_button")
                        ) {
                            Icon(
                                imageVector = if (gamePilotState.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                contentDescription = "Pauză / Continuă",
                                tint = colors.accent
                            )
                        }
                        IconButton(
                            onClick = { viewModel.stopGamePilot() },
                            modifier = Modifier.testTag("game_pilot_stop_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Stop,
                                contentDescription = "Oprește Pilotul",
                                tint = colors.statusError
                            )
                        }
                    }
                }
            }
        }

        // Explicație microfon când utilizatorul apasă înainte de a acorda permisiunea
        AnimatedVisibility(visible = showMicRationale) {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
                    .padding(vertical = 6.dp),
                strongBorder = true
            ) {
                Text(
                    text = "Permisiune Microfon",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.accent
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "JARVIS folosește microfonul exclusiv pentru a înțelege comenzile tale vocale în limba română. Îl poți dezactiva oricând din Setări.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        onClick = { showMicRationale = false },
                        shape = RoundedCornerShape(12.dp),
                        color = colors.glassSurfaceSubtle,
                        border = BorderStroke(1.dp, colors.glassBorder),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Box(Modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                            Text("Acum nu", color = colors.textSecondary, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    Surface(
                        onClick = {
                            runCatching { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }
                                .onFailure { viewModel.showStatusMessage("Nu am putut cere permisiunea de microfon: ${it.localizedMessage}") }
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = colors.accent,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("grant_mic_button")
                    ) {
                        Box(Modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                            Text(
                                "Permite microfon",
                                color = MaterialTheme.colorScheme.onPrimary,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }

        // Zona centrală: nucleu animat + conversație
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "core_hero") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = if (messages.isEmpty()) 20.dp else 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    JarvisCoreCanvas(
                        state = coreState,
                        rmsLevel = rmsLevel,
                        reduceAnimations = settings.reduceAnimations,
                        coreSize = if (messages.isEmpty()) 210.dp else 132.dp,
                        modifier = Modifier
                            .testTag("jarvis_ai_core")
                            .clickable {
                                if (isListening) {
                                    viewModel.stopVoiceInput()
                                } else {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) viewModel.startVoiceInput() else showMicRationale = true
                                }
                            }
                    )

                    if (isListening && partialSpeech.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "„$partialSpeech”",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.accent,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }

                    if (messages.isEmpty()) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Cu ce te pot ajuta astăzi?",
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.textPrimary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Vorbește sau scrie în română. Pot răspunde la întrebări, traduce, calcula, crea notițe/mementouri sau pregăti apeluri și SMS-uri (cu confirmarea ta).",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                    }
                }
            }

            items(messages, key = { it.id }) { msg ->
                ChatBubble(
                    message = msg,
                    onOpenUrl = { url -> viewModel.openExternalUrl(url) }
                )
            }

            when (val turn = aiTurnState) {
                is AiTurnState.Thinking -> {
                    item(key = "thinking") {
                        TypingIndicatorBubble()
                    }
                }
                is AiTurnState.Streaming -> {
                    item(key = "streaming") {
                        ChatBubble(
                            message = ChatMessageEntity(
                                id = -1L,
                                role = "model",
                                text = turn.text,
                                timestamp = System.currentTimeMillis()
                            )
                        )
                    }
                }
                is AiTurnState.Error -> {
                    item(key = "turn_error") {
                        Text(
                            text = turn.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.statusError,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                    }
                }
                AiTurnState.Idle -> Unit
            }
        }

        // Cardul de confirmare stă mereu fix deasupra zonei de comandă (nu dispare la scroll!)
        pendingAction?.let { action ->
            val needsBio = viewModel.requiresBiometric(action)
            PendingActionCard(
                action = action,
                requiresBiometric = needsBio,
                onConfirm = { chosen ->
                    if (needsBio && activity != null) {
                        BiometricAuthHelper.promptAuthentication(
                            activity = activity,
                            title = "Confirmare privată JARVIS",
                            subtitle = "Folosește amprenta sau codul PIN pentru: ${chosen.title}",
                            onSuccess = { viewModel.confirmPendingAction(chosen) },
                            onCancelOrError = { err -> viewModel.showStatusMessage(err) }
                        )
                    } else {
                        viewModel.confirmPendingAction(chosen)
                    }
                },
                onDismiss = { viewModel.dismissPendingAction() },
                onSelectContact = { entry, purpose, body ->
                    viewModel.onSelectContactFromDisambiguation(entry, purpose, body)
                },
                onRequestContactsPermission = {
                    runCatching { contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS) }
                        .onFailure { viewModel.showStatusMessage("Nu am putut cere permisiunea pentru contacte: ${it.localizedMessage}") }
                },
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .padding(vertical = 6.dp)
            )
        }

        // Sugestii rapide (focus pe Cameră Live + Panou Farse + control telefon + Pilot Jocuri AI!)
        val quickPrompts = listOf(
            "Imagini AI",
            "Agent AI",
            "Unelte",
            "Cameră Live",
            "Panou Farse",
            "Sună privat",
            "Busolă",
            "Pomodoro",
            "Briefing",
            "Joacă un joc",
            "Joacă ecranul",
            "Oprește jocul",
            "Glumă",
            "Știai că",
            "Sfera Magică",
            "Diagnostic telefon",
            "Timer 5 min",
            "Alarmă la 07:30",
            "Generează parolă",
            "10 km în mile",
            "Wikipedia România",
            "Știri azi",
            "Vremea acum",
            "Înapoi",
            "Acasă",
            "Notificări",
            "Screenshot",
            "Derulează jos",
            "Citește ecranul",
            "Aprinde lanterna",
            "Stinge lanterna",
            "Deschide Camera",
            "Deschide YouTube",
            "Volum mai tare",
            "Volum mai încet",
            "Pauză muzică",
            "Deschide Wi-Fi",
            "Ora și data",
            "Calculează 15% din 380"
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp)
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            quickPrompts.forEachIndexed { idx, prompt ->
                val isFeatured = prompt in listOf("Imagini AI", "Agent AI", "Unelte", "Cameră Live", "Panou Farse", "Sună privat") || prompt.startsWith("Joacă")
                Surface(
                    onClick = {
                        when (prompt) {
                            "Imagini AI" -> viewModel.openImageStudio()
                            "Agent AI" -> viewModel.openPhoneAgent()
                            "Unelte" -> viewModel.openToolbox(com.example.ui.screens.ToolboxTab.ACTIONS)
                            "Busolă" -> viewModel.openToolbox(com.example.ui.screens.ToolboxTab.SENSORS)
                            "Pomodoro" -> viewModel.openToolbox(com.example.ui.screens.ToolboxTab.TIMERS)
                            "Cameră Live" -> viewModel.openLiveCamera()
                            "Panou Farse", "Sună privat" -> viewModel.openPrankPanel()
                            "Joacă un joc" -> {
                                viewModel.refreshInstalledApps()
                                gameSearchQuery = ""
                                showGamePickerDialog = true
                            }
                            "Joacă ecranul" -> viewModel.queueGamePilotCurrentScreen()
                            "Oprește jocul" -> viewModel.stopGamePilot()
                            else -> viewModel.submitUserMessage(prompt, isVoice = false)
                        }
                    },
                    shape = RoundedCornerShape(50),
                    color = if (isFeatured) colors.accent.copy(alpha = 0.18f) else colors.glassSurfaceSubtle,
                    border = BorderStroke(
                        1.dp,
                        if (isFeatured) colors.accent else colors.glassBorder
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("quick_prompt_$idx")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = prompt,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isFeatured) colors.accent else colors.textPrimary,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Bara de comandă: Stop speaking + Input text + Buton mare animat Microfon / Trimite
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp)
                .padding(bottom = 12.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AnimatedVisibility(
                visible = isSpeaking,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Surface(
                    onClick = { viewModel.stopSpeaking() },
                    shape = CircleShape,
                    color = colors.statusError.copy(alpha = 0.22f),
                    border = BorderStroke(1.dp, colors.statusError),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("stop_speaking_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.VolumeOff,
                            contentDescription = stringResource(R.string.stop_speaking_desc),
                            tint = colors.statusError,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            OutlinedTextField(
                value = inputText,
                onValueChange = viewModel::onInputTextChange,
                placeholder = {
                    Text(
                        text = stringResource(R.string.input_placeholder),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textMuted,
                        maxLines = 1
                    )
                },
                singleLine = false,
                maxLines = 3,
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = colors.glassSurface,
                    unfocusedContainerColor = colors.glassSurfaceSubtle,
                    focusedBorderColor = colors.accent,
                    unfocusedBorderColor = colors.glassBorder,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                    cursorColor = colors.accent
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = {
                    if (inputText.isNotBlank()) viewModel.submitUserMessage(inputText, isVoice = false)
                }),
                trailingIcon = {
                    if (inputText.isNotBlank()) {
                        IconButton(
                            onClick = { viewModel.submitUserMessage(inputText, isVoice = false) },
                            modifier = Modifier.testTag("send_message_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = stringResource(R.string.send_message_desc),
                                tint = colors.accent
                            )
                        }
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("chat_input_field")
            )

            // Buton Cameră Live (stil Gemini Live)
            Surface(
                onClick = { viewModel.openLiveCamera() },
                shape = CircleShape,
                color = colors.glassSurface,
                border = BorderStroke(1.2.dp, colors.accent.copy(alpha = 0.7f)),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("open_live_camera_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Videocam,
                        contentDescription = "Cameră Live",
                        tint = colors.accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            // Buton principal mare de microfon
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            if (isListening) listOf(colors.statusError, colors.statusWarning)
                            else listOf(colors.accent, colors.accentSecondary)
                        )
                    )
                    .border(
                        width = 1.5.dp,
                        color = colors.textPrimary.copy(alpha = 0.35f),
                        shape = CircleShape
                    )
                    .clickable {
                        if (isListening) {
                            viewModel.stopVoiceInput()
                        } else {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) viewModel.startVoiceInput() else showMicRationale = true
                        }
                    }
                    .testTag("voice_mic_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                    contentDescription = stringResource(R.string.mic_content_desc),
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }

    if (showGamePickerDialog) {
        val filtered = remember(installedApps, gameSearchQuery) {
            if (gameSearchQuery.isBlank()) installedApps
            else installedApps.filter {
                it.label.contains(gameSearchQuery.trim(), ignoreCase = true) ||
                    it.packageName.contains(gameSearchQuery.trim(), ignoreCase = true)
            }
        }
        AlertDialog(
            onDismissRequest = { showGamePickerDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text("Alege jocul de pe telefon", color = colors.textPrimary)
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "JARVIS va lansa jocul ales și va prelua ecranul prin AI cu viziune (Accessibility). Cel mai bine funcționează pe puzzle, turn-based, cărți, idle, merge și trivia.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = gameSearchQuery,
                        onValueChange = { gameSearchQuery = it },
                        placeholder = { Text("Caută joc / aplicație…") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.accent,
                            unfocusedBorderColor = colors.glassBorder,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(filtered.take(60), key = { it.packageName }) { app ->
                            Surface(
                                onClick = {
                                    showGamePickerDialog = false
                                    viewModel.queueGamePilotForApp(app)
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = colors.glassSurfaceSubtle,
                                border = BorderStroke(1.dp, colors.glassBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Rounded.SportsEsports,
                                        contentDescription = null,
                                        tint = colors.accent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = app.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.textPrimary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showGamePickerDialog = false
                    viewModel.queueGamePilotCurrentScreen()
                }) {
                    Text("Joacă ecranul curent", color = colors.accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { showGamePickerDialog = false }) {
                    Text("Închide", color = colors.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun ChatBubble(
    message: ChatMessageEntity,
    onOpenUrl: (String) -> Unit = {}
) {
    val colors = JarvisTokens.colors
    val isUser = message.role == "user"
    val isSystem = message.role == "system"
    val timeStr = remember(message.timestamp) {
        SimpleDateFormat("HH:mm", Locale.forLanguageTag("ro-RO")).format(Date(message.timestamp))
    }

    val (mainBody, webSources) = remember(message.text) {
        val marker = "\n\nSurse web:\n"
        val idx = message.text.indexOf(marker)
        if (idx < 0) {
            message.text to emptyList<Pair<String, String>>()
        } else {
            val body = message.text.substring(0, idx)
            val lines = message.text.substring(idx + marker.length).lines()
            val parsed = lines.mapNotNull { line ->
                val clean = line.removePrefix("•").trim()
                val splitIdx = clean.lastIndexOf(": http")
                if (splitIdx > 0) {
                    clean.substring(0, splitIdx).trim() to clean.substring(splitIdx + 2).trim()
                } else null
            }
            body to parsed
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = when {
            isUser -> Arrangement.End
            isSystem -> Arrangement.Center
            else -> Arrangement.Start
        }
    ) {
        val bubbleShape = RoundedCornerShape(
            topStart = 18.dp,
            topEnd = 18.dp,
            bottomStart = if (isUser) 18.dp else 4.dp,
            bottomEnd = if (isUser) 4.dp else 18.dp
        )
        Surface(
            modifier = Modifier
                .widthIn(max = 310.dp)
                .border(
                    width = 1.dp,
                    color = when {
                        isUser -> colors.accent.copy(alpha = 0.45f)
                        isSystem -> colors.statusWarning.copy(alpha = 0.35f)
                        else -> colors.glassBorder
                    },
                    shape = bubbleShape
                ),
            shape = bubbleShape,
            color = when {
                isUser -> colors.accent.copy(alpha = 0.18f)
                isSystem -> colors.glassSurfaceSubtle
                else -> colors.glassSurface
            }
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                if (isUser && message.isVoice) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Comandă vocală",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.accent
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                }
                Text(
                    text = mainBody,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (isSystem) colors.textSecondary else colors.textPrimary
                )
                if (webSources.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "SURSE WEB LIVE",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.accent
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        webSources.forEach { (title, url) ->
                            Surface(
                                onClick = { onOpenUrl(url) },
                                shape = RoundedCornerShape(10.dp),
                                color = colors.glassSurfaceSubtle,
                                border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.35f)),
                                modifier = Modifier.heightIn(min = 38.dp)
                            ) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.accent,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = timeStr,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted,
                    modifier = Modifier.align(Alignment.End)
                )
            }
        }
    }
}
