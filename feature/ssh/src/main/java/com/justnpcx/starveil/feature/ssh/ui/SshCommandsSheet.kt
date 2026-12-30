package com.justnpcx.starveil.feature.ssh.ui

import com.justnpcx.starveil.core.ui.theme.withWeight
import com.justnpcx.starveil.core.ui.components.StarveilDialog

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.justnpcx.starveil.core.ui.components.StarveilButton
import com.justnpcx.starveil.core.ui.components.StarveilDivider
import com.justnpcx.starveil.core.ui.components.StarveilEmptyState
import com.justnpcx.starveil.core.ui.components.StarveilDropdownMenuItem
import com.justnpcx.starveil.core.ui.components.StarveilMoreMenu
import com.justnpcx.starveil.core.ui.components.StarveilSegmented
import com.justnpcx.starveil.core.ui.components.StarveilTextAction
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.feature.ssh.R
import com.justnpcx.starveil.feature.ssh.data.SnippetRules
import com.justnpcx.starveil.feature.ssh.data.SnippetSaveRequest
import com.justnpcx.starveil.feature.ssh.data.SshSnippetEntity

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SshCommandsSheet(
    snippets: List<SshSnippetEntity>,
    hostUuid: String?,
    guideSeen: Boolean,
    onGuideDismiss: () -> Unit,
    onInsert: (SshSnippetEntity) -> Unit,
    onSave: (SnippetSaveRequest) -> Unit,
    onToggle: (SshSnippetEntity, Boolean) -> Unit,
    onDelete: (SshSnippetEntity) -> Unit,
    onDismiss: () -> Unit,
) {
    // Dangling host-scoped rows are never shown as global or for another host.
    val visible = snippets.filter { s ->
        s.scope == "global" || (s.scope == "host" && s.hostUuid != null && s.hostUuid == hostUuid)
    }
    val active = visible.filter { it.enabled == 1 }
    val disabled = visible.filter { it.enabled != 1 }
    var editing by remember { mutableStateOf<SshSnippetEntity?>(null) }
    var creating by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<SshSnippetEntity?>(null) }

    StarveilDialog(
        onDismissRequest = onDismiss,
        containerColor = StarveilColors.card,
        shape = StarveilShapes.sshDialog,
        modifier = Modifier.testTag("ssh-commands-sheet"),
        title = {
            Text(
                text = stringResource(R.string.ssh_commands_title),
                style = StarveilType.dialogTitle,
                color = StarveilColors.ink,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = StarveilSpacing.sshDialogMaxHeight)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = stringResource(R.string.ssh_commands_subtitle),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                    modifier = Modifier.testTag("ssh-commands-subtitle"),
                )
                if (!guideSeen) {
                    Spacer(modifier = Modifier.height(StarveilSpacing.md))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(StarveilShapes.field)
                            .background(StarveilColors.sunken)
                            .padding(StarveilSpacing.md)
                            .testTag("ssh-commands-guide"),
                    ) {
                        Text(
                            text = stringResource(R.string.ssh_commands_guide_title),
                            style = StarveilType.rowTitle,
                            color = StarveilColors.ink,
                        )
                        Spacer(modifier = Modifier.height(StarveilSpacing.xxs))
                        Text(
                            text = stringResource(R.string.ssh_commands_guide_body),
                            style = StarveilType.rowSub,
                            color = StarveilColors.ink2,
                        )
                        Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                        StarveilTextAction(
                            text = stringResource(R.string.ssh_commands_guide_dismiss),
                            onClick = onGuideDismiss,
                            modifier = Modifier.testTag("ssh-commands-guide-dismiss"),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                if (active.isEmpty() && disabled.isEmpty()) {
                    StarveilEmptyState(
                        icon = StarveilIcons.SshTerminal,
                        title = stringResource(R.string.ssh_commands_empty),
                        body = stringResource(R.string.ssh_commands_empty_body),
                        modifier = Modifier.testTag("ssh-commands-empty"),
                    )
                }
                active.forEachIndexed { index, snippet ->
                    if (index > 0) StarveilDivider(startInset = StarveilSpacing.none)
                    CommandRow(
                        snippet = snippet,
                        disabled = false,
                        onTap = { onInsert(snippet) },
                        onEdit = { editing = snippet },
                        onToggle = { onToggle(snippet, false) },
                        onDelete = { deleting = snippet },
                    )
                }
                if (disabled.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(StarveilSpacing.md))
                    Text(
                        text = stringResource(R.string.ssh_commands_disabled_section),
                        style = SshLabelStyle,
                        color = StarveilColors.ink2,
                        modifier = Modifier.testTag("ssh-commands-disabled-header"),
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                    disabled.forEachIndexed { index, snippet ->
                        if (index > 0) StarveilDivider(startInset = StarveilSpacing.none)
                        CommandRow(
                            snippet = snippet,
                            disabled = true,
                            onTap = {},
                            onEdit = { editing = snippet },
                            onToggle = { onToggle(snippet, true) },
                            onDelete = { deleting = snippet },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                StarveilButton(
                    text = stringResource(R.string.ssh_commands_new),
                    onClick = { creating = true },
                    confirm = true,
                    wide = true,
                    shape = StarveilShapes.sshButton,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = StarveilSpacing.buttonHeight)
                        .testTag("ssh-commands-new"),
                )
            }
        },
        confirmButton = {
            StarveilButton(
                text = stringResource(R.string.ssh_commands_done),
                onClick = onDismiss,
                secondary = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier
                    .heightIn(min = StarveilSpacing.buttonHeight)
                    .testTag("ssh-commands-done"),
            )
        },
        dismissButton = {},
    )

    editing?.let { snippet ->
        SshCommandEditDialog(
            initial = snippet,
            hostUuid = hostUuid,
            onSave = { req ->
                editing = null
                onSave(req)
            },
            onDismiss = { editing = null },
        )
    }
    if (creating) {
        SshCommandEditDialog(
            initial = null,
            hostUuid = hostUuid,
            onSave = { req ->
                creating = false
                onSave(req)
            },
            onDismiss = { creating = false },
        )
    }
    deleting?.let { snippet ->
        SshConfirmDialog(
            title = stringResource(R.string.ssh_commands_delete_confirm_title),
            text = stringResource(R.string.ssh_commands_delete_confirm_text),
            confirmLabel = stringResource(R.string.ssh_commands_delete_confirm_ok),
            destructive = true,
            onConfirm = {
                deleting = null
                onDelete(snippet)
            },
            onDismiss = { deleting = null },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CommandRow(
    snippet: SshSnippetEntity,
    disabled: Boolean,
    onTap: () -> Unit,
    onEdit: () -> Unit,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember(snippet.uuid) { mutableStateOf(false) }
    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = StarveilSpacing.sshRowMinHeight)
                .combinedClickable(
                    role = Role.Button,
                    onClick = { if (!disabled) onTap() else menuOpen = true },
                    onLongClick = { menuOpen = true },
                )
                .alpha(if (disabled) 0.55f else 1f)
                .testTag("ssh-command-row-${snippet.uuid}")
                .padding(vertical = StarveilSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = snippet.name,
                    style = StarveilType.rowTitle,
                    color = if (disabled) StarveilColors.ink3 else StarveilColors.ink,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("ssh-command-name-${snippet.uuid}"),
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.xxs))
                Text(
                    text = snippet.command,
                    style = StarveilType.mono,
                    color = if (disabled) StarveilColors.ink3 else StarveilColors.ink2,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("ssh-command-text-${snippet.uuid}"),
                )
            }
            Spacer(modifier = Modifier.width(StarveilSpacing.sm))
            SshTagCapsule(
                text = commandTagLabel(snippet),
                modifier = Modifier.testTag("ssh-command-tag-${snippet.uuid}"),
            )
        }
        StarveilMoreMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            StarveilDropdownMenuItem(
                text = { Text(stringResource(R.string.ssh_menu_edit)) },
                onClick = {
                    menuOpen = false
                    onEdit()
                },
                modifier = Modifier.testTag("ssh-command-menu-edit"),
            )
            StarveilDropdownMenuItem(
                text = {
                    Text(
                        stringResource(
                            if (disabled) R.string.ssh_commands_enable else R.string.ssh_commands_disable,
                        ),
                    )
                },
                onClick = {
                    menuOpen = false
                    onToggle()
                },
                modifier = Modifier.testTag("ssh-command-menu-toggle"),
            )
            StarveilDropdownMenuItem(
                text = { Text(stringResource(R.string.ssh_menu_delete)) },
                onClick = {
                    menuOpen = false
                    onDelete()
                },
                modifier = Modifier.testTag("ssh-command-menu-delete"),
            )
        }
    }
}

