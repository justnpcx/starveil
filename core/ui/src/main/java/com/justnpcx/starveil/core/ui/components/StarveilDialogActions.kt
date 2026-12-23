package com.justnpcx.starveil.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing

/**
 * A dialog or form footer: solid confirm + text dismiss, same 52dp height and
 * the same 15dp corner, sitting directly under the content they belong to.
 */
@Composable
fun StarveilDialogActions(
    confirmLabel: String,
    onConfirm: () -> Unit,
    dismissLabel: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    confirmEnabled: Boolean = true,
) {
    val shape = StarveilShapes.menu
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StarveilTextButton(
            onClick = onDismiss,
            modifier = Modifier
                .weight(1f)
                .height(StarveilSpacing.buttonHeight),
            shape = shape,
        ) {
            Text(dismissLabel)
        }
        StarveilButton(
            text = confirmLabel,
            onClick = onConfirm,
            enabled = confirmEnabled,
            confirm = true,
            wide = true,
            modifier = Modifier
                .weight(1f)
                .height(StarveilSpacing.buttonHeight),
        )
    }
}
