package com.example.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs

/**
 * Lightweight draggable floating control ball that expands into a sleek broadcast control pill.
 * Actions: Pause/Resume, Stop, Snapshot, Brush, Facecam, Minimize.
 */
class FloatingControlManager(
    private val context: Context,
    private val onPauseResume: () -> Unit,
    private val onStop: () -> Unit,
    private val onSnapshot: () -> Unit,
    private val onToggleBrush: () -> Unit,
    private val onToggleFacecam: () -> Unit,
    private val onDismiss: () -> Unit
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var rootView: LinearLayout? = null
    private var params: WindowManager.LayoutParams? = null
    private var expanded = false
    private var isPaused = false
    private var elapsedLabel = "00:00"
    private var opacity = 0.92f

    val isShowing: Boolean get() = rootView != null

    fun show(opacity: Float = 0.92f) {
        this.opacity = opacity.coerceIn(0.35f, 1.0f)
        if (rootView != null) {
            rootView?.alpha = this.opacity
            return
        }
        val density = context.resources.displayMetrics.density
        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (16 * density).toInt()
            y = (280 * density).toInt()
        }
        params = lp

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            alpha = this@FloatingControlManager.opacity
        }
        rootView = container
        renderContent()

        runCatching { windowManager.addView(container, lp) }
    }

    fun updateStatus(elapsedText: String, paused: Boolean) {
        elapsedLabel = elapsedText
        isPaused = paused
        if (rootView != null) {
            renderContent()
        }
    }

    fun setVisible(visible: Boolean) {
        rootView?.visibility = if (visible) android.view.View.VISIBLE else android.view.View.GONE
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun renderContent() {
        val container = rootView ?: return
        val lp = params ?: return
        val density = context.resources.displayMetrics.density
        val dp = { v: Int -> (v * density).toInt() }

        container.removeAllViews()
        container.background = GradientDrawable().apply {
            setColor(Color.argb(238, 18, 22, 30))
            cornerRadius = dp(28).toFloat()
            setStroke(dp(1), Color.argb(120, 255, 59, 78))
        }
        container.setPadding(dp(if (expanded) 10 else 6), dp(6), dp(if (expanded) 10 else 6), dp(6))

        val badge = TextView(context).apply {
            text = if (expanded) elapsedLabel else "● $elapsedLabel"
            setTextColor(if (isPaused) Color.parseColor("#FBBF24") else Color.parseColor("#FF3B4E"))
            textSize = 12f
            setPadding(dp(8), dp(6), dp(8), dp(6))
        }

        var initX = 0
        var initY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        badge.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initX = lp.x
                    initY = lp.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 8 || abs(dy) > 8) moved = true
                    lp.x = initX + dx
                    lp.y = initY + dy
                    runCatching { windowManager.updateViewLayout(container, lp) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        expanded = !expanded
                        renderContent()
                    } else {
                        // Snap gently to nearest left/right edge
                        val screenW = context.resources.displayMetrics.widthPixels
                        lp.x = if (lp.x + container.width / 2 < screenW / 2) dp(8) else screenW - container.width - dp(8)
                        runCatching { windowManager.updateViewLayout(container, lp) }
                    }
                    true
                }
                else -> false
            }
        }
        container.addView(badge)

        if (expanded) {
            fun addBtn(symbol: String, tintHex: String, action: () -> Unit) {
                val tv = TextView(context).apply {
                    text = symbol
                    setTextColor(Color.WHITE)
                    textSize = 13f
                    gravity = Gravity.CENTER
                    setPadding(dp(9), dp(5), dp(9), dp(5))
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor(tintHex))
                        cornerRadius = dp(16).toFloat()
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { marginStart = dp(5) }
                    setOnClickListener { action() }
                }
                container.addView(tv)
            }

            addBtn(if (isPaused) "▶" else "⏸", "#2A303E") { onPauseResume() }
            addBtn("⏹", "#FF3B4E") { onStop() }
            addBtn("📷", "#2A303E") { onSnapshot() }
            addBtn("✎", "#2A303E") { onToggleBrush() }
            addBtn("◉", "#2A303E") { onToggleFacecam() }
            addBtn("×", "#1F2430") {
                expanded = false
                onDismiss()
            }
        }
    }

    fun hide() {
        rootView?.let { runCatching { windowManager.removeView(it) } }
        rootView = null
        params = null
    }
}
