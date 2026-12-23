package com.justnpcx.starveil.core.ui.util

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing

/**
 * A1 / Fire TV: a 2dp accent ring drawn inside the bounds while D-pad or
 * keyboard focus is held. Drawn inside the shape so it never shifts layout.
 */
fun Modifier.focusRing(focused: Boolean, radius: Dp, color: Color): Modifier =
    if (!focused) {
        this
    } else {
        drawBehind {
            val stroke = StarveilSpacing.focusRingStroke.toPx()
            drawRoundRect(
                color = color,
                topLeft = Offset(stroke / 2, stroke / 2),
                size = Size(size.width - stroke, size.height - stroke),
                cornerRadius = CornerRadius(radius.toPx()),
                style = Stroke(stroke),
            )
        }
    }
