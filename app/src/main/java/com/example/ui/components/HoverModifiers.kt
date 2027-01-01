package com.example.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.invalidateLayer
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

/**
 * Ultra-lightweight Modifier.Node hover/press feedback modifier.
 * Zero composed{}, zero remember{}, zero idle coroutines, and zero recompositions.
 * Scales directly on the GPU layer and draws subtle hover/press tint & border glow.
 */
fun Modifier.hoverInteractive(
    @Suppress("UNUSED_PARAMETER") interactionSource: MutableInteractionSource? = null,
    cornerRadius: Dp = 12.dp,
    hoverBorderColor: Color = Color.Unspecified,
    hoverScale: Float = 1.015f,
    pressScale: Float = 0.975f,
    enabled: Boolean = true
): Modifier {
    if (!enabled) return this
    return this then HoverInteractiveElement(
        cornerRadius = cornerRadius,
        hoverBorderColor = hoverBorderColor,
        hoverScale = hoverScale,
        pressScale = pressScale
    )
}

private data class HoverInteractiveElement(
    val cornerRadius: Dp,
    val hoverBorderColor: Color,
    val hoverScale: Float,
    val pressScale: Float
) : ModifierNodeElement<HoverInteractiveNode>() {

    override fun create(): HoverInteractiveNode = HoverInteractiveNode(
        cornerRadius = cornerRadius,
        hoverBorderColor = hoverBorderColor,
        hoverScale = hoverScale,
        pressScale = pressScale
    )

    override fun update(node: HoverInteractiveNode) {
        node.cornerRadius = cornerRadius
        node.hoverBorderColor = hoverBorderColor
        node.hoverScale = hoverScale
        node.pressScale = pressScale
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "hoverInteractive"
        properties["cornerRadius"] = cornerRadius
        properties["hoverBorderColor"] = hoverBorderColor
        properties["hoverScale"] = hoverScale
        properties["pressScale"] = pressScale
    }
}

private class HoverInteractiveNode(
    var cornerRadius: Dp,
    var hoverBorderColor: Color,
    var hoverScale: Float,
    var pressScale: Float
) : Modifier.Node(), DrawModifierNode, LayoutModifierNode, PointerInputModifierNode {

    private var isHovered = false
    private var isPressed = false

    private val currentScale: Float
        get() = when {
            isPressed -> pressScale
            isHovered -> hoverScale
            else -> 1f
        }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) {
            val s = currentScale
            if (s == 1f) {
                placeable.place(0, 0)
            } else {
                placeable.placeWithLayer(0, 0) {
                    scaleX = s
                    scaleY = s
                }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (!isHovered && !isPressed) return
        val r = cornerRadius.toPx()
        val tint = if (hoverBorderColor != Color.Unspecified) hoverBorderColor else Color.White
        val overlayAlpha = if (isPressed) 0.11f else 0.07f
        drawRoundRect(
            color = tint.copy(alpha = overlayAlpha),
            cornerRadius = CornerRadius(r, r)
        )
        if (isHovered && hoverBorderColor != Color.Unspecified) {
            drawRoundRect(
                color = hoverBorderColor.copy(alpha = 0.65f),
                cornerRadius = CornerRadius(r, r),
                style = Stroke(width = 1.5.dp.toPx())
            )
        }
    }

    override fun onPointerEvent(
        pointerEvent: PointerEvent,
        pass: PointerEventPass,
        bounds: IntSize
    ) {
        if (pass != PointerEventPass.Initial) return
        var changed = false
        when (pointerEvent.type) {
            PointerEventType.Enter -> {
                if (!isHovered) { isHovered = true; changed = true }
            }
            PointerEventType.Exit -> {
                if (isHovered || isPressed) { isHovered = false; isPressed = false; changed = true }
            }
            PointerEventType.Press -> {
                if (!isPressed) { isPressed = true; changed = true }
            }
            PointerEventType.Release -> {
                if (isPressed) { isPressed = false; changed = true }
            }
        }
        if (changed) {
            invalidateLayer()
            invalidateDraw()
        }
    }

    override fun onCancelPointerInput() {
        if (isHovered || isPressed) {
            isHovered = false
            isPressed = false
            invalidateLayer()
            invalidateDraw()
        }
    }
}
