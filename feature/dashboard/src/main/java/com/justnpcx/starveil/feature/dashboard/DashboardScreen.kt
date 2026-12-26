package com.justnpcx.starveil.feature.dashboard

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.VpnService
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justnpcx.starveil.core.model.NodeSelectionMode
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.model.isReliable
import com.justnpcx.starveil.core.model.latencyGrade
import com.justnpcx.starveil.core.ui.components.ConnectionCore
import com.justnpcx.starveil.core.ui.components.visualRippleClip
import com.justnpcx.starveil.core.ui.components.ConnectionCoreGeometry
import com.justnpcx.starveil.core.ui.components.HomeRingDefaults
import com.justnpcx.starveil.core.ui.components.homeRingLayout
import com.justnpcx.starveil.core.ui.components.ConnectionState
import com.justnpcx.starveil.core.ui.components.MiddleEllipsisText
import com.justnpcx.starveil.core.ui.components.StarveilSkeletonBlock
import com.justnpcx.starveil.core.ui.components.StarveilSnackbarHost
import com.justnpcx.starveil.core.ui.components.latencyColor
import com.justnpcx.starveil.core.ui.components.rememberSkeletonAlpha
import com.justnpcx.starveil.core.ui.theme.Motion
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.util.RateParts
import com.justnpcx.starveil.core.ui.util.effectiveMotionScale
import com.justnpcx.starveil.core.ui.util.focusRing
import com.justnpcx.starveil.core.ui.util.rememberNetworkAvailable
import com.justnpcx.starveil.feature.dashboard.power.PowerAction
import com.justnpcx.starveil.feature.dashboard.power.PowerInputs
import com.justnpcx.starveil.feature.dashboard.power.PowerState
import com.justnpcx.starveil.feature.dashboard.power.resolvePowerFace
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** M2-5: the status word stays at least this long after connecting starts. */
internal const val STATUS_WORD_MIN_DWELL_MS = 400L

