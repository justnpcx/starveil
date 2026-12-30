package com.justnpcx.starveil.feature.ssh.ui

import com.justnpcx.starveil.core.ui.theme.runtimeSp
import com.justnpcx.starveil.core.ui.components.StarveilDialog

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.app.NotificationManagerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justnpcx.starveil.core.ui.components.StarveilButton
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.components.StarveilDivider
import com.justnpcx.starveil.core.ui.components.StarveilDropdownMenuItem
import com.justnpcx.starveil.core.ui.components.StarveilSnackbarHost
import com.justnpcx.starveil.core.ui.components.StarveilTextAction
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.ProvideTerminalTheme
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilFonts
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.theme.TerminalColorsAccess
import com.justnpcx.starveil.core.ui.theme.TerminalDimens
import com.justnpcx.starveil.core.ui.util.readClipboardRawText
import com.justnpcx.starveil.core.ui.util.writeSensitiveClipboard
import com.justnpcx.starveil.feature.ssh.R
import com.justnpcx.starveil.feature.ssh.connect.AuthFailure
import com.justnpcx.starveil.feature.ssh.connect.KeyBlockReason
import com.justnpcx.starveil.feature.ssh.connect.Multiplexer
import com.justnpcx.starveil.feature.ssh.connect.SshAuthMethod
import com.justnpcx.starveil.feature.ssh.connect.SshRoute
import com.justnpcx.starveil.feature.ssh.connect.SuspendReason
import com.justnpcx.starveil.feature.ssh.data.SshHostEntity
import com.justnpcx.starveil.feature.ssh.prefs.TerminalPrefsStore
import com.justnpcx.starveil.feature.ssh.session.ConnectStep
import com.justnpcx.starveil.feature.ssh.session.InteractionRequest
import com.justnpcx.starveil.feature.ssh.session.InteractionResponse
import com.justnpcx.starveil.feature.ssh.session.PendingInteraction
import com.justnpcx.starveil.feature.ssh.session.RetainReason
import com.justnpcx.starveil.feature.ssh.session.SessionBanner
import com.justnpcx.starveil.feature.ssh.session.SessionError
import com.justnpcx.starveil.feature.ssh.session.SessionPhase
import com.justnpcx.starveil.feature.ssh.session.SessionUi
import com.justnpcx.starveil.feature.ssh.ui.terminal.CommandsGuideStore
import com.justnpcx.starveil.feature.ssh.ui.terminal.CtrlState
import com.justnpcx.starveil.feature.ssh.ui.terminal.FontScope
import com.justnpcx.starveil.feature.ssh.ui.terminal.InsertPlan
import com.justnpcx.starveil.feature.ssh.ui.terminal.KeyBytes
import com.justnpcx.starveil.feature.ssh.ui.terminal.KeyId
import com.justnpcx.starveil.feature.ssh.ui.terminal.KeybarPreset
import kotlinx.coroutines.launch
import com.justnpcx.starveil.feature.ssh.ui.terminal.LinkTarget
import com.justnpcx.starveil.feature.ssh.ui.terminal.ModifierState
import com.justnpcx.starveil.feature.ssh.ui.terminal.Osc52Decision
import com.justnpcx.starveil.feature.ssh.ui.terminal.Osc52Policy
import com.justnpcx.starveil.feature.ssh.ui.terminal.TerminalFontMath
import com.justnpcx.starveil.feature.ssh.ui.terminal.TerminalFontSheet
import com.justnpcx.starveil.feature.ssh.ui.terminal.TerminalGuideRow
import com.justnpcx.starveil.feature.ssh.ui.terminal.TerminalGuideStore
import com.justnpcx.starveil.feature.ssh.ui.terminal.TerminalInputPipeline
import com.justnpcx.starveil.feature.ssh.ui.terminal.TerminalKeyBar
import com.justnpcx.starveil.feature.ssh.ui.terminal.TerminalLinkDialog
import com.justnpcx.starveil.feature.ssh.ui.terminal.TerminalSpec
import com.justnpcx.starveil.feature.ssh.ui.terminal.TerminalToolbar
import com.justnpcx.starveil.feature.ssh.ui.terminal.TerminalTopBar
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import org.connectbot.terminal.ComposeController
import org.connectbot.terminal.Terminal
import org.connectbot.terminal.TerminalEmulator

private fun notificationsEnabled(context: Context): Boolean =
    NotificationManagerCompat.from(context).areNotificationsEnabled()

