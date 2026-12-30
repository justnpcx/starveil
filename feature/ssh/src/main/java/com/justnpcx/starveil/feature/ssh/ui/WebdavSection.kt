package com.justnpcx.starveil.feature.ssh.ui

import com.justnpcx.starveil.core.ui.components.StarveilDialog

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.justnpcx.starveil.core.ui.components.StarveilButton
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.components.StarveilGroupHeading
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.feature.ssh.R
import com.justnpcx.starveil.feature.ssh.sync.WebdavBlockReason
import com.justnpcx.starveil.feature.ssh.sync.WebdavRoute

internal fun webdavFailureRes(code: String): Int = when (code) {
    "unreachable" -> R.string.ssh_webdav_fail_unreachable
    "auth" -> R.string.ssh_webdav_fail_auth
    "certificate" -> R.string.ssh_webdav_fail_certificate
    "insecure_http" -> R.string.ssh_webdav_fail_insecure_http
    "invalid_url" -> R.string.ssh_webdav_fail_invalid_url
    "cross_host_redirect" -> R.string.ssh_webdav_fail_cross_host_redirect
    "redirect_downgrade" -> R.string.ssh_webdav_fail_redirect_downgrade
    "blocked" -> R.string.ssh_webdav_fail_blocked
    "http_error" -> R.string.ssh_webdav_fail_http_error
    "head_mismatch" -> R.string.ssh_webdav_paused_reason_head_mismatch
    "object_missing" -> R.string.ssh_webdav_paused_reason_object_missing
    "conflict" -> R.string.ssh_webdav_fail_conflict
    "storage" -> R.string.ssh_webdav_fail_storage
    "locked" -> R.string.ssh_webdav_fail_locked
    "not_configured" -> R.string.ssh_webdav_fail_not_configured
    "paused" -> R.string.ssh_webdav_fail_paused
    else -> R.string.ssh_webdav_fail_unknown
}

private fun webdavPausedReasonRes(reason: String?): Int = when (reason) {
    "rollback" -> R.string.ssh_webdav_paused_reason_rollback
    "fork" -> R.string.ssh_webdav_paused_reason_fork
    "object_missing" -> R.string.ssh_webdav_paused_reason_object_missing
    else -> R.string.ssh_webdav_paused_reason_head_mismatch
}

private fun failedCode(raw: String): String =
    raw.substringAfter("failed:", "").substringBefore('@').substringBefore(':')

private fun pausedReason(raw: String): String =
    raw.substringAfter("paused:", "").substringBefore('@').substringBefore(':')

