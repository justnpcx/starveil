package com.justnpcx.starveil.core.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing

/**
 * The four-point star: the brand's one shape.
 *
 * Filled it is a neutral ink mark (Z13 amendment 6: the brand gradient lives
 * only on the app icon and the About mark); hollow it is a 1.5dp outline in
 * [hollow]. The silhouette is the same in both modes and at every size, so the
 * 13dp list mark, the 30dp ring mark and the launcher icon are recognisably
 * one thing.
 *
 * [hollow] defaults to the neutral outline grey, and the connection ring passes
 * the standby amber when it is disconnected — the star and the ring around it
 * are one object, so they take the same colour in that state.
 */
@Composable
fun StarveilStar(
    modifier: Modifier = Modifier,
    filled: Boolean = true,
    size: Dp = StarveilSpacing.starSize,
    /** The outline's colour when [filled] is false. */
    hollow: Color = StarveilColors.chipB,
) {
    val off = hollow
    val fill = StarveilColors.ink
    Canvas(modifier = modifier.size(size)) {
        val r = this.size.minDimension / 2f
        val c = Offset(this.size.width / 2f, this.size.height / 2f)
        val path = Path().apply {
            moveTo(c.x, c.y - r)
            cubicTo(c.x + 0.08f * r, c.y - 0.30f * r, c.x + 0.30f * r, c.y - 0.08f * r, c.x + r, c.y)
            cubicTo(c.x + 0.30f * r, c.y + 0.08f * r, c.x + 0.08f * r, c.y + 0.30f * r, c.x, c.y + r)
            cubicTo(c.x - 0.08f * r, c.y + 0.30f * r, c.x - 0.30f * r, c.y + 0.08f * r, c.x - r, c.y)
            cubicTo(c.x - 0.30f * r, c.y - 0.08f * r, c.x - 0.08f * r, c.y - 0.30f * r, c.x, c.y - r)
            close()
        }
        if (filled) {
            drawPath(
                path = path,
                color = fill,
            )
        } else {
            drawPath(
                path = path,
                color = off,
                style = Stroke(width = StarveilSpacing.strokeMid.toPx()),
            )
        }
    }
}

/** The ring's own fill, for a solid star without a gradient. */
@Composable
fun StarveilStar(color: Color, modifier: Modifier = Modifier, size: Dp = StarveilSpacing.starSize) {
    Canvas(modifier = modifier.size(size)) {
        val r = this.size.minDimension / 2f
        val c = Offset(this.size.width / 2f, this.size.height / 2f)
        val path = Path().apply {
            moveTo(c.x, c.y - r)
            cubicTo(c.x + 0.08f * r, c.y - 0.30f * r, c.x + 0.30f * r, c.y - 0.08f * r, c.x + r, c.y)
            cubicTo(c.x + 0.30f * r, c.y + 0.08f * r, c.x + 0.08f * r, c.y + 0.30f * r, c.x, c.y + r)
            cubicTo(c.x - 0.08f * r, c.y + 0.30f * r, c.x - 0.30f * r, c.y + 0.08f * r, c.x - r, c.y)
            cubicTo(c.x - 0.30f * r, c.y - 0.08f * r, c.x - 0.08f * r, c.y - 0.30f * r, c.x, c.y - r)
            close()
        }
        drawPath(path = path, color = color)
    }
}
