package com.justnpcx.starveil.feature.ssh.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justnpcx.starveil.core.ui.components.StarveilButton
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.components.StarveilDivider
import com.justnpcx.starveil.core.ui.components.StarveilSwitch
import com.justnpcx.starveil.core.ui.components.StarveilTextAction
import com.justnpcx.starveil.core.ui.theme.ProvideTerminalTheme
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.theme.TerminalColorsAccess
import com.justnpcx.starveil.feature.ssh.R
import com.justnpcx.starveil.feature.ssh.data.ForwardRuleSaveRequest
import com.justnpcx.starveil.feature.ssh.data.SshForwardRuleEntity
import com.justnpcx.starveil.feature.ssh.forward.ForwardErrors
import com.justnpcx.starveil.feature.ssh.forward.ForwardRuleStatus
import com.justnpcx.starveil.feature.ssh.forward.ForwardRules
import com.justnpcx.starveil.feature.ssh.forward.ForwardRunState
import com.justnpcx.starveil.feature.ssh.prefs.TerminalPrefsStore
import com.justnpcx.starveil.feature.ssh.ui.terminal.TerminalSubpageTopBar

@Composable
fun ForwardScreen(
    onBack: () -> Unit = {},
    viewModel: ForwardViewModel = hiltViewModel(),
    themeViewModel: TerminalThemeViewModel = hiltViewModel(),
) {
    val scheme by themeViewModel.scheme.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    ProvideTerminalTheme(scheme) {
        ForwardScreenContent(
            hostUuid = viewModel.hostUuid,
            state = state,
            onBack = onBack,
            onSave = viewModel::saveRule,
            onToggleEnabled = viewModel::setEnabled,
            onSetBindLan = viewModel::setBindLan,
            onDelete = viewModel::deleteRule,
            onClearError = viewModel::clearError,
        )
    }
}

