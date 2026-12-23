package com.justnpcx.starveil.core.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.justnpcx.starveil.core.ui.R
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType

/**
 * One plain sentence about a failed read, with its retry.
 *
 * S1: the error is an inline bar, not a dialog and not a blank page — the
 * cache stays above it when there is one. While [retrying] is true the button
 * is disabled and says so, so a second tap cannot start a second read.
 */
@Composable
fun StarveilInlineError(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    retrying: Boolean = false,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .border(StarveilSpacing.hairline, StarveilColors.err, RoundedCornerShape(StarveilSpacing.md))
            .padding(
                start = StarveilSpacing.md,
                end = StarveilSpacing.xs,
                top = StarveilSpacing.xs,
                bottom = StarveilSpacing.xs,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = StarveilIcons.Warning,
            contentDescription = null,
            tint = StarveilColors.err,
            modifier = Modifier.size(StarveilSpacing.inlineErrorIconSize),
        )
        Text(
            text = message,
            style = StarveilType.rowSub,
            color = StarveilColors.err,
            modifier = Modifier
                .weight(1f)
                .padding(start = StarveilSpacing.sm),
        )
        StarveilTextButton(
            onClick = onRetry,
            enabled = !retrying,
        ) {
            Text(
                stringResource(
                    if (retrying) R.string.core_retrying else R.string.core_retry,
                ),
            )
        }
    }
}
