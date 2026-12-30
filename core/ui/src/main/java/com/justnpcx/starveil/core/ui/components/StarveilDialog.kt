package com.justnpcx.starveil.core.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.DialogProperties
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing

/**
 * z71 G3: the app's one dialog shell.
 *
 * Every AlertDialog goes through here: 20dp corners, the card face and the
 * app's own text inks, so a Material bump cannot move a dialog's shape or
 * colours. Callers never call Material's AlertDialog directly.
 */
@Composable
fun StarveilDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    shape: Shape = StarveilShapes.dialog,
    containerColor: Color = StarveilColors.card,
    iconContentColor: Color = StarveilColors.ink2,
    titleContentColor: Color = StarveilColors.ink,
    textContentColor: Color = StarveilColors.ink2,
    tonalElevation: Dp = StarveilSpacing.none,
    properties: DialogProperties = DialogProperties(),
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = confirmButton,
        modifier = modifier,
        dismissButton = dismissButton,
        icon = icon,
        title = title,
        text = text,
        shape = shape,
        containerColor = containerColor,
        iconContentColor = iconContentColor,
        titleContentColor = titleContentColor,
        textContentColor = textContentColor,
        tonalElevation = tonalElevation,
        properties = properties,
    )
}
