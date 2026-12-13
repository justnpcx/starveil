package com.justnpcx.starveil.feature.dashboard

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.VpnService
import android.provider.Settings
import com.justnpcx.starveil.feature.dashboard.power.PowerAction
import com.justnpcx.starveil.feature.dashboard.power.PowerFace
import com.justnpcx.starveil.feature.dashboard.power.PowerInputs
import com.justnpcx.starveil.feature.dashboard.power.PowerState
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
                // One word per face: 19 of them, so the ring never says
                // "disconnected" about "no node" or "clock wrong".
                label = stringResource(face.state.wordRes()),
                onClick = { runAction(face.primary) },
                // The core is the screen's primary control, so its description
                // carries both the state and what tapping does (§6.1) — and
                // what tapping does is the face's action, not a guess.
                contentDescription = stringResource(
                    R.string.dashboard_core_desc,
                    stringResource(face.state.wordRes()),
                    stringResource(face.primary.actionDescRes()),
                ),
                enabled = face.primary != PowerAction.WAIT,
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
                    todayUsed = state.todayUsedBytes,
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

/** The live marker on the IP block: a lit dot and the word. */

/** A session's age, as the block says it: minutes under an hour, then h/m. */

/**
 * The clock the session block reads. Fifteen seconds is enough for a figure
 * that only changes once a minute, and it keeps the ticker off the frame path.
 */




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


/** A rate split so the number and its unit can be sized independently. */
/** The ring's one word, per face. */
private fun PowerState.wordRes(): Int = when (this) {
    PowerState.NO_TARGET -> R.string.dashboard_state_no_target
    PowerState.NO_SERVERS -> R.string.dashboard_state_no_servers
    PowerState.STARTING -> R.string.dashboard_state_connecting
    PowerState.VERIFYING -> R.string.dashboard_state_verifying
    PowerState.ON -> R.string.dashboard_state_connected
    PowerState.BROKEN -> R.string.dashboard_state_warning
    PowerState.RECOVERING -> R.string.dashboard_state_recovering
    PowerState.WAITING_NETWORK -> R.string.dashboard_state_waiting_network
    PowerState.OFFLINE -> R.string.dashboard_state_offline
    PowerState.VPN_DENIED -> R.string.dashboard_state_vpn_denied
    PowerState.VPN_TAKEN -> R.string.dashboard_state_vpn_taken
    PowerState.VPN_LOST -> R.string.dashboard_state_vpn_lost
    PowerState.BLOCKED -> R.string.dashboard_state_blocked
    PowerState.DIRECT -> R.string.dashboard_state_direct
    PowerState.PORTAL -> R.string.dashboard_state_portal
    PowerState.CLOCK_SKEW -> R.string.dashboard_state_clock_skew
    PowerState.EXPIRED -> R.string.dashboard_state_expired
    PowerState.QUOTA_EXHAUSTED -> R.string.dashboard_state_quota_exhausted
    PowerState.OFF -> R.string.dashboard_state_disconnected
}

/** What a tap on the ring would do, said out loud. */
private fun PowerAction.actionDescRes(): Int = when (this) {
    PowerAction.CONNECT -> R.string.dashboard_action_desc_connect
    PowerAction.DISCONNECT -> R.string.dashboard_action_desc_disconnect
    PowerAction.RETRY -> R.string.dashboard_action_desc_retry
    PowerAction.WAIT -> R.string.dashboard_action_desc_wait
    PowerAction.OPEN_NODES -> R.string.dashboard_action_desc_open_nodes
    PowerAction.OPEN_DIAGNOSTICS -> R.string.dashboard_action_desc_open_diagnostics
    PowerAction.OPEN_SETTINGS -> R.string.dashboard_action_desc_open_settings
    PowerAction.OPEN_VPN_SETTINGS -> R.string.dashboard_action_desc_open_vpn_settings
}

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

/**
 * The one fix a broken connection offers, as a row rather than a button.
 *
 * A pill inside the card would be a second button grammar on a page whose only
 * button is the ring; a row with the accent colour and a chevron is the card's
 * own way of saying "this leads somewhere".
 */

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

/**
 * The node, on one line: name and current mark left, the way to change it right.
 *
 * The row no longer carries the node's probe latency. Home already shows one
 * round trip — the tunnel's — and a second number beside it measured a
 * different path, so the two disagreed in public. The probe latency lives in
 * the picker, where it is the thing being compared.
 */

/**
 * The recent rows, without a header.
 *
 * The card had a clock glyph and a "Recent" caption, which cost about 28dp of
 * the one screen the page must fit on. The rows are the card's whole content
 * and each one is a node the app has used; the caption named what the rows
 * already are, so it went and the first row now meets the card's top edge.
 */

/**
 * One recent node, on one line: flag and name left, latency and availability
 * right. The row selects; it does not navigate, so there is no chevron to
 * promise a page that does not exist.
 */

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
