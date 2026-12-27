package com.justnpcx.starveil.feature.ssh.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justnpcx.starveil.core.ui.components.LocalTopBarActions
import com.justnpcx.starveil.core.ui.components.StarveilButton
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.components.StarveilDivider
import com.justnpcx.starveil.core.ui.components.StarveilDropdownMenuItem
import com.justnpcx.starveil.core.ui.components.StarveilIconAction
import com.justnpcx.starveil.core.ui.components.StarveilMoreMenu
import com.justnpcx.starveil.core.ui.components.StarveilTextAction
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.feature.ssh.R
import com.justnpcx.starveil.feature.ssh.connect.AuthFailure
import com.justnpcx.starveil.feature.ssh.connect.KeyBlockReason
import com.justnpcx.starveil.feature.ssh.connect.Multiplexer
import com.justnpcx.starveil.feature.ssh.connect.SshAuthMethod
import com.justnpcx.starveil.feature.ssh.connect.SuspendReason
import com.justnpcx.starveil.feature.ssh.session.ConnectStep
import com.justnpcx.starveil.feature.ssh.session.InteractionRequest
import com.justnpcx.starveil.feature.ssh.session.InteractionResponse
import com.justnpcx.starveil.feature.ssh.session.PendingInteraction
import com.justnpcx.starveil.feature.ssh.session.RetainReason
import com.justnpcx.starveil.feature.ssh.session.SessionBanner
import com.justnpcx.starveil.feature.ssh.session.SessionError
import com.justnpcx.starveil.feature.ssh.session.SessionPhase
import com.justnpcx.starveil.feature.ssh.session.SessionUi
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private fun notificationsEnabled(context: Context): Boolean =
    NotificationManagerCompat.from(context).areNotificationsEnabled()