@Composable
internal fun WebdavSection(
    ui: SyncViewModel.UiState,
    busy: Boolean,
    onBusyTap: () -> Unit = {},
    onEditConfig: () -> Unit,
    onTest: () -> Unit,
    onSyncNow: () -> Unit,
    onAutoSyncToggle: (Boolean) -> Unit,
    onForcePull: () -> Unit,
    onForceUpload: () -> Unit,
    onClearOld: () -> Unit,
) {
    val route = ui.webdavRoute
    val routeText = when (route) {
        is WebdavRoute.ViaProxy -> stringResource(R.string.ssh_webdav_route_proxy)
        WebdavRoute.Direct -> stringResource(R.string.ssh_webdav_route_direct)
        is WebdavRoute.Blocked -> stringResource(
            if (route.reason == WebdavBlockReason.KS_BLOCKED_NO_PROXY) {
                R.string.ssh_webdav_route_blocked_ks
            } else {
                R.string.ssh_webdav_route_blocked_endpoint
            },
        )
        null -> ""
    }
    val routeBlocked = route is WebdavRoute.Blocked
    val raw = ui.webdavLastResult
    val lastTime = ui.webdavLastSyncAt?.let { formatSyncTime(it) } ?: ""
    val statusText = when {
        raw == null -> stringResource(R.string.ssh_webdav_status_never)
        raw.startsWith("conflict_merged") -> stringResource(
            R.string.ssh_webdav_status_conflict_merged,
            lastTime,
            ui.webdavHeadRev,
        )
        raw.startsWith("ok") -> stringResource(
            R.string.ssh_webdav_status_ok,
            lastTime,
            ui.webdavHeadRev,
        )
        raw.startsWith("paused:") -> stringResource(
            R.string.ssh_webdav_status_paused,
            stringResource(webdavPausedReasonRes(pausedReason(raw))),
        )
        raw.startsWith("failed:") -> stringResource(
            R.string.ssh_webdav_status_failed,
            stringResource(webdavFailureRes(failedCode(raw))),
        )
        else -> stringResource(R.string.ssh_webdav_fail_unknown)
    }

    StarveilGroupHeading(name = stringResource(R.string.ssh_sync_section_webdav), countText = "", a11y = stringResource(R.string.ssh_sync_section_webdav))
    Spacer(modifier = Modifier.height(StarveilSpacing.groupLabelToCard))
    StarveilCard(
        shape = StarveilShapes.sshCard,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ssh-webdav-group"),
    ) {
        SshValueRow(
            title = stringResource(R.string.ssh_webdav_title_url),
            subtitle = stringResource(R.string.ssh_webdav_url_sub),
            value = ui.webdavUrl ?: stringResource(R.string.ssh_webdav_value_unset),
            onClick = onEditConfig,
            modifier = Modifier.testTag("ssh-webdav-url"),
        )
        SshCardDivider()
        SshValueRow(
            title = stringResource(R.string.ssh_webdav_title_username),
            subtitle = stringResource(R.string.ssh_webdav_username_sub),
            value = ui.webdavUsername ?: stringResource(R.string.ssh_webdav_value_unset),
            onClick = onEditConfig,
            modifier = Modifier.testTag("ssh-webdav-username"),
        )
        SshCardDivider()
        SshValueRow(
            title = stringResource(R.string.ssh_webdav_title_password),
            subtitle = stringResource(R.string.ssh_webdav_password_sub),
            value = stringResource(
                if (ui.webdavConfigured) R.string.ssh_webdav_password_saved
                else R.string.ssh_webdav_value_unset,
            ),
            onClick = onEditConfig,
            modifier = Modifier.testTag("ssh-webdav-password"),
        )
        SshCardDivider()
        SshValueRow(
            title = stringResource(R.string.ssh_webdav_test),
            subtitle = stringResource(R.string.ssh_webdav_test_sub),
            value = null,
            onClick = if (busy) onBusyTap else onTest,
            modifier = Modifier.testTag("ssh-webdav-test"),
        )
        SshCardDivider()
        SshValueRow(
            title = stringResource(R.string.ssh_webdav_sync_now),
            subtitle = stringResource(R.string.ssh_webdav_sync_now_sub),
            value = null,
            onClick = if (busy) onBusyTap else if (ui.webdavConfigured) onSyncNow else null,
            modifier = Modifier.testTag("ssh-webdav-sync-now"),
        )
        SshCardDivider()
        SshSwitchRow(
            title = stringResource(R.string.ssh_webdav_auto_title),
            subtitle = stringResource(
                if (ui.webdavAutoSync) R.string.ssh_webdav_auto_sub_on
                else R.string.ssh_webdav_auto_sub_off,
            ),
            checked = ui.webdavAutoSync,
            onCheckedChange = onAutoSyncToggle,
            testTag = "ssh-webdav-auto-switch",
        )
        SshCardDivider()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = StarveilSpacing.cardInset, vertical = StarveilSpacing.md),
        ) {
            Text(
                text = stringResource(R.string.ssh_webdav_status_title),
                style = StarveilType.rowTitle,
                color = StarveilColors.ink,
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.xxs))
            Text(
                text = statusText,
                style = StarveilType.rowSub,
                color = if (ui.webdavFailed) sshErrorColor() else StarveilColors.ink2,
                modifier = Modifier.testTag("ssh-webdav-status-text"),
            )
            if (routeText.isNotEmpty()) {
                Spacer(modifier = Modifier.height(StarveilSpacing.xxs))
                Text(
                    text = routeText,
                    style = StarveilType.rowSub,
                    color = if (routeBlocked) sshErrorColor() else StarveilColors.ink2,
                    modifier = Modifier.testTag("ssh-webdav-route"),
                )
            }
        }
        SshCardDivider()
        SshValueRow(
            title = stringResource(R.string.ssh_webdav_clear_old),
            subtitle = stringResource(R.string.ssh_webdav_clear_old_sub),
            value = null,
            onClick = if (busy) onBusyTap else if (ui.webdavConfigured) onClearOld else null,
            modifier = Modifier.testTag("ssh-webdav-clear-old"),
        )
        Text(
            text = stringResource(R.string.ssh_webdav_old_head_note) + " " +
                stringResource(R.string.ssh_webdav_cleanup_retain),
            style = StarveilType.rowSub,
            color = StarveilColors.ink2,
            modifier = Modifier
                .padding(horizontal = StarveilSpacing.cardInset, vertical = StarveilSpacing.md)
                .testTag("ssh-webdav-footnote"),
        )
    }

    if (ui.pausedHeadRev != null) {
        Spacer(modifier = Modifier.height(StarveilSpacing.md))
        StarveilCard(
            shape = StarveilShapes.sshCard,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ssh-webdav-paused-card"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(StarveilSpacing.cardInset),
            ) {
                Text(
                    text = stringResource(R.string.ssh_webdav_paused_title),
                    style = StarveilType.rowTitle,
                    color = sshErrorColor(),
                    modifier = Modifier.testTag("ssh-webdav-paused-title"),
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                Text(
                    text = stringResource(R.string.ssh_webdav_paused_body),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink,
                    modifier = Modifier.testTag("ssh-webdav-paused-body"),
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                Text(
                    text = stringResource(webdavPausedReasonRes(ui.pausedReason)),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                    modifier = Modifier.testTag("ssh-webdav-paused-reason"),
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                val pullAvailable = ui.pausedReason != "object_missing"
                if (pullAvailable) {
                    StarveilButton(
                        text = stringResource(R.string.ssh_webdav_force_pull),
                        onClick = { if (busy) onBusyTap() else onForcePull() },
                        confirm = true,
                        wide = true,
                        shape = StarveilShapes.sshButton,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = StarveilSpacing.buttonHeight)
                            .testTag("ssh-webdav-force-pull"),
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                    Text(
                        text = stringResource(R.string.ssh_webdav_force_pull_sub),
                        style = StarveilType.rowSub,
                        color = StarveilColors.ink2,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.ssh_webdav_force_pull_unavailable),
                        style = StarveilType.rowSub,
                        color = sshErrorColor(),
                        modifier = Modifier.testTag("ssh-webdav-force-pull-unavailable"),
                    )
                }
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                StarveilButton(
                    text = stringResource(R.string.ssh_webdav_force_upload),
                    onClick = { if (busy) onBusyTap() else onForceUpload() },
                    secondary = true,
                    wide = true,
                    shape = StarveilShapes.sshButton,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = StarveilSpacing.buttonHeight)
                        .testTag("ssh-webdav-force-upload"),
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                Text(
                    text = stringResource(R.string.ssh_webdav_force_upload_sub),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                )
            }
        }
    }
    Spacer(modifier = Modifier.height(StarveilSpacing.groupGap))
}

