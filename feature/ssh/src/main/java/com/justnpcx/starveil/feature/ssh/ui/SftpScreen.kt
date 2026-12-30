package com.justnpcx.starveil.feature.ssh.ui

import com.justnpcx.starveil.core.ui.components.StarveilDialog

import android.content.ActivityNotFoundException
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justnpcx.starveil.core.ui.components.StarveilButton
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.components.StarveilEmptyState
import com.justnpcx.starveil.core.ui.components.StarveilDivider
import com.justnpcx.starveil.core.ui.components.StarveilSwitch
import com.justnpcx.starveil.core.ui.components.StarveilIconAction
import com.justnpcx.starveil.core.ui.components.StarveilSnackbarHost
import com.justnpcx.starveil.core.ui.components.StarveilTextAction
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.ProvideTerminalTheme
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.theme.TerminalColorsAccess
import com.justnpcx.starveil.feature.ssh.R
import com.justnpcx.starveil.feature.ssh.prefs.TerminalPrefsStore
import com.justnpcx.starveil.feature.ssh.sftp.SftpEntry
import com.justnpcx.starveil.feature.ssh.sftp.SftpErrorKind
import com.justnpcx.starveil.feature.ssh.sftp.SftpException
import com.justnpcx.starveil.feature.ssh.sftp.SftpPaths
import com.justnpcx.starveil.feature.ssh.ui.terminal.TerminalSubpageTopBar
import java.time.ZoneId
import com.justnpcx.starveil.core.ui.components.InlineChevron
import com.justnpcx.starveil.core.ui.components.ChevronDirection

@Composable
fun SftpScreen(
    onBack: () -> Unit = {},
    viewModel: SftpViewModel = hiltViewModel(),
    themeViewModel: TerminalThemeViewModel = hiltViewModel(),
) {
    val scheme by themeViewModel.scheme.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.notices.collect { notice ->
            val res = when (notice) {
                SftpNotice.UPLOAD_DONE -> R.string.ssh_sftp_notice_upload_done
                SftpNotice.DOWNLOAD_DONE -> R.string.ssh_sftp_notice_download_done
                SftpNotice.CANCELLED -> R.string.ssh_sftp_notice_cancelled
                SftpNotice.DELETED -> R.string.ssh_sftp_notice_deleted
                SftpNotice.RENAMED -> R.string.ssh_sftp_notice_renamed
                SftpNotice.MKDIR_DONE -> R.string.ssh_sftp_notice_mkdir
            }
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(context.getString(res))
        }
    }

    ProvideTerminalTheme(scheme) {
        SftpScreenContent(
            state = state,
            onBack = onBack,
            onRetry = viewModel::retry,
            onEnter = viewModel::enter,
            onNavigate = viewModel::navigateTo,
            onUp = viewModel::up,
            onToggleHidden = viewModel::toggleHidden,
            onUpload = { uris -> viewModel.upload(uris) },
            onDownload = { uri, entry -> viewModel.downloadTo(uri, entry) },
            onMkdir = viewModel::mkdir,
            onRename = viewModel::rename,
            onDelete = viewModel::delete,
            onCancelTransfer = viewModel::cancelTransfer,
            onConfirmOverwrite = viewModel::confirmOverwrite,
            onDismissError = viewModel::dismissActionError,
            snackbarHostState = snackbar,
        )
    }
}