@Composable
fun TerminalScreen(
    viewModel: TerminalViewModel = hiltViewModel(),
) {
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val interactions by viewModel.interactions.collectAsStateWithLifecycle()
    val limitError by viewModel.limitError.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val actions = LocalTopBarActions.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var sheetOpen by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var pendingDisconnect by remember { mutableStateOf<String?>(null) }
    var pendingEnd by remember { mutableStateOf<SessionUi?>(null) }
    var askedNotifications by rememberSaveable { mutableStateOf(false) }
    var notifEnabled by remember { mutableStateOf(notificationsEnabled(context)) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        notifEnabled = notificationsEnabled(context)
    }

    // First connection asks for POST_NOTIFICATIONS; denial keeps the service running.
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 && !askedNotifications) {
            askedNotifications = true
            val granted = context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            if (!granted) permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notifEnabled = notificationsEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(viewModel.hostUuid) { viewModel.connect() }

    val current = sessions.firstOrNull { it.isCurrent }
        ?: sessions.firstOrNull { it.hostUuid == viewModel.hostUuid }
        ?: sessions.firstOrNull()
    val pending: PendingInteraction? = interactions.values.firstOrNull { it.visible }
        ?: current?.let { interactions[it.uuid] }
        ?: interactions.values.firstOrNull()

    DisposableEffect(actions, current?.uuid, current?.phase, sessions.size) {
        actions?.content = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StarveilTextAction(
                    text = stringResource(R.string.ssh_sessions_button),
                    onClick = { sheetOpen = true },
                    modifier = Modifier.testTag("ssh-sessions-open"),
                )
                if (current != null) {
                    StarveilIconAction(
                        icon = StarveilIcons.Close,
                        contentDescription = stringResource(R.string.ssh_disconnect),
                        onClick = { pendingDisconnect = current.uuid },
                        modifier = Modifier.testTag("ssh-top-disconnect"),
                    )
                    Box {
                        StarveilIconAction(
                            icon = StarveilIcons.More,
                            contentDescription = stringResource(R.string.ssh_more),
                            onClick = { menuOpen = true },
                            modifier = Modifier.testTag("ssh-terminal-more"),
                        )
                        StarveilMoreMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            StarveilDropdownMenuItem(
                                text = { Text(stringResource(R.string.ssh_disconnect)) },
                                onClick = {
                                    menuOpen = false
                                    pendingDisconnect = current.uuid
                                },
                            )
                        }
                    }
                }
            }
        }
        onDispose { actions?.content = null }
    }

    BackHandler(enabled = pending?.visible == true) {
        pending?.let { viewModel.dismissInteraction(it.request.sessionUuid) }
    }

    val visiblePending = pending?.takeIf { it.visible }
    val mismatch = visiblePending?.request as? InteractionRequest.HostKeyMismatch

    if (mismatch != null) {
        HostKeyMismatchPage(
            request = mismatch,
            onResolve = { resp -> viewModel.resolveInteraction(mismatch.sessionUuid, resp) },
            onDismiss = { viewModel.dismissInteraction(mismatch.sessionUuid) },
        )
    } else {
        TerminalContent(
            session = current,
            notificationsEnabled = notifEnabled,
            onShowInteraction = { viewModel.showInteraction(it) },
            onCancelReconnect = { viewModel.cancelReconnect(it) },
            onImmediateReconnect = { viewModel.immediateReconnect(it) },
            onManualRetry = { viewModel.manualRetry(it) },
            onRetry = { viewModel.retrySession(it) },
            onRestore = { viewModel.restoreSession(it) },
            onAbandon = { viewModel.abandonSession(it) },
            onEndSession = { pendingEnd = it },
            onSendLine = { uuid, text -> viewModel.sendLine(uuid, text) },
            onOpenNotificationSettings = {
                runCatching {
                    context.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
            },
        )
    }

    if (visiblePending != null && mismatch == null) {
        val req = visiblePending.request
        SshInteractionDialog(
            request = req,
            onResolve = { resp -> viewModel.resolveInteraction(req.sessionUuid, resp) },
            onDismiss = { viewModel.dismissInteraction(req.sessionUuid) },
        )
    }

    if (sheetOpen) {
        SshSessionSheet(
            sessions = sessions,
            onSwitch = { uuid ->
                viewModel.switchSession(uuid)
                sheetOpen = false
            },
            onNewSession = { viewModel.newSession() },
            onEnd = { session -> pendingEnd = session },
            onDone = { sheetOpen = false },
        )
    }

    if (pendingDisconnect != null) {
        val session = sessions.firstOrNull { it.uuid == pendingDisconnect }
        if (session == null) {
            pendingDisconnect = null
        } else {
            SshDisconnectConfirmDialog(
                onConfirm = {
                    pendingDisconnect = null
                    viewModel.disconnectSession(session.uuid)
                },
                onDismiss = { pendingDisconnect = null },
            )
        }
    }

    pendingEnd?.let { session ->
        SshEndSessionConfirmDialog(
            multiplexer = session.multiplexer,
            onConfirm = {
                pendingEnd = null
                viewModel.endSession(session.uuid)
            },
            onDismiss = { pendingEnd = null },
        )
    }

    limitError?.let { error ->
        val message = when {
            error.endsWith("limit_host") -> stringResource(R.string.ssh_error_limit_host)
            error.endsWith("limit_total") -> stringResource(R.string.ssh_error_limit_total)
            else -> stringResource(R.string.ssh_error_limit_total)
        }
        AlertDialog(
            onDismissRequest = { viewModel.clearLimitError() },
            containerColor = StarveilColors.card,
            shape = StarveilShapes.sshDialog,
            modifier = Modifier.testTag("ssh-session-limit-dialog"),
            title = {
                Text(
                    stringResource(R.string.ssh_block_title),
                    style = StarveilType.dialogTitle,
                    color = StarveilColors.ink,
                )
            },
            text = { Text(message, style = StarveilType.rowSub, color = StarveilColors.ink2) },
            confirmButton = {
                StarveilButton(
                    text = stringResource(R.string.ssh_close),
                    onClick = { viewModel.clearLimitError() },
                    secondary = true,
                    wide = true,
                    shape = StarveilShapes.sshButton,
                    modifier = Modifier.height(StarveilSpacing.buttonHeight),
                )
            },
        )
    }
}

