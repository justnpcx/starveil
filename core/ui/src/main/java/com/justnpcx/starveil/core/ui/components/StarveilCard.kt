package com.justnpcx.starveil.core.ui.components

import android.content.res.Configuration

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilMotion
import com.justnpcx.starveil.core.ui.util.LocalAnimationsEnabled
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
 * a [StarveilInnerCard] or a tinted block, not a second card.
 */
/** The three faces a card may wear. A tinted card is still a card, not a new colour. */
enum class CardTone { BASE, SELECTED, HIGHLIGHT, ACCENT }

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
    /** Which of the three named faces this card wears. */
    tone: CardTone = CardTone.BASE,
    /** The tighter 20dp corner: a card that sits inside a page block. */
    block: Boolean = false,
    /** The home page's 24dp bento corner. */
    tile: Boolean = false,
    /** The hairline. A selected card passes its accent here. */
    border: Color = StarveilColors.glassBorder,
    /** The hairline's weight; a selected card may sit a little heavier. */
    borderWidth: Dp = 1.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val face = when (tone) {
        CardTone.BASE -> StarveilColors.card
        CardTone.SELECTED -> StarveilColors.selBg.copy(alpha = 0.55f)
        CardTone.HIGHLIGHT -> StarveilColors.selBg
        CardTone.ACCENT -> StarveilColors.accentSoft
    }
    val shape = when {
        tile -> StarveilShapes.tile
        block -> StarveilShapes.block
        else -> StarveilShapes.card
    }
    // The day gets a contact shadow and a wide, weak one; the night gets one
    // deeper shadow, because a #1D1C1A card on #121211 is already separated by
    // value and a second shadow would only muddy the corner.
    val day = !StarveilColors.isDark
    // A press is a movement, not a shape: the card gives 2% and comes back on a
    // spring. Only on a touch screen — a Fire TV has no finger to press with,
    // and a D-pad focus moving the card under the cursor is the same defect the
    // navigation bar spent two rounds removing.
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val touch = LocalConfiguration.current.touchscreen == Configuration.TOUCHSCREEN_FINGER
    val animations = LocalAnimationsEnabled.current
    // One pressed scale in the whole app: 0.97. A card that gives 2% and a hero
    // that gives 3% are two different languages for the same gesture.
    val scale by animateFloatAsState(
        targetValue = if (animations && onClick != null && pressed && touch) {
            StarveilMotion.PRESSED_SCALE
        } else {
            1f
        },
        animationSpec = if (animations) StarveilMotion.springSnappy else tween(0),
        label = "card-press",
    )
    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = if (day) 2.dp else 6.dp,
                shape = shape,
                ambientColor = StarveilColors.shadowTint.copy(alpha = if (day) 0.06f else 0.10f),
                spotColor = StarveilColors.shadowTint.copy(alpha = if (day) 0.06f else 0.10f),
            )
            .then(
                if (day) {
                    Modifier.shadow(
                        elevation = 10.dp,
                        shape = shape,
                        ambientColor = StarveilColors.shadowTint.copy(alpha = 0.05f),
                        spotColor = StarveilColors.shadowTint.copy(alpha = 0.05f),
                    )
                } else {
                    Modifier
                },
            )
            .clip(shape)
            .background(face)
            // A one-pixel highlight along the top edge is what makes the face
            // read as a lit surface rather than a flat fill, and it costs one
            // line instead of a gradient.
            .drawWithContent {
                drawContent()
                if (!day) {
                    val inset = 18.dp.toPx()
                    drawLine(
                        color = Color.White.copy(alpha = 0.055f),
                        start = Offset(inset, 0.5.dp.toPx()),
                        end = Offset(size.width - inset, 0.5.dp.toPx()),
                        strokeWidth = 1.dp.toPx(),
                    )
                }
            }
            .border(borderWidth, border, shape)
            .then(
                if (onClick == null) {
                    Modifier
                } else {
                    Modifier.clickable(
                        interactionSource = interaction,
                        indication = LocalIndication.current,
                        role = Role.Button,
                        onClick = onClick,
                    )
                },
            ),
        content = content,
    )
}

/**
 * A block inside a card: a tinted well with no edge and no shadow.
 *
 * Use it for a gauge, a stat, a chart or a settings group that belongs to the
 * card above it. It is not a card: it has no hairline, so the eye reads one
 * surface with a recess rather than two stacked surfaces.
 */
@Composable
fun StarveilInnerCard(
    modifier: Modifier = Modifier,
    face: Color = StarveilColors.sunken,
    shape: Shape = StarveilShapes.block,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(face),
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
    startInset: Dp = StarveilSpacing.lg,
    endInset: Dp = 0.dp,
) {
    val line = StarveilColors.divider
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
            .padding(horizontal = StarveilSpacing.lg, vertical = StarveilSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}
