package com.justnpcx.starveil.feature.ssh.ui

import com.justnpcx.starveil.core.ui.components.StarveilDialog

import android.app.Activity
import android.app.KeyguardManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardOptions as ComposeKeyboardOptions
import com.justnpcx.starveil.core.model.SshKsMode
import com.justnpcx.starveil.core.ui.components.StarveilButton
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.components.StarveilDivider
import com.justnpcx.starveil.core.ui.components.StarveilRadioRow
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.util.writeClipboard
import com.justnpcx.starveil.feature.ssh.R
import com.justnpcx.starveil.feature.ssh.connect.AuthFailure
import com.justnpcx.starveil.feature.ssh.connect.BlockAction
import com.justnpcx.starveil.feature.ssh.connect.BlockReason
import com.justnpcx.starveil.feature.ssh.connect.DnsMode
import com.justnpcx.starveil.feature.ssh.connect.HostKeyPin
import com.justnpcx.starveil.feature.ssh.connect.HostKeyTrust
import com.justnpcx.starveil.feature.ssh.connect.KbdAnswer
import com.justnpcx.starveil.feature.ssh.connect.KbdRound
import com.justnpcx.starveil.feature.ssh.connect.KeyBlockReason
import com.justnpcx.starveil.feature.ssh.connect.ManualPasswordReason
import com.justnpcx.starveil.feature.ssh.connect.PassphraseCacheTier
import com.justnpcx.starveil.feature.ssh.connect.ReconnectChangeReason
import com.justnpcx.starveil.feature.ssh.connect.RouteDecision
import com.justnpcx.starveil.feature.ssh.connect.RouteSnapshot
import com.justnpcx.starveil.feature.ssh.connect.SshRoute
import com.justnpcx.starveil.feature.ssh.connect.TrustSource
import com.justnpcx.starveil.feature.ssh.data.SshKnownHostHistoryEntity
import com.justnpcx.starveil.feature.ssh.session.InteractionRequest
import com.justnpcx.starveil.feature.ssh.session.InteractionResponse
import java.text.DateFormat
import java.util.Date

// --------------------------------------------------------------- label helpers

@Composable
internal fun routeLabel(route: SshRoute, nodeName: String? = null, nodeServer: String? = null): String =
    when (route) {
        SshRoute.DIRECT -> stringResource(R.string.ssh_route_direct)
        SshRoute.SPLIT -> stringResource(R.string.ssh_route_split)
        SshRoute.NODE -> stringResource(R.string.ssh_route_node, nodeName ?: nodeServer ?: "")
    }

@Composable
internal fun snapshotLabel(snapshot: RouteSnapshot): String =
    routeLabel(snapshot.route, snapshot.nodeName, snapshot.nodeServer)

@Composable
internal fun ksLabel(mode: SshKsMode): String = when (mode) {
    SshKsMode.Off -> stringResource(R.string.ssh_ks_off)
    SshKsMode.BlockWhenDisconnected -> stringResource(R.string.ssh_ks_block)
    SshKsMode.AlwaysBlock -> stringResource(R.string.ssh_ks_always)
}

@Composable
internal fun loginKindLabel(raw: String): String = when (raw) {
    "password" -> stringResource(R.string.ssh_login_password)
    "password_2fa" -> stringResource(R.string.ssh_login_password_2fa)
    else -> stringResource(R.string.ssh_login_key, "")
}

@Composable
private fun trustSourceLabel(source: TrustSource): String = when (source) {
    TrustSource.LOCAL -> stringResource(R.string.ssh_trust_source_local)
    TrustSource.SYNC -> stringResource(R.string.ssh_trust_source_sync)
    TrustSource.SYNC_CONFIRMED -> stringResource(R.string.ssh_trust_source_sync_confirmed)
}

internal fun formatDateTime(ms: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(ms))

internal fun formatTime(ms: Long): String =
    DateFormat.getTimeInstance(DateFormat.MEDIUM).format(Date(ms))

/** Shows which hop a per-hop interaction belongs to (jump chains only). */
@Composable
private fun HopBadge(hopIndex: Int?, hopName: String?) {
    if (hopIndex == null) return
    Text(
        text = stringResource(R.string.ssh_jump_hop_order, hopIndex, hopName ?: ""),
        style = StarveilType.rowSub,
        color = StarveilColors.ink,
        modifier = Modifier.testTag("ssh-hop-badge"),
    )
    Spacer(modifier = Modifier.height(StarveilSpacing.xs))
}

// ------------------------------------------------------------------ host host

@Composable
internal fun SshInteractionDialog(
    request: InteractionRequest,
    onResolve: (InteractionResponse) -> Unit,
    onDismiss: () -> Unit,
) {
    when (request) {
        is InteractionRequest.RouteBlocked -> RouteBlockedDialog(request, onResolve, onDismiss)
        is InteractionRequest.RouteOrKsChanged -> RouteOrKsChangedDialog(request, onResolve, onDismiss)
        is InteractionRequest.ManualPassword -> ManualPasswordDialog(request, onResolve, onDismiss)
        is InteractionRequest.PassphraseUnlock -> PassphraseDialog(request, onResolve, onDismiss)
        is InteractionRequest.KeyBiometric -> KeyBiometricDialog(request, onResolve, onDismiss)
        is InteractionRequest.KeyboardInteractive -> KbdDialog(request, onResolve, onDismiss)
        is InteractionRequest.HostKeyFirstUse -> HostKeyFirstUseDialog(request, onResolve, onDismiss)
        is InteractionRequest.HostKeySyncConfirm -> HostKeySyncConfirmDialog(request, onResolve, onDismiss)
        is InteractionRequest.HostKeyMismatch -> Unit // full page, not a dialog
    }
}