@Composable
internal fun TerminalContent(
    session: SessionUi?,
    notificationsEnabled: Boolean,
    onShowInteraction: (String) -> Unit,
    onCancelReconnect: (String) -> Unit,
    onImmediateReconnect: (String) -> Unit,
    onManualRetry: (String) -> Unit,
    onRetry: (String) -> Unit,
    onRestore: (String) -> Unit,
    onAbandon: (String) -> Unit,
    onEndSession: (SessionUi) -> Unit,
    onSendLine: (String, String) -> Unit,
    onOpenNotificationSettings: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("ssh-terminal-content"),
    ) {
        if (!notificationsEnabled) {
            SshBanner(
                text = stringResource(R.string.ssh_notification_permission_banner),
                actionLabel = stringResource(R.string.ssh_notification_permission_open),
                onAction = onOpenNotificationSettings,
                modifier = Modifier
                    .padding(horizontal = StarveilSpacing.pageMargin)
                    .padding(top = StarveilSpacing.secondaryTitleToContent)
                    .testTag("ssh-notification-banner"),
            )
        }
        if (session == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(StarveilSpacing.pageMargin),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.ssh_connecting_title),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                )
            }
            return
        }
        when (session.phase) {
            SessionPhase.CONNECTING -> ConnectingContent(session)
            SessionPhase.CONNECTED -> ConnectedContent(session, onSendLine)
            SessionPhase.RECONNECTING -> ReconnectingContent(
                session = session,
                onImmediateReconnect = onImmediateReconnect,
                onCancelReconnect = onCancelReconnect,
            )
            SessionPhase.SUSPENDED -> SuspendedContent(
                session = session,
                onShowInteraction = onShowInteraction,
                onRestore = onRestore,
                onAbandon = onAbandon,
            )
            SessionPhase.RETAINED -> RetainedContent(
                session = session,
                onRetry = onRetry,
                onRestore = onRestore,
                onEndSession = onEndSession,
            )
            SessionPhase.FAILED -> FailedContent(
                session = session,
                onRetry = onRetry,
                onManualRetry = onManualRetry,
            )
            SessionPhase.RESTORED -> RestoredContent(
                session = session,
                onRestore = onRestore,
                onAbandon = onAbandon,
            )
        }
    }
}

@Composable
private fun SshBanner(
    text: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(StarveilShapes.field)
            .background(StarveilColors.card)
            .border(StarveilSpacing.hairline, StarveilColors.warn, StarveilShapes.field)
            .padding(horizontal = StarveilSpacing.md, vertical = StarveilSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = StarveilType.rowSub,
            color = StarveilColors.ink,
            modifier = Modifier.weight(1f),
        )
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.width(StarveilSpacing.sm))
            StarveilTextAction(text = actionLabel, onClick = onAction)
        }
    }
}

@Composable
private fun SessionHeader(session: SessionUi) {
    Column(modifier = Modifier.padding(horizontal = StarveilSpacing.pageMargin)) {
        Text(
            text = "${session.hostName} · ${session.username}@${session.hostAddress}",
            style = StarveilType.rowTitle,
            color = StarveilColors.ink,
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.xxs))
        Text(
            text = routeLabel(session.route, session.routeSnapshot.nodeName, session.routeSnapshot.nodeServer) +
                " · " + session.tmuxName,
            style = StarveilType.rowSub,
            color = StarveilColors.ink2,
        )
    }
}

@Composable
private fun BannerIfAny(session: SessionUi) {
    val banner = session.banner ?: return
    val text = when (banner) {
        SessionBanner.NoMultiplexer -> stringResource(R.string.ssh_banner_no_multiplexer)
        is SessionBanner.Retained -> when (banner.reason) {
            RetainReason.KS_ALWAYS_BLOCK -> stringResource(R.string.ssh_banner_retained_ks)
            RetainReason.PROXY_STOPPED -> stringResource(R.string.ssh_banner_retained_proxy)
            RetainReason.USER_DISCONNECT -> stringResource(R.string.ssh_banner_retained_user)
        }
    }
    SshBanner(
        text = text,
        modifier = Modifier
            .padding(horizontal = StarveilSpacing.pageMargin)
            .padding(top = StarveilSpacing.secondaryTitleToContent)
            .testTag("ssh-session-banner"),
    )
}

