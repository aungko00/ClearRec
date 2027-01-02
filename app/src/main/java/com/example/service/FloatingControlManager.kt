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
 * Draggable rounded-square floating control button that expands into a crisp studio bar
 * using the exact same Material Rounded icons as RecordScreen when recording:
 * Pause, Resume (Play), Stop, Snapshot (CameraAlt), Brush, and Facecam.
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
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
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

    private fun getLiveScreenBounds(): Pair<Int, Int> {
        val dm = android.util.DisplayMetrics()
        val displayManager = context.getSystemService(android.hardware.display.DisplayManager::class.java)
        val defaultDisplay = displayManager?.getDisplay(android.view.Display.DEFAULT_DISPLAY)
        var rawW = 0
        var rawH = 0
        val rotation = defaultDisplay?.rotation ?: android.view.Surface.ROTATION_0

        if (defaultDisplay != null) {
            @Suppress("DEPRECATION")
            defaultDisplay.getRealMetrics(dm)
            rawW = dm.widthPixels
            rawH = dm.heightPixels
        }
        if (rawW <= 0 || rawH <= 0) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val b = windowManager.maximumWindowMetrics.bounds
                rawW = b.width()
                rawH = b.height()
            } else {
                val resDm = context.resources.displayMetrics
                rawW = resDm.widthPixels
                rawH = resDm.heightPixels
            }
        }

        // Enforce exact rotation polarity so Landscape never receives stale portrait width on HyperOS/Android 12+
        val isLandscapeRotation = rotation == android.view.Surface.ROTATION_90 ||
            rotation == android.view.Surface.ROTATION_270
        val longSide = maxOf(rawW, rawH).coerceAtLeast(1)
        val shortSide = minOf(rawW, rawH).coerceAtLeast(1)
        return if (isLandscapeRotation) {
            Pair(longSide, shortSide)
        } else {
            Pair(shortSide, longSide)
        }
    }

    private fun clampToScreen(container: LinearLayout, lp: WindowManager.LayoutParams) {
        val (screenW, screenH) = getLiveScreenBounds()
        val w = container.width.takeIf { it > 0 } ?: 120
        val h = container.height.takeIf { it > 0 } ?: 80
        lp.x = lp.x.coerceIn(0, (screenW - w).coerceAtLeast(0))
        lp.y = lp.y.coerceIn(0, (screenH - h).coerceAtLeast(0))
    }

    fun onOrientationChanged() {
        val container = rootView ?: return
        val lp = params ?: return
        container.post {
            clampToScreen(container, lp)
            runCatching { windowManager.updateViewLayout(container, lp) }
        }
    }

    fun updateStatus(elapsedText: String, paused: Boolean) {
        elapsedLabel = elapsedText
        val pauseChanged = isPaused != paused
        isPaused = paused
        val badge = badgeView
        if (rootView != null && badge != null) {
            badge.text = if (expanded) elapsedLabel else "■ $elapsedLabel"
            val accentColor = if (isPaused) Color.parseColor("#FCD34D") else Color.parseColor("#FF4254")
            badge.setTextColor(accentColor)
            if (pauseChanged) {
                val dp = { v: Int -> (v * context.resources.displayMetrics.density).toInt() }
                (rootView?.background as? GradientDrawable)?.setStroke(
                    dp(1),
                    if (isPaused) Color.argb(185, 252, 211, 77) else Color.argb(185, 255, 66, 84)
                )
                pauseBtnView?.let { btn ->
                    btn.setImageResource(if (isPaused) R.drawable.ic_flt_play else R.drawable.ic_flt_pause)
                    btn.background = makeSquareBtnDrawable(
                        bgColor = Color.parseColor("#252D3D"),
                        strokeColor = (if (isPaused) Color.parseColor("#4ADE80") else Color.parseColor("#FCD34D"))
                    )
                    ImageViewCompat.setImageTintList(
                        btn,
                        ColorStateList.valueOf(if (isPaused) Color.parseColor("#4ADE80") else Color.parseColor("#FCD34D"))
                    )
                }
            }
        }
    }

    private fun makeSquareBtnDrawable(bgColor: Int, strokeColor: Int? = null): GradientDrawable {
        val density = context.resources.displayMetrics.density
        val dp = { v: Int -> (v * density).toInt() }
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(9).toFloat()
            setColor(bgColor)
            if (strokeColor != null) setStroke(dp(1), strokeColor)
        }
    }

    private fun updateFeatureButtonStates() {
        brushBtnView?.let { btn ->
            btn.background = makeSquareBtnDrawable(
                bgColor = if (isBrushActive) Color.parseColor("#10374A") else Color.parseColor("#252D3D"),
                strokeColor = if (isBrushActive) Color.parseColor("#38BDF8") else Color.parseColor("#3A455B")
            )
            ImageViewCompat.setImageTintList(
                btn,
                ColorStateList.valueOf(if (isBrushActive) Color.parseColor("#38BDF8") else Color.WHITE)
            )
        }
        facecamBtnView?.let { btn ->
            btn.background = makeSquareBtnDrawable(
                bgColor = if (isFacecamActive) Color.parseColor("#10374A") else Color.parseColor("#252D3D"),
                strokeColor = if (isFacecamActive) Color.parseColor("#38BDF8") else Color.parseColor("#3A455B")
            )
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

        // Crisp rounded-square floating container
        container.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(Color.argb(244, 15, 19, 26))
            cornerRadius = dp(12).toFloat()
            setStroke(
                dp(1),
                if (isPaused) Color.argb(185, 252, 211, 77) else Color.argb(185, 255, 66, 84)
            )
        }
        container.setPadding(dp(if (expanded) 10 else 10), dp(7), dp(if (expanded) 8 else 10), dp(7))

        val badge = TextView(context).apply {
            text = if (expanded) elapsedLabel else "■ $elapsedLabel"
            setTextColor(if (isPaused) Color.parseColor("#FCD34D") else Color.parseColor("#FF4254"))
            textSize = 12.5f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setPadding(dp(4), dp(8), dp(4), dp(8))
        }
        badgeView = badge

        var initX = 0
        var initY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        val dragTouchListener = android.view.View.OnTouchListener { _, event ->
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
                    clampToScreen(container, lp)
                    runCatching { windowManager.updateViewLayout(container, lp) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        expanded = !expanded
                        renderContent()
                        container.post {
                            clampToScreen(container, lp)
                            runCatching { windowManager.updateViewLayout(container, lp) }
                        }
                    } else {
                        clampToScreen(container, lp)
                        runCatching { windowManager.updateViewLayout(container, lp) }
                    }
                    true
                }
                else -> false
            }
        }
        badge.setOnTouchListener(dragTouchListener)
        container.setOnTouchListener(dragTouchListener)
        container.addView(badge)

        if (expanded) {
            fun addSquareIconBtn(
                @DrawableRes iconRes: Int,
                contentDesc: String,
                bgColor: Int,
                iconTint: Int,
                strokeColor: Int? = null,
                action: () -> Unit
            ): ImageView {
                val btnSize = dp(36)
                val pad = dp(8)
                val iv = ImageView(context).apply {
                    setImageDrawable(ContextCompat.getDrawable(context, iconRes))
                    contentDescription = contentDesc
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    setPadding(pad, pad, pad, pad)
                    ImageViewCompat.setImageTintList(this, ColorStateList.valueOf(iconTint))
                    background = makeSquareBtnDrawable(bgColor, strokeColor)
                    layoutParams = LinearLayout.LayoutParams(btnSize, btnSize).apply {
                        marginStart = dp(6)
                    }
                    setOnClickListener { action() }
                }
                container.addView(iv)
                return iv
            }

            // Pause / Resume — exact RecordScreen Icons.Rounded.Pause / PlayArrow + matching accent colors
            pauseBtnView = addSquareIconBtn(
                iconRes = if (isPaused) R.drawable.ic_flt_play else R.drawable.ic_flt_pause,
                contentDesc = context.getString(if (isPaused) R.string.studio_resume else R.string.studio_pause),
                bgColor = Color.parseColor("#252D3D"),
                iconTint = if (isPaused) Color.parseColor("#4ADE80") else Color.parseColor("#FCD34D"),
                strokeColor = if (isPaused) Color.parseColor("#4ADE80") else Color.parseColor("#FCD34D")
            ) { onPauseResume() }

            // Stop — exact RecordScreen Icons.Rounded.Stop
            addSquareIconBtn(
                iconRes = R.drawable.ic_flt_stop,
                contentDesc = context.getString(R.string.studio_stop),
                bgColor = Color.parseColor("#FF4254"),
                iconTint = Color.WHITE
            ) { onStop() }

            // Snapshot — exact RecordScreen Icons.Rounded.CameraAlt in vibrant green
            addSquareIconBtn(
                iconRes = R.drawable.ic_flt_snapshot,
                contentDesc = context.getString(R.string.studio_snapshot),
                bgColor = Color.parseColor("#0F2A20"),
                iconTint = Color.parseColor("#34D399"),
                strokeColor = Color.parseColor("#34D399")
            ) { onSnapshot() }

            // Brush — exact RecordScreen Icons.Rounded.Brush (shown ONLY when Brush is ON)
            if (showBrushButton) {
                brushBtnView = addSquareIconBtn(
                    iconRes = R.drawable.ic_flt_brush,
                    contentDesc = context.getString(R.string.studio_brush),
                    bgColor = if (isBrushActive) Color.parseColor("#10374A") else Color.parseColor("#252D3D"),
                    iconTint = if (isBrushActive) Color.parseColor("#38BDF8") else Color.WHITE,
                    strokeColor = if (isBrushActive) Color.parseColor("#38BDF8") else Color.parseColor("#3A455B")
                ) { onToggleBrush() }
            }

            // Facecam — shown ONLY when Facecam is ON
            if (showFacecamButton) {
                facecamBtnView = addSquareIconBtn(
                    iconRes = R.drawable.ic_flt_facecam,
                    contentDesc = context.getString(R.string.studio_facecam),
                    bgColor = if (isFacecamActive) Color.parseColor("#10374A") else Color.parseColor("#252D3D"),
                    iconTint = if (isFacecamActive) Color.parseColor("#38BDF8") else Color.WHITE,
                    strokeColor = if (isFacecamActive) Color.parseColor("#38BDF8") else Color.parseColor("#3A455B")
                ) { onToggleFacecam() }
            }

            addSquareIconBtn(
                iconRes = R.drawable.ic_flt_close,
                contentDesc = context.getString(R.string.close),
                bgColor = Color.parseColor("#1C222E"),
                iconTint = Color.parseColor("#CBD5E1"),
                strokeColor = Color.parseColor("#323B4E")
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