@Composable
private fun RouteBlockedDialog(
    request: InteractionRequest.RouteBlocked,
    onResolve: (InteractionResponse) -> Unit,
    onDismiss: () -> Unit,
) {
    val decision = request.decision
    val dns = if (decision.route == SshRoute.DIRECT) {
        stringResource(R.string.ssh_preflight_dns_local)
    } else {
        stringResource(R.string.ssh_preflight_dns_remote)
    }
    val reason = blockReasonLabel(decision.reason)
    StarveilDialog(
        onDismissRequest = onDismiss,
        containerColor = StarveilColors.card,
        shape = StarveilShapes.sshDialog,
        modifier = Modifier.testTag("ssh-route-blocked-dialog"),
        title = { Text(stringResource(R.string.ssh_block_title), style = StarveilType.dialogTitle, color = StarveilColors.ink) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = StarveilSpacing.sshDialogMaxHeight)
                    .verticalScroll(rememberScrollState()),
            ) {
                HopBadge(request.hopIndex, request.hopName)
                Text(
                    text = "${request.hostName} · ${request.hostAddress}",
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                StarveilCard(shape = StarveilShapes.sshCard) {
                    PreflightRow(
                        stringResource(R.string.ssh_preflight_route),
                        routeLabel(request.route, request.nodeName, request.nodeServer),
                    )
                    StarveilDivider(startInset = StarveilSpacing.cardInset)
                    PreflightRow(stringResource(R.string.ssh_preflight_dns), dns)
                    StarveilDivider(startInset = StarveilSpacing.cardInset)
                    PreflightRow(stringResource(R.string.ssh_preflight_login), loginKindLabel(request.loginKind))
                    StarveilDivider(startInset = StarveilSpacing.cardInset)
                    PreflightRow(
                        stringResource(R.string.ssh_preflight_title),
                        stringResource(R.string.ssh_preflight_time, formatTime(decision.evaluatedAt)),
                    )
                }
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                Text(
                    text = reason,
                    style = StarveilType.rowSub,
                    color = StarveilColors.errInk,
                    modifier = Modifier.testTag("ssh-route-blocked-reason"),
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.lg))
                decision.actions.forEachIndexed { index, action ->
                    if (index > 0) Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                    val label = when (action) {
                        BlockAction.START_PROXY_AND_CONNECT -> stringResource(R.string.ssh_action_start_proxy)
                        BlockAction.RESTART_PROXY_AND_CONNECT -> stringResource(R.string.ssh_action_restart_proxy)
                        BlockAction.SWITCH_TO_SPLIT -> stringResource(R.string.ssh_action_switch_split)
                        BlockAction.SWITCH_TO_DIRECT -> stringResource(R.string.ssh_action_switch_direct)
                        BlockAction.SWITCH_TO_ROUTE -> stringResource(R.string.ssh_action_switch_route)
                        BlockAction.CHANGE_NODE -> stringResource(R.string.ssh_action_change_node)
                        BlockAction.RETRY_LATER -> stringResource(R.string.ssh_action_retry_later)
                        BlockAction.CANCEL -> stringResource(R.string.ssh_cancel)
                    }
                    val isCancel = action == BlockAction.CANCEL
                    StarveilButton(
                        text = label,
                        onClick = {
                            if (isCancel) onDismiss() else onResolve(InteractionResponse.Block(action))
                        },
                        confirm = index == 0 && !isCancel,
                        secondary = isCancel || index > 0,
                        wide = true,
                        shape = StarveilShapes.sshButton,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = StarveilSpacing.buttonHeight)
                            .testTag("ssh-block-action-${action.name}"),
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {},
    )
}

@Composable
internal fun blockReasonLabel(reason: BlockReason): String = when (reason) {
    BlockReason.NODE_UNAVAILABLE -> stringResource(R.string.ssh_block_reason_node)
    BlockReason.NODE_NEEDS_PROXY_RESTART -> stringResource(R.string.ssh_block_reason_node_needs_restart)
    BlockReason.PROXY_NOT_RUNNING -> stringResource(R.string.ssh_block_reason_proxy_not_running)
    BlockReason.BLOCKED_NO_DIRECT -> stringResource(R.string.ssh_block_reason_no_direct)
    BlockReason.ALWAYS_BLOCK_NO_DIRECT -> stringResource(R.string.ssh_block_reason_always_block_no_direct)
    BlockReason.IPV6_ZONE_VIA_PROXY -> stringResource(R.string.ssh_block_reason_ipv6_zone)
    BlockReason.PROTECT_FAILED -> stringResource(R.string.ssh_block_reason_protect)
}

@Composable
private fun PreflightRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = StarveilSpacing.cardInset, vertical = StarveilSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = StarveilType.rowSub, color = StarveilColors.ink2, modifier = Modifier.weight(1f))
        Text(value, style = StarveilType.rowSub, color = StarveilColors.ink)
    }
}