/**
 * Dashboard — Z12.1 minimal home: one ring, a node-name row, a handle and the
 * text-only dock. Everything else lives in the swipe-up info layer.
 *
 * Tap the ring to connect/disconnect, long-press it to open the node picker.
 * Swipe up anywhere on the page (or tap the handle / node-name row) to open
 * the info layer. The old title row, data panel, traffic line, subscription
 * ring and history rows are gone from Home; the info layer carries them.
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
    /** The node picker's manage action opens the Nodes tab. */
    onOpenNodes: () -> Unit = {},
    /** The doctor, for a face whose fix is "look at the diagnosis". */
    onOpenDiagnostics: () -> Unit = {},
    /** The settings page, for clock and routing fixes. */
    onOpenSettings: () -> Unit = {},
    /** Measures one node's direct TCP latency; supplied by :app. */
    onTestNode: suspend (Long) -> Unit = {},
    /** Opens the editor for the current node; supplied by :app. */
    onEditNode: (ProfileType, Long) -> Unit = { _, _ -> },
    /** Posts the persistent-failure system notification; supplied by :app. */
    onFailureNotice: (String) -> Unit = {},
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
            loading = state.initialLoading,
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
    // Confirmation for a user action (copying an exit IP), never for a
    // connection warning or failure.
    val scope = rememberCoroutineScope()

    // A switch to another node starts its probe immediately; the picker's pill
    // shows the measuring state until the result lands.
    fun startNodeTest(id: Long, auto: Boolean = false) {
        if (!viewModel.beginNodeTest(id, auto)) return
        scope.launch {
            try {
                onTestNode(id)
            } finally {
                viewModel.endNodeTest(id)
            }
        }
    }

    LaunchedEffect(state.selectedNodeId) {
        val id = state.selectedNodeId ?: return@LaunchedEffect
        startNodeTest(id, auto = true)
    }
    var pickerOpen by remember { mutableStateOf(false) }
    var infoOpen by remember { mutableStateOf(false) }
    val connected = state.connectionState == ConnectionState.CONNECTED ||
        state.connectionState == ConnectionState.WARNING

    // Persistent conditions leave the home page entirely: they go to a
    // low-importance system notification that opens diagnostics, and their
    // full reason stays in diagnostics/logs. No warning or failure notice is
    // shown on the home page, in a Snackbar, in the info layer or in a slot.
    val notice = state.notice
    val noticeText = notice?.text()
    val persistent = notice?.isPersistent() == true
    LaunchedEffect(notice) {
        if (persistent && noticeText != null) {
            onFailureNotice(noticeText)
        }
    }

    // Every tap on the ring goes through here, so the face and the action
    // cannot drift apart: the label the reader sees and the thing that happens
    // are one value.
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

    fun copyIp(ip: String) {
        context.getSystemService(ClipboardManager::class.java)
            ?.setPrimaryClip(ClipData.newPlainText("Starveil", ip))
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(
                context.getString(R.string.dashboard_ip_copied),
                duration = SnackbarDuration.Short,
            )
        }
    }

    val nowMs = rememberOneSecondNow(state.sessionStartedAt ?: 0L, connected)
    val stateWord = stringResource(face.state.wordRes())
    val actionDesc = stringResource(face.primary.actionDescRes())
    val motionScale = effectiveMotionScale()
    // M2-5: the status word has a 400ms minimum dwell, but cancel and failure
    // pre-empt it (the effect restarts and lands on the new word immediately);
    // the arc and halo follow the real state without waiting.
    var shownWord by remember { mutableStateOf(stateWord) }
    var shownState by remember { mutableStateOf(face.state) }
    var connectingSinceMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(face.state, stateWord, motionScale) {
        val target = face.state
        val targetConnecting = target == PowerState.STARTING || target == PowerState.VERIFYING
        if (targetConnecting) {
            if (shownState != PowerState.STARTING && shownState != PowerState.VERIFYING) {
                connectingSinceMs = SystemClock.elapsedRealtime()
            }
            shownWord = stateWord
            shownState = target
        } else {
            val wasConnecting =
                shownState == PowerState.STARTING || shownState == PowerState.VERIFYING
            if (wasConnecting && target == PowerState.ON && motionScale > 0f) {
                val elapsed = SystemClock.elapsedRealtime() - connectingSinceMs
                delay((STATUS_WORD_MIN_DWELL_MS - elapsed).coerceAtLeast(0L))
            }
            shownWord = stateWord
            shownState = target
        }
    }
    // M2-5/P1: announce a real failure once to TalkBack. The failure counter
    // is written only by failed connect outcomes — a user cancel (stopping the
    // tunnel from the tile/notification while connecting) is a plain
    // CONNECTING→DISCONNECTED with the counter untouched, so it stays silent.
    val view = LocalView.current
    val connectFailedText = stringResource(R.string.dashboard_connect_failed)
    val killSwitchFailedText = stringResource(R.string.dashboard_notice_kill_switch_failed)
    val siteLocksFailedText = stringResource(R.string.dashboard_notice_site_locks_failed)
    val connectedText = stringResource(R.string.dashboard_state_connected)
    val disconnectedText = stringResource(R.string.dashboard_state_disconnected)
    var lastConnection by remember { mutableStateOf(state.connectionState) }
    var lastFailures by remember { mutableIntStateOf(state.connectFailureCount) }
    LaunchedEffect(state.connectionState, state.connectFailureCount) {
        val previous = lastConnection
        val now = state.connectionState
        val failureNew = state.connectFailureCount > lastFailures
        lastConnection = now
        lastFailures = state.connectFailureCount
        val isConnected = now == ConnectionState.CONNECTED || now == ConnectionState.WARNING
        val wasConnected =
            previous == ConnectionState.CONNECTED || previous == ConnectionState.WARNING
        val wasConnecting =
            previous == ConnectionState.CONNECTING || previous == ConnectionState.BLOCKED
        val failureNotice = state.notice == DashboardNotice.KillSwitchFailed ||
            state.notice == DashboardNotice.SiteLocksBlockFailed
        when {
            // A real failure announces once with the text of its notice; a
            // user cancel is a plain CONNECTING -> DISCONNECTED with the
            // failure counter untouched. The counter and notice land in the
            // same state update, so this snapshot always carries both.
            failureNew -> view.announceForAccessibility(
                when (state.notice) {
                    DashboardNotice.KillSwitchFailed -> killSwitchFailedText
                    DashboardNotice.SiteLocksBlockFailed -> siteLocksFailedText
                    else -> connectFailedText
                },
            )
            isConnected && !wasConnected -> view.announceForAccessibility(connectedText)
            now == ConnectionState.DISCONNECTED && (wasConnected || wasConnecting) &&
                !failureNotice ->
                view.announceForAccessibility(disconnectedText)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        HomeContent(
            state = state,
            stateWord = shownWord,
            actionDesc = actionDesc,
            primaryAction = face.primary,
            onRingClick = { runAction(face.primary) },
            onRingLongClick = { pickerOpen = true },
            onOpenInfo = { infoOpen = true },
        )

        StarveilSnackbarHost(
            hostState = snackbar,
            modifier = Modifier.align(Alignment.BottomCenter),
        )

        HomeInfoSheet(
            visible = infoOpen,
            state = state,
            connected = connected,
            nowMs = nowMs,
            onDismiss = { infoOpen = false },
            onSelectRecent = { id ->
                infoOpen = false
                viewModel.selectNode(id)
            },
            onRefresh = viewModel::refreshSubscription,
            onCopyIp = { ip -> copyIp(ip) },
        )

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
                testingNodeIds = state.testingNodeIds,
                onRetest = { id -> startNodeTest(id) },
                onFavorite = { id -> viewModel.toggleFavorite(id) },
                onDismiss = { pickerOpen = false },
            )
        }
    }
}

