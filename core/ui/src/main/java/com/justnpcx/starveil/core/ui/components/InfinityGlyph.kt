package com.justnpcx.starveil.core.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing

/**
 * The infinity mark as ink, not as a font glyph.
 *
 * Q-round §3.2 pins the geometry: a 22dp x 13dp box, 2.25dp stroke, round
 * caps and joins. Drawing it with a Path keeps the exact box in every font
 * scale and every typeface — a "∞" character changes size with the font, and
 * enlarging a glyph is not the same thing as drawing a mark.
 */
@Composable
fun InfinityGlyph(
    modifier: Modifier = Modifier,
    color: Color = StarveilColors.ink,
    strokeWidth: Dp = StarveilSpacing.homeInfinityStroke,
) {
    Canvas(
        modifier = modifier.size(
            width = StarveilSpacing.homeInfinityWidth,
            height = StarveilSpacing.homeInfinityHeight,
        ),
    ) {
        val sw = strokeWidth.toPx()
        val w = size.width
        val h = size.height
        val cy = h / 2f
        val inset = sw / 2f
        val top = inset
        val bottom = h - inset
        val left = inset
        val right = w - inset
        val mid = w / 2f
        val reach = w * 0.17f
        val path = Path().apply {
            moveTo(mid, cy)
            cubicTo(mid + reach, top, right, top, right, cy)
            cubicTo(right, bottom, mid + reach, bottom, mid, cy)
            cubicTo(mid - reach, bottom, left, bottom, left, cy)
            cubicTo(left, top, mid - reach, top, mid, cy)
            close()
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(
                width = sw,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
    }
}
