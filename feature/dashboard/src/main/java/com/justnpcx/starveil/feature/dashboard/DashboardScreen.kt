package com.justnpcx.starveil.feature.dashboard

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.VpnService
import android.provider.Settings
import com.justnpcx.starveil.feature.dashboard.power.PowerAction
import com.justnpcx.starveil.feature.dashboard.power.PowerFace
import com.justnpcx.starveil.feature.dashboard.power.PowerInputs
import com.justnpcx.starveil.feature.dashboard.power.resolvePowerFace
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justnpcx.starveil.core.data.preferences.ExitSnapshot
import com.justnpcx.starveil.core.kernel.TrafficStats
import com.justnpcx.starveil.core.model.NodeHealth
import com.justnpcx.starveil.core.model.displayName
import com.justnpcx.starveil.core.model.RecommendationReason
import com.justnpcx.starveil.core.ui.components.StarveilSnackbarHost
import com.justnpcx.starveil.core.ui.components.ConnectionCore
import com.justnpcx.starveil.core.ui.components.ConnectionCoreGeometry
import com.justnpcx.starveil.core.model.NodeSelectionMode
import com.justnpcx.starveil.core.ui.components.ConnectionState
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.components.StarveilSelectedBadge
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.components.StarveilDivider
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.util.rememberNetworkAvailable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.round
import kotlin.math.roundToInt

/**
 * Dashboard — the cockpit. Tap the core to connect/disconnect.
 *
 * The page is a ring, two rates, and two glass cards. Nothing is boxed that
 * does not need an edge: the rates are the page's own type, and the cards hold
 * the things that are objects — the node, and the node's health.
 */
