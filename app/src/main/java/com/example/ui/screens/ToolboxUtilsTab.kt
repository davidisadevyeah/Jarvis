package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.system.LocalUtilities
import com.example.system.ToolboxHelpers
import com.example.ui.components.GlassCard
import com.example.ui.theme.JarvisTokens

@Composable
fun ToolboxUtilsTab(
    onSpeak: (String) -> Unit,
    onStatusMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = JarvisTokens.colors

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = colors.accent,
        unfocusedBorderColor = colors.glassBorder,
        focusedTextColor = colors.textPrimary,
        unfocusedTextColor = colors.textPrimary,
        focusedContainerColor = colors.glassSurfaceSubtle,
        unfocusedContainerColor = colors.glassSurfaceSubtle,
        cursorColor = colors.accent
    )

    // Parolă / PIN
    var generatedSecret by remember { mutableStateOf(LocalUtilities.generateSecurePassword(16)) }

    // Bacșiș / Reduceri
    var billText by remember { mutableStateOf("100") }
    var percentText by remember { mutableStateOf("10") }
    var peopleCount by remember { mutableIntStateOf(2) }
    var calcOutput by remember { mutableStateOf("") }

    // Text / Morse / Base64
    var toolText by remember { mutableStateOf("SOS") }
    var textResult by remember { mutableStateOf("") }
    var morseTorchRunning by remember { mutableStateOf(false) }

    // Decizii & Distracție
    var pickerInput by remember { mutableStateOf("Pizza, Burger, Paste, Sushi") }
    var funOutput by remember { mutableStateOf("") }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Generator Parolă & PIN + Copiază
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Key, contentDescription = null, tint = colors.accent)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Parole & PIN Sigure", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = generatedSecret,
                style = MaterialTheme.typography.titleMedium,
                fontFamily = FontFamily.Monospace,
                color = colors.accent
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { generatedSecret = LocalUtilities.generateSecurePassword(16) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, colors.glassBorder)
                ) { Text("Parolă 16", color = colors.textPrimary) }
                OutlinedButton(
                    onClick = { generatedSecret = ToolboxHelpers.generatePin(6) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, colors.glassBorder)
                ) { Text("PIN 6", color = colors.textPrimary) }
                Button(
                    onClick = {
                        ToolboxHelpers.copyToClipboard(context, "Parolă JARVIS", generatedSecret)
                        onStatusMessage("Am copiat în clipboard!")
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent)
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copiază", modifier = Modifier.size(18.dp))
                }
            }
        }

        // 2. Calculator Bacșiș & Reduceri
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Calculate, contentDescription = null, tint = colors.accent)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Calculator Bacșiș & Reduceri", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = billText,
                    onValueChange = { billText = it },
                    label = { Text("Suma / Preț") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = fieldColors,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = percentText,
                    onValueChange = { percentText = it },
                    label = { Text("Procent (%)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = fieldColors,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        val b = billText.replace(',', '.').toDoubleOrNull() ?: 0.0
                        val p = percentText.replace(',', '.').toDoubleOrNull() ?: 10.0
                        calcOutput = ToolboxHelpers.calculateTip(b, p, peopleCount)
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent)
                ) { Text("Bacșiș (÷$peopleCount)", color = MaterialTheme.colorScheme.onPrimary) }
                OutlinedButton(
                    onClick = { peopleCount = (peopleCount % 8) + 1 },
                    modifier = Modifier.heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, colors.glassBorder)
                ) { Text("${peopleCount}p", color = colors.textPrimary) }
                OutlinedButton(
                    onClick = {
                        val b = billText.replace(',', '.').toDoubleOrNull() ?: 0.0
                        val p = percentText.replace(',', '.').toDoubleOrNull() ?: 10.0
                        calcOutput = ToolboxHelpers.calculateDiscount(b, p)
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.7f))
                ) { Text("Reducere", color = colors.accent) }
            }
            if (calcOutput.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(calcOutput, style = MaterialTheme.typography.bodyMedium, color = colors.statusOnline)
            }
        }

        // 3. Text, Cod Morse (Lanternă + Vibrație), Base64 & Clipboard Vocal
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.TextFields, contentDescription = null, tint = colors.accent)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Text • Cod Morse • Base64", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = toolText,
                onValueChange = { toolText = it },
                label = { Text("Scrie sau lipește un text") },
                maxLines = 3,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                OutlinedButton(
                    onClick = { textResult = ToolboxHelpers.toMorse(toolText) },
                    modifier = Modifier.heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, colors.glassBorder)
                ) { Text("Morse", color = colors.textPrimary) }
                OutlinedButton(
                    onClick = {
                        if (morseTorchRunning) {
                            ToolboxHelpers.stopTorchEffect(context)
                            morseTorchRunning = false
                        } else {
                            ToolboxHelpers.startTorchMorse(context, scope, toolText) { morseTorchRunning = it }
                            textResult = "Lanternă Morse: ${ToolboxHelpers.toMorse(toolText)}"
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, if (morseTorchRunning) colors.statusError else colors.accent)
                ) {
                    Icon(Icons.Rounded.FlashlightOn, contentDescription = null, tint = if (morseTorchRunning) colors.statusError else colors.accent, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (morseTorchRunning) "Stop Morse" else "Blitz Morse", color = if (morseTorchRunning) colors.statusError else colors.accent)
                }
                OutlinedButton(
                    onClick = {
                        ToolboxHelpers.vibrateMorse(context, toolText)
                        textResult = "Vibrație Morse: ${ToolboxHelpers.toMorse(toolText)}"
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, colors.glassBorder)
                ) {
                    Icon(Icons.Rounded.Vibration, contentDescription = null, tint = colors.accent, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Vib Morse", color = colors.textPrimary)
                }
                OutlinedButton(
                    onClick = { textResult = ToolboxHelpers.encodeBase64(toolText) },
                    modifier = Modifier.heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, colors.glassBorder)
                ) { Text("Base64 +", color = colors.textPrimary) }
                OutlinedButton(
                    onClick = {
                        textResult = ToolboxHelpers.decodeBase64(toolText).getOrElse { "Text Base64 invalid." }
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, colors.glassBorder)
                ) { Text("Base64 -", color = colors.textPrimary) }
                OutlinedButton(
                    onClick = { textResult = toolText.reversed() },
                    modifier = Modifier.heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, colors.glassBorder)
                ) { Text("Inversează", color = colors.textPrimary) }
                OutlinedButton(
                    onClick = { textResult = ToolboxHelpers.textStats(toolText) },
                    modifier = Modifier.heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, colors.glassBorder)
                ) { Text("Statistici", color = colors.textPrimary) }
                OutlinedButton(
                    onClick = {
                        val clip = ToolboxHelpers.readClipboardText(context)
                        if (clip != null) {
                            toolText = clip
                            onSpeak(clip)
                            textResult = "Citesc clipboard: ${clip.take(120)}"
                        } else {
                            onStatusMessage("Clipboard-ul este gol.")
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.7f))
                ) {
                    Icon(Icons.Rounded.VolumeUp, contentDescription = null, tint = colors.accent, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Citește Clip", color = colors.accent)
                }
            }
            if (textResult.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(textResult, style = MaterialTheme.typography.bodySmall, color = colors.accent, fontFamily = FontFamily.Monospace)
            }
        }

        // 4. Decizii, Distracție & Glume Offline
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Casino, contentDescription = null, tint = colors.accent)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Decizii & Distracție Offline", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = pickerInput,
                onValueChange = { pickerInput = it },
                label = { Text("Opțiuni separate prin virgulă") },
                singleLine = true,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                Button(
                    onClick = {
                        val res = ToolboxHelpers.pickRandomOption(pickerInput)
                        funOutput = res
                        onSpeak(res)
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent)
                ) { Text("Alege pentru mine", color = MaterialTheme.colorScheme.onPrimary) }
                OutlinedButton(
                    onClick = { val r = LocalUtilities.flipCoin(); funOutput = r; onSpeak(r) },
                    modifier = Modifier.heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, colors.glassBorder)
                ) { Text("Banul", color = colors.textPrimary) }
                OutlinedButton(
                    onClick = { val r = LocalUtilities.rollDice(6); funOutput = r; onSpeak(r) },
                    modifier = Modifier.heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, colors.glassBorder)
                ) { Text("Zar D6", color = colors.textPrimary) }
                OutlinedButton(
                    onClick = { val r = LocalUtilities.rollDice(20); funOutput = r; onSpeak(r) },
                    modifier = Modifier.heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, colors.glassBorder)
                ) { Text("Zar D20", color = colors.textPrimary) }
                OutlinedButton(
                    onClick = { val r = ToolboxHelpers.magic8Ball(); funOutput = r; onSpeak(r) },
                    modifier = Modifier.heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, colors.glassBorder)
                ) { Text("8-Ball", color = colors.textPrimary) }
                OutlinedButton(
                    onClick = { val r = ToolboxHelpers.randomJoke(); funOutput = r; onSpeak(r) },
                    modifier = Modifier.heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, colors.glassBorder)
                ) { Text("Glumă", color = colors.textPrimary) }
                OutlinedButton(
                    onClick = { val r = ToolboxHelpers.randomFact(); funOutput = r; onSpeak(r) },
                    modifier = Modifier.heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, colors.glassBorder)
                ) { Text("Știai că…", color = colors.textPrimary) }
                OutlinedButton(
                    onClick = { val r = ToolboxHelpers.randomQuote(); funOutput = r; onSpeak(r) },
                    modifier = Modifier.heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, colors.glassBorder)
                ) { Text("Citat", color = colors.textPrimary) }
            }
            if (funOutput.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(funOutput, style = MaterialTheme.typography.bodyMedium, color = colors.statusOnline)
            }
        }
    }
}