@Composable
internal fun ForwardScreenContent(
    hostUuid: String,
    state: ForwardUiState,
    onBack: () -> Unit,
    onSave: (ForwardRuleSaveRequest) -> Unit,
    onToggleEnabled: (String, Boolean) -> Unit,
    onSetBindLan: (String, Boolean) -> Unit,
    onDelete: (String) -> Unit,
    onClearError: () -> Unit,
    scheme: String = TerminalPrefsStore.DEFAULT_COLOR,
) {
    val colors = TerminalColorsAccess.current
    var addOpen by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<SshForwardRuleEntity?>(null) }
    var actionRule by remember { mutableStateOf<SshForwardRuleEntity?>(null) }
    var deleteRule by remember { mutableStateOf<SshForwardRuleEntity?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.pageBg)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        Column(modifier = Modifier.fillMaxSize().testTag("ssh-forward-screen")) {
            val title = if (state.hostName.isNotBlank()) {
                stringResource(R.string.ssh_forward_title_host, state.hostName)
            } else {
                stringResource(R.string.ssh_forward_title)
            }
            TerminalSubpageTopBar(
                title = title,
                onBack = onBack,
                backTestTag = "ssh-forward-back",
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = StarveilSpacing.pageMargin),
            ) {
                Spacer(modifier = Modifier.height(StarveilSpacing.secondaryTitleToContent))
                Text(
                    text = stringResource(R.string.ssh_forward_loopback_hint),
                    style = StarveilType.rowSub,
                    color = colors.secondary,
                    modifier = Modifier.testTag("ssh-forward-hint"),
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                StarveilButton(
                    text = stringResource(R.string.ssh_forward_add),
                    onClick = { addOpen = true },
                    confirm = true,
                    wide = true,
                    shape = StarveilShapes.sshButton,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(StarveilSpacing.buttonHeight)
                        .testTag("ssh-forward-add"),
                )
                state.error?.let { error ->
                    Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                    StarveilCard(
                        shape = StarveilShapes.sshCard,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ssh-forward-error"),
                    ) {
                        Row(
                            modifier = Modifier.padding(StarveilSpacing.cardInset),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.ssh_forward_save_failed,
                                ) + " (" + error + ")",
                                style = StarveilType.rowSub,
                                color = StarveilColors.errInk,
                                modifier = Modifier.weight(1f),
                            )
                            StarveilTextAction(
                                text = stringResource(R.string.ssh_close),
                                onClick = onClearError,
                                modifier = Modifier.padding(start = StarveilSpacing.sm),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    if (state.rules.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = StarveilSpacing.lg)
                                .testTag("ssh-forward-empty"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = stringResource(R.string.ssh_forward_empty_title),
                                style = StarveilType.rowTitle,
                                color = colors.fg,
                            )
                            Spacer(modifier = Modifier.height(StarveilSpacing.xxs))
                            Text(
                                text = stringResource(R.string.ssh_forward_empty_body),
                                style = StarveilType.rowSub,
                                color = colors.secondary,
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = StarveilSpacing.readingWidth)
                                .testTag("ssh-forward-list"),
                            verticalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
                        ) {
                            items(state.rules, key = { it.rule.uuid }) { ui ->
                                ForwardRuleCard(
                                    ui = ui,
                                    connected = state.connected,
                                    onClick = { actionRule = ui.rule },
                                    onToggle = { onToggleEnabled(ui.rule.uuid, it) },
                                    onConfirmLan = { onSetBindLan(ui.rule.uuid, true) },
                                    onKeepLoopback = { onSetBindLan(ui.rule.uuid, false) },
                                )
                            }
                            item { Spacer(modifier = Modifier.height(StarveilSpacing.lg)) }
                        }
                    }
                }
            }
        }
    }

    if (addOpen) {
        ForwardEditDialog(
            initial = null,
            onSave = { req ->
                addOpen = false
                onSave(req.copy(hostUuid = hostUuid))
            },
            onDismiss = { addOpen = false },
        )
    }

    editing?.let { rule ->
        ForwardEditDialog(
            initial = rule,
            onSave = { req ->
                editing = null
                onSave(req.copy(hostUuid = hostUuid))
            },
            onDismiss = { editing = null },
        )
    }

    actionRule?.let { rule ->
        AlertDialog(
            onDismissRequest = { actionRule = null },
            containerColor = StarveilColors.card,
            shape = StarveilShapes.sshDialog,
            title = {
                Text(
                    text = forwardTypeLabel(rule.type),
                    style = StarveilType.dialogTitle,
                    color = StarveilColors.ink,
                )
            },
            text = {
                Column {
                    SshValueRow(
                        title = stringResource(R.string.ssh_forward_action_edit),
                        value = null,
                        onClick = {
                            actionRule = null
                            editing = rule
                        },
                        testTag = "ssh-forward-action-edit",
                    )
                    StarveilDivider(startInset = StarveilSpacing.cardInset)
                    SshValueRow(
                        title = stringResource(R.string.ssh_forward_action_delete),
                        value = null,
                        onClick = {
                            actionRule = null
                            deleteRule = rule
                        },
                        testTag = "ssh-forward-action-delete",
                    )
                }
            },
            confirmButton = {},
            dismissButton = {
                StarveilButton(
                    text = stringResource(R.string.ssh_close),
                    onClick = { actionRule = null },
                    secondary = true,
                    wide = true,
                    shape = StarveilShapes.sshButton,
                    modifier = Modifier.height(StarveilSpacing.buttonHeight),
                )
            },
        )
    }

    deleteRule?.let { rule ->
        SshConfirmDialog(
            title = stringResource(R.string.ssh_forward_delete_title),
            text = stringResource(R.string.ssh_forward_delete_body) + "\n" +
                forwardTargetLabel(rule),
            confirmLabel = stringResource(R.string.ssh_delete),
            onConfirm = {
                deleteRule = null
                onDelete(rule.uuid)
            },
            onDismiss = { deleteRule = null },
            destructive = true,
        )
    }
}