@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel = hiltViewModel(),
    /**
     * Asks for VPN consent before connecting. Supplied by :app (which owns the
     * activity-result launcher); the default assumes consent is already held,
     * so previews and tests do not need the port.
     */
    requestVpnConsent: (onGranted: () -> Unit) -> Unit = { it() },
    /** The node card opens the list the node is chosen from. */
    onOpenNodes: () -> Unit = {},
    /** The doctor, for a face whose fix is "look at the diagnosis". */
    onOpenDiagnostics: () -> Unit = {},
    /** The settings page, for clock and routing fixes. */
    onOpenSettings: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val networkAvailable = rememberNetworkAvailable()
    // Re-read on every return to the foreground: consent can be granted or
    // revoked in the system's VPN settings while the app is in the background,
    // and a value computed once at composition never saw either.
    var vpnGranted by remember(context) { mutableStateOf(VpnService.prepare(context) == null) }
    val face = resolvePowerFace(
        PowerInputs(
            connection = state.coreState,
            busy = state.isBusy,
            hasTarget = state.selectedNodeName != null,
            hasAnyNode = state.pickerNodes.isNotEmpty(),
            vpnPermissionGranted = vpnGranted,
            // Not wired: Android has no reliable "another VPN holds the
            // tunnel" signal — VpnService.prepare() returns non-null for both
            // that and a missing consent. See docs/26, decision 6.
            vpnTaken = false,
            networkAvailable = networkAvailable,
            notice = state.notice,
            exitMeasured = state.exit != null,
            exitProbeFailed = state.exitProbeFailed,
            presetDirect = state.presetDirect,
            portalSuspected = state.portalSuspected,
            clockSkewed = state.clockSkewed,
            subscriptionExpired = state.subscriptionExpired,
            quotaExhausted = state.quotaExhausted,
        ),
    )
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    vpnGranted = VpnService.prepare(context) == null
                    viewModel.onScreenVisible()
                }
                Lifecycle.Event.ON_STOP -> viewModel.onScreenHidden()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.onScreenHidden()
        }
    }
    val snackbar = remember { SnackbarHostState() }
    // One-off feedback that is not a state change: the same Snackbar the
    // notices use, raised from a tap rather than from the view model.
    val scope = rememberCoroutineScope()
    // The notice whose details are open, if any. Held here rather than in the
    // view model: it is whether a dialog is showing, not what the app knows.
    var details by remember { mutableStateOf<DashboardNotice?>(null) }
    // The node picker is a sheet over this page, not a trip to the Nodes tab:
    // switching is a light, in-place decision; managing is the tab's job.
    var pickerOpen by remember { mutableStateOf(false) }
    // The dialog describes a live measurement. When the tunnel goes down there
    // is nothing live left to describe, so the dialog closes with it instead
    // of hanging over a card that has fallen back to the last session.
    val connected = state.connectionState == ConnectionState.CONNECTED ||
        state.connectionState == ConnectionState.WARNING

    // A persistent notice is a condition that lasts until something changes —
    // it gets the fixed slot. Everything else is a one-off confirmation and
    // goes to a Snackbar, so it can never push the layout around.
    val notice = state.notice
    val noticeText = notice?.text()
    val persistent = notice?.isPersistent() == true
    LaunchedEffect(notice) {
        if (noticeText != null && !persistent) {
            snackbar.showSnackbar(noticeText, duration = SnackbarDuration.Short)
        }
    }

    // Every tap on the ring and every repair pill goes through here, so the
    // face and the action cannot drift apart: the label the reader sees and
    // the thing that happens are one value.
    fun runAction(action: PowerAction) {
        when (action) {
            PowerAction.CONNECT, PowerAction.RETRY -> requestVpnConsent {
                if (action == PowerAction.RETRY) viewModel.retry() else viewModel.onCoreClick()
            }
            PowerAction.DISCONNECT -> viewModel.onCoreClick()
            PowerAction.OPEN_NODES -> onOpenNodes()
            PowerAction.OPEN_DIAGNOSTICS -> onOpenDiagnostics()
            PowerAction.OPEN_SETTINGS -> onOpenSettings()
            PowerAction.OPEN_VPN_SETTINGS -> runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_VPN_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
            PowerAction.WAIT -> Unit
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // The first screen is the whole page — on a phone.
        //
        // The stack is ring, rates, context line, two cards, and the tiers
        // below give it three sizes so a short window loses padding rather
        // than content. But a television's content area is shorter than any
        // phone's (540dp against a phone's ~650), and no tier can make a
        // 204dp ring plus two cards fit in that: without a scroll the exit
        // card is simply cut off by the dock.
        //
        // So the scroll is always attached, and the content decides whether it
        // can move: a stack that fits has a scroll range of zero, so a phone
        // still does not move. A height threshold was the old approach and it
        // had a dead zone — content taller than the window but below the
        // threshold neither fit nor scrolled, and the bottom was unreachable.
        val metrics = homeMetricsFor(maxHeight)
        val scrollState = rememberScrollState()
        val selectedProfile = state.pickerNodes
            .firstOrNull { it.profile.id == state.selectedNodeId }
            ?.profile
        // What the status slot says: a persistent condition, and nothing else.
        // The first-connect hint that used to live here was a second copy of
        // the ring's own "Tap to connect", 24dp below it — the ring already
        // carries the instruction, so the slot now costs nothing until there
        // is something to report.
        // Fixed, not collapsed: a notice that appears must not push the two
        // cards below it down. The slot is empty most of the time, and that
        // is the price of a page that never moves under the reader.
        val slotHeight = metrics.contextSlot
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = StarveilSpacing.pageMargin),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Air above the ring: 32dp when the window can afford it, 12 when
            // it cannot. The ring itself never moves up or down in size.
            Spacer(modifier = Modifier.height(metrics.topGap))
            ConnectionCore(
                state = state.coreState,
                busy = state.isBusy,
                // Fixed in every state: everything below is measured from this
                // box, so a state change must not move any of it.
                diameter = ConnectionCoreGeometry.diameterDp.dp,
                // The line under the ring says what a tap will do, so it comes
                // from the action, not from the tunnel's state word. A WAIT
                // state has no action, and "Tap to connect" there was a promise
                // the tap did not keep.
                hint = stringResource(
                    when (face.primary) {
                        PowerAction.WAIT -> R.string.dashboard_hint_wait
                        PowerAction.CONNECT, PowerAction.RETRY -> R.string.dashboard_hint_connect
                        PowerAction.DISCONNECT -> R.string.dashboard_hint_disconnect
                        PowerAction.OPEN_NODES -> R.string.dashboard_action_nodes
                        PowerAction.OPEN_DIAGNOSTICS -> R.string.dashboard_action_diagnostics
                        PowerAction.OPEN_SETTINGS -> R.string.dashboard_action_settings
                        PowerAction.OPEN_VPN_SETTINGS -> R.string.dashboard_action_vpn_settings
                    },
                ),
                label = stringResource(
                    when (state.coreState) {
                        ConnectionState.DISCONNECTED -> R.string.dashboard_state_disconnected
                        ConnectionState.CONNECTING -> R.string.dashboard_state_connecting
                        ConnectionState.CONNECTED -> R.string.dashboard_state_connected
                        ConnectionState.BLOCKED -> R.string.dashboard_state_blocked
                        ConnectionState.WARNING -> R.string.dashboard_state_warning
                    },
                ),
                onClick = { runAction(face.primary) },
                // The core is the screen's primary control, so its description
                // carries both the state and what tapping does (§6.1).
                contentDescription = stringResource(
                    when (state.coreState) {
                        ConnectionState.DISCONNECTED -> R.string.dashboard_core_disconnected
                        ConnectionState.CONNECTING -> R.string.dashboard_core_connecting
                        ConnectionState.CONNECTED -> R.string.dashboard_core_connected
                        ConnectionState.WARNING -> R.string.dashboard_core_warning
                        ConnectionState.BLOCKED -> R.string.dashboard_core_blocked
                    },
                ),
            )

            CompactTrafficRow(
                state = state,
                modifier = Modifier.padding(top = StarveilSpacing.sm),
            )

            // The context line sits under the group it explains, in a fixed
            // slot, so a state change cannot move anything below it. A failure
            // that names a reason is tappable: the slot shows one line, and the
            // line is the only place the kernel's own words appear.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(slotHeight),
                contentAlignment = Alignment.Center,
            ) {
                if (!persistent && face.secondary == PowerAction.OPEN_DIAGNOSTICS) {
                    // The face's second way out, on the page rather than in a
                    // menu: it is the entry the doctor exists for.
                    Text(
                        text = stringResource(R.string.dashboard_view_diagnostics),
                        style = StarveilType.label,
                        color = StarveilColors.accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(StarveilSpacing.xs))
                            .clickable(role = Role.Button) {
                                runAction(PowerAction.OPEN_DIAGNOSTICS)
                            }
                            .padding(horizontal = StarveilSpacing.sm, vertical = StarveilSpacing.xs),
                    )
                }
                if (persistent && noticeText != null) {
                    val expandable = notice is DashboardNotice.KernelRefused
                    Text(
                        text = noticeText,
                        style = StarveilType.label,
                        color = when (notice) {
                            DashboardNotice.KillSwitchBlocking,
                            DashboardNotice.SiteLocksBlocking,
                            -> StarveilColors.errText
                            else -> StarveilColors.warn
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = if (expandable) {
                            Modifier
                                .clip(RoundedCornerShape(StarveilSpacing.xs))
                                .clickable { details = notice }
                                .padding(horizontal = StarveilSpacing.xs)
                        } else {
                            Modifier
                        },
                    )
                }
            }

            Spacer(modifier = Modifier.height(StarveilSpacing.md))

            // Row one: the node (two thirds) and the quota (one third).
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.md),
            ) {
                NodeTile(
                    name = state.selectedNodeName ?: stringResource(R.string.dashboard_no_node),
                    health = state.health,
                    onClick = { pickerOpen = true },
                    modifier = Modifier
                        .weight(2f)
                        .height(BENTO_TALL),
                )
                UsageTile(
                    info = state.subscriptionUsage,
                    forecast = state.forecast,
                    modifier = Modifier
                        .weight(1f)
                        .height(BENTO_TALL),
                )
            }

            Spacer(modifier = Modifier.height(StarveilSpacing.md))

            // Row two, mirrored: the session (one third) and the exit (two).
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.md),
            ) {
                SessionTile(
                    connected = connected,
                    startedAt = state.sessionStartedAt,
                    downlinkBytes = state.stats.downlinkBytes,
                    uplinkBytes = state.stats.uplinkBytes,
                    modifier = Modifier
                        .weight(1f)
                        .height(BENTO_SHORT),
                )
                ExitTile(
                    state = state,
                    verified = face.verified,
                    region = selectedProfile?.country?.uppercase(),
                    onCopy = { ip ->
                        context.getSystemService(ClipboardManager::class.java)
                            ?.setPrimaryClip(ClipData.newPlainText("Starveil", ip))
                        scope.launch {
                            snackbar.showSnackbar(
                                context.getString(R.string.dashboard_ip_copied),
                                duration = SnackbarDuration.Short,
                            )
                        }
                    },
                    modifier = Modifier
                        .weight(2f)
                        .height(BENTO_SHORT),
                )
            }

            if (state.recentNodes.isNotEmpty()) {
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                RecentChips(
                    nodes = state.recentNodes,
                    onSelect = viewModel::selectNode,
                )
            }

            // Air under the last card, sized by the tier: a tall screen can
            // afford 24dp above the bar, a short one needs the height for the
            // cards instead. This replaces the old xxl + navContentInset pair,
            // which spent 44dp on nothing at the bottom of every phone.
            Spacer(modifier = Modifier.height(metrics.bottomGap))
        }
        }

        StarveilSnackbarHost(
            hostState = snackbar,
            modifier = Modifier.align(Alignment.BottomCenter),
        )

        details?.let { notice ->
            FailureDetailsDialog(notice = notice, onDismiss = { details = null })
        }

        if (pickerOpen) {
            NodePickerSheet(
                nodes = state.pickerNodes,
                groups = state.pickerGroups,
                recent = state.recentNodes,
                selectedId = state.selectedNodeId,
                auto = state.selectionMode == NodeSelectionMode.AUTO,
                autoLabel = state.selectedNodeName,
                autoMs = state.health?.emaMs,
                onSelect = {
                    pickerOpen = false
                    viewModel.selectNode(it)
                },
                onAuto = {
                    pickerOpen = false
                    viewModel.setSelectionMode(NodeSelectionMode.AUTO)
                },
                onManage = {
                    pickerOpen = false
                    onOpenNodes()
                },
                onDismiss = { pickerOpen = false },
            )
        }
    }
}

