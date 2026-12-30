package com.justnpcx.starveil.core.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.util.focusRing

/**
 * A text link: a selInk word with a 48dp target.
 *
 * The app had a private copy of this in three features, each with its own
 * height and colour. The touch target is the whole point — a 12.5sp word is a
 * 9mm miss on a phone — so it is 48dp tall here and callers cannot shrink it.
 *
 * [enabled] false keeps the word in place and drops the link colour, rather than
 * removing a control and re-flowing the row.
 */
@Composable
fun StarveilTextAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = StarveilColors.selInk,
    style: TextStyle = StarveilType.rowSub,
    alignment: Alignment = Alignment.CenterStart,
    /** Space between the word and the edge of its 48dp target. */
    horizontalPadding: Dp = StarveilSpacing.none,
) {
    Box(
        modifier = modifier
            .heightIn(min = StarveilSpacing.touchTarget)
            .clip(RoundedCornerShape(StarveilSpacing.xs))
            .focusRing(StarveilSpacing.xs, StarveilColors.accent)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = horizontalPadding),
        contentAlignment = alignment,
    ) {
        Text(
            text = text,
            style = style,
            color = if (enabled) color else StarveilColors.disabled,
        )
    }
}