@Composable
private fun ForwardRuleCard(
    ui: ForwardRuleUi,
    connected: Boolean,
    onClick: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onConfirmLan: () -> Unit,
    onKeepLoopback: () -> Unit,
) {
    val colors = TerminalColorsAccess.current
    val rule = ui.rule
    StarveilCard(
        shape = StarveilShapes.sshCard,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ssh-forward-rule-${rule.uuid}"),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = StarveilSpacing.sshRowMinHeight)
                    .clickable(onClick = onClick)
                    .padding(horizontal = StarveilSpacing.cardInset, vertical = StarveilSpacing.md)
                    .testTag("ssh-forward-row-${rule.uuid}"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .background(
                                colors.divider,
                                RoundedCornerShape(StarveilSpacing.xs),
                            )
                            .padding(horizontal = StarveilSpacing.xs, vertical = StarveilSpacing.xxs),
                    ) {
                        Text(
                            text = forwardTypeLabel(rule.type),
                            style = StarveilType.rowSub,
                            color = colors.fg,
                            modifier = Modifier.testTag("ssh-forward-type-${rule.uuid}"),
                        )
                    }
                    Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                    Text(
                        text = forwardTargetLabel(rule),
                        style = StarveilType.rowTitle,
                        color = colors.fg,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("ssh-forward-target-${rule.uuid}"),
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.xxs))
                    val status = forwardStatus(rule, ui.status, connected)
                    Text(
                        text = status.text,
                        style = StarveilType.rowSub,
                        color = if (status.error) StarveilColors.errInk else colors.secondary,
                        modifier = Modifier.testTag("ssh-forward-status-${rule.uuid}"),
                    )
                }
                Spacer(modifier = Modifier.width(StarveilSpacing.md))
                StarveilSwitch(
                    checked = rule.enabled == 1,
                    onCheckedChange = onToggle,
                    modifier = Modifier.testTag("ssh-forward-switch-${rule.uuid}"),
                )
            }
            if (rule.bindLan == 1 && rule.bindLanEffective == 0) {
                StarveilDivider(startInset = StarveilSpacing.cardInset)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = StarveilSpacing.cardInset, vertical = StarveilSpacing.sm),
                ) {
                    Text(
                        text = stringResource(R.string.ssh_forward_status_degraded),
                        style = StarveilType.rowSub,
                        color = StarveilColors.errInk,
                        modifier = Modifier.testTag("ssh-forward-degraded-${rule.uuid}"),
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                    Row(horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.md)) {
                        StarveilTextAction(
                            text = stringResource(R.string.ssh_forward_confirm_bind_lan),
                            onClick = onConfirmLan,
                            modifier = Modifier.testTag("ssh-forward-confirm-lan-${rule.uuid}"),
                        )
                        StarveilTextAction(
                            text = stringResource(R.string.ssh_forward_keep_loopback),
                            onClick = onKeepLoopback,
                            modifier = Modifier.testTag("ssh-forward-keep-loopback-${rule.uuid}"),
                        )
                    }
                }
            }
        }
    }
}

private data class ForwardStatusText(val text: String, val error: Boolean)

@Composable
private fun forwardStatus(
    rule: SshForwardRuleEntity,
    status: ForwardRuleStatus?,
    connected: Boolean,
): ForwardStatusText {
    if (rule.enabled != 1) {
        return ForwardStatusText(stringResource(R.string.ssh_forward_status_disabled), false)
    }
    if (!connected) {
        return ForwardStatusText(stringResource(R.string.ssh_forward_status_offline), false)
    }
    return when (status?.state) {
        ForwardRunState.ACTIVE -> {
            val host = status.boundHost ?: ForwardRules.effectiveListenHost(rule)
            val port = status.boundPort ?: rule.listenPort
            ForwardStatusText(
                stringResource(R.string.ssh_forward_status_active, "$host:$port"),
                false,
            )
        }
        ForwardRunState.ERROR -> {
            val listen = "${ForwardRules.effectiveListenHost(rule)}:${rule.listenPort}"
            val text = when (status.errorCode) {
                ForwardErrors.PORT_IN_USE -> stringResource(
                    R.string.ssh_forward_err_port_in_use,
                    listen,
                    forwardTypeLabel(rule.type),
                )
                ForwardErrors.REMOTE_DENIED ->
                    stringResource(R.string.ssh_forward_err_remote_denied)
                else -> stringResource(R.string.ssh_forward_err_failed)
            }
            ForwardStatusText(text, true)
        }
        else -> ForwardStatusText(stringResource(R.string.ssh_forward_status_stopped), false)
    }
}

@Composable
private fun forwardTypeLabel(type: String): String = stringResource(
    when (type) {
        ForwardRules.LOCAL -> R.string.ssh_forward_type_local
        ForwardRules.REMOTE -> R.string.ssh_forward_type_remote
        else -> R.string.ssh_forward_type_dynamic
    },
)

@Composable
private fun forwardTargetLabel(rule: SshForwardRuleEntity): String {
    val host = ForwardRules.effectiveListenHost(rule)
    return if (rule.type == ForwardRules.DYNAMIC) {
        stringResource(R.string.ssh_forward_dynamic_label, host, rule.listenPort)
    } else {
        stringResource(
            R.string.ssh_forward_target_label,
            host,
            rule.listenPort,
            rule.targetAddress.orEmpty(),
            rule.targetPort ?: 0,
        )
    }
}