/**
 * The whole failure, and a way to keep it.
 *
 * One line in the context slot is enough to notice something went wrong; it is
 * not enough to act on, and the reason is the part a bug report needs. Copying
 * is the point of this dialog.
 */
@Composable
private fun FailureDetailsDialog(notice: DashboardNotice, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val text = notice.text()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.dashboard_failure_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(StarveilSpacing.sm)) {
                Text(text, style = StarveilType.body)
                Text(
                    text = stringResource(R.string.dashboard_failure_hint),
                    style = StarveilType.label,
                    color = StarveilColors.ink2,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                    clipboard?.setPrimaryClip(ClipData.newPlainText("Starveil", text))
                    onDismiss()
                },
            ) {
                Text(stringResource(R.string.dashboard_failure_copy))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.dashboard_failure_close))
            }
        },
    )
}

/**
 * What the exit measured, in full, live and last.
 *
 * The number on the home screen is one line and has to stay one line; this is
 * where "which address, how long, and when" lives. The three live rows are the
 * card's own three, so the two readings agree. Below them the last completed
 * session is kept: the card shows the snapshot when the tunnel is down, and
 * while it is up this is the only place the previous session can be read. The
 * round trip includes DNS and TLS, which is why it is called a round trip and
 * not a ping.
 */
@Composable
private fun ExitDetailsDialog(
    exit: com.justnpcx.starveil.core.data.network.ExitInfo,
    smoothedRttMs: Long?,
    sessionStartedAt: Long?,
    lastExit: ExitSnapshot?,
    onDismiss: () -> Unit,
) {
    val started = sessionStartedAt?.takeIf { it > 0 }
    val lastStarted = lastExit?.sessionStartedAt?.takeIf { it > 0 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.dashboard_exit_details_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(StarveilSpacing.sm)) {
                DetailLine(stringResource(R.string.dashboard_exit_address), exit.address)
                DetailLine(
                    stringResource(R.string.dashboard_exit_rtt_smoothed),
                    stringResource(
                        R.string.dashboard_exit_rtt_value,
                        smoothedRttMs ?: exit.rttMs,
                    ),
                )
                DetailLine(
                    stringResource(R.string.dashboard_exit_time),
                    started?.let { sessionStartedText(it) }
                        ?: stringResource(R.string.dashboard_exit_no_record),
                )
                Text(
                    text = stringResource(R.string.dashboard_exit_note),
                    style = StarveilType.tech,
                    color = StarveilColors.ink3,
                )
                StarveilDivider(startInset = 0.dp)
                Text(
                    text = stringResource(R.string.dashboard_exit_last_session).uppercase(),
                    style = StarveilType.tech,
                    color = StarveilColors.ink2,
                )
                if (lastExit == null) {
                    Text(
                        text = stringResource(R.string.dashboard_exit_last_empty),
                        style = StarveilType.label,
                        color = StarveilColors.ink2,
                    )
                } else {
                    DetailLine(
                        stringResource(R.string.dashboard_exit_last_address),
                        lastExit.address,
                    )
                    DetailLine(
                        stringResource(R.string.dashboard_exit_last_latency),
                        stringResource(R.string.dashboard_exit_rtt_value, lastExit.rttMs),
                    )
                    DetailLine(
                        stringResource(R.string.dashboard_exit_time),
                        lastStarted?.let { lastSessionValue(it) }
                            ?: stringResource(R.string.dashboard_exit_no_record),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.dashboard_failure_close))
            }
        },
    )
}

/** Which of the exit card's five states is in force. */
internal enum class ExitCardMode { LIVE, NOT_MEASURED, FAILED, LAST, NONE }

