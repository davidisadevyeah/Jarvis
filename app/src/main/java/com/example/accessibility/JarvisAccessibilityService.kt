package com.example.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.accessibilityservice.GestureDescription
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.LinearLayout
import android.widget.TextView
import com.example.system.RomanianTextUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.roundToInt

enum class GlobalControlAction(val labelRo: String) {
    BACK("Mergi înapoi"),
    HOME("Mergi la ecranul principal"),
    RECENTS("Deschide aplicațiile recente"),
    NOTIFICATIONS("Deschide notificările"),
    QUICK_SETTINGS("Deschide setările rapide"),
    POWER_DIALOG("Deschide meniul de oprire"),
    LOCK_SCREEN("Blochează ecranul"),
    SCREENSHOT("Fă captură de ecran")
}

enum class SwipeDirection(val labelRo: String) {
    DOWN("Derulează în jos"),
    UP("Derulează în sus"),
    LEFT("Glisează la stânga"),
    RIGHT("Glisează la dreapta")
}

enum class AccessibilityStatus {
    CONNECTED,
    ENABLED_NOT_BOUND,
    DISABLED
}

object AccessibilityBridge {
    private const val TAG = "AccessibilityBridge"

    @Volatile
    private var activeService: JarvisAccessibilityService? = null

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    internal fun attach(service: JarvisAccessibilityService) {
        activeService = service
        _isConnected.value = true
        Log.i(TAG, "JarvisAccessibilityService conectat.")
    }

    internal fun detach() {
        activeService = null
        _isConnected.value = false
        Log.i(TAG, "JarvisAccessibilityService deconectat.")
    }

    fun getService(): JarvisAccessibilityService? = activeService

    private fun isEnabledInSystem(context: Context): Boolean {
        val targetPkg = context.packageName
        val targetCls = JarvisAccessibilityService::class.java.name
        val targetComponent = ComponentName(targetPkg, targetCls)

        // 1. Verificăm lista de servicii active din AccessibilityManager
        val fromManager = runCatching {
            val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            am?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                ?.any { info ->
                    val si = info.resolveInfo?.serviceInfo ?: return@any false
                    si.packageName == targetPkg && si.name == targetCls
                } == true
        }.getOrDefault(false)
        if (fromManager) return true

        // 2. Fallback: parsăm corect Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES (suportă și nume scurtate cu punct)
        return runCatching {
            val raw = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return@runCatching false
            raw.split(':').any { entry ->
                val cn = ComponentName.unflattenFromString(entry.trim()) ?: return@any false
                cn.packageName == targetPkg && (
                    cn.className == targetCls ||
                        cn.className == targetComponent.shortClassName ||
                        cn.className.endsWith(".JarvisAccessibilityService")
                    )
            }
        }.getOrDefault(false)
    }

    fun getStatus(context: Context): AccessibilityStatus = when {
        activeService != null -> AccessibilityStatus.CONNECTED
        isEnabledInSystem(context) -> AccessibilityStatus.ENABLED_NOT_BOUND
        else -> AccessibilityStatus.DISABLED
    }

    fun isServiceActive(context: Context): Boolean =
        getStatus(context) != AccessibilityStatus.DISABLED

    fun describeMissingOrUnbound(context: Context, actionLabel: String): String =
        when (getStatus(context)) {
            AccessibilityStatus.ENABLED_NOT_BOUND ->
                "Serviciul JARVIS Accessibility apare BIFAT în Setări, dar Android nu l-a conectat încă (se întâmplă des după actualizarea APK-ului). Intră în Setări → Accesibilitate → Aplicații instalate → JARVIS, OPREȘTE-L și REPORNEȘTE-L o dată."
            AccessibilityStatus.DISABLED ->
                "Pentru „$actionLabel”, activează serviciul JARVIS în Setări → Accesibilitate → Aplicații instalate → JARVIS."
            AccessibilityStatus.CONNECTED ->
                "Serviciul JARVIS Accessibility este conectat."
        }

    fun openAccessibilitySettings(context: Context) {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }
}

/**
 * Serviciu Android Accessibility pentru controlul telefonului doar la comanda explicită a utilizatorului.
 * Nu citește și nu transmite niciodată câmpuri de parolă (isPassword == true).
 */
class JarvisAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        AccessibilityBridge.attach(this)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        removeGamePilotOverlay()
        removeFloatingTtsOverlay()
        GamePilotController.stop("Serviciul Accessibility a fost oprit de sistem.")
        AccessibilityBridge.detach()
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Nu colectăm pasiv și nu stocăm date de pe ecran; citim doar când utilizatorul cere explicit.
    }

    override fun onInterrupt() {}

    private val mainHandler = Handler(Looper.getMainLooper())
    private var overlayRoot: View? = null
    private var overlayStatusView: TextView? = null
    private var overlayPauseView: TextView? = null
    private var floatingTtsRoot: View? = null

    override fun onDestroy() {
        removeGamePilotOverlay()
        removeFloatingTtsOverlay()
        GamePilotController.stop("Serviciul Accessibility a fost oprit.")
        AccessibilityBridge.detach()
        super.onDestroy()
    }

    fun executeGlobalAction(action: GlobalControlAction): Result<String> = runCatching {
        val executed = when (action) {
            GlobalControlAction.BACK -> performGlobalAction(GLOBAL_ACTION_BACK)
            GlobalControlAction.HOME -> performGlobalAction(GLOBAL_ACTION_HOME)
            GlobalControlAction.RECENTS -> performGlobalAction(GLOBAL_ACTION_RECENTS)
            GlobalControlAction.NOTIFICATIONS -> performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
            GlobalControlAction.QUICK_SETTINGS -> performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
            GlobalControlAction.POWER_DIALOG -> performGlobalAction(GLOBAL_ACTION_POWER_DIALOG)
            GlobalControlAction.LOCK_SCREEN -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
                } else {
                    throw UnsupportedOperationException("Blocarea ecranului necesită Android 9+.")
                }
            }
            GlobalControlAction.SCREENSHOT -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
                } else {
                    throw UnsupportedOperationException("Captura de ecran necesită Android 9+.")
                }
            }
        }
        if (!executed) throw IllegalStateException("Android a refuzat acțiunea ${action.labelRo}.")
        "Executat: ${action.labelRo}."
    }

    fun executeSwipe(direction: SwipeDirection): Result<String> = runCatching {
        val dm = resources.displayMetrics
        val w = dm.widthPixels.toFloat()
        val h = dm.heightPixels.toFloat()
        val path = Path()
        when (direction) {
            SwipeDirection.DOWN -> {
                // Gest de sus-jos în sens invers pentru derularea conținutului în jos
                path.moveTo(w * 0.5f, h * 0.72f)
                path.lineTo(w * 0.5f, h * 0.25f)
            }
            SwipeDirection.UP -> {
                path.moveTo(w * 0.5f, h * 0.28f)
                path.lineTo(w * 0.5f, h * 0.75f)
            }
            SwipeDirection.LEFT -> {
                path.moveTo(w * 0.80f, h * 0.5f)
                path.lineTo(w * 0.20f, h * 0.5f)
            }
            SwipeDirection.RIGHT -> {
                path.moveTo(w * 0.20f, h * 0.5f)
                path.lineTo(w * 0.80f, h * 0.5f)
            }
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 320L))
            .build()
        val started = dispatchGesture(gesture, null, null)
        if (!started) throw IllegalStateException("Nu am putut executa gestul pe ecran.")
        "Executat: ${direction.labelRo}."
    }

    fun clickNodeByText(targetText: String): Result<String> = runCatching {
        val root = rootInActiveWindow
            ?: throw IllegalStateException("Nu există o fereastră activă accesibilă pe ecran.")
        val normQuery = RomanianTextUtils.normalizeForSearch(targetText)
        require(normQuery.isNotBlank()) { "Specifică textul butonului pe care să apăs." }

        val match = findBestMatchingNode(root, normQuery)
            ?: throw IllegalStateException("Nu am găsit elementul „$targetText” pe ecranul curent.")

        val clickable = findClickableAncestor(match)
        if (clickable != null && clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return@runCatching "Am apăsat pe „$targetText”."
        }

        val bounds = Rect()
        match.getBoundsInScreen(bounds)
        if (bounds.isEmpty) {
            throw IllegalStateException("Elementul „$targetText” nu are coordonate valide pe ecran.")
        }
        val tapX = bounds.exactCenterX()
        val tapY = bounds.exactCenterY()
        val path = Path().apply { moveTo(tapX, tapY) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 80L))
            .build()
        val started = dispatchGesture(gesture, null, null)
        if (!started) throw IllegalStateException("Nu am putut atinge elementul „$targetText”.")
        "Am atins „$targetText” pe ecran."
    }

    fun typeIntoFocusedField(text: String): Result<String> = runCatching {
        val root = rootInActiveWindow
            ?: throw IllegalStateException("Nu există o fereastră activă accesibilă.")
        val targetNode = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            ?: findFirstEditableNode(root)
            ?: throw IllegalStateException("Nu am găsit niciun câmp de text activ pe ecran.")
        if (targetNode.isPassword) {
            throw SecurityException("Din motive de securitate, JARVIS nu scrie în câmpuri de parolă.")
        }
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val ok = targetNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (!ok) throw IllegalStateException("Nu am putut introduce textul în câmpul selectat.")
        "Am scris textul: „$text”."
    }

    fun readVisibleScreenText(): Result<String> = runCatching {
        val root = rootInActiveWindow
            ?: throw IllegalStateException("Nu pot citi fereastra curentă de pe ecran.")
        val collected = LinkedHashSet<String>()
        collectReadableText(root, collected)
        if (collected.isEmpty()) {
            "Nu am găsit text vizibil pe ecranul curent."
        } else {
            val joined = collected.take(24).joinToString(" • ")
            "Pe ecran văd: $joined"
        }
    }

    fun getActivePackageName(): String =
        runCatching { rootInActiveWindow?.packageName?.toString().orEmpty() }.getOrDefault("")

    fun readCompactScreenHints(): String = runCatching {
        val root = rootInActiveWindow ?: return@runCatching ""
        val collected = LinkedHashSet<String>()
        collectReadableText(root, collected)
        collected.take(15).joinToString(" • ")
    }.getOrDefault("")

    fun tapNormalized(nx: Float, ny: Float, durationMs: Long = 80L): Result<Unit> = runCatching {
        val dm = resources.displayMetrics
        val x = (nx.coerceIn(0.02f, 0.98f) * dm.widthPixels)
        val y = (ny.coerceIn(0.02f, 0.98f) * dm.heightPixels)
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(40L, 400L)))
            .build()
        if (!dispatchGesture(gesture, null, null)) {
            throw IllegalStateException("Android a refuzat atingerea la ($nx, $ny).")
        }
    }

    fun doubleTapNormalized(nx: Float, ny: Float): Result<Unit> = runCatching {
        val dm = resources.displayMetrics
        val x = (nx.coerceIn(0.02f, 0.98f) * dm.widthPixels)
        val y = (ny.coerceIn(0.02f, 0.98f) * dm.heightPixels)
        val path1 = Path().apply { moveTo(x, y) }
        val path2 = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path1, 0L, 60L))
            .addStroke(GestureDescription.StrokeDescription(path2, 130L, 60L))
            .build()
        if (!dispatchGesture(gesture, null, null)) {
            throw IllegalStateException("Android a refuzat atingerea dublă.")
        }
    }

    fun swipeNormalized(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        durationMs: Long = 260L
    ): Result<Unit> = runCatching {
        val dm = resources.displayMetrics
        val sx = x1.coerceIn(0.02f, 0.98f) * dm.widthPixels
        val sy = y1.coerceIn(0.02f, 0.98f) * dm.heightPixels
        val ex = x2.coerceIn(0.02f, 0.98f) * dm.widthPixels
        val ey = y2.coerceIn(0.02f, 0.98f) * dm.heightPixels
        val path = Path().apply {
            moveTo(sx, sy)
            lineTo(ex, ey)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(80L, 900L)))
            .build()
        if (!dispatchGesture(gesture, null, null)) {
            throw IllegalStateException("Android a refuzat glisarea.")
        }
    }

    suspend fun captureScreenBitmap(maxDimensionPx: Int = 720): Result<Bitmap> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return Result.failure(
                UnsupportedOperationException("Pilotul de jocuri cu captură de ecran necesită Android 11+.")
            )
        }
        return suspendCancellableCoroutine { cont ->
            try {
                takeScreenshot(
                    Display.DEFAULT_DISPLAY,
                    mainExecutor,
                    object : TakeScreenshotCallback {
                        override fun onSuccess(screenshot: ScreenshotResult) {
                            val result = runCatching {
                                val hwBuffer = screenshot.hardwareBuffer
                                val colorSpace = screenshot.colorSpace
                                val hwBitmap = Bitmap.wrapHardwareBuffer(hwBuffer, colorSpace)
                                hwBuffer.close()
                                if (hwBitmap == null) {
                                    throw IllegalStateException("Nu s-a putut converti captura de ecran.")
                                }
                                val software = hwBitmap.copy(Bitmap.Config.ARGB_8888, false)
                                hwBitmap.recycle()
                                val maxSide = maxOf(software.width, software.height)
                                if (maxSide > maxDimensionPx) {
                                    val scale = maxDimensionPx.toFloat() / maxSide.toFloat()
                                    val targetW = (software.width * scale).roundToInt().coerceAtLeast(1)
                                    val targetH = (software.height * scale).roundToInt().coerceAtLeast(1)
                                    val scaled = Bitmap.createScaledBitmap(software, targetW, targetH, true)
                                    software.recycle()
                                    scaled
                                } else {
                                    software
                                }
                            }
                            if (cont.isActive) cont.resume(result)
                        }

                        override fun onFailure(errorCode: Int) {
                            if (cont.isActive) {
                                cont.resume(
                                    Result.failure(
                                        IllegalStateException("Eroare captură ecran (cod $errorCode). Verifică dacă ai reactivat Accessibility după update.")
                                    )
                                )
                            }
                        }
                    }
                )
            } catch (e: Exception) {
                if (cont.isActive) cont.resume(Result.failure(e))
            }
        }
    }

    fun updateGamePilotOverlay(
        statusText: String,
        isPaused: Boolean,
        onTogglePause: () -> Unit,
        onStop: () -> Unit
    ) {
        mainHandler.post {
            runCatching {
                val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
                if (overlayRoot == null) {
                    val density = resources.displayMetrics.density
                    val dp = { v: Int -> (v * density).roundToInt() }

                    val bg = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(24).toFloat()
                        setColor(Color.argb(225, 8, 16, 28))
                        setStroke(dp(1), Color.argb(200, 0, 229, 255))
                    }

                    val container = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        background = bg
                        setPadding(dp(12), dp(6), dp(8), dp(6))
                    }

                    val statusTv = TextView(this).apply {
                        setTextColor(Color.WHITE)
                        textSize = 11.5f
                        maxLines = 1
                        setPadding(0, 0, dp(10), 0)
                    }

                    val pauseBg = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(16).toFloat()
                        setColor(Color.argb(180, 0, 145, 190))
                    }
                    val pauseBtn = TextView(this).apply {
                        text = if (isPaused) "▶" else "⏸"
                        setTextColor(Color.WHITE)
                        textSize = 13f
                        background = pauseBg
                        setPadding(dp(10), dp(4), dp(10), dp(4))
                        setOnClickListener { onTogglePause() }
                    }

                    val spacer = View(this).apply {
                        layoutParams = LinearLayout.LayoutParams(dp(6), dp(1))
                    }

                    val stopBg = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(16).toFloat()
                        setColor(Color.argb(220, 220, 53, 69))
                    }
                    val stopBtn = TextView(this).apply {
                        text = "STOP"
                        setTextColor(Color.WHITE)
                        textSize = 11f
                        background = stopBg
                        setPadding(dp(10), dp(5), dp(10), dp(5))
                        setOnClickListener { onStop() }
                    }

                    container.addView(statusTv)
                    container.addView(pauseBtn)
                    container.addView(spacer)
                    container.addView(stopBtn)

                    val lp = WindowManager.LayoutParams(
                        WindowManager.LayoutParams.WRAP_CONTENT,
                        WindowManager.LayoutParams.WRAP_CONTENT,
                        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                        PixelFormat.TRANSLUCENT
                    ).apply {
                        gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                        y = dp(32)
                    }

                    wm.addView(container, lp)
                    overlayRoot = container
                    overlayStatusView = statusTv
                    overlayPauseView = pauseBtn
                }

                overlayStatusView?.text = statusText.take(28)
                overlayPauseView?.text = if (isPaused) "▶" else "⏸"
            }
        }
    }

    fun removeGamePilotOverlay() {
        mainHandler.post {
            runCatching {
                val view = overlayRoot ?: return@post
                val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
                wm.removeView(view)
            }
            overlayRoot = null
            overlayStatusView = null
            overlayPauseView = null
        }
    }

    fun showFloatingTtsOverlay(
        customLine: String,
        quickLines: List<Pair<String, String>>,
        onSpeak: (String) -> Unit,
        onStopVoice: () -> Unit,
        onClosed: () -> Unit
    ) {
        mainHandler.post {
            runCatching {
                val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
                floatingTtsRoot?.let { old ->
                    runCatching { wm.removeView(old) }
                    floatingTtsRoot = null
                }
                val lp = FloatingTtsBarHelper.defaultLayoutParams(this)
                val bar = FloatingTtsBarHelper.createOverlayView(
                    context = this,
                    layoutParams = lp,
                    windowManager = wm,
                    customLine = customLine,
                    quickLines = quickLines,
                    onSpeak = onSpeak,
                    onStopVoice = onStopVoice,
                    onClose = {
                        removeFloatingTtsOverlay()
                        onClosed()
                    }
                )
                wm.addView(bar, lp)
                floatingTtsRoot = bar
            }
        }
    }

    fun removeFloatingTtsOverlay() {
        mainHandler.post {
            runCatching {
                val view = floatingTtsRoot ?: return@post
                val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
                wm.removeView(view)
            }
            floatingTtsRoot = null
        }
    }

    private fun findBestMatchingNode(
        node: AccessibilityNodeInfo?,
        normQuery: String
    ): AccessibilityNodeInfo? {
        if (node == null || node.isPassword) return null
        val candidates = mutableListOf<Pair<Int, AccessibilityNodeInfo>>()
        collectMatchingNodes(node, normQuery, candidates)
        return candidates.maxByOrNull { it.first }?.second
    }

    private fun collectMatchingNodes(
        node: AccessibilityNodeInfo?,
        normQuery: String,
        out: MutableList<Pair<Int, AccessibilityNodeInfo>>
    ) {
        if (node == null || !node.isVisibleToUser || node.isPassword) return
        val text = RomanianTextUtils.normalizeForSearch(node.text?.toString().orEmpty())
        val desc = RomanianTextUtils.normalizeForSearch(node.contentDescription?.toString().orEmpty())

        val score = when {
            text == normQuery || desc == normQuery -> 100
            (text.startsWith(normQuery) || desc.startsWith(normQuery)) && normQuery.length >= 2 -> 85
            (text.contains(normQuery) || desc.contains(normQuery)) && normQuery.length >= 2 -> 70
            else -> 0
        }
        if (score > 0) {
            val clickableBonus = if (node.isClickable) 10 else 0
            out.add((score + clickableBonus) to node)
        }
        for (i in 0 until node.childCount) {
            collectMatchingNodes(node.getChild(i), normQuery, out)
        }
    }

    private fun findClickableAncestor(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        var current = node
        var depth = 0
        while (current != null && depth < 6) {
            if (current.isClickable) return current
            current = current.parent
            depth++
        }
        return null
    }

    private fun findFirstEditableNode(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null || !node.isVisibleToUser || node.isPassword) return null
        if (node.isEditable) return node
        for (i in 0 until node.childCount) {
            val found = findFirstEditableNode(node.getChild(i))
            if (found != null) return found
        }
        return null
    }

    private fun collectReadableText(
        node: AccessibilityNodeInfo?,
        out: MutableSet<String>
    ) {
        if (node == null || !node.isVisibleToUser || node.isPassword || out.size >= 30) return
        val text = node.text?.toString()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        if (text.length in 2..160) out.add(text)
        else if (desc.length in 2..160) out.add(desc)
        for (i in 0 until node.childCount) {
            collectReadableText(node.getChild(i), out)
        }
    }
}
