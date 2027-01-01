package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Lightweight GPU-only hover + press visual feedback modifier.
 * Uses graphicsLayer so hovering/pressing never triggers layout or recomposition overhead.
 */
fun Modifier.hoverInteractive(
    interactionSource: MutableInteractionSource? = null,
    cornerRadius: Dp = 12.dp,
    hoverBorderColor: Color = Color.Unspecified,
    hoverScale: Float = 1.015f,
    pressScale: Float = 0.975f,
    enabled: Boolean = true
): Modifier = composed {
    if (!enabled) return@composed this
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val isHovered by source.collectIsHoveredAsState()
    val isPressed by source.collectIsPressedAsState()

    val targetScale = when {
        isPressed -> pressScale
        isHovered -> hoverScale
        else -> 1f
    }
    val scale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 520f),
        label = "hoverScale"
    )
    val overlayAlpha by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.12f
            isHovered -> 0.08f
            else -> 0f
        },
        animationSpec = spring(dampingRatio = 0.9f, stiffness = 520f),
        label = "hoverAlpha"
    )

    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .drawWithContent {
            drawContent()
            if (overlayAlpha > 0.004f) {
                val r = cornerRadius.toPx()
                val tint = if (hoverBorderColor != Color.Unspecified) hoverBorderColor else Color.White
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
        }
}