/**
 * The matrix, as one function.
 *
 * A live measurement is always the answer. A running tunnel with no answer is
 * either still asking or has failed — two different verdicts. A stopped tunnel
 * shows the last snapshot; with no snapshot it says so.
 */
internal fun exitCardMode(
    connected: Boolean,
    hasLive: Boolean,
    probeFailed: Boolean,
    hasLast: Boolean,
): ExitCardMode = when {
    connected && hasLive -> ExitCardMode.LIVE
    connected && probeFailed -> ExitCardMode.FAILED
    connected -> ExitCardMode.NOT_MEASURED
    hasLast -> ExitCardMode.LAST
    else -> ExitCardMode.NONE
}

/**
 * The exit, in every state, as one figure.
 *
 * The address is the page's proof that traffic leaves where it should, so it
 * gets the size. The round trip and the session age are one line beneath it:
 * they answer "is it good right now", which is a caption to the address rather
 * than three equal facts. A stopped tunnel shows the last session's address in
 * secondary ink under a clock, never the live block's grammar — the two must
 * not be mistakable at a glance.
 */
@Composable
private fun ExitZone(
    state: DashboardUiState,
    mode: ExitCardMode,
    verified: Boolean,
    padding: Dp,
) {
    val live = state.exit
    val last = state.lastExit
    val connectedMode = mode == ExitCardMode.LIVE ||
        mode == ExitCardMode.NOT_MEASURED ||
        mode == ExitCardMode.FAILED

    val address = when (mode) {
        ExitCardMode.LIVE -> live?.address
        ExitCardMode.LAST -> last?.address
        else -> null
    }
    val rttMs = when (mode) {
        ExitCardMode.LIVE -> state.exitSmoothedRttMs ?: live?.rttMs
        ExitCardMode.LAST -> last?.rttMs
        else -> null
    }
    // The snapshot's clock belongs to the session that produced it, not to a
    // later one that never reached an exit.
    val startedAt = if (mode == ExitCardMode.LAST) {
        last?.sessionStartedAt?.takeIf { it > 0 }
    } else {
        state.sessionStartedAt
    }
    val duration = if (connectedMode && startedAt != null) {
        sessionDurationText(startedAt = startedAt, ticking = true)
    } else {
        null
    }
    val clock = startedAt?.let { sessionClock(it) }
    val meta = when (mode) {
        ExitCardMode.LIVE -> listOfNotNull(
            rttMs?.let { "$it ms" },
            duration,
        ).joinToString(" · ")
        ExitCardMode.LAST -> listOfNotNull(
            rttMs?.let { "$it ms" },
            clock?.text,
        ).joinToString(" · ")
        ExitCardMode.NOT_MEASURED -> stringResource(R.string.dashboard_exit_unmeasured)
        ExitCardMode.FAILED -> stringResource(R.string.dashboard_exit_probe_failed)
        ExitCardMode.NONE -> ""
    }

    val shape = StarveilShapes.block
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = padding,
                top = StarveilSpacing.md,
                end = padding,
                bottom = padding,
            )
            .clip(shape)
            .then(
                if (connectedMode) {
                    Modifier.background(
                        Brush.linearGradient(
                            listOf(StarveilColors.accentSoft, StarveilColors.sunken),
                        ),
                        shape,
                    )
                } else {
                    Modifier.background(StarveilColors.sunken.copy(alpha = 0.55f), shape)
                },
            )
            .padding(horizontal = 15.dp, vertical = 13.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (mode == ExitCardMode.LAST) {
                Icon(
                    imageVector = StarveilIcons.Clock,
                    contentDescription = null,
                    tint = StarveilColors.ink3,
                    modifier = Modifier.size(12.dp),
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = stringResource(R.string.dashboard_exit_last_session).uppercase(),
                    style = StarveilType.techSmall.copy(letterSpacing = 1.sp),
                    color = StarveilColors.ink3,
                    maxLines = 1,
                )
            } else {
                Text(
                    text = stringResource(R.string.dashboard_exit_address).uppercase(),
                    style = StarveilType.techSmall.copy(letterSpacing = 1.05.sp),
                    color = StarveilColors.ink3,
                    maxLines = 1,
                )
                Spacer(modifier = Modifier.weight(1f))
                if (mode == ExitCardMode.LIVE) LiveChip(verified = verified)
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = address ?: "—",
            style = StarveilType.numHero,
            color = if (mode == ExitCardMode.LAST) StarveilColors.ink2 else StarveilColors.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        // Always drawn, even when empty. The five modes must share one
        // skeleton: a conditional meta line made NONE 19dp shorter than the
        // rest, so switching between disconnected and connected moved the card
        // under the reader's finger.
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = meta.ifEmpty { " " },
            style = StarveilType.labelSmall,
            color = StarveilColors.ink3,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The live marker on the IP block: a lit dot and the word. */
@Composable
private fun LiveChip(verified: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(StarveilColors.ok.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(StarveilColors.ok),
            )
        }
        Text(
            text = stringResource(
                if (verified) R.string.dashboard_bento_verified else R.string.dashboard_bento_live,
            ),
            style = StarveilType.techSmall.copy(letterSpacing = 0.8.sp),
            color = StarveilColors.ok,
            maxLines = 1,
        )
    }
}

/** A session's age, as the block says it: minutes under an hour, then h/m. */
@Composable
private fun sessionDurationText(startedAt: Long, ticking: Boolean): String {
    val now = rememberSessionNow(startedAt, ticking)
    val minutes = ((now - startedAt).coerceAtLeast(0L) / 60_000L)
    return if (minutes < 60) {
        stringResource(R.string.dashboard_bento_minutes, minutes.toInt())
    } else {
        stringResource(
            R.string.dashboard_bento_hours,
            (minutes / 60).toInt(),
            (minutes % 60).toInt(),
        )
    }
}

/**
 * The clock the session block reads. Fifteen seconds is enough for a figure
 * that only changes once a minute, and it keeps the ticker off the frame path.
 */
