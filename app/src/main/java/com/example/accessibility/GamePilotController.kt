package com.example.accessibility

import android.content.Context
import android.os.Build
import android.util.Log
import com.example.ai.FallbackAiConfig
import com.example.ai.GameAction
import com.example.ai.GamePilotVisionClient
import com.example.system.PhoneActions
import com.example.system.ResolvedApp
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

private const val TAG = "GamePilotController"
private const val MAX_MOVES_PER_SESSION = 120

data class GamePilotState(
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val targetAppLabel: String = "",
    val movesCount: Int = 0,
    val lastMoveReason: String = "",
    val engineLabel: String = "",
    val lastError: String? = null
)

/**
 * Orchestrează bucla autonomă de joc pe ecranul telefonului:
 * 1. Capturează ecranul real prin AccessibilityService (Android 11+)
 * 2. Trimite captura către AI cu viziune (Gemini Vision / Fallback Vision)
 * 3. Execută atingere / dublă atingere / glisare / înapoi
 * 4. Menține o bară plutitoare STOP / PAUZĂ și blochează aplicațiile sensibile (Play Store, bancare, Setări).
 */
object GamePilotController {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var loopJob: Job? = null

    private val _state = MutableStateFlow(GamePilotState())
    val state: StateFlow<GamePilotState> = _state.asStateFlow()

    private val blockedPackageKeywords = listOf(
        "com.android.vending",
        "com.android.settings",
        "com.samsung.android.settings",
        "packageinstaller",
        "wallet",
        "paypal",
        "revolut",
        "btpay",
        "ing.bank",
        "raiffeisen",
        "bcr",
        "brd",
        "bank",
        "banking",
        "authenticator",
        "keepass",
        "bitwarden",
        "1password"
    )

    fun start(
        context: Context,
        targetApp: ResolvedApp?,
        gameLabel: String,
        goal: String,
        fallbackConfigProvider: () -> FallbackAiConfig,
        onLogEvent: ((String) -> Unit)? = null
    ): Result<String> {
        val svc = AccessibilityBridge.getService()
            ?: return Result.failure(
                IllegalStateException(
                    AccessibilityBridge.describeMissingOrUnbound(context, "Pilot Jocuri AI")
                )
            )
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return Result.failure(
                UnsupportedOperationException("Capturarea ecranului pentru Pilotul AI necesită Android 11+.")
            )
        }

        stop(silent = true)

        val label = targetApp?.label ?: gameLabel.ifBlank { "Jocul activ" }
        val appPackage = context.packageName
        if (targetApp != null) {
            PhoneActions.launchApp(context, targetApp).onFailure {
                return Result.failure(IllegalStateException("Nu am putut lansa $label: ${it.localizedMessage}"))
            }
        }

        _state.value = GamePilotState(
            isRunning = true,
            isPaused = false,
            targetAppLabel = label,
            movesCount = 0,
            lastMoveReason = if (targetApp != null) "Se lansează $label…" else "Aștept să treci în joc (3s)…",
            engineLabel = "Pregătire",
            lastError = null
        )
        pushOverlay(svc)

