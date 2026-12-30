package com.justnpcx.starveil.feature.ssh.ui

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.justnpcx.starveil.core.ui.components.StarveilButton
import com.justnpcx.starveil.core.ui.components.StarveilDialog
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.feature.ssh.R

@Composable
internal fun SshConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
) {
    StarveilDialog(
        onDismissRequest = onDismiss,
        containerColor = StarveilColors.card,
        shape = StarveilShapes.sshDialog,
        title = { Text(title, style = StarveilType.dialogTitle, color = StarveilColors.ink) },
        text = { Text(text, style = StarveilType.rowSub, color = StarveilColors.ink2) },
        confirmButton = {
            StarveilButton(
                text = confirmLabel,
                onClick = onConfirm,
                confirm = !destructive,
                destructive = destructive,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier.heightIn(min = StarveilSpacing.buttonHeight),
            )
        },
        dismissButton = {
            StarveilButton(
                text = stringResource(R.string.ssh_cancel),
                onClick = onDismiss,
                secondary = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier.heightIn(min = StarveilSpacing.buttonHeight),
            )
        },
    )
}

@Composable
internal fun SshPromptDialog(
    title: String,
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    error: String?,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    StarveilDialog(
        onDismissRequest = onDismiss,
        containerColor = StarveilColors.card,
        shape = StarveilShapes.sshDialog,
        title = { Text(title, style = StarveilType.dialogTitle, color = StarveilColors.ink) },
        text = {
            SshField(
                value = value,
                onValueChange = onValueChange,
                label = label,
                error = error,
                testTag = "ssh-prompt-input",
            )
        },
        confirmButton = {
            StarveilButton(
                text = confirmLabel,
                onClick = onConfirm,
            confirm = true,
            wide = true,
            shape = StarveilShapes.sshButton,
                modifier = Modifier.heightIn(min = StarveilSpacing.buttonHeight),
            )
        },
        dismissButton = {
            StarveilButton(
                text = stringResource(R.string.ssh_cancel),
                onClick = onDismiss,
                secondary = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier.heightIn(min = StarveilSpacing.buttonHeight),
            )
        },
    )
}
