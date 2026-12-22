package com.example.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.system.RomanianTextUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference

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

object AccessibilityBridge {
    private var serviceRef: WeakReference<JarvisAccessibilityService>? = null

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    internal fun attach(service: JarvisAccessibilityService) {
        serviceRef = WeakReference(service)
        _isConnected.value = true
    }

    internal fun detach() {
        serviceRef?.clear()
        serviceRef = null
        _isConnected.value = false
    }

    fun getService(): JarvisAccessibilityService? = serviceRef?.get()

    fun isServiceActive(context: Context): Boolean {
        if (serviceRef?.get() != null) return true
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabledServices.contains("${context.packageName}/${JarvisAccessibilityService::class.java.name}")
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

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Nu colectăm pasiv și nu stocăm date de pe ecran; citim doar când utilizatorul cere explicit.
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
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
