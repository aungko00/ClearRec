package com.example.service

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView

/**
 * Lightweight, non-touchable corner watermark overlay rendered strictly
 * when the Watermark toggle is ON during screen recording.
 */
class WatermarkOverlayManager(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var textView: TextView? = null
    val isShowing: Boolean get() = textView != null

    fun show(label: String) {
        val clean = label.trim().ifBlank { "ClearRec" }
        val existing = textView
        if (existing != null) {
            existing.text = clean
            return
        }

        val density = context.resources.displayMetrics.density
        val dp = { v: Int -> (v * density).toInt() }

        val view = TextView(context).apply {
            text = clean
            setTextColor(Color.argb(225, 255, 255, 255))
            textSize = 11.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setPadding(dp(10), dp(4), dp(10), dp(4))
            background = GradientDrawable().apply {
                setColor(Color.argb(140, 13, 16, 21))
                cornerRadius = dp(10).toFloat()
                setStroke(dp(1), Color.argb(90, 255, 255, 255))
            }
        }

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.END
            x = dp(14)
            y = dp(76)
        }

        runCatching {
            windowManager.addView(view, params)
            textView = view
        }
    }

    fun hide() {
        textView?.let { runCatching { windowManager.removeView(it) } }
        textView = null
    }
}
