package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.security.BiometricAuthHelper
import com.example.security.findFragmentActivity
import com.example.system.ContactsHelper
import com.example.system.DeviceContactEntry
import com.example.system.RomanianTextUtils
import com.example.ui.JarvisViewModel
import com.example.ui.components.BiometricLockedCard
import com.example.ui.components.GlassCard
import com.example.ui.components.PendingActionCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.JarvisTokens

@Composable
fun ContactsScreen(
    viewModel: JarvisViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findFragmentActivity() }
    val colors = JarvisTokens.colors

    var hasPermission by remember { mutableStateOf(ContactsHelper.hasContactsPermission(context)) }
    var searchQuery by remember { mutableStateOf("") }
    val allContacts by viewModel.contacts.collectAsStateWithLifecycle()
    val isLoading by viewModel.contactsLoading.collectAsStateWithLifecycle()
    val pendingAction by viewModel.pendingAction.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val privateUnlocked by viewModel.privateAreaUnlocked.collectAsStateWithLifecycle()

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        if (granted) viewModel.refreshContactsIfPermitted()
    }

    LaunchedEffect(hasPermission) {
        if (hasPermission) viewModel.refreshContactsIfPermitted()
    }

    val filteredContacts by remember(allContacts, searchQuery) {
        derivedStateOf {
            val q = searchQuery.trim()
            if (q.isEmpty()) allContacts
            else {
                val normQ = RomanianTextUtils.normalizeForSearch(q)
                val digitsQ = q.filter { it.isDigit() }
                allContacts.filter { c ->
                    c.displayName.contains(q, ignoreCase = true) ||
                        RomanianTextUtils.normalizeForSearch(c.displayName).contains(normQ) ||
                        (digitsQ.length >= 3 && c.phoneNumber.filter { it.isDigit() }.contains(digitsQ))
                }
            }
        }
    }

    // Detectăm numele duplicate doar pentru a afișa o etichetă clară — NU le îmbinăm niciodată!
    val nameCounts by remember(filteredContacts) {
        derivedStateOf {
            filteredContacts.groupingBy { it.displayName }.eachCount()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 680.dp)
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(12.dp))
        SectionHeader(
            title = "Contacte Telefon",
            subtitle = "Citire securizată • Păstrăm emoji-urile, diacriticele și duplicatele separat"
        )
        Spacer(modifier = Modifier.height(14.dp))

        if (settings.biometricLockPrivateTabs && !privateUnlocked) {
            BiometricLockedCard(
                title = "Contacte protejate",
                subtitle = "Confirmă cu amprenta sau codul PIN pentru a vedea agenda telefonului.",
                onUnlockClick = {
                    if (activity != null) {
                        BiometricAuthHelper.promptAuthentication(
                            activity = activity,
                            title = "Deblochează Contacte",
                            subtitle = "Confirmă identitatea cu amprenta pentru acces la agendă.",
                            onSuccess = { viewModel.unlockPrivateArea() },
                            onCancelOrError = { viewModel.showStatusMessage(it) }
                        )
                    } else {
                        viewModel.unlockPrivateArea()
                    }
                }
            )
            return@Column
        }

        if (!hasPermission) {
            GlassCard(modifier = Modifier.fillMaxWidth(), strongBorder = true) {
                Icon(
                    imageVector = Icons.Rounded.Contacts,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(40.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Acces doar-citire la contacte",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "JARVIS are nevoie de permisiunea de citire a contactelor doar atunci când dorești să cauți o persoană pentru apelare sau SMS.\n• Nu modificăm și nu ștergem niciodată agenda.\n• Nu îmbinăm contactele duplicate.\n• Fiecare apel sau mesaj cere confirmarea ta explicită.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = {
                        runCatching { permissionLauncher.launch(Manifest.permission.READ_CONTACTS) }
                            .onFailure { viewModel.showStatusMessage("Nu am putut cere permisiunea pentru contacte.") }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("grant_contacts_permission_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent)
                ) {
                    Text(
                        text = "Permite citirea contactelor",
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        } else {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Caută nume, emoji sau număr…", color = colors.textMuted) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = colors.accent) },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = colors.glassSurface,
                    unfocusedContainerColor = colors.glassSurfaceSubtle,
                    focusedBorderColor = colors.accent,
                    unfocusedBorderColor = colors.glassBorder,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("contacts_search_input")
            )

            Spacer(modifier = Modifier.height(10.dp))

            pendingAction?.let { action ->
                val needsBio = viewModel.requiresBiometric(action)
                PendingActionCard(
                    action = action,
                    requiresBiometric = needsBio,
                    onConfirm = { chosen ->
                        if (needsBio && activity != null) {
                            BiometricAuthHelper.promptAuthentication(
                                activity = activity,
                                title = "Confirmare privată JARVIS",
                                subtitle = "Folosește amprenta sau codul PIN pentru: ${chosen.title}",
                                onSuccess = { viewModel.confirmPendingAction(chosen) },
                                onCancelOrError = { viewModel.showStatusMessage(it) }
                            )
                        } else {
                            viewModel.confirmPendingAction(chosen)
                        }
                    },
                    onDismiss = { viewModel.dismissPendingAction() },
                    onSelectContact = { entry, purpose, body ->
                        viewModel.onSelectContactFromDisambiguation(entry, purpose, body)
                    },
                    onRequestContactsPermission = {
                        runCatching { permissionLauncher.launch(Manifest.permission.READ_CONTACTS) }
                            .onFailure { viewModel.showStatusMessage("Nu am putut cere permisiunea pentru contacte.") }
                    },
                    modifier = Modifier.padding(bottom = 10.dp)
                )
            }

            if (isLoading) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(color = colors.accent)
                }
            } else if (filteredContacts.isEmpty()) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = if (searchQuery.isBlank()) "Agenda nu conține numere de telefon."
                        else "Nu am găsit contacte pentru „$searchQuery”.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                }
            } else {
                Text(
                    text = "${filteredContacts.size} intrări afișate distinct",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    itemsIndexed(
                        items = filteredContacts,
                        key = { _, item -> item.dataId }
                    ) { _, entry ->
                        val isDuplicate = (nameCounts[entry.displayName] ?: 0) > 1
                        ContactRowCard(
                            entry = entry,
                            isDuplicate = isDuplicate,
                            onCall = { viewModel.queueDialConfirmation(entry) },
                            onPrivateCall = { viewModel.queuePrivateDialConfirmation(entry) },
                            onSms = { viewModel.queueSmsConfirmation(entry) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ContactRowCard(
    entry: DeviceContactEntry,
    isDuplicate: Boolean,
    onCall: () -> Unit,
    onPrivateCall: () -> Unit,
    onSms: () -> Unit
) {
    val colors = JarvisTokens.colors
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Afișăm EXACT numele salvat (cu emoji-uri și diacritice)
                    Text(
                        text = entry.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isDuplicate) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = colors.statusWarning.copy(alpha = 0.2f)
                        ) {
                            Text(
                                text = "Duplicat",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.statusWarning,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${entry.phoneNumber} • ${entry.typeLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            IconButton(
                onClick = onPrivateCall,
                modifier = Modifier.testTag("private_call_contact_${entry.dataId}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.VisibilityOff,
                    contentDescription = "Sună privat (#31#) pe ${entry.displayName}",
                    tint = colors.statusWarning
                )
            }
            IconButton(onClick = onCall, modifier = Modifier.testTag("call_contact_${entry.dataId}")) {
                Icon(
                    imageVector = Icons.Rounded.Call,
                    contentDescription = "Deschide apelare pentru ${entry.displayName}",
                    tint = colors.statusOnline
                )
            }
            IconButton(onClick = onSms, modifier = Modifier.testTag("sms_contact_${entry.dataId}")) {
                Icon(
                    imageVector = Icons.Rounded.Sms,
                    contentDescription = "Compune SMS pentru ${entry.displayName}",
                    tint = colors.accent
                )
            }
        }
    }
}
