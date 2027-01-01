package com.example.service

import android.content.Context
import android.graphics.Color
import android.graphics.Outline
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.example.R

/**
 * Always-on, non-touchable bottom-right frosted pill watermark combining the
 * ClearRec app icon with Space Grotesk geometric display typography.
 */
class WatermarkOverlayManager(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var container: LinearLayout? = null
    private var labelView: TextView? = null
    private var lastLabel: String = "ClearRec"
    val isShowing: Boolean get() = container != null

    fun show(label: String) {
        val clean = label.trim().ifBlank { "ClearRec" }
        lastLabel = clean
        if (!Settings.canDrawOverlays(context)) return

        val existing = container
        if (existing != null && existing.isAttachedToWindow) {
            labelView?.text = clean
            return
        } else if (existing != null) {
            runCatching { windowManager.removeViewImmediate(existing) }
            container = null
            labelView = null
        }

        val density = context.resources.displayMetrics.density
        val dp = { v: Int -> (v * density).toInt() }
        val brandFont = runCatching { ResourcesCompat.getFont(context, R.font.space_grotesk) }.getOrNull()
            ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)

        val pill = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(4), dp(11), dp(4))
            background = GradientDrawable().apply {
                // Translucent frosted glass pill matching ClearRec dark/light contrast
                setColor(Color.argb(148, 14, 20, 30))
                cornerRadius = dp(999).toFloat()
                setStroke(dp(1).coerceAtLeast(1), Color.argb(115, 255, 255, 255))
            }
            elevation = dp(4).toFloat()
        }

        val iconView = ImageView(context).apply {
            setImageResource(R.drawable.clearrec_icon_fg_1798633336756)
            scaleType = ImageView.ScaleType.CENTER_CROP
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setOval(0, 0, view.width, view.height)
                }
            }
            layoutParams = LinearLayout.LayoutParams(dp(20), dp(20)).apply {
                marginEnd = dp(7)
            }
        }

        val text = TextView(context).apply {
            this.text = clean
            setTextColor(Color.argb(242, 255, 255, 255))
            textSize = 11.5f
            letterSpacing = 0.04f
            typeface = Typeface.create(brandFont, Typeface.BOLD)
            setShadowLayer(dp(2).toFloat(), 0f, dp(1).toFloat(), Color.argb(140, 0, 0, 0))
            includeFontPadding = false
        }

        pill.addView(iconView)
        pill.addView(text)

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
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.END
            x = dp(14)
            y = dp(74)
        }

        runCatching {
            windowManager.addView(pill, params)
            container = pill
            labelView = text
        }
    }

    /** Re-ensures watermark stays attached after system dialogs/rotations. */
    fun reassert() {
        val view = container
        if (view == null || !view.isAttachedToWindow) {
            show(lastLabel)
        }
    }

    fun hide() {
        container?.let { runCatching { windowManager.removeView(it) } }
        container = null
        labelView = null
    }
}
