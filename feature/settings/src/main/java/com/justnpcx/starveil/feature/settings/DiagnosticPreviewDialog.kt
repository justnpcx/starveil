package com.justnpcx.starveil.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.Dialog
import com.justnpcx.starveil.core.ui.components.StarveilDialogActions
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType

/**
 * The bundle, before it goes anywhere.
 *
 * A preview rather than a share sheet straight from the row: the user is about
 * to publish their own network's numbers, and the only honest way to ask is to
 * show them the text first. Nothing is written to a file, and nothing is
 * uploaded — the button copies.
 *
 * N round: one-sentence privacy line, monospace scrollable body, and the
 * buttons 16dp under the body (not pinned to a dialog edge).
 */
@Composable
fun DiagnosticPreviewDialog(
    text: String,
    onCopy: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = StarveilShapes.dialog,
            color = StarveilColors.card,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(StarveilSpacing.xl),
            ) {
                Text(
                    text = stringResource(R.string.diagnostics_preview_title),
                    style = StarveilType.dialogTitle,
                    color = StarveilColors.ink,
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                Text(
                    text = stringResource(R.string.diagnostics_preview_note),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = StarveilSpacing.diagnosticPreviewMaxHeight)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(text = text, style = StarveilType.mono, color = StarveilColors.ink2)
                }
                // Buttons sit 16dp under the body: equal split via DialogActions.
                Spacer(modifier = Modifier.height(StarveilSpacing.lg))
                StarveilDialogActions(
                    confirmLabel = stringResource(R.string.diagnostics_preview_copy),
                    onConfirm = onCopy,
                    dismissLabel = stringResource(R.string.diagnostics_preview_cancel),
                    onDismiss = onDismiss,
                )
            }
        }
    }
}