@Stable
internal class ForwardRuleFormState(initial: SshForwardRuleEntity?) {
    var type by mutableStateOf(initial?.type ?: ForwardRules.LOCAL)
    var listenPort by mutableStateOf(initial?.listenPort?.toString() ?: "")
    var bindLan by mutableStateOf(initial?.bindLan == 1)
    var listenAddress by mutableStateOf(
        initial?.listenAddress?.takeIf { it.isNotBlank() && it != ForwardRules.LOOPBACK }
            ?: ForwardRules.LAN_WILDCARD,
    )
    var targetAddress by mutableStateOf(initial?.targetAddress.orEmpty())
    var targetPort by mutableStateOf(initial?.targetPort?.toString() ?: "")
    var enabled by mutableStateOf(initial?.enabled != 0)
    var error by mutableStateOf<String?>(null)
}

internal enum class ForwardRuleFormError { PORT_INVALID, ADDRESS_INVALID, TARGET_REQUIRED }

internal fun ForwardRuleFormState.toRequest(
    initial: SshForwardRuleEntity?,
): Pair<ForwardRuleFormError?, ForwardRuleSaveRequest?> {
    val port = listenPort.toIntOrNull()
    val addr = if (bindLan) listenAddress.trim() else ForwardRules.LOOPBACK
    val tAddr = targetAddress.trim()
    val tPort = targetPort.toIntOrNull()
    if (port == null || port !in 1..65535) {
        return ForwardRuleFormError.PORT_INVALID to null
    }
    if (bindLan && !ForwardRules.isValidAddress(addr)) {
        return ForwardRuleFormError.ADDRESS_INVALID to null
    }
    if (type != ForwardRules.DYNAMIC && (
        tAddr.isEmpty() || !ForwardRules.isValidAddress(tAddr) ||
            tPort == null || tPort !in 1..65535
        )
    ) {
        return ForwardRuleFormError.TARGET_REQUIRED to null
    }
    val effective = if (initial != null) {
        initial.bindLanEffective == 1 || (initial.bindLan == 0 && bindLan)
    } else {
        bindLan
    }
    return null to ForwardRuleSaveRequest(
        uuid = initial?.uuid,
        hostUuid = "",
        type = type,
        listenAddress = addr,
        listenPort = port,
        targetAddress = if (type == ForwardRules.DYNAMIC) null else tAddr,
        targetPort = if (type == ForwardRules.DYNAMIC) null else tPort,
        enabled = enabled,
        bindLanIntent = bindLan,
        bindLanEffective = effective,
    )
}

@Composable
internal fun ForwardEditDialog(
    initial: SshForwardRuleEntity?,
    onSave: (ForwardRuleSaveRequest) -> Unit,
    onDismiss: () -> Unit,
) {
    val form = remember(initial?.uuid) { ForwardRuleFormState(initial) }
    val portInvalid = stringResource(R.string.ssh_forward_port_invalid)
    val addressInvalid = stringResource(R.string.ssh_forward_address_invalid)
    val targetRequired = stringResource(R.string.ssh_forward_target_required)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StarveilColors.card,
        shape = StarveilShapes.sshDialog,
        modifier = Modifier.testTag("ssh-forward-edit-dialog"),
        title = {
            Text(
                text = stringResource(
                    if (initial == null) R.string.ssh_forward_new_title
                    else R.string.ssh_forward_edit_title,
                ),
                style = StarveilType.dialogTitle,
                color = StarveilColors.ink,
            )
        },
        text = {
            ForwardRuleFormBody(
                form = form,
                portInvalid = portInvalid,
                addressInvalid = addressInvalid,
                targetRequired = targetRequired,
            )
        },
        confirmButton = {
            StarveilButton(
                text = stringResource(R.string.ssh_save),
                onClick = {
                    val (failure, request) = form.toRequest(initial)
                    form.error = when (failure) {
                        ForwardRuleFormError.PORT_INVALID -> portInvalid
                        ForwardRuleFormError.ADDRESS_INVALID -> addressInvalid
                        ForwardRuleFormError.TARGET_REQUIRED -> targetRequired
                        null -> null
                    }
                    if (request != null) onSave(request)
                },
                confirm = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier
                    .height(StarveilSpacing.buttonHeight)
                    .testTag("ssh-forward-save"),
            )
        },
        dismissButton = {
            StarveilButton(
                text = stringResource(R.string.ssh_cancel),
                onClick = onDismiss,
                secondary = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier
                    .height(StarveilSpacing.buttonHeight)
                    .testTag("ssh-forward-cancel"),
            )
        },
    )
}

