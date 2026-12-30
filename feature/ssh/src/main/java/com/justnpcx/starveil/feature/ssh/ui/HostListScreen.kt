package com.justnpcx.starveil.feature.ssh.ui

import com.justnpcx.starveil.core.ui.components.StarveilDialog

import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justnpcx.starveil.core.ui.components.StarveilEmptyState
import com.justnpcx.starveil.core.ui.components.StarveilGroupHeading
import com.justnpcx.starveil.core.ui.components.LocalTopBarActions
import com.justnpcx.starveil.core.ui.components.StarveilAutoMirroredIcon
import com.justnpcx.starveil.core.ui.components.StarveilButton
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.components.StarveilDivider
import com.justnpcx.starveil.core.ui.components.StarveilDropdownMenuItem
import com.justnpcx.starveil.core.ui.components.StarveilIconAction
import com.justnpcx.starveil.core.ui.components.MiddleEllipsisText
import com.justnpcx.starveil.core.ui.components.StarveilMoreMenu
import com.justnpcx.starveil.core.ui.components.StarveilTextAction
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.util.writeClipboard
import com.justnpcx.starveil.feature.ssh.R
import com.justnpcx.starveil.feature.ssh.data.SshGroupEntity
import com.justnpcx.starveil.feature.ssh.data.SshHostEntity
import com.justnpcx.starveil.feature.ssh.session.SessionUi
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch
import com.justnpcx.starveil.core.ui.components.InlineChevron
import com.justnpcx.starveil.core.ui.components.ChevronDirection

