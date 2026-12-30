package com.justnpcx.starveil.feature.ssh.ui.terminal

import com.justnpcx.starveil.core.ui.theme.withWeight
import com.justnpcx.starveil.core.ui.components.StarveilSheet

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.clickable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.justnpcx.starveil.core.ui.components.StarveilButton
import com.justnpcx.starveil.core.ui.components.StarveilSegmented
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.theme.TerminalAlphas
import com.justnpcx.starveil.core.ui.theme.TerminalColorsAccess
import com.justnpcx.starveil.core.ui.theme.TerminalDimens
import com.justnpcx.starveil.core.ui.theme.TerminalShapes
import com.justnpcx.starveil.feature.ssh.R

enum class FontScope { GLOBAL, HOST }

/**
 * The shared font-size sheet used by both the terminal page's Aa button and
 * the settings page's font row. Values are in dp (never sp) and shown with one
 * decimal; stepping rounds the actual value to the nearest integer first.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TerminalFontSheet(
    autoFontDp: Double,
    initialFontDp: Double,
    availableWidthDp: Double,
    globalPref: Double?,
    hostOverride: Double?,
    hasHost: Boolean,
    onValueChange: (FontScope, Double) -> Unit,
    onScopeChange: (FontScope, Double) -> Unit,
    onReset: (FontScope) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = TerminalColorsAccess.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var scope by remember {
        mutableStateOf(if (hasHost && hostOverride != null) FontScope.HOST else FontScope.GLOBAL)
    }
    var draft by remember { mutableStateOf(initialFontDp) }
    var touched by remember { mutableStateOf(false) }
    val isDefault = when (scope) {
        FontScope.GLOBAL -> globalPref == null
        FontScope.HOST -> hostOverride == null
    }
    val columns = TerminalFontMath.columns(availableWidthDp, draft)
    val valueText = stringResource(
        R.string.ssh_font_value_format,
        TerminalFontMath.formatDp(draft),
        columns,
    )
    val minDisabled = draft <= TerminalSpec.MIN_FONT_DP + 0.001
    val maxDisabled = draft >= TerminalSpec.MAX_FONT_DP - 0.001
    val scopeOptions = if (hasHost) {
        listOf(
            stringResource(R.string.ssh_font_scope_global),
            stringResource(R.string.ssh_font_scope_host),
        )
    } else {
        listOf(stringResource(R.string.ssh_font_scope_global))
    }

    StarveilSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = TerminalShapes.sheet,
        containerColor = colors.card,
        scrimColor = colors.pageBg.copy(alpha = TerminalAlphas.scrim),
        dragHandle = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(modifier = Modifier.height(TerminalDimens.sheetHandleTop))
                Box(
                    modifier = Modifier
                        .size(TerminalDimens.sheetHandleWidth, TerminalDimens.sheetHandleHeight)
                        .clip(TerminalShapes.badge)
                        .background(colors.muted),
                )
                Spacer(modifier = Modifier.height(TerminalDimens.sheetHandleBottom))
            }
        },
        modifier = Modifier.testTag("ssh-font-sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = StarveilSpacing.lg)
                .padding(bottom = StarveilSpacing.xxl),
        ) {
            Text(
                text = stringResource(R.string.ssh_font_title),
                style = StarveilType.dialogTitle,
                color = colors.fg,
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.lg))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                StepButton(
                    label = "−",
                    enabled = !minDisabled,
                    contentDescription = stringResource(R.string.ssh_font_decrease),
                    onClick = {
                        val next = TerminalFontMath.stepFontSize(draft, -1)
                        draft = next
                        touched = true
                        onValueChange(scope, next)
                    },
                    modifier = Modifier.testTag("ssh-font-minus"),
                )
                Spacer(modifier = Modifier.width(StarveilSpacing.lg))
                Text(
                    text = valueText,
                    style = StarveilType.rowTitle,
                    color = colors.fg,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ssh-font-value"),
                )
                Spacer(modifier = Modifier.width(StarveilSpacing.lg))
                StepButton(
                    label = "+",
                    enabled = !maxDisabled,
                    contentDescription = stringResource(R.string.ssh_font_increase),
                    onClick = {
                        val next = TerminalFontMath.stepFontSize(draft, 1)
                        draft = next
                        touched = true
                        onValueChange(scope, next)
                    },
                    modifier = Modifier.testTag("ssh-font-plus"),
                )
            }
            Spacer(modifier = Modifier.height(StarveilSpacing.xs))
            Text(
                text = stringResource(R.string.ssh_font_auto_hint, TerminalFontMath.formatDp(autoFontDp)),
                style = StarveilType.footnote,
                color = colors.secondary,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.lg))
            Text(
                text = stringResource(R.string.ssh_font_scope_title),
                style = StarveilType.groupLabel,
                color = colors.secondary,
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.sm))
            StarveilSegmented(
                options = scopeOptions,
                selectedIndex = if (hasHost && scope == FontScope.HOST) 1 else 0,
                onSelect = { index ->
                    val nextScope = if (hasHost && index == 1) FontScope.HOST else FontScope.GLOBAL
                    if (nextScope != scope) {
                        scope = nextScope
                        if (touched) onScopeChange(nextScope, draft)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ssh-font-scope"),
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.lg))
            StarveilButton(
                text = stringResource(R.string.ssh_font_reset_default),
                onClick = {
                    draft = autoFontDp
                    touched = false
                    onReset(scope)
                },
                enabled = !isDefault,
                secondary = true,
                wide = true,
                shape = TerminalShapes.field,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = StarveilSpacing.buttonHeight)
                    .testTag("ssh-font-reset"),
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.sm))
            StarveilButton(
                text = stringResource(R.string.ssh_font_done),
                onClick = onDismiss,
                confirm = true,
                wide = true,
                shape = TerminalShapes.field,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = StarveilSpacing.buttonHeight)
                    .testTag("ssh-font-done"),
            )
        }
    }
}

@Composable
private fun StepButton(
    label: String,
    enabled: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = TerminalColorsAccess.current
    Box(
        modifier = modifier
            .size(TerminalDimens.disconnectHeight)
            .clip(CircleShape)
            .background(if (enabled) colors.raised else colors.card)
            .semantics {
                role = Role.Button
                this.contentDescription = contentDescription
            }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = StarveilType.numInline.withWeight(FontWeight(600)),
            color = if (enabled) colors.fg else colors.muted,
        )
    }
}