@Composable
private fun ConnectingContent(session: SessionUi) {
    val branch = when (SshAuthMethod.fromStorage(session.authMethod)) {
        SshAuthMethod.KEY -> stringResource(R.string.ssh_auth_branch_key)
        SshAuthMethod.PASSWORD -> stringResource(R.string.ssh_auth_branch_password)
        SshAuthMethod.PASSWORD_2FA -> stringResource(R.string.ssh_auth_branch_2fa)
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = StarveilSpacing.pageMargin)
            .testTag("ssh-connecting-frame"),
    ) {
        Spacer(modifier = Modifier.height(StarveilSpacing.secondaryTitleToContent))
        SessionHeader(session)
        Spacer(modifier = Modifier.height(StarveilSpacing.lg))
        Text(
            text = stringResource(R.string.ssh_connecting_title),
            style = StarveilType.rowTitle,
            color = StarveilColors.ink,
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.xs))
        Text(text = branch, style = StarveilType.rowSub, color = StarveilColors.ink2)
        Spacer(modifier = Modifier.height(StarveilSpacing.lg))
        StarveilCard(shape = StarveilShapes.sshCard) {
            val steps = ConnectStep.values()
            val activeOrdinal = (session.step ?: ConnectStep.PREFLIGHT).ordinal
            steps.forEachIndexed { index, step ->
                if (index > 0) StarveilDivider(startInset = StarveilSpacing.cardInset)
                val label = when (step) {
                    ConnectStep.PREFLIGHT -> stringResource(R.string.ssh_step_preflight)
                    ConnectStep.DIAL -> stringResource(R.string.ssh_step_dial)
                    ConnectStep.HOST_KEY -> stringResource(R.string.ssh_step_hostkey)
                    ConnectStep.AUTH -> stringResource(R.string.ssh_step_auth)
                    ConnectStep.SESSION_RESTORE -> stringResource(R.string.ssh_step_session)
                }
                val active = index == activeOrdinal
                val done = index < activeOrdinal
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = StarveilSpacing.touchTarget)
                        .padding(horizontal = StarveilSpacing.cardInset, vertical = StarveilSpacing.sm)
                        .testTag("ssh-step-${step.name.lowercase()}"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(StarveilSpacing.sshStepDot)
                            .clip(CircleShape)
                            .background(
                                when {
                                    active -> StarveilColors.accent
                                    done -> StarveilColors.ok
                                    else -> StarveilColors.ink3
                                },
                            ),
                    )
                    Spacer(modifier = Modifier.width(StarveilSpacing.md))
                    Text(
                        text = label,
                        style = StarveilType.rowTitle,
                        color = when {
                            active -> StarveilColors.ink
                            done -> StarveilColors.ink2
                            else -> StarveilColors.ink3
                        },
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(StarveilSpacing.lg))
    }
}

@Composable
private fun ConnectedContent(
    session: SessionUi,
    onSendLine: (String, String) -> Unit,
) {
    var input by remember(session.uuid) { mutableStateOf("") }
    val scroll = rememberScrollState()
    Column(modifier = Modifier.fillMaxSize()) {
        BannerIfAny(session)
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = StarveilSpacing.pageMargin)
                .padding(top = StarveilSpacing.secondaryTitleToContent)
                .testTag("ssh-connected-frame"),
        ) {
            SessionHeader(session)
            Spacer(modifier = Modifier.height(StarveilSpacing.md))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(StarveilShapes.field)
                    .background(StarveilColors.card)
                    .border(StarveilSpacing.hairline, StarveilColors.line, StarveilShapes.field)
                    .verticalScroll(scroll)
                    .padding(StarveilSpacing.sshTerminalPadding)
                    .testTag("ssh-terminal-output"),
            ) {
                val output = session.output.ifEmpty { stringResource(R.string.ssh_terminal_output_empty) }
                Text(text = output, style = StarveilType.mono, color = StarveilColors.ink)
            }
            Spacer(modifier = Modifier.height(StarveilSpacing.sm))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = StarveilSpacing.sshFieldMinHeight)
                        .clip(StarveilShapes.field)
                        .background(StarveilColors.card)
                        .border(StarveilSpacing.hairline, StarveilColors.line, StarveilShapes.field)
                        .padding(horizontal = StarveilSpacing.md, vertical = StarveilSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        if (input.isEmpty()) {
                            Text(
                                text = stringResource(R.string.ssh_terminal_input_hint),
                                style = SshInputStyle,
                                color = StarveilColors.ink2,
                            )
                        }
                        BasicTextField(
                            value = input,
                            onValueChange = { input = it },
                            singleLine = true,
                            textStyle = SshInputStyle.copy(color = StarveilColors.ink),
                            cursorBrush = SolidColor(StarveilColors.accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ssh-terminal-input"),
                        )
                    }
                }
                Spacer(modifier = Modifier.width(StarveilSpacing.sm))
                StarveilButton(
                    text = stringResource(R.string.ssh_send),
                    onClick = {
                        if (input.isNotEmpty()) {
                            onSendLine(session.uuid, input)
                            input = ""
                        }
                    },
                    confirm = true,
                    shape = StarveilShapes.sshButton,
                    modifier = Modifier
                        .height(StarveilSpacing.sshFieldMinHeight)
                        .testTag("ssh-terminal-send"),
                )
            }
            Spacer(modifier = Modifier.height(StarveilSpacing.md))
        }
    }
    LaunchedEffect(session.outputVersion, session.output.length) {
        scroll.scrollTo(Int.MAX_VALUE)
    }
}

