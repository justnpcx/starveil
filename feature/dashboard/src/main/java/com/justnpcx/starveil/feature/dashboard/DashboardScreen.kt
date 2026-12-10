package com.justnpcx.starveil.feature.dashboard

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import com.justnpcx.starveil.core.ui.components.ConnectionState
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.components.StarveilSelectedBadge
import com.justnpcx.starveil.core.ui.components.StarveilDivider
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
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
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.onScreenVisible()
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
    var exitOpen by remember { mutableStateOf(false) }
    val cannotProbe = stringResource(R.string.dashboard_exit_not_connected)
    // The dialog describes a live measurement. When the tunnel goes down there
    // is nothing live left to describe, so the dialog closes with it instead
    // of hanging over a card that has fallen back to the last session.
    val connected = state.connectionState == ConnectionState.CONNECTED ||
        state.connectionState == ConnectionState.WARNING
    LaunchedEffect(exitOpen, connected, state.exit) {
        if (exitOpen && (!connected || state.exit == null)) exitOpen = false
    }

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

    // Every page scrolls, in every orientation.
    //
    // "Portrait never scrolls" was the rule that made a short phone's health
    // card unreachable: the column overflowed, the overflow was clipped, and
    // there was no gesture that could bring it back. A tall screen pays
    // nothing for this — the column is shorter than the window, so the scroll
    // never engages and the first screen is the same pixels it always was.
    Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // How much of the fixed stack this window can hold. The ring never
        // changes size — everything else gives a little, in three steps, so a
        // 700dp phone shows the whole page without a scroll while an 872dp one
        // keeps the 0.9.4 composition pixel for pixel.
        val metrics = homeMetricsFor(maxHeight)
        // What the status slot says: a persistent condition, and nothing else.
        // The first-connect hint that used to live here was a second copy of
        // the ring's own "Tap to connect", 24dp below it — the ring already
        // carries the instruction, so the slot now costs nothing until there
        // is something to report.
        val slotHasContent = persistent && noticeText != null
        val slotHeight = if (metrics.collapseEmptySlot && !slotHasContent) 0.dp else metrics.contextSlot
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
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
                hint = stringResource(
                    when (state.coreState) {
                        ConnectionState.DISCONNECTED -> R.string.dashboard_hint_connect
                        ConnectionState.CONNECTING -> R.string.dashboard_hint_connecting
                        ConnectionState.CONNECTED -> R.string.dashboard_hint_disconnect
                        ConnectionState.BLOCKED -> R.string.dashboard_hint_blocked
                        ConnectionState.WARNING -> R.string.dashboard_hint_disconnect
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
                onClick = { requestVpnConsent { viewModel.onCoreClick() } },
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

            SpeedSection(state = state, modifier = Modifier.heightIn(min = metrics.telemetry))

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
                if (persistent && noticeText != null) {
                    val expandable = notice is DashboardNotice.KernelRefused
                    Text(
                        text = noticeText,
                        style = StarveilType.label,
                        color = when (notice) {
                            DashboardNotice.KillSwitchBlocking -> StarveilColors.errText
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

            Spacer(modifier = Modifier.height(metrics.cardGap))

            // One card, two zones: the node above, the exit below. They were
            // two cards because they were two objects; they are one object now
            // — the connection — and a single edge says so without repeating
            // the card grammar twice on one screen.
            ConnectionCard(
                state = state,
                onOpenNodes = onOpenNodes,
                onOpenDetails = { exitOpen = true },
                onRetry = viewModel::retryExitProbe,
                // The last-session snapshot has a Connect button of its own;
                // it goes through the same consent path as the ring.
                // With no tunnel there is nothing to probe through: asking
                // would go out directly and overwrite the last session's
                // snapshot with a measurement of the phone's own connection.
                // Say so instead, and leave the snapshot alone.
                onCannotProbe = {
                    scope.launch {
                        snackbar.showSnackbar(
                            cannotProbe,
                            duration = SnackbarDuration.Short,
                        )
                    }
                },
                padding = metrics.cardPadding,
                rowPadding = metrics.rowPadding,
            )

            // The recent rows are content, not navigation: they fill the space
            // under the connection card and each one is a node the app has
            // actually used. With no history the whole group is absent — card
            // and header included — so a first launch never shows an empty
            // shelf.
            if (state.recentNodes.isNotEmpty()) {
                Spacer(modifier = Modifier.height(metrics.sectionGap))
                RecentCard(
                    nodes = state.recentNodes,
                    onSelect = viewModel::selectRecentNode,
                    rowPadding = metrics.rowPadding,
                    rowMin = metrics.recentRowMin,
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

        if (exitOpen) {
            state.exit?.let { exit ->
                ExitDetailsDialog(
                    exit = exit,
                    smoothedRttMs = state.exitSmoothedRttMs,
                    sessionStartedAt = state.sessionStartedAt,
                    lastExit = state.lastExit,
                    onDismiss = { exitOpen = false },
                )
            }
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
 * The exit, in both states, at one height.
 *
 * Three rows always: the address, the round trip, and the session clock. The
 * disconnected card is the last session's snapshot in secondary ink, not a
 * dimmed card. A connected session with no answer yet is its own row text —
 * "not measured" and "probe failed" are different verdicts, and neither one
 * may borrow the previous session's value.
 */
@Composable
private fun ExitZone(
    state: DashboardUiState,
    mode: ExitCardMode,
    padding: Dp,
) {
    val live = state.exit
    val last = state.lastExit
    val muted = mode == ExitCardMode.LAST || mode == ExitCardMode.NONE
    val noRecord = stringResource(R.string.dashboard_exit_no_record)
    val connectedMode = mode == ExitCardMode.LIVE ||
        mode == ExitCardMode.NOT_MEASURED ||
        mode == ExitCardMode.FAILED

    val address = when (mode) {
        ExitCardMode.LIVE -> live?.address
        ExitCardMode.LAST -> last?.address
        else -> null
    }
    val ip = address ?: "—"
    val ipSub = when (mode) {
        ExitCardMode.LIVE -> state.selectedNodeName?.let {
            stringResource(R.string.dashboard_bento_via, it)
        } ?: noRecord
        ExitCardMode.LAST -> last?.sessionStartedAt?.takeIf { it > 0 }?.let {
            stringResource(R.string.dashboard_bento_last_measured, sessionClock(it).text)
        }
        ExitCardMode.NOT_MEASURED -> stringResource(R.string.dashboard_exit_unmeasured)
        ExitCardMode.FAILED -> stringResource(R.string.dashboard_exit_probe_failed)
        ExitCardMode.NONE -> noRecord
    }

    val rttMs = when (mode) {
        ExitCardMode.LIVE -> state.exitSmoothedRttMs ?: live?.rttMs
        ExitCardMode.LAST -> last?.rttMs
        else -> null
    }
    val rttSub = when (mode) {
        ExitCardMode.LIVE -> null
        ExitCardMode.LAST -> stringResource(R.string.dashboard_bento_last_probe)
        ExitCardMode.NOT_MEASURED -> stringResource(R.string.dashboard_exit_unmeasured)
        ExitCardMode.FAILED -> stringResource(R.string.dashboard_exit_probe_failed)
        ExitCardMode.NONE -> noRecord
    }

    // The disconnected clock belongs to the snapshot, not to the most recent
    // session: a session that never reached an exit must not date an older
    // address.
    val startedAt = if (muted) {
        last?.sessionStartedAt?.takeIf { it > 0 } ?: state.sessionStartedAt
    } else {
        state.sessionStartedAt
    }
    val startedClock = startedAt?.let { sessionClock(it) }
    val duration = if (connectedMode && startedAt != null) {
        sessionDurationText(startedAt = startedAt, ticking = true)
    } else {
        null
    }
    val sessionValue = when {
        connectedMode -> duration ?: "—"
        // A half tile cannot hold "12-10 22:10" at 24sp: the snapshot's date
        // moves to the caption and the value stays the clock.
        mode == ExitCardMode.LAST -> startedClock?.let {
            if (it.today) it.text else it.text.takeLast(5)
        } ?: "—"
        else -> "—"
    }
    val sessionSub = when {
        connectedMode -> startedClock?.let {
            stringResource(R.string.dashboard_bento_started, it.text)
        } ?: noRecord
        mode == ExitCardMode.LAST -> startedClock?.let {
            if (it.today) {
                stringResource(R.string.dashboard_exit_last_session)
            } else {
                it.text.dropLast(6).trim() + " · " +
                    stringResource(R.string.dashboard_exit_last_session)
            }
        } ?: noRecord
        else -> noRecord
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = padding,
                    top = StarveilSpacing.md,
                    end = padding,
                    bottom = padding,
                ),
        ) {
            StatTile(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(84.dp),
                label = stringResource(R.string.dashboard_exit_address),
                value = ip,
                sub = ipSub,
                muted = muted,
                face = if (connectedMode) {
                    Brush.linearGradient(
                        listOf(StarveilColors.accentSoft, StarveilColors.sunken),
                    )
                } else {
                    null
                },
                badge = if (mode == ExitCardMode.LIVE) {
                    { LiveChip() }
                } else {
                    null
                },
                valueSizeSp = 20f,
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.sm))
            Row(horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.sm)) {
                StatTile(
                    modifier = Modifier
                        .weight(1f)
                        .height(84.dp),
                    label = stringResource(R.string.dashboard_exit_rtt_smoothed),
                    value = rttMs?.toString() ?: "—",
                    unit = if (rttMs != null) "ms" else null,
                    sub = rttSub,
                    muted = muted,
                    footer = if (mode == ExitCardMode.LIVE && rttMs != null) {
                        { QualityBars(rttMs) }
                    } else {
                        null
                    },
                )
                StatTile(
                    modifier = Modifier
                        .weight(1f)
                        .height(84.dp),
                    label = stringResource(R.string.dashboard_bento_session),
                    value = sessionValue,
                    sub = sessionSub,
                    muted = muted,
                )
            }
        }
    }
}

/**
 * One block in the exit bento: a technical label, a figure, and at most one
 * line of context. No edge — the face is a step of the card's own surface.
 */
@Composable
private fun StatTile(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
    unit: String? = null,
    sub: String? = null,
    muted: Boolean = false,
    face: Brush? = null,
    badge: (@Composable () -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
    valueSizeSp: Float = 24f,
) {
    val shape = StarveilShapes.block
    Column(
        modifier = modifier
            .clip(shape)
            .then(
                if (face != null) {
                    Modifier.background(face, shape)
                } else {
                    // One step darker than the card: a block has to read as a
                    // recess, not as a faint rectangle with text on it.
                    Modifier.background(StarveilColors.sunken.copy(alpha = 0.62f), shape)
                },
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label.uppercase(),
                style = StarveilType.tech.copy(fontSize = 9.5.sp, letterSpacing = 0.9.sp),
                color = StarveilColors.ink2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            badge?.invoke()
        }
        Spacer(modifier = Modifier.height(5.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = value,
                style = StarveilType.numInline.copy(
                    fontSize = valueSizeSp.sp,
                    lineHeight = (valueSizeSp * 1.12f).sp,
                ),
                color = if (muted) StarveilColors.ink2 else StarveilColors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (unit != null) {
                Text(
                    text = " $unit",
                    style = StarveilType.tech,
                    color = StarveilColors.ink2,
                    maxLines = 1,
                )
            }
        }
        if (sub != null) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = sub,
                style = StarveilType.label.copy(fontSize = 10.sp, lineHeight = 13.sp),
                color = StarveilColors.ink3,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (footer != null) {
            Spacer(modifier = Modifier.height(4.dp))
            footer()
        }
    }
}

/** The live marker on the IP block: a lit dot and the word. */
@Composable
private fun LiveChip() {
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
            text = stringResource(R.string.dashboard_bento_live),
            style = StarveilType.tech.copy(fontSize = 9.sp, letterSpacing = 0.8.sp),
            color = StarveilColors.ok,
            maxLines = 1,
        )
    }
}

/** Three bars: how the round trip grades. Not a number the reader has to know. */
@Composable
private fun QualityBars(ms: Long) {
    val (filled, color) = when {
        ms <= 90 -> 3 to StarveilColors.ok
        ms <= 200 -> 2 to StarveilColors.warn
        else -> 1 to StarveilColors.err
    }
    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        repeat(3) { index ->
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height((4f + index * 2.5f).dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (index < filled) color else StarveilColors.line),
            )
        }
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
                style = StarveilType.tech.copy(fontSize = 13.sp),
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
private fun formatScaledParts(value: Double, units: List<String>): RateParts {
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
    onOpenNodes: () -> Unit,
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
        CardZone(onClick = onOpenNodes) {
            NodeZone(
                name = state.selectedNodeName ?: stringResource(R.string.dashboard_no_node),
                health = state.health,
                current = state.selectedNodeName != null,
                padding = padding,
                rowPadding = rowPadding,
                // A stopped tunnel is a snapshot, and the row says so instead
                // of repeating the node's own health number: the blocks below
                // are the last session, and the chip is what makes that read
                // as a state rather than as a stale measurement.
                trailing = if (mode == ExitCardMode.LAST) {
                    { LastSessionChip() }
                } else {
                    null
                },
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
                padding = padding,
            )
        }
    }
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
 * The node, on one line: flag and name left, latency and availability right.
 *
 * The name gives up its width first — it is the only part with an ellipsis —
 * and the numbers never wrap, so a long node name cannot push them off.
 */
@Composable
private fun NodeZone(
    name: String,
    health: NodeHealth?,
    /** True when this card's node is a node: the row then says "current". */
    current: Boolean,
    padding: Dp,
    rowPadding: Dp,
    /** Replaces the health number at the end of the row (the last-session chip). */
    trailing: (@Composable () -> Unit)? = null,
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
        if (trailing != null) {
            Spacer(modifier = Modifier.width(StarveilSpacing.sm))
            trailing()
        } else {
            Spacer(modifier = Modifier.width(StarveilSpacing.md))
            Text(
                text = healthLine(health),
                style = StarveilType.tech,
                color = StarveilColors.ink2,
                maxLines = 1,
            )
        }
    }
}

/** The row-level verdict on a stopped tunnel: these blocks are a snapshot. */
@Composable
private fun LastSessionChip() {
    Text(
        text = stringResource(R.string.dashboard_exit_last_session).uppercase(),
        style = StarveilType.tech.copy(fontSize = 9.5.sp, letterSpacing = 0.9.sp),
        color = StarveilColors.ink2,
        maxLines = 1,
        modifier = Modifier
            .clip(StarveilShapes.chip)
            .background(StarveilColors.sunken)
            .padding(horizontal = 9.dp, vertical = 4.dp),
    )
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
    val collapseEmptySlot: Boolean,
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
        collapseEmptySlot = true,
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
        collapseEmptySlot = true,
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
        collapseEmptySlot = true,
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
