package com.justnpcx.starveil.core.ui.components

import com.justnpcx.starveil.core.ui.theme.runtimeSp
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.unit.dp
import com.justnpcx.starveil.core.model.NodeSelectionMode
import com.justnpcx.starveil.core.ui.theme.Motion
import com.justnpcx.starveil.core.ui.theme.PressWashAlpha
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.theme.withWeight
import com.justnpcx.starveil.core.ui.util.focusRing

/**
 * z71 A1: the nodes page's control row, final form.
 *
 * No filled containers and no divider. On the left one plain-text button
 * carries the whole phrase "group · N nodes" + the line chevron; its hit area
 * is the fixed 184dp region (shrinking only on narrow screens), and a press
 * washes the phrase with 8% ink on a 12dp corner. On the right the manual /
 * auto choice is two plain-text radios in an 88dp pair, selected = ink1
 * SemiBold with a 14×2dp theme underline 6dp below the baseline, unselected =
 * ink2 Regular. The cluster is 184 + 16 + 88 = 288dp on the 16dp margin,
 * ending at x=304 — 40dp inside the content column (x=344).
 *
 * The row is always one line and exactly 44dp of hit height. A long group
 * name truncates with a tail ellipsis; the unit count and the chevron are
 * pinned after it and never truncate.
 */
