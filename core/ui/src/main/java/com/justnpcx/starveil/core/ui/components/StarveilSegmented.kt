package com.justnpcx.starveil.core.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.justnpcx.starveil.core.ui.theme.CoolShadow
import com.justnpcx.starveil.core.ui.theme.Motion
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.util.effectiveMotionScale
import com.justnpcx.starveil.core.ui.util.focusRing

/**
 * A two-or-more segment control: a trough, and one selected pill.
 *
 * The pill is a single shape that travels between slots on a soft spring, so
 * the selection reads as one object moving rather than two fills swapping. Both
 * directions are always tappable — including the direction that is already
 * selected, which is what makes the control impossible to get stuck in. The
 * caller owns the state; this component only reports the tap.
 */
@Composable
fun StarveilSegmented(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    proportional: Boolean = false,
) {
    // Equal thirds cut a long label: the part that does not fit is painted
    // over by the next pill, and no ellipsis ever appears because the text is
    // not what is being truncated — the space is. With [proportional] the
    // width follows the words, so "Follow system" keeps its second word while
    // "Day" gives up room it never needed.
    val weights = options.map { if (proportional) (it.length + 4).toFloat() else 1f }
    val motionScale = effectiveMotionScale()
    val total = weights.sum().coerceAtLeast(1f)
    val index = selectedIndex.coerceIn(0, options.lastIndex.coerceAtLeast(0))
    val isDark = StarveilColors.isDark
    val pillColor = if (isDark) StarveilColors.raised else StarveilColors.card
    val pillShadow = if (isDark) {
        Modifier
    } else {
        Modifier.shadow(
            elevation = StarveilSpacing.xxs,
            shape = CircleShape,
            clip = false,
            ambientColor = CoolShadow.copy(alpha = StarveilSpacing.segmentPillShadowAlpha),
            spotColor = CoolShadow.copy(alpha = StarveilSpacing.segmentPillShadowAlpha),
        )
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            // E-A4: 48dp is the floor, not a cap — at large font scales the
            // trough grows with its labels instead of clipping them.
            .heightIn(min = StarveilSpacing.touchTarget)
            .clip(CircleShape)
            .background(StarveilColors.segBg)
            .padding(StarveilSpacing.xs),
    ) {
        // No width or offset animation: both are layout properties, so every
        // frame of the travel re-measures the row and re-lays-out every label
        // in it. The fill is the selection, and a selection may land instantly.
        val pillWidth = maxWidth * (weights.getOrElse(index) { 1f } / total)
        val pillStart = maxWidth * (weights.take(index).sum() / total)
        var rowHeightPx by remember { mutableStateOf(0) }
        val density = LocalDensity.current
        Box(
            modifier = Modifier
                // B3: offset is direction-aware (placeRelative), so pillStart is
                // always the distance from the layout start; RTL mirrors it once.
                .offset(x = pillStart)
                .testTag("segmented-pill")
                .width(pillWidth)
                .height(with(density) { rowHeightPx.toDp() })
                .then(pillShadow)
                .clip(CircleShape)
                .background(pillColor)
                .border(StarveilSpacing.hairline, StarveilColors.line, CircleShape),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup()
                .onSizeChanged { rowHeightPx = it.height },
        ) {
            options.forEachIndexed { i, label ->
                val selected = i == index
                val tint by animateColorAsState(
                    targetValue = if (selected) StarveilColors.ink else StarveilColors.ink2,
                    animationSpec = Motion.standard(Motion.colorSync, motionScale),
                    label = "segment-tint",
                )
                Box(
                    modifier = Modifier
                        .weight(weights[i])
                        .heightIn(min = StarveilSpacing.chipHeight)
                        .testTag("segmented-option-$i")
                        .clip(CircleShape)
                        .focusRing(StarveilSpacing.chipHeight / 2, StarveilColors.accent)
                        .clickable(role = Role.Tab) { onSelect(i) }
                        .semantics { this.selected = selected },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        // No weight change on selection: a bolder label is a
                        // wider label, and the row would re-measure on every
                        // tap. The pill and the ink carry the selection.
                        style = StarveilType.rowSub,
                        color = tint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