@Composable
private fun RouteOrKsChangedDialog(
    request: InteractionRequest.RouteOrKsChanged,
    onResolve: (InteractionResponse) -> Unit,
    onDismiss: () -> Unit,
) {
    val ksChanged = ReconnectChangeReason.KS in request.reasons
    val body = if (ksChanged) {
        stringResource(R.string.ssh_change_body_ks)
    } else {
        stringResource(R.string.ssh_change_body_route)
    }
    StarveilDialog(
        onDismissRequest = onDismiss,
        containerColor = StarveilColors.card,
        shape = StarveilShapes.sshDialog,
        modifier = Modifier.testTag("ssh-route-ks-changed-dialog"),
        title = { Text(stringResource(R.string.ssh_change_title), style = StarveilType.dialogTitle, color = StarveilColors.ink) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = StarveilSpacing.sshDialogMaxHeight)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(body, style = StarveilType.rowSub, color = StarveilColors.ink2)
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                StarveilCard(shape = StarveilShapes.sshCard) {
                    PreflightRow(stringResource(R.string.ssh_change_old), snapshotLabel(request.oldRoute))
                    StarveilDivider(startInset = StarveilSpacing.cardInset)
                    PreflightRow(stringResource(R.string.ssh_change_new), snapshotLabel(request.newRoute))
                    if (ksChanged) {
                        StarveilDivider(startInset = StarveilSpacing.cardInset)
                        PreflightRow(
                            stringResource(R.string.ssh_change_old),
                            request.oldKs?.let { ksLabel(it) } ?: "",
                        )
                        StarveilDivider(startInset = StarveilSpacing.cardInset)
                        PreflightRow(stringResource(R.string.ssh_change_new), ksLabel(request.newKs))
                    }
                }
                Spacer(modifier = Modifier.height(StarveilSpacing.lg))
                StarveilButton(
                    text = stringResource(R.string.ssh_change_confirm),
                    onClick = { onResolve(InteractionResponse.Confirm(true)) },
                    confirm = true,
                    wide = true,
                    shape = StarveilShapes.sshButton,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = StarveilSpacing.buttonHeight)
                        .testTag("ssh-change-confirm"),
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                StarveilButton(
                    text = stringResource(R.string.ssh_cancel),
                    onClick = onDismiss,
                    secondary = true,
                    wide = true,
                    shape = StarveilShapes.sshButton,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = StarveilSpacing.buttonHeight)
                        .testTag("ssh-change-cancel"),
                )
            }
        },
        confirmButton = {},
        dismissButton = {},
    )
}

