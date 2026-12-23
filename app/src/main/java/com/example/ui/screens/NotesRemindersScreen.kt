package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.NoteEntity
import com.example.data.ReminderEntity
import com.example.security.BiometricAuthHelper
import com.example.security.findFragmentActivity
import com.example.ui.JarvisViewModel
import com.example.ui.components.BiometricLockedCard
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.JarvisTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun NotesRemindersScreen(
    viewModel: JarvisViewModel,
    modifier: Modifier = Modifier
) {
    val colors = JarvisTokens.colors
    val context = LocalContext.current
    val activity = remember(context) { context.findFragmentActivity() }
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val reminders by viewModel.reminders.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val privateUnlocked by viewModel.privateAreaUnlocked.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Notițe, 1 = Mementouri
    var showAddDialog by remember { mutableStateOf(false) }
    var editingNote by remember { mutableStateOf<NoteEntity?>(null) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        showAddDialog = true
    }

    if (settings.biometricLockPrivateTabs && !privateUnlocked) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(12.dp))
            SectionHeader(
                title = "Notițe și Mementouri",
                subtitle = "Zonă protejată cu amprentă / PIN"
            )
            BiometricLockedCard(
                title = "Notițe protejate",
                subtitle = "Confirmă cu amprenta sau codul PIN pentru a vedea notițele și mementourile tale.",
                onUnlockClick = {
                    if (activity != null) {
                        BiometricAuthHelper.promptAuthentication(
                            activity = activity,
                            title = "Deblochează Notițe",
                            subtitle = "Confirmă identitatea cu amprenta pentru acces la notițe.",
                            onSuccess = { viewModel.unlockPrivateArea() },
                            onCancelOrError = { viewModel.showStatusMessage(it) }
                        )
                    } else {
                        viewModel.unlockPrivateArea()
                    }
                }
            )
        }
        return
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(12.dp))
            SectionHeader(
                title = "Notițe și Mementouri",
                subtitle = "Salvate local și securizat pe telefonul tău"
            )
            Spacer(modifier = Modifier.height(14.dp))

            // Switch segmentat futurist
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                listOf("Notițe (${notes.size})", "Mementouri (${reminders.count { !it.isDone }})")
                    .forEachIndexed { idx, label ->
                        val active = selectedTab == idx
                        Surface(
                            onClick = { selectedTab = idx },
                            shape = RoundedCornerShape(14.dp),
                            color = if (active) colors.accent.copy(alpha = 0.2f) else colors.glassSurfaceSubtle,
                            border = BorderStroke(
                                1.dp,
                                if (active) colors.accent else colors.glassBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("notes_tab_$idx")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (active) colors.accent else colors.textSecondary
                                )
                            }
                        }
                    }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (selectedTab == 0) {
                if (notes.isEmpty()) {
                    EmptyStatePanel(
                        icon = Icons.Rounded.StickyNote2,
                        title = "Nicio notiță încă",
                        tip = "Apasă butonul + sau spune-i lui JARVIS: „Notează: cumpără cafea”."
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 96.dp)
                    ) {
                        items(notes, key = { it.id }) { note ->
                            NoteCard(
                                note = note,
                                onTogglePin = { viewModel.togglePinNote(note) },
                                onEdit = { editingNote = note },
                                onDelete = { viewModel.deleteNote(note) }
                            )
                        }
                    }
                }
            } else {
                if (reminders.isEmpty()) {
                    EmptyStatePanel(
                        icon = Icons.Rounded.Alarm,
                        title = "Niciun memento activ",
                        tip = "Creează un memento local cu notificare rapidă folosind butonul +."
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 96.dp)
                    ) {
                        items(reminders, key = { it.id }) { reminder ->
                            ReminderCard(
                                reminder = reminder,
                                onToggleDone = { viewModel.toggleReminderDone(reminder) },
                                onDelete = { viewModel.deleteReminder(reminder) }
                            )
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = {
                if (selectedTab == 1 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    runCatching { notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                        .onFailure { showAddDialog = true }
                } else {
                    showAddDialog = true
                }
            },
            containerColor = colors.accent,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .testTag("add_note_reminder_fab")
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = if (selectedTab == 0) "Adaugă notiță" else "Adaugă memento"
            )
        }
    }

    if (showAddDialog) {
        if (selectedTab == 0) {
            NoteEditorDialog(
                initialTitle = "",
                initialContent = "",
                dialogTitle = "Notiță nouă",
                onDismiss = { showAddDialog = false },
                onSave = { title, content ->
                    viewModel.addNote(title, content)
                    showAddDialog = false
                }
            )
        } else {
            AddReminderDialog(
                onDismiss = { showAddDialog = false },
                onSave = { title, triggerAt ->
                    viewModel.addReminder(title, triggerAt)
                    showAddDialog = false
                }
            )
        }
    }

    editingNote?.let { note ->
        NoteEditorDialog(
            initialTitle = note.title,
            initialContent = note.content,
            dialogTitle = "Editează notița",
            onDismiss = { editingNote = null },
            onSave = { title, content ->
                viewModel.updateNote(note.copy(title = title.ifBlank { "Notiță" }, content = content))
                editingNote = null
            }
        )
    }
}

