package com.justnpcx.starveil.core.ui.components

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing

/**
 * The one overflow menu: anchored under its 48dp ⋮ box and right-aligned to it.
 *
 * Material's DropdownMenu aligns its start edge with the anchor's start; when
 * the anchor is a 48dp ⋮ at the row's end edge, a fixed-width menu offset by
 * (menuWidth - touchTarget) toward the row centre puts its end edge exactly
 * under the anchor. RTL mirrors the offset so the menu stays anchored to the
 * end edge. Callers must wrap only the anchor in the Box that owns this menu.
 */
@Composable
fun StarveilMoreMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    /** Width of the anchor the menu aligns its end edge to. */
    anchorWidth: Dp = StarveilSpacing.touchTarget,
    /** Optional vertical gap between the anchor and the menu. */
    offsetY: Dp = StarveilSpacing.none,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shift = StarveilSpacing.menuWidth - anchorWidth
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier.width(StarveilSpacing.menuWidth),
        offset = DpOffset(
            x = if (isRtl) shift else -shift,
            y = offsetY,
        ),
        shape = StarveilShapes.menu,
        containerColor = StarveilColors.card,
        tonalElevation = StarveilSpacing.none,
        shadowElevation = StarveilSpacing.none,
        content = {
            // J3: every menu surface resolves its ink from the active palette,
            // including inside the terminal's ProvideTerminalTheme.
            CompositionLocalProvider(LocalContentColor provides StarveilColors.ink) {
                content()
            }
        },
    )
}
