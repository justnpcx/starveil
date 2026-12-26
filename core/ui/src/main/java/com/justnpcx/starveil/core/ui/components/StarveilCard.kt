package com.justnpcx.starveil.core.ui.components

import android.content.res.Configuration

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.Motion
import com.justnpcx.starveil.core.ui.util.effectiveMotionScale
import com.justnpcx.starveil.core.ui.util.focusRing
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing

/**
 * A card: the app's only grouping device.
 *
 * An opaque face — the palette's card colour, the same one every card on every
 * page uses — a hairline edge, a large corner and a soft two-layer shadow. The
 * corner is 28dp and the shadow is deliberately wide and weak: the card should
 * look like a slab of paper resting on the page, not a rectangle with a drop
 * shadow.
 *
 * Cards do not nest. A card inside a card is two edges for one grouping, and
 * the inner one always looks like a mistake. A smaller object inside a card is
 * a tinted block, not a second card.
 */
/** The three faces a card may wear. A tinted card is still a card, not a new colour. */
enum class CardTone { BASE, SELECTED, HIGHLIGHT, ACCENT }

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StarveilCard(
    modifier: Modifier = Modifier,
    /**
     * Makes the whole card one target. The click lives here rather than in the
     * caller's modifier because the card's corners are only in this chain: a
     * caller's `.clickable` runs before the clip, so its ripple fills the
     * bounding rectangle and the corners leak.
     */
    onClick: (() -> Unit)? = null,
    /** G1: long-press opens the row's menu; system timeout, one haptic tier. */
    onLongClick: (() -> Unit)? = null,
    /** Which of the three named faces this card wears. */
    tone: CardTone = CardTone.BASE,
    /** The tighter 20dp corner: a card that sits inside a page block. */
    block: Boolean = false,
    /** The home page's 24dp bento corner. */
    tile: Boolean = false,
    /** Explicit shape override (e.g. the SSH pages' 18dp card corner). */
    shape: Shape? = null,
    /** The hairline. A selected card passes its accent here. */
    border: Color = StarveilColors.line,
    /** The hairline's weight; a selected card may sit a little heavier. */
    borderWidth: Dp = 1.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val face = when (tone) {
        CardTone.BASE -> StarveilColors.card
        CardTone.SELECTED -> StarveilColors.selBg
        CardTone.HIGHLIGHT -> StarveilColors.selBg
        CardTone.ACCENT -> StarveilColors.accentSoft
    }
    val cardShape = shape ?: when {
        tile -> StarveilShapes.tile
        block -> StarveilShapes.block
        else -> StarveilShapes.card
    }
    val interaction = remember { MutableInteractionSource() }
    val haptic = LocalHapticFeedback.current
    val pressed by interaction.collectIsPressedAsState()
    val focused by interaction.collectIsFocusedAsState()
    val touch = LocalConfiguration.current.touchscreen == Configuration.TOUCHSCREEN_FINGER
    val motionScale = effectiveMotionScale()
    val animations = motionScale > 0f
    val scale by animateFloatAsState(
        targetValue = if (animations && onClick != null && pressed && touch) {
            Motion.scaleLongPressRow
        } else {
            1f
        },
        animationSpec = Motion.standard(Motion.micro, motionScale),
        label = "card-press",
    )
    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(cardShape)
            .background(face)
            .border(borderWidth, border, cardShape)
            .then(
                when {
                    onClick == null -> Modifier
                    onLongClick != null -> Modifier.combinedClickable(
                        interactionSource = interaction,
                        indication = LocalIndication.current,
                        role = Role.Button,
                        onClick = onClick,
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onLongClick()
                        },
                    )
                    else -> Modifier.clickable(
                        interactionSource = interaction,
                        indication = LocalIndication.current,
                        role = Role.Button,
                        onClick = onClick,
                    )
                },
            )
            .then(
                if (onClick != null) {
                    Modifier.focusRing(
                        focused = focused,
                        radius = when {
                            shape != null -> StarveilSpacing.sshCardCorner
                            block || tile -> 20.dp
                            else -> 28.dp
                        },
                        color = StarveilColors.accent,
                    )
                } else {
                    Modifier
                },
            ),
        content = content,
    )
}


/**
 * A hairline inside a card, inset to the text column.
 *
 * [startInset] is the text's own left edge, so the rule starts where the words
 * do rather than at the card's border — a full-bleed line inside a rounded card
 * reads as a table.
 */
@Composable
fun StarveilDivider(
    modifier: Modifier = Modifier,
    startInset: Dp = StarveilSpacing.cardInset,
    endInset: Dp = 0.dp,
) {
    val line = StarveilColors.line
    Box(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                val stroke = 1.dp.toPx()
                drawLine(
                    color = line,
                    start = Offset(startInset.toPx(), stroke / 2),
                    end = Offset(size.width - endInset.toPx(), stroke / 2),
                    strokeWidth = stroke,
                )
            },
    )
}

/**
 * A row inside a card: 16dp of side padding, 14dp above and below.
 *
 * 14 rather than 16 so a two-line row (a title and its description) comes out
 * at 72dp — the height a list row needs to breathe without turning into a gap.
 */
@Composable
fun StarveilRow(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = StarveilSpacing.cardInset, vertical = StarveilSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}
