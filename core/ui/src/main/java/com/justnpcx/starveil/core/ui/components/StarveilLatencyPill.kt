package com.justnpcx.starveil.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType

/** Every latency reading in the app has the same width, so columns never move. */
private val PILL_WIDTH = 64.dp
private val PILL_HEIGHT = 20.dp

/**
 * The one latency reading pill.
 *
 * Fixed 64dp wide and 24dp tall: a dash for "not tested" occupies exactly the
 * same box as "317 ms", so a reading arriving never nudges the row beside it.
 * A selected list row fills it with the accent; an ordinary reading is a tinted
 * capsule; a list row that is not selected outlines it instead of filling it.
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
) {
    val background = when {
        selected -> StarveilColors.accent
        outline -> Color.Transparent
        tinted -> tone.copy(alpha = 0.12f)
        else -> Color.Transparent
    }
    val border = when {
        selected -> Color.Transparent
        outline -> StarveilColors.chipB
        else -> Color.Transparent
    }
    Box(
        modifier = modifier
            .width(PILL_WIDTH)
            .height(PILL_HEIGHT)
            .clip(CircleShape)
            .background(background)
            .border(width = if (border == Color.Transparent) 0.dp else 1.dp, color = border, shape = CircleShape)
            .padding(horizontal = 9.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = StarveilType.label.copy(
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.sp,
                fontFeatureSettings = "tnum",
            ),
            color = if (selected) StarveilColors.onAccent else tone,
            maxLines = 1,
            softWrap = false,
            textAlign = TextAlign.Center,
        )
    }
}