@Composable
fun TerminalScreen(
    viewModel: TerminalViewModel = hiltViewModel(),
    onBack: () -> Unit = {},
    onOpenSettings: (String) -> Unit = {},
    onOpenHelp: () -> Unit = {},
    onOpenEdit: (String) -> Unit = {},
    onOpenFiles: (hostUuid: String, sessionUuid: String) -> Unit = { _, _ -> },
    onOpenForward: (hostUuid: String, sessionUuid: String) -> Unit = { _, _ -> },
    emulatorOverride: TerminalEmulator? = null,
) {
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val interactions by viewModel.interactions.collectAsStateWithLifecycle()
    val limitError by viewModel.limitError.collectAsStateWithLifecycle()
    val host by viewModel.host.collectAsStateWithLifecycle()
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val snippets by viewModel.snippets.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var sheetOpen by remember { mutableStateOf(false) }
    var commandsOpen by remember { mutableStateOf(false) }
    var pendingInsert by remember { mutableStateOf<InsertPlan.Warn?>(null) }
    var focusTerminalNonce by remember { mutableStateOf(0) }
    val commandsGuideStore = remember(context) { CommandsGuideStore(context) }
    var commandsGuideSeen by remember { mutableStateOf(commandsGuideStore.seen()) }
    val osc52Policy = remember(viewModel) { Osc52Policy() }
    var menuOpen by remember { mutableStateOf(false) }
    var pendingDisconnect by remember { mutableStateOf<String?>(null) }
    var pendingEnd by remember { mutableStateOf<SessionUi?>(null) }
    var fontSheetOpen by remember { mutableStateOf(false) }
    var linkTarget by remember { mutableStateOf<LinkTarget?>(null) }
    var askedNotifications by rememberSaveable { mutableStateOf(false) }
    var notifEnabled by remember { mutableStateOf(notificationsEnabled(context)) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    fun showFeedback(message: String) {
        snackbar.currentSnackbarData?.dismiss()
        scope.launch { snackbar.showSnackbar(message) }
    }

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

    BackHandler(enabled = pending?.visible == true) {
        pending?.let { viewModel.dismissInteraction(it.request.sessionUuid) }
    }

    // OSC 52: only a host whose effective switch is on may write the clipboard.
    val hostRef = rememberUpdatedState(host)
    LaunchedEffect(viewModel) {
        viewModel.osc52Copy.collect { copy ->
            val h = hostRef.value
            val enabled = h != null && h.osc52Effective == 1
            when (val decision = osc52Policy.evaluate(enabled, copy.text)) {
                is Osc52Decision.Write -> {
                    writeSensitiveClipboard(context, decision.text, "Starveil terminal")
                    showFeedback(
                        context.getString(R.string.ssh_toast_osc52_copied, h?.name.orEmpty()),
                    )
                }
                is Osc52Decision.Dropped -> {
                    if (decision.notify) {
                        showFeedback(context.getString(R.string.ssh_toast_osc52_dropped))
                    }
                }
                Osc52Decision.IgnoredDisabled, Osc52Decision.IgnoredReadRequest -> Unit
            }
        }
    }

    val scheme = host?.colorScheme ?: prefs.colorScheme
    ProvideTerminalTheme(scheme) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        val colors = TerminalColorsAccess.current
        val menuColors = MenuDefaults.itemColors(
            textColor = colors.fg,
            leadingIconColor = colors.secondary,
            trailingIconColor = colors.secondary,
            disabledTextColor = colors.muted,
            disabledLeadingIconColor = colors.muted,
            disabledTrailingIconColor = colors.muted,
        )
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.pageBg)
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                .testTag("ssh-terminal-screen"),
        ) {
            val screenWidthDp = maxWidth.value
            val availableWidthDp = (screenWidthDp - TerminalSpec.TERMINAL_HORIZONTAL_PAD_DP).toDouble()
            val autoFont = TerminalFontMath.autoFontSize(screenWidthDp)
            val effectiveFont = TerminalFontMath.effectiveFontSize(
                host?.fontSizeDp,
                prefs.fontSizeDp,
                screenWidthDp,
            )
            var fontOverride by remember { mutableStateOf<Double?>(null) }
            val shownFont = fontOverride ?: effectiveFont
            LaunchedEffect(host?.fontSizeDp, prefs.fontSizeDp) { fontOverride = null }

            val guideStore = remember(context) { TerminalGuideStore(context) }
            var guideDismissed by remember { mutableStateOf(guideStore.dismissed()) }

            val connected = current?.phase == SessionPhase.CONNECTED
            val emulator = remember(current?.uuid, connected, emulatorOverride) {
                emulatorOverride ?: if (connected && current != null) {
                    viewModel.emulatorFor(current.uuid)
                } else {
                    null
                }
            }

            fun applyFont(scope: FontScope, dp: Double?) {
                fontOverride = dp
                when (scope) {
                    FontScope.GLOBAL -> viewModel.setGlobalFontSize(dp)
                    FontScope.HOST -> viewModel.hostUuid?.let { viewModel.setHostFontSize(it, dp) }
                }
            }
            fun focusTerminal() {
                focusTerminalNonce += 1
            }
            fun sendPlan(plan: InsertPlan) {
                val emu = emulator
                val session = current
                if (emu == null || session == null) return
                when (plan) {
                    is InsertPlan.Send -> {
                        viewModel.sendKey(session.uuid, plan.payload)
                        if (plan.removed) {
                            showFeedback(context.getString(R.string.ssh_toast_paste_sanitized))
                        }
                        focusTerminal()
                    }
                    is InsertPlan.Warn -> pendingInsert = plan
                    InsertPlan.TooLarge -> showFeedback(
                        context.getString(R.string.ssh_paste_too_large),
                    )
                    InsertPlan.Empty -> Unit
                }
            }
            fun insertText(text: String) {
                val emu = emulator ?: return
                if (current == null) return
                sendPlan(TerminalInputPipeline.prepare(text, emu.isBracketedPasteEnabled))
            }
            fun doCopy(text: String, toastRes: Int) {
                if (text.isBlank()) {
                    showFeedback(context.getString(R.string.ssh_toast_nothing_copy))
                } else {
                    writeSensitiveClipboard(context, text, "Starveil terminal")
                    showFeedback(context.getString(toastRes))
                }
            }
            fun doPaste() {
                val text = readClipboardRawText(context)
                val emu = emulator
                val session = current
                if (text.isNullOrEmpty()) {
                    showFeedback(context.getString(R.string.ssh_toast_nothing_paste))
                    return
                }
                if (emu == null || session == null) {
                    showFeedback(context.getString(R.string.ssh_paste_failed))
                    return
                }
                sendPlan(TerminalInputPipeline.prepare(text, emu.isBracketedPasteEnabled))
            }
            fun doShare() {
                val text = emulator?.getVisibleText().orEmpty()
                if (text.isBlank()) {
                    showFeedback(context.getString(R.string.ssh_toast_nothing_copy))
                    return
                }
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, text)
                }
                runCatching {
                    context.startActivity(
                        Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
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
                Column(modifier = Modifier.fillMaxSize()) {
                    val statusText = if (connected) {
                        stringResource(R.string.ssh_terminal_status_connected)
                    } else {
                        stringResource(R.string.ssh_terminal_status_disconnected)
                    }
                    val baseRouteText = current?.let {
                        routeLabel(it.route, it.routeSnapshot.nodeName, it.routeSnapshot.nodeServer)
                    } ?: routeLabel(
                        SshRoute.fromStorage(host?.route),
                        host?.nodeName,
                        host?.nodeServer,
                    )
                    val routeText = if (current != null && current.jumpHostNames.isNotEmpty()) {
                        stringResource(
                            R.string.ssh_jump_subline,
                            current.jumpHostNames.joinToString(" → "),
                            baseRouteText,
                        )
                    } else {
                        baseRouteText
                    }
                    TerminalTopBar(
                        hostName = current?.hostName ?: host?.name ?: "",
                        statusText = statusText,
                        connected = connected,
                        routeText = routeText,
                        userAtAddress = "${current?.username ?: host?.username ?: ""}@" +
                            "${current?.hostAddress ?: host?.address ?: ""}",
                        hasSession = current != null,
                        onBack = onBack,
                        onDisconnect = { current?.let { pendingDisconnect = it.uuid } },
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.secondaryTitleToContent))
                    TerminalToolbar(
                        sessionsText = stringResource(R.string.ssh_sessions_title, sessions.size),
                        onSessions = { sheetOpen = true },
                        onCommands = { commandsOpen = true },
                        onFontSize = { fontSheetOpen = true },
                        onSettings = {
                            (viewModel.hostUuid ?: current?.hostUuid)?.let { onOpenSettings(it) }
                        },
                        menuOpen = menuOpen,
                        onMenuOpen = { menuOpen = true },
                        onMenuDismiss = { menuOpen = false },
                        moreMenu = {
                            StarveilDropdownMenuItem(
                                text = { Text(stringResource(R.string.ssh_menu_copy_visible)) },
                                enabled = emulator != null,
                                colors = menuColors,
                                onClick = {
                                    menuOpen = false
                                    emulator?.let {
                                        doCopy(it.getVisibleText(), R.string.ssh_toast_copied_visible)
                                    }
                                },
                                modifier = Modifier.testTag("ssh-menu-copy-visible"),
                            )
                            StarveilDropdownMenuItem(
                                text = { Text(stringResource(R.string.ssh_menu_copy_all)) },
                                enabled = emulator != null,
                                colors = menuColors,
                                onClick = {
                                    menuOpen = false
                                    emulator?.let {
                                        doCopy(it.getFullText(), R.string.ssh_toast_copied_all)
                                    }
                                },
                                modifier = Modifier.testTag("ssh-menu-copy-all"),
                            )
                            StarveilDropdownMenuItem(
                                text = { Text(stringResource(R.string.ssh_menu_paste)) },
                                enabled = emulator != null,
                                colors = menuColors,
                                onClick = {
                                    menuOpen = false
                                    doPaste()
                                },
                                modifier = Modifier.testTag("ssh-menu-paste"),
                            )
                            StarveilDropdownMenuItem(
                                text = { Text(stringResource(R.string.ssh_menu_share)) },
                                enabled = emulator != null,
                                colors = menuColors,
                                onClick = {
                                    menuOpen = false
                                    doShare()
                                },
                                modifier = Modifier.testTag("ssh-menu-share"),
                            )
                            StarveilDropdownMenuItem(
                                text = { Text(stringResource(R.string.ssh_menu_files)) },
                                enabled = connected && current != null,
                                colors = menuColors,
                                onClick = {
                                    menuOpen = false
                                    current?.let { onOpenFiles(it.hostUuid, it.uuid) }
                                },
                                modifier = Modifier.testTag("ssh-menu-files"),
                            )
                            StarveilDropdownMenuItem(
                                text = { Text(stringResource(R.string.ssh_menu_forward)) },
                                enabled = connected && current != null,
                                colors = menuColors,
                                onClick = {
                                    menuOpen = false
                                    current?.let { onOpenForward(it.hostUuid, it.uuid) }
                                },
                                modifier = Modifier.testTag("ssh-menu-forward"),
                            )
                            StarveilDivider()
                            StarveilDropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.ssh_disconnect),
                                        color = colors.err,
                                    )
                                },
                                enabled = current != null,
                                colors = menuColors,
                                onClick = {
                                    menuOpen = false
                                    current?.let { pendingDisconnect = it.uuid }
                                },
                                modifier = Modifier.testTag("ssh-menu-disconnect"),
                            )
                        },
                    )
                    if (connected && !guideDismissed) {
                        TerminalGuideRow(
                            onDismiss = {
                                guideDismissed = true
                                guideStore.dismiss()
                            },
                        )
                    }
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
                        viewModel = viewModel,
                        prefs = prefs,
                        host = host,
                        emulator = emulator,
                        effectiveFontDp = shownFont,
                        availableWidthDp = availableWidthDp,
                        onFontSizePinch = { candidateDp ->
                            val snapped = TerminalFontMath.snapPinch(candidateDp)
                            val scope = if (host?.fontSizeDp != null) FontScope.HOST else FontScope.GLOBAL
                            applyFont(scope, snapped)
                        },
                        onOpenLink = { linkTarget = it },
                        onOpenHelp = onOpenHelp,
                        onPasteRequest = { doPaste() },
                        focusTerminalNonce = focusTerminalNonce,
                        onOpenEdit = onOpenEdit,
                        onCopyFeedback = { message -> showFeedback(message) },
                    )
                }
            }

            if (visiblePending != null && mismatch == null) {
                val req = visiblePending.request
                SshInteractionDialog(
                    request = req,
                    onResolve = { resp ->
                        viewModel.resolveInteraction(req.sessionUuid, resp)
                        if (req is InteractionRequest.RouteBlocked &&
                            resp is InteractionResponse.Block &&
                            resp.action == com.justnpcx.starveil.feature.ssh.connect.BlockAction.CHANGE_NODE &&
                            req.hostUuid.isNotEmpty()
                        ) {
                            onOpenEdit(req.hostUuid)
                        }
                    },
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
                            showFeedback(context.getString(R.string.ssh_terminal_status_disconnected))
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
                        showFeedback(context.getString(R.string.ssh_terminal_status_disconnected))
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
                StarveilDialog(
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
                            modifier = Modifier.heightIn(min = StarveilSpacing.buttonHeight),
                        )
                    },
                )
            }

            if (fontSheetOpen) {
                TerminalFontSheet(
                    autoFontDp = autoFont,
                    initialFontDp = shownFont,
                    availableWidthDp = availableWidthDp,
                    globalPref = prefs.fontSizeDp,
                    hostOverride = host?.fontSizeDp,
                    hasHost = viewModel.hostUuid != null,
                    onValueChange = { scope, dp -> applyFont(scope, dp) },
                    onScopeChange = { scope, dp -> applyFont(scope, dp) },
                    onReset = { scope ->
                        fontOverride = null
                        applyFont(scope, null)
                    },
                    onDismiss = { fontSheetOpen = false },
                )
            }

            linkTarget?.let { target ->
                TerminalLinkDialog(
                    target = target,
                    onDismiss = { linkTarget = null },
                    onOpen = { url ->
                        linkTarget = null
                        val uri = runCatching { Uri.parse(url) }.getOrNull()
                        val schemeOk = uri?.scheme?.lowercase() in setOf("http", "https")
                        if (uri != null && schemeOk) {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, uri)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            }.onFailure {
                                showFeedback(context.getString(R.string.ssh_toast_link_open_failed))
                            }
                        } else {
                            showFeedback(context.getString(R.string.ssh_toast_link_open_failed))
                        }
                    },
                )
            }
            if (commandsOpen) {
                SshCommandsSheet(
                    snippets = snippets,
                    hostUuid = viewModel.hostUuid ?: current?.hostUuid,
                    guideSeen = commandsGuideSeen,
                    onGuideDismiss = {
                        commandsGuideSeen = true
                        commandsGuideStore.markSeen()
                    },
                    onInsert = { snippet ->
                        commandsOpen = false
                        insertText(snippet.command)
                    },
                    onSave = { req -> viewModel.saveSnippet(req) },
                    onToggle = { snippet, enabled ->
                        viewModel.setSnippetEnabled(snippet.uuid, enabled)
                    },
                    onDelete = { snippet -> viewModel.deleteSnippet(snippet.uuid) },
                    onDismiss = { commandsOpen = false },
                )
            }

            pendingInsert?.let { plan ->
                SshInsertWarningDialog(
                    plan = plan,
                    onConfirm = {
                        pendingInsert = null
                        val session = current
                        if (session != null) {
                            viewModel.sendKey(session.uuid, plan.payload)
                            if (plan.removed) {
                                showFeedback(context.getString(R.string.ssh_toast_paste_sanitized))
                            }
                            focusTerminal()
                        }
                    },
                    onDismiss = { pendingInsert = null },
                )
            }
            StarveilSnackbarHost(
                hostState = snackbar,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = StarveilSpacing.navContentInset)
                    .testTag("ssh-terminal-snackbar"),
            )
        }
        }
    }
}

