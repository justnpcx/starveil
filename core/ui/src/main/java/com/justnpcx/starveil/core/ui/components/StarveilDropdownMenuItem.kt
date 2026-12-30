package com.justnpcx.starveil.core.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MenuDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.util.focusRing

/**
 * E-A2: the app's menu item — Material's dropdown item with the shared visible
 * focus ring, so D-pad focus is never invisible inside an overflow menu.
 */
@Composable
fun StarveilDropdownMenuItem(
    text: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    colors: androidx.compose.material3.MenuItemColors = starveilMenuItemColors(),
    contentPadding: PaddingValues = MenuDefaults.DropdownMenuItemContentPadding,
) {
    DropdownMenuItem(
        text = text,
        onClick = onClick,
        modifier = modifier.focusRing(StarveilSpacing.focusRingRadiusTile, StarveilColors.accent),
        enabled = enabled,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        colors = colors,
        contentPadding = contentPadding,
    )
}

/**
 * J3: menu item colours come from the Starveil palette tokens rather than
 * MaterialTheme.colorScheme, so overflow menus stay consistent across all five
 * theme colours and dark / pure black.
 */
@Composable
fun starveilMenuItemColors(): androidx.compose.material3.MenuItemColors =
    MenuDefaults.itemColors(
        textColor = StarveilColors.ink,
        leadingIconColor = StarveilColors.ink2,
        trailingIconColor = StarveilColors.ink2,
        disabledTextColor = StarveilColors.ink3,
        disabledLeadingIconColor = StarveilColors.ink3,
        disabledTrailingIconColor = StarveilColors.ink3,
    )