@Composable
private fun ReconnectingContent(
    session: SessionUi,
    onImmediateReconnect: (String) -> Unit,
    onCancelReconnect: (String) -> Unit,
) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(session.nextRetryAt) {
        while (isActive) {
            now = System.currentTimeMillis()
            delay(250)
        }
    }
    val remaining = session.nextRetryAt?.let { ((it - now) / 1000L).coerceAtLeast(0L) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = StarveilSpacing.pageMargin)
            .testTag("ssh-reconnecting-frame"),
    ) {
        BannerIfAny(session)
        Spacer(modifier = Modifier.height(StarveilSpacing.secondaryTitleToContent))
        SessionHeader(session)
        Spacer(modifier = Modifier.height(StarveilSpacing.lg))
        Text(
            text = stringResource(R.string.ssh_reconnect_title),
            style = StarveilType.rowTitle,
            color = StarveilColors.ink,
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.xs))
        if (remaining != null) {
            Text(
                text = stringResource(
                    R.string.ssh_reconnect_attempt,
                    session.reconnectAttempt.coerceAtLeast(1),
                    remaining,
                ),
                style = StarveilType.rowSub,
                color = StarveilColors.ink2,
                modifier = Modifier.testTag("ssh-reconnect-countdown"),
            )
        } else {
            Text(
                text = stringResource(R.string.ssh_reconnect_banner),
                style = StarveilType.rowSub,
                color = StarveilColors.ink2,
            )
        }
        Spacer(modifier = Modifier.height(StarveilSpacing.lg))
        StarveilButton(
            text = stringResource(R.string.ssh_reconnect_immediate),
            onClick = { onImmediateReconnect(session.uuid) },
            confirm = true,
            wide = true,
            shape = StarveilShapes.sshButton,
            modifier = Modifier
                .fillMaxWidth()
                .height(StarveilSpacing.buttonHeight)
                .testTag("ssh-reconnect-now"),
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.sm))
        StarveilButton(
            text = stringResource(R.string.ssh_reconnect_cancel),
            onClick = { onCancelReconnect(session.uuid) },
            secondary = true,
            wide = true,
            shape = StarveilShapes.sshButton,
            modifier = Modifier
                .fillMaxWidth()
                .height(StarveilSpacing.buttonHeight)
                .testTag("ssh-reconnect-cancel"),
        )
    }
}

@Composable
private fun SuspendedContent(
    session: SessionUi,
    onShowInteraction: (String) -> Unit,
    onRestore: (String) -> Unit,
    onAbandon: (String) -> Unit,
) {
    val reasonText = when (session.suspendReason) {
        SuspendReason.AUTH -> stringResource(R.string.ssh_suspended_reason_auth)
        SuspendReason.HOSTKEY -> stringResource(R.string.ssh_suspended_reason_hostkey)
        SuspendReason.ROUTE -> stringResource(R.string.ssh_suspended_reason_route)
        SuspendReason.KS -> stringResource(R.string.ssh_suspended_reason_ks)
        null -> null
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = StarveilSpacing.pageMargin)
            .testTag("ssh-suspended-frame"),
    ) {
        Spacer(modifier = Modifier.height(StarveilSpacing.secondaryTitleToContent))
        SessionHeader(session)
        Spacer(modifier = Modifier.height(StarveilSpacing.lg))
        if (session.restored) {
            Text(
                text = stringResource(R.string.ssh_restored_title),
                style = StarveilType.rowTitle,
                color = StarveilColors.ink,
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.xs))
            Text(
                text = stringResource(R.string.ssh_restored_body, session.hostName),
                style = StarveilType.rowSub,
                color = StarveilColors.ink2,
            )
            if (reasonText != null) {
                Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                Text(text = reasonText, style = StarveilType.rowSub, color = StarveilColors.ink2)
            }
            Spacer(modifier = Modifier.height(StarveilSpacing.lg))
            StarveilButton(
                text = stringResource(R.string.ssh_restore),
                onClick = { onRestore(session.uuid) },
                confirm = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(StarveilSpacing.buttonHeight)
                    .testTag("ssh-restored-restore"),
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.sm))
            StarveilButton(
                text = stringResource(R.string.ssh_abandon),
                onClick = { onAbandon(session.uuid) },
                secondary = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(StarveilSpacing.buttonHeight)
                    .testTag("ssh-restored-abandon"),
            )
        } else {
            Text(
                text = stringResource(R.string.ssh_suspended_title),
                style = StarveilType.rowTitle,
                color = StarveilColors.ink,
                modifier = Modifier.testTag("ssh-suspended-title"),
            )
            if (reasonText != null) {
                Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                Text(text = reasonText, style = StarveilType.rowSub, color = StarveilColors.ink2)
            }
            Spacer(modifier = Modifier.height(StarveilSpacing.sm))
            Text(
                text = stringResource(R.string.ssh_suspended_body),
                style = StarveilType.rowSub,
                color = StarveilColors.ink2,
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.lg))
            StarveilButton(
                text = stringResource(R.string.ssh_suspended_tap),
                onClick = { onShowInteraction(session.uuid) },
                confirm = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(StarveilSpacing.buttonHeight)
                    .testTag("ssh-suspended-confirm"),
            )
        }
    }
}