@Composable
private fun KeyBiometricDialog(
    request: InteractionRequest.KeyBiometric,
    onResolve: (InteractionResponse) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val title = stringResource(R.string.ssh_key_gate_title)
    val subtitle = stringResource(R.string.ssh_key_gate_subtitle)
    val body = stringResource(R.string.ssh_connect_biometric_body, request.keyName)
    var running by remember(request.id) { mutableStateOf(true) }
    LaunchedEffect(request.id) {
        val activity = context.findFragmentActivity()
        if (activity == null) {
            Toast.makeText(context, R.string.ssh_key_gate_unavailable, Toast.LENGTH_SHORT).show()
            running = false
            onResolve(InteractionResponse.Cancelled)
            return@LaunchedEffect
        }
        val result = authenticateWithBiometric(activity, title, subtitle, request.cipher)
        running = false
        if (result == AuthGateResult.SUCCESS) {
            onResolve(InteractionResponse.BiometricUnlocked)
        } else {
            val msg = when (result) {
                AuthGateResult.LOCKED -> R.string.ssh_key_gate_locked
                AuthGateResult.UNAVAILABLE -> R.string.ssh_key_gate_unavailable
                AuthGateResult.CANCELLED -> R.string.ssh_key_gate_cancelled
                else -> R.string.ssh_key_gate_failed
            }
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            onResolve(InteractionResponse.Cancelled)
        }
    }
    StarveilDialog(
        onDismissRequest = onDismiss,
        containerColor = StarveilColors.card,
        shape = StarveilShapes.sshDialog,
        modifier = Modifier.testTag("ssh-key-biometric-dialog"),
        title = { Text(title, style = StarveilType.dialogTitle, color = StarveilColors.ink) },
        text = {
            Column {
                HopBadge(request.hopIndex, request.hopName)
                Text(body, style = StarveilType.rowSub, color = StarveilColors.ink2)
                if (running) {
                    Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                    Text(
                        text = stringResource(R.string.ssh_key_gate_required),
                        style = StarveilType.footnote,
                        color = StarveilColors.ink2,
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            StarveilButton(
                text = stringResource(R.string.ssh_cancel),
                onClick = onDismiss,
                secondary = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = StarveilSpacing.buttonHeight),
            )
        },
    )
}

@Composable
private fun ManualPasswordDialog(
    request: InteractionRequest.ManualPassword,
    onResolve: (InteractionResponse) -> Unit,
    onDismiss: () -> Unit,
) {
    SecureScreenEffect()
    var value by remember(request.id) { mutableStateOf("") }
    var visible by remember(request.id) { mutableStateOf(false) }
    val subline = when (request.reason) {
        ManualPasswordReason.INTENT_ON_NO_CIPHERTEXT -> stringResource(R.string.ssh_manual_password_reason_intent_on_no_cipher)
        ManualPasswordReason.INTENT_OFF_HAS_CIPHERTEXT -> stringResource(R.string.ssh_manual_password_reason_intent_off_has_cipher)
        ManualPasswordReason.STALE_LOCAL_PASSWORD -> stringResource(R.string.ssh_manual_password_reason_stale)
        ManualPasswordReason.NONE -> stringResource(R.string.ssh_manual_password_once)
    }
    StarveilDialog(
        onDismissRequest = onDismiss,
        containerColor = StarveilColors.card,
        shape = StarveilShapes.sshDialog,
        modifier = Modifier.testTag("ssh-manual-password-dialog"),
        title = { Text(stringResource(R.string.ssh_manual_password_title), style = StarveilType.dialogTitle, color = StarveilColors.ink) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = StarveilSpacing.sshDialogMaxHeight)
                    .verticalScroll(rememberScrollState()),
            ) {
                HopBadge(request.hopIndex, request.hopName)
                Text(
                    text = "${request.username}@${request.hostName}",
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                Text(
                    text = subline,
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                    modifier = Modifier.testTag("ssh-manual-password-reason"),
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                SshPasswordField(
                    value = value,
                    onValueChange = { value = it },
                    label = stringResource(R.string.ssh_password_label),
                    error = if (request.wrongPassword) stringResource(R.string.ssh_manual_password_wrong) else null,
                    visible = visible,
                    onToggleVisible = { visible = !visible },
                )
                if (request.reason != ManualPasswordReason.NONE) {
                    Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                    Text(
                        text = stringResource(R.string.ssh_manual_password_once),
                        style = StarveilType.footnote,
                        color = StarveilColors.ink2,
                    )
                }
                Spacer(modifier = Modifier.height(StarveilSpacing.lg))
                StarveilButton(
                    text = stringResource(R.string.ssh_manual_password_connect),
                    onClick = { onResolve(InteractionResponse.Password(value)) },
                    confirm = true,
                    enabled = value.isNotEmpty(),
                    wide = true,
                    shape = StarveilShapes.sshButton,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = StarveilSpacing.buttonHeight)
                        .testTag("ssh-manual-password-connect"),
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                StarveilButton(
                    text = stringResource(R.string.ssh_cancel),
                    onClick = onDismiss,
                    secondary = true,
                    wide = true,
                    shape = StarveilShapes.sshButton,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = StarveilSpacing.buttonHeight),
                )
            }
        },
        confirmButton = {},
        dismissButton = {},
    )
}

@Composable
private fun PassphraseDialog(
    request: InteractionRequest.PassphraseUnlock,
    onResolve: (InteractionResponse) -> Unit,
    onDismiss: () -> Unit,
) {
    SecureScreenEffect()
    var value by remember(request.id) { mutableStateOf("") }
    var visible by remember(request.id) { mutableStateOf(false) }
    var tier by remember(request.id) { mutableStateOf(PassphraseCacheTier.FIFTEEN_MINUTES) }
    StarveilDialog(
        onDismissRequest = onDismiss,
        containerColor = StarveilColors.card,
        shape = StarveilShapes.sshDialog,
        modifier = Modifier.testTag("ssh-passphrase-dialog"),
        title = { Text(stringResource(R.string.ssh_passphrase_title), style = StarveilType.dialogTitle, color = StarveilColors.ink) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = StarveilSpacing.sshDialogMaxHeight)
                    .verticalScroll(rememberScrollState()),
            ) {
                HopBadge(request.hopIndex, request.hopName)
                Text(
                    text = stringResource(R.string.ssh_passphrase_body, request.keyName, request.algorithm),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                SshPasswordField(
                    value = value,
                    onValueChange = { value = it },
                    label = stringResource(R.string.ssh_passphrase_remember),
                    error = if (request.wrongPassphrase) stringResource(R.string.ssh_passphrase_wrong) else null,
                    visible = visible,
                    onToggleVisible = { visible = !visible },
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                StarveilCard(shape = StarveilShapes.sshCard) {
                    StarveilRadioRow(
                        label = stringResource(R.string.ssh_passphrase_tier_once),
                        selected = tier == PassphraseCacheTier.ONCE,
                        onSelect = { tier = PassphraseCacheTier.ONCE },
                        modifier = Modifier.testTag("ssh-passphrase-tier-once"),
                    )
                    StarveilDivider(startInset = StarveilSpacing.cardInset)
                    StarveilRadioRow(
                        label = stringResource(R.string.ssh_passphrase_tier_15m),
                        selected = tier == PassphraseCacheTier.FIFTEEN_MINUTES,
                        onSelect = { tier = PassphraseCacheTier.FIFTEEN_MINUTES },
                        modifier = Modifier.testTag("ssh-passphrase-tier-15m"),
                    )
                    StarveilDivider(startInset = StarveilSpacing.cardInset)
                    StarveilRadioRow(
                        label = stringResource(R.string.ssh_passphrase_tier_app),
                        selected = tier == PassphraseCacheTier.UNTIL_APP_CLOSE,
                        onSelect = { tier = PassphraseCacheTier.UNTIL_APP_CLOSE },
                        modifier = Modifier.testTag("ssh-passphrase-tier-app"),
                    )
                }
                Spacer(modifier = Modifier.height(StarveilSpacing.lg))
                StarveilButton(
                    text = stringResource(R.string.ssh_passphrase_unlock),
                    onClick = { onResolve(InteractionResponse.Passphrase(value, tier)) },
                    confirm = true,
                    enabled = value.isNotEmpty(),
                    wide = true,
                    shape = StarveilShapes.sshButton,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = StarveilSpacing.buttonHeight)
                        .testTag("ssh-passphrase-unlock"),
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                StarveilButton(
                    text = stringResource(R.string.ssh_cancel),
                    onClick = onDismiss,
                    secondary = true,
                    wide = true,
                    shape = StarveilShapes.sshButton,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = StarveilSpacing.buttonHeight),
                )
            }
        },
        confirmButton = {},
        dismissButton = {},
    )
}

