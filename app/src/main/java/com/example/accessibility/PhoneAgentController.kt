package com.example.accessibility

import android.content.Context
import android.os.Build
import android.util.Log
import com.example.ai.AgentStepAction
import com.example.ai.FallbackAiConfig
import com.example.ai.PhoneAgentVisionClient
import com.example.system.PhoneActions
import com.example.system.UniversalOpenTarget
import com.example.system.UniversalOpener
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private const val TAG = "PhoneAgentController"
private const val MAX_AGENT_STEPS = 25

data class PhoneAgentState(
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val goal: String = "",
    val stepCount: Int = 0,
    val lastReason: String = "",
    val engineLabel: String = "",
    val historyLog: List<String> = emptyList(),
    val lastError: String? = null
)

/**
 * Agent autonom multi-pas pe telefonul Android (stil Operator AI):
 * vede ecranul, deschide aplicații, apasă butoane, scrie text, derulează și finalizează sarcini
 * cu bară plutitoare STOP / PAUZĂ și blocare strictă pentru aplicații bancare/parole.
 */
object PhoneAgentController {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var loopJob: Job? = null

    private val _state = MutableStateFlow(PhoneAgentState())
    val state: StateFlow<PhoneAgentState> = _state.asStateFlow()

    private val blockedFinancialKeywords = listOf(
        "wallet", "paypal", "revolut", "btpay", "ing.bank", "raiffeisen",
        "bcr", "brd", "bank", "banking", "authenticator", "keepass",
        "bitwarden", "1password"
    )

    fun start(
        context: Context,
        goal: String,
        fallbackConfigProvider: () -> FallbackAiConfig,
        onSpeak: ((String) -> Unit)? = null,
        onLogEvent: ((String) -> Unit)? = null
    ): Result<String> {
        val cleanGoal = goal.trim()
        if (cleanGoal.isBlank()) {
            return Result.failure(IllegalArgumentException("Scrie mai întâi ce vrei să facă JARVIS pe telefon."))
        }
        val svc = AccessibilityBridge.getService()
            ?: return Result.failure(
                IllegalStateException(
                    AccessibilityBridge.describeMissingOrUnbound(context, "Agent Autonom AI")
                )
            )
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return Result.failure(
                UnsupportedOperationException("Agentul Autonom cu viziune necesită Android 11+.")
            )
        }

        // Oprim pilotul de jocuri dacă era pornit ca să nu se suprapună
        GamePilotController.stop(silent = true)
        stop(silent = true)

        val installedApps = PhoneActions.listInstalledApps(context)
        val appNames = installedApps.map { it.label }

        _state.value = PhoneAgentState(
            isRunning = true,
            isPaused = false,
            goal = cleanGoal,
            stepCount = 0,
            lastReason = "Pornesc agentul (2s)…",
            engineLabel = "Pregătire",
            historyLog = listOf("Obiectiv: $cleanGoal")
        )
        pushOverlay(svc)
        onSpeak?.invoke("Am pornit agentul autonom. Folosește butonul STOP de sus dacă vrei să mă oprești.")

