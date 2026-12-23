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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhoneDisabled
import androidx.compose.material.icons.rounded.RingVolume
import androidx.compose.material.icons.rounded.Scanner
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.system.PrankEffectsHelper
import com.example.ui.components.GlassCard
import com.example.ui.theme.JarvisTokens

@Composable
fun PrankEffectsCard(
    onLaunchFakeUpdate: () -> Unit,
    onLaunchCoffeeBreak: () -> Unit,
    onLaunchCrackedScreen: () -> Unit,
    onLaunchLowBattery: () -> Unit,
    onLaunchLieDetector: () -> Unit,
    onScheduleGhostNotification: (seconds: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = JarvisTokens.colors

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Efecte audio & vibrație + Notificare Fantomă cu Timer
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = colors.accent)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Efecte Sunet & Vibrație", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                }
                OutlinedButton(
                    onClick = { PrankEffectsHelper.stopAllEffects(context) },
                    modifier = Modifier.heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, colors.statusError.copy(alpha = 0.6f))
                ) {
                    Icon(Icons.Rounded.Stop, contentDescription = null, tint = colors.statusError, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Stop", color = colors.statusError)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { PrankEffectsHelper.playRadarBeep() },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, colors.glassBorder)
                ) {
                    Text("Radar", color = colors.textPrimary)
                }
                OutlinedButton(
                    onClick = { PrankEffectsHelper.playSystemAlert() },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, colors.glassBorder)
                ) {
                    Text("Alertă", color = colors.textPrimary)
                }
                OutlinedButton(
                    onClick = { PrankEffectsHelper.playBusyTone() },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, colors.glassBorder)
                ) {
                    Icon(Icons.Rounded.PhoneDisabled, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.accent)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Ocupat", color = colors.textPrimary)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { PrankEffectsHelper.playDialRingback() },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, colors.glassBorder)
                ) {
                    Icon(Icons.Rounded.RingVolume, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.accent)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Sunet apel", color = colors.textPrimary)
                }
                OutlinedButton(
                    onClick = { PrankEffectsHelper.playDtmfSecretSequence() },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, colors.glassBorder)
                ) {
                    Icon(Icons.Rounded.Dialpad, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.accent)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Cod DTMF", color = colors.textPrimary)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { PrankEffectsHelper.playSciFiScanner() },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, colors.glassBorder)
                ) {
                    Icon(Icons.Rounded.Scanner, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.accent)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Scanner", color = colors.textPrimary)
                }
                OutlinedButton(
                    onClick = { PrankEffectsHelper.vibrateHeartbeat(context) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, colors.glassBorder)
                ) {
                    Icon(Icons.Rounded.Favorite, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.statusError)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Inimă", color = colors.textPrimary)
                }
                OutlinedButton(
                    onClick = { PrankEffectsHelper.vibrateSosFun(context) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, colors.glassBorder)
                ) {
                    Icon(Icons.Rounded.Vibration, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.accent)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("SOS", color = colors.textPrimary)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Timer, contentDescription = null, tint = colors.accent, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Notificare Fantomă (cu întârziere)", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Sunet real de notificare + vibrație după câteva secunde — pune telefonul pe masă și surprinde-i pe prieteni.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                listOf(5 to "Peste 5s", 10 to "Peste 10s", 30 to "Peste 30s").forEach { (sec, label) ->
                    OutlinedButton(
                        onClick = { onScheduleGhostNotification(sec) },
                        modifier = Modifier.heightIn(min = 48.dp),
                        border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.65f))
                    ) {
                        Text(label, color = colors.accent)
                    }
                }
            }
        }

        // Ecrane Glumă Interactive
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("Ecrane Glumă Interactive", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Toate farsele sunt 100% locale și inofensive. Apasă Înapoi sau de 3× pe ecran pentru ieșire imediată.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            Spacer(modifier = Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = onLaunchFakeUpdate,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("launch_fake_update_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent.copy(alpha = 0.22f))
                ) {
                    Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.accent)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Update 99%", color = colors.accent)
                }
                Button(
                    onClick = onLaunchCoffeeBreak,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("launch_coffee_overlay_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.statusWarning.copy(alpha = 0.22f))
                ) {
                    Icon(Icons.Rounded.Coffee, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.statusWarning)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Pauză Cafea", color = colors.statusWarning)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = onLaunchCrackedScreen,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("launch_cracked_screen_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.glassSurfaceSubtle)
                ) {
                    Icon(Icons.Rounded.BrokenImage, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.textPrimary)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Ecran crăpat", color = colors.textPrimary)
                }
                Button(
                    onClick = onLaunchLowBattery,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("launch_low_battery_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.statusError.copy(alpha = 0.22f))
                ) {
                    Icon(Icons.Rounded.BatteryAlert, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.statusError)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Baterie 1%", color = colors.statusError)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))

            Button(
                onClick = onLaunchLieDetector,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("launch_lie_detector_button"),
                colors = ButtonDefaults.buttonColors(containerColor = colors.statusOnline.copy(alpha = 0.22f))
            ) {
                Icon(Icons.Rounded.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp), tint = colors.statusOnline)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Detector de Adevăr / Zâmbet", color = colors.statusOnline)
            }
        }
    }
}