@Composable
fun HostListScreen(
    onOpenEdit: (String?) -> Unit,
    onOpenKeyvault: () -> Unit,
    onConnect: (String) -> Unit,
    onOpenKeepAlive: () -> Unit,
    onOpenHelp: () -> Unit,
    viewModel: HostListViewModel = hiltViewModel(),
) {
    val hosts by viewModel.hosts.collectAsStateWithLifecycle()
    val groups by viewModel.groups.collectAsStateWithLifecycle()
    val keyCount by viewModel.keyCount.collectAsStateWithLifecycle()
    val restoredSessions by viewModel.restoredSessions.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val actions = LocalTopBarActions.current
    var menuOpen by remember { mutableStateOf(false) }

    DisposableEffect(actions) {
        actions?.content = {
            Box {
                StarveilIconAction(
                    icon = StarveilIcons.More,
                    contentDescription = stringResource(R.string.ssh_more),
                    onClick = { menuOpen = true },
                    modifier = Modifier.testTag("ssh-hosts-more"),
                )
                StarveilMoreMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    StarveilDropdownMenuItem(
                        text = { Text(stringResource(R.string.ssh_menu_keepalive)) },
                        onClick = {
                            menuOpen = false
                            onOpenKeepAlive()
                        },
                    )
                    StarveilDropdownMenuItem(
                        text = { Text(stringResource(R.string.ssh_menu_help)) },
                        onClick = {
                            menuOpen = false
                            onOpenHelp()
                        },
                    )
                }
            }
        }
        onDispose { actions?.content = null }
    }

    HostListContent(
        hosts = hosts,
        groups = groups,
        keyCount = keyCount,
        query = query,
        onQueryChange = { query = it },
        onOpenKeyvault = onOpenKeyvault,
        onOpenEdit = onOpenEdit,
        onConnect = onConnect,
        onDeleteHost = { uuid -> scope.launch { viewModel.deleteHost(uuid) } },
        onCreateGroup = { name, onDone ->
            scope.launch {
                val r = viewModel.createGroup(name)
                onDone(r.isSuccess)
            }
        },
        onRenameGroup = { uuid, name, onDone ->
            scope.launch {
                val r = viewModel.renameGroup(uuid, name)
                onDone(r.isSuccess)
            }
        },
        onDeleteGroup = { uuid ->
            scope.launch { viewModel.deleteGroup(uuid) }
        },
        restoredSessions = restoredSessions,
        onRestoreSession = { session ->
            scope.launch {
                viewModel.restoreSession(session.uuid)
                onConnect(session.hostUuid)
            }
        },
        onAbandonSession = { uuid -> scope.launch { viewModel.abandonSession(uuid) } },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun HostListContent(
    hosts: List<SshHostEntity>,
    groups: List<SshGroupEntity>,
    keyCount: Int,
    query: String,
    onQueryChange: (String) -> Unit,
    onOpenKeyvault: () -> Unit,
    onOpenEdit: (String?) -> Unit,
    onConnect: (String) -> Unit,
    onDeleteHost: (String) -> Unit,
    onCreateGroup: (String, (Boolean) -> Unit) -> Unit,
    onRenameGroup: (String, String, (Boolean) -> Unit) -> Unit,
    onDeleteGroup: (String) -> Unit,
    restoredSessions: List<SessionUi> = emptyList(),
    onRestoreSession: (SessionUi) -> Unit = {},
    onAbandonSession: (String) -> Unit = {},
) {
    val context = LocalContext.current
    var pendingDeleteHost by remember { mutableStateOf<SshHostEntity?>(null) }
    var groupMenuFor by remember { mutableStateOf<SshGroupEntity?>(null) }
    var renameGroup by remember { mutableStateOf<SshGroupEntity?>(null) }
    var deleteGroup by remember { mutableStateOf<SshGroupEntity?>(null) }
    var newGroupRequested by remember { mutableStateOf(false) }
    var restoreSheetOpen by remember { mutableStateOf(false) }
    var abandonTarget by remember { mutableStateOf<SessionUi?>(null) }

    val recentLabel = stringResource(R.string.ssh_group_recent)
    val ungroupedLabel = stringResource(R.string.ssh_group_ungrouped)
    val sections = remember(hosts, groups, query, recentLabel, ungroupedLabel) {
        HostListLogic.build(hosts, groups, query, recentLabel, ungroupedLabel)
    }
    val duplicateTripleGroups = remember(hosts) {
        hosts.groupBy {
            Triple(it.address.trim().lowercase(java.util.Locale.ROOT), it.port, it.username.trim())
        }.values.count { it.size > 1 }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (hosts.isEmpty()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = StarveilSpacing.pageMargin),
            ) {
                Spacer(modifier = Modifier.height(StarveilSpacing.emptyStateTopInset))
                StarveilEmptyState(
                    icon = StarveilIcons.SshTerminal,
                    title = stringResource(R.string.ssh_empty_title),
                    body = stringResource(R.string.ssh_empty_body),
                    modifier = Modifier.testTag("ssh-hosts-empty"),
                    action = {
                        StarveilButton(
                            text = stringResource(R.string.ssh_add_first_host),
                            onClick = { onOpenEdit(null) },
                            confirm = true,
                            modifier = Modifier.testTag("ssh-add-first-host"),
                        )
                    },
                )
            }
        } else {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = StarveilSpacing.pageMargin),
        ) {
            Spacer(modifier = Modifier.height(StarveilSpacing.secondaryTitleToContent))
            if (restoredSessions.isNotEmpty()) {
                StarveilCard(
                    shape = StarveilShapes.sshCard,
                    onClick = { restoreSheetOpen = true },
                    modifier = Modifier.testTag("ssh-restore-banner"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = StarveilSpacing.sshRowMinHeight)
                            .padding(horizontal = StarveilSpacing.cardInset, vertical = StarveilSpacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.ssh_restore_banner, restoredSessions.size),
                                style = StarveilType.rowTitle,
                                color = StarveilColors.ink,
                                modifier = Modifier.weight(1f).alignByBaseline(),
                            )
                            Spacer(modifier = Modifier.width(StarveilSpacing.sm))
                            InlineChevron(
                                size = StarveilSpacing.chevronRowEnd,
                                direction = ChevronDirection.Right,
                                tint = StarveilColors.ink3,
                                modifier = Modifier.alignByBaseline(),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(StarveilSpacing.controlStack))
            }
            SshSearchField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = stringResource(R.string.ssh_search_placeholder),
                modifier = Modifier.testTag("ssh-hosts-search"),
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.controlStack))
            StarveilCard(
                shape = StarveilShapes.sshCard,
                modifier = Modifier.testTag("ssh-keyvault-entry-card"),
            ) {
                SshValueRow(
                    title = stringResource(R.string.ssh_keyvault_entry, keyCount),
                    value = null,
                    onClick = onOpenKeyvault,
                    modifier = Modifier.testTag("ssh-keyvault-entry"),
                )
            }
            if (duplicateTripleGroups > 0) {
                Spacer(modifier = Modifier.height(StarveilSpacing.controlStack))
                StarveilCard(
                    shape = StarveilShapes.sshCard,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ssh-duplicate-host-warning"),
                ) {
                    Text(
                        text = stringResource(R.string.ssh_duplicate_host_warning, duplicateTripleGroups),
                        style = StarveilType.rowSub,
                        color = sshErrorColor(),
                        modifier = Modifier.padding(StarveilSpacing.cardInset),
                    )
                }
            }
            Spacer(modifier = Modifier.height(StarveilSpacing.groupGap))

            when {
                sections.any { it is HostListSection.EmptySearch } -> {
                    StarveilEmptyState(
                        icon = StarveilIcons.Search,
                        title = stringResource(R.string.ssh_search_empty_title),
                        body = stringResource(R.string.ssh_search_empty_body),
                        modifier = Modifier.testTag("ssh-search-empty"),
                    )
                }

                else -> {
                    sections.forEachIndexed { index, section ->
                        if (index > 0) Spacer(modifier = Modifier.height(StarveilSpacing.groupGap))
                        when (section) {
                            is HostListSection.Flat -> {
                                StarveilCard(
                                    shape = StarveilShapes.sshCard,
                                    modifier = Modifier.testTag("ssh-flat-list"),
                                ) {
                                    section.hosts.forEachIndexed { i, host ->
                                        if (i > 0) StarveilDivider(startInset = StarveilSpacing.cardInset)
                                        HostRow(
                                            host = host,
                                            onClick = { onConnect(host.uuid) },
                                            onEdit = { onOpenEdit(host.uuid) },
                                            onDelete = { pendingDeleteHost = host },
                                            onCopyAddress = {
                                                writeClipboard(context, host.address, "SSH host address")
                                                Toast.makeText(
                                                    context,
                                                    context.getString(R.string.ssh_copied_address),
                                                    Toast.LENGTH_SHORT,
                                                ).show()
                                            },
                                        )
                                    }
                                }
                            }

                            is HostListSection.Group -> {
                                val canManage = !section.isRecent && !section.isUngrouped
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(
                                            if (canManage) {
                                                Modifier.combinedClickable(
                                                    role = Role.Button,
                                                    onClick = {
                                                        val group = groups.firstOrNull {
                                                            it.uuid == section.groupUuid
                                                        }
                                                        if (group != null) groupMenuFor = group
                                                    },
                                                    onLongClick = {
                                                        val group = groups.firstOrNull {
                                                            it.uuid == section.groupUuid
                                                        }
                                                        if (group != null) groupMenuFor = group
                                                    },
                                                )
                                            } else {
                                                Modifier
                                            },
                                        )
                                        .testTag("ssh-group-header"),
                                ) {
                                    StarveilGroupHeading(
                                        name = section.label,
                                        countText = stringResource(
                                            R.string.ssh_group_count,
                                            section.hosts.size,
                                        ),
                                        a11y = stringResource(
                                            R.string.ssh_group_header,
                                            section.label,
                                            section.hosts.size,
                                        ),
                                    )
                                }
                                Spacer(modifier = Modifier.height(StarveilSpacing.sshHeadingToCard))
                                StarveilCard(
                                    shape = StarveilShapes.sshCard,
                                    modifier = Modifier.testTag("ssh-group-${section.key}"),
                                ) {
                                    section.hosts.forEachIndexed { i, host ->
                                        if (i > 0) StarveilDivider(startInset = StarveilSpacing.cardInset)
                                        HostRow(
                                            host = host,
                                            onClick = { onConnect(host.uuid) },
                                            onEdit = { onOpenEdit(host.uuid) },
                                            onDelete = { pendingDeleteHost = host },
                                            onCopyAddress = {
                                                writeClipboard(context, host.address, "SSH host address")
                                                Toast.makeText(
                                                    context,
                                                    context.getString(R.string.ssh_copied_address),
                                                    Toast.LENGTH_SHORT,
                                                ).show()
                                            },
                                        )
                                    }
                                }
                            }

                            HostListSection.EmptySearch -> Unit
                        }
                    }
                    Spacer(modifier = Modifier.height(StarveilSpacing.md))
                    Text(
                        text = stringResource(R.string.ssh_footnote),
                        style = StarveilType.rowSub,
                        color = StarveilColors.ink2,
                        modifier = Modifier.testTag("ssh-hosts-footnote"),
                    )
                }
            }
            Spacer(modifier = Modifier.height(StarveilSpacing.md))
            StarveilTextAction(
                text = stringResource(R.string.ssh_new_group_title),
                onClick = { newGroupRequested = true },
                modifier = Modifier.testTag("ssh-new-group"),
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.lg))
        }
        StarveilButton(
            text = stringResource(R.string.ssh_add_host),
            onClick = { onOpenEdit(null) },
            confirm = true,
            shape = StarveilShapes.sshButton,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = StarveilSpacing.pageMargin, vertical = StarveilSpacing.md)
                .heightIn(min = StarveilSpacing.buttonHeight)
                .testTag("ssh-add-host"),
        )
        }
    }

    pendingDeleteHost?.let { host ->
        SshConfirmDialog(
            title = stringResource(R.string.ssh_delete_host),
            text = stringResource(R.string.ssh_delete_host_confirm),
            confirmLabel = stringResource(R.string.ssh_delete),
            destructive = true,
            onConfirm = {
                pendingDeleteHost = null
                onDeleteHost(host.uuid)
            },
            onDismiss = { pendingDeleteHost = null },
        )
    }

    groupMenuFor?.let { group ->
        StarveilDialog(
            onDismissRequest = { groupMenuFor = null },
            containerColor = StarveilColors.card,
            shape = StarveilShapes.sshDialog,
            title = { Text(group.name, style = StarveilType.dialogTitle, color = StarveilColors.ink) },
            text = {
                Column {
                    SshValueRow(
                        title = stringResource(R.string.ssh_group_menu_rename),
                        value = null,
                        onClick = {
                            groupMenuFor = null
                            renameGroup = group
                        },
                    )
                    StarveilDivider(startInset = StarveilSpacing.cardInset)
                    SshValueRow(
                        title = stringResource(R.string.ssh_group_menu_delete),
                        value = null,
                        onClick = {
                            groupMenuFor = null
                            deleteGroup = group
                        },
                    )
                }
            },
            confirmButton = {},
            dismissButton = {
                StarveilButton(
                    text = stringResource(R.string.ssh_close),
                    onClick = { groupMenuFor = null },
                    secondary = true,
                    wide = true,
                    shape = StarveilShapes.sshButton,
                    modifier = Modifier.heightIn(min = StarveilSpacing.buttonHeight),
                )
            },
        )
    }

    renameGroup?.let { group ->
        var name by remember(group.uuid) { mutableStateOf(group.name) }
        var error by remember(group.uuid) { mutableStateOf<String?>(null) }
        val requiredMsg = stringResource(R.string.ssh_group_name_required)
        val duplicateMsg = stringResource(R.string.ssh_group_name_duplicate)
        SshPromptDialog(
            title = stringResource(R.string.ssh_rename_group_title),
            label = stringResource(R.string.ssh_group_name_label),
            value = name,
            onValueChange = {
                name = it
                error = null
            },
            error = error,
            confirmLabel = stringResource(R.string.ssh_save),
            onConfirm = {
                val trimmed = name.trim()
                when {
                    trimmed.isEmpty() -> error = requiredMsg
                    groups.any {
                        it.uuid != group.uuid && it.name.equals(trimmed, ignoreCase = true)
                    } -> error = duplicateMsg
                    else -> onRenameGroup(group.uuid, trimmed) { ok ->
                        if (ok) renameGroup = null else error = duplicateMsg
                    }
                }
            },
            onDismiss = { renameGroup = null },
        )
    }

    deleteGroup?.let { group ->
        val count = hosts.count { it.groupUuid == group.uuid }
        SshConfirmDialog(
            title = stringResource(R.string.ssh_group_menu_delete),
            text = stringResource(R.string.ssh_delete_group_confirm, count),
            confirmLabel = stringResource(R.string.ssh_delete),
            destructive = true,
            onConfirm = {
                deleteGroup = null
                onDeleteGroup(group.uuid)
            },
            onDismiss = { deleteGroup = null },
        )
    }

    if (newGroupRequested) {
        var name by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }
        val requiredMsg = stringResource(R.string.ssh_group_name_required)
        val duplicateMsg = stringResource(R.string.ssh_group_name_duplicate)
        SshPromptDialog(
            title = stringResource(R.string.ssh_new_group_title),
            label = stringResource(R.string.ssh_group_name_label),
            value = name,
            onValueChange = {
                name = it
                error = null
            },
            error = error,
            confirmLabel = stringResource(R.string.ssh_save),
            onConfirm = {
                val trimmed = name.trim()
                when {
                    trimmed.isEmpty() -> error = requiredMsg
                    groups.any { it.name.equals(trimmed, ignoreCase = true) } -> error = duplicateMsg
                    else -> onCreateGroup(trimmed) { ok ->
                        if (ok) newGroupRequested = false else error = duplicateMsg
                    }
                }
            },
            onDismiss = { newGroupRequested = false },
        )
    }

    if (restoreSheetOpen) {
        SshRestoreSheet(
            sessions = restoredSessions,
            onRestore = { session ->
                restoreSheetOpen = false
                onRestoreSession(session)
            },
            onAbandon = { session -> abandonTarget = session },
            onDone = { restoreSheetOpen = false },
        )
    }

    abandonTarget?.let { session ->
        SshConfirmDialog(
            title = stringResource(R.string.ssh_abandon),
            text = stringResource(R.string.ssh_restore_abandon_confirm),
            confirmLabel = stringResource(R.string.ssh_abandon),
            destructive = true,
            onConfirm = {
                abandonTarget = null
                onAbandonSession(session.uuid)
            },
            onDismiss = { abandonTarget = null },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HostRow(
    host: SshHostEntity,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onCopyAddress: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = StarveilSpacing.sshRowMinHeight)
                .combinedClickable(
                    role = Role.Button,
                    onClick = onClick,
                    onLongClick = { menuOpen = true },
                )
                .testTag("ssh-host-row-${host.uuid}")
                .padding(horizontal = StarveilSpacing.cardInset, vertical = StarveilSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = host.name,
                    style = StarveilType.rowTitle,
                    color = StarveilColors.ink,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("ssh-host-name-${host.uuid}"),
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.xxs))
                MiddleEllipsisText(
                    text = hostSubtitle(host),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ssh-host-subtitle-${host.uuid}"),
                    textTestTag = "ssh-host-subtitle-text-${host.uuid}",
                )
            }
            Spacer(modifier = Modifier.width(StarveilSpacing.sm))
            InlineChevron(
                size = StarveilSpacing.chevronRowEnd,
                direction = ChevronDirection.Right,
                tint = StarveilColors.ink3,
            )
        }
        StarveilMoreMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            StarveilDropdownMenuItem(
                text = { Text(stringResource(R.string.ssh_menu_edit)) },
                onClick = {
                    menuOpen = false
                    onEdit()
                },
            )
            StarveilDropdownMenuItem(
                text = { Text(stringResource(R.string.ssh_menu_delete)) },
                onClick = {
                    menuOpen = false
                    onDelete()
                },
            )
            StarveilDropdownMenuItem(
                text = { Text(stringResource(R.string.ssh_menu_copy_address)) },
                onClick = {
                    menuOpen = false
                    onCopyAddress()
                },
            )
        }
    }
}

