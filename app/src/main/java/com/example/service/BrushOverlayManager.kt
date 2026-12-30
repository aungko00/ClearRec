package com.example.service

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.example.R

/**
 * Lightweight native screen annotation canvas overlay.
 * Supports freehand smooth curves, 6 colors, stroke width, undo, clear, and instant close.
 */
class BrushOverlayManager(
    private val context: Context,
    private val onClose: () -> Unit
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var rootView: View? = null
    val isShowing: Boolean get() = rootView != null

    fun show() {
        if (rootView != null) return
        val density = context.resources.displayMetrics.density
        val dp = { v: Int -> (v * density).toInt() }

        val container = FrameLayout(context)
        val drawView = StrokeCanvasView(context)
        container.addView(
            drawView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        // Bottom floating compact toolbar
        val barBg = GradientDrawable().apply {
            setColor(Color.argb(235, 22, 26, 34))
            cornerRadius = dp(24).toFloat()
            setStroke(dp(1), Color.argb(120, 255, 255, 255))
        }

        val bar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = barBg
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }

        val colors = listOf(
            Color.parseColor("#FF3B4E"),
            Color.parseColor("#22D3EE"),
            Color.parseColor("#FBBF24"),
            Color.parseColor("#34D399"),
            Color.WHITE,
            Color.BLACK
        )
        val swatchViews = mutableListOf<View>()
        colors.forEachIndexed { idx, color ->
            val swatch = View(context).apply {
                val lp = LinearLayout.LayoutParams(dp(26), dp(26)).apply {
                    marginEnd = dp(8)
                }
                layoutParams = lp
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(color)
                    setStroke(dp(if (idx == 0) 3 else 1), if (idx == 0) Color.WHITE else Color.GRAY)
                }
                setOnClickListener {
                    drawView.setStrokeColor(color)
                    swatchViews.forEachIndexed { sIdx, sv ->
                        (sv.background as? GradientDrawable)?.setStroke(
                            dp(if (sIdx == idx) 3 else 1),
                            if (sIdx == idx) Color.WHITE else Color.GRAY
                        )
                    }
                }
            }
            swatchViews.add(swatch)
            bar.addView(swatch)
        }

        fun makeActionChip(label: String, bgHex: String, onClick: () -> Unit): TextView {
            return TextView(context).apply {
                text = label
                setTextColor(Color.WHITE)
                textSize = 12f
                setPadding(dp(12), dp(6), dp(12), dp(6))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor(bgHex))
                    cornerRadius = dp(14).toFloat()
                }
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginStart = dp(6)
                }
                layoutParams = lp
                setOnClickListener { onClick() }
            }
        }

        bar.addView(makeActionChip(context.getString(R.string.overlay_brush_undo), "#2A303E") {
            drawView.undo()
        })
        bar.addView(makeActionChip(context.getString(R.string.overlay_brush_clear), "#2A303E") {
            drawView.clear()
        })
        bar.addView(makeActionChip(context.getString(R.string.overlay_brush_close), "#FF3B4E") {
            hide()
            onClose()
        })

        val scroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            addView(bar)
        }
        val barLp = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        ).apply {
            bottomMargin = dp(48)
            marginStart = dp(12)
            marginEnd = dp(12)
        }
        container.addView(scroll, barLp)

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )

        runCatching {
            windowManager.addView(container, params)
            rootView = container
        }
    }

    fun hide() {
        rootView?.let { view ->
            runCatching { windowManager.removeView(view) }
            rootView = null
        }
    }

    private class StrokeCanvasView(context: Context) : View(context) {
        private data class Stroke(val path: Path, val paint: Paint)

        private val strokes = mutableListOf<Stroke>()
        private var currentPath: Path? = null
        private var currentColor: Int = Color.parseColor("#FF3B4E")
        private var lastX = 0f
        private var lastY = 0f

        private fun makePaint(color: Int): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
            strokeWidth = 9f * resources.displayMetrics.density / 2.5f
        }

        fun setStrokeColor(color: Int) {
            currentColor = color
        }

        fun undo() {
            if (strokes.isNotEmpty()) {
                strokes.removeAt(strokes.lastIndex)
                invalidate()
            }
        }

        fun clear() {
            strokes.clear()
            currentPath = null
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            for (s in strokes) {
                canvas.drawPath(s.path, s.paint)
            }
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            val x = event.x
            val y = event.y
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    val path = Path().apply { moveTo(x, y) }
                    currentPath = path
                    strokes.add(Stroke(path, makePaint(currentColor)))
                    lastX = x
                    lastY = y
                    invalidate()
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    currentPath?.quadTo(lastX, lastY, (x + lastX) / 2f, (y + lastY) / 2f)
                    lastX = x
                    lastY = y
                    invalidate()
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    currentPath?.lineTo(x, y)
                    currentPath = null
                    invalidate()
                    return true
                }
            }
            return super.onTouchEvent(event)
        }
    }
}
