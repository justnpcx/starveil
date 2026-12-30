package com.justnpcx.starveil.core.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.justnpcx.starveil.core.ui.theme.Motion
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.util.effectiveMotionScale
import com.justnpcx.starveil.core.ui.util.focusRing
import kotlin.math.roundToInt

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
    contentDescription: String? = null,
    /**
     * The em of the text this chevron sits next to. Used only to publish the
     * baseline alignment line so `Modifier.alignByBaseline()` lines the ink
     * box's center up with the Chinese face's cap-height midline (0.35em
     * above the baseline).
     */
    textSize: TextUnit = StarveilType.rowTitle.fontSize,
) {
    val motionScale = effectiveMotionScale()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val target = chevronRotationDegrees(direction, expanded, rtl)
    val rotation by animateFloatAsState(
        targetValue = target,
        animationSpec = Motion.standard(Motion.short, motionScale),
        label = "chevron-rotation",
    )
    val semantics = if (contentDescription != null) {
        Modifier.semantics { this.contentDescription = contentDescription }
    } else {
        Modifier
    }
    Layout(
        modifier = modifier.size(size).then(semantics),
        content = {
            Canvas(modifier = Modifier.fillMaxSize()) {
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
                            width = StarveilSpacing.strokeMid.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                }
            }
        },
    ) { measurables, constraints ->
        val placeable = measurables.first().measure(constraints)
        val inkCenter = (11.75f / 24f) * placeable.height
        val baseline = (inkCenter + 0.35f * textSize.toPx()).roundToInt()
        layout(
            width = placeable.width,
            height = placeable.height,
            alignmentLines = mapOf(FirstBaseline to baseline),
        ) {
            placeable.place(0, 0)
        }
    }
}

/** The single place that maps a chevron's meaning to its rotation (z71 B3). */
internal fun chevronRotationDegrees(
    direction: ChevronDirection,
    expanded: Boolean?,
    isRtl: Boolean,
): Float = when {
    expanded != null -> if (expanded) 180f else 0f
    else -> when (direction) {
        ChevronDirection.Down -> 0f
        ChevronDirection.Right -> if (isRtl) 90f else -90f
        ChevronDirection.Up -> 180f
        ChevronDirection.Left -> if (isRtl) -90f else 90f
    }
}

/**
 * The one back action: a bare 20dp chevron in a 44dp hit box (z71 E1).
 *
 * Used by the secondary top bars so a back affordance is the same component
 * as every other chevron instead of a second vector. The 20dp container sits
 * centred in the 44dp target, so a target at x=4 puts the glyph at x=16.
 */
@Composable
fun StarveilChevronAction(
    direction: ChevronDirection,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = StarveilColors.ink,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Box(
        modifier = modifier
            .size(StarveilSpacing.secondaryBackHitSize)
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .focusRing(focused, StarveilSpacing.secondaryBackHitSize / 2, StarveilColors.accent)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        InlineChevron(
            size = StarveilSpacing.chevronRowEnd,
            direction = direction,
            tint = tint,
            modifier = Modifier.testTag("back-chevron"),
        )
    }
}

/** The line chevron's path extent at a given container size (for tests). */
internal fun chevronInkBox(size: Dp): Pair<Dp, Dp> =
    (13f / 24f * size.value).dp to (6.5f / 24f * size.value).dp
