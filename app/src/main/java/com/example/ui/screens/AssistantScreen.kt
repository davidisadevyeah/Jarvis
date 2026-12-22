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
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ai.AiConnectionStatus
import com.example.data.ChatMessageEntity
import com.example.ui.AiTurnState
import com.example.ui.CoreVisualState
import com.example.ui.JarvisViewModel
import com.example.ui.components.GlassCard
import com.example.ui.components.JarvisCoreCanvas
import com.example.ui.components.PendingActionCard
import com.example.ui.components.StatusPill
import com.example.ui.components.TypingIndicatorBubble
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
    val colors = JarvisTokens.colors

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
    val inputText by viewModel.inputText.collectAsStateWithLifecycle()

    val listState = rememberLazyListState()
    var showMicRationale by remember { mutableStateOf(false) }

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
                    text = if (settings.userName.isNotBlank()) "Bună, ${settings.userName}" else "Asistent Personal AI • RO",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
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
                        onClick = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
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
                ChatBubble(message = msg)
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
            PendingActionCard(
                action = action,
                onConfirm = { viewModel.confirmPendingAction(it) },
                onDismiss = { viewModel.dismissPendingAction() },
                onSelectContact = { entry, purpose, body ->
                    viewModel.onSelectContactFromDisambiguation(entry, purpose, body)
                },
                onRequestContactsPermission = {
                    contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                },
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .padding(vertical = 6.dp)
            )
        }

        // Sugestii rapide (inclusiv comenzi directe offline de control telefon!)
        val quickPrompts = listOf(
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
                Surface(
                    onClick = { viewModel.submitUserMessage(prompt, isVoice = false) },
                    shape = RoundedCornerShape(50),
                    color = colors.glassSurfaceSubtle,
                    border = BorderStroke(1.dp, colors.glassBorder),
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
                            color = colors.textPrimary,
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
}

@Composable
private fun ChatBubble(message: ChatMessageEntity) {
    val colors = JarvisTokens.colors
    val isUser = message.role == "user"
    val isSystem = message.role == "system"
    val timeStr = remember(message.timestamp) {
        SimpleDateFormat("HH:mm", Locale.forLanguageTag("ro-RO")).format(Date(message.timestamp))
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
                    text = message.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (isSystem) colors.textSecondary else colors.textPrimary
                )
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
