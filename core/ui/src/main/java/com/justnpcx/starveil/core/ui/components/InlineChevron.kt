package com.justnpcx.starveil.core.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.justnpcx.starveil.core.ui.theme.Motion
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.util.effectiveMotionScale

/** The one line-chevron's semantic directions (z71 B1/B3). */
enum class ChevronDirection {
    /** Collapsed / expandable: points down (⌄). */
    Down,

    /** Page jump (›): the same glyph rotated -90°. */
    Right,

    /** Expanded: rotated 180° from Down. */
    Up,

    /** Mirrored page jump (‹). */
    Left,
}

/**
 * z71 B1: the app's only chevron.
 *
 * A 24-unit viewport path `M5.5 8.5 L12 15 L18.5 8.5` with round caps and
 * joins, stroked at a constant 1.5dp whatever the container size. Inline
 * dropdown type: 18dp container (ink box 9.8×4.9dp). Row-end expand and page
 * jump: 20dp container (ink box 10.8×5.4dp, rotated 5.4×10.8dp for ›).
 *
 * Semantics are fixed by [direction] (or [expanded]): › only ever means a page
 * jump, ⌄ only ever means an in-place expand/collapse, and an expanded row
 * rotates its chevron 180° over 200ms on the standard curve. Nothing else in
 * the app may draw a chevron.
 */
@Composable
fun InlineChevron(
    modifier: Modifier = Modifier,
    size: Dp = StarveilSpacing.chevronInline,
    direction: ChevronDirection = ChevronDirection.Down,
    tint: Color = StarveilColors.ink2,
    /** When non-null, 0 = collapsed (Down) and 1 = expanded (Up), animated. */
    expanded: Boolean? = null,
) {
    val motionScale = effectiveMotionScale()
    val target = when {
        expanded != null -> if (expanded) 180f else 0f
        else -> when (direction) {
            ChevronDirection.Down -> 0f
            ChevronDirection.Right -> -90f
            ChevronDirection.Up -> 180f
            ChevronDirection.Left -> 90f
        }
    }
    val rotation by animateFloatAsState(
        targetValue = target,
        animationSpec = Motion.standard(Motion.short, motionScale),
        label = "chevron-rotation",
    )
    Canvas(modifier = modifier.size(size)) {
        val unit = this.size.minDimension / 24f
        val path = Path().apply {
            moveTo(5.5f * unit, 8.5f * unit)
            lineTo(12f * unit, 15f * unit)
            lineTo(18.5f * unit, 8.5f * unit)
        }
        rotate(degrees = rotation, pivot = center) {
            drawPath(
                path = path,
                color = tint,
                style = Stroke(
                    width = 1.5.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }
    }
}

/** The line chevron's path extent at a given container size (for tests). */
internal fun chevronInkBox(size: Dp): Pair<Dp, Dp> =
    (13f / 24f * size.value).dp to (6.5f / 24f * size.value).dp