@Composable
private fun KbdDialog(
    request: InteractionRequest.KeyboardInteractive,
    onResolve: (InteractionResponse) -> Unit,
    onDismiss: () -> Unit,
) {
    val round = request.round
    var answers by remember(request.id) { mutableStateOf(List(round.prompts.size) { "" }) }
    val canSubmit = answers.isNotEmpty() && answers.all { it.isNotEmpty() }
    StarveilDialog(
        onDismissRequest = onDismiss,
        containerColor = StarveilColors.card,
        shape = StarveilShapes.sshDialog,
        modifier = Modifier.testTag("ssh-kbd-dialog"),
        title = { Text(stringResource(R.string.ssh_kbd_title), style = StarveilType.dialogTitle, color = StarveilColors.ink) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = StarveilSpacing.sshDialogMaxHeight)
                    .verticalScroll(rememberScrollState()),
            ) {
                HopBadge(request.hopIndex, request.hopName)
                if (round.name.isNotBlank()) {
                    Text(round.name, style = StarveilType.rowTitle, color = StarveilColors.ink)
                    Spacer(modifier = Modifier.height(StarveilSpacing.xxs))
                }
                if (round.instruction.isNotBlank()) {
                    Text(round.instruction, style = StarveilType.rowSub, color = StarveilColors.ink2)
                    Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                }
                round.prompts.forEachIndexed { index, prompt ->
                    if (index > 0) Spacer(modifier = Modifier.height(StarveilSpacing.md))
                    val label = prompt.text.ifBlank { stringResource(R.string.ssh_kbd_response) }
                    if (prompt.echo) {
                        SshField(
                            value = answers[index],
                            onValueChange = { next ->
                                answers = answers.toMutableList().also { it[index] = next }
                            },
                            label = label,
                            singleLine = true,
                            testTag = "ssh-kbd-input-$index",
                        )
                    } else {
                        var visible by remember(request.id, index) { mutableStateOf(false) }
                        SshPasswordField(
                            value = answers[index],
                            onValueChange = { next ->
                                answers = answers.toMutableList().also { it[index] = next }
                            },
                            label = label,
                            visible = visible,
                            onToggleVisible = { visible = !visible },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(StarveilSpacing.lg))
                StarveilButton(
                    text = stringResource(R.string.ssh_kbd_submit),
                    onClick = { onResolve(InteractionResponse.Kbd(KbdAnswer.Submitted(answers))) },
                    confirm = true,
                    enabled = canSubmit,
                    wide = true,
                    shape = StarveilShapes.sshButton,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = StarveilSpacing.buttonHeight)
                        .testTag("ssh-kbd-submit"),
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                StarveilButton(
                    text = stringResource(R.string.ssh_cancel),
                    onClick = onDismiss,
                    secondary = true,
                    wide = true,
                    shape = StarveilShapes.sshButton,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = StarveilSpacing.buttonHeight),
                )
            }
        },
        confirmButton = {},
        dismissButton = {},
    )
}

@Composable
private fun FingerprintBlock(
    fingerprint: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Column(modifier = modifier) {
        Text(
            text = stringResource(R.string.ssh_hostkey_fingerprint),
            style = SshLabelStyle,
            color = StarveilColors.ink2,
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.xs))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(StarveilShapes.field)
                .background(StarveilColors.sunken)
                .padding(StarveilSpacing.md)
                .testTag("ssh-hostkey-fingerprint"),
        ) {
            SelectionContainer {
                Text(text = fingerprint, style = StarveilType.mono, color = StarveilColors.ink)
            }
        }
        Spacer(modifier = Modifier.height(StarveilSpacing.sm))
        StarveilButton(
            text = stringResource(R.string.ssh_hostkey_copy),
            onClick = {
                writeClipboard(context, fingerprint, "SSH host key fingerprint")
                Toast.makeText(
                    context,
                    context.getString(R.string.ssh_hostkey_copied),
                    Toast.LENGTH_SHORT,
                ).show()
            },
            secondary = true,
            wide = true,
            shape = StarveilShapes.sshButton,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = StarveilSpacing.buttonHeight)
                .testTag("ssh-hostkey-copy"),
        )
    }
}