@Composable
private fun rememberSessionNow(startedAt: Long, ticking: Boolean): Long {
    var now by remember(startedAt) { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(startedAt, ticking) {
        if (!ticking) return@LaunchedEffect
        while (true) {
            delay(15_000)
            now = System.currentTimeMillis()
        }
    }
    return now
}

@Composable
private fun sessionStartedText(atEpochMs: Long): String {
    val clock = sessionClock(atEpochMs)
    return stringResource(
        if (clock.today) {
            R.string.dashboard_exit_session_today
        } else {
            R.string.dashboard_exit_session_date
        },
        clock.text,
    )
}

@Composable
private fun lastSessionValue(atEpochMs: Long): String {
    val clock = sessionClock(atEpochMs)
    return stringResource(
        if (clock.today) {
            R.string.dashboard_exit_last_today_value
        } else {
            R.string.dashboard_exit_last_date_value
        },
        clock.text,
    )
}

private data class SessionClock(val today: Boolean, val text: String)

/** Today is "HH:mm"; any other day keeps the date. */
private fun sessionClock(atEpochMs: Long): SessionClock {
    val zone = ZoneId.systemDefault()
    val time = Instant.ofEpochMilli(atEpochMs).atZone(zone)
    val today = time.toLocalDate() == LocalDate.now(zone)
    val pattern = if (today) "HH:mm" else "MM-dd HH:mm"
    return SessionClock(
        today = today,
        text = time.format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault())),
    )
}

/** One labelled fact on the exit card: the name on the left, the value right. */
@Composable
private fun ExitRow(
    label: String,
    value: String,
    muted: Boolean = false,
    padding: Dp = StarveilSpacing.lg,
    rowPadding: Dp = StarveilSpacing.md,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = padding, vertical = rowPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = StarveilType.label,
            color = StarveilColors.ink2,
            maxLines = 1,
        )
        Spacer(modifier = Modifier.width(StarveilSpacing.md))
        Text(
            text = value,
            style = StarveilType.tech,
            // Grey is the text's colour, not the card's opacity: a 45% card
            // fade made the latency unreadable on device.
            color = if (muted) StarveilColors.ink2 else StarveilColors.ink,
            // Two lines only when a large font makes one impossible: an
            // ellipsised clock is a clipped clock, and the session time is the
            // row's whole point. At the standard size this never wraps.
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = label, style = StarveilType.label, color = StarveilColors.ink2)
        Text(text = value, style = StarveilType.tech, color = StarveilColors.ink)
    }
}

/**
 * A notice as the user reads it.
 *
 * The one place the dashboard's copy lives, so the view model can stay free of
 * it (C1) and the wording can be reviewed with the rest of the app's.
 */
@Composable
private fun DashboardNotice.text(): String = when (this) {
    DashboardNotice.KillSwitchBlocking -> stringResource(R.string.dashboard_notice_kill_switch)
    DashboardNotice.SiteLocksBlocking -> stringResource(R.string.dashboard_notice_site_locks)
    DashboardNotice.SiteLocksBlockFailed ->
        stringResource(R.string.dashboard_notice_site_locks_failed)
    DashboardNotice.KillSwitchFailed -> stringResource(R.string.dashboard_notice_kill_switch_failed)
    DashboardNotice.TunnelDropped -> stringResource(R.string.dashboard_notice_tunnel_dropped)
    DashboardNotice.TunnelReconnecting -> stringResource(R.string.dashboard_notice_tunnel_reconnecting)
    DashboardNotice.TunnelKeepsDropping ->
        stringResource(R.string.dashboard_notice_tunnel_keeps_dropping)
    DashboardNotice.NoTarget -> stringResource(R.string.dashboard_notice_no_target)
    DashboardNotice.ConfigUnbuildable -> stringResource(R.string.dashboard_notice_config)
    // The kernel's own reason is the useful part; without one, say only that it
    // refused rather than inventing a detail.
    is DashboardNotice.KernelRefused -> reason
        ?.let { stringResource(R.string.dashboard_notice_kernel_refused_reason, it) }
        ?: stringResource(R.string.dashboard_notice_kernel_refused)
    DashboardNotice.SwitchingNode ->
        stringResource(R.string.dashboard_notice_switching_node)
    DashboardNotice.TunnelSilent ->
        stringResource(R.string.dashboard_notice_tunnel_silent)
}

/**
 * The picker's reason, as a clause.
 *
 * A clause rather than a sentence because it is used as the second half of the
 * "auto-selected X — Y" notice.
 */
@Composable
private fun RecommendationReason.text(): String = when (this) {
    is RecommendationReason.Healthiest -> healthClause(latencyMs)
    is RecommendationReason.TiedOnScore -> region
        ?.let { stringResource(R.string.dashboard_reason_tied_region, healthClause(latencyMs), it.displayName) }
        ?: stringResource(R.string.dashboard_reason_tied, healthClause(latencyMs))
    is RecommendationReason.AllCoolingDown ->
        stringResource(R.string.dashboard_reason_cooling_down, minutesLeft)
    RecommendationReason.NothingMeasured ->
        stringResource(R.string.dashboard_reason_unmeasured)
}

/**
 * What the picker saw, in the units the user measures in.
 *
 * The score is a 0–10099 internal number. It is deliberately not shown:
 * "score 10099" is precise about the wrong thing. The availability half of it
 * is not shown either — the row it explains no longer carries a percentage, and
 * a reason that quotes one would be the last place the number still appeared.
 */
@Composable
private fun healthClause(latencyMs: Long?): String =
    latencyMs?.let { stringResource(R.string.dashboard_reason_health, it) }
        ?: stringResource(R.string.dashboard_reason_health_no_latency)

/**
 * The telemetry block: two columns, mirrored about the screen's centre.
 *
 * Each column is label / number / total, top to bottom, and the three rows line
 * up across the gap: both labels on one baseline, both numbers on the next, both
 * totals on the third. That is what makes the pair read as one instrument
 * rather than as two stacks that happen to be side by side.
 *
 * The unit sits on the number's baseline, not above it.
 *
 * With no tunnel the numbers drop one step to secondary ink, and only the
 * numbers: the labels and totals are already secondary. Fading the whole block
 * instead was the one place in the app that used opacity to say a state, and at
 * 38% it made the reading lighter than the exit card's own fade that was
 * already judged unreadable on device. A colour step is legible and is the same
 * move the exit rows make when they show the last session instead of a live
 * one — so "not live" still reads, and it reads the same way in both places.
 */