@Composable
internal fun SftpScreenContent(
    state: SftpUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onEnter: (SftpEntry) -> Unit,
    onNavigate: (String) -> Unit,
    onUp: () -> Unit,
    onToggleHidden: () -> Unit,
    onUpload: (List<Uri>) -> Unit,
    onDownload: (Uri, SftpEntry) -> Unit,
    onMkdir: (String) -> Unit,
    onRename: (SftpEntry, String) -> Unit,
    onDelete: (SftpEntry) -> Unit,
    onCancelTransfer: () -> Unit,
    onConfirmOverwrite: (Boolean) -> Unit,
    onDismissError: () -> Unit,
    scheme: String = TerminalPrefsStore.DEFAULT_COLOR,
    snackbarHostState: SnackbarHostState? = null,
) {
    val colors = TerminalColorsAccess.current
    val context = LocalContext.current
    val snackbar = snackbarHostState ?: remember { SnackbarHostState() }
    var actionEntry by remember { mutableStateOf<SftpEntry?>(null) }
    var deleteEntry by remember { mutableStateOf<SftpEntry?>(null) }
    var renameEntry by remember { mutableStateOf<SftpEntry?>(null) }
    var newFolderOpen by remember { mutableStateOf(false) }
    var pendingDownload by remember { mutableStateOf<SftpEntry?>(null) }
    val listState = rememberLazyListState()
    LaunchedEffect(state.path) { listState.scrollToItem(0) }
    val crumbScroll = rememberScrollState()
    LaunchedEffect(state.path) {
        // J3: after the new breadcrumb row is laid out, bring the current
        // directory (the last crumb) into view.
        var lastMax = -1
        while (true) {
            withFrameNanos { }
            val max = crumbScroll.maxValue
            if (max == lastMax) break
            lastMax = max
        }
        if (crumbScroll.maxValue > 0) {
            crumbScroll.animateScrollTo(crumbScroll.maxValue)
        }
    }

    val uploadLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) onUpload(uris)
    }
    val downloadLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri: Uri? ->
        val entry = pendingDownload
        pendingDownload = null
        if (uri != null && entry != null) onDownload(uri, entry)
    }

    fun launchUpload() {
        try {
            uploadLauncher.launch(arrayOf("*/*"))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, R.string.ssh_file_picker_unavailable, Toast.LENGTH_SHORT).show()
        }
    }

    fun launchDownload(entry: SftpEntry) {
        pendingDownload = entry
        try {
            downloadLauncher.launch(entry.name)
        } catch (e: ActivityNotFoundException) {
            pendingDownload = null
            Toast.makeText(context, R.string.ssh_file_picker_unavailable, Toast.LENGTH_SHORT).show()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.pageBg)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        Column(modifier = Modifier.fillMaxSize().testTag("ssh-sftp-screen")) {
            val title = if (state.hostName.isNotBlank()) {
                stringResource(R.string.ssh_sftp_title_host, state.hostName)
            } else {
                stringResource(R.string.ssh_sftp_title)
            }
            TerminalSubpageTopBar(
                title = title,
                onBack = onBack,
                backTestTag = "ssh-sftp-back",
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = StarveilSpacing.pageMargin),
            ) {
                Spacer(modifier = Modifier.height(StarveilSpacing.secondaryTitleToContent))
                // Breadcrumb: clickable segments, current path at the end.
                val crumbs = SftpPaths.breadcrumbs(state.path)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(crumbScroll)
                        .testTag("ssh-sftp-breadcrumb"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    crumbs.forEachIndexed { index, crumb ->
                        if (index > 0) {
                            InlineChevron(
                                size = StarveilSpacing.chevronInline,
                                direction = ChevronDirection.Right,
                                tint = colors.secondary,
                                textSize = StarveilType.rowSub.fontSize,
                                modifier = Modifier
                                    .padding(horizontal = StarveilSpacing.xs)
                                    .alignByBaseline(),
                            )
                        }
                        val isCurrent = index == crumbs.lastIndex
                        Text(
                            text = crumb.label,
                            style = StarveilType.rowSub,
                            color = if (isCurrent) colors.fg else colors.secondary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .clip(RoundedCornerShape(StarveilSpacing.xs))
                                .clickable(enabled = !isCurrent) { onNavigate(crumb.path) }
                                .padding(horizontal = StarveilSpacing.xs, vertical = StarveilSpacing.sm)
                                .alignByBaseline()
                                .testTag("ssh-sftp-crumb-$index"),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.md),
                ) {
                    StarveilButton(
                        text = stringResource(R.string.ssh_sftp_upload),
                        onClick = { launchUpload() },
                        confirm = true,
                        wide = true,
                        enabled = state.connected && state.transfer == null,
                        shape = StarveilShapes.sshButton,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = StarveilSpacing.buttonHeight)
                            .testTag("ssh-sftp-upload"),
                    )
                    StarveilButton(
                        text = stringResource(R.string.ssh_sftp_new_folder),
                        onClick = { newFolderOpen = true },
                        secondary = true,
                        wide = true,
                        enabled = state.connected && state.transfer == null,
                        shape = StarveilShapes.sshButton,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = StarveilSpacing.buttonHeight)
                            .testTag("ssh-sftp-mkdir"),
                    )
                }
                Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = StarveilSpacing.touchTarget)
                        .clickable(onClick = onToggleHidden)
                        .testTag("ssh-sftp-hidden-row"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.ssh_sftp_hidden),
                        style = StarveilType.rowSub,
                        color = colors.fg,
                        modifier = Modifier.weight(1f),
                    )
                    StarveilSwitch(
                        checked = state.showHidden,
                        onCheckedChange = null,
                        modifier = Modifier.testTag("ssh-sftp-hidden-switch"),
                    )
                }
                if (state.transfer != null) {
                    val t = state.transfer
                    StarveilCard(
                        shape = StarveilShapes.sshCard,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = StarveilSpacing.xs)
                            .testTag("ssh-sftp-transfer"),
                    ) {
                        Column(modifier = Modifier.padding(StarveilSpacing.cardInset)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = stringResource(
                                        if (t.upload) R.string.ssh_sftp_transfer_upload_title
                                        else R.string.ssh_sftp_transfer_download_title,
                                        t.fileName,
                                    ),
                                    style = StarveilType.rowTitle,
                                    color = colors.fg,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (t.fileCount > 1) {
                                    Text(
                                        text = stringResource(
                                            R.string.ssh_sftp_transfer_files,
                                            t.fileIndex,
                                            t.fileCount,
                                        ),
                                        style = StarveilType.rowSub,
                                        color = colors.secondary,
                                        modifier = Modifier.padding(start = StarveilSpacing.sm),
                                    )
                                }
                                StarveilTextAction(
                                    text = stringResource(R.string.ssh_sftp_cancel),
                                    onClick = onCancelTransfer,
                                    modifier = Modifier
                                        .padding(start = StarveilSpacing.sm)
                                        .testTag("ssh-sftp-cancel"),
                                )
                            }
                            Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                            if (t.percent != null) {
                                LinearProgressIndicator(
                                    progress = { t.percent / 100f },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(StarveilSpacing.xs)
                                        .clip(StarveilShapes.chip),
                                    color = colors.accent,
                                    trackColor = colors.divider,
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(StarveilSpacing.xs)
                                        .clip(StarveilShapes.chip),
                                    color = colors.accent,
                                    trackColor = colors.divider,
                                )
                            }
                            Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                            val progressText = if (t.total != null && t.percent != null) {
                                stringResource(
                                    R.string.ssh_notification_transfer_text,
                                    SftpPaths.formatBytes(t.done),
                                    SftpPaths.formatBytes(t.total),
                                    t.percent,
                                )
                            } else {
                                SftpPaths.formatBytes(t.done)
                            }
                            Text(
                                text = progressText,
                                style = StarveilType.rowSub,
                                color = colors.secondary,
                                modifier = Modifier.testTag("ssh-sftp-transfer-text"),
                            )
                        }
                    }
                }
                state.actionError?.let { error ->
                    StarveilCard(
                        shape = StarveilShapes.sshCard,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = StarveilSpacing.xs)
                            .testTag("ssh-sftp-error"),
                    ) {
                        Row(
                            modifier = Modifier.padding(StarveilSpacing.cardInset),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = sftpErrorText(error),
                                style = StarveilType.rowSub,
                                color = StarveilColors.errInk,
                                modifier = Modifier.weight(1f),
                            )
                            StarveilTextAction(
                                text = stringResource(R.string.ssh_close),
                                onClick = onDismissError,
                                modifier = Modifier.padding(start = StarveilSpacing.sm),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        state.listError != null -> {
                            Box(modifier = Modifier.align(Alignment.Center)) {
                                SftpListError(
                                    error = state.listError,
                                    onRetry = onRetry,
                                )
                            }
                        }
                        state.loading && state.entries.isEmpty() -> {
                            Text(
                                text = stringResource(R.string.ssh_sftp_loading),
                                style = StarveilType.rowSub,
                                color = colors.secondary,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .testTag("ssh-sftp-loading"),
                            )
                        }
                        state.entries.isEmpty() -> {
                            StarveilEmptyState(
                                icon = StarveilIcons.List,
                                title = stringResource(R.string.ssh_sftp_empty_title),
                                body = stringResource(R.string.ssh_sftp_empty_body),
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .testTag("ssh-sftp-empty"),
                            )
                        }
                        else -> {
                            StarveilCard(
                                shape = StarveilShapes.sshCard,
                                modifier = Modifier.fillMaxWidth().heightIn(max = StarveilSpacing.readingWidth),
                            ) {
                                LazyColumn(
                                    state = listState,
                                    modifier = Modifier.fillMaxWidth().testTag("ssh-sftp-list"),
                                ) {
                                    items(state.entries, key = { it.name }) { entry ->
                                        SftpEntryRow(
                                            entry = entry,
                                            onClick = {
                                                if (entry.isDirectory) onEnter(entry)
                                                else actionEntry = entry
                                            },
                                            onAction = { actionEntry = entry },
                                        )
                                        if (entry != state.entries.last()) {
                                            StarveilDivider(startInset = StarveilSpacing.cardInset)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        StarveilSnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = StarveilSpacing.navContentInset)
                .testTag("ssh-sftp-snackbar"),
        )
    }

    state.overwritePrompt?.let { prompt ->
        SshConfirmDialog(
            title = stringResource(R.string.ssh_sftp_overwrite_title),
            text = stringResource(R.string.ssh_sftp_overwrite_body, prompt.remotePath),
            confirmLabel = stringResource(R.string.ssh_sftp_overwrite_confirm),
            onConfirm = { onConfirmOverwrite(true) },
            onDismiss = { onConfirmOverwrite(false) },
            destructive = true,
        )
    }

    actionEntry?.let { entry ->
        StarveilDialog(
            onDismissRequest = { actionEntry = null },
            containerColor = StarveilColors.card,
            shape = StarveilShapes.sshDialog,
            title = {
                Text(
                    text = entry.name,
                    style = StarveilType.dialogTitle,
                    color = StarveilColors.ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            text = {
                Column {
                    if (entry.isDirectory) {
                        SshValueRow(
                            title = stringResource(R.string.ssh_sftp_action_open),
                            value = null,
                            onClick = {
                                actionEntry = null
                                onEnter(entry)
                            },
                            testTag = "ssh-sftp-action-open",
                        )
                        StarveilDivider(startInset = StarveilSpacing.cardInset)
                    } else {
                        SshValueRow(
                            title = stringResource(R.string.ssh_sftp_action_download),
                            value = null,
                            onClick = {
                                actionEntry = null
                                launchDownload(entry)
                            },
                            testTag = "ssh-sftp-action-download",
                        )
                        StarveilDivider(startInset = StarveilSpacing.cardInset)
                    }
                    SshValueRow(
                        title = stringResource(R.string.ssh_sftp_action_rename),
                        value = null,
                        onClick = {
                            actionEntry = null
                            renameEntry = entry
                        },
                        testTag = "ssh-sftp-action-rename",
                    )
                    StarveilDivider(startInset = StarveilSpacing.cardInset)
                    SshValueRow(
                        title = stringResource(R.string.ssh_sftp_action_delete),
                        value = null,
                        onClick = {
                            actionEntry = null
                            deleteEntry = entry
                        },
                        testTag = "ssh-sftp-action-delete",
                    )
                }
            },
            confirmButton = {},
            dismissButton = {
                StarveilButton(
                    text = stringResource(R.string.ssh_close),
                    onClick = { actionEntry = null },
                    secondary = true,
                    wide = true,
                    shape = StarveilShapes.sshButton,
                    modifier = Modifier.heightIn(min = StarveilSpacing.buttonHeight),
                )
            },
        )
    }

    if (newFolderOpen) {
        var name by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }
        val invalidMsg = stringResource(R.string.ssh_sftp_name_invalid)
        SshPromptDialog(
            title = stringResource(R.string.ssh_sftp_new_folder_title),
            label = stringResource(R.string.ssh_sftp_name_label),
            value = name,
            onValueChange = {
                name = it
                error = null
            },
            error = error,
            confirmLabel = stringResource(R.string.ssh_save),
            onConfirm = {
                if (!SftpPaths.isValidName(name)) {
                    error = invalidMsg
                } else {
                    newFolderOpen = false
                    onMkdir(name)
                }
            },
            onDismiss = { newFolderOpen = false },
        )
    }

    renameEntry?.let { entry ->
        var name by remember(entry.name) { mutableStateOf(renameInitialName(entry)) }
        var error by remember(entry.name) { mutableStateOf<String?>(null) }
        val invalidMsg = stringResource(R.string.ssh_sftp_name_invalid)
        SshPromptDialog(
            title = stringResource(R.string.ssh_sftp_rename_title),
            label = stringResource(R.string.ssh_sftp_name_label),
            value = name,
            onValueChange = {
                name = it
                error = null
            },
            error = error,
            confirmLabel = stringResource(R.string.ssh_save),
            onConfirm = {
                if (!SftpPaths.isValidName(name)) {
                    error = invalidMsg
                } else {
                    renameEntry = null
                    onRename(entry, name)
                }
            },
            onDismiss = { renameEntry = null },
        )
    }

    deleteEntry?.let { entry ->
        val path = SftpPaths.join(state.path, entry.name)
        SshConfirmDialog(
            title = stringResource(R.string.ssh_sftp_delete_title),
            text = stringResource(
                if (entry.isDirectory) R.string.ssh_sftp_delete_dir_body
                else R.string.ssh_sftp_delete_file_body,
                path,
            ),
            confirmLabel = stringResource(R.string.ssh_delete),
            onConfirm = {
                deleteEntry = null
                onDelete(entry)
            },
            onDismiss = { deleteEntry = null },
            destructive = true,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
/** H2: the rename prompt starts from the current entry name. */
internal fun renameInitialName(entry: SftpEntry): String = entry.name

@Composable
private fun SftpEntryRow(
    entry: SftpEntry,
    onClick: () -> Unit,
    onAction: () -> Unit,
) {
    val colors = TerminalColorsAccess.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = StarveilSpacing.sshRowMinHeight)
            .combinedClickable(onClick = onClick, onLongClick = onAction)
            .padding(start = StarveilSpacing.cardInset, top = StarveilSpacing.md, bottom = StarveilSpacing.md)
            .testTag("ssh-sftp-entry-${entry.name}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.name,
                style = StarveilType.rowTitle,
                color = colors.fg,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("ssh-sftp-entry-name-${entry.name}"),
            )
            val mtime = SftpPaths.formatMtime(entry.mtimeSeconds, ZoneId.systemDefault())
            val meta = if (entry.isDirectory) {
                if (mtime.isNotEmpty()) {
                    stringResource(R.string.ssh_sftp_dir_meta, mtime)
                } else {
                    stringResource(R.string.ssh_sftp_dir_label)
                }
            } else {
                val sizeText = SftpPaths.formatBytes(entry.size ?: 0L)
                if (mtime.isNotEmpty()) {
                    stringResource(R.string.ssh_sftp_file_meta, sizeText, mtime)
                } else {
                    sizeText
                }
            }
            Spacer(modifier = Modifier.height(StarveilSpacing.xxs))
            Text(
                text = meta,
                style = StarveilType.rowSub,
                color = colors.secondary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (entry.isDirectory) {
            InlineChevron(
                size = StarveilSpacing.chevronRowEnd,
                direction = ChevronDirection.Right,
                tint = colors.secondary,
                modifier = Modifier.padding(start = StarveilSpacing.sm),
            )
        }
        StarveilIconAction(
            icon = StarveilIcons.More,
            contentDescription = stringResource(R.string.ssh_sftp_actions),
            onClick = onAction,
            tint = colors.fg,
            modifier = Modifier
                .padding(start = StarveilSpacing.xxs)
                .testTag("ssh-sftp-action-${entry.name}"),
        )
    }
}

@Composable
private fun SftpListError(
    error: SftpException,
    onRetry: () -> Unit,
) {
    val colors = TerminalColorsAccess.current
    Column(
        modifier = Modifier
            .padding(horizontal = StarveilSpacing.lg)
            .testTag("ssh-sftp-list-error"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (error.kind == SftpErrorKind.DISCONNECTED) {
            Text(
                text = stringResource(R.string.ssh_sftp_disconnected_title),
                style = StarveilType.rowTitle,
                color = colors.fg,
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.xxs))
            Text(
                text = stringResource(R.string.ssh_sftp_disconnected_body),
                style = StarveilType.rowSub,
                color = colors.secondary,
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.md))
            StarveilButton(
                text = stringResource(R.string.ssh_sftp_retry),
                onClick = onRetry,
                secondary = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier.heightIn(min = StarveilSpacing.buttonHeight).testTag("ssh-sftp-retry"),
            )
        } else {
            Text(
                text = sftpErrorText(error),
                style = StarveilType.rowSub,
                color = StarveilColors.errInk,
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.md))
            StarveilButton(
                text = stringResource(R.string.ssh_sftp_retry),
                onClick = onRetry,
                secondary = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier.heightIn(min = StarveilSpacing.buttonHeight).testTag("ssh-sftp-retry"),
            )
        }
    }
}

@Composable
internal fun sftpErrorText(error: SftpException): String {
    val path = error.path ?: error.detail ?: ""
    return when (error.kind) {
        SftpErrorKind.PERMISSION_DENIED ->
            stringResource(R.string.ssh_sftp_err_permission, path)
        SftpErrorKind.NO_SUCH_FILE ->
            stringResource(R.string.ssh_sftp_err_no_such, path)
        SftpErrorKind.NOT_A_DIRECTORY ->
            stringResource(R.string.ssh_sftp_err_not_dir, path)
        SftpErrorKind.ALREADY_EXISTS ->
            stringResource(R.string.ssh_sftp_err_exists, path)
        SftpErrorKind.NOT_EMPTY ->
            stringResource(R.string.ssh_sftp_err_not_empty, path)
        SftpErrorKind.INVALID_NAME ->
            stringResource(R.string.ssh_sftp_err_invalid_name, path)
        SftpErrorKind.CONNECTION_LOST, SftpErrorKind.DISCONNECTED ->
            stringResource(R.string.ssh_sftp_err_disconnected)
        SftpErrorKind.PROTOCOL ->
            stringResource(R.string.ssh_sftp_err_protocol, path)
        SftpErrorKind.IO ->
            stringResource(R.string.ssh_sftp_err_io, path)
        SftpErrorKind.UNSUPPORTED ->
            stringResource(R.string.ssh_sftp_err_unsupported, path)
        SftpErrorKind.UNKNOWN ->
            stringResource(R.string.ssh_sftp_err_unknown, path)
    }
}