@Composable
private fun HostKeyFirstUseDialog(
    request: InteractionRequest.HostKeyFirstUse,
    onResolve: (InteractionResponse) -> Unit,
    onDismiss: () -> Unit,
) {
    StarveilDialog(
        onDismissRequest = onDismiss,
        containerColor = StarveilColors.card,
        shape = StarveilShapes.sshDialog,
        modifier = Modifier.testTag("ssh-hostkey-first-use-dialog"),
        title = { Text(stringResource(R.string.ssh_hostkey_title), style = StarveilType.dialogTitle, color = StarveilColors.ink) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = StarveilSpacing.sshDialogMaxHeight)
                    .verticalScroll(rememberScrollState()),
            ) {
                HopBadge(request.hopIndex, request.hopName)
                Text(
                    text = stringResource(R.string.ssh_hostkey_first_use_body),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                Text(
                    text = "${request.hostName} · " + stringResource(
                        R.string.ssh_hostkey_address,
                        request.address,
                        request.port,
                    ),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink,
                )
                if (request.weakAlgorithm) {
                    Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                    Text(
                        text = stringResource(R.string.ssh_hostkey_weak),
                        style = StarveilType.rowSub,
                        color = StarveilColors.errInk,
                        modifier = Modifier.testTag("ssh-hostkey-weak"),
                    )
                }
                if (request.algorithmChanged) {
                    Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                    Text(
                        text = stringResource(
                            R.string.ssh_hostkey_algorithm_changed,
                            request.previousAlgorithms.joinToString(", "),
                        ),
                        style = StarveilType.rowSub,
                        color = StarveilColors.errInk,
                        modifier = Modifier.testTag("ssh-hostkey-algorithm-changed"),
                    )
                }
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                Text(
                    text = stringResource(R.string.ssh_hostkey_algorithm, request.algorithm),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                FingerprintBlock(request.fingerprint)
                Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                Text(
                    text = stringResource(R.string.ssh_hostkey_guide),
                    style = StarveilType.footnote,
                    color = StarveilColors.ink2,
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.lg))
                StarveilButton(
                    text = stringResource(R.string.ssh_hostkey_trust),
                    onClick = { onResolve(InteractionResponse.Confirm(true)) },
                    confirm = true,
                    wide = true,
                    shape = StarveilShapes.sshButton,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = StarveilSpacing.buttonHeight)
                        .testTag("ssh-hostkey-trust"),
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                StarveilButton(
                    text = stringResource(R.string.ssh_cancel),
                    onClick = onDismiss,
                    secondary = true,
                    wide = true,
                    shape = StarveilShapes.sshButton,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = StarveilSpacing.buttonHeight)
                        .testTag("ssh-hostkey-cancel"),
                )
            }
        },
        confirmButton = {},
        dismissButton = {},
    )
}

@Composable
private fun HostKeySyncConfirmDialog(
    request: InteractionRequest.HostKeySyncConfirm,
    onResolve: (InteractionResponse) -> Unit,
    onDismiss: () -> Unit,
) {
    val source = request.sourceDeviceName ?: stringResource(R.string.ssh_hostkey_sync_source_unknown)
    StarveilDialog(
        onDismissRequest = onDismiss,
        containerColor = StarveilColors.card,
        shape = StarveilShapes.sshDialog,
        modifier = Modifier.testTag("ssh-hostkey-sync-dialog"),
        title = { Text(stringResource(R.string.ssh_hostkey_sync_title), style = StarveilType.dialogTitle, color = StarveilColors.ink) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = StarveilSpacing.sshDialogMaxHeight)
                    .verticalScroll(rememberScrollState()),
            ) {
                HopBadge(request.hopIndex, request.hopName)
                Text(
                    text = stringResource(
                        R.string.ssh_hostkey_sync_body,
                        source,
                        formatDateTime(request.trustedAt),
                    ),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                    modifier = Modifier.testTag("ssh-hostkey-sync-body"),
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                Text(
                    text = "${request.hostName} · " + stringResource(
                        R.string.ssh_hostkey_address,
                        request.address,
                        request.port,
                    ),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink,
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                Text(
                    text = stringResource(R.string.ssh_hostkey_algorithm, request.algorithm),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                FingerprintBlock(request.fingerprint)
                Spacer(modifier = Modifier.height(StarveilSpacing.lg))
                StarveilButton(
                    text = stringResource(R.string.ssh_hostkey_sync_trust),
                    onClick = { onResolve(InteractionResponse.Confirm(true)) },
                    confirm = true,
                    wide = true,
                    shape = StarveilShapes.sshButton,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = StarveilSpacing.buttonHeight)
                        .testTag("ssh-hostkey-sync-trust"),
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                StarveilButton(
                    text = stringResource(R.string.ssh_cancel),
                    onClick = onDismiss,
                    secondary = true,
                    wide = true,
                    shape = StarveilShapes.sshButton,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = StarveilSpacing.buttonHeight),
                )
            }
        },
        confirmButton = {},
        dismissButton = {},
    )
}

