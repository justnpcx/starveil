package com.justnpcx.starveil.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType

/**
 * The one Auto row: a bolt, the state, and the node it picked.
 *
 * The dashboard's picker and the nodes page ask the same question and answer it
 * with the same three facts; only the container around the row differs (a
 * tinted call-to-action in the sheet, a card in the grid). Sharing the row is
 * what keeps the wording and the rhythm from drifting apart.
 *
 * The caller localizes [title] and [subtitle] and decides the container; this
 * component owns the icon, the two lines and the selected mark.
 */
@Composable
fun StarveilAutoRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    /** Kept at 36dp on both callers: the one icon size on every Auto row. */
    iconSize: Dp = StarveilSpacing.autoRowIconSize,
    badgeSize: Dp = StarveilSpacing.autoRowBadgeSize,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Z13 §3.3: the Auto row's bolt is neutral, not a coloured accent.
        Box(
            modifier = Modifier
                .size(iconSize)
                .clip(CircleShape)
                .background(if (selected) Color.Transparent else StarveilColors.sunken),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = StarveilIcons.Bolt,
                contentDescription = null,
                tint = StarveilColors.ink2,
                modifier = Modifier.size(iconSize / 2),
            )
        }
        Spacer(modifier = Modifier.width(StarveilSpacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = StarveilType.rowTitle,
                color = StarveilColors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = StarveilType.footnote,
                color = StarveilColors.ink2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