/**
 * The ring's centre as a fraction of the page's available height.
 *
 * 42% on every window: 360×800 gives y = 336. Taller and shorter windows split
 * the increment 42:58 around the ring rather than pinning a pixel gap.
 */
internal fun homeRingCenterY(availableHeightDp: Float): Float =
    availableHeightDp * StarveilSpacing.homeRingCenterFraction

/**
 * The minimal Home page: ring, node-name row and handle, over the page's own
 * background. Stateless so tests can drive it directly with a crafted state.
 */
@Composable
internal fun HomeContent(
    state: DashboardUiState,
    stateWord: String,
    actionDesc: String,
    primaryAction: PowerAction,
    onRingClick: () -> Unit,
    onRingLongClick: () -> Unit,
    onOpenInfo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val thresholdPx = with(LocalDensity.current) {
        StarveilSpacing.homeSwipeUpThreshold.toPx()
    }
    val openInfo by rememberUpdatedState(onOpenInfo)
    // Null until the first layout pass reports where the content box starts
    // in window coordinates. Drawing the ring before that measurement would
    // put it one chrome slot too low for a frame and then jump it up.
    var contentTopPx by remember { mutableStateOf<Int?>(null) }
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                contentTopPx = coords.positionInWindow().y.toInt()
            }
            .pointerInput(thresholdPx) {
                var total = 0f
                detectVerticalDragGestures(
                    onDragStart = { total = 0f },
                    onDragCancel = { total = 0f },
                    onDragEnd = {
                        if (total <= -thresholdPx) openInfo()
                        total = 0f
                    },
                    onVerticalDrag = { _, dragAmount -> total += dragAmount },
                )
            },
    ) {
        // 42% of the window, not of the content box: the reference frame is
        // the window's physical height including the status bar and excluding
        // the navigation bar (360×800 gives ring centre y=336). The offsets
        // below are applied inside the shell's content box, so subtract the
        // measured top of this box in window coordinates rather than
        // guessing "status bar + title slot": the chrome can change shape, and
        // only the measurement knows where the content actually starts.
        val density = LocalDensity.current
        val windowHeight = with(density) {
            val physical = LocalView.current.rootView.height - WindowInsets.navigationBars.getBottom(this)
            physical.toDp()
        }.takeIf { it.value > 0f } ?: maxHeight
        val measuredTop = contentTopPx
        if (measuredTop != null) {
            val contentTop = with(density) { measuredTop.toDp() }
            // E2: short (landscape / split-screen) windows clamp the ring's
            // halo top to 0 and step the diameter down 8dp at a time (never
            // below 96dp) until the name row clears the 56dp handle reserve.
            // Normal portrait windows keep the 1.0.11 geometry exactly.
            val nameRowHeightDp = with(density) {
                val content = StarveilType.rowTitle.lineHeight.toDp() +
                    StarveilSpacing.homeNodeLatencyGap +
                    StarveilType.mono.lineHeight.toDp()
                maxOf(HomeRingDefaults.nameRowHeightDp, content.value)
            }
            val layout = homeRingLayout(
                windowHeightDp = windowHeight.value,
                contentTopDp = contentTop.value,
                contentHeightDp = maxHeight.value,
                nameRowHeightDp = nameRowHeightDp,
            )
            val diameterDp = layout.diameterDp
            val ringTop = layout.ringTopDp.dp
            val nodeRowTop = layout.nodeRowTopDp.dp
            val nodeDesc = when {
                state.initialLoading -> stringResource(R.string.dashboard_latency_unknown)
                state.selectedNodeName != null -> splitNodeFlag(state.selectedNodeName).second
                else -> stringResource(R.string.dashboard_no_node)
            }

            ConnectionCore(
                state = state.coreState,
                busy = state.isBusy,
                diameter = diameterDp.dp,
                label = stateWord,
                contentDescription = stringResource(
                    R.string.dashboard_core_desc,
                    stateWord,
                    nodeDesc,
                    actionDesc,
                ),
                onClick = onRingClick,
                onLongClick = onRingLongClick,
                // E-A2: busy stays focusable (D-pad can land on the ring and
                // see its focus arc) while a disabled/WAIT face is not.
                enabled = primaryAction != PowerAction.WAIT || state.isBusy,
                downlinkBytesPerSec = state.stats.downlinkRate,
                uplinkBytesPerSec = state.stats.uplinkRate,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = ringTop)
                    .testTag("home-ring"),
            )

            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    // E-A5: the 48dp hit box is centred on the 44dp visual row,
                    // so its top sits 2dp higher; the content itself does not
                    // move (the 44dp inner box starts at the old nodeRowTop).
                    .offset(y = nodeRowTop - StarveilSpacing.xxs)
                    .fillMaxWidth()
                    .padding(horizontal = StarveilSpacing.pageMargin),
                contentAlignment = Alignment.Center,
            ) {
                HomeNodeNameRow(
                    state = state,
                    onOpenInfo = onOpenInfo,
                )
            }
        }

        HomeHandle(
            onOpenInfo = onOpenInfo,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

@Composable
private fun HomeNodeNameRow(
    state: DashboardUiState,
    onOpenInfo: () -> Unit,
) {
    val openInfoDesc = stringResource(R.string.dashboard_open_info)
    val motionScale = effectiveMotionScale()
    val density = LocalDensity.current
    var visualHeight by remember { mutableStateOf(StarveilSpacing.homeNodeNameRowHeight) }
    val nameAlpha = remember { Animatable(1f) }
    val selectedName = state.selectedNodeName
    LaunchedEffect(selectedName, motionScale) {
        if (motionScale > 0f && selectedName != null) {
            nameAlpha.snapTo(0f)
            nameAlpha.animateTo(
                targetValue = 1f,
                animationSpec = Motion.enter<Float>(
                    Motion.short,
                    motionScale,
                    delayMs = Motion.duration(Motion.nameDelay, motionScale),
                ),
            )
        } else {
            nameAlpha.snapTo(1f)
        }
    }
    Box(
        modifier = Modifier
            .widthIn(max = StarveilSpacing.homeNodeNameMaxWidth)
            .fillMaxWidth()
            // E-A5: 48dp transparent hit box; the visible row inside stays 44dp.
            // E3: both grow at large font scales instead of clipping text.
            .heightIn(min = StarveilSpacing.touchTarget)
            .graphicsLayer { alpha = nameAlpha.value }
            .focusRing(StarveilSpacing.focusRingRadiusLg, StarveilColors.accent)
            // C2/P1-3: the ripple clips to the measured visual row (44dp at
            // 1.0, grows with font scale) inside the 48dp hit box.
            .visualRippleClip(
                visualHeight = visualHeight,
                cornerRadius = StarveilSpacing.none,
            )
            .clickable(role = Role.Button, onClick = onOpenInfo)
            .semantics { contentDescription = openInfoDesc }
            .testTag("home-node-row"),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = StarveilSpacing.homeNodeNameRowHeight)
                .onSizeChanged { visualHeight = with(density) { it.height.toDp() } }
                .testTag("home-node-row-visual"),
            contentAlignment = Alignment.Center,
        ) {
            if (state.initialLoading) {
                StarveilSkeletonBlock(
                    alpha = rememberSkeletonAlpha(),
                    color = StarveilColors.line,
                    modifier = Modifier
                        .size(
                            StarveilSpacing.homeNodeSkeletonWidth,
                            StarveilSpacing.homeNodeSkeletonHeight,
                        )
                        .testTag("home-node-skeleton"),
                    corner = StarveilSpacing.xs,
                )
            } else {
            val nodeName = state.selectedNodeName
            val disconnected = state.connectionState == ConnectionState.DISCONNECTED
            when {
                nodeName == null -> NodeNameDecorRow(
                    name = stringResource(R.string.dashboard_no_node),
                    latency = null,
                    latencyTone = StarveilColors.ink2,
                )
                else -> {
                    // Z13 §9.1: the node name is always the protagonist; the
                    // state word lives in the ring only. Disconnected shows the
                    // name without a latency line (no stale reading).
                    val ms = state.health?.emaMs
                    val reliable = state.health?.isReliable() ?: true
                    val tone = if (ms == null) {
                        StarveilColors.ink2
                    } else {
                        latencyColor(latencyGrade(ms, reliable))
                    }
                    NodeNameDecorRow(
                        // The flag emoji is a colour; the home row is neutral ink
                        // plus one graded latency, so only the plain name shows.
                        name = splitNodeFlag(nodeName).second,
                        latency = if (disconnected) {
                            null
                        } else {
                            ms?.let { stringResource(R.string.dashboard_recent_health, it) }
                                ?: stringResource(R.string.dashboard_latency_unknown)
                        },
                        latencyTone = tone,
                    )
                }
            }
            }
        }
    }
}

