package com.example.ui

import android.app.Application
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.accessibility.AccessibilityBridge
import com.example.accessibility.GlobalControlAction
import com.example.accessibility.SwipeDirection
import com.example.ai.AiConnectionStatus
import com.example.ai.AiStreamEvent
import com.example.ai.AppCheckDiagnostics
import com.example.ai.JarvisAiRepository
import com.example.ai.getAppCheckDiagnostics
import com.example.data.ChatMessageEntity
import com.example.data.JarvisDatabase
import com.example.data.JarvisSettings
import com.example.data.LocalRepository
import com.example.data.NoteEntity
import com.example.data.ReminderEntity
import com.example.data.ReminderReceiver
import com.example.data.SettingsRepository
import com.example.system.CommandParser
import com.example.system.ContactActionPurpose
import com.example.system.ContactsHelper
import com.example.system.DeviceContactEntry
import com.example.system.ParsedCommand
import com.example.system.PendingAction
import com.example.system.PhoneActions
import com.example.system.ResolvedApp
import com.example.system.RomanianTextUtils
import com.example.system.VolumeAction
import com.example.ui.theme.HolidayMode
import com.example.ui.theme.JarvisAccentTheme
import com.example.ui.theme.SeasonalHolidayManager
import com.example.voice.RomanianSpeechManager
import com.example.voice.RomanianTtsManager
import com.example.voice.SherpaModelStatus
import com.example.voice.WakeWordBridge
import com.example.voice.WakeWordService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAG = "JarvisViewModel"

enum class CoreVisualState {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    WAKE_ACTIVE,
    ERROR
}

sealed interface AiTurnState {
    data object Idle : AiTurnState
    data object Thinking : AiTurnState
    data class Streaming(val text: String) : AiTurnState
    data class Error(val message: String) : AiTurnState
}

class JarvisViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val db = JarvisDatabase.getInstance(appContext)
    private val localRepo = LocalRepository(db.jarvisDao())
    private val settingsRepo = SettingsRepository(appContext)
    private val aiRepo = JarvisAiRepository(appContext)

    val settings: StateFlow<JarvisSettings> = settingsRepo.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = JarvisSettings()
    )

    val messages: StateFlow<List<ChatMessageEntity>> = localRepo.messages.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val messageCount: StateFlow<Int> = localRepo.messageCount.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0
    )

    val notes: StateFlow<List<NoteEntity>> = localRepo.notes.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val reminders: StateFlow<List<ReminderEntity>> = localRepo.reminders.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _aiTurnState = MutableStateFlow<AiTurnState>(AiTurnState.Idle)
    val aiTurnState: StateFlow<AiTurnState> = _aiTurnState.asStateFlow()

    private val _connectionStatus = MutableStateFlow(AiConnectionStatus.CHECKING)
    val connectionStatus: StateFlow<AiConnectionStatus> = _connectionStatus.asStateFlow()

    private val _connectionDetail = MutableStateFlow("Se pregătește conexiunea cu Gemini prin Firebase AI Logic…")
    val connectionDetail: StateFlow<String> = _connectionDetail.asStateFlow()

    private val _pendingAction = MutableStateFlow<PendingAction?>(null)
    val pendingAction: StateFlow<PendingAction?> = _pendingAction.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _contacts = MutableStateFlow<List<DeviceContactEntry>>(emptyList())
    val contacts: StateFlow<List<DeviceContactEntry>> = _contacts.asStateFlow()

    private val _contactsLoading = MutableStateFlow(false)
    val contactsLoading: StateFlow<Boolean> = _contactsLoading.asStateFlow()

    private val _sherpaStatus = MutableStateFlow(WakeWordBridge.inspectSherpaModels(appContext))
    val sherpaStatus: StateFlow<SherpaModelStatus> = _sherpaStatus.asStateFlow()

    private val _inputText = MutableStateFlow("")
    val inputText: StateFlow<String> = _inputText.asStateFlow()

    private val _installedApps = MutableStateFlow<List<ResolvedApp>>(emptyList())
    val installedApps: StateFlow<List<ResolvedApp>> = _installedApps.asStateFlow()

    fun readAppCheckDiagnostics(): AppCheckDiagnostics =
        getAppCheckDiagnostics(appContext)

    private var lastTurnWasVoice = false
    private var activeAiJob: Job? = null

    val wakeServiceRunning: StateFlow<Boolean> = WakeWordBridge.isServiceRunning
    val wakeLastHeard: StateFlow<String> = WakeWordBridge.lastHeardPreview
    val accessibilityConnected: StateFlow<Boolean> = AccessibilityBridge.isConnected

    private val _privateAreaUnlocked = MutableStateFlow(false)
    val privateAreaUnlocked: StateFlow<Boolean> = _privateAreaUnlocked.asStateFlow()

    fun unlockPrivateArea() {
        _privateAreaUnlocked.value = true
    }

    fun lockPrivateArea() {
        _privateAreaUnlocked.value = false
    }

    fun showStatusMessage(message: String) {
        _statusBanner.value = message
    }

    fun requiresBiometric(action: PendingAction): Boolean {
        if (!settings.value.biometricLockEnabled) return false
        return when (action) {
            is PendingAction.DialContact,
            is PendingAction.ComposeSms,
            is PendingAction.EnableAccessibility,
            is PendingAction.ClickOnScreen,
            is PendingAction.TypeOnScreen,
            is PendingAction.ReadScreen -> true
            is PendingAction.GlobalSystemAction ->
                action.globalAction == GlobalControlAction.LOCK_SCREEN ||
                    action.globalAction == GlobalControlAction.POWER_DIALOG
            else -> false
        }
    }

    fun isAccessibilityEnabled(): Boolean = AccessibilityBridge.isServiceActive(appContext)

    fun openAccessibilitySettings() {
        AccessibilityBridge.openAccessibilitySettings(appContext)
    }

    private val ttsManager = RomanianTtsManager(appContext) {
        if (lastTurnWasVoice && settings.value.continuousVoice) {
            viewModelScope.launch(Dispatchers.Main) {
                speechManager.startListening()
            }
        }
    }

    private val speechManager = RomanianSpeechManager(
        context = appContext,
        onFinalResult = { spokenText ->
            submitUserMessage(spokenText, isVoice = true)
        },
        onErrorMessage = { errorMsg ->
            _statusBanner.value = errorMsg
        }
    )

    val isListening: StateFlow<Boolean> = speechManager.isListening
    val partialSpeechText: StateFlow<String> = speechManager.partialText
    val rmsLevel: StateFlow<Float> = speechManager.rmsLevel
    val isSpeaking: StateFlow<Boolean> = ttsManager.isSpeaking
    val romanianVoiceAvailable: StateFlow<Boolean?> = ttsManager.romanianVoiceAvailable

    init {
        viewModelScope.launch {
            settings.collect { s ->
                ttsManager.updateVoiceParams(s.ttsSpeechRate, s.ttsPitch)
            }
        }
        viewModelScope.launch {
            WakeWordBridge.wakeEvents.collect { phrase ->
                _statusBanner.value = "Cuvânt de activare „$phrase” detectat!"
                ttsManager.stop()
                speechManager.startListening()
            }
        }
        refreshNetworkStatus()
        refreshContactsIfPermitted()
        refreshInstalledApps()
    }

    fun refreshInstalledApps() {
        viewModelScope.launch {
            _installedApps.value = withContext(Dispatchers.IO) {
                PhoneActions.listInstalledApps(appContext)
            }
        }
    }

    fun queueOpenAppConfirmation(app: ResolvedApp) {
        _pendingAction.value = PendingAction.OpenApp(app)
    }

    fun onInputTextChange(text: String) {
        _inputText.value = text
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun refreshNetworkStatus() {
        _connectionStatus.value = if (aiRepo.isNetworkAvailable()) {
            AiConnectionStatus.CONNECTED
        } else {
            AiConnectionStatus.OFFLINE
        }
        _connectionDetail.value = if (aiRepo.isNetworkAvailable()) {
            "Internet activ. Apasă „Testează conexiunea” pentru verificare completă Gemini + App Check."
        } else {
            "Fără internet. Poți folosi notițele, mementourile, contactele și calculele offline."
        }
    }

    fun testAiConnection() {
        viewModelScope.launch {
            _connectionStatus.value = AiConnectionStatus.CHECKING
            _connectionDetail.value = "Se verifică conexiunea securizată cu Google Gemini…"
            val (status, detail) = aiRepo.testConnection()
            _connectionStatus.value = status
            _connectionDetail.value = detail
            _statusBanner.value = detail
        }
    }

    fun startVoiceInput() {
        ttsManager.stop()
        // Dacă serviciul wake-word rulează, îl oprim temporar ca microfonul să nu fie ocupat
        if (WakeWordBridge.isServiceRunning.value) {
            WakeWordService.stop(appContext)
        }
        speechManager.startListening()
    }

    fun stopVoiceInput() {
        speechManager.stopListening()
        resumeWakeServiceIfEnabled()
    }

    fun stopSpeaking() {
        lastTurnWasVoice = false
        ttsManager.stop()
    }

    fun speakTestVoice() {
        ttsManager.speak("Salut! Sunt JARVIS, asistentul tău personal. Vorbesc limba română clar și natural.")
    }

    fun triggerWakeWordFromIntent() {
        _statusBanner.value = "Activat prin cuvântul „${settings.value.wakeWordPhrase}”!"
        startVoiceInput()
    }

    private fun resumeWakeServiceIfEnabled() {
        val s = settings.value
        if (s.wakeWordEnabled && s.backgroundListening) {
            WakeWordService.start(appContext, s.wakeWordPhrase)
        }
    }

    fun submitUserMessage(rawText: String, isVoice: Boolean = false) {
        val text = rawText.trim()
        if (text.isBlank()) return
        _inputText.value = ""
        lastTurnWasVoice = isVoice
        _statusBanner.value = null
        activeAiJob?.cancel()

        activeAiJob = viewModelScope.launch {
            localRepo.addMessage(role = "user", text = text, isVoice = isVoice)

            // 1. Verificăm întâi ora și data locală
            val norm = RomanianTextUtils.normalizeForSearch(text)
            if (norm == "cat e ceasul" || norm == "ce ora este" || norm == "ce zi e azi" || norm == "ora si data") {
                val now = Date()
                val timeStr = SimpleDateFormat("HH:mm", Locale.forLanguageTag("ro-RO")).format(now)
                val dateStr = SimpleDateFormat("EEEE, d MMMM yyyy", Locale.forLanguageTag("ro-RO")).format(now)
                val reply = "Este ora $timeStr, $dateStr."
                finishAssistantReply(reply, isVoice)
                return@launch
            }

            // 2. Verificăm calcul matematic sigur local (funcționează și offline!)
            val mathResult = RomanianTextUtils.tryEvaluateMath(text)
            if (mathResult != null) {
                val reply = "Rezultatul calculului este $mathResult."
                finishAssistantReply(reply, isVoice)
                return@launch
            }

            // 3. Verificăm comenzi directe clare pe telefon
            val localCmd = CommandParser.parseLocalCommand(text)
            if (localCmd != null) {
                val actionMsg = preparePendingActionFromCommand(localCmd)
                finishAssistantReply(actionMsg, isVoice)
                return@launch
            }

            // 4. Trimitem conversația către Google Gemini prin Firebase AI Logic
            _aiTurnState.value = AiTurnState.Thinking
            try {
                val history = localRepo.getRecentMessages(limit = 20)
                    .dropLast(1) // excludem mesajul tocmai inserat
                val currentSettings = settings.value
                val holidayGreeting = SeasonalHolidayManager.resolve(currentSettings.holidayMode).greetingRo
                aiRepo.sendMessageStream(
                    userMessage = text,
                    historyEntities = history,
                    userName = currentSettings.userName,
                    liveInternetEnabled = currentSettings.liveInternetEnabled,
                    detailedAnswersEnabled = currentSettings.detailedAnswersEnabled,
                    holidayGreeting = holidayGreeting
                ).collect { event ->
                    when (event) {
                        is AiStreamEvent.Partial -> {
                            _aiTurnState.value = AiTurnState.Streaming(event.fullTextSoFar)
                        }
                        is AiStreamEvent.Completed -> {
                            _connectionStatus.value = AiConnectionStatus.CONNECTED
                            val cmd = event.suggestedCommandJson?.let { CommandParser.parseFromJson(it) }
                            val extraNote = if (cmd != null) {
                                "\n" + preparePendingActionFromCommand(cmd)
                            } else ""
                            finishAssistantReply(event.cleanText + extraNote, isVoice)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Eroare răspuns Gemini", e)
                val friendlyError = JarvisAiRepository.mapErrorToRomanian(e)
                _connectionStatus.value = if (!aiRepo.isNetworkAvailable()) {
                    AiConnectionStatus.OFFLINE
                } else {
                    AiConnectionStatus.ERROR
                }
                _aiTurnState.value = AiTurnState.Error(friendlyError)
                localRepo.addMessage(role = "system", text = friendlyError, isVoice = false)
            }
        }
    }

    private suspend fun finishAssistantReply(reply: String, isVoice: Boolean) {
        localRepo.addMessage(role = "model", text = reply, isVoice = false)
        _aiTurnState.value = AiTurnState.Idle
        if (settings.value.ttsEnabled && (isVoice || settings.value.continuousVoice)) {
            ttsManager.speak(reply)
        }
    }

    private suspend fun preparePendingActionFromCommand(cmd: ParsedCommand): String {
        return when (cmd.type) {
            "CALL_CONTACT" -> {
                if (CommandParser.isPhoneNumber(cmd.target)) {
                    val clean = cmd.target.trim()
                    _pendingAction.value = PendingAction.DialContact(clean, clean)
                    "Am pregătit apelatorul pentru numărul $clean. Confirmă mai jos."
                } else if (!ContactsHelper.hasContactsPermission(appContext)) {
                    _pendingAction.value = PendingAction.RequestContactsPermission(
                        pendingQuery = cmd.target,
                        purpose = ContactActionPurpose.CALL
                    )
                    "Am nevoie de permisiunea de citire a contactelor pentru a-l găsi pe „${cmd.target}”."
                } else {
                    resolveContactForAction(cmd.target, ContactActionPurpose.CALL, "")
                }
            }
            "SEND_SMS" -> {
                if (CommandParser.isPhoneNumber(cmd.target)) {
                    val clean = cmd.target.trim()
                    _pendingAction.value = PendingAction.ComposeSms(clean, clean, cmd.body)
                    "Am pregătit mesajul SMS către numărul $clean. Confirmă mai jos."
                } else if (!ContactsHelper.hasContactsPermission(appContext)) {
                    _pendingAction.value = PendingAction.RequestContactsPermission(
                        pendingQuery = cmd.target,
                        purpose = ContactActionPurpose.SMS,
                        smsBody = cmd.body
                    )
                    "Am nevoie de permisiunea de citire a contactelor pentru a găsi destinatarul „${cmd.target}”."
                } else {
                    resolveContactForAction(cmd.target, ContactActionPurpose.SMS, cmd.body)
                }
            }
            "SEARCH_CONTACT" -> {
                if (!ContactsHelper.hasContactsPermission(appContext)) {
                    _pendingAction.value = PendingAction.RequestContactsPermission(
                        pendingQuery = cmd.target,
                        purpose = ContactActionPurpose.SEARCH_ONLY
                    )
                    "Pentru a căuta „${cmd.target}” în agendă, te rog acordă acces doar-citire la contacte."
                } else {
                    resolveContactForAction(cmd.target, ContactActionPurpose.SEARCH_ONLY, "")
                }
            }
            "OPEN_APP" -> {
                val app = withContext(Dispatchers.IO) {
                    PhoneActions.findInstalledApp(appContext, cmd.target)
                }
                if (app != null) {
                    _pendingAction.value = PendingAction.OpenApp(app)
                    "Am găsit aplicația ${app.label}. Te rog confirmă mai jos pentru a o deschide."
                } else {
                    "Nu am găsit aplicația „${cmd.target}” instalată pe telefon."
                }
            }
            "OPEN_SETTINGS" -> {
                val (action, label) = PhoneActions.resolveSettingAction(cmd.target)
                _pendingAction.value = PendingAction.OpenSetting(action, label)
                "Am pregătit deschiderea secțiunii $label. Confirmă mai jos."
            }
            "OPEN_WEBSITE" -> {
                val url = if (cmd.target.startsWith("http")) cmd.target else "https://${cmd.target}"
                _pendingAction.value = PendingAction.OpenWebsite(url)
                "Am pregătit adresa $url. Confirmă mai jos pentru a o deschide în browser."
            }
            "GOOGLE_SEARCH" -> {
                val url = "https://www.google.com/search?q=${android.net.Uri.encode(cmd.target)}"
                _pendingAction.value = PendingAction.OpenWebsite(url)
                "Am pregătit căutarea pe Google pentru „${cmd.target}”. Confirmă mai jos."
            }
            "FLASHLIGHT" -> {
                val turnOn = cmd.target.equals("ON", ignoreCase = true)
                _pendingAction.value = PendingAction.ToggleFlashlight(turnOn)
                if (turnOn) "Confirmă mai jos pentru a aprinde lanterna."
                else "Confirmă mai jos pentru a stinge lanterna."
            }
            "VOLUME" -> {
                val action = when (cmd.target.uppercase()) {
                    "DOWN" -> VolumeAction.DOWN
                    "MUTE" -> VolumeAction.MUTE
                    else -> VolumeAction.UP
                }
                _pendingAction.value = PendingAction.AdjustVolume(action)
                "Confirmă mai jos pentru: ${action.labelRo.lowercase()}."
            }
            "MEDIA" -> {
                val keyCode = cmd.target.toIntOrNull() ?: android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
                val label = cmd.body.ifBlank { "Control media" }
                _pendingAction.value = PendingAction.MediaControl(keyCode, label)
                "Confirmă mai jos: $label."
            }
            "CREATE_NOTE" -> {
                _pendingAction.value = PendingAction.CreateNote(
                    noteTitle = cmd.target.ifBlank { "Notiță rapidă" },
                    noteContent = cmd.body.ifBlank { cmd.target }
                )
                "Am pregătit notița pentru salvare locală. Confirmă mai jos."
            }
            "CREATE_REMINDER" -> {
                val mins = if (cmd.timeMinutes > 0) cmd.timeMinutes else 15
                val triggerAt = System.currentTimeMillis() + mins * 60_000L
                val friendly = SimpleDateFormat("HH:mm, d MMM", Locale.forLanguageTag("ro-RO"))
                    .format(Date(triggerAt))
                _pendingAction.value = PendingAction.CreateReminder(
                    reminderTitle = cmd.target.ifBlank { "Memento JARVIS" },
                    triggerAtMillis = triggerAt,
                    friendlyTime = "la $friendly (peste $mins min)"
                )
                "Am pregătit mementoul pentru $friendly. Confirmă mai jos."
            }
            "GLOBAL_ACTION" -> {
                val globalAction = runCatching {
                    GlobalControlAction.valueOf(cmd.target.uppercase())
                }.getOrNull() ?: return "Nu am recunoscut acțiunea de sistem solicitată."
                if (AccessibilityBridge.getService() == null) {
                    _pendingAction.value = PendingAction.EnableAccessibility(globalAction.labelRo)
                    "Pentru „${globalAction.labelRo}” este nevoie să activezi serviciul JARVIS Accessibility din Setări."
                } else {
                    _pendingAction.value = PendingAction.GlobalSystemAction(globalAction)
                    "Am pregătit comanda „${globalAction.labelRo}”. Confirmă mai jos."
                }
            }
            "GESTURE_SWIPE" -> {
                val direction = runCatching {
                    SwipeDirection.valueOf(cmd.target.uppercase())
                }.getOrNull() ?: SwipeDirection.DOWN
                if (AccessibilityBridge.getService() == null) {
                    _pendingAction.value = PendingAction.EnableAccessibility(direction.labelRo)
                    "Pentru „${direction.labelRo}” este nevoie să activezi serviciul JARVIS Accessibility din Setări."
                } else {
                    _pendingAction.value = PendingAction.GestureSwipe(direction)
                    "Am pregătit gestul „${direction.labelRo}”. Confirmă mai jos."
                }
            }
            "CLICK_TEXT" -> {
                val label = cmd.target.trim()
                if (label.isBlank()) return "Spune-mi pe ce buton sau text vrei să apăs."
                if (AccessibilityBridge.getService() == null) {
                    _pendingAction.value = PendingAction.EnableAccessibility("Apasă pe „$label”")
                    "Pentru a apăsa pe „$label”, activează serviciul JARVIS Accessibility din Setări."
                } else {
                    _pendingAction.value = PendingAction.ClickOnScreen(label)
                    "Am pregătit apăsarea pe „$label”. Confirmă mai jos."
                }
            }
            "TYPE_TEXT" -> {
                val textToType = cmd.target.trim()
                if (textToType.isBlank()) return "Spune-mi ce text vrei să scriu."
                if (AccessibilityBridge.getService() == null) {
                    _pendingAction.value = PendingAction.EnableAccessibility("Scrie text pe ecran")
                    "Pentru a scrie text pe ecran, activează serviciul JARVIS Accessibility din Setări."
                } else {
                    _pendingAction.value = PendingAction.TypeOnScreen(textToType)
                    "Am pregătit introducerea textului „$textToType”. Confirmă mai jos."
                }
            }
            "READ_SCREEN" -> {
                if (AccessibilityBridge.getService() == null) {
                    _pendingAction.value = PendingAction.EnableAccessibility("Citește ecranul")
                    "Pentru a citi ecranul, activează serviciul JARVIS Accessibility din Setări."
                } else {
                    _pendingAction.value = PendingAction.ReadScreen
                    "Confirmă mai jos pentru a citi textul vizibil pe ecran."
                }
            }
            else -> "Nu am recunoscut încă această comandă de sistem."
        }
    }

    private suspend fun resolveContactForAction(
        query: String,
        purpose: ContactActionPurpose,
        smsBody: String
    ): String {
        val matches = withContext(Dispatchers.IO) {
            ContactsHelper.searchContacts(appContext, query)
        }
        return when {
            matches.isEmpty() ->
                "Nu am găsit niciun contact pentru „$query”. Nu am efectuat nicio acțiune."
            matches.size == 1 -> {
                val single = matches.first()
                when (purpose) {
                    ContactActionPurpose.CALL -> {
                        _pendingAction.value = PendingAction.DialContact(single.displayName, single.phoneNumber)
                        "Am găsit contactul ${single.displayName}. Confirmă mai jos pentru a deschide apelatorul."
                    }
                    ContactActionPurpose.SMS -> {
                        _pendingAction.value = PendingAction.ComposeSms(single.displayName, single.phoneNumber, smsBody)
                        "Am pregătit mesajul către ${single.displayName}. Confirmă mai jos pentru a deschide aplicația SMS."
                    }
                    ContactActionPurpose.SEARCH_ONLY -> {
                        _pendingAction.value = PendingAction.SelectContact(query, purpose, smsBody, matches)
                        "Am găsit un contact: ${single.displayName} (${single.phoneNumber})."
                    }
                }
            }
            else -> {
                _pendingAction.value = PendingAction.SelectContact(query, purpose, smsBody, matches)
                "Am găsit ${matches.size} contacte distincte pentru „$query”. Te rog selectează exact pe cine dorești:"
            }
        }
    }

    fun onSelectContactFromDisambiguation(entry: DeviceContactEntry, purpose: ContactActionPurpose, smsBody: String) {
        _pendingAction.value = when (purpose) {
            ContactActionPurpose.SMS -> PendingAction.ComposeSms(entry.displayName, entry.phoneNumber, smsBody)
            ContactActionPurpose.CALL, ContactActionPurpose.SEARCH_ONLY ->
                PendingAction.DialContact(entry.displayName, entry.phoneNumber)
        }
    }

    fun onContactsPermissionGrantedForPending() {
        val pending = _pendingAction.value as? PendingAction.RequestContactsPermission ?: run {
            refreshContactsIfPermitted()
            return
        }
        _pendingAction.value = null
        refreshContactsIfPermitted()
        viewModelScope.launch {
            val reply = resolveContactForAction(pending.pendingQuery, pending.purpose, pending.smsBody)
            localRepo.addMessage("model", reply)
        }
    }

    fun confirmPendingAction(action: PendingAction) {
        _pendingAction.value = null
        viewModelScope.launch {
            val resultMsg = when (action) {
                is PendingAction.DialContact -> {
                    PhoneActions.openDialer(appContext, action.phoneNumber).fold(
                        onSuccess = { "Am deschis apelatorul pentru ${action.contactName}." },
                        onFailure = { "Nu am putut deschide apelatorul: ${it.localizedMessage}" }
                    )
                }
                is PendingAction.ComposeSms -> {
                    PhoneActions.openSmsComposer(appContext, action.phoneNumber, action.messageBody).fold(
                        onSuccess = { "Am deschis aplicația SMS către ${action.contactName}. Poți trimite mesajul după verificare." },
                        onFailure = { "Nu am putut deschide aplicația SMS: ${it.localizedMessage}" }
                    )
                }
                is PendingAction.OpenApp -> {
                    PhoneActions.launchApp(appContext, action.app).fold(
                        onSuccess = { "Am deschis aplicația ${action.app.label}." },
                        onFailure = { "Nu am putut lansa ${action.app.label}: ${it.localizedMessage}" }
                    )
                }
                is PendingAction.OpenSetting -> {
                    PhoneActions.openSystemSetting(appContext, action.action).fold(
                        onSuccess = { "Am deschis ${action.settingLabel}." },
                        onFailure = { "Nu am putut deschide ${action.settingLabel}." }
                    )
                }
                is PendingAction.OpenWebsite -> {
                    PhoneActions.openWebsite(appContext, action.url).fold(
                        onSuccess = { "Am deschis ${action.url} în browser." },
                        onFailure = { "Nu am putut deschide site-ul: ${it.localizedMessage}" }
                    )
                }
                is PendingAction.ToggleFlashlight -> {
                    PhoneActions.setFlashlight(appContext, action.turnOn).fold(
                        onSuccess = {
                            if (action.turnOn) "Lanterna a fost aprinsă." else "Lanterna a fost stinsă."
                        },
                        onFailure = { "Nu am putut controla lanterna: ${it.localizedMessage}" }
                    )
                }
                is PendingAction.AdjustVolume -> {
                    PhoneActions.adjustVolume(appContext, action.volumeAction).fold(
                        onSuccess = { it },
                        onFailure = { "Nu am putut modifica volumul: ${it.localizedMessage}" }
                    )
                }
                is PendingAction.MediaControl -> {
                    PhoneActions.dispatchMediaControl(appContext, action.keyCode, action.actionLabel).fold(
                        onSuccess = { "Am trimis comanda: $it." },
                        onFailure = { "Nu am putut controla playerul media: ${it.localizedMessage}" }
                    )
                }
                is PendingAction.CreateNote -> {
                    localRepo.addNote(action.noteTitle, action.noteContent)
                    "Notița „${action.noteTitle}” a fost salvată local."
                }
                is PendingAction.CreateReminder -> {
                    val id = localRepo.addReminder(action.reminderTitle, action.triggerAtMillis)
                    val scheduled = ReminderReceiver.schedule(
                        appContext,
                        id,
                        action.reminderTitle,
                        action.triggerAtMillis
                    )
                    if (scheduled) "Mementoul „${action.reminderTitle}” a fost programat (${action.friendlyTime})."
                    else "Mementoul a fost salvat în listă, însă notificarea nu a putut fi programată."
                }
                is PendingAction.GlobalSystemAction -> {
                    val svc = AccessibilityBridge.getService()
                    if (svc == null) {
                        "Serviciul JARVIS Accessibility nu este activ. Activează-l din Setări → Accesibilitate."
                    } else {
                        svc.executeGlobalAction(action.globalAction).fold(
                            onSuccess = { it },
                            onFailure = { it.localizedMessage ?: "Nu am putut executa acțiunea de sistem." }
                        )
                    }
                }
                is PendingAction.GestureSwipe -> {
                    val svc = AccessibilityBridge.getService()
                    if (svc == null) {
                        "Serviciul JARVIS Accessibility nu este activ. Activează-l din Setări → Accesibilitate."
                    } else {
                        svc.executeSwipe(action.direction).fold(
                            onSuccess = { it },
                            onFailure = { it.localizedMessage ?: "Nu am putut efectua gestul pe ecran." }
                        )
                    }
                }
                is PendingAction.ClickOnScreen -> {
                    val svc = AccessibilityBridge.getService()
                    if (svc == null) {
                        "Serviciul JARVIS Accessibility nu este activ. Activează-l din Setări → Accesibilitate."
                    } else {
                        svc.clickNodeByText(action.targetText).fold(
                            onSuccess = { it },
                            onFailure = { it.localizedMessage ?: "Nu am putut apăsa pe „${action.targetText}”." }
                        )
                    }
                }
                is PendingAction.TypeOnScreen -> {
                    val svc = AccessibilityBridge.getService()
                    if (svc == null) {
                        "Serviciul JARVIS Accessibility nu este activ. Activează-l din Setări → Accesibilitate."
                    } else {
                        svc.typeIntoFocusedField(action.text).fold(
                            onSuccess = { it },
                            onFailure = { it.localizedMessage ?: "Nu am putut introduce textul." }
                        )
                    }
                }
                is PendingAction.ReadScreen -> {
                    val svc = AccessibilityBridge.getService()
                    if (svc == null) {
                        "Serviciul JARVIS Accessibility nu este activ. Activează-l din Setări → Accesibilitate."
                    } else {
                        val readMsg = svc.readVisibleScreenText().fold(
                            onSuccess = { it },
                            onFailure = { it.localizedMessage ?: "Nu am putut citi ecranul." }
                        )
                        if (settings.value.ttsEnabled) ttsManager.speak(readMsg)
                        readMsg
                    }
                }
                is PendingAction.EnableAccessibility -> {
                    AccessibilityBridge.openAccessibilitySettings(appContext)
                    "Am deschis Setările de Accesibilitate. Găsește „Aplicații instalate → JARVIS” și activează comutatorul."
                }
                else -> "Acțiune procesată."
            }
            localRepo.addMessage("system", resultMsg)
        }
    }

    fun dismissPendingAction() {
        _pendingAction.value = null
        viewModelScope.launch {
            localRepo.addMessage("system", "Acțiunea a fost anulată la cererea ta.")
        }
    }

    // Contacte (doar citire, fără îmbinare duplicate)
    fun refreshContactsIfPermitted() {
        if (!ContactsHelper.hasContactsPermission(appContext)) {
            _contacts.value = emptyList()
            return
        }
        viewModelScope.launch {
            _contactsLoading.value = true
            val loaded = withContext(Dispatchers.IO) {
                ContactsHelper.loadAllContacts(appContext)
            }
            _contacts.value = loaded
            _contactsLoading.value = false
        }
    }

    fun queueDialConfirmation(entry: DeviceContactEntry) {
        _pendingAction.value = PendingAction.DialContact(entry.displayName, entry.phoneNumber)
    }

    fun queueSmsConfirmation(entry: DeviceContactEntry, body: String = "") {
        _pendingAction.value = PendingAction.ComposeSms(entry.displayName, entry.phoneNumber, body)
    }

    // Note & Mementouri
    fun addNote(title: String, content: String) {
        if (title.isBlank() && content.isBlank()) return
        viewModelScope.launch {
            localRepo.addNote(title, content)
            _statusBanner.value = "Notiță salvată local."
        }
    }

    fun updateNote(note: NoteEntity) {
        viewModelScope.launch {
            localRepo.updateNote(note)
        }
    }

    fun togglePinNote(note: NoteEntity) {
        viewModelScope.launch {
            localRepo.togglePinNote(note)
        }
    }

    fun deleteNote(note: NoteEntity) {
        viewModelScope.launch {
            localRepo.deleteNote(note)
        }
    }

    fun addReminder(title: String, triggerAtMillis: Long) {
        if (title.isBlank()) return
        viewModelScope.launch {
            val id = localRepo.addReminder(title, triggerAtMillis)
            val scheduled = ReminderReceiver.schedule(appContext, id, title, triggerAtMillis)
            _statusBanner.value = if (scheduled) {
                "Memento salvat și programat."
            } else {
                "Memento salvat în listă (verifică permisiunea de notificări)."
            }
        }
    }

    fun toggleReminderDone(reminder: ReminderEntity) {
        viewModelScope.launch {
            localRepo.toggleReminderDone(reminder)
            if (!reminder.isDone) {
                ReminderReceiver.cancel(appContext, reminder.id)
            } else if (reminder.triggerAtMillis > System.currentTimeMillis()) {
                ReminderReceiver.schedule(appContext, reminder.id, reminder.title, reminder.triggerAtMillis)
            }
        }
    }

    fun deleteReminder(reminder: ReminderEntity) {
        viewModelScope.launch {
            ReminderReceiver.cancel(appContext, reminder.id)
            localRepo.deleteReminder(reminder)
        }
    }

    // Setări & Wake-Word
    fun setAccentTheme(theme: JarvisAccentTheme) = viewModelScope.launch {
        settingsRepo.setAccentTheme(theme)
    }

    fun setReduceAnimations(enabled: Boolean) = viewModelScope.launch {
        settingsRepo.setReduceAnimations(enabled)
    }

    fun setTtsEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsRepo.setTtsEnabled(enabled)
        if (!enabled) ttsManager.stop()
    }

    fun setTtsSpeechRate(rate: Float) = viewModelScope.launch {
        settingsRepo.setTtsSpeechRate(rate)
    }

    fun setTtsPitch(pitch: Float) = viewModelScope.launch {
        settingsRepo.setTtsPitch(pitch)
    }

    fun setContinuousVoice(enabled: Boolean) = viewModelScope.launch {
        settingsRepo.setContinuousVoice(enabled)
    }

    fun setUserName(name: String) = viewModelScope.launch {
        settingsRepo.setUserName(name)
    }

    fun setBiometricLockEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsRepo.setBiometricLockEnabled(enabled)
    }

    fun setBiometricLockPrivateTabs(enabled: Boolean) = viewModelScope.launch {
        settingsRepo.setBiometricLockPrivateTabs(enabled)
        if (!enabled) _privateAreaUnlocked.value = true
        else _privateAreaUnlocked.value = false
    }

    fun setLiveInternetEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsRepo.setLiveInternetEnabled(enabled)
    }

    fun setDetailedAnswersEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsRepo.setDetailedAnswersEnabled(enabled)
    }

    fun setHolidayMode(mode: HolidayMode) = viewModelScope.launch {
        settingsRepo.setHolidayMode(mode)
        settingsRepo.setDismissedHolidayKey("")
    }

    fun dismissHolidayBanner(holidayKey: String) = viewModelScope.launch {
        settingsRepo.setDismissedHolidayKey(holidayKey)
    }

    fun openExternalUrl(url: String) {
        PhoneActions.openWebsite(appContext, url).onFailure {
            _statusBanner.value = "Nu am putut deschide linkul."
        }
    }

    fun setWakeWordEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsRepo.setWakeWordEnabled(enabled)
        if (!enabled) {
            settingsRepo.setBackgroundListening(false)
            WakeWordService.stop(appContext)
        } else {
            WakeWordBridge.saveKeywordsFile(appContext, settings.value.wakeWordPhrase)
            refreshSherpaStatus()
        }
    }

    fun setWakeWordPhrase(phrase: String) = viewModelScope.launch {
        settingsRepo.setWakeWordPhrase(phrase)
        WakeWordBridge.saveKeywordsFile(appContext, phrase)
        refreshSherpaStatus()
        if (WakeWordBridge.isServiceRunning.value) {
            WakeWordService.start(appContext, phrase.trim().ifBlank { "Vasea" })
        }
    }

    fun setBackgroundListening(enabled: Boolean, hasMicPermission: Boolean) = viewModelScope.launch {
        if (enabled && !hasMicPermission) {
            _statusBanner.value = "Acordă mai întâi permisiunea de microfon pentru ascultarea wake-word."
            return@launch
        }
        settingsRepo.setBackgroundListening(enabled)
        if (enabled) {
            settingsRepo.setWakeWordEnabled(true)
            WakeWordService.start(appContext, settings.value.wakeWordPhrase)
            _statusBanner.value = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                "Ascultare pornită pentru „${settings.value.wakeWordPhrase}”. O notificare vizibilă va rămâne activă."
            } else {
                "Ascultare în fundal pornită pentru „${settings.value.wakeWordPhrase}”."
            }
        } else {
            WakeWordService.stop(appContext)
            _statusBanner.value = "Ascultarea în fundal a fost oprită."
        }
    }

    fun importSherpaFile(uri: Uri, fileName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = WakeWordBridge.importModelFile(appContext, uri, fileName)
            result.fold(
                onSuccess = { saved ->
                    _sherpaStatus.value = WakeWordBridge.inspectSherpaModels(appContext)
                    _statusBanner.value = "Fișier importat local: $saved"
                },
                onFailure = { err ->
                    _statusBanner.value = err.localizedMessage ?: "Nu s-a putut importa fișierul."
                }
            )
        }
    }

    fun refreshSherpaStatus() {
        _sherpaStatus.value = WakeWordBridge.inspectSherpaModels(appContext)
    }

    fun clearHistory() {
        viewModelScope.launch {
            localRepo.clearConversationHistory()
            _aiTurnState.value = AiTurnState.Idle
            _statusBanner.value = "Istoricul conversațiilor a fost șters."
        }
    }

    override fun onCleared() {
        activeAiJob?.cancel()
        speechManager.stopListening()
        ttsManager.shutdown()
        super.onCleared()
    }
}