internal fun webdavSavePassword(password: String): String? =
    password.ifEmpty { null }

@Composable
internal fun WebdavConfigForm(
    url: String,
    username: String,
    password: String,
    visible: Boolean,
    error: String?,
    onUrlChange: (String) -> Unit,
    onUsernameChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onToggleVisible: () -> Unit,
) {
    val urlFocus = remember { FocusRequester() }
    val userFocus = remember { FocusRequester() }
    val passFocus = remember { FocusRequester() }
    val toggleFocus = remember { FocusRequester() }
    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
        SshField(
            value = url,
            onValueChange = onUrlChange,
            label = stringResource(R.string.ssh_webdav_config_url_label),
            placeholder = "https://example.com/dav",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            focusRequester = urlFocus,
            focusProperties = { down = userFocus },
            testTag = "ssh-webdav-config-url",
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.md))
        SshField(
            value = username,
            onValueChange = onUsernameChange,
            label = stringResource(R.string.ssh_webdav_config_user_label),
            focusRequester = userFocus,
            focusProperties = { up = urlFocus; down = passFocus },
            testTag = "ssh-webdav-config-username",
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.md))
        SshPasswordField(
            value = password,
            onValueChange = onPasswordChange,
            label = stringResource(R.string.ssh_webdav_config_pass_label),
            placeholder = stringResource(R.string.ssh_webdav_config_pass_hint),
            visible = visible,
            onToggleVisible = onToggleVisible,
            focusRequester = passFocus,
            focusProperties = { up = userFocus; down = toggleFocus },
            toggleFocusRequester = toggleFocus,
            toggleFocusProperties = { up = passFocus },
        )
        error?.let {
            Spacer(modifier = Modifier.height(StarveilSpacing.sm))
            Text(
                text = it,
                style = StarveilType.rowSub,
                color = sshErrorColor(),
                modifier = Modifier.testTag("ssh-webdav-config-error"),
            )
        }
    }
}

@Composable
internal fun WebdavConfigDialog(
    initialUrl: String?,
    initialUsername: String?,
    error: String?,
    onDismiss: () -> Unit,
    onSave: (String, String, String?) -> Unit,
) {
    var url by remember { mutableStateOf(initialUrl.orEmpty()) }
    var username by remember { mutableStateOf(initialUsername.orEmpty()) }
    var password by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    SecureScreenEffect()
    StarveilDialog(
        onDismissRequest = onDismiss,
        containerColor = StarveilColors.card,
        shape = StarveilShapes.sshDialog,
        title = {
            Text(
                text = stringResource(R.string.ssh_webdav_config_title),
                style = StarveilType.dialogTitle,
                color = StarveilColors.ink,
            )
        },
        text = {
            WebdavConfigForm(
                url = url,
                username = username,
                password = password,
                visible = visible,
                error = error,
                onUrlChange = { url = it },
                onUsernameChange = { username = it },
                onPasswordChange = { password = it },
                onToggleVisible = { visible = !visible },
            )
        },
        confirmButton = {
            StarveilButton(
                text = stringResource(R.string.ssh_webdav_config_save),
                onClick = { onSave(url, username, webdavSavePassword(password)) },
                confirm = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier
                    .heightIn(min = StarveilSpacing.buttonHeight)
                    .testTag("ssh-webdav-config-save"),
            )
        },
        dismissButton = {
            StarveilButton(
                text = stringResource(R.string.ssh_webdav_config_cancel),
                onClick = onDismiss,
                secondary = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier.heightIn(min = StarveilSpacing.buttonHeight),
            )
        },
    )
}
