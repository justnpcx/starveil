package com.justnpcx.starveil.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing

/**
 * A dialog or form footer: two equal solid keys, same 52dp height and the same
 * 14dp corner (StarveilShapes.menu), sitting directly under the content they
 * belong to. Dismiss is the quiet segBg key; confirm is the accentStrong key
 * (or the err key when [destructive]). Both keys share 1:1 width and the sm gap.
 */
@Composable
fun StarveilDialogActions(
    confirmLabel: String,
    onConfirm: () -> Unit,
    dismissLabel: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    confirmEnabled: Boolean = true,
    destructive: Boolean = false,
) {
    val shape = StarveilShapes.menu
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StarveilButton(
            text = dismissLabel,
            onClick = onDismiss,
            secondary = true,
            wide = true,
            shape = shape,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = StarveilSpacing.buttonHeight),
        )
        StarveilButton(
            text = confirmLabel,
            onClick = onConfirm,
            enabled = confirmEnabled,
            confirm = true,
            destructive = destructive,
            wide = true,
            shape = shape,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = StarveilSpacing.buttonHeight),
        )
    }
}

/**
 * A single-exit dialog's close key: a full-width segBg solid key, 52dp tall,
 * 14dp corner. Used by single-button dialogs and sheets (not the A5 pill).
 */
@Composable
fun StarveilDialogCloseButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    StarveilButton(
        text = label,
        onClick = onClick,
        secondary = true,
        wide = true,
        shape = StarveilShapes.menu,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = StarveilSpacing.buttonHeight),
    )
}
