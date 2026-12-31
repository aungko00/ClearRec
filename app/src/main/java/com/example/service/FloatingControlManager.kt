package com.example.service

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.core.widget.ImageViewCompat
import com.example.R
import kotlin.math.abs

/**
 * Draggable floating control ball that expands into a crisp studio pill using
 * vector icons that match the ClearRec Material iconography.
 * Strictly displays Brush / Facecam buttons ONLY when enabled in Quick Controls / Settings.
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
    private var badgeView: TextView? = null
    private var pauseBtnView: ImageView? = null
    private var brushBtnView: ImageView? = null
    private var facecamBtnView: ImageView? = null

    private var expanded = false
    private var isPaused = false
    private var elapsedLabel = "00:00"
    private var opacity = 0.92f
    private var showBrushButton = false
    private var showFacecamButton = false
    private var isBrushActive = false
    private var isFacecamActive = false

    val isShowing: Boolean get() = rootView != null

    fun show(
        opacity: Float = 0.92f,
        showBrush: Boolean = false,
        showFacecam: Boolean = false,
        brushActive: Boolean = false,
        facecamActive: Boolean = false
    ) {
        this.opacity = opacity.coerceIn(0.35f, 1.0f)
        val layoutChanged = (this.showBrushButton != showBrush) || (this.showFacecamButton != showFacecam)
        this.showBrushButton = showBrush
        this.showFacecamButton = showFacecam
        this.isBrushActive = brushActive
        this.isFacecamActive = facecamActive

        if (rootView != null) {
            rootView?.alpha = this.opacity
            if (layoutChanged) {
                renderContent()
            } else {
                updateFeatureButtonStates()
            }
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
            x = (14 * density).toInt()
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

    fun updateFeatures(
        opacity: Float,
        showBrush: Boolean,
        showFacecam: Boolean,
        brushActive: Boolean,
        facecamActive: Boolean
    ) {
        this.opacity = opacity.coerceIn(0.35f, 1.0f)
        val layoutChanged = (this.showBrushButton != showBrush) || (this.showFacecamButton != showFacecam)
        this.showBrushButton = showBrush
        this.showFacecamButton = showFacecam
        this.isBrushActive = brushActive
        this.isFacecamActive = facecamActive

        rootView?.alpha = this.opacity
        if (rootView != null) {
            if (layoutChanged && expanded) {
                renderContent()
            } else {
                updateFeatureButtonStates()
            }
        }
    }

    fun updateStatus(elapsedText: String, paused: Boolean) {
        elapsedLabel = elapsedText
        val pauseChanged = isPaused != paused
        isPaused = paused
        val badge = badgeView
        if (rootView != null && badge != null) {
            // Update in-place so buttons keep receiving touch events cleanly!
            badge.text = if (expanded) elapsedLabel else "● $elapsedLabel"
            val accentColor = if (isPaused) Color.parseColor("#FCD34D") else Color.parseColor("#FF4254")
            badge.setTextColor(accentColor)
            if (pauseChanged) {
                (rootView?.background as? GradientDrawable)?.setStroke(
                    (1f * context.resources.displayMetrics.density).toInt(),
                    if (isPaused) Color.argb(170, 252, 211, 77) else Color.argb(165, 255, 66, 84)
                )
                pauseBtnView?.let { btn ->
                    btn.setImageResource(if (isPaused) R.drawable.ic_flt_play else R.drawable.ic_flt_pause)
                    ImageViewCompat.setImageTintList(
                        btn,
                        ColorStateList.valueOf(if (isPaused) Color.parseColor("#FCD34D") else Color.WHITE)
                    )
                }
            }
        }
    }

    private fun updateFeatureButtonStates() {
        val density = context.resources.displayMetrics.density
        val dp = { v: Int -> (v * density).toInt() }
        brushBtnView?.let { btn ->
            btn.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(if (isBrushActive) Color.parseColor("#10374A") else Color.parseColor("#252D3D"))
                if (isBrushActive) setStroke(dp(1), Color.parseColor("#38BDF8"))
            }
            ImageViewCompat.setImageTintList(
                btn,
                ColorStateList.valueOf(if (isBrushActive) Color.parseColor("#38BDF8") else Color.WHITE)
            )
        }
        facecamBtnView?.let { btn ->
            btn.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(if (isFacecamActive) Color.parseColor("#10374A") else Color.parseColor("#252D3D"))
                if (isFacecamActive) setStroke(dp(1), Color.parseColor("#38BDF8"))
            }
            ImageViewCompat.setImageTintList(
                btn,
                ColorStateList.valueOf(if (isFacecamActive) Color.parseColor("#38BDF8") else Color.WHITE)
            )
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun renderContent() {
        val container = rootView ?: return
        val lp = params ?: return
        val density = context.resources.displayMetrics.density
        val dp = { v: Int -> (v * density).toInt() }

        container.removeAllViews()
        pauseBtnView = null
        brushBtnView = null
        facecamBtnView = null

        container.background = GradientDrawable().apply {
            setColor(Color.argb(242, 16, 20, 28))
            cornerRadius = dp(28).toFloat()
            setStroke(
                dp(1),
                if (isPaused) Color.argb(170, 252, 211, 77) else Color.argb(165, 255, 66, 84)
            )
        }
        container.setPadding(dp(if (expanded) 10 else 8), dp(6), dp(if (expanded) 8 else 8), dp(6))

        val badge = TextView(context).apply {
            text = if (expanded) elapsedLabel else "● $elapsedLabel"
            setTextColor(if (isPaused) Color.parseColor("#FCD34D") else Color.parseColor("#FF4254"))
            textSize = 12.5f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setPadding(dp(6), dp(8), dp(6), dp(8))
        }
        badgeView = badge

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
            fun addIconBtn(
                @DrawableRes iconRes: Int,
                contentDesc: String,
                bgColor: Int,
                iconTint: Int,
                strokeColor: Int? = null,
                action: () -> Unit
            ): ImageView {
                val btnSize = dp(34)
                val pad = dp(8)
                val iv = ImageView(context).apply {
                    setImageDrawable(ContextCompat.getDrawable(context, iconRes))
                    contentDescription = contentDesc
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    setPadding(pad, pad, pad, pad)
                    ImageViewCompat.setImageTintList(this, ColorStateList.valueOf(iconTint))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(bgColor)
                        if (strokeColor != null) setStroke(dp(1), strokeColor)
                    }
                    layoutParams = LinearLayout.LayoutParams(btnSize, btnSize).apply {
                        marginStart = dp(6)
                    }
                    setOnClickListener { action() }
                }
                container.addView(iv)
                return iv
            }

            pauseBtnView = addIconBtn(
                iconRes = if (isPaused) R.drawable.ic_flt_play else R.drawable.ic_flt_pause,
                contentDesc = context.getString(if (isPaused) R.string.studio_resume else R.string.studio_pause),
                bgColor = Color.parseColor("#252D3D"),
                iconTint = if (isPaused) Color.parseColor("#FCD34D") else Color.WHITE
            ) { onPauseResume() }

            addIconBtn(
                iconRes = R.drawable.ic_flt_stop,
                contentDesc = context.getString(R.string.studio_stop),
                bgColor = Color.parseColor("#FF4254"),
                iconTint = Color.WHITE
            ) { onStop() }

            addIconBtn(
                iconRes = R.drawable.ic_flt_snapshot,
                contentDesc = context.getString(R.string.studio_snapshot),
                bgColor = Color.parseColor("#252D3D"),
                iconTint = Color.parseColor("#38BDF8")
            ) { onSnapshot() }

            // Strictly show Brush button ONLY when Brush is enabled in Quick Controls
            if (showBrushButton) {
                brushBtnView = addIconBtn(
                    iconRes = R.drawable.ic_flt_brush,
                    contentDesc = context.getString(R.string.studio_brush),
                    bgColor = if (isBrushActive) Color.parseColor("#10374A") else Color.parseColor("#252D3D"),
                    iconTint = if (isBrushActive) Color.parseColor("#38BDF8") else Color.WHITE,
                    strokeColor = if (isBrushActive) Color.parseColor("#38BDF8") else null
                ) { onToggleBrush() }
            }

            // Strictly show Facecam button ONLY when Facecam is enabled in Quick Controls
            if (showFacecamButton) {
                facecamBtnView = addIconBtn(
                    iconRes = R.drawable.ic_flt_facecam,
                    contentDesc = context.getString(R.string.studio_facecam),
                    bgColor = if (isFacecamActive) Color.parseColor("#10374A") else Color.parseColor("#252D3D"),
                    iconTint = if (isFacecamActive) Color.parseColor("#38BDF8") else Color.WHITE,
                    strokeColor = if (isFacecamActive) Color.parseColor("#38BDF8") else null
                ) { onToggleFacecam() }
            }

            addIconBtn(
                iconRes = R.drawable.ic_flt_close,
                contentDesc = context.getString(R.string.close),
                bgColor = Color.parseColor("#1C222E"),
                iconTint = Color.parseColor("#CBD5E1")
            ) {
                expanded = false
                onDismiss()
            }
        }
    }

    fun hide() {
        rootView?.let { runCatching { windowManager.removeView(it) } }
        rootView = null
        badgeView = null
        pauseBtnView = null
        brushBtnView = null
        facecamBtnView = null
        params = null
    }
}
