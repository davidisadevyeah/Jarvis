package com.example.ui

import android.app.Application
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.accessibility.AccessibilityBridge
import com.example.accessibility.AccessibilityStatus
import com.example.accessibility.GamePilotController
import com.example.accessibility.GamePilotState
import com.example.accessibility.GlobalControlAction
import com.example.accessibility.PhoneAgentController
import com.example.accessibility.PhoneAgentState
import com.example.accessibility.SwipeDirection
import com.example.ai.AiConnectionStatus
import com.example.ai.AiStreamEvent
import com.example.ai.AppCheckDiagnostics
import com.example.ai.FallbackAiClient
import com.example.ai.FallbackAiConfig
import com.example.ai.FallbackProvider
import com.example.ai.ImageAspectOption
import com.example.ai.ImageEngineOption
import com.example.ai.ImageGenUiState
import com.example.ai.ImageGenerationClient
import com.example.ai.ImageStylePreset
import com.example.ai.JarvisAiRepository
import com.example.ai.LiveCameraVisionClient
import com.example.ai.LiveVisionEvent
import com.example.ai.getAppCheckDiagnostics
import com.example.data.ChatMessageEntity
import com.example.data.JarvisDatabase
import com.example.data.JarvisRoutine
import com.example.data.JarvisSettings
import com.example.data.LocalRepository
import com.example.data.NoteEntity
import com.example.data.PrankCatalog
import com.example.data.PrankLineItem
import com.example.data.ReminderEntity
import com.example.data.ReminderReceiver
import com.example.data.RoutineCatalog
import com.example.data.RoutineStep
import com.example.data.RoutineStepType
import com.example.data.SettingsRepository
import com.example.system.CommandParser
import com.example.system.ContactActionPurpose
import com.example.system.ContactsHelper
import com.example.system.DeviceContactEntry
import com.example.system.LocalUtilities
import com.example.system.ParsedCommand
import com.example.system.PendingAction
import com.example.system.PhoneActions
import com.example.system.ResolvedApp
import com.example.system.RomanianTextUtils
import com.example.system.InternalDestination
import com.example.system.ToolboxHelpers
import com.example.system.UniversalOpenTarget
import com.example.system.UniversalOpener
import com.example.system.VolumeAction
import com.example.ui.screens.ToolboxTab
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
import kotlinx.coroutines.flow.map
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

data class LiveCameraUiState(
    val isAnalyzing: Boolean = false,
    val streamingText: String = "",
    val lastUserPrompt: String = "",
    val engineLabel: String = "",
    val error: String? = null,
    val initialLensFront: Boolean = false,
    val autoCapturePhoto: Boolean = false
)

