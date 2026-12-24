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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.system.PrankEffectsHelper
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.JarvisTokens
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun ToolboxTimersTab(
    onSpeak: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = JarvisTokens.colors

    // Cronometru (Stopwatch)
    var swRunning by remember { mutableStateOf(false) }
    var swElapsedMs by remember { mutableLongStateOf(0L) }
    val laps = remember { mutableStateListOf<Long>() }

    LaunchedEffect(swRunning) {
        if (swRunning) {
            var lastTick = System.currentTimeMillis()
            while (swRunning) {
                delay(50L)
                val now = System.currentTimeMillis()
                swElapsedMs += (now - lastTick).coerceAtLeast(0L)
                lastTick = now
            }
        }
    }

    // Pomodoro / Focus Timer
    var focusDurationMin by remember { mutableIntStateOf(25) }
    var focusRemainingSec by remember { mutableIntStateOf(25 * 60) }
    var focusRunning by remember { mutableStateOf(false) }

    LaunchedEffect(focusRunning) {
        if (focusRunning) {
            while (focusRunning && focusRemainingSec > 0) {
                delay(1000L)
                focusRemainingSec--
            }
            if (focusRunning && focusRemainingSec == 0) {
                focusRunning = false
                PrankEffectsHelper.playGhostNotificationChime(context)
                onSpeak("Sesiunea de focus de $focusDurationMin minute s-a încheiat! Felicitări, ia o mică pauză.")
            }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Pomodoro Focus Timer
        GlassCard(modifier = Modifier.fillMaxWidth(), strongBorder = focusRunning) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.SelfImprovement, contentDescription = null, tint = colors.accent)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Temporizator Focus / Pomodoro", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                }
                StatusPill(
                    label = if (focusRunning) "ACTIV" else "GATA",
                    dotColor = if (focusRunning) colors.statusOnline else colors.textMuted,
                    pulsing = focusRunning
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                listOf(1 to "1 min", 5 to "5 min", 15 to "15 min", 25 to "25 min", 45 to "45 min").forEach { (min, label) ->
                    val active = focusDurationMin == min
                    Surface(
                        onClick = {
                            focusRunning = false
                            focusDurationMin = min
                            focusRemainingSec = min * 60
                        },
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
            Spacer(modifier = Modifier.height(12.dp))
            val fm = focusRemainingSec / 60
            val fs = focusRemainingSec % 60
            Text(
                text = String.format(Locale.US, "%02d:%02d", fm, fs),
                fontSize = 46.sp,
                fontWeight = FontWeight.Bold,
                color = if (focusRunning) colors.accent else colors.textPrimary
            )
            Spacer(modifier = Modifier.height(6.dp))
            val totalSec = (focusDurationMin * 60).coerceAtLeast(1)
            LinearProgressIndicator(
                progress = { 1f - (focusRemainingSec.toFloat() / totalSec.toFloat()) },
                modifier = Modifier.fillMaxWidth().height(8.dp),
                color = colors.accent,
                trackColor = colors.glassSurfaceSubtle
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (!focusRunning && focusRemainingSec == 0) {
                            focusRemainingSec = focusDurationMin * 60
                        }
                        focusRunning = !focusRunning
                        if (focusRunning) {
                            onSpeak("Am pornit sesiunea de focus pentru $focusDurationMin minute.")
                        }
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("pomodoro_toggle_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = if (focusRunning) colors.statusWarning else colors.accent)
                ) {
                    Icon(if (focusRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (focusRunning) "Pauză" else "Start Focus", color = MaterialTheme.colorScheme.onPrimary)
                }
                OutlinedButton(
                    onClick = {
                        focusRunning = false
                        focusRemainingSec = focusDurationMin * 60
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, colors.glassBorder)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Resetează focus", tint = colors.textPrimary, modifier = Modifier.size(18.dp))
                }
            }
        }

        // 2. Cronometru cu Ture (Stopwatch)
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Timer, contentDescription = null, tint = colors.accent)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Cronometru Live", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = formatStopwatch(swElapsedMs),
                fontSize = 40.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { swRunning = !swRunning },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("stopwatch_toggle_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = if (swRunning) colors.statusWarning else colors.statusOnline)
                ) {
                    Icon(if (swRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (swRunning) "Pauză" else "Start", color = MaterialTheme.colorScheme.onPrimary)
                }
                OutlinedButton(
                    onClick = { if (swElapsedMs > 0L) laps.add(0, swElapsedMs) },
                    modifier = Modifier.heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.7f))
                ) {
                    Icon(Icons.Rounded.Flag, contentDescription = "Tură", tint = colors.accent, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Tură", color = colors.accent)
                }
                OutlinedButton(
                    onClick = {
                        swRunning = false
                        swElapsedMs = 0L
                        laps.clear()
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, colors.glassBorder)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Resetează cronometru", tint = colors.textPrimary, modifier = Modifier.size(18.dp))
                }
            }
            if (laps.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    laps.take(6).forEachIndexed { idx, ms ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Tură #${laps.size - idx}", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                            Text(formatStopwatch(ms), style = MaterialTheme.typography.bodySmall, color = colors.accent)
                        }
                    }
                }
            }
        }
    }
}

private fun formatStopwatch(ms: Long): String {
    val totalTenths = ms / 100L
    val tenths = totalTenths % 10
    val totalSec = totalTenths / 10
    val sec = totalSec % 60
    val min = (totalSec / 60) % 60
    val hr = totalSec / 3600
    return if (hr > 0) {
        String.format(Locale.US, "%02d:%02d:%02d.%d", hr, min, sec, tenths)
    } else {
        String.format(Locale.US, "%02d:%02d.%d", min, sec, tenths)
    }
}
