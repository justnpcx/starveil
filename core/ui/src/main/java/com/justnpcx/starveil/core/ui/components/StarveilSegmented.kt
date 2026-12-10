package com.justnpcx.starveil.core.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilMotion
import com.justnpcx.starveil.core.ui.theme.StarveilType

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
    val total = weights.sum().coerceAtLeast(1f)
    val index = selectedIndex.coerceIn(0, options.lastIndex.coerceAtLeast(0))

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(CircleShape)
            .background(StarveilColors.segBg)
            .padding(4.dp),
    ) {
        val pillWidth by animateDpAsState(
            targetValue = maxWidth * (weights.getOrElse(index) { 1f } / total),
            animationSpec = StarveilMotion.springSoftDp,
            label = "segment-width",
        )
        val pillX by animateDpAsState(
            targetValue = maxWidth * (weights.take(index).sum() / total),
            animationSpec = StarveilMotion.springSoftDp,
            label = "segment-x",
        )
        Box(
            modifier = Modifier
                .offset(x = pillX)
                .width(pillWidth)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            StarveilColors.accent,
                            StarveilColors.accent.copy(alpha = 0.92f),
                        ),
                    ),
                ),
        )
        Row(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
            options.forEachIndexed { i, label ->
                val selected = i == index
                val tint by animateColorAsState(
                    targetValue = if (selected) StarveilColors.onAccent else StarveilColors.ink2,
                    animationSpec = StarveilMotion.stateTransition(),
                    label = "segment-tint",
                )
                Box(
                    modifier = Modifier
                        .weight(weights[i])
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .clickable(role = Role.Tab) { onSelect(i) }
                        .semantics { this.selected = selected },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = StarveilType.body.copy(
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        ),
                        color = tint,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
