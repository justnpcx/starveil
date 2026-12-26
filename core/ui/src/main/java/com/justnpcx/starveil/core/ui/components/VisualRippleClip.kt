package com.justnpcx.starveil.core.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection

/**
 * C2/P1-3: clips a press ripple to the visual capsule centred inside a larger
 * touch target.
 *
 * The clickable node keeps the full 48dp hit bounds; only drawing (the ripple
 * and the content) is clipped to the visual shape (default capsule, radius =
 * half the visual height). A draw-only clip is used on purpose so the 48dp
 * pointer hit area is not clipped to the visual pill. Callers whose visual
 * shape can grow at large font scales pass the measured visual height
 * (LatencyPill pattern) so the ripple never spills past the pill.
 */
fun Modifier.visualRippleClip(
    visualHeight: Dp,
    visualWidth: Dp? = null,
    cornerRadius: Dp? = null,
): Modifier {
    val shape = VisualRippleShape(visualHeight, visualWidth, cornerRadius)
    return drawWithContent {
        val outline = shape.createOutline(size, layoutDirection, this)
        val path = Path()
        when (outline) {
            is Outline.Rounded -> path.addRoundRect(outline.roundRect)
            is Outline.Rectangle -> path.addRect(outline.rect)
            is Outline.Generic -> path.addPath(outline.path)
        }
        clipPath(path) {
            this@drawWithContent.drawContent()
        }
    }
}

internal data class VisualRippleShape(
    val visualHeight: Dp,
    val visualWidth: Dp?,
    val cornerRadius: Dp?,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val height = with(density) { visualHeight.toPx() }.coerceAtMost(size.height)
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
