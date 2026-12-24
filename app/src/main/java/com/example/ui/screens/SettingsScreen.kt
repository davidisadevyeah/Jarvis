package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.accessibility.AccessibilityStatus
import com.example.ai.AiConnectionStatus
import com.example.ai.FallbackProvider
import com.example.security.BiometricAuthHelper
import com.example.security.BiometricAvailability
import com.example.security.findFragmentActivity
import com.example.system.CrashLogger
import com.example.system.PhoneActions
import com.example.ui.JarvisViewModel
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.HolidayMode
import com.example.ui.theme.JarvisAccentTheme
import com.example.ui.theme.JarvisTokens

@Composable
fun SettingsScreen(
    viewModel: JarvisViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findFragmentActivity() }
    val clipboard = LocalClipboardManager.current
    val colors = JarvisTokens.colors
    val holiday = JarvisTokens.holiday
    var biometricStatus by remember { mutableStateOf(BiometricAuthHelper.checkAvailability(context)) }
    var lastCrashReport by remember { mutableStateOf(CrashLogger.readLastCrash(context)) }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val connectionStatus by viewModel.connectionStatus.collectAsStateWithLifecycle()
    val connectionDetail by viewModel.connectionDetail.collectAsStateWithLifecycle()
    val messageCount by viewModel.messageCount.collectAsStateWithLifecycle()
    val romanianVoice by viewModel.romanianVoiceAvailable.collectAsStateWithLifecycle()
    val wakeRunning by viewModel.wakeServiceRunning.collectAsStateWithLifecycle()
    val wakeLastHeard by viewModel.wakeLastHeard.collectAsStateWithLifecycle()
    val wakeLastError by viewModel.wakeLastError.collectAsStateWithLifecycle()
    val sherpaStatus by viewModel.sherpaStatus.collectAsStateWithLifecycle()
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
    val accessibilityConnected by viewModel.accessibilityConnected.collectAsStateWithLifecycle()
    val gamePilotState by viewModel.gamePilotState.collectAsStateWithLifecycle()
    var accessibilityStatus by remember { mutableStateOf(viewModel.getAccessibilityStatus()) }

    fun readMicGranted(): Boolean = ContextCompat.checkSelfPermission(
        context, Manifest.permission.RECORD_AUDIO
    ) == PackageManager.PERMISSION_GRANTED
    fun readCameraGranted(): Boolean = ContextCompat.checkSelfPermission(
        context, Manifest.permission.CAMERA
    ) == PackageManager.PERMISSION_GRANTED
    fun readContactsGranted(): Boolean = ContextCompat.checkSelfPermission(
        context, Manifest.permission.READ_CONTACTS
    ) == PackageManager.PERMISSION_GRANTED
    fun readNotifGranted(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(
            context, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED

    var hasMicPermission by remember { mutableStateOf(readMicGranted()) }
    var hasCameraPermission by remember { mutableStateOf(readCameraGranted()) }
    var hasContactsPermission by remember { mutableStateOf(readContactsGranted()) }
    var hasNotifPermission by remember { mutableStateOf(readNotifGranted()) }
    var pendingStartWakeAfterNotif by remember { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        accessibilityStatus = viewModel.getAccessibilityStatus()
        biometricStatus = BiometricAuthHelper.checkAvailability(context)
        lastCrashReport = CrashLogger.readLastCrash(context)
        hasMicPermission = readMicGranted()
        hasCameraPermission = readCameraGranted()
        hasContactsPermission = readContactsGranted()
        hasNotifPermission = readNotifGranted()
    }
    val effectiveAccessibilityStatus =
        if (accessibilityConnected) AccessibilityStatus.CONNECTED else accessibilityStatus
    val diagnostics = remember(connectionStatus) { viewModel.readAppCheckDiagnostics() }
    var copiedToken by remember { mutableStateOf(false) }

    var showClearDialog by remember { mutableStateOf(false) }
    var wakePhraseDraft by remember(settings.wakeWordPhrase) { mutableStateOf(settings.wakeWordPhrase) }
    var userNameDraft by remember(settings.userName) { mutableStateOf(settings.userName) }
    var fallbackEndpointDraft by remember(settings.fallbackEndpoint) { mutableStateOf(settings.fallbackEndpoint) }
    var fallbackModelDraft by remember(settings.fallbackModel) { mutableStateOf(settings.fallbackModel) }
    var fallbackApiKeyDraft by remember(settings.fallbackApiKey) { mutableStateOf(settings.fallbackApiKey) }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted || readCameraGranted()
    }

    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val ok = granted || readMicGranted()
        hasMicPermission = ok
        if (ok) {
            viewModel.setBackgroundListening(true, hasMicPermission = true)
        }
    }

    val contactsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasContactsPermission = granted || readContactsGranted()
        viewModel.refreshContactsIfPermitted()
    }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted || readNotifGranted()
        if (pendingStartWakeAfterNotif) {
            pendingStartWakeAfterNotif = false
            viewModel.setBackgroundListening(true, hasMicPermission = readMicGranted())
        }
    }

    // SAF OpenDocument pentru importarea fișierelor de model sherpa-onnx (zero permisiuni largi de stocare!)
    val sherpaFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            var fileName = "model.onnx"
            runCatching {
                context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                    val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (c.moveToFirst() && nameIdx >= 0) fileName = c.getString(nameIdx)
                }
            }
            viewModel.importSherpaFile(uri, fileName)
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 680.dp)
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Setări Sistem",
                subtitle = "Conexiune AI, voce românească, wake-word Vasea și permisiuni"
            )
        }

        // 0. Raport ultimul crash (afișat doar dacă a avut loc o eroare anterioară)
        lastCrashReport?.let { report ->
            item {
                GlassCard(modifier = Modifier.fillMaxWidth(), strongBorder = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Ultimul crash detectat",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.statusError
                        )
                        StatusPill(label = "RAPORT", dotColor = colors.statusError)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = report.lineSequence().take(10).joinToString("\n"),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                clipboard.setText(AnnotatedString(report))
                                viewModel.showStatusMessage("Raportul de crash a fost copiat.")
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("copy_crash_report_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.accent)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Copiază raportul", color = MaterialTheme.colorScheme.onPrimary)
                        }
                        OutlinedButton(
                            onClick = {
                                CrashLogger.clearLastCrash(context)
                                lastCrashReport = null
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                            border = BorderStroke(1.dp, colors.glassBorder)
                        ) {
                            Text("Șterge", color = colors.textSecondary)
                        }
                    }
                }
            }
        }

        // 1. Conexiune AI Gemini
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Conexiune AI (Gemini)", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    StatusPill(
                        label = connectionStatus.labelRo,
                        dotColor = when (connectionStatus) {
                            AiConnectionStatus.CONNECTED -> colors.statusOnline
                            AiConnectionStatus.CHECKING, AiConnectionStatus.OFFLINE -> colors.statusWarning
                            AiConnectionStatus.ERROR -> colors.statusError
                        }
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = connectionDetail,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Securitate: nicio cheie API nu este stocată în APK. Cererile trec prin Firebase AI Logic + App Check.",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.accent
                )
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { viewModel.testAiConnection() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("test_ai_connection_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Testează conexiunea AI", color = MaterialTheme.colorScheme.onPrimary)
                }

                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.glassSurfaceSubtle,
                    border = BorderStroke(
                        1.dp,
                        if (diagnostics.firebaseInitialized) colors.statusWarning.copy(alpha = 0.55f)
                        else colors.statusError.copy(alpha = 0.7f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("app_check_diagnostics_card")
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = if (diagnostics.firebaseInitialized) {
                                "Diagnostic Firebase & Token App Check"
                            } else {
                                "Firebase NU este inițializat în APK!"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = if (diagnostics.firebaseInitialized) colors.statusWarning else colors.statusError
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = diagnostics.statusNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                        if (diagnostics.firebaseInitialized && !diagnostics.projectId.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Proiect: ${diagnostics.projectId} • Debug: ${if (diagnostics.isDebugBuild) "Da" else "Nu"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted
                            )
                        }
                        if (!diagnostics.debugToken.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = diagnostics.debugToken,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textPrimary,
                                modifier = Modifier.testTag("app_check_token_value")
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(diagnostics.debugToken))
                                    copiedToken = true
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("copy_app_check_token_button"),
                                border = BorderStroke(1.dp, colors.accent)
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (copiedToken) "Token copiat!" else "Copiază token App Check",
                                    color = colors.accent
                                )
                            }
                        }
                    }
                }
            }
        }

        // 1.0 Fallback AI (Non-Gemini)
        item {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("fallback_ai_settings_card"),
                strongBorder = settings.fallbackAiEnabled
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = colors.accent)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Fallback AI (Non-Gemini)",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                    }
                    StatusPill(
                        label = if (settings.fallbackAiEnabled) "ACTIV" else "OFF",
                        dotColor = if (settings.fallbackAiEnabled) colors.statusOnline else colors.textMuted
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Când atingi limita Gemini (HTTP 429), la timeout sau dacă lipsește Firebase, JARVIS trece automat pe un model non-Gemini (Pollinations gratuit fără cheie, Groq, OpenRouter, Ollama sau Wikipedia RO).",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                SwitchSettingRow(
                    title = "Activează rezerva automată non-Gemini",
                    subtitle = "Continuă conversațiile chiar și când Gemini e indisponibil.",
                    checked = settings.fallbackAiEnabled,
                    onCheckedChange = viewModel::setFallbackAiEnabled,
                    testTag = "toggle_fallback_ai"
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FallbackProvider.entries.forEach { provider ->
                        val selected = settings.fallbackProvider == provider
                        val shortLabel = when (provider) {
                            FallbackProvider.AUTO_POLLINATIONS -> "Pollinations"
                            FallbackProvider.GROQ -> "Groq"
                            FallbackProvider.OPENROUTER -> "OpenRouter"
                            FallbackProvider.CUSTOM -> "Custom"
                        }
                        Surface(
                            onClick = { viewModel.setFallbackProvider(provider) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) colors.accent.copy(alpha = 0.22f) else colors.glassSurfaceSubtle,
                            border = BorderStroke(
                                width = if (selected) 1.8.dp else 1.dp,
                                color = if (selected) colors.accent else colors.glassBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("fallback_provider_${provider.id.lowercase()}")
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 2.dp)) {
                                Text(
                                    text = shortLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) colors.accent else colors.textPrimary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
                if (settings.fallbackProvider != FallbackProvider.AUTO_POLLINATIONS) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = fallbackEndpointDraft,
                        onValueChange = { fallbackEndpointDraft = it },
                        label = { Text("Endpoint URL (opțional)") },
                        placeholder = { Text(settings.fallbackProvider.defaultEndpoint.ifBlank { "https://.../v1/chat/completions" }) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.accent,
                            unfocusedBorderColor = colors.glassBorder,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = fallbackModelDraft,
                        onValueChange = { fallbackModelDraft = it },
                        label = { Text("Nume model (opțional)") },
                        placeholder = { Text(settings.fallbackProvider.defaultModel) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.accent,
                            unfocusedBorderColor = colors.glassBorder,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = fallbackApiKeyDraft,
                        onValueChange = { fallbackApiKeyDraft = it },
                        label = { Text("Cheie API proprie (stocată doar local)") },
                        visualTransformation = PasswordVisualTransformation(),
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
                    OutlinedButton(
                        onClick = {
                            viewModel.setFallbackEndpoint(fallbackEndpointDraft)
                            viewModel.setFallbackModel(fallbackModelDraft)
                            viewModel.setFallbackApiKey(fallbackApiKeyDraft)
                            viewModel.showStatusMessage("Configurația Fallback AI a fost salvată local.")
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("save_fallback_config_button"),
                        border = BorderStroke(1.dp, colors.accent)
                    ) {
                        Text("Salvează configurația providerului", color = colors.accent)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = { viewModel.testFallbackAiConnection() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("test_fallback_ai_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Testează Fallback AI", color = MaterialTheme.colorScheme.onPrimary)
                }
            }
        }

        // 1a. Mod Sărbători de Iarnă (Auto-Update Crăciun / Revelion / Iarnă)
        item {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("holiday_settings_card"),
                strongBorder = holiday.isActive
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Celebration, contentDescription = null, tint = colors.accentSecondary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Update Sărbători de Iarnă",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                    }
                    StatusPill(
                        label = if (holiday.isActive) holiday.badgeText else "OFF",
                        dotColor = if (holiday.isActive) colors.accentSecondary else colors.textMuted
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (holiday.isActive) holiday.updateSubtitle
                    else "Când vine sezonul de iarnă, Crăciunul (24–26 dec) sau Revelionul (31 dec – 2 ian), JARVIS își schimbă automat tema și adaugă ninsoare festivă. Poți previzualiza oricând mai jos!",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HolidayMode.entries.forEach { mode ->
                        val active = settings.holidayMode == mode
                        Surface(
                            onClick = { viewModel.setHolidayMode(mode) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) colors.accent.copy(alpha = 0.22f) else colors.glassSurfaceSubtle,
                            border = BorderStroke(
                                width = if (active) 1.8.dp else 1.dp,
                                color = if (active) colors.accent else colors.glassBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("holiday_mode_${mode.id.lowercase()}")
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 2.dp)) {
                                Text(
                                    text = mode.labelRo,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (active) colors.accent else colors.textPrimary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // 1b. Securitate & Amprentă (Biometric)
        item {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("biometric_settings_card"),
                strongBorder = settings.biometricLockEnabled
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Fingerprint, contentDescription = null, tint = colors.accent)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Amprentă & Confidențialitate",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                    }
                    StatusPill(
                        label = when (biometricStatus) {
                            BiometricAvailability.AVAILABLE -> "ACTIV"
                            BiometricAvailability.NONE_ENROLLED -> "LIPSĂ"
                            BiometricAvailability.UNAVAILABLE -> "INDISPONIBIL"
                        },
                        dotColor = when (biometricStatus) {
                            BiometricAvailability.AVAILABLE -> colors.statusOnline
                            BiometricAvailability.NONE_ENROLLED -> colors.statusWarning
                            BiometricAvailability.UNAVAILABLE -> colors.statusError
                        }
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                SwitchSettingRow(
                    title = "Cere amprentă pentru acțiuni private",
                    subtitle = "Protejează apelurile, SMS-urile, ștergerea istoricului, Accessibility și comenzile pe ecran.",
                    checked = settings.biometricLockEnabled,
                    onCheckedChange = viewModel::setBiometricLockEnabled,
                    testTag = "toggle_biometric_actions"
                )
                SwitchSettingRow(
                    title = "Blochează Contacte și Notițe",
                    subtitle = "Cere amprentă sau cod PIN când deschizi filele Contacte sau Notițe.",
                    checked = settings.biometricLockPrivateTabs,
                    onCheckedChange = viewModel::setBiometricLockPrivateTabs,
                    testTag = "toggle_biometric_tabs"
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            if (activity != null) {
                                BiometricAuthHelper.promptAuthentication(
                                    activity = activity,
                                    title = "Test amprentă JARVIS",
                                    subtitle = "Confirmă amprenta sau codul PIN pentru verificare.",
                                    onSuccess = { viewModel.showStatusMessage("Amprenta a fost verificată cu succes!") },
                                    onCancelOrError = { viewModel.showStatusMessage(it) }
                                )
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("test_biometric_button"),
                        border = BorderStroke(1.dp, colors.accent)
                    ) {
                        Icon(Icons.Rounded.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp), tint = colors.accent)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Testează amprenta", color = colors.accent)
                    }
                    if (biometricStatus == BiometricAvailability.NONE_ENROLLED) {
                        OutlinedButton(
                            onClick = { BiometricAuthHelper.openSecuritySettings(context) },
                            modifier = Modifier.heightIn(min = 48.dp),
                            border = BorderStroke(1.dp, colors.statusWarning)
                        ) {
                            Text("Configurează", color = colors.statusWarning)
                        }
                    }
                }
            }
        }

        // 1c. Acces Internet Live & Mod Fără Restricții
        item {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("internet_settings_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Public, contentDescription = null, tint = colors.accent)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Internet Live & Mod Complet",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                    }
                    StatusPill(
                        label = "INTERNET ON",
                        dotColor = colors.statusOnline
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Permisiunile INTERNET și ACCESS_NETWORK_STATE sunt active automat fără restricții Android.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(4.dp))
                SwitchSettingRow(
                    title = "Căutare live pe internet (Google Search)",
                    subtitle = "JARVIS caută știri, vreme, prețuri și informații recente cu surse clicabile.",
                    checked = settings.liveInternetEnabled,
                    onCheckedChange = viewModel::setLiveInternetEnabled,
                    testTag = "toggle_live_internet"
                )
                SwitchSettingRow(
                    title = "Răspunsuri complete (fără limită scurtă)",
                    subtitle = "Oferă explicații detaliate și directe atunci când pui întrebări complexe.",
                    checked = settings.detailedAnswersEnabled,
                    onCheckedChange = viewModel::setDetailedAnswersEnabled,
                    testTag = "toggle_detailed_answers"
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(
                    onClick = { PhoneActions.openBatteryOptimizationSettings(context) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("unrestricted_battery_button"),
                    border = BorderStroke(1.dp, colors.glassBorder)
                ) {
                    Text("Setează baterie Neîngrădită (fără oprire)", color = colors.accent)
                }
            }
        }

        // 1d. Control Complet Telefon (Accessibility)
        item {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("accessibility_settings_card"),
                strongBorder = effectiveAccessibilityStatus == AccessibilityStatus.CONNECTED
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.AccessibilityNew, contentDescription = null, tint = colors.accent)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Control Complet (Accessibility)",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    StatusPill(
                        label = when (effectiveAccessibilityStatus) {
                            AccessibilityStatus.CONNECTED -> "CONECTAT"
                            AccessibilityStatus.ENABLED_NOT_BOUND -> "REPORNEȘTE"
                            AccessibilityStatus.DISABLED -> "INACTIV"
                        },
                        dotColor = when (effectiveAccessibilityStatus) {
                            AccessibilityStatus.CONNECTED -> colors.statusOnline
                            AccessibilityStatus.ENABLED_NOT_BOUND -> colors.statusError
                            AccessibilityStatus.DISABLED -> colors.statusWarning
                        },
                        pulsing = effectiveAccessibilityStatus == AccessibilityStatus.CONNECTED
                    )
                }
                if (effectiveAccessibilityStatus == AccessibilityStatus.ENABLED_NOT_BOUND) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = colors.statusError.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, colors.statusError.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Android arată JARVIS ca BIFAT în Setări, dar nu l-a conectat după actualizarea APK-ului. Intră în Setări → Accesibilitate → Aplicații instalate → JARVIS, OPREȘTE-L și REPORNEȘTE-L o dată. Dacă e blocat pe gri pe Samsung, apasă „Info aplicație” → ⋮ → „Permite setările restricționate”.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.statusError,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Permite controlul telefonului doar la comanda ta explicită (cu confirmare): Înapoi, Acasă, Aplicații recente, Notificări, Setări rapide, Blocare ecran, Screenshot, derulare/glisare, apăsare pe text, tastare și citirea ecranului.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Confidențialitate: JARVIS NU citește, NU stochează și NU completează niciodată câmpuri de parolă și nu colectează date în fundal.",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.accent
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Exemple: „Înapoi” • „Acasă” • „Notificări” • „Fă captură de ecran” • „Derulează în jos” • „Apasă pe Trimite” • „Scrie textul: Salut” • „Citește ecranul”",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { viewModel.openAccessibilitySettings() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("open_accessibility_settings_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent)
                ) {
                    Icon(Icons.Rounded.AccessibilityNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (effectiveAccessibilityStatus == AccessibilityStatus.ENABLED_NOT_BOUND) {
                            "Oprește & repornește în Accesibilitate"
                        } else {
                            "Activează / Gestionează Accessibility"
                        },
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(
                    onClick = { PhoneActions.openAppPermissionSettings(context) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, colors.glassBorder)
                ) {
                    Text("Info aplicație (setări restricționate Samsung)", color = colors.textPrimary)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Pe Android / Samsung: Setări → Accesibilitate → Aplicații instalate → JARVIS → Activ.",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
            }
        }

        // 1e. Pilot Jocuri AI (Control Ecran cu Viziune)
        item {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("game_pilot_settings_card"),
                strongBorder = gamePilotState.isRunning
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.SportsEsports, contentDescription = null, tint = colors.accent)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Pilot Jocuri AI (Ecran Live)",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                    }
                    StatusPill(
                        label = when {
                            gamePilotState.isRunning && gamePilotState.isPaused -> "PAUZĂ"
                            gamePilotState.isRunning -> "ACTIV"
                            else -> "OPRIT"
                        },
                        dotColor = when {
                            gamePilotState.isRunning && !gamePilotState.isPaused -> colors.statusOnline
                            gamePilotState.isRunning -> colors.statusWarning
                            else -> colors.textMuted
                        },
                        pulsing = gamePilotState.isRunning && !gamePilotState.isPaused
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Capturează ecranul real prin Accessibility (Android 11+), îl trimite la AI cu viziune (Gemini Vision sau fallback vision configurat) și execută atingeri/glisări automate în jocul ales de pe telefon.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Optim pentru: jocuri puzzle, turn-based, cărți, merge, idle și trivia. Jocurile ultra-rapide (shootere/racing) nu pot fi jucate fluid din cauza latenței AI. Plățile, Google Play, Setările și parolele sunt blocate automat.",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.accent
                )
                if (gamePilotState.isRunning) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "${gamePilotState.targetAppLabel} • ${gamePilotState.movesCount} mișcări • ${gamePilotState.engineLabel}: ${gamePilotState.lastMoveReason}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.statusOnline
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            if (gamePilotState.isRunning) viewModel.stopGamePilot()
                            else viewModel.queueGamePilotCurrentScreen()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("game_pilot_toggle_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (gamePilotState.isRunning) colors.statusError else colors.accent
                        )
                    ) {
                        Text(
                            text = if (gamePilotState.isRunning) "Oprește Pilotul AI" else "Pornește pe ecranul activ",
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            }
        }

        // 1c. Aplicații detectate pe telefon (control local offline)
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Apps, contentDescription = null, tint = colors.accent)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Aplicații detectate (${installedApps.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                    }
                    TextButton(onClick = { viewModel.refreshInstalledApps() }) {
                        Text("Actualizează", color = colors.accent)
                    }
                }
                Text(
                    text = "JARVIS poate deschide oricare din aceste aplicații (spune „Deschide [nume]” sau „Pornește [nume]” — merge și fără internet!).",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                if (installedApps.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = installedApps.take(12).joinToString(" • ") { it.label } +
                            if (installedApps.size > 12) " …" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.accent
                    )
                }
            }
        }

        // 2. Personalizare utilizator & Temă
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Personalizare & Temă", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = userNameDraft,
                    onValueChange = { userNameDraft = it },
                    label = { Text("Cum să îți spună JARVIS?") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accent,
                        unfocusedBorderColor = colors.glassBorder,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    ),
                    trailingIcon = {
                        TextButton(onClick = { viewModel.setUserName(userNameDraft) }) {
                            Text("OK", color = colors.accent)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text("Paletă futuristă", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    JarvisAccentTheme.entries.forEach { theme ->
                        val active = settings.accentTheme == theme
                        Surface(
                            onClick = { viewModel.setAccentTheme(theme) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) theme.primary.copy(alpha = 0.22f) else colors.glassSurfaceSubtle,
                            border = BorderStroke(
                                width = if (active) 2.dp else 1.dp,
                                color = if (active) theme.primary else colors.glassBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 52.dp)
                                .testTag("theme_${theme.id.lowercase()}")
                        ) {
                            Column(
                                modifier = Modifier.padding(6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(theme.primary)
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = theme.displayName.split(" ").first(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textPrimary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                SwitchSettingRow(
                    title = "Optimizare dispozitiv slab",
                    subtitle = "Reduce animațiile și efectele luminoase pentru fluiditate și baterie.",
                    checked = settings.reduceAnimations,
                    onCheckedChange = viewModel::setReduceAnimations,
                    testTag = "toggle_reduce_animations"
                )
            }
        }

        // 3. Setări Voce (TTS & Conversație continuă)
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Voce Românească (TTS & Microfon)", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                Spacer(modifier = Modifier.height(6.dp))
                if (romanianVoice == false) {
                    Text(
                        text = "Atenție: Pachetul vocal ro-RO nu pare instalat pe acest telefon. Îl poți descărca gratuit din setările Text-to-Speech Android.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.statusWarning
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }
                SwitchSettingRow(
                    title = "Răspunsuri rostite cu voce",
                    subtitle = "JARVIS citește răspunsurile în limba română.",
                    checked = settings.ttsEnabled,
                    onCheckedChange = viewModel::setTtsEnabled,
                    testTag = "toggle_tts"
                )
                SwitchSettingRow(
                    title = "Conversație vocală continuă",
                    subtitle = "Repornește automat ascultarea după ce JARVIS termină de vorbit.",
                    checked = settings.continuousVoice,
                    onCheckedChange = viewModel::setContinuousVoice,
                    testTag = "toggle_continuous_voice"
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Viteză vorbire: ${String.format("%.2fx", settings.ttsSpeechRate)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary
                )
                Slider(
                    value = settings.ttsSpeechRate,
                    onValueChange = viewModel::setTtsSpeechRate,
                    valueRange = 0.7f..1.5f,
                    colors = SliderDefaults.colors(thumbColor = colors.accent, activeTrackColor = colors.accent)
                )
                Text(
                    text = "Ton voce: ${String.format("%.2f", settings.ttsPitch)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary
                )
                Slider(
                    value = settings.ttsPitch,
                    onValueChange = viewModel::setTtsPitch,
                    valueRange = 0.75f..1.35f,
                    colors = SliderDefaults.colors(thumbColor = colors.accent, activeTrackColor = colors.accent)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { viewModel.speakTestVoice() },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("test_voice_button"),
                        border = BorderStroke(1.dp, colors.glassBorder)
                    ) {
                        Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Testează vocea", color = colors.textPrimary)
                    }
                    OutlinedButton(
                        onClick = { PhoneActions.openTtsSettings(context) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        border = BorderStroke(1.dp, colors.glassBorder)
                    ) {
                        Text("Pachet ro-RO", color = colors.accent)
                    }
                }
            }
        }

        // 4. Wake-Word ("Vasea") & Sherpa-ONNX
        item {
            GlassCard(modifier = Modifier.fillMaxWidth(), strongBorder = wakeRunning) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Wake-Word Local („Vasea”)", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    StatusPill(
                        label = if (wakeRunning) "ACTIV" else "OPRIT",
                        dotColor = if (wakeRunning) colors.statusOnline else colors.textMuted,
                        pulsing = wakeRunning
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                SwitchSettingRow(
                    title = "Activează cuvântul de trezire",
                    subtitle = "JARVIS reacționează la rostirea frazei configurate.",
                    checked = settings.wakeWordEnabled,
                    onCheckedChange = viewModel::setWakeWordEnabled,
                    testTag = "toggle_wake_word"
                )
                SwitchSettingRow(
                    title = "Ascultare în fundal (serviciu activ)",
                    subtitle = "Afișează permanent o notificare cu buton de oprire.",
                    checked = wakeRunning,
                    onCheckedChange = { enable ->
                        when {
                            !enable -> {
                                pendingStartWakeAfterNotif = false
                                viewModel.setBackgroundListening(false, hasMicPermission)
                            }
                            !hasMicPermission -> {
                                runCatching { micLauncher.launch(Manifest.permission.RECORD_AUDIO) }
                                    .onFailure {
                                        viewModel.showStatusMessage("Nu am putut cere permisiunea de microfon: ${it.localizedMessage}")
                                    }
                            }
                            !hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                                pendingStartWakeAfterNotif = true
                                runCatching { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                                    .onFailure {
                                        pendingStartWakeAfterNotif = false
                                        viewModel.setBackgroundListening(true, hasMicPermission = true)
                                    }
                            }
                            else -> {
                                viewModel.setBackgroundListening(true, hasMicPermission = true)
                            }
                        }
                    },
                    testTag = "toggle_background_listening"
                )
                if (!wakeLastError.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = colors.statusError.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, colors.statusError.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = wakeLastError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.statusError,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = wakePhraseDraft,
                    onValueChange = { wakePhraseDraft = it },
                    label = { Text("Frază wake-word") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accent,
                        unfocusedBorderColor = colors.glassBorder,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    ),
                    trailingIcon = {
                        TextButton(onClick = { viewModel.setWakeWordPhrase(wakePhraseDraft) }) {
                            Text("Salvează", color = colors.accent)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                if (wakeRunning && wakeLastHeard.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Ultima captare: „$wakeLastHeard”",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.accent
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.glassSurfaceSubtle,
                    border = BorderStroke(1.dp, colors.glassBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "Stare motor sherpa-onnx",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.accent
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = sherpaStatus.summaryRo,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                runCatching { sherpaFilePicker.launch(arrayOf("*/*")) }
                                    .onFailure { viewModel.showStatusMessage("Nu am putut deschide selectorul de fișiere.") }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("import_sherpa_model_button"),
                            border = BorderStroke(1.dp, colors.glassBorder)
                        ) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Importă fișier model (.onnx / .txt)", color = colors.textPrimary)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        Icons.Rounded.BatteryAlert,
                        contentDescription = null,
                        tint = colors.statusWarning,
                        modifier = Modifier.size(18.dp).padding(top = 2.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Restricții Android: sistemele Android 11+ pot opri microfonul în fundal pentru economisirea bateriei și afișează obligatoriu indicatorul verde de microfon în bara de stare.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                TextButton(
                    onClick = { PhoneActions.openBatteryOptimizationSettings(context) },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Deschide optimizarea bateriei Android", color = colors.accent)
                }
            }
        }

        // 5. Management Permisiuni
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Security, contentDescription = null, tint = colors.accent)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Management Permisiuni", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                }
                Spacer(modifier = Modifier.height(8.dp))
                PermissionRow(
                    name = "Cameră",
                    reason = "Mod Cameră Live (stil Gemini Live) pentru vedere și analiză în timp real.",
                    granted = hasCameraPermission,
                    onAction = {
                        if (hasCameraPermission) {
                            PhoneActions.openAppPermissionSettings(context)
                        } else {
                            runCatching { cameraLauncher.launch(Manifest.permission.CAMERA) }
                                .onFailure { viewModel.showStatusMessage("Nu am putut cere permisiunea pentru cameră.") }
                        }
                    }
                )
                PermissionRow(
                    name = "Microfon",
                    reason = "Comenzi vocale și cuvânt de activare „Vasea”.",
                    granted = hasMicPermission,
                    onAction = {
                        if (hasMicPermission) {
                            PhoneActions.openAppPermissionSettings(context)
                        } else {
                            runCatching { micLauncher.launch(Manifest.permission.RECORD_AUDIO) }
                                .onFailure { viewModel.showStatusMessage("Nu am putut cere permisiunea pentru microfon.") }
                        }
                    }
                )
                PermissionRow(
                    name = "Contacte (doar citire)",
                    reason = "Căutare după numele original (nu modificăm agenda).",
                    granted = hasContactsPermission,
                    onAction = {
                        if (hasContactsPermission) {
                            PhoneActions.openAppPermissionSettings(context)
                        } else {
                            runCatching { contactsLauncher.launch(Manifest.permission.READ_CONTACTS) }
                                .onFailure { viewModel.showStatusMessage("Nu am putut cere permisiunea pentru contacte.") }
                        }
                    }
                )
                PermissionRow(
                    name = "Notificări",
                    reason = "Mementouri locale și indicator serviciu wake-word.",
                    granted = hasNotifPermission,
                    onAction = {
                        if (hasNotifPermission || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                            PhoneActions.openAppPermissionSettings(context)
                        } else {
                            pendingStartWakeAfterNotif = false
                            runCatching { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                                .onFailure { viewModel.showStatusMessage("Nu am putut cere permisiunea pentru notificări.") }
                        }
                    }
                )
            }
        }

        // 6. Istoric Conversații
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Istoric conversații", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "$messageCount mesaje salvate local pe dispozitiv.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { showClearDialog = true },
                    enabled = messageCount > 0,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("clear_history_button"),
                    border = BorderStroke(1.dp, colors.statusError.copy(alpha = 0.6f))
                ) {
                    Icon(
                        Icons.Rounded.DeleteForever,
                        contentDescription = null,
                        tint = colors.statusError,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Șterge istoricul conversațiilor", color = colors.statusError)
                }
            }
        }

        // 7. Despre JARVIS
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("Despre JARVIS", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Versiunea 2.7 • Asistent personal nativ Android (Kotlin + Jetpack Compose).\n\nStudio Imagini AI Gratuit (fără Gemini & fără Blaze): generează imagini din text sau remix-uri din Galerie folosind motoare gratuite non-Gemini cu rezervă automată: Pollinations Flux, Pollinations Turbo și AI Horde (Stable Diffusion). Include traducere/optimizare automată a promptului din română în engleză, stiluri (Fotorealist, Cyberpunk, Anime, 3D, Schiță, Logo HUD), formate (1:1, 16:9, 9:16), salvare directă în Pictures/JARVIS, distribuire și comenzi vocale („creează o imagine cu ...”, „desenează ...”).\nFotografii & Selfie-uri reale: spune-i „fă o poză” sau „fă un selfie” (ori apasă butonul Foto din Cameră Live / Unelte → Poză / Selfie). Declanșează cu numărătoare 3-2-1, efect flash, salvare reală în Galerie și acțiuni rapide Galerie / Trimite / Analizează cu AI.\nSystem Prompt Avansat & Reparație Vision: personalitate JARVIS mai naturală în română impecabilă, conștientizare live a datei/orei, reguli anti-halucinație, format prietenos cu vocea și fix ThinkingLevel pentru gemini-4-hydrogen.\nDeschide ORICE (fără permisiuni abuzive): aplicații, jocuri (potrivire fuzzy RO/EN), 30+ secțiuni Setări Android, Descărcări, Alarme, Cameră Foto/Video, Manager Fișiere, ecranele interne JARVIS, site-uri populare sau căutare Google / Play Store.\nAgent Autonom AI (Fă ORICE) & Rutine Multi-Pas: vezi ecranul real prin Android AccessibilityService + AI cu viziune și execuție automată cu bară plutitoare PAUZĂ / STOP și blocare pentru aplicații bancare și parole.\nCentru de Comandă / Unelte: lanternă ON/OFF/Blitz SOS/Stroboscop, volum/media, Briefing, Diagnostic, Busolă HUD, Nivelă, Luminometru, Pomodoro, Cronometru, Parole/PIN, Bacșiș/Reduceri, Cod Morse, Base64, Clipboard vocal, 8-Ball, glume, curiozități și citate offline.\nPanou de Farse & Apel Privat (#31#): replici proprii sincronizate cu bara plutitoare TTS peste apel, modificator voce, apel fals, 8 efecte audio/vibrație, Notificare Fantomă și 5 ecrane glumă.\nMotor AI principal: Google Gemini (Firebase AI Logic + App Check + Google Search) + Fallback non-Gemini (Pollinations AI, Groq, OpenRouter, Ollama/Custom, Wikipedia RO).\nSecuritate: Autentificare biometrică / amprentă și jurnal local crash.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Ștergi istoricul?", color = colors.textPrimary) },
            text = {
                Text(
                    "Toate cele $messageCount mesaje vor fi șterse definitiv din memoria locală a telefonului.",
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearDialog = false
                        if (settings.biometricLockEnabled && activity != null) {
                            BiometricAuthHelper.promptAuthentication(
                                activity = activity,
                                title = "Șterge istoricul conversațiilor",
                                subtitle = "Confirmă cu amprenta pentru a șterge definitiv mesajele.",
                                onSuccess = { viewModel.clearHistory() },
                                onCancelOrError = { viewModel.showStatusMessage(it) }
                            )
                        } else {
                            viewModel.clearHistory()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.statusError)
                ) {
                    Text("Șterge", color = MaterialTheme.colorScheme.onError)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("Anulează", color = colors.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun SwitchSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    val colors = JarvisTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = colors.accent
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun PermissionRow(
    name: String,
    reason: String,
    granted: Boolean,
    onAction: () -> Unit
) {
    val colors = JarvisTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
            Text(reason, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        }
        Spacer(modifier = Modifier.width(8.dp))
        OutlinedButton(
            onClick = onAction,
            modifier = Modifier.heightIn(min = 48.dp),
            border = BorderStroke(1.dp, if (granted) colors.statusOnline else colors.accent)
        ) {
            Text(
                text = if (granted) "Gestionează" else "Acordă",
                color = if (granted) colors.statusOnline else colors.accent,
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}
