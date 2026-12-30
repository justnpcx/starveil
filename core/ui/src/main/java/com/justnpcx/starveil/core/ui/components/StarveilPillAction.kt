package com.justnpcx.starveil.core.ui.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.util.focusRing

/**
 * A5/P1-1: a standalone action in a pill container — segBg fill, ink label,
 * 36dp capsule (pillActionHeight), 48dp touch target, 14dp side padding,
 * 64dp minimum width. Long
 * labels stay on one line and ellipsize; disabled keeps the segBg container
 * and drops the label to the disabled token.
 */
@Composable
fun StarveilPillAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val density = LocalDensity.current
    var visualHeight by remember { mutableStateOf(StarveilSpacing.pillActionHeight) }
    Box(
        modifier = modifier
            .heightIn(min = StarveilSpacing.touchTarget)
            // P1-3: focus ring wraps the clip so the ring is not clipped;
            // C2/P1-3: the ripple clips to the measured visual pill
            // (pillActionHeight at 1.0, grown at large font scales).
            .focusRing(focused, StarveilSpacing.pillActionHeight / 2, StarveilColors.accent)
            .visualRippleClip(visualHeight = visualHeight)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .heightIn(min = StarveilSpacing.pillActionHeight)
                .onSizeChanged { visualHeight = with(density) { it.height.toDp() } }
                .widthIn(min = StarveilSpacing.pillWidth)
                .clip(CircleShape)
                .background(StarveilColors.segBg)
                // C (z45③): the tag sits on the visual capsule (before the
                // label padding), so its bounds are the drawn pill, not the
                // text content box.
                .testTag("pill-capsule")
                .padding(horizontal = StarveilSpacing.pillActionInset),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                style = StarveilType.rowSub,
                color = if (enabled) StarveilColors.ink else StarveilColors.disabled,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