@Composable
private fun SpeedSection(state: DashboardUiState, modifier: Modifier = Modifier) {
    val dim = state.coreState == ConnectionState.DISCONNECTED
    val down = formatRateParts(state.stats.downlinkRate)
    val up = formatRateParts(state.stats.uplinkRate)
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
    ) {
        SpeedColumn(
            label = stringResource(R.string.dashboard_speed_down),
            parts = down,
            total = state.stats.downlinkBytes,
            dim = dim,
            modifier = Modifier.weight(1f),
        )
        SpeedColumn(
            label = stringResource(R.string.dashboard_speed_up),
            parts = up,
            total = state.stats.uplinkBytes,
            dim = dim,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun SpeedColumn(
    label: String,
    parts: RateParts,
    total: Long,
    /** No tunnel: the number is secondary, the rest is already secondary. */
    dim: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = label,
            style = StarveilType.tech,
            color = StarveilColors.ink2,
        )
        Row(
            // alignByBaseline on both children, so the unit sits on the digits'
            // baseline whatever size either of them is.
            modifier = Modifier.padding(top = StarveilSpacing.sm),
        ) {
            Text(
                text = parts.value,
                // Tabular figures: a rate that ticks every second must not
                // change width, or the whole row twitches with it.
                style = StarveilType.display.copy(fontFeatureSettings = "tnum"),
                color = if (dim) StarveilColors.ink2 else StarveilColors.ink,
                // One line, always. A rate that wraps is no longer a rate.
                softWrap = false,
                maxLines = 1,
                modifier = Modifier.alignByBaseline(),
            )
            Text(
                text = parts.unit,
                style = StarveilType.log,
                color = StarveilColors.ink2,
                // "B/s" was breaking after the slash on a narrow column: the
                // unit is one token, not a word the layout may split.
                softWrap = false,
                maxLines = 1,
                modifier = Modifier
                    .alignByBaseline()
                    .padding(start = 6.dp),
            )
        }
        Text(
            text = stringResource(R.string.dashboard_speed_total, formatBytes(total)),
            style = StarveilType.label,
            color = StarveilColors.ink2,
            modifier = Modifier.padding(top = StarveilSpacing.xs),
        )
    }
}

/** A rate split so the number and its unit can be sized independently. */
internal data class RateParts(val value: String, val unit: String)

internal fun formatRateParts(bytesPerSecond: Long): RateParts =
    formatScaledParts(bytesPerSecond.toDouble(), RATE_UNITS)

/**
 * [value] in the largest unit that keeps it readable, with the unit separate.
 *
 * The mantissa never exceeds four characters: the unit is chosen from the
 * **rounded** value, so 999.6 KB becomes 1.0 MB rather than "1000 KB". That is
 * what stops a long number from overlapping its neighbour in a 50% column.
 */
internal fun formatScaledParts(value: Double, units: List<String>): RateParts {
    var scaled = value
    for (index in units.indices) {
        val decimals = if (index <= 1) 0 else 1
        val rounded = roundTo(scaled, decimals)
        if (index == units.lastIndex || rounded < SCALE) {
            val text = if (decimals == 0) {
                rounded.toLong().toString()
            } else {
                String.format(Locale.US, "%.1f", rounded)
            }
            return RateParts(text, units[index])
        }
        scaled /= SCALE
    }
    return RateParts(value.toLong().toString(), units.first())
}

/**
 * The connection, as one card with two targets.
 *
 * Above: the node the next connect will use, one line. Below: the exit, three
 * lines, in both states. They are separate buttons because they lead to
 * different places — the node list, and the exit — and each draws a focus ring
 * so a keyboard or a D-pad can see where a press would land.
 */
@Composable
private fun ConnectionCard(
    state: DashboardUiState,
    face: PowerFace,
    onAction: (PowerAction) -> Unit,
    onOpenPicker: () -> Unit,
    onOpenDetails: () -> Unit,
    onRetry: () -> Unit,
    onCannotProbe: () -> Unit,
    padding: Dp = StarveilSpacing.lg,
    rowPadding: Dp = StarveilSpacing.md,
) {
    val connected = state.connectionState == ConnectionState.CONNECTED ||
        state.connectionState == ConnectionState.WARNING
    val mode = exitCardMode(
        connected = connected,
        hasLive = state.exit != null,
        probeFailed = state.exitProbeFailed,
        hasLast = state.lastExit != null,
    )
    // The card face is the page's one card colour. It used to be tinted to
    // tell it from the recent card, but a second surface colour on one page
    // reads as two kinds of card rather than one live one; the "current" label
    // on the row, the exit blocks below it and its position already say which
    // is which.
    StarveilCard(modifier = Modifier.fillMaxWidth()) {
        CardZone(onClick = onOpenPicker) {
            NodeZone(
                name = state.selectedNodeName ?: stringResource(R.string.dashboard_no_node),
                current = state.selectedNodeName != null,
                padding = padding,
                rowPadding = rowPadding,
            )
        }
        StarveilDivider(startInset = StarveilSpacing.lg)
        // A tap on the exit is about the exit: while the tunnel is up it opens
        // the measurement, or retries one that has not answered. While it is
        // down it says there is nothing to probe — the snapshot below is the
        // last session's, and a probe without a tunnel would replace it with a
        // direct-connection reading. It never promotes the stored snapshot to
        // a live value.
        CardZone(
            onClick = when {
                connected && state.exit == null -> onRetry
                connected -> onOpenDetails
                else -> onCannotProbe
            },
        ) {
            ExitZone(
                state = state,
                mode = mode,
                verified = face.verified,
                padding = padding,
            )
        }
        face.repair?.let { repair ->
            StarveilDivider(startInset = StarveilSpacing.lg)
            RepairRow(
                action = repair,
                padding = padding,
                rowPadding = rowPadding,
                onClick = { onAction(repair) },
            )
        }
    }
}

