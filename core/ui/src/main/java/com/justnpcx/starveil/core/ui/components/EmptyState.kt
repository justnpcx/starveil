package com.justnpcx.starveil.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType

/**
 * The one empty state.
 *
 * Every list screen needs the same thing — say what is missing, then what to do
 * about it — and three screens had each written their own copy of it. Same
 * shape three times, so a fix to one silently missed the other two (K3).
 *
 * [body] is not optional: "No nodes yet" on its own tells the user nothing
 * about what to do next, which is the entire job of an empty state (C5).
 *
 * `fillMaxWidth` rather than `fillMaxSize`, so it is correct both as a screen's
 * whole content and as an item inside a `LazyColumn` — the two places this is
 * used. A caller that wants it to fill the screen can pass the modifier.
 */
@Composable
fun EmptyState(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    /** Centred copy, for a block that fills a page or a card. */
    centered: Boolean = false,
    /** One example line, in the mono face, above the action. */
    example: String? = null,
    /** Draw the block on a card of its own. */
    card: Boolean = false,
    /** A thin neutral icon above the title (S1: same geometry, never taller). */
    icon: ImageVector? = null,
    /** A mark above the title: a star, an icon. */
    leading: (@Composable () -> Unit)? = null,
    /** The way out: a button, or two. */
    action: (@Composable () -> Unit)? = null,
) {
    val content: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // One placeholder height everywhere: switching between lists
                // must not make the empty block jump.
                .heightIn(min = StarveilSpacing.emptyStateHeight)
                .padding(StarveilSpacing.cardInset),
            horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
            verticalArrangement = if (centered) {
                Arrangement.spacedBy(StarveilSpacing.sm, Alignment.CenterVertically)
            } else {
                Arrangement.spacedBy(StarveilSpacing.sm)
            },
        ) {
            if (leading != null) {
                leading()
            }
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = StarveilColors.ink2,
                    modifier = Modifier.size(StarveilSpacing.stateIconSize),
                )
            }
            Text(
                text = title,
                style = StarveilType.rowTitle,
                color = StarveilColors.ink,
                textAlign = if (centered) TextAlign.Center else TextAlign.Start,
            )
            Text(
                text = body,
                style = StarveilType.rowSub,
                color = StarveilColors.ink2,
                textAlign = if (centered) TextAlign.Center else TextAlign.Start,
            )
            if (example != null) {
                Text(
                    text = example,
                    style = StarveilType.tech,
                    color = StarveilColors.selInk,
                    textAlign = if (centered) TextAlign.Center else TextAlign.Start,
                )
            }
            action?.invoke()
        }
    }
    if (card) {
        StarveilCard(modifier = modifier.fillMaxWidth(), content = { content() })
    } else {
        androidx.compose.foundation.layout.Box(modifier = modifier.fillMaxWidth()) {
            content()
        }
    }
}
