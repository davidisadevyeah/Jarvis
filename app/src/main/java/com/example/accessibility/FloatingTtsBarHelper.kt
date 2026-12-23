package com.example.accessibility

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.roundToInt

/**
 * Construiește o mini-bară plutitoare (TYPE_ACCESSIBILITY_OVERLAY) cu replici TTS
 * pe care utilizatorul o poate muta pe ecran peste un apel real pus pe Difuzor.
 */
object FloatingTtsBarHelper {

    @SuppressLint("ClickableViewAccessibility")
    fun createOverlayView(
        context: Context,
        layoutParams: WindowManager.LayoutParams,
        windowManager: WindowManager,
        customLine: String,
        quickLines: List<Pair<String, String>>,
        onSpeak: (String) -> Unit,
        onStopVoice: () -> Unit,
        onClose: () -> Unit
    ): View {
        val density = context.resources.displayMetrics.density
        val dp = { v: Int -> (v * density).roundToInt() }

        val cardBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(18).toFloat()
            setColor(Color.argb(235, 7, 17, 30))
            setStroke(dp(1), Color.argb(215, 0, 229, 255))
        }

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }

        // Antet (trageți de aici pentru a muta mini-bara)
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val title = TextView(context).apply {
            text = "TTS Difuzor • Trage"
            setTextColor(Color.argb(240, 0, 229, 255))
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(4), dp(2), dp(8), dp(2))
            this.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val stopBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(12).toFloat()
            setColor(Color.argb(180, 180, 110, 20))
        }
        val stopBtn = TextView(context).apply {
            text = "STOP"
            setTextColor(Color.WHITE)
            textSize = 10.5f
            setTypeface(null, Typeface.BOLD)
            background = stopBg
            setPadding(dp(9), dp(5), dp(9), dp(5))
            setOnClickListener { onStopVoice() }
        }

        val spacer = View(context).apply {
            this.layoutParams = LinearLayout.LayoutParams(dp(6), dp(1))
        }

        val closeBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(12).toFloat()
            setColor(Color.argb(220, 220, 53, 69))
        }
        val closeBtn = TextView(context).apply {
            text = "✕"
            setTextColor(Color.WHITE)
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            background = closeBg
            setPadding(dp(10), dp(4), dp(10), dp(4))
            setOnClickListener { onClose() }
        }

        header.addView(title)
        header.addView(stopBtn)
        header.addView(spacer)
        header.addView(closeBtn)

        // Permitem mutarea liberă a barei peste ecranul de apel
        var initX = 0
        var initY = 0
        var touchX = 0f
        var touchY = 0f
        title.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initX = layoutParams.x
                    initY = layoutParams.y
                    touchX = event.rawX
                    touchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    layoutParams.x = initX + (event.rawX - touchX).roundToInt()
                    layoutParams.y = initY + (event.rawY - touchY).roundToInt()
                    runCatching { windowManager.updateViewLayout(root, layoutParams) }
                    true
                }
                else -> false
            }
        }

        // Subtitlu instructiv scurt
        val hint = TextView(context).apply {
            text = "Pune apelul pe DIFUZOR, apoi apasă o replică:"
            setTextColor(Color.argb(190, 210, 228, 245))
            textSize = 10f
            setPadding(dp(4), dp(3), dp(4), dp(5))
        }

        // Rând derulabil cu butoanele de replici TTS
        val scroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
        }
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val allChips = buildList {
            if (customLine.isNotBlank()) {
                add("▶ Replica mea" to customLine.trim())
            }
            addAll(quickLines)
        }

        allChips.forEachIndexed { idx, (label, spoken) ->
            val isHighlighted = (idx == 0 && customLine.isNotBlank()) || label.startsWith("★ ")
            val chipBg = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(14).toFloat()
                setColor(
                    if (isHighlighted) Color.argb(218, 0, 152, 198)
                    else Color.argb(195, 20, 44, 68)
                )
                setStroke(dp(1), Color.argb(180, 0, 229, 255))
            }
            val btn = TextView(context).apply {
                text = label
                setTextColor(Color.WHITE)
                textSize = 11.5f
                background = chipBg
                setPadding(dp(12), dp(8), dp(12), dp(8))
                setOnClickListener { onSpeak(spoken) }
            }
            row.addView(btn)
            if (idx < allChips.lastIndex) {
                row.addView(View(context).apply {
                    this.layoutParams = LinearLayout.LayoutParams(dp(6), dp(1))
                })
            }
        }
        scroll.addView(row)

        root.addView(header)
        root.addView(hint)
        root.addView(scroll)
        return root
    }

    fun defaultLayoutParams(context: Context): WindowManager.LayoutParams {
        val density = context.resources.displayMetrics.density
        val dp = { v: Int -> (v * density).roundToInt() }
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = 0
            y = dp(78)
        }
    }
}