/**
 * The one fix a broken connection offers, as a row rather than a button.
 *
 * A pill inside the card would be a second button grammar on a page whose only
 * button is the ring; a row with the accent colour and a chevron is the card's
 * own way of saying "this leads somewhere".
 */
@Composable
private fun RepairRow(
    action: PowerAction,
    padding: Dp,
    rowPadding: Dp,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = padding, vertical = rowPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(action.labelRes()),
            style = StarveilType.label,
            color = StarveilColors.accent,
            maxLines = 1,
        )
        Spacer(modifier = Modifier.weight(1f))
        Icon(
            imageVector = StarveilIcons.Chevron,
            contentDescription = null,
            tint = StarveilColors.ink3,
            modifier = Modifier.size(18.dp),
        )
    }
}

private fun PowerAction.labelRes(): Int = when (this) {
    PowerAction.CONNECT -> R.string.dashboard_action_connect
    PowerAction.DISCONNECT -> R.string.dashboard_action_disconnect
    PowerAction.RETRY -> R.string.dashboard_action_retry
    PowerAction.OPEN_NODES -> R.string.dashboard_action_nodes
    PowerAction.OPEN_DIAGNOSTICS -> R.string.dashboard_action_diagnostics
    PowerAction.OPEN_VPN_SETTINGS -> R.string.dashboard_action_vpn_settings
    PowerAction.OPEN_SETTINGS -> R.string.dashboard_action_settings
    PowerAction.WAIT -> R.string.dashboard_action_wait
}

/**
 * One of the card's two targets.
 *
 * A real button: [clickable] gives it the button role and a focus target, and
 * the ring is drawn only while it holds focus. A box with a click would have
 * neither, and on a D-pad the zone would be invisible.
 */
@Composable
private fun CardZone(
    onClick: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val accent = StarveilColors.accent
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .clickable(role = Role.Button, onClick = onClick)
            .drawWithContent {
                drawContent()
                if (focused) {
                    val stroke = 2.dp.toPx()
                    val inset = 3.dp.toPx()
                    drawRoundRect(
                        color = accent,
                        topLeft = Offset(inset, inset),
                        size = Size(size.width - inset * 2, size.height - inset * 2),
                        cornerRadius = CornerRadius(14.dp.toPx()),
                        style = Stroke(stroke),
                    )
                }
            },
        content = content,
    )
}

/**
 * The node, on one line: name and current mark left, the way to change it right.
 *
 * The row no longer carries the node's probe latency. Home already shows one
 * round trip — the tunnel's — and a second number beside it measured a
 * different path, so the two disagreed in public. The probe latency lives in
 * the picker, where it is the thing being compared.
 */
@Composable
private fun NodeZone(
    name: String,
    /** True when this card's node is a node: the row then says "current". */
    current: Boolean,
    padding: Dp,
    rowPadding: Dp,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = padding, vertical = rowPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NodeName(name = name, modifier = Modifier.weight(1f, fill = false))
            if (current) {
                // The same check the selected node card wears: one symbol for
                // "this is the current one", not a word in one place and a mark
                // in the other.
                Spacer(modifier = Modifier.width(StarveilSpacing.xs + 2.dp))
                StarveilSelectedBadge(size = 17.dp)
            }
        }
        Spacer(modifier = Modifier.width(StarveilSpacing.sm))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = StarveilIcons.Swap,
                contentDescription = null,
                tint = StarveilColors.ink3,
                modifier = Modifier.size(14.dp),
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = stringResource(R.string.dashboard_switch),
                style = StarveilType.labelSmall,
                color = StarveilColors.ink2,
                maxLines = 1,
            )
        }
    }
}

/**
 * The recent rows, without a header.
 *
 * The card had a clock glyph and a "Recent" caption, which cost about 28dp of
 * the one screen the page must fit on. The rows are the card's whole content
 * and each one is a node the app has used; the caption named what the rows
 * already are, so it went and the first row now meets the card's top edge.
 */
@Composable
private fun RecentCard(
    nodes: List<RecentNodeUi>,
    onSelect: (Long) -> Unit,
    rowPadding: Dp,
    rowMin: Dp,
) {
    StarveilCard(modifier = Modifier.fillMaxWidth()) {
        nodes.forEachIndexed { index, node ->
            RecentNodeRow(
                node = node,
                onClick = { onSelect(node.profile.id) },
                rowPadding = rowPadding,
                rowMin = rowMin,
            )
            if (index != nodes.lastIndex) {
                StarveilDivider(startInset = StarveilSpacing.lg)
            }
        }
    }
}

/**
 * One recent node, on one line: flag and name left, latency and availability
 * right. The row selects; it does not navigate, so there is no chevron to
 * promise a page that does not exist.
 */
@Composable
private fun RecentNodeRow(
    node: RecentNodeUi,
    onClick: () -> Unit,
    rowPadding: Dp,
    rowMin: Dp,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = rowMin)
            .padding(horizontal = StarveilSpacing.lg, vertical = rowPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NodeName(name = node.profile.displayName(), modifier = Modifier.weight(1f))
        Spacer(modifier = Modifier.width(StarveilSpacing.md))
        Text(
            text = healthLine(node.health),
            style = StarveilType.tech,
            color = StarveilColors.ink2,
            maxLines = 1,
        )
    }
}

/**
 * The row's right-hand reading: the latency, and nothing else.
 *
 * It used to append the windowed availability ("407 ms · online 100%"). That
 * number is either 100% — which says nothing — or wrong in the one case that
 * matters: a node the tunnel is carrying traffic through can read low because
 * the background probe dials it directly, not through the tunnel. With no
 * definition on screen it read as "this node is 77% online", which is not what
 * it measures. The availability still ranks nodes for automatic selection and
 * is still drawn, with its window and its curve, on the health card.
 */
@Composable
private fun healthLine(health: NodeHealth?): String {
    val ema = health?.emaMs
    return if (ema == null) {
        stringResource(R.string.dashboard_recent_untested)
    } else {
        stringResource(R.string.dashboard_recent_health, ema)
    }
}