@Composable
private fun RetainedContent(
    session: SessionUi,
    onRetry: (String) -> Unit,
    onRestore: (String) -> Unit,
    onEndSession: (SessionUi) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = StarveilSpacing.pageMargin)
            .testTag("ssh-retained-frame"),
    ) {
        BannerIfAny(session)
        Spacer(modifier = Modifier.height(StarveilSpacing.secondaryTitleToContent))
        SessionHeader(session)
        Spacer(modifier = Modifier.height(StarveilSpacing.lg))
        StarveilButton(
            text = stringResource(R.string.ssh_restore),
            onClick = {
                if (session.restored) onRestore(session.uuid) else onRetry(session.uuid)
            },
            confirm = true,
            wide = true,
            shape = StarveilShapes.sshButton,
            modifier = Modifier
                .fillMaxWidth()
                .height(StarveilSpacing.buttonHeight)
                .testTag("ssh-retained-restore"),
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.sm))
        StarveilButton(
            text = stringResource(R.string.ssh_session_end),
            onClick = { onEndSession(session) },
            secondary = true,
            wide = true,
            shape = StarveilShapes.sshButton,
            modifier = Modifier
                .fillMaxWidth()
                .height(StarveilSpacing.buttonHeight)
                .testTag("ssh-retained-end"),
        )
    }
}

@Composable
private fun RestoredContent(
    session: SessionUi,
    onRestore: (String) -> Unit,
    onAbandon: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = StarveilSpacing.pageMargin)
            .testTag("ssh-restored-frame"),
    ) {
        Spacer(modifier = Modifier.height(StarveilSpacing.secondaryTitleToContent))
        SessionHeader(session)
        Spacer(modifier = Modifier.height(StarveilSpacing.lg))
        Text(
            text = stringResource(R.string.ssh_restored_title),
            style = StarveilType.rowTitle,
            color = StarveilColors.ink,
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.xs))
        Text(
            text = stringResource(R.string.ssh_restored_body, session.hostName),
            style = StarveilType.rowSub,
            color = StarveilColors.ink2,
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.lg))
        StarveilButton(
            text = stringResource(R.string.ssh_restore),
            onClick = { onRestore(session.uuid) },
            confirm = true,
            wide = true,
            shape = StarveilShapes.sshButton,
            modifier = Modifier
                .fillMaxWidth()
                .height(StarveilSpacing.buttonHeight)
                .testTag("ssh-restored-restore"),
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.sm))
        StarveilButton(
            text = stringResource(R.string.ssh_abandon),
            onClick = { onAbandon(session.uuid) },
            secondary = true,
            wide = true,
            shape = StarveilShapes.sshButton,
            modifier = Modifier
                .fillMaxWidth()
                .height(StarveilSpacing.buttonHeight)
                .testTag("ssh-restored-abandon"),
        )
    }
}

