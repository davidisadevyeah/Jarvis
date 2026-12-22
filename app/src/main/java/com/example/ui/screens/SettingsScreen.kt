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
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.UploadFile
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.AiConnectionStatus
import com.example.system.PhoneActions
import com.example.ui.JarvisViewModel
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.JarvisAccentTheme
import com.example.ui.theme.JarvisTokens

@Composable
fun SettingsScreen(
    viewModel: JarvisViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val colors = JarvisTokens.colors

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val connectionStatus by viewModel.connectionStatus.collectAsStateWithLifecycle()
    val connectionDetail by viewModel.connectionDetail.collectAsStateWithLifecycle()
    val messageCount by viewModel.messageCount.collectAsStateWithLifecycle()
    val romanianVoice by viewModel.romanianVoiceAvailable.collectAsStateWithLifecycle()
    val wakeRunning by viewModel.wakeServiceRunning.collectAsStateWithLifecycle()
    val wakeLastHeard by viewModel.wakeLastHeard.collectAsStateWithLifecycle()
    val sherpaStatus by viewModel.sherpaStatus.collectAsStateWithLifecycle()
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
    val accessibilityConnected by viewModel.accessibilityConnected.collectAsStateWithLifecycle()
    var accessibilityEnabled by remember { mutableStateOf(viewModel.isAccessibilityEnabled()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        accessibilityEnabled = viewModel.isAccessibilityEnabled()
    }
    val isAccessibilityActive = accessibilityConnected || accessibilityEnabled
    val diagnostics = remember(connectionStatus) { viewModel.readAppCheckDiagnostics() }
    var copiedToken by remember { mutableStateOf(false) }

    var showClearDialog by remember { mutableStateOf(false) }
    var wakePhraseDraft by remember(settings.wakeWordPhrase) { mutableStateOf(settings.wakeWordPhrase) }
    var userNameDraft by remember(settings.userName) { mutableStateOf(settings.userName) }

    val hasMicPermission = ContextCompat.checkSelfPermission(
        context, Manifest.permission.RECORD_AUDIO
    ) == PackageManager.PERMISSION_GRANTED
    val hasContactsPermission = ContextCompat.checkSelfPermission(
        context, Manifest.permission.READ_CONTACTS
    ) == PackageManager.PERMISSION_GRANTED
    val hasNotifPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(
            context, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED

    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.setBackgroundListening(true, hasMicPermission = true)
    }

    val contactsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { viewModel.refreshContactsIfPermitted() }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {}

    // SAF OpenDocument pentru importarea fișierelor de model sherpa-onnx (zero permisiuni largi de stocare!)
    val sherpaFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            var fileName = "model.onnx"
            context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (c.moveToFirst() && nameIdx >= 0) fileName = c.getString(nameIdx)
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

        // 1b. Control Complet Telefon (Accessibility)
        item {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("accessibility_settings_card"),
                strongBorder = isAccessibilityActive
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
                        label = if (isAccessibilityActive) "ACTIV" else "INACTIV",
                        dotColor = if (isAccessibilityActive) colors.statusOnline else colors.statusWarning,
                        pulsing = isAccessibilityActive
                    )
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
                        text = "Activează / Gestionează Accessibility",
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Pe Android / Samsung: Setări → Accesibilitate → Aplicații instalate → JARVIS → Activ.",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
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
                        if (enable && !hasMicPermission) {
                            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        } else {
                            viewModel.setBackgroundListening(enable, hasMicPermission)
                        }
                    },
                    testTag = "toggle_background_listening"
                )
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
                            onClick = { sherpaFilePicker.launch(arrayOf("*/*")) },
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
                    name = "Microfon",
                    reason = "Comenzi vocale și cuvânt de activare „Vasea”.",
                    granted = hasMicPermission,
                    onAction = {
                        if (hasMicPermission) PhoneActions.openAppPermissionSettings(context)
                        else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                )
                PermissionRow(
                    name = "Contacte (doar citire)",
                    reason = "Căutare după numele original (nu modificăm agenda).",
                    granted = hasContactsPermission,
                    onAction = {
                        if (hasContactsPermission) PhoneActions.openAppPermissionSettings(context)
                        else contactsLauncher.launch(Manifest.permission.READ_CONTACTS)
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
                            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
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
                    text = "Versiunea 1.3 • Asistent personal nativ Android (Kotlin + Jetpack Compose).\n\nMotor AI: Google Gemini securizat prin Firebase AI Logic și App Check (fără chei API în APK).\nStocare locală: Room Database și DataStore.\nControl telefon: Android AccessibilityService (doar la comandă explicită, parolele sunt blocate).\n\nFuncții care necesită configurare suplimentară opțională:\n• Serviciul Accessibility: se activează manual din Setări → Accesibilitate → Aplicații instalate → JARVIS.\n• Motorul nativ sherpa-onnx KWS: necesită includerea bibliotecii native libsherpa-onnx-jni.so și a fișierelor de model Zipformer KWS (encoder/decoder/joiner.onnx, tokens.txt) în build.\n• Pachetul vocal românesc ro-RO: dacă lipsește pe dispozitiv, se descarcă gratuit din Setările TTS Android.",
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
                        viewModel.clearHistory()
                        showClearDialog = false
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
