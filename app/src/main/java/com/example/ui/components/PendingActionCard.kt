package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.ScreenSearchDesktop
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.system.ContactActionPurpose
import com.example.system.DeviceContactEntry
import com.example.system.PendingAction
import com.example.ui.theme.JarvisTokens

@Composable
fun PendingActionCard(
    action: PendingAction,
    onConfirm: (PendingAction) -> Unit,
    onDismiss: () -> Unit,
    onSelectContact: (DeviceContactEntry, ContactActionPurpose, String) -> Unit,
    onRequestContactsPermission: () -> Unit,
    requiresBiometric: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = JarvisTokens.colors
    val icon = when (action) {
        is PendingAction.DialContact -> Icons.Rounded.Call
        is PendingAction.ComposeSms -> Icons.Rounded.Sms
        is PendingAction.SelectContact -> Icons.Rounded.Contacts
        is PendingAction.OpenApp -> Icons.Rounded.Apps
        is PendingAction.OpenSetting -> Icons.Rounded.Settings
        is PendingAction.OpenWebsite -> Icons.Rounded.Language
        is PendingAction.ToggleFlashlight -> Icons.Rounded.FlashlightOn
        is PendingAction.AdjustVolume -> Icons.Rounded.VolumeUp
        is PendingAction.MediaControl -> Icons.Rounded.MusicNote
        is PendingAction.CreateNote -> Icons.Rounded.StickyNote2
        is PendingAction.CreateReminder -> Icons.Rounded.NotificationsActive
        is PendingAction.RequestContactsPermission -> Icons.Rounded.Contacts
        is PendingAction.GlobalSystemAction -> Icons.Rounded.AccessibilityNew
        is PendingAction.GestureSwipe -> Icons.Rounded.Swipe
        is PendingAction.ClickOnScreen -> Icons.Rounded.TouchApp
        is PendingAction.TypeOnScreen -> Icons.Rounded.Keyboard
        is PendingAction.ReadScreen -> Icons.Rounded.ScreenSearchDesktop
        is PendingAction.EnableAccessibility -> Icons.Rounded.AccessibilityNew
        is PendingAction.SetTimer -> Icons.Rounded.Timer
        is PendingAction.SetAlarm -> Icons.Rounded.Alarm
        is PendingAction.AddCalendarEvent -> Icons.Rounded.Event
        is PendingAction.OpenMaps -> Icons.Rounded.Map
        is PendingAction.SearchYouTube -> Icons.Rounded.PlayCircle
        is PendingAction.OpenWhatsApp -> Icons.Rounded.Chat
        is PendingAction.ComposeEmail -> Icons.Rounded.Email
        is PendingAction.ShareText -> Icons.Rounded.Share
        is PendingAction.StartGamePilot -> Icons.Rounded.SportsEsports
        is PendingAction.StartPhoneAgent -> Icons.Rounded.SmartToy
    }

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("pending_action_card"),
        strongBorder = true
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.accent.copy(alpha = 0.16f),
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = action.title,
                    tint = colors.accent,
                    modifier = Modifier.padding(9.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (requiresBiometric) "CONFIRMARE + AMPRENTĂ" else "CONFIRMARE NECESARĂ",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (requiresBiometric) colors.accent else colors.statusWarning
                )
                Text(
                    text = action.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = action.description,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary
        )

        if (action is PendingAction.SelectContact) {
            Spacer(modifier = Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                action.matches.forEachIndexed { idx, entry ->
                    Surface(
                        onClick = { onSelectContact(entry, action.purpose, action.smsBody) },
                        shape = RoundedCornerShape(14.dp),
                        color = colors.glassSurfaceSubtle,
                        border = BorderStroke(1.dp, colors.glassBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("select_contact_option_$idx")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                // Afișăm EXACT numele salvat (cu emoji-uri și diacritice) fără îmbinare!
                                Text(
                                    text = entry.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = "${entry.phoneNumber} • ${entry.typeLabel}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                            Text(
                                text = "#${idx + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.accent
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("dismiss_action_button"),
                border = BorderStroke(1.dp, colors.glassBorder)
            ) {
                Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Anulează")
            }
        } else {
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("dismiss_action_button"),
                    border = BorderStroke(1.dp, colors.glassBorder)
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Anulează", color = colors.textSecondary)
                }
                Button(
                    onClick = {
                        if (action is PendingAction.RequestContactsPermission) {
                            onRequestContactsPermission()
                        } else {
                            onConfirm(action)
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("confirm_action_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(
                        imageVector = if (requiresBiometric) Icons.Rounded.Fingerprint else Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = when {
                            action is PendingAction.RequestContactsPermission -> "Acordă acces"
                            action is PendingAction.EnableAccessibility && action.needsRestart -> "Repornește"
                            action is PendingAction.EnableAccessibility -> "Deschide Setări"
                            requiresBiometric -> "Amprentă"
                            else -> "Confirmă"
                        },
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
