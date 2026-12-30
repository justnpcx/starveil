package com.justnpcx.starveil.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.justnpcx.starveil.core.ui.theme.Motion
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing

/**
 * The skeleton's alpha: one static value on every page.
 *
 * S1: the loading state is a static skeleton, no shimmer. A still block also
 * keeps the reduced-motion path identical to the normal one.
 */
@Composable
fun rememberSkeletonAlpha(): Float = Motion.fadeDim

/** A single placeholder block: a pill, a line, or a whole card's worth. */
@Composable
fun StarveilSkeletonBlock(
    alpha: Float,
    modifier: Modifier = Modifier,
    corner: Dp = StarveilSpacing.skeletonCorner,
    /** The block's role colour; it is drawn at [alpha]. */
    color: Color = StarveilColors.segBg,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(corner))
            .background(color.copy(alpha = alpha)),
    )
}

/**
 * A row-shaped placeholder, for a list that is still reading its data.
 *
 * The shape mirrors a node row — status dot, name, secondary line, a number at
 * the end — so the list does not jump when the real rows arrive. It is drawn
 * from tokens, never from a screenshot, so it follows the palette.
 *
 * The shimmer is a slow alpha pulse, not a moving highlight: a sweep across a
 * list of rows is the most expensive thing a Fire TV's fill rate can be asked
 * to do, and the skeleton is already the least important pixel on screen.
 */
@Composable
fun StarveilSkeletonRow(
    modifier: Modifier = Modifier,
    showDivider: Boolean = true,
    titleWidth: Float = 0.46f,
    subtitleWidth: Float = 0.72f,
) {
    val line = StarveilColors.line
    val block = StarveilColors.segBg
    val alpha = Motion.fadeDim
    Row(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                if (showDivider) {
                    drawLine(
                        color = line,
                        start = Offset(StarveilSpacing.lg.toPx(), size.height),
                        end = Offset(size.width, size.height),
                        strokeWidth = StarveilSpacing.hairline.toPx(),
                    )
                }
            }
            .heightIn(min = StarveilSpacing.rowHeight)
            .padding(horizontal = StarveilSpacing.cardInset, vertical = StarveilSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(StarveilSpacing.skeletonLineHeight)
                .clip(CircleShape)
                .background(block.copy(alpha = alpha)),
        )
        Spacer(modifier = Modifier.width(StarveilSpacing.sm))
        Column(modifier = Modifier.weight(1f)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(titleWidth)
                    .height(StarveilSpacing.skeletonTitleHeight)
                    .clip(RoundedCornerShape(StarveilSpacing.xs))
                    .background(block.copy(alpha = alpha)),
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.skeletonGap))
            Box(
                modifier = Modifier
                    .fillMaxWidth(subtitleWidth)
                    .height(StarveilSpacing.skeletonLineHeight)
                    .clip(RoundedCornerShape(StarveilSpacing.xs))
                    .background(block.copy(alpha = alpha)),
            )
        }
        Spacer(modifier = Modifier.width(StarveilSpacing.md))
        Box(
            modifier = Modifier
                .width(StarveilSpacing.skeletonTrailingWidth)
                .height(StarveilSpacing.skeletonTitleHeight)
                .clip(RoundedCornerShape(StarveilSpacing.xs))
                .background(block.copy(alpha = alpha)),
        )
    }
}