data class GeneratedImageEntry(
    val bitmap: android.graphics.Bitmap,
    val prompt: String,
    val modelLabel: String
)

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
    val wakeLastError: StateFlow<String?> = WakeWordBridge.lastError
    val accessibilityConnected: StateFlow<Boolean> = AccessibilityBridge.isConnected
    val gamePilotState: StateFlow<GamePilotState> = GamePilotController.state
    val phoneAgentState: StateFlow<PhoneAgentState> = PhoneAgentController.state

    private val _activeAiEngine = MutableStateFlow("Gemini")
    val activeAiEngine: StateFlow<String> = _activeAiEngine.asStateFlow()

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
            is PendingAction.OpenWhatsApp,
            is PendingAction.ComposeEmail,
            is PendingAction.EnableAccessibility,
            is PendingAction.ClickOnScreen,
            is PendingAction.TypeOnScreen,
            is PendingAction.ReadScreen,
            is PendingAction.StartGamePilot,
            is PendingAction.StartPhoneAgent -> true
            is PendingAction.GlobalSystemAction ->
                action.globalAction == GlobalControlAction.LOCK_SCREEN ||
                    action.globalAction == GlobalControlAction.POWER_DIALOG
            else -> false
        }
    }

    fun getAccessibilityStatus(): AccessibilityStatus = AccessibilityBridge.getStatus(appContext)

    fun isAccessibilityEnabled(): Boolean = AccessibilityBridge.isServiceActive(appContext)

    fun openAccessibilitySettings() {
        AccessibilityBridge.openAccessibilitySettings(appContext)
    }

    private fun buildAccessibilityPending(actionLabel: String): PendingAction.EnableAccessibility {
        val status = AccessibilityBridge.getStatus(appContext)
        return PendingAction.EnableAccessibility(
            requestedActionLabel = actionLabel,
            needsRestart = status == AccessibilityStatus.ENABLED_NOT_BOUND
        )
    }

    private fun accessibilityNoticeMessage(actionLabel: String): String =
        AccessibilityBridge.describeMissingOrUnbound(appContext, actionLabel)

    private val _liveCameraOpen = MutableStateFlow(false)
    val liveCameraOpen: StateFlow<Boolean> = _liveCameraOpen.asStateFlow()

    private val _prankPanelOpen = MutableStateFlow(false)
    val prankPanelOpen: StateFlow<Boolean> = _prankPanelOpen.asStateFlow()

    private val _toolboxOpen = MutableStateFlow(false)
    val toolboxOpen: StateFlow<Boolean> = _toolboxOpen.asStateFlow()

    private val _toolboxInitialTab = MutableStateFlow(ToolboxTab.ACTIONS)
    val toolboxInitialTab: StateFlow<ToolboxTab> = _toolboxInitialTab.asStateFlow()

    private val _phoneAgentOpen = MutableStateFlow(false)
    val phoneAgentOpen: StateFlow<Boolean> = _phoneAgentOpen.asStateFlow()

    private val _imageStudioOpen = MutableStateFlow(false)
    val imageStudioOpen: StateFlow<Boolean> = _imageStudioOpen.asStateFlow()

    private val _imageStudioPrompt = MutableStateFlow("")
    val imageStudioPrompt: StateFlow<String> = _imageStudioPrompt.asStateFlow()

    private val _imageGenState = MutableStateFlow<ImageGenUiState>(ImageGenUiState.Idle)
    val imageGenState: StateFlow<ImageGenUiState> = _imageGenState.asStateFlow()

    private val _imageGenHistory = MutableStateFlow<List<GeneratedImageEntry>>(emptyList())
    val imageGenHistory: StateFlow<List<GeneratedImageEntry>> = _imageGenHistory.asStateFlow()

    private var imageGenJob: Job? = null

    val customRoutines: StateFlow<List<JarvisRoutine>> = settings
        .map { RoutineCatalog.decode(it.customRoutinesJson) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _floatingTtsBarActive = MutableStateFlow(false)
    val floatingTtsBarActive: StateFlow<Boolean> = _floatingTtsBarActive.asStateFlow()

    fun openPhoneAgent() {
        _phoneAgentOpen.value = true
    }

    fun closePhoneAgent() {
        _phoneAgentOpen.value = false
    }

    fun openImageStudio(initialPrompt: String = "", autoGenerate: Boolean = false) {
        ttsManager.stop()
        speechManager.stopListening()
        val clean = initialPrompt.trim()
        if (clean.isNotBlank()) {
            _imageStudioPrompt.value = clean
        }
        _imageStudioOpen.value = true
        if (autoGenerate && clean.isNotBlank()) {
            generateAiImage(prompt = clean)
        }
    }

    fun closeImageStudio() {
        _imageStudioOpen.value = false
    }

    fun selectHistoryImage(entry: GeneratedImageEntry) {
        _imageGenState.value = ImageGenUiState.Success(
            bitmap = entry.bitmap,
            prompt = entry.prompt,
            modelLabel = entry.modelLabel
        )
    }

    fun generateAiImage(
        prompt: String,
        stylePreset: ImageStylePreset = ImageStylePreset.AUTO,
        aspectOption: ImageAspectOption = ImageAspectOption.SQUARE,
        preferredEngine: ImageEngineOption = ImageEngineOption.FLUX,
        sourceBitmap: android.graphics.Bitmap? = null
    ) {
        val clean = prompt.trim()
        if (clean.isBlank()) {
            _imageGenState.value = ImageGenUiState.Error("Scrie ce imagine vrei să creezi.", "")
            return
        }
        imageGenJob?.cancel()
        _imageGenState.value = ImageGenUiState.Loading(clean)
        imageGenJob = viewModelScope.launch {
            val result = ImageGenerationClient.generateOrEdit(
                prompt = clean,
                stylePreset = stylePreset,
                aspectOption = aspectOption,
                preferredEngine = preferredEngine,
                sourceBitmap = sourceBitmap
            )
            result.fold(
                onSuccess = { (bmp, modelLabel) ->
                    _imageGenState.value = ImageGenUiState.Success(bmp, clean, modelLabel)
                    _imageGenHistory.value = (
                        listOf(GeneratedImageEntry(bmp, clean, modelLabel)) + _imageGenHistory.value
                    ).take(6)
                },
                onFailure = { err ->
                    _imageGenState.value = ImageGenUiState.Error(
                        message = err.localizedMessage ?: "Nu am putut genera imaginea.",
                        prompt = clean
                    )
                }
            )
        }
    }

    fun startPhoneAgentDirect(goal: String): Result<String> {
        val s = settings.value
        val res = PhoneAgentController.start(
            context = appContext,
            goal = goal,
            fallbackConfigProvider = {
                FallbackAiConfig(
                    enabled = s.fallbackAiEnabled,
                    provider = s.fallbackProvider,
                    customEndpoint = s.fallbackEndpoint,
                    modelName = s.fallbackModel,
                    apiKey = s.fallbackApiKey
                )
            },
            onSpeak = { msg -> ttsManager.speak(msg) },
            onLogEvent = { msg -> viewModelScope.launch { localRepo.addMessage("system", msg) } }
        )
        if (res.isSuccess) {
            _phoneAgentOpen.value = false
        }
        return res
    }

    fun togglePhoneAgentPause() = PhoneAgentController.togglePause()

    fun stopPhoneAgent() {
        PhoneAgentController.stop(
            reason = "Agentul Autonom AI a fost oprit la cererea ta.",
            onLogEvent = { msg -> viewModelScope.launch { localRepo.addMessage("system", msg) } }
        )
    }

    fun addCustomRoutine(name: String, steps: List<RoutineStep>) {
        if (name.isBlank() || steps.isEmpty()) return
        val current = RoutineCatalog.decode(settings.value.customRoutinesJson)
        val updated = listOf(JarvisRoutine(name = name.trim(), steps = steps, isCustom = true)) + current
        viewModelScope.launch {
            settingsRepo.setCustomRoutinesJson(RoutineCatalog.encode(updated))
        }
    }

    fun deleteCustomRoutine(id: String) {
        val current = RoutineCatalog.decode(settings.value.customRoutinesJson)
        val updated = current.filterNot { it.id == id }
        viewModelScope.launch {
            settingsRepo.setCustomRoutinesJson(RoutineCatalog.encode(updated))
        }
    }

    fun runRoutine(routine: JarvisRoutine) {
        viewModelScope.launch {
            val doneSteps = mutableListOf<String>()
            for (step in routine.steps) {
                when (step.type) {
                    RoutineStepType.MUTE_MEDIA -> PhoneActions.adjustVolume(appContext, VolumeAction.MUTE)
                    RoutineStepType.VOLUME_UP -> PhoneActions.adjustVolume(appContext, VolumeAction.UP)
                    RoutineStepType.FLASHLIGHT_ON -> PhoneActions.setFlashlight(appContext, true)
                    RoutineStepType.FLASHLIGHT_OFF -> PhoneActions.setFlashlight(appContext, false)
                    RoutineStepType.OPEN_WIFI -> PhoneActions.openSystemSetting(appContext, android.provider.Settings.ACTION_WIFI_SETTINGS)
                    RoutineStepType.OPEN_BLUETOOTH -> PhoneActions.openSystemSetting(appContext, android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)
                    RoutineStepType.OPEN_DISPLAY -> PhoneActions.openSystemSetting(appContext, android.provider.Settings.ACTION_DISPLAY_SETTINGS)
                    RoutineStepType.OPEN_BATTERY -> PhoneActions.openSystemSetting(appContext, android.provider.Settings.ACTION_BATTERY_SAVER_SETTINGS)
                    RoutineStepType.SPEAK_TEXT -> if (step.param.isNotBlank()) ttsManager.speak(step.param)
                    RoutineStepType.OPEN_APP -> {
                        val app = PhoneActions.findInstalledApp(appContext, step.param)
                        if (app != null) PhoneActions.launchApp(appContext, app)
                    }
                    RoutineStepType.RUN_AGENT -> {
                        if (step.param.isNotBlank()) {
                            startPhoneAgentDirect(step.param)
                        }
                    }
                }
                doneSteps.add(step.type.labelRo)
            }
            _statusBanner.value = "Rutina „${routine.name}” a rulat (${doneSteps.size} pași)!"
        }
    }

    fun openToolbox(tab: ToolboxTab = ToolboxTab.ACTIONS) {
        _toolboxInitialTab.value = tab
        _toolboxOpen.value = true
    }

    fun closeToolbox() {
        _toolboxOpen.value = false
    }

    fun openInternalDestination(destination: InternalDestination) {
        _toolboxOpen.value = false
        when (destination) {
            InternalDestination.LIVE_CAMERA -> openLiveCamera()
            InternalDestination.TAKE_PHOTO -> openCameraToTakePhoto(frontCamera = false, autoCapture = true)
            InternalDestination.TAKE_SELFIE -> openCameraToTakePhoto(frontCamera = true, autoCapture = true)
            InternalDestination.IMAGE_STUDIO -> openImageStudio()
            InternalDestination.PRANK_PANEL -> openPrankPanel()
            InternalDestination.PHONE_AGENT -> openPhoneAgent()
            InternalDestination.TOOLBOX_ACTIONS -> openToolbox(ToolboxTab.ACTIONS)
            InternalDestination.TOOLBOX_SENSORS -> openToolbox(ToolboxTab.SENSORS)
            InternalDestination.TOOLBOX_TIMERS -> openToolbox(ToolboxTab.TIMERS)
            InternalDestination.TOOLBOX_UTILS -> openToolbox(ToolboxTab.UTILS)
        }
    }

    fun openAnythingDirect(rawQuery: String): Result<String> {
        val clean = rawQuery.trim()
        if (clean.isBlank()) {
            return Result.failure(IllegalArgumentException("Scrie numele unei aplicații, joc, setare sau site."))
        }
        val target = UniversalOpener.resolve(appContext, clean)
        return UniversalOpener.execute(appContext, target, ::openInternalDestination).also { result ->
            result.onSuccess { msg -> _statusBanner.value = msg }
                .onFailure { err -> _statusBanner.value = err.localizedMessage ?: "Nu am putut deschide „$clean”." }
        }
    }

    fun openPrankPanel() {
        ttsManager.stop()
        speechManager.stopListening()
        _prankPanelOpen.value = true
    }

    fun closePrankPanel() {
        ttsManager.stop()
        _prankPanelOpen.value = false
    }

    val customPrankLines: StateFlow<List<PrankLineItem>> = settings
        .map { PrankCatalog.decodeCustomLines(it.customPrankLinesJson) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    fun addCustomPrankLine(label: String, text: String, category: String) {
        val cleanText = text.trim()
        if (cleanText.isBlank()) return
        val cleanLabel = label.trim().ifBlank { cleanText.take(18) }
        val current = PrankCatalog.decodeCustomLines(settings.value.customPrankLinesJson)
        val updated = listOf(
            PrankLineItem(
                label = cleanLabel,
                text = cleanText,
                category = category,
                isCustom = true
            )
        ) + current
        viewModelScope.launch {
            settingsRepo.setCustomPrankLinesJson(PrankCatalog.encodeCustomLines(updated))
            if (_floatingTtsBarActive.value) {
                pushFloatingTtsOverlay(customLine = "", updatedCustomLines = updated)
            }
        }
    }

    fun deleteCustomPrankLine(id: String) {
        val current = PrankCatalog.decodeCustomLines(settings.value.customPrankLinesJson)
        val updated = current.filterNot { it.id == id }
        viewModelScope.launch {
            settingsRepo.setCustomPrankLinesJson(PrankCatalog.encodeCustomLines(updated))
            if (_floatingTtsBarActive.value) {
                pushFloatingTtsOverlay(customLine = "", updatedCustomLines = updated)
            }
        }
    }

    fun setPrankVoicePreset(presetId: String) {
        viewModelScope.launch {
            settingsRepo.setPrankVoicePresetId(presetId)
        }
    }

    fun speakPrankLine(text: String, useSelectedPreset: Boolean = true) {
        val preset = if (useSelectedPreset) PrankCatalog.presetById(settings.value.prankVoicePresetId) else null
        ttsManager.speak(
            text = text,
            overrideRate = preset?.rate,
            overridePitch = preset?.pitch
        )
    }

    fun speakPrankOnSpeaker(text: String, useSelectedPreset: Boolean = true) {
        val preset = if (useSelectedPreset) PrankCatalog.presetById(settings.value.prankVoicePresetId) else null
        ttsManager.speak(
            text = text,
            forceSpeakerStream = true,
            overrideRate = preset?.rate,
            overridePitch = preset?.pitch
        )
    }

    private fun pushFloatingTtsOverlay(
        customLine: String,
        updatedCustomLines: List<PrankLineItem> = PrankCatalog.decodeCustomLines(settings.value.customPrankLinesJson)
    ): Boolean {
        val svc = AccessibilityBridge.getService() ?: return false
        val quickLines = buildList {
            updatedCustomLines.forEach { add("★ ${it.label}" to it.text) }
            PrankCatalog.builtInLines.take(10).forEach { add(it.label to it.text) }
        }
        svc.showFloatingTtsOverlay(
            customLine = customLine.trim(),
            quickLines = quickLines,
            onSpeak = { line ->
                val preset = PrankCatalog.presetById(settings.value.prankVoicePresetId)
                ttsManager.speak(
                    text = line,
                    forceSpeakerStream = true,
                    overrideRate = preset.rate,
                    overridePitch = preset.pitch
                )
            },
            onStopVoice = { ttsManager.stop() },
            onClosed = { _floatingTtsBarActive.value = false }
        )
        return true
    }

    fun showFloatingTtsOverlay(customLine: String): Result<String> {
        if (!pushFloatingTtsOverlay(customLine)) {
            return Result.failure(
                IllegalStateException(
                    AccessibilityBridge.describeMissingOrUnbound(appContext, "Mini-bara TTS peste apel")
                )
            )
        }
        _floatingTtsBarActive.value = true
        return Result.success("Mini-bara TTS este activă! Trage-o unde vrei, pune apelul pe DIFUZOR și apasă o replică.")
    }

    fun hideFloatingTtsOverlay() {
        AccessibilityBridge.getService()?.removeFloatingTtsOverlay()
        ttsManager.stop()
        _floatingTtsBarActive.value = false
    }

    private val _liveCameraState = MutableStateFlow(LiveCameraUiState())
    val liveCameraState: StateFlow<LiveCameraUiState> = _liveCameraState.asStateFlow()

    private var liveCameraFrameProvider: (() -> android.graphics.Bitmap?)? = null
    private var liveCameraJob: Job? = null
    private val liveCameraTurns = ArrayDeque<Pair<String, String>>()

    fun registerLiveCameraFrameProvider(provider: (() -> android.graphics.Bitmap?)?) {
        liveCameraFrameProvider = provider
    }

    fun openLiveCamera() {
        ttsManager.stop()
        speechManager.stopListening()
        if (WakeWordBridge.isServiceRunning.value) {
            WakeWordService.stop(appContext)
        }
        _liveCameraState.value = LiveCameraUiState()
        _liveCameraOpen.value = true
    }

    fun openCameraToTakePhoto(frontCamera: Boolean = false, autoCapture: Boolean = true) {
        ttsManager.stop()
        speechManager.stopListening()
        if (WakeWordBridge.isServiceRunning.value) {
            WakeWordService.stop(appContext)
        }
        _liveCameraState.value = LiveCameraUiState(
            initialLensFront = frontCamera,
            autoCapturePhoto = autoCapture
        )
        _liveCameraOpen.value = true
    }

    fun consumeAutoCapturePhoto() {
        _liveCameraState.value = _liveCameraState.value.copy(autoCapturePhoto = false)
    }

    fun closeLiveCamera() {
        liveCameraJob?.cancel()
        liveCameraJob = null
        speechManager.stopListening()
        ttsManager.stop()
        _liveCameraOpen.value = false
        resumeWakeServiceIfEnabled()
    }

    fun startLiveCameraVoiceTurn() {
        ttsManager.stop()
        speechManager.startListening()
    }

    fun analyzeCameraFrame(
        frame: android.graphics.Bitmap,
        userPrompt: String,
        isAutoWatch: Boolean = false
    ) {
        liveCameraJob?.cancel()
        _liveCameraState.value = _liveCameraState.value.copy(
            isAnalyzing = true,
            streamingText = "",
            lastUserPrompt = if (isAutoWatch) "Mod Auto Live" else userPrompt,
            error = null
        )
        val s = settings.value
        liveCameraJob = viewModelScope.launch {
            try {
                var finalReply = ""
                var finalEngine = ""
                LiveCameraVisionClient.analyzeFrameStream(
                    frame = frame,
                    userPrompt = userPrompt,
                    recentTurns = liveCameraTurns.toList(),
                    userName = s.userName,
                    fallbackConfig = FallbackAiConfig(
                        enabled = s.fallbackAiEnabled,
                        provider = s.fallbackProvider,
                        customEndpoint = s.fallbackEndpoint,
                        modelName = s.fallbackModel,
                        apiKey = s.fallbackApiKey
                    )
                ).collect { ev ->
                    when (ev) {
                        is LiveVisionEvent.Partial -> {
                            _liveCameraState.value = _liveCameraState.value.copy(
                                isAnalyzing = true,
                                streamingText = ev.textSoFar,
                                engineLabel = ev.engineLabel,
                                error = null
                            )
                        }
                        is LiveVisionEvent.Completed -> {
                            finalReply = ev.finalText
                            finalEngine = ev.engineLabel
                        }
                    }
                }
                if (finalReply.isNotBlank()) {
                    _activeAiEngine.value = finalEngine
                    _liveCameraState.value = _liveCameraState.value.copy(
                        isAnalyzing = false,
                        streamingText = finalReply,
                        engineLabel = finalEngine,
                        error = null
                    )
                    if (!isAutoWatch) {
                        if (liveCameraTurns.size >= 6) liveCameraTurns.removeFirst()
                        liveCameraTurns.addLast(userPrompt to finalReply)
                        localRepo.addMessage("user", "[Cameră Live] $userPrompt", isVoice = false)
                        localRepo.addMessage("model", finalReply, isVoice = false)
                    }
                    if (s.ttsEnabled) {
                        lastTurnWasVoice = !isAutoWatch
                        ttsManager.speak(finalReply)
                    }
                } else {
                    _liveCameraState.value = _liveCameraState.value.copy(
                        isAnalyzing = false,
                        error = "Nu am obținut niciun răspuns pentru imagine."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Eroare analiză cameră live", e)
                _liveCameraState.value = _liveCameraState.value.copy(
                    isAnalyzing = false,
                    error = JarvisAiRepository.mapErrorToRomanian(e)
                )
            } finally {
                if (!frame.isRecycled) frame.recycle()
            }
        }
    }

    private val ttsManager = RomanianTtsManager(appContext) {
        if (lastTurnWasVoice && settings.value.continuousVoice && !_liveCameraOpen.value) {
            viewModelScope.launch(Dispatchers.Main) {
                speechManager.startListening()
            }
        }
    }

    private val speechManager = RomanianSpeechManager(
        context = appContext,
        onFinalResult = { spokenText ->
            if (_liveCameraOpen.value) {
                val frame = liveCameraFrameProvider?.invoke()
                if (frame != null) {
                    analyzeCameraFrame(frame = frame, userPrompt = spokenText, isAutoWatch = false)
                } else {
                    _liveCameraState.value = _liveCameraState.value.copy(
                        error = "Camera nu a putut captura cadrul. Încearcă din nou."
                    )
                }
            } else {
                submitUserMessage(spokenText, isVoice = true)
            }
        },
        onErrorMessage = { errorMsg ->
            if (_liveCameraOpen.value) {
                _liveCameraState.value = _liveCameraState.value.copy(error = errorMsg)
            } else {
                _statusBanner.value = errorMsg
            }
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
        viewModelScope.launch {
            WakeWordBridge.lastError.collect { err ->
                if (!err.isNullOrBlank()) {
                    _statusBanner.value = err
                }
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

    fun queueGamePilotForApp(app: ResolvedApp) {
        if (AccessibilityBridge.getService() == null) {
            _pendingAction.value = buildAccessibilityPending("Pilot Jocuri AI (${app.label})")
        } else {
            _pendingAction.value = PendingAction.StartGamePilot(app = app, gameLabel = app.label)
        }
    }

    fun queueGamePilotCurrentScreen() {
        if (AccessibilityBridge.getService() == null) {
            _pendingAction.value = buildAccessibilityPending("Pilot Jocuri AI")
        } else {
            _pendingAction.value = PendingAction.StartGamePilot(app = null, gameLabel = "Jocul activ")
        }
    }

    fun toggleGamePilotPause() {
        GamePilotController.togglePause()
    }

    fun stopGamePilot() {
        GamePilotController.stop(
            reason = "Pilotul de jocuri AI a fost oprit la cererea ta.",
            onLogEvent = { msg ->
                viewModelScope.launch { localRepo.addMessage("system", msg) }
            }
        )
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
                _activeAiEngine.value = "Local"
                finishAssistantReply("Este ora $timeStr, $dateStr.", isVoice)
                return@launch
            }

            // 1b. Utilitare locale instant (100% offline, fără AI!)
            if ("cata baterie" in norm || "stare telefon" in norm || "status telefon" in norm || "cat spatiu" in norm || "cat ram" in norm || "baterie" == norm) {
                _activeAiEngine.value = "Local"
                finishAssistantReply(LocalUtilities.readPhoneStatusReport(appContext), isVoice)
                return@launch
            }
            if ("genereaza parola" in norm || "genereaza o parola" in norm || "parola sigura" in norm || norm == "o parola") {
                val len = Regex("(\\d{1,2})").find(norm)?.groupValues?.get(1)?.toIntOrNull() ?: 16
                val pwd = LocalUtilities.generateSecurePassword(len)
                _activeAiEngine.value = "Local"
                finishAssistantReply("Parolă sigură generată (${len.coerceIn(8, 32)} caractere):\n$pwd", isVoice)
                return@launch
            }
            if ("da cu banul" in norm || "arunca banul" in norm || "cap sau pajura" in norm) {
                _activeAiEngine.value = "Local"
                finishAssistantReply(LocalUtilities.flipCoin(), isVoice)
                return@launch
            }
            if ("arunca zarul" in norm || "da cu zarul" in norm) {
                val sides = Regex("(\\d{1,3})\\s*fete").find(norm)?.groupValues?.get(1)?.toIntOrNull() ?: 6
                _activeAiEngine.value = "Local"
                finishAssistantReply(LocalUtilities.rollDice(sides), isVoice)
                return@launch
            }
            if ("numar aleatoriu" in norm || "alege un numar" in norm) {
                val nums = Regex("\\d+").findAll(norm).mapNotNull { it.value.toIntOrNull() }.toList()
                val reply = if (nums.size >= 2) LocalUtilities.randomNumber(nums[0], nums[1])
                else if (nums.size == 1) LocalUtilities.randomNumber(1, nums[0])
                else LocalUtilities.randomNumber(1, 100)
                _activeAiEngine.value = "Local"
                finishAssistantReply(reply, isVoice)
                return@launch
            }
            val unitResult = LocalUtilities.tryConvertUnits(text)
            if (unitResult != null) {
                _activeAiEngine.value = "Local"
                finishAssistantReply(unitResult, isVoice)
                return@launch
            }

            // 1c. Centru de Comandă / Unelte, Agent Autonom, Rutine & Distracție Offline
            when {
                norm in listOf("agent", "agent ai", "agent autonom", "deschide agent", "deschide agentul", "fa orice", "rutine", "deschide rutine") -> {
                    _activeAiEngine.value = "Local"
                    openPhoneAgent()
                    finishAssistantReply("Am deschis Agentul Autonom AI și panoul de rutine multi-pas.", isVoice)
                    return@launch
                }
                norm == "opreste agentul" || norm == "stop agent" -> {
                    _activeAiEngine.value = "Local"
                    stopPhoneAgent()
                    finishAssistantReply("Am oprit Agentul Autonom AI.", isVoice)
                    return@launch
                }
                norm.startsWith("agent ") || norm.startsWith("agent: ") || norm.startsWith("fa pe telefon ") || norm.startsWith("ocupa-te tu sa ") -> {
                    val goal = text.replaceFirst(
                        Regex("^(agent\\s*:?\\s*|f[ăa]\\s+pe\\s+telefon\\s+|ocup[ăa]-te\\s+tu\\s+s[ăa]\\s+)", RegexOption.IGNORE_CASE),
                        ""
                    ).trim()
                    if (goal.isNotBlank()) {
                        _activeAiEngine.value = "Local"
                        if (AccessibilityBridge.getService() == null) {
                            _pendingAction.value = buildAccessibilityPending("Agent Autonom AI")
                            finishAssistantReply(accessibilityNoticeMessage("Agent Autonom AI"), isVoice)
                        } else {
                            _pendingAction.value = PendingAction.StartPhoneAgent(goal)
                            finishAssistantReply("Am pregătit Agentul Autonom pentru: „$goal”. Confirmă mai jos.", isVoice)
                        }
                        return@launch
                    }
                }
                norm.startsWith("ruleaza rutina ") || norm.startsWith("rutina ") -> {
                    val rQuery = norm.removePrefix("ruleaza rutina ").removePrefix("rutina ").trim()
                    val allRoutines = RoutineCatalog.decode(settings.value.customRoutinesJson) + RoutineCatalog.starterRoutines
                    val match = allRoutines.firstOrNull { RomanianTextUtils.normalizeForSearch(it.name).contains(rQuery) }
                    if (match != null) {
                        _activeAiEngine.value = "Local"
                        runRoutine(match)
                        finishAssistantReply("Am pornit rutina „${match.name}”.", isVoice)
                        return@launch
                    }
                }
                norm in listOf("unelte", "deschide unelte", "centru de comanda", "panou unelte", "toolbox") -> {
                    _activeAiEngine.value = "Local"
                    openToolbox(ToolboxTab.ACTIONS)
                    finishAssistantReply("Am deschis Centrul de Comandă JARVIS.", isVoice)
                    return@launch
                }
                "busola" in norm || "nivela" in norm || "boloboc" in norm || "luxmetru" in norm || "senzori" == norm -> {
                    _activeAiEngine.value = "Local"
                    openToolbox(ToolboxTab.SENSORS)
                    finishAssistantReply("Am deschis panoul de senzori live (Busolă, Nivelă, Luminometru).", isVoice)
                    return@launch
                }
                "cronometru" in norm || "pomodoro" in norm || "mod focus" in norm -> {
                    _activeAiEngine.value = "Local"
                    openToolbox(ToolboxTab.TIMERS)
                    finishAssistantReply("Am deschis Temporizatorul Focus și Cronometrul live.", isVoice)
                    return@launch
                }
                "buna dimineata" in norm || "raport dimineata" in norm || "briefing" in norm -> {
                    _activeAiEngine.value = "Local"
                    val holiday = SeasonalHolidayManager.resolve(settings.value.holidayMode).greetingRo
                    finishAssistantReply(ToolboxHelpers.buildMorningBriefing(appContext, settings.value.userName, holiday), isVoice)
                    return@launch
                }
                "raport complet" in norm || "diagnostic telefon" in norm || "uptime" in norm || "cat a mers telefonul" in norm -> {
                    _activeAiEngine.value = "Local"
                    finishAssistantReply(ToolboxHelpers.buildExtendedDeviceReport(appContext), isVoice)
                    return@launch
                }
                norm.startsWith("cod morse ") || norm.startsWith("morse ") -> {
                    val payload = text.substringAfter("morse ", "").trim()
                    _activeAiEngine.value = "Local"
                    finishAssistantReply("Cod Morse: ${ToolboxHelpers.toMorse(payload)}", isVoice)
                    return@launch
                }
                norm.startsWith("base64 ") -> {
                    val payload = text.substringAfter(" ", "").trim()
                    _activeAiEngine.value = "Local"
                    finishAssistantReply("Base64: ${ToolboxHelpers.encodeBase64(payload)}", isVoice)
                    return@launch
                }
                norm.startsWith("inverseaza ") -> {
                    val payload = text.substringAfter(" ", "").trim()
                    _activeAiEngine.value = "Local"
                    finishAssistantReply("Text inversat: ${payload.reversed()}", isVoice)
                    return@launch
                }
                norm.startsWith("alege dintre ") || norm.startsWith("alege intre ") -> {
                    val payload = text.substringAfter("dintre ").substringAfter("intre ").trim()
                    _activeAiEngine.value = "Local"
                    finishAssistantReply(ToolboxHelpers.pickRandomOption(payload), isVoice)
                    return@launch
                }
                "bacsis" in norm || "reducere" in norm -> {
                    val nums = Regex("\\d+(?:[.,]\\d+)?").findAll(norm).mapNotNull {
                        it.value.replace(',', '.').toDoubleOrNull()
                    }.toList()
                    if (nums.size >= 2) {
                        _activeAiEngine.value = "Local"
                        val reply = if ("bacsis" in norm) {
                            ToolboxHelpers.calculateTip(nums[0], nums[1], nums.getOrNull(2)?.toInt() ?: 1)
                        } else {
                            ToolboxHelpers.calculateDiscount(nums[0], nums[1])
                        }
                        finishAssistantReply(reply, isVoice)
                        return@launch
                    }
                }
                "citeste clipboard" in norm || norm == "clipboard" -> {
                    _activeAiEngine.value = "Local"
                    val clip = ToolboxHelpers.readClipboardText(appContext)
                    finishAssistantReply(clip ?: "Clipboard-ul este gol.", isVoice)
                    return@launch
                }
                "sfera magica" in norm || "magic 8" in norm || "8 ball" in norm -> {
                    _activeAiEngine.value = "Local"
                    finishAssistantReply(ToolboxHelpers.magic8Ball(), isVoice)
                    return@launch
                }
                "spune o gluma" in norm || "un banc" in norm || norm == "gluma" -> {
                    _activeAiEngine.value = "Local"
                    finishAssistantReply(ToolboxHelpers.randomJoke(), isVoice)
                    return@launch
                }
                "fapt interesant" in norm || "stiai ca" in norm -> {
                    _activeAiEngine.value = "Local"
                    finishAssistantReply(ToolboxHelpers.randomFact(), isVoice)
                    return@launch
                }
                "citat motivational" in norm || norm == "citat" || "un citat" in norm -> {
                    _activeAiEngine.value = "Local"
                    finishAssistantReply(ToolboxHelpers.randomQuote(), isVoice)
                    return@launch
                }
            }

            // 2. Verificăm calcul matematic sigur local (funcționează și offline!)
            val mathResult = RomanianTextUtils.tryEvaluateMath(text)
            if (mathResult != null) {
                _activeAiEngine.value = "Local"
                val reply = "Rezultatul calculului este $mathResult."
                finishAssistantReply(reply, isVoice)
                return@launch
            }

            // 3. Verificăm comenzi directe clare pe telefon
            val localCmd = CommandParser.parseLocalCommand(text)
            if (localCmd != null) {
                _activeAiEngine.value = "Local"
                val actionMsg = preparePendingActionFromCommand(localCmd)
                finishAssistantReply(actionMsg, isVoice)
                return@launch
            }

            // 3b. Căutare directă Wikipedia RO (fără limită Gemini)
            if (norm.startsWith("wikipedia ") || norm.startsWith("cauta pe wikipedia ")) {
                _aiTurnState.value = AiTurnState.Thinking
                val wikiRes = FallbackAiClient.queryWikipediaRomanian(text)
                wikiRes.fold(
                    onSuccess = { result ->
                        _activeAiEngine.value = result.engineLabel
                        _connectionStatus.value = AiConnectionStatus.CONNECTED
                        finishAssistantReply(result.text, isVoice)
                    },
                    onFailure = { err ->
                        val msg = err.localizedMessage ?: "Nu am găsit rezultate pe Wikipedia RO."
                        _aiTurnState.value = AiTurnState.Error(msg)
                        localRepo.addMessage(role = "system", text = msg, isVoice = false)
                    }
                )
                return@launch
            }

            // 4. Trimitem conversația către Google Gemini (cu failover automat la model non-Gemini!)
            _aiTurnState.value = AiTurnState.Thinking
            val history = localRepo.getRecentMessages(limit = 20)
                .dropLast(1) // excludem mesajul tocmai inserat
            val currentSettings = settings.value
            val holidayGreeting = SeasonalHolidayManager.resolve(currentSettings.holidayMode).greetingRo
            val liveContextLine = SimpleDateFormat("EEEE, d MMMM yyyy, HH:mm", Locale.forLanguageTag("ro-RO"))
                .format(Date())
            try {
                aiRepo.sendMessageStream(
                    userMessage = text,
                    historyEntities = history,
                    userName = currentSettings.userName,
                    liveInternetEnabled = currentSettings.liveInternetEnabled,
                    detailedAnswersEnabled = currentSettings.detailedAnswersEnabled,
                    holidayGreeting = holidayGreeting,
                    deviceContextLine = "Data și ora curentă pe telefon: $liveContextLine."
                ).collect { event ->
                    when (event) {
                        is AiStreamEvent.Partial -> {
                            _aiTurnState.value = AiTurnState.Streaming(event.fullTextSoFar)
                        }
                        is AiStreamEvent.Completed -> {
                            _connectionStatus.value = AiConnectionStatus.CONNECTED
                            _activeAiEngine.value = "Gemini"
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
                Log.e(TAG, "Eroare răspuns Gemini; încerc fallback non-Gemini", e)
                if (currentSettings.fallbackAiEnabled && aiRepo.isNetworkAvailable()) {
                    val sysPrompt = aiRepo.buildSystemInstructionText(
                        holidayGreeting = holidayGreeting,
                        liveInternetEnabled = currentSettings.liveInternetEnabled,
                        detailedAnswersEnabled = currentSettings.detailedAnswersEnabled,
                        userName = currentSettings.userName,
                        deviceContextLine = "Data și ora curentă pe telefon: $liveContextLine."
                    )
                    val userScopedMsg = if (currentSettings.userName.isNotBlank() && history.isEmpty()) {
                        "(Numele utilizatorului este ${currentSettings.userName}.) $text"
                    } else text
                    val fbResult = FallbackAiClient.generateReply(
                        userMessage = userScopedMsg,
                        history = history,
                        systemPrompt = sysPrompt,
                        config = FallbackAiConfig(
                            enabled = true,
                            provider = currentSettings.fallbackProvider,
                            customEndpoint = currentSettings.fallbackEndpoint,
                            modelName = currentSettings.fallbackModel,
                            apiKey = currentSettings.fallbackApiKey
                        )
                    )
                    val succeeded = fbResult.getOrNull()
                    if (succeeded != null) {
                        _connectionStatus.value = AiConnectionStatus.CONNECTED
                        _activeAiEngine.value = succeeded.engineLabel
                        val (cleanRaw, cmdJson) = aiRepo.extractCommand(succeeded.text)
                        val cmd = cmdJson?.let { CommandParser.parseFromJson(it) }
                        val extraNote = if (cmd != null) "\n" + preparePendingActionFromCommand(cmd) else ""
                        val notice = "\n\n(Răspuns prin ${succeeded.engineLabel} — rezervă automată non-Gemini)"
                        finishAssistantReply(cleanRaw.ifBlank { succeeded.text } + extraNote + notice, isVoice)
                        return@launch
                    } else {
                        Log.e(TAG, "Fallback non-Gemini a eșuat", fbResult.exceptionOrNull())
                    }
                }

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
            "CALL_PRIVATE" -> {
                val prefix = cmd.body.ifBlank { "#31#" }
                if (CommandParser.isPhoneNumber(cmd.target)) {
                    val clean = cmd.target.trim()
                    _pendingAction.value = PendingAction.DialContact(clean, clean, isPrivate = true, privatePrefix = prefix)
                    "Am pregătit apelatorul cu număr privat ($prefix$clean). Confirmă mai jos."
                } else if (!ContactsHelper.hasContactsPermission(appContext)) {
                    _pendingAction.value = PendingAction.RequestContactsPermission(
                        pendingQuery = cmd.target,
                        purpose = ContactActionPurpose.CALL_PRIVATE
                    )
                    "Am nevoie de permisiunea de citire a contactelor pentru a-l găsi pe „${cmd.target}” și a-l suna cu număr privat."
                } else {
                    resolveContactForAction(cmd.target, ContactActionPurpose.CALL_PRIVATE, prefix)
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
            "OPEN_APP", "OPEN_SETTINGS" -> {
                val target = withContext(Dispatchers.IO) {
                    UniversalOpener.resolve(appContext, cmd.target)
                }
                when (target) {
                    is UniversalOpenTarget.InstalledApp -> {
                        _pendingAction.value = PendingAction.OpenApp(target.app)
                        "Am găsit aplicația ${target.app.label}. Te rog confirmă mai jos pentru a o deschide."
                    }
                    is UniversalOpenTarget.SystemSetting -> {
                        _pendingAction.value = PendingAction.OpenSetting(target.action, target.labelRo)
                        "Am pregătit deschiderea secțiunii ${target.labelRo}. Confirmă mai jos."
                    }
                    is UniversalOpenTarget.SystemIntent -> {
                        UniversalOpener.execute(appContext, target, ::openInternalDestination)
                            .getOrElse { err -> "Nu am putut deschide ${target.labelRo}: ${err.localizedMessage ?: "eroare sistem"}" }
                    }
                    is UniversalOpenTarget.Website -> {
                        _pendingAction.value = PendingAction.OpenWebsite(target.url)
                        "Am pregătit deschiderea ${target.labelRo} în browser. Confirmă mai jos."
                    }
                    is UniversalOpenTarget.InternalScreen -> {
                        openInternalDestination(target.screen)
                        "Am deschis ${target.labelRo}."
                    }
                    is UniversalOpenTarget.NotFoundOfferSearch -> {
                        _pendingAction.value = PendingAction.OpenWebsite(target.googleUrl)
                        "Nu am găsit aplicația „${target.rawQuery}” instalată — am pregătit căutarea pe Google (sau o poți căuta în Play Store din Unelte → Deschide ORICE)."
                    }
                }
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
                    _pendingAction.value = buildAccessibilityPending(globalAction.labelRo)
                    accessibilityNoticeMessage(globalAction.labelRo)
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
                    _pendingAction.value = buildAccessibilityPending(direction.labelRo)
                    accessibilityNoticeMessage(direction.labelRo)
                } else {
                    _pendingAction.value = PendingAction.GestureSwipe(direction)
                    "Am pregătit gestul „${direction.labelRo}”. Confirmă mai jos."
                }
            }
            "CLICK_TEXT" -> {
                val label = cmd.target.trim()
                if (label.isBlank()) return "Spune-mi pe ce buton sau text vrei să apăs."
                if (AccessibilityBridge.getService() == null) {
                    _pendingAction.value = buildAccessibilityPending("Apasă pe „$label”")
                    accessibilityNoticeMessage("Apasă pe „$label”")
                } else {
                    _pendingAction.value = PendingAction.ClickOnScreen(label)
                    "Am pregătit apăsarea pe „$label”. Confirmă mai jos."
                }
            }
            "TYPE_TEXT" -> {
                val textToType = cmd.target.trim()
                if (textToType.isBlank()) return "Spune-mi ce text vrei să scriu."
                if (AccessibilityBridge.getService() == null) {
                    _pendingAction.value = buildAccessibilityPending("Scrie text pe ecran")
                    accessibilityNoticeMessage("Scrie text pe ecran")
                } else {
                    _pendingAction.value = PendingAction.TypeOnScreen(textToType)
                    "Am pregătit introducerea textului „$textToType”. Confirmă mai jos."
                }
            }
            "READ_SCREEN" -> {
                if (AccessibilityBridge.getService() == null) {
                    _pendingAction.value = buildAccessibilityPending("Citește ecranul")
                    accessibilityNoticeMessage("Citește ecranul")
                } else {
                    _pendingAction.value = PendingAction.ReadScreen
                    "Confirmă mai jos pentru a citi textul vizibil pe ecran."
                }
            }
            "SET_TIMER" -> {
                val secs = cmd.target.toIntOrNull()?.coerceAtLeast(1) ?: 300
                _pendingAction.value = PendingAction.SetTimer(secs, cmd.body)
                "Am pregătit timerul. Confirmă mai jos pentru a-l porni."
            }
            "SET_ALARM" -> {
                val parts = cmd.target.replace('.', ':').split(':')
                val hour = (parts.getOrNull(0)?.trim()?.toIntOrNull() ?: 8).coerceIn(0, 23)
                val minute = (parts.getOrNull(1)?.trim()?.toIntOrNull() ?: 0).coerceIn(0, 59)
                _pendingAction.value = PendingAction.SetAlarm(hour, minute, cmd.body)
                String.format(Locale.US, "Am pregătit alarma pentru %02d:%02d. Confirmă mai jos.", hour, minute)
            }
            "ADD_CALENDAR" -> {
                val mins = if (cmd.timeMinutes > 0) cmd.timeMinutes else 60
                val beginMillis = System.currentTimeMillis() + mins * 60_000L
                val friendly = SimpleDateFormat("HH:mm, d MMM", Locale.forLanguageTag("ro-RO"))
                    .format(Date(beginMillis))
                _pendingAction.value = PendingAction.AddCalendarEvent(
                    eventTitle = cmd.target.ifBlank { "Eveniment JARVIS" },
                    beginMillis = beginMillis,
                    friendlyWhen = friendly
                )
                "Am pregătit evenimentul pentru $friendly. Confirmă mai jos."
            }
            "OPEN_MAPS" -> {
                _pendingAction.value = PendingAction.OpenMaps(cmd.target)
                "Am pregătit navigarea/căutarea pe hartă pentru „${cmd.target}”. Confirmă mai jos."
            }
            "YOUTUBE_SEARCH" -> {
                _pendingAction.value = PendingAction.SearchYouTube(cmd.target)
                "Am pregătit căutarea pe YouTube pentru „${cmd.target}”. Confirmă mai jos."
            }
            "OPEN_WHATSAPP" -> {
                _pendingAction.value = PendingAction.OpenWhatsApp(cmd.target, cmd.body)
                "Am pregătit mesajul WhatsApp. Confirmă mai jos."
            }
            "COMPOSE_EMAIL" -> {
                _pendingAction.value = PendingAction.ComposeEmail(cmd.target, "Mesaj de la JARVIS", cmd.body)
                "Am pregătit emailul către ${cmd.target.ifBlank { "destinatar" }}. Confirmă mai jos."
            }
            "SHARE_TEXT" -> {
                _pendingAction.value = PendingAction.ShareText(cmd.target)
                "Am pregătit textul pentru distribuire. Confirmă mai jos."
            }
            "STOP_GAME_PILOT" -> {
                GamePilotController.stop("Pilotul de jocuri AI a fost oprit.")
                "Am oprit Pilotul de Jocuri AI."
            }
            "GENERATE_IMAGE" -> {
                val prompt = cmd.target.ifBlank { cmd.body }.trim()
                openImageStudio(initialPrompt = prompt, autoGenerate = prompt.isNotBlank())
                if (prompt.isNotBlank()) "Deschid Studio Imagini AI și generez „$prompt”…"
                else "Deschid Studio Imagini AI."
            }
            "TAKE_PHOTO" -> {
                val isSelfie = cmd.target.equals("front", ignoreCase = true) ||
                    cmd.target.equals("selfie", ignoreCase = true)
                val auto = !cmd.body.equals("manual", ignoreCase = true)
                openCameraToTakePhoto(frontCamera = isSelfie, autoCapture = auto)
                if (isSelfie) "Pregătesc selfie-ul — zâmbește, declanșez în 3 secunde!"
                else "Pregătesc camera — fac poza în 3 secunde!"
            }
            "START_PHONE_AGENT" -> {
                val goal = cmd.target.ifBlank { cmd.body }.trim()
                if (AccessibilityBridge.getService() == null) {
                    _pendingAction.value = buildAccessibilityPending("Agent Autonom AI")
                    accessibilityNoticeMessage("Agent Autonom AI")
                } else if (goal.isBlank()) {
                    openPhoneAgent()
                    "Deschid Agentul Autonom AI."
                } else {
                    _pendingAction.value = PendingAction.StartPhoneAgent(goal)
                    "Am pregătit Agentul Autonom AI pentru „$goal”. Confirmă mai jos."
                }
            }
            "OPEN_LIVE_CAMERA" -> {
                openLiveCamera()
                "Deschid modul Cameră Live…"
            }
            "OPEN_PRANK_PANEL" -> {
                openPrankPanel()
                "Deschid Panoul de Farse!"
            }
            "PLAY_GAME" -> {
                if (AccessibilityBridge.getService() == null) {
                    _pendingAction.value = buildAccessibilityPending("Pilot Jocuri AI")
                    accessibilityNoticeMessage("Pilot Jocuri AI")
                } else if (cmd.target.isBlank()) {
                    _pendingAction.value = PendingAction.StartGamePilot(app = null, gameLabel = "Jocul activ", goal = cmd.body)
                    "Confirmă mai jos și treci imediat pe joc — preiau ecranul în 3 secunde!"
                } else {
                    val found = withContext(Dispatchers.IO) {
                        PhoneActions.findInstalledApp(appContext, cmd.target)
                    }
                    if (found != null) {
                        _pendingAction.value = PendingAction.StartGamePilot(app = found, gameLabel = found.label, goal = cmd.body)
                        "Am găsit „${found.label}”. Confirmă mai jos pentru a porni Pilotul AI cu viziune."
                    } else {
                        "Nu am găsit jocul „${cmd.target}” instalat pe telefon. Apasă „Joacă un joc” ca să îl alegi din listă."
                    }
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
                    ContactActionPurpose.CALL_PRIVATE -> {
                        val prefix = smsBody.ifBlank { "#31#" }
                        _pendingAction.value = PendingAction.DialContact(
                            single.displayName,
                            single.phoneNumber,
                            isPrivate = true,
                            privatePrefix = prefix
                        )
                        "Am găsit contactul ${single.displayName}. Confirmă mai jos pentru apel cu număr privat ($prefix)."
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
            ContactActionPurpose.CALL_PRIVATE ->
                PendingAction.DialContact(
                    entry.displayName,
                    entry.phoneNumber,
                    isPrivate = true,
                    privatePrefix = smsBody.ifBlank { "#31#" }
                )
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
                    val result = if (action.isPrivate) {
                        PhoneActions.openPrivateDialer(appContext, action.phoneNumber, action.privatePrefix)
                    } else {
                        PhoneActions.openDialer(appContext, action.phoneNumber)
                    }
                    result.fold(
                        onSuccess = {
                            if (action.isPrivate) {
                                "Am deschis apelatorul cu număr privat (${action.privatePrefix}) pentru ${action.contactName}."
                            } else {
                                "Am deschis apelatorul pentru ${action.contactName}."
                            }
                        },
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
                        accessibilityNoticeMessage(action.globalAction.labelRo)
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
                        accessibilityNoticeMessage(action.direction.labelRo)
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
                        accessibilityNoticeMessage("Apasă pe „${action.targetText}”")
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
                        accessibilityNoticeMessage("Scrie text pe ecran")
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
                        accessibilityNoticeMessage("Citește ecranul")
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
                    if (action.needsRestart) {
                        "Am deschis Accesibilitate. Oprește și repornește JARVIS o dată ca Android să reconecteze serviciul."
                    } else {
                        "Am deschis Setările de Accesibilitate. Găsește „Aplicații instalate → JARVIS” și activează comutatorul."
                    }
                }
                is PendingAction.SetTimer -> {
                    PhoneActions.setTimer(appContext, action.durationSeconds, action.label).fold(
                        onSuccess = { "Am deschis aplicația Ceas cu timerul pregătit." },
                        onFailure = { "Nu am putut seta timerul: ${it.localizedMessage}" }
                    )
                }
                is PendingAction.SetAlarm -> {
                    PhoneActions.setAlarm(appContext, action.hour, action.minute, action.label).fold(
                        onSuccess = { String.format(Locale.US, "Am pregătit alarma la %02d:%02d.", action.hour, action.minute) },
                        onFailure = { "Nu am putut seta alarma: ${it.localizedMessage}" }
                    )
                }
                is PendingAction.AddCalendarEvent -> {
                    PhoneActions.addCalendarEvent(appContext, action.eventTitle, action.beginMillis).fold(
                        onSuccess = { "Am deschis Calendarul pentru „${action.eventTitle}”." },
                        onFailure = { "Nu am putut deschide Calendarul: ${it.localizedMessage}" }
                    )
                }
                is PendingAction.OpenMaps -> {
                    PhoneActions.openMapsSearch(appContext, action.query).fold(
                        onSuccess = { "Am deschis harta pentru „${action.query}”." },
                        onFailure = { "Nu am putut deschide harta: ${it.localizedMessage}" }
                    )
                }
                is PendingAction.SearchYouTube -> {
                    PhoneActions.searchYouTube(appContext, action.query).fold(
                        onSuccess = { "Am deschis căutarea YouTube pentru „${action.query}”." },
                        onFailure = { "Nu am putut deschide YouTube: ${it.localizedMessage}" }
                    )
                }
                is PendingAction.OpenWhatsApp -> {
                    PhoneActions.openWhatsAppMessage(appContext, action.targetPhone, action.messageBody).fold(
                        onSuccess = { "Am deschis WhatsApp cu mesajul pregătit." },
                        onFailure = { "Nu am putut deschide WhatsApp: ${it.localizedMessage}" }
                    )
                }
                is PendingAction.ComposeEmail -> {
                    PhoneActions.openEmailComposer(appContext, action.recipient, action.subject, action.body).fold(
                        onSuccess = { "Am deschis aplicația de email." },
                        onFailure = { "Nu am putut deschide aplicația de email: ${it.localizedMessage}" }
                    )
                }
                is PendingAction.ShareText -> {
                    PhoneActions.shareText(appContext, action.textToShare).fold(
                        onSuccess = { "Am deschis meniul de distribuire." },
                        onFailure = { "Nu am putut distribui textul: ${it.localizedMessage}" }
                    )
                }
                is PendingAction.StartGamePilot -> {
                    val s = settings.value
                    val res = GamePilotController.start(
                        context = appContext,
                        targetApp = action.app,
                        gameLabel = action.gameLabel,
                        goal = action.goal,
                        fallbackConfigProvider = {
                            FallbackAiConfig(
                                enabled = s.fallbackAiEnabled,
                                provider = s.fallbackProvider,
                                customEndpoint = s.fallbackEndpoint,
                                modelName = s.fallbackModel,
                                apiKey = s.fallbackApiKey
                            )
                        },
                        onLogEvent = { msg ->
                            viewModelScope.launch { localRepo.addMessage("system", msg) }
                        }
                    )
                    res.fold(
                        onSuccess = { it },
                        onFailure = { it.localizedMessage ?: "Nu am putut porni Pilotul de Jocuri AI." }
                    )
                }
                is PendingAction.StartPhoneAgent -> {
                    startPhoneAgentDirect(action.goal).fold(
                        onSuccess = { it },
                        onFailure = { it.localizedMessage ?: "Nu am putut porni Agentul Autonom AI." }
                    )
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

    fun queuePrivateDialConfirmation(entry: DeviceContactEntry, prefix: String = "#31#") {
        _pendingAction.value = PendingAction.DialContact(
            contactName = entry.displayName,
            phoneNumber = entry.phoneNumber,
            isPrivate = true,
            privatePrefix = prefix
        )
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

    fun setFallbackAiEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsRepo.setFallbackAiEnabled(enabled)
    }

    fun setFallbackProvider(provider: FallbackProvider) = viewModelScope.launch {
        settingsRepo.setFallbackProvider(provider)
    }

    fun setFallbackEndpoint(endpoint: String) = viewModelScope.launch {
        settingsRepo.setFallbackEndpoint(endpoint)
    }

    fun setFallbackModel(model: String) = viewModelScope.launch {
        settingsRepo.setFallbackModel(model)
    }

    fun setFallbackApiKey(apiKey: String) = viewModelScope.launch {
        settingsRepo.setFallbackApiKey(apiKey)
    }

    fun testFallbackAiConnection() {
        viewModelScope.launch {
            val s = settings.value
            if (!aiRepo.isNetworkAvailable()) {
                _statusBanner.value = "Nu există internet pentru testarea modelului de rezervă."
                return@launch
            }
            _statusBanner.value = "Se testează modelul non-Gemini (${s.fallbackProvider.labelRo.substringBefore(" (")})…"
            val res = FallbackAiClient.generateReply(
                userMessage = "Răspunde scurt într-o singură propoziție în română: confirmă că ești activ.",
                history = emptyList(),
                systemPrompt = "Ești JARVIS. Răspunde strict în limba română, foarte scurt.",
                config = FallbackAiConfig(
                    enabled = true,
                    provider = s.fallbackProvider,
                    customEndpoint = s.fallbackEndpoint,
                    modelName = s.fallbackModel,
                    apiKey = s.fallbackApiKey
                )
            )
            res.fold(
                onSuccess = {
                    _activeAiEngine.value = it.engineLabel
                    _statusBanner.value = "Fallback activ (${it.engineLabel}): ${it.text.take(90)}"
                },
                onFailure = { err ->
                    _statusBanner.value = "Fallback indisponibil: ${err.localizedMessage ?: "eroare de rețea"}"
                }
            )
        }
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
            WakeWordBridge.clearError()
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
        if (enabled) {
            WakeWordBridge.clearError()
            val startRes = WakeWordService.start(appContext, settings.value.wakeWordPhrase)
            if (startRes.isSuccess) {
                settingsRepo.setBackgroundListening(true)
                settingsRepo.setWakeWordEnabled(true)
                _statusBanner.value = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    "Ascultare pornită pentru „${settings.value.wakeWordPhrase}”. O notificare vizibilă va rămâne activă."
                } else {
                    "Ascultare în fundal pornită pentru „${settings.value.wakeWordPhrase}”."
                }
            } else {
                settingsRepo.setBackgroundListening(false)
                _statusBanner.value = startRes.exceptionOrNull()?.localizedMessage
                    ?: "Nu s-a putut porni ascultarea în fundal."
            }
        } else {
            settingsRepo.setBackgroundListening(false)
            WakeWordService.stop(appContext)
            WakeWordBridge.clearError()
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
