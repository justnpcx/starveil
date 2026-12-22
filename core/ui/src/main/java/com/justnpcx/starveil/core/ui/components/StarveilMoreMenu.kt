package com.justnpcx.starveil.core.ui.components

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenu
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpOffset
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing

/**
 * The one overflow menu: anchored under its 48dp ⋮ box and right-aligned to it.
 *
 * Material's DropdownMenu aligns its start edge with the anchor's start; when
 * the anchor is a 48dp ⋮ at the row's right edge, a fixed-width menu offset
 * left by (menuWidth - touchTarget) puts its right edge exactly under the ⋮.
 * Callers must wrap only the ⋮ action in the Box that owns this menu.
 */
@Composable
fun StarveilMoreMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier.width(StarveilSpacing.menuWidth),
        offset = DpOffset(
            x = -(StarveilSpacing.menuWidth - StarveilSpacing.touchTarget),
            y = StarveilSpacing.none,
        ),
        shape = StarveilShapes.menu,
        containerColor = StarveilColors.card,
        tonalElevation = StarveilSpacing.none,
        shadowElevation = StarveilSpacing.none,
        content = content,
    )
}
