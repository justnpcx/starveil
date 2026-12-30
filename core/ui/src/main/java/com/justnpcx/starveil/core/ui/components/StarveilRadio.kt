package com.justnpcx.starveil.core.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.justnpcx.starveil.core.ui.theme.Motion
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.util.focusRing
import com.justnpcx.starveil.core.ui.util.effectiveMotionScale

/**
 * The app's one radio mark: a 20dp ring with a 1.5dp stroke and a 10dp accent
 * dot when selected. No Material [androidx.compose.material3.RadioButton] is
 * used anywhere in the app, so the glyph cannot drift with a library bump.
 */
@Composable
fun StarveilRadio(
    selected: Boolean,
    modifier: Modifier = Modifier,
) {
    val motionScale = effectiveMotionScale()
    val dotScale by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = Motion.standard(Motion.micro, motionScale),
        label = "radio-dot",
    )
    Box(
        modifier = modifier.size(StarveilSpacing.radioSize),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(StarveilSpacing.radioSize)
                .clip(CircleShape)
                .border(
                    StarveilSpacing.radioStroke,
                    if (selected) StarveilColors.accent else StarveilColors.ink2,
                    CircleShape,
                ),
        )
        if (selected) {
            Box(
                modifier = Modifier
                    .size(StarveilSpacing.radioDot)
                    .graphicsLayer {
                        scaleX = dotScale
                        scaleY = dotScale
                    }
                    .clip(CircleShape)
                    .background(StarveilColors.accent),
            )
        }
    }
}

/**
 * One selectable radio row: mark, label, and an optional description. The row
 * is at least 56dp tall and grows with its description (D10), so a scaled font
 * never clips the second line.
 */
@Composable
fun StarveilRadioRow(
    label: String,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    labelStyle: TextStyle = StarveilType.rowTitle,
    inset: Dp = StarveilSpacing.cardInset,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = StarveilSpacing.secondaryRowHeight)
            .focusRing(StarveilSpacing.focusRingRadiusCard, StarveilColors.accent)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(horizontal = inset, vertical = StarveilSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StarveilRadio(selected = selected)
        Spacer(modifier = Modifier.width(StarveilSpacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = labelStyle, color = StarveilColors.ink)
            if (description != null) {
                Spacer(modifier = Modifier.height(StarveilSpacing.dataMainSubGap))
                Text(
                    text = description,
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                )
            }
        }
    }
}
