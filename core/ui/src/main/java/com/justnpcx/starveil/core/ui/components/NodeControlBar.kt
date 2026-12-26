package com.justnpcx.starveil.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.justnpcx.starveil.core.model.NodeSelectionMode
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.util.focusRing

/**
 * B (z45②): the nodes page's one control bar.
 *
 * Two containers, not one: the group filter and the selection mode are
 * independent dimensions that can be in force at the same time, so each gets
 * its own capsule separated by whitespace. The mode itself is one mutually
 * exclusive choice, so its two options are joined in one capsule. No divider
 * is drawn anywhere; the two-container shape is what says "two things".
 *
 * Elastic layout: the left capsule hugs its name + count, the right segmented
 * capsule hugs its two equal labels, left edge on the 16dp margin, right edge
 * on the 16dp margin, with at least 12dp of whitespace between. At 1.3 and
 * above the row scrolls horizontally and the selected mode is scrolled into
 * view; the font size never shrinks.
 *
 * Width ledger at 360dp/en (the widest labels, Inter inside the theme):
 * "Auto fastest" is 80.0dp at 14sp Medium, so each segment is
 * 80.0 + 2x6 = 92.0dp and the pair is 184.0dp; that leaves
 * 328 - 184.0 - 12 = 132.0dp for the capsule. Four characters plus the
 * ellipsis ("Subs…") measure 45.3dp and the 11sp technical count ("· 3 nodes",
 * letter spacing 0.4sp, the same token the old group header used) measures
 * 52.0dp; with 2dp gaps, the 12dp arrow and 6dp insets the capsule needs
 * 6 + 45.3 + 2 + 52.0 + 2 + 12 + 6 = 125.3dp and fits with 6.7dp to spare.
 * Twelve-dp insets would add 24dp to the row and leave the name under four
 * characters, so the inset is 6dp; the 14sp labels never shrink.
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
) {
    val density = LocalDensity.current
    val scrollMode = density.fontScale >= 1.3f
    val scrollState = rememberScrollState()
    val controlStyle = StarveilType.rowSub.copy(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium,
    )
    val measurer = rememberTextMeasurer()
    val maxLabelPx = remember(measurer, manualLabel, autoLabel, density) {
        maxOf(
            measurer.measure(manualLabel, controlStyle, maxLines = 1, softWrap = false).size.width,
            measurer.measure(autoLabel, controlStyle, maxLines = 1, softWrap = false).size.width,
        )
    }
    // Each segment is the widest label plus the 12dp inset on both sides, so
    // the two segments are equal to the pixel and neither label is truncated.
    val segmentWidth = with(density) { maxLabelPx.toDp() } + StarveilSpacing.controlInset * 2
    // Reserve room for four name characters plus the ellipsis so a long
    // group name is truncated only after four readable characters and the
    // unit count is never the thing that gets clipped.
    val minNameWidth = remember(measurer, groupName, controlStyle, density) {
        val prefix = if (groupName.length > 4) groupName.take(4) + "\u2026" else groupName
        with(density) {
            measurer.measure(prefix, controlStyle, maxLines = 1, softWrap = false).size.width.toDp()
        }
    }

    LaunchedEffect(scrollMode, mode, scrollState.maxValue) {
        if (scrollMode) {
            scrollState.scrollTo(if (mode == NodeSelectionMode.AUTO) scrollState.maxValue else 0)
        }
    }

    val capsule: @Composable (Modifier) -> Unit = { capsuleModifier ->
        GroupCapsule(
            name = groupName,
            countText = groupCountText,
            a11y = groupA11y,
            onClick = onGroupClick,
            style = controlStyle,
            minNameWidth = minNameWidth,
            modifier = capsuleModifier,
        )
    }
    val segmented: @Composable () -> Unit = {
        ModeSegments(
            mode = mode,
            onModeChange = onModeChange,
            manualLabel = manualLabel,
            autoLabel = autoLabel,
            segmentWidth = segmentWidth,
            style = controlStyle,
        )
    }

    if (scrollMode) {
        Box(modifier = modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(scrollState)
                    .testTag("control-scroll"),
                horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                capsule(Modifier)
                segmented()
            }
        }
    } else {
        Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            capsule(Modifier.weight(1f, fill = false))
            // SpaceBetween plus this fixed spacer: the two containers stay on
            // the 16dp margins and the whitespace between them is at least
            // 12dp, growing elastically on a wider screen.
            Spacer(modifier = Modifier.width(StarveilSpacing.md))
            segmented()
        }
    }
}

@Composable
private fun GroupCapsule(
    name: String,
    countText: String,
    a11y: String,
    onClick: () -> Unit,
    style: androidx.compose.ui.text.TextStyle,
    minNameWidth: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    var visualHeight by remember { mutableStateOf(StarveilSpacing.chipHeight) }
    Box(
        modifier = modifier
            .heightIn(min = StarveilSpacing.touchTarget)
            .focusRing(StarveilSpacing.focusRingRadiusPill, StarveilColors.accent)
            .visualRippleClip(visualHeight = visualHeight)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = a11y }
            .testTag("control-group"),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = StarveilSpacing.chipHeight)
                .onSizeChanged { visualHeight = with(density) { it.height.toDp() } }
                .clip(CircleShape)
                .background(StarveilColors.segBg)
                .testTag("control-group-capsule")
                .padding(horizontal = StarveilSpacing.controlInset),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.xxs),
        ) {
            Text(
                text = name,
                style = style,
                color = StarveilColors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .widthIn(min = minNameWidth)
                    .testTag("control-group-name"),
            )
            Text(
                text = "· $countText",
                style = StarveilType.tech.copy(letterSpacing = 0.4.sp),
                color = StarveilColors.ink,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
                modifier = Modifier.testTag("control-group-count"),
            )
            Icon(
                imageVector = StarveilIcons.ChevronDown,
                contentDescription = null,
                tint = StarveilColors.ink,
                modifier = Modifier
                    .size(StarveilSpacing.controlArrowSize)
                    .testTag("control-group-arrow"),
            )
        }
    }
}

@Composable
private fun ModeSegments(
    mode: NodeSelectionMode,
    onModeChange: (NodeSelectionMode) -> Unit,
    manualLabel: String,
    autoLabel: String,
    segmentWidth: androidx.compose.ui.unit.Dp,
    style: androidx.compose.ui.text.TextStyle,
) {
    val density = LocalDensity.current
    var visualHeight by remember { mutableStateOf(StarveilSpacing.chipHeight) }
    val manualShape = RoundedCornerShape(
        topStartPercent = 50,
        bottomStartPercent = 50,
        topEndPercent = 0,
        bottomEndPercent = 0,
    )
    val autoShape = RoundedCornerShape(
        topStartPercent = 0,
        bottomStartPercent = 0,
        topEndPercent = 50,
        bottomEndPercent = 50,
    )
    Box(
        modifier = Modifier.testTag("control-mode"),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(segmentWidth * 2)
                .heightIn(min = StarveilSpacing.chipHeight)
                .clip(CircleShape)
                .background(StarveilColors.segBg)
                .testTag("control-mode-capsule"),
        )
        Row(
            modifier = Modifier.selectableGroup(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Segment(
                label = manualLabel,
                selected = mode == NodeSelectionMode.MANUAL,
                shape = manualShape,
                width = segmentWidth,
                style = style,
                visualHeight = visualHeight,
                onVisualHeight = { visualHeight = with(density) { it.toDp() } },
                tag = "control-mode-manual",
                onClick = { onModeChange(NodeSelectionMode.MANUAL) },
            )
            Segment(
                label = autoLabel,
                selected = mode == NodeSelectionMode.AUTO,
                shape = autoShape,
                width = segmentWidth,
                style = style,
                visualHeight = visualHeight,
                onVisualHeight = { visualHeight = with(density) { it.toDp() } },
                tag = "control-mode-auto",
                onClick = { onModeChange(NodeSelectionMode.AUTO) },
            )
        }
    }
}

@Composable
private fun Segment(
    label: String,
    selected: Boolean,
    shape: RoundedCornerShape,
    width: androidx.compose.ui.unit.Dp,
    style: androidx.compose.ui.text.TextStyle,
    visualHeight: androidx.compose.ui.unit.Dp,
    onVisualHeight: (Int) -> Unit,
    tag: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .width(width)
            .heightIn(min = StarveilSpacing.touchTarget)
            .focusRing(StarveilSpacing.focusRingRadiusPill, StarveilColors.accent)
            .visualRippleClip(visualHeight = visualHeight)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(width)
                .heightIn(min = StarveilSpacing.chipHeight)
                .onSizeChanged { onVisualHeight(it.height) }
                .clip(shape)
                .background(if (selected) StarveilColors.accentStrong else androidx.compose.ui.graphics.Color.Transparent)
                .testTag("$tag-visual")
                .padding(horizontal = StarveilSpacing.controlInset),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = style,
                color = if (selected) StarveilColors.onAccent else StarveilColors.ink2,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
                modifier = Modifier.testTag("$tag-label"),
            )
        }
    }
}
