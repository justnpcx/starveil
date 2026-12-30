package com.justnpcx.starveil.core.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.util.focusRing

/**
 * A dialog/row text button on the app's ruler: 48dp of touch, label type,
 * selInk content, and no Material button chrome.
 *
 * M3's [androidx.compose.material3.TextButton] brings a 40dp minimum and its
 * own labelLarge; the app's dialogs had 56 copies of it and none of them
 * matched the 48dp text-action target. This is the drop-in that does.
 */
@Composable
fun StarveilTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: RoundedCornerShape = RoundedCornerShape(StarveilSpacing.md),
    content: @Composable RowScope.() -> Unit,
) {
    ProvideTextStyle(StarveilType.rowSub) {
        CompositionLocalProvider(
            LocalContentColor provides if (enabled) StarveilColors.selInk else StarveilColors.ink2,
        ) {
            Row(
                modifier = modifier
                    .heightIn(min = StarveilSpacing.touchTarget)
                    .clip(shape)
                    .focusRing(StarveilSpacing.focusRingRadius, StarveilColors.accent)
                    .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                    .padding(horizontal = StarveilSpacing.md, vertical = StarveilSpacing.sm),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }
    }
}