        loopJob = scope.launch {
            val recentSteps = ArrayDeque<String>()
            var consecutiveErrors = 0
            try {
                // Ieșim ușor din aplicația JARVIS dacă utilizatorul e încă în ea
                delay(1800L)

                while (_state.value.isRunning && _state.value.stepCount < MAX_AGENT_STEPS) {
                    val activeSvc = AccessibilityBridge.getService()
                    if (activeSvc == null) {
                        stop("Serviciul Accessibility s-a deconectat.", onLogEvent)
                        return@launch
                    }
                    if (_state.value.isPaused) {
                        pushOverlay(activeSvc)
                        delay(500L)
                        continue
                    }

                    val activePkg = activeSvc.getActivePackageName().lowercase()
                    if (activePkg.isNotBlank() && blockedFinancialKeywords.any { it in activePkg }) {
                        _state.value = _state.value.copy(
                            isPaused = true,
                            lastReason = "Blocat: aplicație bancară/parole"
                        )
                        pushOverlay(activeSvc)
                        onLogEvent?.invoke("Agentul AI s-a pus pe pauză automat pe o aplicație financiară / parole.")
                        delay(1200L)
                        continue
                    }

                    _state.value = _state.value.copy(lastReason = "Analizez ecranul…")
                    pushOverlay(activeSvc)

                    val shotRes = activeSvc.captureScreenBitmap(maxDimensionPx = 720)
                    val bitmap = shotRes.getOrNull()
                    if (bitmap == null) {
                        consecutiveErrors++
                        val err = shotRes.exceptionOrNull()?.localizedMessage ?: "Captură eșuată"
                        if (consecutiveErrors >= 3) {
                            stop("Agentul AI s-a oprit: $err", onLogEvent)
                            return@launch
                        }
                        delay(1400L)
                        continue
                    }

                    val textHints = activeSvc.readCompactScreenHints()
                    val decisionRes = try {
                        PhoneAgentVisionClient.decideNextStep(
                            screenshot = bitmap,
                            goal = cleanGoal,
                            activePackage = activePkg,
                            visibleTextHints = textHints,
                            availableAppNames = appNames,
                            recentSteps = recentSteps.toList(),
                            stepNumber = _state.value.stepCount + 1,
                            maxSteps = MAX_AGENT_STEPS,
                            fallbackConfig = fallbackConfigProvider()
                        )
                    } finally {
                        bitmap.recycle()
                    }

                    val decision = decisionRes.getOrNull()
                    if (decision == null) {
                        consecutiveErrors++
                        val err = decisionRes.exceptionOrNull()?.localizedMessage ?: "Eroare AI viziune"
                        if (consecutiveErrors >= 3) {
                            stop("Agentul AI s-a oprit: $err", onLogEvent)
                            return@launch
                        }
                        delay(1600L)
                        continue
                    }

                    consecutiveErrors = 0
                    val action = decision.action
                    when (action) {
                        is AgentStepAction.OpenApp -> {
                            val target = UniversalOpener.resolve(context, action.appName)
                            val msg = when (target) {
                                is UniversalOpenTarget.InternalScreen ->
                                    "Nu deschid ecran intern JARVIS în modul agent (${target.labelRo})"
                                is UniversalOpenTarget.NotFoundOfferSearch ->
                                    "Nu am găsit aplicația „${action.appName}”"
                                else ->
                                    UniversalOpener.execute(context, target) {}
                                        .getOrElse { "Nu am putut deschide ${action.appName}" }
                            }
                            recordStep("$msg: ${action.reason}", recentSteps, decision.engineLabel, action.reason)
                            pushOverlay(activeSvc)
                            delay(2200L)
                        }
                        is AgentStepAction.ClickText -> {
                            val res = activeSvc.clickNodeByText(action.text)
                            val note = if (res.isSuccess) "Apăsat „${action.text}”" else "Nu am găsit „${action.text}”"
                            recordStep("$note: ${action.reason}", recentSteps, decision.engineLabel, action.reason)
                            pushOverlay(activeSvc)
                            delay(1400L)
                        }
                        is AgentStepAction.Tap -> {
                            activeSvc.tapNormalized(action.x, action.y)
                            recordStep("Tap: ${action.reason}", recentSteps, decision.engineLabel, action.reason)
                            pushOverlay(activeSvc)
                            delay(1300L)
                        }
                        is AgentStepAction.DoubleTap -> {
                            activeSvc.doubleTapNormalized(action.x, action.y)
                            recordStep("2x Tap: ${action.reason}", recentSteps, decision.engineLabel, action.reason)
                            pushOverlay(activeSvc)
                            delay(1300L)
                        }
                        is AgentStepAction.Swipe -> {
                            activeSvc.swipeNormalized(action.x1, action.y1, action.x2, action.y2, action.durationMs)
                            recordStep("Glisare: ${action.reason}", recentSteps, decision.engineLabel, action.reason)
                            pushOverlay(activeSvc)
                            delay(1300L)
                        }
                        is AgentStepAction.TypeText -> {
                            val res = activeSvc.typeIntoFocusedField(action.text)
                            val note = if (res.isSuccess) "Scris „${action.text.take(28)}”" else "Nu am putut scrie text"
                            recordStep("$note: ${action.reason}", recentSteps, decision.engineLabel, action.reason)
                            pushOverlay(activeSvc)
                            delay(1300L)
                        }
                        is AgentStepAction.GlobalAction -> {
                            val mapped = when (action.name) {
                                "BACK" -> GlobalControlAction.BACK
                                "HOME" -> GlobalControlAction.HOME
                                "RECENTS" -> GlobalControlAction.RECENTS
                                "NOTIFICATIONS" -> GlobalControlAction.NOTIFICATIONS
                                "QUICK_SETTINGS" -> GlobalControlAction.QUICK_SETTINGS
                                "SCREENSHOT" -> GlobalControlAction.SCREENSHOT
                                else -> null
                            }
                            if (mapped != null) {
                                activeSvc.executeGlobalAction(mapped)
                                recordStep("${mapped.labelRo}: ${action.reason}", recentSteps, decision.engineLabel, action.reason)
                            }
                            pushOverlay(activeSvc)
                            delay(1300L)
                        }
                        is AgentStepAction.Speak -> {
                            onSpeak?.invoke(action.message)
                            recordStep("Mesaj: ${action.message.take(40)}", recentSteps, decision.engineLabel, action.reason)
                            pushOverlay(activeSvc)
                            delay(1600L)
                        }
                        is AgentStepAction.Wait -> {
                            _state.value = _state.value.copy(lastReason = action.reason, engineLabel = decision.engineLabel)
                            pushOverlay(activeSvc)
                            delay(action.delayMs)
                        }
                        is AgentStepAction.Done -> {
                            onSpeak?.invoke(action.reason)
                            stop("Agentul AI a terminat: ${action.reason}", onLogEvent)
                            return@launch
                        }
                    }
                }

                if (_state.value.stepCount >= MAX_AGENT_STEPS) {
                    stop("Agentul AI s-a oprit la limita de siguranță ($MAX_AGENT_STEPS pași).", onLogEvent)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Eroare în Agentul Autonom", e)
                stop("Eroare Agent Autonom: ${e.localizedMessage}", onLogEvent)
            }
        }
        return Result.success("Agentul Autonom a pornit pentru: „$cleanGoal”.")
    }