@Composable
fun NodeControlBar(
    groupName: String,
    groupCountText: String,
    groupA11y: String,
    onGroupClick: () -> Unit,
    mode: NodeSelectionMode,
    onModeChange: (NodeSelectionMode) -> Unit,
    manualLabel: String,
    autoLabel: String,
    modifier: Modifier = Modifier,
    /** True while the auto latency sweep is running: the auto underline pulses. */
    autoTesting: Boolean = false,
    /** Long-pressing Auto explains what the mode does. */
    onAutoLongClick: (() -> Unit)? = null,
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val modeFontSize = remember(manualLabel, autoLabel, density) {
        val base = StarveilType.rowTitleStrong
        val w1 = measurer.measure(manualLabel, base, maxLines = 1, softWrap = false).size.width
        val w2 = measurer.measure(autoLabel, base, maxLines = 1, softWrap = false).size.width
        val totalDp = with(density) { (w1 + w2).toDp() }
        val maxTotal = StarveilSpacing.controlModeGroupWidth - StarveilSpacing.sm * 2
        val scale = if (totalDp > maxTotal) maxTotal.value / totalDp.value else 1f
        runtimeSp(base.fontSize.value * scale)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = StarveilSpacing.controlRowHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GroupSelector(
            name = groupName,
            countText = groupCountText,
            a11y = groupA11y,
            onClick = onGroupClick,
            modifier = Modifier
                .weight(1f, fill = false)
                .widthIn(max = StarveilSpacing.controlGroupWidth)
                .fillMaxWidth(),
        )
        Spacer(modifier = Modifier.width(StarveilSpacing.controlModeGap))
        Row(
            modifier = Modifier
                .width(StarveilSpacing.controlModeGroupWidth)
                .heightIn(min = StarveilSpacing.controlRowHeight)
                .testTag("control-mode"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ModeItem(
                label = manualLabel,
                selected = mode == NodeSelectionMode.MANUAL,
                testing = false,
                fontSize = modeFontSize,
                tag = "control-mode-manual",
                onClick = { onModeChange(NodeSelectionMode.MANUAL) },
            )
            ModeItem(
                label = autoLabel,
                selected = mode == NodeSelectionMode.AUTO,
                testing = autoTesting,
                fontSize = modeFontSize,
                tag = "control-mode-auto",
                onClick = { onModeChange(NodeSelectionMode.AUTO) },
                onLongClick = onAutoLongClick,
            )
        }
    }
}

@Composable
private fun GroupSelector(
    name: String,
    countText: String,
    a11y: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Box(
        modifier = modifier
            .heightIn(min = StarveilSpacing.controlRowHeight)
            .clip(StarveilShapes.field)
            .background(if (pressed) StarveilColors.ink.copy(alpha = PressWashAlpha) else Color.Transparent)
            .focusRing(StarveilSpacing.focusRingRadius, StarveilColors.accent)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = a11y }
            .testTag("control-group"),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            androidx.compose.material3.Text(
                text = name,
                style = StarveilType.rowTitleStrong,
                color = StarveilColors.ink,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .alignByBaseline()
                    .testTag("control-group-name"),
            )
            androidx.compose.material3.Text(
                text = " · $countText",
                style = StarveilType.rowTitle.withWeight(FontWeight.Normal),
                color = StarveilColors.ink2,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
                modifier = Modifier
                    .alignByBaseline()
                    .testTag("control-group-count"),
            )
            Spacer(modifier = Modifier.width(StarveilSpacing.controlChevronGap))
            InlineChevron(
                size = StarveilSpacing.chevronInline,
                direction = ChevronDirection.Down,
                tint = StarveilColors.ink2,
                modifier = Modifier
                    .alignByBaseline()
                    .testTag("control-group-arrow"),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ModeItem(
    label: String,
    selected: Boolean,
    testing: Boolean,
    fontSize: androidx.compose.ui.unit.TextUnit,
    tag: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val base = Modifier
        .width(StarveilSpacing.controlModeItemWidth)
        .heightIn(min = StarveilSpacing.controlRowHeight)
        .background(
            color = if (pressed) StarveilColors.ink.copy(alpha = PressWashAlpha) else Color.Transparent,
            shape = StarveilShapes.field,
        )
        .focusRing(StarveilSpacing.focusRingRadius, StarveilColors.accent)
    val interactive = if (onLongClick != null) {
        base.combinedClickable(
            interactionSource = interactionSource,
            indication = null,
            role = Role.RadioButton,
            onLongClick = onLongClick,
            onClick = onClick,
        )
    } else {
        base.clickable(
            interactionSource = interactionSource,
            indication = null,
            role = Role.RadioButton,
            onClick = onClick,
        )
    }
    Box(
        modifier = interactive
            .semantics { this.selected = selected }
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        ModeLabel(
            label = label,
            selected = selected,
            pulsing = testing && selected,
            fontSize = fontSize,
            tag = tag,
        )
    }
}

@Composable
private fun ModeLabel(
    label: String,
    selected: Boolean,
    pulsing: Boolean,
    fontSize: androidx.compose.ui.unit.TextUnit,
    tag: String,
) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val transition = rememberInfiniteTransition(label = "auto-underline-pulse")
    val pulse by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = Motion.linear(Motion.loop),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "auto-underline-alpha",
    )
    val underlineAlpha = if (pulsing) pulse else 1f
    val accent = StarveilColors.accent
    androidx.compose.material3.Text(
        text = label,
        style = (if (selected) StarveilType.rowTitleStrong else StarveilType.rowTitle.withWeight(FontWeight.Normal))
            .copy(fontSize = fontSize),
        color = if (selected) StarveilColors.ink else StarveilColors.ink2,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Visible,
        modifier = Modifier
            .wrapContentWidth(unbounded = true)
            .drawBehind {
                if (!selected) return@drawBehind
                val result = layout ?: return@drawBehind
                val baseline = result.getLineBaseline(0)
                val w = StarveilSpacing.controlUnderlineWidth.toPx()
                val h = StarveilSpacing.controlUnderlineHeight.toPx()
                val gap = StarveilSpacing.controlUnderlineGap.toPx()
                val radius = StarveilSpacing.controlUnderlineCorner.toPx()
                drawRoundRect(
                    color = accent.copy(alpha = underlineAlpha),
                    topLeft = Offset((size.width - w) / 2f, baseline + gap - h),
                    size = Size(w, h),
                    cornerRadius = CornerRadius(radius, radius),
                )
            }
            .testTag("$tag-label"),
        onTextLayout = { layout = it },
    )
}