@Composable
private fun FailedContent(
    session: SessionUi,
    onRetry: (String) -> Unit,
    onManualRetry: (String) -> Unit,
) {
    val error = session.error
    val title: String
    var detail: String
    var authStopped = false
    when (error) {
        SessionError.Dns -> {
            title = stringResource(R.string.ssh_error_dns_title)
            detail = stringResource(R.string.ssh_error_dns_fix)
        }
        SessionError.TimeoutOrPort -> {
            title = stringResource(R.string.ssh_error_timeout_title)
            detail = stringResource(R.string.ssh_error_timeout_fix)
        }
        is SessionError.Auth -> {
            title = stringResource(R.string.ssh_error_auth_title)
            detail = when (error.failure) {
                AuthFailure.PrivateKeyPassphraseWrong -> stringResource(R.string.ssh_error_auth_passphrase)
                AuthFailure.RsaSha1Only -> stringResource(R.string.ssh_error_auth_rsa_sha1)
                else -> stringResource(R.string.ssh_error_auth_rejected)
            }
            if (session.permanent) {
                authStopped = true
                detail = detail + "\n" + stringResource(R.string.ssh_error_auth_stopped)
            }
        }
        is SessionError.Fingerprint -> {
            title = stringResource(R.string.ssh_error_fingerprint_title)
            detail = stringResource(R.string.ssh_hostkey_mismatch_body)
        }
        is SessionError.KeyBlocked -> {
            title = stringResource(R.string.ssh_error_key_title)
            detail = when (error.reason) {
                KeyBlockReason.KEY_UUID_MISSING -> stringResource(R.string.ssh_error_key_uuid_missing)
                KeyBlockReason.KEY_DELETED -> stringResource(R.string.ssh_error_key_deleted)
                KeyBlockReason.KEY_PUBLIC_ONLY -> stringResource(R.string.ssh_error_key_public_only)
            }
        }
        SessionError.ProtectFailed -> {
            title = stringResource(R.string.ssh_error_protect_title)
            detail = stringResource(R.string.ssh_error_protect_fix)
        }
        is SessionError.RouteBlocked -> {
            title = stringResource(R.string.ssh_error_route_title)
            detail = blockReasonLabel(error.decision.reason)
        }
        is SessionError.SessionLimit -> {
            title = stringResource(R.string.ssh_block_title)
            detail = if (error.perHost) {
                stringResource(R.string.ssh_error_limit_host)
            } else {
                stringResource(R.string.ssh_error_limit_total)
            }
        }
        is SessionError.AddressInvalid -> {
            title = stringResource(R.string.ssh_error_route_title)
            detail = stringResource(R.string.ssh_error_address_invalid, error.reason)
        }
        is SessionError.Protocol -> {
            title = stringResource(R.string.ssh_error_timeout_title)
            detail = stringResource(R.string.ssh_error_protocol, error.message)
        }
        SessionError.HostMissing, null -> {
            title = stringResource(R.string.ssh_error_timeout_title)
            detail = stringResource(R.string.ssh_error_host_missing)
        }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = StarveilSpacing.pageMargin)
            .testTag("ssh-error-frame"),
    ) {
        Spacer(modifier = Modifier.height(StarveilSpacing.secondaryTitleToContent))
        SessionHeader(session)
        Spacer(modifier = Modifier.height(StarveilSpacing.lg))
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.Icon(
                imageVector = StarveilIcons.Warning,
                contentDescription = null,
                tint = StarveilColors.err,
                modifier = Modifier.size(StarveilSpacing.sshGlyphSize),
            )
            Spacer(modifier = Modifier.width(StarveilSpacing.sm))
            Text(
                text = title,
                style = StarveilType.rowTitle,
                color = StarveilColors.errInk,
                modifier = Modifier.testTag("ssh-error-title"),
            )
        }
        Spacer(modifier = Modifier.height(StarveilSpacing.sm))
        Text(
            text = detail,
            style = StarveilType.rowSub,
            color = StarveilColors.ink2,
            modifier = Modifier.testTag("ssh-error-detail"),
        )
        if (error is SessionError.Fingerprint) {
            Spacer(modifier = Modifier.height(StarveilSpacing.md))
            StarveilCard(shape = StarveilShapes.sshCard) {
                Column(modifier = Modifier.padding(StarveilSpacing.cardInset)) {
                    Text(
                        stringResource(R.string.ssh_hostkey_mismatch_old),
                        style = SshLabelStyle,
                        color = StarveilColors.ink2,
                    )
                    Text(error.oldPin.fingerprint, style = StarveilType.mono, color = StarveilColors.ink)
                    Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                    Text(
                        stringResource(R.string.ssh_hostkey_mismatch_new),
                        style = SshLabelStyle,
                        color = StarveilColors.ink2,
                    )
                    Text(error.presentedFingerprint, style = StarveilType.mono, color = StarveilColors.ink)
                }
            }
        }
        Spacer(modifier = Modifier.height(StarveilSpacing.lg))
        if (authStopped) {
            StarveilButton(
                text = stringResource(R.string.ssh_error_auth_manual_retry),
                onClick = { onManualRetry(session.uuid) },
                confirm = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(StarveilSpacing.buttonHeight)
                    .testTag("ssh-error-manual-retry"),
            )
        } else {
            StarveilButton(
                text = stringResource(R.string.ssh_error_retry),
                onClick = { onRetry(session.uuid) },
                confirm = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(StarveilSpacing.buttonHeight)
                    .testTag("ssh-error-retry"),
            )
        }
    }
}