@Composable
internal fun ForwardRuleFormBody(
    form: ForwardRuleFormState,
    portInvalid: String,
    addressInvalid: String,
    targetRequired: String,
) {
    val colors = TerminalColorsAccess.current
    Column(
        modifier = Modifier
            .heightIn(max = StarveilSpacing.sshDialogScrollMaxHeight)
            .verticalScroll(rememberScrollState()),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.xs),
        ) {
            listOf(
                ForwardRules.LOCAL to "ssh-forward-type-local",
                ForwardRules.REMOTE to "ssh-forward-type-remote",
                ForwardRules.DYNAMIC to "ssh-forward-type-dynamic",
            ).forEach { (value, tag) ->
                val selected = form.type == value
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = StarveilSpacing.touchTarget)
                        .clip(StarveilShapes.sshButton)
                        .background(if (selected) colors.accent else colors.card)
                        .clickable {
                            form.type = value
                            form.error = null
                        }
                        .padding(horizontal = StarveilSpacing.xs, vertical = StarveilSpacing.xs)
                        .testTag(tag),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = forwardTypeLabel(value),
                        style = StarveilType.rowSub,
                        color = if (selected) StarveilColors.onAccent else colors.fg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(StarveilSpacing.md))
        SshField(
            value = form.listenPort,
            onValueChange = {
                form.listenPort = it.filter { ch -> ch.isDigit() }.take(5)
                form.error = null
            },
            label = stringResource(R.string.ssh_forward_listen_port),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            testTag = "ssh-forward-listen-port",
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.md))
        SshField(
            value = if (form.bindLan) form.listenAddress else ForwardRules.LOOPBACK,
            onValueChange = {
                form.listenAddress = it
                form.error = null
            },
            label = stringResource(R.string.ssh_forward_listen_address),
            placeholder = stringResource(R.string.ssh_forward_listen_address_loopback),
            enabled = form.bindLan,
            testTag = "ssh-forward-listen-address",
        )
        if (form.type == ForwardRules.DYNAMIC) {
            Spacer(modifier = Modifier.height(StarveilSpacing.md))
            Text(
                text = stringResource(R.string.ssh_forward_dynamic_target_hint),
                style = StarveilType.rowSub,
                color = StarveilColors.ink2,
                modifier = Modifier.testTag("ssh-forward-dynamic-hint"),
            )
        } else {
            Spacer(modifier = Modifier.height(StarveilSpacing.md))
            SshField(
                value = form.targetAddress,
                onValueChange = {
                    form.targetAddress = it
                    form.error = null
                },
                label = stringResource(R.string.ssh_forward_target_address),
                testTag = "ssh-forward-target-address",
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.md))
            SshField(
                value = form.targetPort,
                onValueChange = {
                    form.targetPort = it.filter { ch -> ch.isDigit() }.take(5)
                    form.error = null
                },
                label = stringResource(R.string.ssh_forward_target_port),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                testTag = "ssh-forward-target-port",
            )
        }
        Spacer(modifier = Modifier.height(StarveilSpacing.sm))
        SshSwitchRow(
            title = stringResource(R.string.ssh_forward_bind_lan),
            subtitle = stringResource(R.string.ssh_forward_bind_lan_warning),
            checked = form.bindLan,
            onCheckedChange = {
                form.bindLan = it
                form.error = null
            },
            testTag = "ssh-forward-bind-lan",
        )
        SshSwitchRow(
            title = stringResource(R.string.ssh_forward_enabled),
            subtitle = stringResource(R.string.ssh_forward_enabled_sub),
            checked = form.enabled,
            onCheckedChange = { form.enabled = it },
            testTag = "ssh-forward-enabled",
        )
        form.error?.let { message ->
            Spacer(modifier = Modifier.height(StarveilSpacing.sm))
            Text(
                text = message,
                style = StarveilType.rowSub,
                color = StarveilColors.errInk,
                modifier = Modifier.testTag("ssh-forward-dialog-error"),
            )
        }
    }
}