@Composable
private fun commandTagLabel(snippet: SshSnippetEntity): String = when {
    snippet.origin == "builtin" -> stringResource(R.string.ssh_commands_tag_builtin_global)
    snippet.scope == "host" -> stringResource(R.string.ssh_commands_tag_user_host)
    else -> stringResource(R.string.ssh_commands_tag_user_global)
}

@Composable
private fun SshTagCapsule(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(StarveilShapes.chip)
            .background(StarveilColors.sunken)
            .padding(horizontal = StarveilSpacing.sshTagHorizontal, vertical = StarveilSpacing.sshTagVertical),
    ) {
        Text(
            text = text,
            style = StarveilType.footnote.withWeight(FontWeight(600)),
            color = StarveilColors.ink2,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SshCommandEditDialog(
    initial: SshSnippetEntity?,
    hostUuid: String?,
    onSave: (SnippetSaveRequest) -> Unit,
    onDismiss: () -> Unit,
) {
    val isBuiltin = initial?.origin == "builtin"
    var name by remember(initial?.uuid) { mutableStateOf(initial?.name.orEmpty()) }
    var command by remember(initial?.uuid) { mutableStateOf(initial?.command.orEmpty()) }
    var scope by remember(initial?.uuid) {
        mutableStateOf(if (initial?.scope == "host" && hostUuid != null) "host" else "global")
    }
    var nameError by remember { mutableStateOf<String?>(null) }
    var commandError by remember { mutableStateOf<String?>(null) }

    val nameRequired = stringResource(R.string.ssh_commands_name_required)
    val commandRequired = stringResource(R.string.ssh_commands_command_required)
    val commandControl = stringResource(R.string.ssh_commands_command_control)

    StarveilDialog(
        onDismissRequest = onDismiss,
        containerColor = StarveilColors.card,
        shape = StarveilShapes.sshDialog,
        modifier = Modifier.testTag("ssh-command-edit-dialog"),
        title = {
            Text(
                text = stringResource(
                    if (initial == null) R.string.ssh_commands_new_title else R.string.ssh_commands_edit_title,
                ),
                style = StarveilType.dialogTitle,
                color = StarveilColors.ink,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = StarveilSpacing.sshDialogMaxHeight)
                    .verticalScroll(rememberScrollState()),
            ) {
                SshField(
                    value = name,
                    onValueChange = {
                        name = it
                        if (nameError != null) nameError = null
                    },
                    label = stringResource(R.string.ssh_commands_name_label),
                    error = nameError,
                    testTag = "ssh-command-name-field",
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                SshField(
                    value = command,
                    onValueChange = {
                        command = it
                        if (commandError != null) commandError = null
                    },
                    label = stringResource(R.string.ssh_commands_command_label),
                    error = commandError,
                    singleLine = false,
                    testTag = "ssh-command-command-field",
                )
                if (!isBuiltin) {
                    Spacer(modifier = Modifier.height(StarveilSpacing.md))
                    Text(
                        text = stringResource(R.string.ssh_commands_scope_label),
                        style = SshLabelStyle,
                        color = StarveilColors.ink2,
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                    val options = if (hostUuid != null) {
                        listOf(
                            stringResource(R.string.ssh_commands_scope_global),
                            stringResource(R.string.ssh_commands_scope_host),
                        )
                    } else {
                        listOf(stringResource(R.string.ssh_commands_scope_global))
                    }
                    StarveilSegmented(
                        options = options,
                        selectedIndex = if (scope == "host" && hostUuid != null) 1 else 0,
                        onSelect = { index -> scope = if (index == 1) "host" else "global" },
                        modifier = Modifier.testTag("ssh-command-scope"),
                    )
                }
            }
        },
        confirmButton = {
            StarveilButton(
                text = stringResource(R.string.ssh_commands_save),
                onClick = {
                    val trimmedName = name.trim()
                    val trimmedCommand = command.trim()
                    nameError = if (trimmedName.isEmpty()) nameRequired else null
                    commandError = when {
                        trimmedCommand.isEmpty() -> commandRequired
                        SnippetRules.containsControlChars(command) -> commandControl
                        command.toByteArray(Charsets.UTF_8).size > SnippetRules.MAX_BYTES -> commandControl
                        else -> null
                    }
                    if (nameError == null && commandError == null) {
                        onSave(
                            SnippetSaveRequest(
                                uuid = initial?.uuid,
                                name = name,
                                command = command,
                                scope = if (isBuiltin) "global" else scope,
                                hostUuid = if (!isBuiltin && scope == "host") hostUuid else null,
                                enabled = initial?.let { it.enabled == 1 },
                            ),
                        )
                    }
                },
                confirm = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier
                    .heightIn(min = StarveilSpacing.buttonHeight)
                    .testTag("ssh-command-save"),
            )
        },
        dismissButton = {
            StarveilButton(
                text = stringResource(R.string.ssh_commands_cancel),
                onClick = onDismiss,
                secondary = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier
                    .heightIn(min = StarveilSpacing.buttonHeight)
                    .testTag("ssh-command-cancel"),
            )
        },
    )
}