/**
 * Z13 §6: two-line home node row.
 *
 * Line 1 is the name centred on the ring axis, with a fading 1dp rule and a
 * 4dp diamond on both sides, the diamond 12dp from the text. The total width
 * is clamp(name + 88dp, 160dp, 328dp), so short names contract and long names
 * keep a middle ellipsis that preserves head and tail. Line 2 is the graded
 * latency, independently centred on the same axis; its line box is always
 * reserved, so the name length never moves the latency.
 */
@Composable
private fun NodeNameDecorRow(
    name: String,
    latency: String?,
    latencyTone: Color,
) {
    val nameStyle = StarveilType.rowTitle
    val latencyStyle = StarveilType.mono
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val available = maxWidth
        val natural = remember(name, nameStyle, density.fontScale) {
            with(density) {
                measurer.measure(name, nameStyle, maxLines = 1, softWrap = false)
                    .size.width.toDp()
            }
        }
        val upper = maxOf(
            StarveilSpacing.homeNodeNameMinWidth,
            minOf(StarveilSpacing.homeNodeNameMaxWidth, available),
        )
        val totalWidth = (natural + StarveilSpacing.homeNodeNameDecorOverhead)
            .coerceIn(StarveilSpacing.homeNodeNameMinWidth, upper)
        val nameMax = (totalWidth - StarveilSpacing.homeNodeNameDecorOverhead)
            .coerceAtLeast(StarveilSpacing.homeNodeLineMinWidth)
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.width(totalWidth),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FadingRule(
                    fadeOutToLeft = true,
                    modifier = Modifier
                        .weight(1f)
                        .height(StarveilSpacing.homeNodeLineHeight)
                        .testTag("node-line-left"),
                )
                Spacer(modifier = Modifier.width(StarveilSpacing.homeNodeDecorGap))
                NodeDiamond()
                Spacer(modifier = Modifier.width(StarveilSpacing.homeNodeDiamondTextGap))
                MiddleEllipsisText(
                    text = name,
                    style = nameStyle,
                    color = StarveilColors.ink,
                    modifier = Modifier.widthIn(max = nameMax),
                    ellipsis = { value, keep -> nodeNameMiddleEllipsis(value, keep) },
                )
                Spacer(modifier = Modifier.width(StarveilSpacing.homeNodeDiamondTextGap))
                NodeDiamond()
                Spacer(modifier = Modifier.width(StarveilSpacing.homeNodeDecorGap))
                FadingRule(
                    fadeOutToLeft = false,
                    modifier = Modifier
                        .weight(1f)
                        .height(StarveilSpacing.homeNodeLineHeight)
                        .testTag("node-line-right"),
                )
            }
            Spacer(modifier = Modifier.height(StarveilSpacing.homeNodeLatencyGap))
            if (latency != null) {
                Text(
                    text = latency,
                    style = latencyStyle,
                    color = latencyTone,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.tileLineHeight(latencyStyle),
                )
            } else {
                Spacer(
                    modifier = Modifier.height(
                        with(density) { latencyStyle.lineHeight.toDp() },
                    ),
                )
            }
        }
    }
}