@Composable
private fun NoteCard(
    note: NoteEntity,
    onTogglePin: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = JarvisTokens.colors
    val dateStr = remember(note.updatedAt) {
        SimpleDateFormat("d MMM, HH:mm", Locale.forLanguageTag("ro-RO")).format(Date(note.updatedAt))
    }
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        strongBorder = note.isPinned
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = note.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
                Text(
                    text = dateStr,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
            }
            IconButton(onClick = onTogglePin, modifier = Modifier.testTag("pin_note_${note.id}")) {
                Icon(
                    imageVector = Icons.Rounded.PushPin,
                    contentDescription = if (note.isPinned) "Anulează fixarea" else "Fixează notița",
                    tint = if (note.isPinned) colors.accent else colors.textMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.testTag("delete_note_${note.id}")) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Șterge notița",
                    tint = colors.statusError.copy(alpha = 0.85f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        if (note.content.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = note.content,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        TextButton(
            onClick = onEdit,
            modifier = Modifier
                .align(Alignment.End)
                .heightIn(min = 48.dp)
        ) {
            Text("Editează", color = colors.accent)
        }
    }
}

@Composable
private fun ReminderCard(
    reminder: ReminderEntity,
    onToggleDone: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = JarvisTokens.colors
    val dateStr = remember(reminder.triggerAtMillis) {
        SimpleDateFormat("EEE, d MMM • HH:mm", Locale.forLanguageTag("ro-RO"))
            .format(Date(reminder.triggerAtMillis))
    }
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = onToggleDone, modifier = Modifier.testTag("toggle_reminder_${reminder.id}")) {
                Icon(
                    imageVector = if (reminder.isDone) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = if (reminder.isDone) "Marchează nefinalizat" else "Marchează finalizat",
                    tint = if (reminder.isDone) colors.statusOnline else colors.accent
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = reminder.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (reminder.isDone) colors.textMuted else colors.textPrimary,
                    textDecoration = if (reminder.isDone) TextDecoration.LineThrough else TextDecoration.None
                )
                Text(
                    text = dateStr,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.accent.copy(alpha = if (reminder.isDone) 0.5f else 0.9f)
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.testTag("delete_reminder_${reminder.id}")) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Șterge mementoul",
                    tint = colors.statusError.copy(alpha = 0.85f)
                )
            }
        }
    }
}

@Composable
private fun EmptyStatePanel(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    tip: String
) {
    val colors = JarvisTokens.colors
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(44.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(text = title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = tip,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
    }
}

@Composable
private fun NoteEditorDialog(
    initialTitle: String,
    initialContent: String,
    dialogTitle: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    val colors = JarvisTokens.colors
    var title by remember { mutableStateOf(initialTitle) }
    var content by remember { mutableStateOf(initialContent) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(dialogTitle, color = colors.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Titlu") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accent,
                        unfocusedBorderColor = colors.glassBorder,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Conținut") },
                    minLines = 3,
                    maxLines = 6,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accent,
                        unfocusedBorderColor = colors.glassBorder,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title, content) },
                enabled = title.isNotBlank() || content.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent)
            ) {
                Text("Salvează", color = MaterialTheme.colorScheme.onPrimary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Anulează", color = colors.textSecondary)
            }
        }
    )
}

@Composable
private fun AddReminderDialog(
    onDismiss: () -> Unit,
    onSave: (String, Long) -> Unit
) {
    val colors = JarvisTokens.colors
    var title by remember { mutableStateOf("") }
    val presets = listOf(
        "Peste 5 min" to 5,
        "Peste 15 min" to 15,
        "Peste 1 oră" to 60,
        "Peste 3 ore" to 180,
        "Mâine (24h)" to 1440
    )
    var selectedMinutes by remember { mutableIntStateOf(15) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Memento nou", color = colors.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Ce să îți amintesc?") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accent,
                        unfocusedBorderColor = colors.glassBorder,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Alege intervalul:",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    presets.forEach { (label, mins) ->
                        val active = selectedMinutes == mins
                        Surface(
                            onClick = { selectedMinutes = mins },
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) colors.accent.copy(alpha = 0.2f) else colors.glassSurfaceSubtle,
                            border = BorderStroke(1.dp, if (active) colors.accent else colors.glassBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text(
                                    text = label,
                                    color = if (active) colors.accent else colors.textPrimary,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trigger = System.currentTimeMillis() + selectedMinutes * 60_000L
                    onSave(title, trigger)
                },
                enabled = title.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent)
            ) {
                Text("Programează", color = MaterialTheme.colorScheme.onPrimary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Anulează", color = colors.textSecondary)
            }
        }
    )
}