        loopJob = scope.launch {
            val recentActions = ArrayDeque<String>()
            var consecutiveErrors = 0
            try {
                // Dăm timp jocului să se deschidă sau utilizatorului să schimbe aplicația
                if (targetApp != null) {
                    delay(2600L)
                } else {
                    for (sec in 3 downTo 1) {
                        _state.value = _state.value.copy(lastMoveReason = "Deschide jocul: $sec…")
                        pushOverlay(svc)
                        delay(1000L)
                    }
                }

                while (_state.value.isRunning && _state.value.movesCount < MAX_MOVES_PER_SESSION) {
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
                    if (activePkg == appPackage.lowercase()) {
                        _state.value = _state.value.copy(
                            isPaused = true,
                            lastMoveReason = "Pauză (ești în JARVIS)"
                        )
                        pushOverlay(activeSvc)
                        delay(900L)
                        continue
                    }
                    if (activePkg.isNotBlank() && isSensitivePackage(activePkg)) {
                        _state.value = _state.value.copy(
                            isPaused = true,
                            lastMoveReason = "Blocat: aplicație sensibilă"
                        )
                        pushOverlay(activeSvc)
                        onLogEvent?.invoke("Pilotul AI s-a pus pe pauză automat pentru siguranță (ecran sensibil / plăți / Setări).")
                        delay(1200L)
                        continue
                    }

                    _state.value = _state.value.copy(lastMoveReason = "Analizez ecranul…")
                    pushOverlay(activeSvc)

                    val shotRes = activeSvc.captureScreenBitmap(maxDimensionPx = 720)
                    val bitmap = shotRes.getOrNull()
                    if (bitmap == null) {
                        consecutiveErrors++
                        val err = shotRes.exceptionOrNull()?.localizedMessage ?: "Captură eșuată"
                        _state.value = _state.value.copy(lastError = err, lastMoveReason = "Eroare captură")
                        pushOverlay(activeSvc)
                        if (consecutiveErrors >= 3) {
                            stop("Pilotul AI s-a oprit: $err", onLogEvent)
                            return@launch
                        }
                        delay(1800L)
                        continue
                    }

                    val textHints = activeSvc.readCompactScreenHints()
                    val decisionRes = try {
                        GamePilotVisionClient.decideNextMove(
                            screenshot = bitmap,
                            gameLabel = label,
                            goal = goal,
                            visibleTextHints = textHints,
                            recentActions = recentActions.toList(),
                            fallbackConfig = fallbackConfigProvider()
                        )
                    } finally {
                        bitmap.recycle()
                    }

                    val decision = decisionRes.getOrNull()
                    if (decision == null) {
                        consecutiveErrors++
                        val err = decisionRes.exceptionOrNull()?.localizedMessage ?: "Eroare AI viziune"
                        _state.value = _state.value.copy(lastError = err, lastMoveReason = "Eroare AI ($consecutiveErrors/3)")
                        pushOverlay(activeSvc)
                        if (consecutiveErrors >= 3) {
                            stop("Pilotul AI s-a oprit: $err", onLogEvent)
                            return@launch
                        }
                        delay(2000L)
                        continue
                    }

                    consecutiveErrors = 0
                    val action = decision.action
                    when (action) {
                        is GameAction.Tap -> {
                            activeSvc.tapNormalized(action.x, action.y)
                            recordMove("tap(${fmt(action.x)},${fmt(action.y)}): ${action.reason}", recentActions, decision.engineLabel, action.reason)
                            pushOverlay(activeSvc)
                            delay(1300L)
                        }
                        is GameAction.DoubleTap -> {
                            activeSvc.doubleTapNormalized(action.x, action.y)
                            recordMove("2x(${fmt(action.x)},${fmt(action.y)}): ${action.reason}", recentActions, decision.engineLabel, action.reason)
                            pushOverlay(activeSvc)
                            delay(1300L)
                        }
                        is GameAction.Swipe -> {
                            activeSvc.swipeNormalized(action.x1, action.y1, action.x2, action.y2, action.durationMs)
                            recordMove("swipe: ${action.reason}", recentActions, decision.engineLabel, action.reason)
                            pushOverlay(activeSvc)
                            delay(1400L)
                        }
                        is GameAction.Back -> {
                            activeSvc.executeGlobalAction(GlobalControlAction.BACK)
                            recordMove("back: ${action.reason}", recentActions, decision.engineLabel, action.reason)
                            pushOverlay(activeSvc)
                            delay(1300L)
                        }
                        is GameAction.Wait -> {
                            _state.value = _state.value.copy(
                                lastMoveReason = action.reason,
                                engineLabel = decision.engineLabel,
                                lastError = null
                            )
                            pushOverlay(activeSvc)
                            delay(action.delayMs)
                        }
                        is GameAction.Done -> {
                            stop("Pilotul AI s-a oprit: ${action.reason}", onLogEvent)
                            return@launch
                        }
                    }
                }

                if (_state.value.movesCount >= MAX_MOVES_PER_SESSION) {
                    stop("Sesiunea Pilot AI a atins limita de siguranță ($MAX_MOVES_PER_SESSION mișcări).", onLogEvent)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Eroare în bucla Pilot Jocuri AI", e)
                stop("Eroare neașteptată Pilot AI: ${e.localizedMessage}", onLogEvent)
            }
        }

        return Result.success(
            if (targetApp != null) "Am lansat $label și am pornit Pilotul AI. Folosește butonul STOP de sus oricând."
            else "Pilotul AI pornește în 3 secunde — trece pe joc acum! Folosește butonul STOP de sus oricând."
        )
    }

    fun togglePause() {
        val current = _state.value
        if (!current.isRunning) return
        val nextPaused = !current.isPaused
        _state.value = current.copy(
            isPaused = nextPaused,
            lastMoveReason = if (nextPaused) "În pauză" else "Se reia…"
        )
        AccessibilityBridge.getService()?.let { pushOverlay(it) }
    }

    fun stop(reason: String = "Pilotul AI a fost oprit.", onLogEvent: ((String) -> Unit)? = null, silent: Boolean = false) {
        val wasRunning = _state.value.isRunning
        loopJob?.cancel()
        loopJob = null
        AccessibilityBridge.getService()?.removeGamePilotOverlay()
        _state.value = GamePilotState(
            isRunning = false,
            isPaused = false,
            targetAppLabel = "",
            movesCount = _state.value.movesCount,
            lastMoveReason = if (silent) "" else reason,
            engineLabel = _state.value.engineLabel,
            lastError = null
        )
        if (!silent && wasRunning) {
            onLogEvent?.invoke(reason)
        }
    }

    private fun recordMove(
        historyEntry: String,
        recentActions: ArrayDeque<String>,
        engineLabel: String,
        reason: String
    ) {
        if (recentActions.size >= 8) recentActions.removeFirst()
        recentActions.addLast(historyEntry)
        val cur = _state.value
        _state.value = cur.copy(
            movesCount = cur.movesCount + 1,
            lastMoveReason = reason,
            engineLabel = engineLabel,
            lastError = null
        )
    }

    private fun pushOverlay(svc: JarvisAccessibilityService) {
        val st = _state.value
        if (!st.isRunning) {
            svc.removeGamePilotOverlay()
            return
        }
        val prefix = if (st.isPaused) "⏸" else "🎮 #${st.movesCount}"
        val text = "$prefix ${st.lastMoveReason.ifBlank { st.targetAppLabel }}"
        svc.updateGamePilotOverlay(
            statusText = text,
            isPaused = st.isPaused,
            onTogglePause = { togglePause() },
            onStop = { stop() }
        )
    }

    private fun isSensitivePackage(pkg: String): Boolean =
        blockedPackageKeywords.any { kw -> kw in pkg }

    private fun fmt(v: Float): String = String.format(java.util.Locale.US, "%.2f", v)
}
