package com.justnpcx.starveil.feature.ssh.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.justnpcx.starveil.core.ui.components.ChevronDirection
import com.justnpcx.starveil.core.ui.components.InlineChevron
import com.justnpcx.starveil.core.ui.components.StarveilSwitch
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType

@Composable
internal fun SshSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    testTag: String? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = StarveilSpacing.sshRowMinHeight)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .padding(horizontal = StarveilSpacing.cardInset, vertical = StarveilSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = StarveilType.rowTitle, color = StarveilColors.ink)
            Spacer(modifier = Modifier.height(StarveilSpacing.xxs))
            Text(text = subtitle, style = StarveilType.rowSub, color = StarveilColors.ink2)
        }
        Spacer(modifier = Modifier.width(StarveilSpacing.md))
        // Shared switch component only; the whole row owns the tap.
        StarveilSwitch(checked = checked, onCheckedChange = null)
    }
}

@Composable
internal fun SshValueRow(
    title: String,
    value: String?,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    testTag: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = StarveilSpacing.sshRowMinHeight)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = StarveilSpacing.cardInset, vertical = StarveilSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = StarveilType.rowTitle, color = StarveilColors.ink)
            if (subtitle != null) {
                Spacer(modifier = Modifier.height(StarveilSpacing.xxs))
                Text(text = subtitle, style = StarveilType.rowSub, color = StarveilColors.ink2)
            }
        }
        if (value != null) {
            Spacer(modifier = Modifier.width(StarveilSpacing.md))
            Text(
                text = value,
                style = StarveilType.body,
                color = StarveilColors.ink2,
                textAlign = TextAlign.End,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(StarveilSpacing.sm))
            trailing()
        } else if (onClick != null) {
            Spacer(modifier = Modifier.width(StarveilSpacing.sm))
            InlineChevron(
                size = StarveilSpacing.chevronRowEnd,
                direction = ChevronDirection.Right,
                tint = StarveilColors.ink3,
            )
        }
    }
}