/**
 * A node's name, with its region mark in front of it.
 *
 * One [Text], not a mark beside a name. The flag is part of the string
 * `Profile.displayName()` builds, and keeping it in the same run is what makes
 * it sit on the name's baseline at the name's size — the two cannot drift, and
 * nothing can crop the glyph, because it is no taller than the line it is in.
 *
 * The scale was upside down before: a 17sp semibold name with a 22sp flag, in a
 * card whose facts are 11sp. The flag was also taller than the line box and
 * lost its top and bottom to the row. At body size it is a quiet prefix, which
 * is the intent.
 */
@Composable
private fun NodeName(name: String, modifier: Modifier = Modifier) {
    Text(
        text = name,
        style = StarveilType.body,
        color = StarveilColors.ink,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        // The name is the only part of a row allowed to give up width: the
        // numbers beside it must keep theirs.
        modifier = modifier,
    )
}

/** One line of state explanation, occupied or not. */
/**
 * What the home page's stack can afford at a given window height.
 *
 * The tiers are stated against the space the page actually gets — the window
 * minus the 56dp top bar and the 80dp navigation bar (and the system insets
 * the shell adds around them). One number is sacred: the ring stays 204dp
 * everywhere, because it is the page's anchor and resizing it would move
 * everything else. The rest — the air above it, the traffic block, the gaps,
 * the cards' padding and their row heights — gives a little at each step.
 *
 * The 360x800 phone lands in COMPACT: five blocks, three recent rows and a
 * 204dp ring do not fit at the comfortable spacing, and the book says to take
 * the difference out of padding and row height rather than out of the ring.
 */
private enum class HomeTier { STANDARD, COMPACT, SHORT }

private data class HomeMetrics(
    val topGap: Dp,
    val telemetry: Dp,
    /** The status slot's height when it has something to say. */
    val contextSlot: Dp,
    /** The gap between the traffic block and the connection card: the largest. */
    val cardGap: Dp,
    /** The gap between the connection card and the recent card. */
    val sectionGap: Dp,
    val cardPadding: Dp,
    /** Air under the last card, before the navigation bar. */
    val bottomGap: Dp,
    /** Vertical padding of a row inside either card. */
    val rowPadding: Dp,
    /** The recent rows' floor, so a row stays a touch target. */
    val recentRowMin: Dp,
    /**
     * Whether an empty status slot collapses to nothing.
     *
     * True below the standard tier: the slot exists so a notice cannot move
     * the ring, and on a screen short of height a 24dp hole with nothing in it
     * is height spent on nothing.
     */
)

private fun homeMetricsFor(contentHeight: Dp): HomeMetrics = when {
    contentHeight >= 640.dp -> HomeMetrics(
        topGap = StarveilSpacing.md,
        telemetry = 84.dp,
        contextSlot = CONTEXT_SLOT_HEIGHT,
        cardGap = 20.dp,
        sectionGap = StarveilSpacing.md,
        cardPadding = StarveilSpacing.lg,
        bottomGap = StarveilSpacing.md,
        rowPadding = 10.dp,
        recentRowMin = 40.dp,
    )
    contentHeight >= 560.dp -> HomeMetrics(
        topGap = StarveilSpacing.sm,
        telemetry = 80.dp,
        contextSlot = 20.dp,
        cardGap = 20.dp,
        sectionGap = StarveilSpacing.md,
        cardPadding = StarveilSpacing.lg,
        bottomGap = StarveilSpacing.sm,
        rowPadding = StarveilSpacing.sm,
        recentRowMin = 36.dp,
    )
    else -> HomeMetrics(
        topGap = StarveilSpacing.xs,
        telemetry = 76.dp,
        contextSlot = 20.dp,
        cardGap = StarveilSpacing.md,
        sectionGap = StarveilSpacing.xs,
        cardPadding = StarveilSpacing.md,
        bottomGap = StarveilSpacing.xs,
        rowPadding = 6.dp,
        recentRowMin = 34.dp,
    )
}

private val CONTEXT_SLOT_HEIGHT = 24.dp

/**
 * A condition that lasts, as opposed to a one-off confirmation.
 *
 * Only these get the slot; everything else is a Snackbar.
 */
private fun DashboardNotice.isPersistent(): Boolean = when (this) {
    // Conditions that last until something changes. A refused start is one:
    // the reason stays true until the next attempt, and it is the only place
    // the kernel's own words appear.
    DashboardNotice.KillSwitchBlocking,
    DashboardNotice.SiteLocksBlocking,
    DashboardNotice.SiteLocksBlockFailed,
    DashboardNotice.KillSwitchFailed,
    DashboardNotice.NoTarget,
    DashboardNotice.ConfigUnbuildable,
    // Up but carrying nothing: true until traffic arrives or the tunnel goes
    // down, and the whole point is that it must not scroll past.
    DashboardNotice.TunnelSilent,
    is DashboardNotice.KernelRefused,
    -> true

    // One-off: it describes something that is happening, and the state change
    // that ends it clears the notice.
    DashboardNotice.TunnelDropped,
    DashboardNotice.TunnelReconnecting,
    DashboardNotice.TunnelKeepsDropping,
    DashboardNotice.SwitchingNode,
    -> false
}

private val RATE_UNITS = listOf("B/s", "KB/s", "MB/s", "GB/s")
private val BYTE_UNITS = listOf("B", "KB", "MB", "GB")

/** One kibibyte, the step between every pair of units above. */
private const val SCALE = 1024.0

/** [value] rounded to [decimals] places. */
private fun roundTo(value: Double, decimals: Int): Double {
    var factor = 1.0
    repeat(decimals) { factor *= 10 }
    return round(value * factor) / factor
}

/** A rate with its unit, for copy and for tests. */
internal fun formatRate(bytesPerSecond: Long): String {
    val parts = formatRateParts(bytesPerSecond)
    return parts.value + " " + parts.unit
}

internal fun formatBytes(bytes: Long): String {
    val parts = formatScaledParts(bytes.toDouble(), BYTE_UNITS)
    return "${parts.value} ${parts.unit}"
}
