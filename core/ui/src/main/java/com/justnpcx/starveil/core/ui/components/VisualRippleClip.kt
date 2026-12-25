package com.justnpcx.starveil.core.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing

/**
 * C2: clips a press ripple to the visual capsule centred inside a larger
 * touch target.
 *
 * The clickable node keeps the 48dp target bounds; the clip outline is the
 * visual shape (default capsule, radius = half the visual height). When the
 * node grows past the touch target (large font scales), the visual shape
 * grows with it.
 */
fun Modifier.visualRippleClip(
    visualHeight: Dp,
    visualWidth: Dp? = null,
    touchHeight: Dp = StarveilSpacing.touchTarget,
    cornerRadius: Dp? = null,
): Modifier = clip(VisualRippleShape(visualHeight, visualWidth, touchHeight, cornerRadius))

private data class VisualRippleShape(
    val visualHeight: Dp,
    val visualWidth: Dp?,
    val touchHeight: Dp,
    val cornerRadius: Dp?,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val touchPx = with(density) { touchHeight.toPx() }
        val height = if (size.height > touchPx + 0.5f) {
            size.height
        } else {
            with(density) { visualHeight.toPx() }
        }.coerceAtMost(size.height)
        val width = visualWidth?.let { with(density) { it.toPx() } }
            ?.coerceAtMost(size.width) ?: size.width
        val insetX = ((size.width - width) / 2f).coerceAtLeast(0f)
        val insetY = ((size.height - height) / 2f).coerceAtLeast(0f)
        val radius = cornerRadius?.let { with(density) { it.toPx() } }
            ?: (minOf(width, height) / 2f)
        val clamped = radius.coerceAtMost(minOf(width, height) / 2f)
        return Outline.Rounded(
            RoundRect(
                rect = Rect(
                    left = insetX,
                    top = insetY,
                    right = insetX + width,
                    bottom = insetY + height,
                ),
                cornerRadius = CornerRadius(clamped, clamped),
            ),
        )
    }
}