// ---------------------------------------------------------------- session sheet

@Composable
internal fun SshSessionSheet(
    sessions: List<SessionUi>,
    onSwitch: (String) -> Unit,
    onNewSession: () -> Unit,
    onEnd: (SessionUi) -> Unit,
    onDone: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDone,
        containerColor = StarveilColors.card,
        shape = StarveilShapes.sshDialog,
        modifier = Modifier.testTag("ssh-session-sheet"),
        title = {
            Text(
                text = stringResource(R.string.ssh_sessions_title, sessions.size),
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
                    text = stringResource(R.string.ssh_sessions_subtitle),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                sessions.forEachIndexed { index, session ->
                    if (index > 0) StarveilDivider(startInset = StarveilSpacing.none)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = StarveilSpacing.sshRowMinHeight)
                            .clickable(role = Role.Button) { onSwitch(session.uuid) }
                            .padding(vertical = StarveilSpacing.sm)
                            .testTag("ssh-session-row-${session.uuid}"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = session.hostName + " · " + session.tmuxName,
                                style = StarveilType.rowTitle,
                                color = StarveilColors.ink,
                            )
                            Spacer(modifier = Modifier.height(StarveilSpacing.xxs))
                            Text(
                                text = sessionStateLabel(session),
                                style = StarveilType.rowSub,
                                color = StarveilColors.ink2,
                            )
                        }
                        StarveilTextAction(
                            text = stringResource(R.string.ssh_session_end),
                            onClick = { onEnd(session) },
                            color = StarveilColors.errInk,
                            modifier = Modifier.testTag("ssh-session-end-${session.uuid}"),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                StarveilButton(
                    text = stringResource(R.string.ssh_session_new),
                    onClick = onNewSession,
                    confirm = true,
                    wide = true,
                    shape = StarveilShapes.sshButton,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(StarveilSpacing.buttonHeight)
                        .testTag("ssh-session-new"),
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                StarveilButton(
                    text = stringResource(R.string.ssh_session_done),
                    onClick = onDone,
                    secondary = true,
                    wide = true,
                    shape = StarveilShapes.sshButton,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(StarveilSpacing.buttonHeight)
                        .testTag("ssh-session-done"),
                )
            }
        },
        confirmButton = {},
        dismissButton = {},
    )
}

@Composable
internal fun sessionStateLabel(session: SessionUi): String {
    val route = routeLabel(session.route, session.routeSnapshot.nodeName, session.routeSnapshot.nodeServer)
    val state = when (session.phase) {
        SessionPhase.CONNECTING -> stringResource(R.string.ssh_session_state_connecting)
        SessionPhase.CONNECTED -> stringResource(R.string.ssh_session_state_connected)
        SessionPhase.RECONNECTING -> stringResource(R.string.ssh_session_state_reconnecting)
        SessionPhase.SUSPENDED -> stringResource(R.string.ssh_session_state_suspended)
        SessionPhase.RETAINED -> stringResource(R.string.ssh_session_state_retained)
        SessionPhase.FAILED -> stringResource(R.string.ssh_session_state_failed)
        SessionPhase.RESTORED -> stringResource(R.string.ssh_session_state_restored)
    }
    val current = if (session.isCurrent) " · " + stringResource(R.string.ssh_session_current) else ""
    return stringResource(R.string.ssh_session_row_meta, route, state, current.trimStart(' ', '·').ifEmpty { "-" })
}

@Composable
internal fun SshDisconnectConfirmDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    SshConfirmDialog(
        title = stringResource(R.string.ssh_disconnect_confirm_title),
        text = stringResource(R.string.ssh_disconnect_confirm_text),
        confirmLabel = stringResource(R.string.ssh_disconnect_confirm_ok),
        destructive = true,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    )
}

@Composable
internal fun SshEndSessionConfirmDialog(
    multiplexer: Multiplexer?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val text = when (multiplexer) {
        Multiplexer.TMUX -> stringResource(R.string.ssh_session_end_confirm_tmux)
        Multiplexer.SCREEN -> stringResource(R.string.ssh_session_end_confirm_screen)
        Multiplexer.NONE, null -> stringResource(R.string.ssh_session_end_confirm_plain)
    }
    SshConfirmDialog(
        title = stringResource(R.string.ssh_session_end),
        text = text,
        confirmLabel = stringResource(R.string.ssh_session_end_confirm_ok),
        destructive = true,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    )
}