@Composable
private fun FadingRule(
    fadeOutToLeft: Boolean,
    modifier: Modifier = Modifier,
) {
    val ink = StarveilColors.ink2
    val colors = if (fadeOutToLeft) {
        listOf(ink.copy(alpha = 0f), ink.copy(alpha = 0.35f))
    } else {
        listOf(ink.copy(alpha = 0.35f), ink.copy(alpha = 0f))
    }
    Box(modifier = modifier.background(Brush.horizontalGradient(colors)))
}

@Composable
private fun NodeDiamond() {
    Box(
        modifier = Modifier
            .size(StarveilSpacing.homeNodeDiamondSize)
            .graphicsLayer { rotationZ = 45f }
            .background(StarveilColors.ink2),
    )
}

@Composable
private fun HomeHandle(
    onOpenInfo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val openInfoDesc = stringResource(R.string.dashboard_open_info)
    Box(
        modifier = modifier
            .padding(bottom = StarveilSpacing.homeHandleBottomInset)
            .width(StarveilSpacing.touchTarget)
            .height(StarveilSpacing.homeHandleTouchHeight),
        contentAlignment = Alignment.Center,
    ) {
        // C2: the ripple clips to the 36x4dp visual handle inside the 48dp
        // target; the visual handle is a sibling so the clip never touches it.
        Box(
            modifier = Modifier
                .matchParentSize()
                .focusRing(StarveilSpacing.focusRingRadiusPill, StarveilColors.accent)
                .visualRippleClip(
                    visualHeight = StarveilSpacing.homeHandleHeight,
                    visualWidth = StarveilSpacing.homeHandleWidth,
                )
                .clickable(role = Role.Button, onClick = onOpenInfo)
                .semantics { contentDescription = openInfoDesc }
                .testTag("home-handle"),
        )
        Box(
            modifier = Modifier
                .width(StarveilSpacing.homeHandleWidth)
                .height(StarveilSpacing.homeHandleHeight)
                .clip(StarveilShapes.chip)
                .background(StarveilColors.line),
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
    DashboardNotice.WireGuardDnsMissing -> stringResource(R.string.dashboard_notice_wg_dns)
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

/** The ring's one word, per face. */
private fun PowerState.wordRes(): Int = when (this) {
    PowerState.LOADING -> R.string.dashboard_state_loading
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

internal fun formatRateParts(bytesPerSecond: Long): RateParts =
    com.justnpcx.starveil.core.ui.util.formatRateParts(bytesPerSecond)

/**
 * A condition that lasts, as opposed to a one-off confirmation.
 *
 * Only these post the low-importance failure notification; transient notices
 * are not shown on the home page.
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
    DashboardNotice.WireGuardDnsMissing,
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

internal fun formatRate(bytesPerSecond: Long): String =
    com.justnpcx.starveil.core.ui.util.formatRate(bytesPerSecond)

internal fun formatBytes(bytes: Long): String =
    com.justnpcx.starveil.core.ui.util.formatBytes(bytes)
