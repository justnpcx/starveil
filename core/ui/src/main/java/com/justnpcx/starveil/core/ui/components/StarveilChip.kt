package com.justnpcx.starveil.core.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.justnpcx.starveil.core.ui.theme.Motion
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.util.effectiveMotionScale
import com.justnpcx.starveil.core.ui.util.focusRing

/** The "in use" marker on a chip. */
private val IN_USE_DOT = StarveilSpacing.statusDot

/** The platform's minimum touch target. */
private val MIN_TOUCH_TARGET = StarveilSpacing.touchTarget

/** The capsule's visual height, the same on every page. */
private val CHIP_HEIGHT = StarveilSpacing.chipHeight

/**
 * What a chip is sitting on.
 *
 * The page is translucent material with a white highlight edge; a dialog is an
 * opaque surface with no highlight to speak of. A chip drawn for the page
 * looks washed out in a dialog, which is why Material's own chip defaults —
 * a lavender container and an outline — used to leak through there.
 */
enum class ChipSurface { Page, Dialog }

/**
 * A filter chip: a capsule, solid accentStrong with white label when selected,
 * card with chipB edge and ink2 label when not. Selection is the strongest
 * container on the row — never a bare label.
 *
 * [stateDescription] is passed in because the meaning of "selected" belongs to
 * the screen: a filtered group and a group the tunnel runs through look alike
 * and are not the same thing.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StarveilChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    inUse: Boolean = false,
    stateDescription: String? = null,
    enabled: Boolean = true,
    surface: ChipSurface = ChipSurface.Page,
    /** Fill the offered width (three equal chips on one row). */
    fillWidth: Boolean = false,
    /** Optional trailing glyph (e.g. a dropdown chevron); never announced. */
    trailingChevron: Boolean = false,
) {
    // Named apart from the semantics property it feeds: inside the `semantics`
    // block an unqualified name would resolve to the receiver's, not the
    // parameter's.
    val isSelected = selected
    val description = stateDescription

    val density = LocalDensity.current
    var capsuleHeight by remember { mutableStateOf(CHIP_HEIGHT) }
    val motionScale = effectiveMotionScale()
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val fillTarget: Color = when {
        !enabled -> StarveilColors.card
        selected -> StarveilColors.accentStrong
        else -> StarveilColors.card
    }
    val edgeTarget: Color = when {
        !enabled -> StarveilColors.line
        selected -> StarveilColors.accentStrong
        else -> StarveilColors.chipB
    }
    val contentTarget: Color = when {
        !enabled -> StarveilColors.disabled
        selected -> StarveilColors.onAccent
        else -> StarveilColors.ink2
    }
    val fill by animateColorAsState(
        targetValue = fillTarget,
        animationSpec = Motion.standard(Motion.micro, motionScale),
        label = "chip-fill",
    )
    val edge by animateColorAsState(
        targetValue = edgeTarget,
        animationSpec = Motion.standard(Motion.micro, motionScale),
        label = "chip-edge",
    )
    val content by animateColorAsState(
        targetValue = contentTarget,
        animationSpec = Motion.standard(Motion.micro, motionScale),
        label = "chip-content",
    )

    // The touch target and the chip are two sizes on purpose: the capsule is
    // 40dp (C2), and the target is the 48dp a finger needs. The outer box owns
    // the 48dp target; the clipped clickable node is the visual capsule, so
    // the press ripple is clipped to the capsule bounds (not the 48dp target).
    // Order: focusRing → clip → combinedClickable; minimumInteractiveComponentSize
    // wraps it so the 48dp target is kept without growing the visual capsule.
    Box(
        modifier = modifier
            .heightIn(min = MIN_TOUCH_TARGET)
            .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
            .focusRing(focused, StarveilSpacing.chipHeight / 2, StarveilColors.accent)
            // P1-3: clip to the measured visual capsule height, not the
            // 48dp target (grows with large font scales).
            .visualRippleClip(visualHeight = capsuleHeight)
            .combinedClickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled,
                onClick = onClick,
                onLongClick = onLongClick,
                role = Role.Button,
            )
            .semantics {
                this.selected = isSelected
                if (description != null) this.stateDescription = description
            },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .heightIn(min = CHIP_HEIGHT)
                .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
                .onSizeChanged { capsuleHeight = with(density) { it.height.toDp() } }
                .testTag("chip-capsule"),
            shape = StarveilShapes.chip,
            color = fill,
            border = BorderStroke(StarveilSpacing.hairline, edge),
        ) {
            Box(
                modifier = Modifier
                    .padding(
                        // B1: the trailing line chevron's 18dp container takes
                        // 6dp more than the old 12dp glyph; the equal-width
                        // filter chips give that room from the horizontal pad
                        // so labels stay whole at 1.3 without shrinking.
                        horizontal = if (fillWidth) StarveilSpacing.xs else StarveilSpacing.lg,
                    )
                    .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier),
                contentAlignment = Alignment.Center,
            ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (fillWidth) Arrangement.Center else Arrangement.Start,
                modifier = if (fillWidth) Modifier.fillMaxWidth() else Modifier,
            ) {
                if (inUse) {
                    // A dot rather than another chip colour: "selected" here
                    // means "the list is filtered to this group", which is a
                    // different thing from "the tunnel goes through it".
                    Box(
                        modifier = Modifier
                            .size(IN_USE_DOT)
                            .clip(CircleShape)
                            .background(if (isSelected) StarveilColors.onAccent else StarveilColors.ok),
                    )
                    Spacer(modifier = Modifier.width(StarveilSpacing.xs))
                }
                Text(
                    text = label,
                    style = StarveilType.rowSub,
                    color = content,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = if (fillWidth) TextAlign.Center else TextAlign.Start,
                    autoSize = TextAutoSize.StepBased(
                        minFontSize = StarveilType.caption.fontSize,
                        maxFontSize = StarveilType.rowSub.fontSize,
                    ),
                    modifier = (if (fillWidth) Modifier.weight(1f) else Modifier)
                        .alignByBaseline(),
                )
                if (trailingChevron) {
                    Spacer(modifier = Modifier.width(StarveilSpacing.xs))
                    InlineChevron(
                        size = StarveilSpacing.chevronInline,
                        direction = ChevronDirection.Down,
                        tint = content,
                        textSize = StarveilType.rowSub.fontSize,
                        modifier = Modifier.alignByBaseline(),
                    )
                }
            }
            }
        }
    }
}