    fun togglePause() {
        val cur = _state.value
        if (!cur.isRunning) return
        val next = !cur.isPaused
        _state.value = cur.copy(isPaused = next, lastReason = if (next) "În pauză" else "Se reia…")
        AccessibilityBridge.getService()?.let { pushOverlay(it) }
    }

    fun stop(reason: String = "Agentul Autonom a fost oprit.", onLogEvent: ((String) -> Unit)? = null, silent: Boolean = false) {
        val wasRunning = _state.value.isRunning
        loopJob?.cancel()
        loopJob = null
        AccessibilityBridge.getService()?.removeGamePilotOverlay()
        val prevLog = _state.value.historyLog
        _state.value = PhoneAgentState(
            isRunning = false,
            isPaused = false,
            goal = "",
            stepCount = _state.value.stepCount,
            lastReason = if (silent) "" else reason,
            engineLabel = _state.value.engineLabel,
            historyLog = if (silent) prevLog else (listOf(reason) + prevLog).take(12)
        )
        if (!silent && wasRunning) onLogEvent?.invoke(reason)
    }

    private fun recordStep(
        entry: String,
        recent: ArrayDeque<String>,
        engineLabel: String,
        reason: String
    ) {
        if (recent.size >= 8) recent.removeFirst()
        recent.addLast(entry)
        val cur = _state.value
        _state.value = cur.copy(
            stepCount = cur.stepCount + 1,
            lastReason = reason,
            engineLabel = engineLabel,
            historyLog = (listOf("#${cur.stepCount + 1} $entry") + cur.historyLog).take(12),
            lastError = null
        )
    }

    private fun pushOverlay(svc: JarvisAccessibilityService) {
        val st = _state.value
        if (!st.isRunning) {
            svc.removeGamePilotOverlay()
            return
        }
        val prefix = if (st.isPaused) "⏸" else "🤖 #${st.stepCount}"
        svc.updateGamePilotOverlay(
            statusText = "$prefix ${st.lastReason.ifBlank { st.goal }}",
            isPaused = st.isPaused,
            onTogglePause = { togglePause() },
            onStop = { stop() }
        )
    }
}