@Composable
internal fun hostSubtitle(host: SshHostEntity): String {
    val route = when (host.route) {
        "split" -> stringResource(R.string.ssh_route_split)
        "node" -> stringResource(
            R.string.ssh_route_node,
            host.nodeName ?: host.nodeServer ?: "",
        )
        else -> stringResource(R.string.ssh_route_direct)
    }
    val time = host.lastConnectedAt?.let {
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(it))
    } ?: stringResource(R.string.ssh_never_connected)
    return stringResource(
        R.string.ssh_host_subtitle,
        host.username,
        host.address,
        route,
        time,
    )
}


@Composable
internal fun SshRestoreSheet(
    sessions: List<SessionUi>,
    onRestore: (SessionUi) -> Unit,
    onAbandon: (SessionUi) -> Unit,
    onDone: () -> Unit,
) {
    StarveilDialog(
        onDismissRequest = onDone,
        containerColor = StarveilColors.card,
        shape = StarveilShapes.sshDialog,
        modifier = Modifier.testTag("ssh-restore-sheet"),
        title = {
            Text(
                text = stringResource(R.string.ssh_restore_sheet_title),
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
                    text = stringResource(R.string.ssh_restore_sheet_body),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                sessions.forEachIndexed { index, session ->
                    if (index > 0) StarveilDivider(startInset = StarveilSpacing.none)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = StarveilSpacing.sm)
                            .testTag("ssh-restore-row-${session.uuid}"),
                    ) {
                        MiddleEllipsisText(
                            text = "${session.hostName} · ${session.username}@${session.hostAddress}",
                            style = StarveilType.rowTitle,
                            color = StarveilColors.ink,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ssh-restore-title-${session.uuid}"),
                            textTestTag = "ssh-restore-title-text-${session.uuid}",
                        )
                        Spacer(modifier = Modifier.height(StarveilSpacing.xxs))
                        MiddleEllipsisText(
                            text = stringResource(
                                R.string.ssh_restore_row_meta,
                                session.username,
                                session.hostAddress,
                                routeLabel(session.route, session.routeSnapshot.nodeName, session.routeSnapshot.nodeServer),
                                sessionStateLabel(session),
                            ),
                            style = StarveilType.rowSub,
                            color = StarveilColors.ink2,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ssh-restore-meta-${session.uuid}"),
                            textTestTag = "ssh-restore-meta-text-${session.uuid}",
                        )
                        Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            StarveilTextAction(
                                text = stringResource(R.string.ssh_restore),
                                onClick = { onRestore(session) },
                                modifier = Modifier.testTag("ssh-restore-do-${session.uuid}"),
                            )
                            StarveilTextAction(
                                text = stringResource(R.string.ssh_abandon),
                                onClick = { onAbandon(session) },
                                color = StarveilColors.errInk,
                                modifier = Modifier.testTag("ssh-restore-abandon-${session.uuid}"),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                StarveilButton(
                    text = stringResource(R.string.ssh_close),
                    onClick = onDone,
                    secondary = true,
                    wide = true,
                    shape = StarveilShapes.sshButton,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = StarveilSpacing.buttonHeight)
                        .testTag("ssh-restore-sheet-close"),
                )
            }
        },
        confirmButton = {},
        dismissButton = {},
    )
}