/**
 * Full-page red blocking screen for a changed host key. No "continue"
 * shortcut: replacing the pin or rolling back to a history entry both need
 * the hardened three-part confirmation.
 */
@Composable
internal fun HostKeyMismatchPage(
    request: InteractionRequest.HostKeyMismatch,
    onResolve: (InteractionResponse) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val keyguard = remember { context.getSystemService(KeyguardManager::class.java) }
    var rollbackTarget by remember(request.id) { mutableStateOf<String?>(null) }
    var externalVerified by remember(request.id) { mutableStateOf(false) }
    var lastFour by remember(request.id) { mutableStateOf("") }
    var credentialVerified by remember(request.id) { mutableStateOf(false) }
    var credentialFailed by remember(request.id) { mutableStateOf(false) }

    fun resetHardened() {
        externalVerified = false
        lastFour = ""
        credentialVerified = false
        credentialFailed = false
    }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            credentialVerified = true
            credentialFailed = false
        } else {
            credentialFailed = true
        }
    }

    val targetFingerprint = rollbackTarget ?: request.presentedFingerprint
    val lastFourOk = HostKeyTrust.lastFourMatches(targetFingerprint, lastFour)
    val canConfirm = externalVerified && lastFourOk && credentialVerified
    val lastFourError = if (lastFour.length >= 4 && !lastFourOk) {
        stringResource(R.string.ssh_hostkey_last_four_mismatch)
    } else {
        null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = StarveilSpacing.pageMargin)
            .testTag("ssh-hostkey-mismatch-page"),
    ) {
        Spacer(modifier = Modifier.height(StarveilSpacing.secondaryTitleToContent))
        HopBadge(request.hopIndex, request.hopName)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = StarveilIcons.Warning,
                contentDescription = null,
                tint = StarveilColors.err,
                modifier = Modifier.size(StarveilSpacing.warningIconSize),
            )
            Spacer(modifier = Modifier.width(StarveilSpacing.sm))
            Text(
                text = stringResource(R.string.ssh_hostkey_mismatch_title),
                style = StarveilType.rowTitle,
                color = StarveilColors.errInk,
                modifier = Modifier.testTag("ssh-hostkey-mismatch-title"),
            )
        }
        Spacer(modifier = Modifier.height(StarveilSpacing.sm))
        Text(
            text = stringResource(R.string.ssh_hostkey_mismatch_body),
            style = StarveilType.rowSub,
            color = StarveilColors.ink2,
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.md))
        Text(
            text = "${request.hostName} · " + stringResource(
                R.string.ssh_hostkey_address,
                request.address,
                request.port,
            ) + " · " + stringResource(R.string.ssh_hostkey_algorithm, request.algorithm),
            style = StarveilType.rowSub,
            color = StarveilColors.ink,
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.lg))

        FingerprintCard(
            label = stringResource(R.string.ssh_hostkey_mismatch_old),
            fingerprint = request.oldPin.fingerprint,
            meta = stringResource(
                R.string.ssh_hostkey_mismatch_old_meta,
                formatDateTime(request.oldPin.trustedAt),
                trustSourceLabel(request.oldPin.trustSource),
            ),
            modifier = Modifier.testTag("ssh-hostkey-old"),
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.md))
        FingerprintCard(
            label = stringResource(R.string.ssh_hostkey_mismatch_new),
            fingerprint = request.presentedFingerprint,
            meta = null,
            modifier = Modifier.testTag("ssh-hostkey-new"),
        )

        Spacer(modifier = Modifier.height(StarveilSpacing.lg))
        Text(
            text = stringResource(
                if (rollbackTarget == null) R.string.ssh_hostkey_update_title else R.string.ssh_hostkey_rollback_title,
            ),
            style = StarveilType.rowTitle,
            color = StarveilColors.ink,
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.sm))
        StarveilCard(shape = StarveilShapes.sshCard) {
            SshSwitchRow(
                title = stringResource(R.string.ssh_hostkey_update_check_external),
                subtitle = stringResource(R.string.ssh_hostkey_update_requirements),
                checked = externalVerified,
                onCheckedChange = { externalVerified = it },
                testTag = "ssh-hostkey-external",
            )
            StarveilDivider(startInset = StarveilSpacing.cardInset)
            Column(modifier = Modifier.padding(StarveilSpacing.cardInset)) {
                SshField(
                    value = lastFour,
                    onValueChange = { next -> lastFour = next.take(8) },
                    label = stringResource(R.string.ssh_hostkey_update_last_four),
                    error = lastFourError,
                    singleLine = true,
                    testTag = "ssh-hostkey-last-four",
                )
            }
            StarveilDivider(startInset = StarveilSpacing.cardInset)
            Column(modifier = Modifier.padding(StarveilSpacing.cardInset)) {
                if (credentialVerified) {
                    Text(
                        text = stringResource(R.string.ssh_hostkey_update_credential_done),
                        style = StarveilType.rowSub,
                        color = StarveilColors.ok,
                        modifier = Modifier.testTag("ssh-hostkey-credential-done"),
                    )
                } else {
                    StarveilButton(
                        text = stringResource(R.string.ssh_hostkey_update_credential),
                        onClick = {
                            if (keyguard?.isDeviceSecure == true) {
                                val intent = keyguard.createConfirmDeviceCredentialIntent(
                                    context.getString(R.string.ssh_hostkey_mismatch_title),
                                    context.getString(R.string.ssh_hostkey_update_credential),
                                )
                                if (intent != null) launcher.launch(intent) else credentialVerified = true
                            } else {
                                credentialVerified = true
                            }
                        },
                        secondary = true,
                        wide = true,
                        shape = StarveilShapes.sshButton,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = StarveilSpacing.buttonHeight)
                            .testTag("ssh-hostkey-credential"),
                    )
                }
                if (credentialFailed) {
                    Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                    Text(
                        text = stringResource(R.string.ssh_hostkey_update_credential_failed),
                        style = StarveilType.footnote,
                        color = StarveilColors.errInk,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(StarveilSpacing.md))
        StarveilButton(
            text = stringResource(
                if (rollbackTarget == null) R.string.ssh_hostkey_update_confirm else R.string.ssh_hostkey_rollback_confirm,
            ),
            onClick = {
                if (rollbackTarget == null) {
                    onResolve(
                        InteractionResponse.HostKeyUpdate(
                            externalVerified = externalVerified,
                            lastFour = lastFour,
                            credentialVerified = credentialVerified,
                        ),
                    )
                } else {
                    onResolve(
                        InteractionResponse.HostKeyRollback(
                            targetFingerprint = rollbackTarget!!,
                            externalVerified = externalVerified,
                            lastFour = lastFour,
                            credentialVerified = credentialVerified,
                        ),
                    )
                }
            },
            confirm = true,
            destructive = rollbackTarget == null,
            enabled = canConfirm,
            wide = true,
            shape = StarveilShapes.sshButton,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = StarveilSpacing.buttonHeight)
                .testTag("ssh-hostkey-update-confirm"),
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.sm))
        StarveilButton(
            text = stringResource(R.string.ssh_cancel),
            onClick = onDismiss,
            secondary = true,
            wide = true,
            shape = StarveilShapes.sshButton,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = StarveilSpacing.buttonHeight)
                .testTag("ssh-hostkey-mismatch-cancel"),
        )

        Spacer(modifier = Modifier.height(StarveilSpacing.xl))
        Text(
            text = stringResource(R.string.ssh_hostkey_history_title),
            style = StarveilType.rowTitle,
            color = StarveilColors.ink,
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.sm))
        if (request.history.isEmpty()) {
            Text(
                text = stringResource(R.string.ssh_hostkey_history_empty),
                style = StarveilType.rowSub,
                color = StarveilColors.ink2,
            )
        } else {
            StarveilCard(shape = StarveilShapes.sshCard) {
                request.history.forEachIndexed { index, entry ->
                    if (index > 0) StarveilDivider(startInset = StarveilSpacing.cardInset)
                    HistoryRow(
                        entry = entry,
                        selected = rollbackTarget == entry.oldFingerprint,
                        onRollback = {
                            rollbackTarget = entry.oldFingerprint
                            resetHardened()
                        },
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(StarveilSpacing.xxl))
    }
}

@Composable
private fun FingerprintCard(
    label: String,
    fingerprint: String,
    meta: String?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(StarveilShapes.sshCard)
            .background(StarveilColors.card)
            .border(StarveilSpacing.hairline, StarveilColors.err, StarveilShapes.sshCard)
            .padding(StarveilSpacing.cardInset),
    ) {
        Text(label, style = SshLabelStyle, color = StarveilColors.ink2)
        Spacer(modifier = Modifier.height(StarveilSpacing.xs))
        SelectionContainer {
            Text(fingerprint, style = StarveilType.mono, color = StarveilColors.ink)
        }
        if (meta != null) {
            Spacer(modifier = Modifier.height(StarveilSpacing.xs))
            Text(meta, style = StarveilType.footnote, color = StarveilColors.ink2)
        }
    }
}

@Composable
private fun HistoryRow(
    entry: SshKnownHostHistoryEntity,
    selected: Boolean,
    onRollback: () -> Unit,
) {
    Column(modifier = Modifier.padding(StarveilSpacing.cardInset)) {
        SelectionContainer {
            Text(entry.oldFingerprint, style = StarveilType.mono, color = StarveilColors.ink)
        }
        Spacer(modifier = Modifier.height(StarveilSpacing.xs))
        Text(
            text = stringResource(
                R.string.ssh_hostkey_history_row,
                formatDateTime(entry.replacedAt),
                entry.reason,
            ),
            style = StarveilType.footnote,
            color = StarveilColors.ink2,
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.sm))
        StarveilButton(
            text = stringResource(R.string.ssh_hostkey_rollback),
            onClick = onRollback,
            secondary = !selected,
            wide = true,
            shape = StarveilShapes.sshButton,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = StarveilSpacing.buttonHeight)
                .testTag("ssh-hostkey-rollback"),
        )
    }
}
