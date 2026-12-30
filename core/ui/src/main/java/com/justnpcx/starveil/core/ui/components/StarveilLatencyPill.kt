package com.justnpcx.starveil.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.theme.withWeight
import com.justnpcx.starveil.core.ui.util.focusRing

private val PILL_MIN_HEIGHT = StarveilSpacing.latencyPillMinHeight
private val PILL_MAX_HEIGHT = StarveilSpacing.latencyPillMaxHeight

/**
 * The one latency reading pill.
 *
 * Fixed width (64dp on the home tile, 56dp in a node row). E-A4: the height is
 * a floor of 20dp and may grow to 24dp at large font scales; the label floor is
 * 11sp and may ellipsize inside the 56dp node-row column (the full reading is
 * still in the accessibility label and detail). The bed and the ink always
 * carry the latency verdict — green, amber, red or neutral — in every theme
 * and in both selection states. A selected list row is the solid semantic
 * capsule; an ordinary reading is a tinted capsule; a list row that is not
 * selected outlines it instead of filling it.
 */
@Composable
fun StarveilLatencyPill(
    label: String,
    tone: Color,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    outline: Boolean = false,
    /** False for list rows: an unselected reading has no fill and no frame. */
    tinted: Boolean = true,
    /** The fixed column width: 64dp by default, 56dp inside a node row. */
    width: Dp = StarveilSpacing.pillWidth,
    /** Label size: 12sp on the home node card, 11.5sp inside a history card. */
    fontSize: TextUnit = StarveilType.footnote.fontSize,
    /** A spinner + label in place of the reading while a probe is running. */
    measuring: Boolean = false,
    /**
     * A timeout, failure or unmeasured reading: the one quiet bed (`segBg`)
     * with the error ink, on every surface.
     */
    failure: Boolean = false,
    /** Unmeasured/unknown: neutral ink on no bed, never the error colour. */
    unknown: Boolean = false,
    /** Tap to retest. Null while measuring or when the pill is read-only. */
    onClick: (() -> Unit)? = null,
    /**
     * E-A5: minimum height of the clickable touch box. The node row passes 48dp
     * so the pill's effective hit zone is the middle 28×48dp left between the
     * star and overflow targets; other surfaces keep the visual height.
     */
    hitHeight: Dp = PILL_MIN_HEIGHT,
) {
    // A selected row is a solid capsule of the reading's own semantic tone,
    // never the theme accent. Its ink is the mode's high-contrast surface:
    // white in the light table (deep semantic tones clear 4.5:1) and the dark
    // card (the pastel tones clear 4.5:1 against it).
    val selectedInk = if (StarveilColors.isDark) StarveilColors.card else StarveilColors.onAccent
    val background = when {
        selected -> tone
        unknown -> Color.Transparent
        failure -> StarveilColors.segBg
        outline -> Color.Transparent
        tinted -> tone.copy(alpha = 0.12f)
        else -> Color.Transparent
    }
    val border = when {
        selected -> Color.Transparent
        failure -> Color.Transparent
        unknown -> if (outline) StarveilColors.chipB else Color.Transparent
        outline -> StarveilColors.chipB
        else -> Color.Transparent
    }
    val textColor = when {
        selected -> selectedInk
        unknown -> StarveilColors.ink2
        else -> tone
    }
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    // Keep the line box near 16dp at every font scale: the glyph itself is
    // allowed to grow to the 24dp cap, but a scaled line height would clip it.
    val lineHeight = StarveilType.footnote.lineHeight / fontScale
    val tightVertical = fontScale > 1.5f
    val clickable = onClick != null && !measuring
    val density = LocalDensity.current
    var visualHeight by remember { mutableStateOf(PILL_MIN_HEIGHT) }
    Box(
        modifier = modifier
            .width(width)
            .heightIn(min = hitHeight)
            .then(
                if (clickable) {
                    Modifier
                        .focusRing(StarveilSpacing.focusRingRadius, StarveilColors.accent)
                        // C2: clip the ripple to the visual capsule, not the
                        // taller hit box (e.g. 48dp in a node row).
                        .visualRippleClip(visualHeight = visualHeight)
                        .clickable(role = Role.Button, onClick = onClick!!)
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(width)
                .heightIn(min = PILL_MIN_HEIGHT, max = PILL_MAX_HEIGHT)
                .onSizeChanged { visualHeight = with(density) { it.height.toDp() } }
                .clip(CircleShape)
                .background(background)
                .border(
                    width = if (border == Color.Transparent) StarveilSpacing.none else StarveilSpacing.hairline,
                    color = border,
                    shape = CircleShape,
                )
                .padding(
                    horizontal = if (width < StarveilSpacing.pillWidth) StarveilSpacing.latencyPillInsetCompact else StarveilSpacing.latencyPillInset,
                    vertical = if (tightVertical) StarveilSpacing.none else StarveilSpacing.xxs,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
            ) {
                if (measuring) {
                    StarveilSpinner(
                        modifier = Modifier.size(StarveilSpacing.latencySpinnerSize),
                        color = textColor,
                        strokeWidth = StarveilSpacing.strokeMid,
                    )
                    Spacer(modifier = Modifier.width(StarveilSpacing.xxs))
                }
                Text(
                    text = label,
                    style = StarveilType.rowSub.withWeight(FontWeight(600)).copy(
                        fontSize = fontSize,
                        lineHeight = lineHeight,
                        fontFeatureSettings = "tnum",
                    ),
                    color = textColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    autoSize = TextAutoSize.StepBased(
                        minFontSize = StarveilType.caption.fontSize,
                        maxFontSize = fontSize,
                    ),
                )
            }
        }
    }
}
