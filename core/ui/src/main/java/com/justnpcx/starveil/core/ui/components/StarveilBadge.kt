package com.justnpcx.starveil.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType

/**
 * A small outlined label: "auto-select", "in use".
 *
 * Outline only, in the accent, with the accent's text grade for the word: this
 * is one of the three places a screen may spend the accent, and it is a line
 * plus a word rather than a filled pill. A filled badge would be a fourth kind
 * of block on a page that has none.
 */
@Composable
fun StarveilBadge(
    text: String,
    modifier: Modifier = Modifier,
    content: (@Composable () -> Unit)? = null,
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = StarveilColors.card,
        border = BorderStroke(StarveilSpacing.hairline, StarveilColors.selInk),
    ) {
        if (content != null) {
            content()
        } else {
            Text(
                text = text,
                style = StarveilType.tech,
                color = StarveilColors.selInk,
                modifier = Modifier.padding(
                    horizontal = StarveilSpacing.md,
                    vertical = StarveilSpacing.xs,
                ),
            )
        }
    }
}

/**
 * The one "this is the current one" mark: a filled accent disc with a check.
 *
 * Home's node row and a selected node card use the same symbol at 17–18dp, so
 * "current" is a mark rather than a word in two places that mean the same
 * thing.
 */
@Composable
fun StarveilSelectedBadge(
    modifier: Modifier = Modifier,
    size: Dp = StarveilSpacing.checkBadgeSize,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(StarveilColors.accentSolid),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = StarveilIcons.Check,
            contentDescription = null,
            tint = StarveilColors.onAccent,
            modifier = Modifier.size(size * 0.62f),
        )
    }
}
