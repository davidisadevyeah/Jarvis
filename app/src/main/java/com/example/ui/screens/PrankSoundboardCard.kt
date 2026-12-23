package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeUp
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.PrankCatalog
import com.example.data.PrankLineItem
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.JarvisTokens
import kotlin.random.Random

@Composable
fun PrankSoundboardCard(
    customLines: List<PrankLineItem>,
    selectedVoicePresetId: String,
    customInputText: String,
    onCustomInputChange: (String) -> Unit,
    useCountdown321: Boolean,
    onSelectVoicePreset: (String) -> Unit,
    onAddCustomLine: (label: String, text: String, category: String) -> Unit,
    onDeleteCustomLine: (id: String) -> Unit,
    onSpeakLine: (text: String) -> Unit,
    onSpeakWithCountdown: (text: String) -> Unit,
    onStopVoice: () -> Unit,
    onStatusMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = JarvisTokens.colors
    var selectedCategory by remember { mutableStateOf(PrankCatalog.CAT_ALL) }
    var newLineLabel by remember { mutableStateOf("") }
    var newLineCategory by remember { mutableStateOf(PrankCatalog.CAT_FUNNY) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = colors.accent,
        unfocusedBorderColor = colors.glassBorder,
        focusedTextColor = colors.textPrimary,
        unfocusedTextColor = colors.textPrimary,
        focusedContainerColor = colors.glassSurfaceSubtle,
        unfocusedContainerColor = colors.glassSurfaceSubtle,
        cursorColor = colors.accent
    )

    val allLines = remember(customLines) {
        customLines + PrankCatalog.builtInLines
    }

    val visibleLines = remember(allLines, selectedCategory) {
        when (selectedCategory) {
            PrankCatalog.CAT_ALL -> allLines
            PrankCatalog.CAT_CUSTOM -> allLines.filter { it.isCustom }
            else -> allLines.filter { it.category == selectedCategory }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Modificator de Voce TTS
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            val activePreset = PrankCatalog.presetById(selectedVoicePresetId)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = colors.accent)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Modificator Voce TTS", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                }
                StatusPill(label = activePreset.label, dotColor = colors.accent)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Se aplică instant la toate replicile din Panou și din Mini-bara plutitoare peste apel.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                PrankCatalog.voicePresets.forEach { preset ->
                    val active = preset.id == selectedVoicePresetId
                    Surface(
                        onClick = {
                            onSelectVoicePreset(preset.id)
                            onSpeakLine("Mod voce: ${preset.label}.")
                        },
                        shape = RoundedCornerShape(50),
                        color = if (active) colors.accent.copy(alpha = 0.22f) else colors.glassSurfaceSubtle,
                        border = BorderStroke(1.dp, if (active) colors.accent else colors.glassBorder),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("voice_preset_${preset.id}")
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
        }

        // Adaugă & Salvează Replici Proprii + Soundboard Categorizat
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, tint = colors.accent)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text("Replici Vocale (${allLines.size})", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        Text(
                            text = "${customLines.size} salvate de tine • apar și în bara plutitoare",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        onClick = {
                            val pool = visibleLines.ifEmpty { allLines }
                            if (pool.isNotEmpty()) {
                                val pick = pool[Random.nextInt(pool.size)]
                                onSpeakLine(pick.text)
                                onStatusMessage("Replică surpriză: ${pick.label}")
                            }
                        },
                        shape = CircleShape,
                        color = colors.accent.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("random_prank_line_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Shuffle, contentDescription = "Replică surpriză", tint = colors.accent, modifier = Modifier.size(20.dp))
                        }
                    }
                    Surface(
                        onClick = onStopVoice,
                        shape = CircleShape,
                        color = colors.glassSurfaceSubtle,
                        border = BorderStroke(1.dp, colors.glassBorder),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Stop, contentDescription = "Oprește vocea", tint = colors.statusError, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Formular pentru adăugare replici proprii
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.glassSurfaceSubtle,
                border = BorderStroke(1.dp, colors.glassBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = "Adaugă replica ta proprie",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.accent
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = newLineLabel,
                        onValueChange = { newLineLabel = it },
                        label = { Text("Titlu scurt (ex: Gluma lui Mihai)") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_line_label_input")
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = customInputText,
                        onValueChange = onCustomInputChange,
                        label = { Text("Textul rostit de JARVIS") },
                        maxLines = 3,
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_line_text_input")
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        PrankCatalog.editableCategories.forEach { cat ->
                            val selected = newLineCategory == cat
                            Surface(
                                onClick = { newLineCategory = cat },
                                shape = RoundedCornerShape(50),
                                color = if (selected) colors.accent.copy(alpha = 0.22f) else colors.glassSurface,
                                border = BorderStroke(1.dp, if (selected) colors.accent else colors.glassBorder),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = cat,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) colors.accent else colors.textPrimary
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val text = customInputText.trim()
                                if (text.isNotBlank()) {
                                    onAddCustomLine(newLineLabel, text, newLineCategory)
                                    val savedLabel = newLineLabel.trim().ifBlank { text.take(18) }
                                    newLineLabel = ""
                                    onCustomInputChange("")
                                    selectedCategory = PrankCatalog.CAT_CUSTOM
                                    onStatusMessage("Am salvat replica „$savedLabel” (apare și în bara plutitoare)!")
                                }
                            },
                            enabled = customInputText.isNotBlank(),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("save_custom_line_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.accent)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Salvează", color = MaterialTheme.colorScheme.onPrimary)
                        }
                        OutlinedButton(
                            onClick = {
                                val text = customInputText.trim()
                                if (text.isNotBlank()) {
                                    onSpeakWithCountdown(text)
                                }
                            },
                            enabled = customInputText.isNotBlank(),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.7f))
                        ) {
                            Icon(Icons.Rounded.VolumeUp, contentDescription = null, tint = colors.accent, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (useCountdown321) "Redă 3-2-1" else "Redă",
                                color = colors.accent
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Filtre categorii
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                PrankCatalog.filterCategories.forEach { cat ->
                    val countLabel = if (cat == PrankCatalog.CAT_CUSTOM) "$cat (${customLines.size})" else cat
                    val active = selectedCategory == cat
                    Surface(
                        onClick = { selectedCategory = cat },
                        shape = RoundedCornerShape(50),
                        color = if (active) colors.accent.copy(alpha = 0.22f) else colors.glassSurfaceSubtle,
                        border = BorderStroke(1.dp, if (active) colors.accent else colors.glassBorder),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = countLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) colors.accent else colors.textPrimary
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (visibleLines.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.glassSurfaceSubtle,
                    border = BorderStroke(1.dp, colors.glassBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Nu ai adăugat încă replici proprii. Scrie una mai sus și apasă „Salvează” — va rămâne salvată mereu și apare prima în bara plutitoare peste apel!",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    visibleLines.forEach { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onSpeakLine(item.text) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 52.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (item.isCustom) colors.accent.copy(alpha = 0.7f) else colors.glassBorder
                                )
                            ) {
                                Icon(
                                    imageVector = if (item.isCustom) Icons.Rounded.Star else Icons.Rounded.VolumeUp,
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${item.label} • ${item.category}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (item.isCustom) colors.accent else colors.textSecondary
                                    )
                                    Text(
                                        text = item.text,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textPrimary
                                    )
                                }
                            }
                            if (item.isCustom) {
                                IconButton(
                                    onClick = {
                                        onDeleteCustomLine(item.id)
                                        onStatusMessage("Am șters replica „${item.label}”.")
                                    },
                                    modifier = Modifier.testTag("delete_custom_line_${item.id}")
                                ) {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        contentDescription = "Șterge replica ${item.label}",
                                        tint = colors.statusError
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