@Composable
private fun SshInsertWarningDialog(
    plan: InsertPlan.Warn,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val title = if (plan.singleLine) {
        stringResource(R.string.ssh_paste_control_title)
    } else {
        stringResource(R.string.ssh_paste_multiline_title)
    }
    val body = if (plan.singleLine) {
        stringResource(R.string.ssh_paste_control_text)
    } else {
        stringResource(R.string.ssh_paste_multiline_text, plan.lineCount) +
            if (plan.removed) stringResource(R.string.ssh_paste_multiline_control_suffix) else ""
    }
    StarveilDialog(
        onDismissRequest = onDismiss,
        containerColor = StarveilColors.card,
        shape = StarveilShapes.sshDialog,
        modifier = Modifier.testTag("ssh-paste-warning-dialog"),
        title = {
            Text(
                text = title,
                style = StarveilType.dialogTitle,
                color = StarveilColors.ink,
            )
        },
        text = {
            Text(
                text = body,
                style = StarveilType.rowSub,
                color = StarveilColors.ink2,
                modifier = Modifier.testTag("ssh-paste-warning-text"),
            )
        },
        confirmButton = {
            StarveilButton(
                text = stringResource(R.string.ssh_paste_fill),
                onClick = onConfirm,
                confirm = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier
                    .heightIn(min = StarveilSpacing.buttonHeight)
                    .testTag("ssh-paste-confirm"),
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
                    .testTag("ssh-paste-cancel"),
            )
        },
    )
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
    viewModel: TerminalViewModel? = null,
    prefs: TerminalPrefsStore.TerminalPrefs? = null,
    host: SshHostEntity? = null,
    emulator: TerminalEmulator? = null,
    effectiveFontDp: Double = 13.0,
    availableWidthDp: Double = 344.0,
    onFontSizePinch: (Double) -> Unit = {},
    onOpenLink: (LinkTarget) -> Unit = {},
    onOpenHelp: () -> Unit = {},
    onPasteRequest: () -> Unit = {},
    focusTerminalNonce: Int = 0,
    onOpenEdit: (String) -> Unit = {},
    onCopyFeedback: (String) -> Unit = {},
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
            SessionPhase.CONNECTED -> if (viewModel != null && prefs != null && emulator != null) {
                ConnectedTerminalContent(
                    session = session,
                    viewModel = viewModel,
                    prefs = prefs,
                    host = host,
                    emulator = emulator,
                    effectiveFontDp = effectiveFontDp,
                    availableWidthDp = availableWidthDp,
                    onFontSizePinch = onFontSizePinch,
                    onOpenLink = onOpenLink,
                    onOpenHelp = onOpenHelp,
                    onPasteRequest = onPasteRequest,
                    focusTerminalNonce = focusTerminalNonce,
                    onCopyFeedback = onCopyFeedback,
                )
            } else {
                ConnectedContent(session, onSendLine)
            }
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
                onEdit = {
                    val uuid = session.hostUuid
                    if (uuid.isNotEmpty()) onOpenEdit(uuid)
                },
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
        val baseRoute = routeLabel(
            session.route,
            session.routeSnapshot.nodeName,
            session.routeSnapshot.nodeServer,
        )
        val routeText = if (session.jumpHostNames.isNotEmpty()) {
            stringResource(
                R.string.ssh_jump_subline,
                session.jumpHostNames.joinToString(" → "),
                baseRoute,
            )
        } else {
            baseRoute
        }
        Text(
            text = routeText + " · " + session.tmuxName,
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
            RetainReason.HOST_DELETED_BY_SYNC -> stringResource(R.string.ssh_banner_retained_host_deleted)
        }
        is SessionBanner.TmuxNameChanged -> stringResource(R.string.ssh_banner_tmux_name_changed, banner.newName)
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
                        .heightIn(min = StarveilSpacing.sshFieldMinHeight)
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
private fun ConnectedTerminalContent(
    session: SessionUi,
    viewModel: TerminalViewModel,
    prefs: TerminalPrefsStore.TerminalPrefs,
    host: SshHostEntity?,
    emulator: TerminalEmulator,
    effectiveFontDp: Double,
    availableWidthDp: Double,
    onFontSizePinch: (Double) -> Unit,
    onOpenLink: (LinkTarget) -> Unit,
    onOpenHelp: () -> Unit,
    onPasteRequest: () -> Unit,
    focusTerminalNonce: Int,
    onCopyFeedback: (String) -> Unit,
) {
    val context = LocalContext.current
    val colors = TerminalColorsAccess.current
    val density = LocalDensity.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val view = LocalView.current
    val configuration = LocalConfiguration.current
    val focusRequester = remember(session.uuid) { FocusRequester() }
    val typeface = remember(context) { StarveilFonts.terminalTypeface(context) }
    val modifierState = remember(session.uuid) { mutableStateOf(ModifierState()) }
    val composeControllerState = remember(session.uuid) { mutableStateOf<ComposeController?>(null) }
    val previousBuffer = remember(session.uuid) { object { var value = "" } }
    var composeBuffer by remember(session.uuid) { mutableStateOf("") }
    var softKeyboardVisible by remember(session.uuid) { mutableStateOf(true) }

    val ctrlArmedMessage = stringResource(R.string.ssh_key_ctrl_armed)
    val ctrlLockedMessage = stringResource(R.string.ssh_key_ctrl_locked)

    LaunchedEffect(session.uuid) {
        modifierState.value = ModifierState()
    }

    LaunchedEffect(emulator, colors) {
        emulator.setAnsiPalette(colors.ansi.map { it.toArgb() }.toIntArray())
        emulator.setDefaultColors(colors.terminalInk.toArgb(), colors.terminalBg.toArgb())
    }

    val composeController = composeControllerState.value
    LaunchedEffect(composeController, prefs.inputMode) {
        val c = composeController ?: return@LaunchedEffect
        if (prefs.inputMode == "raw") {
            if (c.isComposeModeActive) c.stopComposeMode()
        } else {
            if (!c.isComposeModeActive) c.startComposeMode()
        }
    }

    DisposableEffect(session.uuid, viewModel) {
        val handler: (String, ByteArray) -> Unit = { uuid, bytes ->
            if (uuid != session.uuid) {
                viewModel.sendKey(uuid, bytes)
            } else {
                val current = modifierState.value
                val (out, next) = KeyBytes.transformKeyboardInput(bytes, current)
                if (next != current) modifierState.value = next
                viewModel.sendKey(uuid, out)
            }
        }
        viewModel.keyboardInputHandler = handler
        onDispose {
            if (viewModel.keyboardInputHandler === handler) viewModel.keyboardInputHandler = null
        }
    }

    DisposableEffect(lifecycleOwner, session.uuid) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                modifierState.value = modifierState.value.clearOneShot()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val handleKey: (KeyId) -> Unit = { id ->
        val controller = composeControllerState.value
        val buffer = composeBuffer
        if (buffer.isNotEmpty() && controller != null) {
            when (id) {
                KeyId.ESC -> {
                    controller.cancelComposition()
                    composeBuffer = ""
                }
                KeyId.CTRL_C -> {
                    controller.cancelComposition()
                    composeBuffer = ""
                    modifierState.value = modifierState.value.clearOneShot()
                    viewModel.sendKey(session.uuid, KeyBytes.bytesFor(KeyId.CTRL_C))
                }
                else -> {
                    controller.cancelComposition()
                    composeBuffer = ""
                    val (bytes, next) = KeyBytes.encodeKey(id, modifierState.value)
                    modifierState.value = next
                    if (bytes.isNotEmpty()) viewModel.sendKey(session.uuid, bytes)
                }
            }
        } else {
            val (bytes, next) = KeyBytes.encodeKey(id, modifierState.value)
            modifierState.value = next
            if (bytes.isNotEmpty()) viewModel.sendKey(session.uuid, bytes)
        }
    }

    LaunchedEffect(focusTerminalNonce) {
        if (focusTerminalNonce > 0) {
            softKeyboardVisible = true
            focusRequester.requestFocus()
            keyboardController?.show()
        }
    }

    val doPaste: () -> Unit = onPasteRequest

    val fontScale = density.fontScale
    val initialSp = runtimeSp((effectiveFontDp / fontScale).toFloat())
    val minSp = runtimeSp((TerminalSpec.MIN_FONT_DP / fontScale).toFloat())
    val maxSp = runtimeSp((TerminalSpec.MAX_FONT_DP / fontScale).toFloat())
    val hardwareKeyboard = configuration.hardKeyboardHidden == Configuration.HARDKEYBOARDHIDDEN_NO &&
        configuration.keyboard != Configuration.KEYBOARD_NOKEYS

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("ssh-connected-frame"),
    ) {
        BannerIfAny(session)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(
                    horizontal = TerminalDimens.terminalPadH,
                    vertical = TerminalDimens.terminalPadV,
                ),
        ) {
            Terminal(
                terminalEmulator = emulator,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("ssh-terminal-view"),
                typeface = typeface,
                initialFontSize = initialSp,
                minFontSize = minSp,
                maxFontSize = maxSp,
                backgroundColor = colors.terminalBg,
                foregroundColor = colors.terminalInk,
                selectionBackgroundColor = colors.selectionBg,
                selectionForegroundColor = colors.selectionFg,
                keyboardEnabled = true,
                showSoftKeyboard = softKeyboardVisible,
                focusRequester = focusRequester,
                onTerminalTap = {
                    softKeyboardVisible = true
                    focusRequester.requestFocus()
                    keyboardController?.show()
                },
                onImeVisibilityChanged = { visible ->
                    if (!visible) softKeyboardVisible = false
                },
                onHyperlinkClickWithText = { url, anchor ->
                    onOpenLink(LinkTarget(url, anchor))
                },
                onComposeControllerAvailable = { controller ->
                    composeControllerState.value = controller
                },
                onComposeBufferChanged = { buffer ->
                    val prev = previousBuffer.value
                    if ((buffer.isNotEmpty() && buffer != prev) ||
                        (prev.isNotEmpty() && buffer.isEmpty())
                    ) {
                        modifierState.value = modifierState.value.clearOneShot()
                    }
                    previousBuffer.value = buffer
                    composeBuffer = buffer
                },
                onPasteRequest = doPaste,
                cursorBlinkEnabled = false,
                cursorColor = colors.accent,
                composeOverlayColor = colors.composeOverlayBg,
                composeOverlayTextColor = colors.composeOverlayText,
                selectionMenuContainerColor = colors.card,
                selectionMenuContentColor = colors.fg,
                onFontSizeChange = { candidateSp ->
                    onFontSizePinch(candidateSp.toDouble() * fontScale)
                },
                onCopyToClipboard = { text ->
                    writeSensitiveClipboard(context, text, "Starveil terminal")
                    onCopyFeedback(context.getString(R.string.ssh_toast_copied_selection))
                },
            )
        }
        if (!hardwareKeyboard) {
            TerminalKeyBar(
                preset = KeybarPreset.fromId(prefs.keybarPreset),
                ctrlB = prefs.keybarCtrlB,
                alt = prefs.keybarAlt,
                modifiers = modifierState.value,
                onTapCtrl = {
                    val next = modifierState.value.tapCtrl()
                    modifierState.value = next
                    if (next.ctrl == CtrlState.ARMED) {
                        view.announceForAccessibility(ctrlArmedMessage)
                    }
                },
                onLongPressCtrl = {
                    modifierState.value = modifierState.value.longPressCtrl()
                    view.announceForAccessibility(ctrlLockedMessage)
                },
                onTapAlt = {
                    modifierState.value = modifierState.value.tapAlt()
                },
                onSendKey = handleKey,
                initialAnchor = viewModel.keybarAnchorKey,
                initialPreviousIds = viewModel.keybarPreviousIds,
                onAnchorChanged = { anchor, ids ->
                    viewModel.keybarAnchorKey = anchor
                    viewModel.keybarPreviousIds = ids
                },
            )
        }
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
                .heightIn(min = StarveilSpacing.buttonHeight)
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
                .heightIn(min = StarveilSpacing.buttonHeight)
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
                    .heightIn(min = StarveilSpacing.buttonHeight)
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
                    .heightIn(min = StarveilSpacing.buttonHeight)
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
                    .heightIn(min = StarveilSpacing.buttonHeight)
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
                .heightIn(min = StarveilSpacing.buttonHeight)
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
                .heightIn(min = StarveilSpacing.buttonHeight)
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
                .heightIn(min = StarveilSpacing.buttonHeight)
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
                .heightIn(min = StarveilSpacing.buttonHeight)
                .testTag("ssh-restored-abandon"),
        )
    }
}

