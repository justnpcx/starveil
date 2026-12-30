package com.justnpcx.starveil.core.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.progressSemantics
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.util.effectiveMotionScale

/**
 * E-A8: the app's one loading spinner.
 *
 * At reduced motion (animator scale 0) a spinning Material indicator freezes
 * into a dot, so this draws a static 270° arc with the gap at the top instead.
 * The loading semantics are the same indeterminate progress semantics M3 uses.
 * At scale 0.5 M3's internal rotation speed is not controllable; that is an
 * accepted exemption shared with the sheets.
 */
@Composable
fun StarveilSpinner(
    modifier: Modifier = Modifier,
    color: Color = StarveilColors.selInk,
    strokeWidth: Dp = StarveilSpacing.spinnerStroke,
) {
    if (effectiveMotionScale() <= 0f) {
        Canvas(
            modifier = modifier
                .size(StarveilSpacing.spinnerSize)
                .progressSemantics(),
        ) {
            val stroke = strokeWidth.toPx()
            val inset = stroke / 2f
            drawArc(
                color = color,
                startAngle = -45f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = Size(size.width - stroke, size.height - stroke),
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }
    } else {
        CircularProgressIndicator(
            modifier = modifier,
            color = color,
            strokeWidth = strokeWidth,
        )
    }
}
