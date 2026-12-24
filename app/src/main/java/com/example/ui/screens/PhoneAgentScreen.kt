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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.RoutineCatalog
import com.example.data.RoutineStep
import com.example.data.RoutineStepType
import com.example.ui.JarvisViewModel
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.JarvisTokens

@Composable
fun PhoneAgentScreen(
    viewModel: JarvisViewModel,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = JarvisTokens.colors
    val agentState by viewModel.phoneAgentState.collectAsStateWithLifecycle()
    val savedRoutines by viewModel.customRoutines.collectAsStateWithLifecycle()
    val accConnected by viewModel.accessibilityConnected.collectAsStateWithLifecycle()

    var goalInput by remember { mutableStateOf("") }
    var agentError by remember { mutableStateOf<String?>(null) }

    // Builder rutină custom
    var newRoutineName by remember { mutableStateOf("") }
    var stepParamText by remember { mutableStateOf("") }
    val draftSteps = remember { mutableStateListOf<RoutineStep>() }

    BackHandler { onClose() }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = colors.accent,
        unfocusedBorderColor = colors.glassBorder,
        focusedTextColor = colors.textPrimary,
        unfocusedTextColor = colors.textPrimary,
        focusedContainerColor = colors.glassSurfaceSubtle,
        unfocusedContainerColor = colors.glassSurfaceSubtle,
        cursorColor = colors.accent
    )

    val allRoutines = remember(savedRoutines) { savedRoutines + RoutineCatalog.starterRoutines }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(colors.backdropTop, colors.backdropBottom)))
            .testTag("phone_agent_screen")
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
                    Icon(Icons.Rounded.SmartToy, contentDescription = null, tint = colors.accent, modifier = Modifier.size(28.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text("Agent Autonom AI", style = MaterialTheme.typography.headlineSmall, color = colors.textPrimary)
                        Text("Controlează telefonul pas cu pas • Rutine multi-pas", style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
                    }
                }
                Surface(
                    onClick = onClose,
                    shape = CircleShape,
                    color = colors.glassSurface,
                    border = BorderStroke(1.dp, colors.glassBorder),
                    modifier = Modifier.size(48.dp).testTag("close_phone_agent_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Close, contentDescription = "Închide Agentul AI", tint = colors.textPrimary)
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
                // 1. Agent Autonom AI — Obiectiv liber
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth(), strongBorder = true) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Spune-i orice obiectiv", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                            StatusPill(
                                label = when {
                                    agentState.isRunning && agentState.isPaused -> "PAUZĂ"
                                    agentState.isRunning -> "ACTIV #${agentState.stepCount}"
                                    accConnected -> "GATA"
                                    else -> "FĂRĂ ACC"
                                },
                                dotColor = when {
                                    agentState.isRunning -> colors.statusOnline
                                    accConnected -> colors.accent
                                    else -> colors.statusWarning
                                },
                                pulsing = agentState.isRunning && !agentState.isPaused
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "JARVIS vede ecranul real, deschide aplicații, apasă butoane, scrie text și derulează până termină sarcina (max 25 pași). Parolele și aplicațiile bancare sunt blocate.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        // Exemple rapide
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            listOf(
                                "Deschide YouTube și caută muzică de relaxare",
                                "Deschide Chrome și caută știri România",
                                "Intră în Setări și deschide Afișaj",
                                "Fă o captură de ecran",
                                "Deschide Maps și caută cea mai apropiată cafenea"
                            ).forEach { preset ->
                                Surface(
                                    onClick = { goalInput = preset; agentError = null },
                                    shape = RoundedCornerShape(50),
                                    color = colors.glassSurfaceSubtle,
                                    border = BorderStroke(1.dp, colors.glassBorder),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
                                        Text(preset.take(32) + if (preset.length > 32) "…" else "", style = MaterialTheme.typography.labelMedium, color = colors.textPrimary)
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = goalInput,
                            onValueChange = { goalInput = it; agentError = null },
                            label = { Text("Ce vrei să facă JARVIS pe telefon?") },
                            maxLines = 3,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth().testTag("phone_agent_goal_input")
                        )

                        agentError?.let { err ->
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(err, style = MaterialTheme.typography.bodySmall, color = colors.statusError)
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        if (agentState.isRunning) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { viewModel.togglePhoneAgentPause() },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                    border = BorderStroke(1.dp, colors.accent)
                                ) {
                                    Icon(if (agentState.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, contentDescription = null, tint = colors.accent, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (agentState.isPaused) "Continuă" else "Pauză", color = colors.accent)
                                }
                                Button(
                                    onClick = { viewModel.stopPhoneAgent() },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.statusError)
                                ) {
                                    Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("STOP Agent", color = MaterialTheme.colorScheme.onPrimary)
                                }
                            }
                        } else {
                            Button(
                                onClick = {
                                    val g = goalInput.trim()
                                    if (g.isBlank()) {
                                        agentError = "Scrie un obiectiv mai sus (sau alege un exemplu)."
                                        return@Button
                                    }
                                    val res = viewModel.startPhoneAgentDirect(g)
                                    res.onSuccess {
                                        agentError = null
                                        viewModel.showStatusMessage(it)
                                    }.onFailure {
                                        agentError = it.localizedMessage
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("launch_phone_agent_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.accent)
                            ) {
                                Icon(Icons.Rounded.RocketLaunch, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Pornește Agentul Autonom", color = MaterialTheme.colorScheme.onPrimary)
                            }
                        }

                        if (!accConnected) {
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedButton(
                                onClick = { viewModel.openAccessibilitySettings() },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                border = BorderStroke(1.dp, colors.statusWarning.copy(alpha = 0.7f))
                            ) {
                                Text("Activează Accessibility pentru control complet", color = colors.statusWarning)
                            }
                        }

                        if (agentState.historyLog.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text("Jurnal acțiuni live:", style = MaterialTheme.typography.labelLarge, color = colors.accent)
                            Spacer(modifier = Modifier.height(4.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                agentState.historyLog.take(6).forEach { entry ->
                                    Text("• $entry", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                                }
                            }
                        }
                    }
                }

                // 2. Rutine / Scenarii Multi-Pas
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text("Rutine Multi-Pas (${allRoutines.size})", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Lansează mai multe acțiuni dintr-un singur tap sau prin voce (ex: „rulează rutina Mod Concentrare”).",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            allRoutines.forEach { routine ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { viewModel.runRoutine(routine) },
                                        modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                                        border = BorderStroke(1.dp, if (routine.isCustom) colors.accent.copy(alpha = 0.75f) else colors.glassBorder)
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = colors.accent, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(routine.name, style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                                            Text(
                                                text = routine.steps.joinToString(" → ") { it.type.labelRo.take(18) },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.textSecondary
                                            )
                                        }
                                    }
                                    if (routine.isCustom) {
                                        IconButton(onClick = { viewModel.deleteCustomRoutine(routine.id) }) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "Șterge rutina ${routine.name}", tint = colors.statusError)
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        // Constructor de rutină nouă
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = colors.glassSurfaceSubtle,
                            border = BorderStroke(1.dp, colors.glassBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("Creează propria rutină", style = MaterialTheme.typography.labelLarge, color = colors.accent)
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = newRoutineName,
                                    onValueChange = { newRoutineName = it },
                                    label = { Text("Nume rutină (ex: Mod Gaming)") },
                                    singleLine = true,
                                    colors = fieldColors,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = stepParamText,
                                    onValueChange = { stepParamText = it },
                                    label = { Text("Parametru opțional (mesaj vocal / aplicație / obiectiv AI)") },
                                    singleLine = true,
                                    colors = fieldColors,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.horizontalScroll(rememberScrollState())
                                ) {
                                    RoutineStepType.entries.forEach { st ->
                                        OutlinedButton(
                                            onClick = {
                                                val p = if (st in listOf(RoutineStepType.SPEAK_TEXT, RoutineStepType.OPEN_APP, RoutineStepType.RUN_AGENT)) {
                                                    stepParamText.trim()
                                                } else ""
                                                if (st in listOf(RoutineStepType.SPEAK_TEXT, RoutineStepType.OPEN_APP, RoutineStepType.RUN_AGENT) && p.isBlank()) {
                                                    viewModel.showStatusMessage("Completează parametrul de sus pentru „${st.labelRo}”.")
                                                } else {
                                                    draftSteps.add(RoutineStep(st, p))
                                                    if (p.isNotBlank()) stepParamText = ""
                                                }
                                            },
                                            modifier = Modifier.heightIn(min = 48.dp),
                                            border = BorderStroke(1.dp, colors.glassBorder)
                                        ) {
                                            Text("+ ${st.labelRo.take(18)}", style = MaterialTheme.typography.labelSmall, color = colors.textPrimary)
                                        }
                                    }
                                }
                                if (draftSteps.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "Pași selectați: " + draftSteps.joinToString(" → ") {
                                            if (it.param.isNotBlank()) "${it.type.labelRo} (${it.param.take(14)})" else it.type.labelRo
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.statusOnline
                                    )
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Button(
                                    onClick = {
                                        if (newRoutineName.isNotBlank() && draftSteps.isNotEmpty()) {
                                            viewModel.addCustomRoutine(newRoutineName.trim(), draftSteps.toList())
                                            viewModel.showStatusMessage("Am salvat rutina „${newRoutineName.trim()}”!")
                                            newRoutineName = ""
                                            draftSteps.clear()
                                        }
                                    },
                                    enabled = newRoutineName.isNotBlank() && draftSteps.isNotEmpty(),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent)
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Salvează rutina", color = MaterialTheme.colorScheme.onPrimary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
