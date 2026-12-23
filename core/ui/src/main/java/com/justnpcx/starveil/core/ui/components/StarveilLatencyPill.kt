package com.justnpcx.starveil.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.theme.withWeight

private val PILL_HEIGHT = 20.dp

/**
 * The one latency reading pill.
 *
 * Fixed width (64dp on the home tile, 56dp in a node row) and 20dp tall: a
 * number, the measuring state and "retest" all occupy the same box, so a
 * reading arriving never nudges the row beside it. The bed and the ink always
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
    fontSize: TextUnit = 12.sp,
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
) {
    // A selected row is a solid capsule of the reading's own semantic tone,
    // never the theme accent. Its ink is the mode's high-contrast surface:
    // white in the light table (deep semantic tones clear 4.5:1) and the dark
    // card in the dark table (the pastel tones clear 4.5:1 against it).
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
    Box(
        modifier = modifier
            .width(width)
            .height(PILL_HEIGHT)
            .clip(CircleShape)
            .background(background)
            .border(width = if (border == Color.Transparent) 0.dp else 1.dp, color = border, shape = CircleShape)
            .then(
                if (onClick != null && !measuring) {
                    Modifier.clickable(role = Role.Button, onClick = onClick)
                } else {
                    Modifier
                },
            )
            .padding(
                horizontal = if (width < StarveilSpacing.pillWidth) 4.dp else 9.dp,
                vertical = 2.dp,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        ) {
            if (measuring) {
                CircularProgressIndicator(
                    modifier = Modifier.size(9.dp),
                    color = textColor,
                    strokeWidth = 1.5.dp,
                )
                Spacer(modifier = Modifier.width(2.dp))
            }
            Text(
                text = label,
                style = StarveilType.rowSub.withWeight(FontWeight(600)).copy(
                    fontSize = fontSize,
                    lineHeight = 16.sp,
                    letterSpacing = 0.sp,
                    fontFeatureSettings = "tnum",
                ),
                color = textColor,
                maxLines = 1,
                softWrap = false,
                textAlign = TextAlign.Center,
                autoSize = TextAutoSize.StepBased(
                    minFontSize = 7.sp,
                    maxFontSize = fontSize,
                ),
            )
        }
    }
}