@Composable
private fun connectStepLabel(step: ConnectStep): String = when (step) {
    ConnectStep.PREFLIGHT -> stringResource(R.string.ssh_step_preflight)
    ConnectStep.DIAL -> stringResource(R.string.ssh_step_dial)
    ConnectStep.HOST_KEY -> stringResource(R.string.ssh_step_hostkey)
    ConnectStep.AUTH -> stringResource(R.string.ssh_step_auth)
    ConnectStep.SESSION_RESTORE -> stringResource(R.string.ssh_step_session)
}

@Composable
private fun FailedContent(
    session: SessionUi,
    onRetry: (String) -> Unit,
    onManualRetry: (String) -> Unit,
    onEdit: () -> Unit,
) {
    val error = session.error
    val hop = error as? SessionError.HopFailure
    val inner = hop?.cause ?: error
    var title: String
    var detail: String
    var authStopped = false
    when (inner) {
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
            detail = when (inner.failure) {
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
            detail = when (inner.reason) {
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
            detail = blockReasonLabel(inner.decision.reason)
        }
        is SessionError.SessionLimit -> {
            title = stringResource(R.string.ssh_block_title)
            detail = if (inner.perHost) {
                stringResource(R.string.ssh_error_limit_host)
            } else {
                stringResource(R.string.ssh_error_limit_total)
            }
        }
        is SessionError.AddressInvalid -> {
            title = stringResource(R.string.ssh_error_route_title)
            detail = stringResource(R.string.ssh_error_address_invalid, inner.reason)
        }
        is SessionError.Protocol -> {
            title = stringResource(R.string.ssh_error_timeout_title)
            detail = stringResource(R.string.ssh_error_protocol, inner.message)
        }
        is SessionError.JumpBlocked -> {
            title = stringResource(R.string.ssh_error_jump_title)
            detail = when (inner.reason) {
                com.justnpcx.starveil.feature.ssh.connect.JumpReason.TOO_LONG -> stringResource(R.string.ssh_jump_err_too_long)
                com.justnpcx.starveil.feature.ssh.connect.JumpReason.SELF -> stringResource(R.string.ssh_jump_err_self)
                com.justnpcx.starveil.feature.ssh.connect.JumpReason.CYCLE -> stringResource(R.string.ssh_jump_err_cycle)
                com.justnpcx.starveil.feature.ssh.connect.JumpReason.DUPLICATE -> stringResource(R.string.ssh_jump_err_duplicate)
                com.justnpcx.starveil.feature.ssh.connect.JumpReason.MISSING -> stringResource(R.string.ssh_jump_err_missing)
                com.justnpcx.starveil.feature.ssh.connect.JumpReason.INVALID -> stringResource(R.string.ssh_jump_err_invalid)
            }
        }
        is SessionError.HopFailure -> {
            // Unreachable: inner already unwrapped one hop level.
            title = stringResource(R.string.ssh_error_timeout_title)
            detail = stringResource(R.string.ssh_error_protocol, inner.step.name)
        }
        SessionError.HostMissing, null -> {
            title = stringResource(R.string.ssh_error_timeout_title)
            detail = stringResource(R.string.ssh_error_host_missing)
        }
    }
    if (hop != null) {
        title = stringResource(R.string.ssh_error_hop_title, hop.hopIndex, hop.hopName)
        detail = stringResource(
            R.string.ssh_error_hop_detail,
            stringResource(R.string.ssh_jump_hop_order, hop.hopIndex, hop.hopName),
            connectStepLabel(hop.step),
            detail,
        )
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
                modifier = Modifier.size(StarveilSpacing.warningIconSize),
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
        if (inner is SessionError.Fingerprint) {
            Spacer(modifier = Modifier.height(StarveilSpacing.md))
            StarveilCard(shape = StarveilShapes.sshCard) {
                Column(modifier = Modifier.padding(StarveilSpacing.cardInset)) {
                    Text(
                        stringResource(R.string.ssh_hostkey_mismatch_old),
                        style = SshLabelStyle,
                        color = StarveilColors.ink2,
                    )
                    Text(inner.oldPin.fingerprint, style = StarveilType.mono, color = StarveilColors.ink)
                    Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                    Text(
                        stringResource(R.string.ssh_hostkey_mismatch_new),
                        style = SshLabelStyle,
                        color = StarveilColors.ink2,
                    )
                    Text(inner.presentedFingerprint, style = StarveilType.mono, color = StarveilColors.ink)
                }
            }
        }
        if (error is SessionError.JumpBlocked) {
            Spacer(modifier = Modifier.height(StarveilSpacing.md))
            StarveilButton(
                text = stringResource(R.string.ssh_error_jump_edit),
                onClick = onEdit,
                confirm = true,
                wide = true,
                shape = StarveilShapes.sshButton,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = StarveilSpacing.buttonHeight)
                    .testTag("ssh-error-edit"),
            )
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
                    .heightIn(min = StarveilSpacing.buttonHeight)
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
                    .heightIn(min = StarveilSpacing.buttonHeight)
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
    StarveilDialog(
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
                        .heightIn(min = StarveilSpacing.buttonHeight)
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
                        .heightIn(min = StarveilSpacing.buttonHeight)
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
