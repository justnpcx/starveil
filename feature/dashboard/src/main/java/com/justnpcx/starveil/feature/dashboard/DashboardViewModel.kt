package com.justnpcx.starveil.feature.dashboard

import androidx.lifecycle.ViewModel
import com.justnpcx.starveil.core.data.preferences.ConnectionTarget
import com.justnpcx.starveil.core.data.preferences.ExitSnapshot
import com.justnpcx.starveil.core.data.preferences.PreferencesRepository
import com.justnpcx.starveil.core.data.repository.GroupRepository
import com.justnpcx.starveil.core.data.repository.NodeHealthRepository
import com.justnpcx.starveil.core.data.repository.ProfileRepository
import com.justnpcx.starveil.core.data.scene.SceneApplyState
import com.justnpcx.starveil.core.kernel.KernelBridge
import com.justnpcx.starveil.core.kernel.KernelConnection
import com.justnpcx.starveil.core.kernel.KernelDiagnostics
import com.justnpcx.starveil.core.kernel.KernelState
import com.justnpcx.starveil.core.kernel.TrafficStats
import com.justnpcx.starveil.core.model.NodeHealth
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.ProxyGroup
import com.justnpcx.starveil.core.model.NodeSelectionMode
import com.justnpcx.starveil.core.model.STICKINESS_MARGIN
import com.justnpcx.starveil.core.model.pickerPolicySummary
import com.justnpcx.starveil.core.model.RoutePreset
import com.justnpcx.starveil.core.model.WEIGHT_FULL
import com.justnpcx.starveil.core.model.displayName
import com.justnpcx.starveil.core.model.nodeHealthOf
import com.justnpcx.starveil.core.ui.components.ConnectionState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** How many recent rows the home page draws. */
private const val RECENT_NODE_LIMIT = 3

/** One rate sample, kept for the traffic sparkline. */
data class TrafficSample(val downlink: Long, val uplink: Long)

/** A recently used node, with the health, last use and subscription the history card draws. */
data class RecentNodeUi(
    val profile: Profile,
    val health: NodeHealth?,
    /** Last time this node carried a connection, from recentNodeUses. */
    val atEpochMs: Long = 0L,
    /** The subscription group's name, mapped through groupId; null for a manual node. */
    val subscriptionName: String? = null,
)

/** One node in the dashboard's picker: the profile and the reading its row shows. */
data class PickerNodeUi(val profile: Profile, val health: NodeHealth?)

/** Single source of truth for the Dashboard screen. */
data class DashboardUiState(
    val connectionState: ConnectionState = ConnectionState.DISCONNECTED,
    /**
     * M2-5/P1: increments only when a connect attempt really failed. A user
     * cancel (e.g. stopping the tunnel from the tile/notification while it is
     * connecting) leaves it unchanged, so the screen never announces "failed"
     * for a cancel.
     */
    val connectFailureCount: Int = 0,
    val stats: TrafficStats = TrafficStats(),
    /** Bounded ring of recent rates; never grows past [HISTORY_SIZE]. */
    val history: List<TrafficSample> = emptyList(),
    /**
     * True until the stored target, nodes, groups and usage have each emitted
     * once. A cold start opens an encrypted database before the first query
     * answers; the screen draws placeholders instead of claiming the library
     * is empty. A genuinely empty library still completes — every source
     * emits its empty value.
     */
    val initialLoading: Boolean = true,
    /** The selected node or group's name, or null when nothing is selected. */
    val selectedNodeName: String? = null,
    /**
     * The node the last auto-pick moved to, or null.
     *
     * The card reads it to say whether the current node was chosen for the user
     * or by them — a mode, not a button. It is not persisted: it describes this
     * session's pick, and after a restart the honest answer is "manual".
     */
    val autoPickedName: String? = null,
    /** Whether the picker may move the selection. Persisted. */
    val selectionMode: NodeSelectionMode = NodeSelectionMode.AUTO,
    /**
     * The selected node's health over the sampling window (§7.2), or null when
     * the target is a group — a group has no single curve. A selected node with
     * no samples yet is present but [NodeHealth.collecting].
     */
    val health: NodeHealth? = null,

    /** What the exit looks like from outside, or null until it has been asked. */
    val exit: com.justnpcx.starveil.core.data.network.ExitInfo? = null,
    /**
     * The exit address's country, from the offline GeoIP table.
     *
     * Null when the address cannot be placed. The device's own locale is not a
     * substitute: it labelled a US exit "China" on a Chinese phone.
     */
    val exitCountry: String? = null,

    /**
     * The exit round trip, smoothed.
     *
     * A single probe is one request through a tunnel: it swings by tens of
     * milliseconds between two samples a minute apart, and a number that jumps
     * reads as a fault. The exponential average keeps the direction of a change
     * and drops the jitter. Null until the first measurement.
     */
    val exitSmoothedRttMs: Long? = null,

    /**
     * Connected, but the whole endpoint chain failed.
     *
     * Different from "no exit yet": this is a verdict about a running tunnel.
     * The card says so instead of leaving a hole where a number should be —
     * the 0.9.20 gap, where a probe that always failed simply drew nothing.
     */
    val exitProbeFailed: Boolean = false,

    /**
     * The last successful exit measurement, kept across launches.
     *
     * The exit card is permanent: when the tunnel is down this is what the
     * card shows, greyed. It is never used to fill a live row — a connected
     * session with no answer yet says "not measured" instead.
     */
    val lastExit: ExitSnapshot? = null,

    /** When the current or last tunnel session started; null when never. */
    val sessionStartedAt: Long? = null,

    /** Up to three recently used nodes, newest first, current excluded. */
    val recentNodes: List<RecentNodeUi> = emptyList(),

    /**
     * Every node the picker offers, in list order.
     *
     * The dashboard keeps its own copy rather than borrowing the Nodes page's
     * state: the picker needs names, folders and readings, and nothing that
     * page's filters or search would otherwise drag along.
     */
    val pickerNodes: List<PickerNodeUi> = emptyList(),

    /**
     * The folders the picker groups [pickerNodes] by.
     *
     * Region groups are omitted: they are a view over nodes that already sit
     * under their subscription, and a picker that lists the same node twice
     * makes the check mark ambiguous.
     */
    val pickerGroups: List<ProxyGroup> = emptyList(),

    /** The node in force, for the picker's check mark. Null for a group target. */
    val selectedNodeId: Long? = null,

    /** The selected node's protocol, for the node card's icon fallback. */
    val selectedProtocol: com.justnpcx.starveil.core.model.ProfileType? = null,

    /** The subscription group behind the current target; null for a manual node. */
    val subscriptionGroupId: Long? = null,
    /** That group's name, shown on the subscription card. Null = manual node. */
    val subscriptionName: String? = null,
    /** How many subscription groups exist; only more than one may show a name. */
    val subscriptionCount: Int = 0,
    /** True when the group name is just the subscription URL's host (a bare domain). */
    val subscriptionNameIsHost: Boolean = false,
    /** Whether the group has a subscription URL and can be refreshed. */
    val subscriptionRefreshable: Boolean = false,
    /** Last successful refresh of that group (per-group stamp), null = never. */
    val subscriptionRefreshedAt: Long? = null,
    /** A refresh for the current subscription is running. */
    val subscriptionRefreshing: Boolean = false,

    /**
     * False only on an install that has never had a tunnel up. The ring's
     * hint is shown exactly then.
     */
    val everConnected: Boolean = false,
    val isBusy: Boolean = false,
    /** What to tell the user, as data. See [DashboardNotice]. */
    val notice: DashboardNotice? = null,
    /**
     * The last self-check found traffic escaping. A warning, not a failure:
     * the tunnel is up and carrying traffic, it just is not trustworthy.
     */
    val leakDetected: Boolean = false,
    /**
     * The tunnel came up but nothing has gone through it.
     *
     * The kernel's state cannot say this: "running" means the config was
     * accepted, not that a packet reached the node. A wrong credential, a dead
     * node or a route into nowhere all look identical from the state machine,
     * and all of them leave the phone with no internet while the icon says
     * connected. See [TrafficWatch].
     */
    val tunnelSilent: Boolean = false,

    /** The routing preset is "everything direct"; the tunnel is not the point. */
    val presetDirect: Boolean = false,

    /** A captive portal was seen by the environment probe. */
    val portalSuspected: Boolean = false,

    /** The device clock is far enough off to break TLS. */
    val clockSkewed: Boolean = false,

    /** The selected subscription's expiry date has passed. */
    val subscriptionExpired: Boolean = false,

    /** The selected subscription's traffic allowance is spent. */
    val quotaExhausted: Boolean = false,

    /** The selected subscription's last reported quota, when it has one. */
    val subscriptionUsage: com.justnpcx.starveil.core.model.SubscriptionUserInfo? = null,

    /** What that quota is doing, from the stored daily readings. */
    val forecast: com.justnpcx.starveil.core.model.TrafficForecast? = null,

    /**
     * What today has used, from the stored daily readings — the number for a
     * provider that reports traffic but no quota. Null when the readings
     * cannot say (no history yet).
     */
    val todayUsedBytes: Long? = null,

    /**
     * Nodes whose latency probe is currently running. The pill draws its
     * measuring state from this set; switching to a node starts one.
     */
    val testingNodeIds: Set<Long> = emptySet(),

    /**
     * True while the usage tile is still waiting for the newly selected
     * target's quota. The previous main value stays on screen and the subline
     * only adds "updating" instead of blanking the tile.
     */
    val usageUpdating: Boolean = false,
) {
    /**
     * What the core draws.
     *
     * Kept apart from [connectionState] on purpose: that one is the tunnel's
     * own state machine, which connect/disconnect write, and "a leak was
     * detected" is a fact about its health rather than a fifth state the
     * machine can be in. Folding it in here keeps the mapping in one place
     * instead of in every reader.
     */
    val coreState: ConnectionState
        get() = if (
            connectionState == ConnectionState.CONNECTED && (leakDetected || tunnelSilent)
        ) {
            ConnectionState.WARNING
        } else {
            connectionState
        }

    companion object {
        const val HISTORY_SIZE = 30
    }
}

/**
 * What the dashboard is telling the user, as data rather than as a sentence.
 *
 * The view model has no Context, and copy written into it is copy the resource
 * system never sees: untranslatable, and invisible to anyone reviewing the
 * app's wording (C1). [KernelRefused] carries the one part that is not fixed
 * text — the kernel's own reason, which the bridge has already redacted.
 */
sealed interface DashboardNotice {
    /** The Kill Switch is blocking every connection, on purpose. */
    data object KillSwitchBlocking : DashboardNotice

    /**
     * Disconnected, but site locks keep the tunnel up and forwarding nothing.
     *
     * The Kill Switch is off here; the block exists only so a locked site
     * cannot leave directly while there is no tunnel. Saying "Kill Switch" in
     * this case would name a policy the user turned off.
     */
    data object SiteLocksBlocking : DashboardNotice

    /**
     * The lock-aware block was asked for and the kernel refused it.
     *
     * Said out loud rather than as the Kill Switch: the switch is off in
     * this path, and the thing that failed is the promise the lock made.
     */
    data object SiteLocksBlockFailed : DashboardNotice

    /**
     * The block was asked for but the kernel would not start. Said out loud:
     * the alternative is a screen that claims to be blocking while traffic
     * goes out directly.
     */
    data object KillSwitchFailed : DashboardNotice

    /** The tunnel died and auto-reconnect is off. */
    data object TunnelDropped : DashboardNotice

    /** The tunnel died and is being brought back. */
    data object TunnelReconnecting : DashboardNotice

    /** The reconnect died too; we stop rather than loop. */
    data object TunnelKeepsDropping : DashboardNotice

    /** Nothing is selected to connect to. */
    data object NoTarget : DashboardNotice

    /** The selected target cannot be turned into a config. */
    data object ConfigUnbuildable : DashboardNotice

    /** v6-only WireGuard node with no DNS64 servers: the fix is to add its DNS line. */
    data object WireGuardDnsMissing : DashboardNotice

    /** The kernel refused to start. [reason] is already redacted. */
    data class KernelRefused(val reason: String?) : DashboardNotice

    /** Auto-select picked a node; [reason] is what the picker decided on. */

    /** The tunnel died and a different node is being tried instead. */
    data object SwitchingNode : DashboardNotice

    /**
     * The tunnel is up and nothing has gone through it.
     *
     * A warning rather than a failure: the tunnel exists, and something may yet
     * arrive. What it must not do is stay silent — a connected-looking app with
     * no internet is the state users cannot diagnose on their own.
     */
    data object TunnelSilent : DashboardNotice
}

@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val kernel: KernelBridge,
    private val profiles: ProfileRepository,
    private val preferences: PreferencesRepository,
    private val groups: GroupRepository,
    private val connection: ConnectionController,
    private val nodeHealth: NodeHealthRepository,
    private val exitProbe: com.justnpcx.starveil.core.data.network.ExitProbe,
    private val recovery: DropRecovery,
    private val sceneApply: SceneApplyState,
    private val clockProbe: com.justnpcx.starveil.core.data.diagnostics.probes.ClockProbe,
    private val portalProbe: com.justnpcx.starveil.core.data.diagnostics.probes.PortalProbe,
    private val countryLookup: com.justnpcx.starveil.core.data.geo.CountryLookup,
    private val subscriptionRefresher: SubscriptionRefresher,
) : ViewModel() {

    // Structured concurrency: one SupervisorJob per ViewModel, cancelled in
    // onCleared(). No GlobalScope anywhere in this project.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    /**
     * E-G4: set when the user stopped the tunnel while this connection cycle
     * was in flight. Failure outcomes from that cycle must not increment the
     * TalkBack announcement counter; the next connect clears it. A failed
     * blocking start is the exception: it is always counted and announced,
     * because it is a leak regardless of who cancelled what.
     */
    private var cancelledByUser = false

    /** Highest disconnect event sequence already applied; see [onDisconnectEvent]. */
    private var lastDisconnectSeq = 0L

    private var statsJob: Job? = null

    /**
     * The last target the collector acted on.
     *
     * A field rather than a local so [switchToNextBest] can pre-empt it: a
     * switch this view model made on purpose must not come back around as a
     * "the user changed the target" event and restart the tunnel a second time.
     */
    private var lastTargetKey: String? = null

    private val _uiState = MutableStateFlow(DashboardUiState())
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    /**
     * The first-frame sources that have not emitted yet.
     *
     * Each of the home page's collectors removes its own key once it has
     * produced a value; only when the set is empty does [DashboardUiState.initialLoading]
     * clear. That keeps a cold start from drawing "no nodes / local config"
     * over a database that has simply not answered yet.
     */
    private val pendingInitialSources = mutableSetOf(
        "preset",
        "mode",
        "target",
        "subscription",
        "usage",
        "recent",
        "picker",
    )

    private fun markInitialSourceLoaded(source: String) {
        if (!pendingInitialSources.remove(source)) return
        if (pendingInitialSources.isEmpty()) {
            _uiState.update { it.copy(initialLoading = false) }
        }
    }

    /**
     * Whether anything has gone through the tunnel since this connect.
     *
     * Armed by [connect], settled by the first proxied connection the kernel
     * reports, and closed by [trafficWatchJob] after the window. Reset on
     * disconnect: a silent tunnel is a fact about *this* connection.
     */
    private val trafficWatch = TrafficWatch()
    private var trafficWatchJob: Job? = null
    private var exitProbeJob: Job? = null
    private var environmentJob: Job? = null

    /** The last node an automatic probe was started for. */
    private var autoTestedNodeId: Long? = null

    /**
     * The current subscription's id and URL. Kept out of UI state so the URL
     * (a credential) is never part of anything a screen or test snapshot holds.
     */
    private var subscriptionRefreshTarget: Pair<Long, String>? = null

    @Volatile
    private var screenVisible = true

    /**
     * Pauses telemetry loops (stats polling and exit IP probing) when the screen
     * is not visible or app is in background, preventing cellular radio wakeups.
     */
    fun onScreenVisible() {
        if (screenVisible) return
        screenVisible = true
        if (_uiState.value.connectionState == ConnectionState.CONNECTED) {
            startStatsLoop()
            startExitProbeLoop()
        }
        startEnvironmentLoop()
    }

    fun onScreenHidden() {
        if (!screenVisible) return
        screenVisible = false
        statsJob?.cancel()
        statsJob = null
        exitProbeJob?.cancel()
        exitProbeJob = null
        environmentJob?.cancel()
        environmentJob = null
    }

    /**
     * Portal and clock, while there is no tunnel to hide behind.
     *
     * Both probes are only meaningful on the physical network: with the
     * tunnel up a portal is invisible and the clock comparison runs through
     * the node. They therefore run when disconnected, at a cadence chosen for
     * "notice it eventually" rather than "watch it live" — the ring is not a
     * dashboard for a captive portal, it just must not call the state OFF when
     * a sign-in page is the reason nothing loads.
     */
    private fun startEnvironmentLoop() {
        if (environmentJob?.isActive == true) return
        environmentJob = scope.launch {
            while (isActive && screenVisible) {
                val state = _uiState.value.connectionState
                if (state != ConnectionState.CONNECTED && state != ConnectionState.WARNING) {
                    val portal = portalProbe.probe()
                    val clock = clockProbe.probe()
                    _uiState.update {
                        it.copy(
                            portalSuspected = portal.verdict ==
                                com.justnpcx.starveil.core.data.diagnostics.probes.PortalVerdict.PORTAL,
                            clockSkewed = clock.verdict ==
                                com.justnpcx.starveil.core.data.diagnostics.probes.ClockVerdict.SKEWED,
                        )
                    }
                }
                delay(ENVIRONMENT_INTERVAL_MS)
            }
        }
    }

    private fun startExitProbeLoop() {
        exitProbeJob?.cancel()
        exitProbeJob = scope.launch {
            while (isActive && screenVisible) {
                if (_uiState.value.connectionState == ConnectionState.CONNECTED) {
                    val info = exitProbe.probe()
                    if (info != null) {
                        val smoothed = smoothRtt(
                            previous = _uiState.value.exitSmoothedRttMs,
                            sample = info.rttMs,
                        )
                        val country = countryLookup.countryCode(info.address)
                        _uiState.update { state ->
                            state.copy(
                                exit = info,
                                exitCountry = country,
                                exitSmoothedRttMs = smoothed,
                                exitProbeFailed = false,
                            )
                        }
                        recordExitReached(info)
                        // The same measurement is what the next launch shows
                        // while disconnected; storing it here keeps the card
                        // permanent without a second probe path.
                        preferences.recordLastExit(
                            address = info.address,
                            rttMs = smoothed,
                            // The card's three rows are one session's facts;
                            // the clock is stored with the value, not read
                            // from whatever session happens to be latest.
                            sessionStartedAt = _uiState.value.sessionStartedAt
                                ?: System.currentTimeMillis(),
                        )
                    } else {
                        // The chain ran and nothing answered. The old value is
                        // not a reading of this tunnel any more, so it goes —
                        // and the card says the measurement failed rather than
                        // showing the previous node's exit.
                        _uiState.update {
                            it.copy(
                                exit = null,
                                exitCountry = null,
                                exitSmoothedRttMs = null,
                                exitProbeFailed = true,
                            )
                        }
                    }
                } else if (_uiState.value.exit != null || _uiState.value.exitProbeFailed) {
                    // A tunnel that went down has no exit to describe, and no
                    // history worth carrying into the next one.
                    _uiState.update {
                        it.copy(
                            exit = null,
                            exitCountry = null,
                            exitSmoothedRttMs = null,
                            exitProbeFailed = false,
                        )
                    }
                }
                delay(
                    if (_uiState.value.connectionState == ConnectionState.CONNECTED) {
                        EXIT_REFRESH_MS
                    } else {
                        EXIT_IDLE_TICK_MS
                    },
                )
            }
        }
    }

    /**
     * Runs the chain now instead of waiting out the 30-second loop.
     *
     * Restarting the loop is the retry: its first iteration probes, and
     * cancelling the job also drops the delay that would otherwise hold the
     * next attempt back. Ignored when there is no tunnel — nothing outside can
     * describe an exit that does not exist.
     */
    fun retryExitProbe() {
        if (_uiState.value.connectionState != ConnectionState.CONNECTED) return
        startExitProbeLoop()
    }

    /**
     * A successful exit request is end-to-end evidence, including every detour.
     * Feed it back at full weight so a stale TCP-probe verdict cannot keep a
     * working node marked DOWN. GLOBAL_DIRECT proves nothing about the node.
     */
    /**
     * Remember the node this connection actually uses.
     *
     * A group target has no single node id, so it records nothing — the
     * kernel's urltest picks inside the group, and the app does not pretend to
     * know which member won.
     */
    private suspend fun recordSelectedNodeUse(atEpochMs: Long) {
        val id = preferences.selectedProfileId.first()
        if (id == 0L) return
        profiles.getById(id)?.let { preferences.recordNodeUse(it.nodeKey, atEpochMs) }
    }

    internal suspend fun recordExitReached(info: com.justnpcx.starveil.core.data.network.ExitInfo) {
        if (preferences.routePreset.first() == RoutePreset.GLOBAL_DIRECT) return
        val id = preferences.selectedProfileId.first()
        if (id == 0L) return
        nodeHealth.record(id, info.rttMs, info.atEpochMs, WEIGHT_FULL)
    }

    /**
     * Today's usage from the stored daily counters, or null when the history
     * cannot say: the provider's counter only grows, so one day is the
     * difference between two snapshots and a single reading has no baseline.
     */
    private suspend fun todayUsedBytes(groupId: Long): Long? {
        val history = preferences.usageHistory(groupId)
        val today = java.time.LocalDate.now().toEpochDay()
        val todayReading = history.lastOrNull { it.epochDay == today } ?: return null
        val previous = history.lastOrNull { it.epochDay < today } ?: return null
        return (todayReading.usedBytes - previous.usedBytes).coerceAtLeast(0L)
    }

    /**
     * The forecast for one subscription, or null when there is nothing to
     * forecast. Same calculator the profiles page uses, so the two surfaces
     * cannot disagree about the same quota.
     */
    private suspend fun forecastFor(groupId: Long): com.justnpcx.starveil.core.model.TrafficForecast? {
        val info = preferences.subscriptionUsage.first()[groupId] ?: return null
        val total = info.totalBytes ?: return null
        val history = preferences.usageHistory(groupId).map {
            com.justnpcx.starveil.core.model.UsageReading(it.epochDay, it.usedBytes)
        }
        val expireDay = info.expireEpochSeconds?.let { seconds ->
            java.time.Instant.ofEpochSecond(seconds)
                .atZone(java.time.ZoneId.systemDefault())
                .toLocalDate()
                .toEpochDay()
        }
        return com.justnpcx.starveil.core.model.TrafficForecastCalculator.forecast(
            readings = history,
            totalBytes = total,
            expireEpochDay = expireDay,
            todayEpochDay = java.time.LocalDate.now().toEpochDay(),
        )
    }

    init {
        // The exit is a fact about the outside world, asked on a slow loop while
        // connected and foregrounded — paused during backgrounding.
        startExitProbeLoop()
        // Portal and clock only while the physical network is what the user
        // sees; see [startEnvironmentLoop].
        startEnvironmentLoop()

        // Every disconnect path — this screen, the tile, the widget, the
        // notification action and automations — publishes its outcome here.
        // A failed blocking start increments the announcement counter and
        // sets its notice in one update, whether or not this screen initiated
        // the disconnect and regardless of a user cancel.
        scope.launch {
            connection.disconnectEvents.collect { event ->
                onDisconnectEvent(event)
            }
        }

        // The routing preset is one of the face's inputs: under "everything
        // direct" a running tunnel is not the point, and the ring says so.
        scope.launch {
            preferences.routePreset.collect { preset ->
                _uiState.update {
                    it.copy(presetDirect = preset == RoutePreset.GLOBAL_DIRECT)
                }
                markInitialSourceLoaded("preset")
            }
        }

        // The subscription's own expiry and quota, for the selected target.
        // The header only arrives with a refresh; this reads the stored copy
        // and re-derives both flags whenever it or the selection changes.
        scope.launch {
            var lastUsageGroupId: Long? = null
            combine(
                preferences.connectionTarget,
                preferences.subscriptionUsage,
                profiles.observeAll(),
            ) { target, usage, nodes ->
                val groupId = when (target) {
                    is ConnectionTarget.Group -> target.id
                    is ConnectionTarget.Node ->
                        nodes.firstOrNull { it.id == target.id }?.groupId ?: 0L
                    ConnectionTarget.None -> 0L
                }
                groupId to usage[groupId]
            }.distinctUntilChanged().collect { (groupId, info) ->
                val previous = _uiState.value
                val groupChanged = lastUsageGroupId != null && lastUsageGroupId != groupId
                lastUsageGroupId = groupId
                // The forecast reads the stored daily readings, which is disk
                // work; it is computed only when the quota or the target
                // changes, not on every frame.
                val forecast = info
                    ?.takeIf { val total = it.totalBytes; total != null && total > 0L }
                    ?.let { forecastFor(groupId) }
                // No quota to show a remainder against: what today used is
                // the honest number instead.
                val freshToday = if (info?.totalBytes == null) todayUsedBytes(groupId) else null
                // A node switch must not wipe the last known usage: the new
                // target may carry no quota header at all. Keep the last main
                // value and only mark the subline as updating.
                val shownInfo = info ?: previous.subscriptionUsage
                val shownForecast = if (info != null) forecast else previous.forecast
                val todayUsed = freshToday
                    ?: if (shownInfo?.totalBytes == null) previous.todayUsedBytes else null
                val updating = info == null && previous.subscriptionUsage != null &&
                    (groupChanged || previous.usageUpdating)
                val nowSeconds = System.currentTimeMillis() / 1_000L
                val expired = shownInfo?.expireEpochSeconds?.let { it <= nowSeconds } == true
                val exhausted = shownInfo?.let {
                    val total = it.totalBytes
                    val used = it.usedBytes
                    total != null && total > 0L && used != null && used >= total
                } == true
                _uiState.update {
                    it.copy(
                        subscriptionUsage = shownInfo,
                        forecast = shownForecast,
                        subscriptionExpired = expired,
                        quotaExhausted = exhausted,
                        todayUsedBytes = todayUsed,
                        usageUpdating = updating,
                    )
                }
                markInitialSourceLoaded("usage")
            }
        }

        // The mode is persisted; a restart keeps the segmented control's
        // promise instead of quietly reverting to auto.
        scope.launch {
            preferences.nodeSelectionMode.collect { mode ->
                _uiState.update { it.copy(selectionMode = mode) }
                markInitialSourceLoaded("mode")
            }
        }

        // The kernel pushes its lifecycle, so an unexpected death arrives here
        // without polling. Only recoverable errors are retryable (Crashed /
        // StartFailed / Unknown); Stopped is the user stopping, which must
        // never be "recovered".
        scope.launch {
            kernel.state.collect { state ->
                when (state) {
                    is KernelState.Error ->
                        if (state.error.recoverable) onKernelDropped()
                    // Started or stopped without this view model asking: the
                    // quick-settings tile, or the notification's Disconnect.
                    // Reconcile rather than assume — see the two handlers.
                    KernelState.Running -> onRunningElsewhere()
                    KernelState.Stopped -> onStoppedElsewhere()
                    else -> Unit
                }
            }
        }
        // Keep the label in sync with the choice made on the Nodes tab — and
        // apply it. The kernel runs the config that was built at connect time
        // (RealKernelBridge.start is a no-op while running), so without this
        // the dashboard would name a node the kernel is not using, and every
        // connection would silently fail against the old one.
        scope.launch {
            // The node and the group are one choice, not two: the repository
            // keeps at most one set. combine can still emit twice for a single
            // user action, because both keys change in the same edit, so the
            // target is compared by identity and duplicates are dropped.
            // Combined with the node list so a cold start whose stored target
            // is read before the profiles finish loading still gets its label
            // once they arrive; the preference alone does not re-emit then.
            combine(preferences.connectionTarget, profiles.observeAll()) { target, _ -> target }
                .collect { target ->
                val label = targetLabel(target)
                _uiState.update { state ->
                    // A target that is still stored must never be drawn as
                    // "no node": a deleted node clears the preference first
                    // (see ProfilesViewModel), so a null label against a
                    // non-None target can only be a transient lookup miss —
                    // and overwriting a good name with null is how the home
                    // page came to say "No node selected" while the tunnel
                    // was still up on that very node.
                    val keep = when {
                        label != null -> label
                        target == ConnectionTarget.None -> null
                        else -> state.selectedNodeName
                    }
                    state.copy(
                        selectedNodeName = keep,
                        selectedNodeId = (target as? ConnectionTarget.Node)?.id,
                    )
                }
                markInitialSourceLoaded("target")

                val key = target.key()
                if (key == lastTargetKey) return@collect
                // The first value is the flow replaying what is already stored;
                // that is not a switch and must not restart anything.
                val isReplay = lastTargetKey == null
                lastTargetKey = key
                if (isReplay) return@collect

                if (target is ConnectionTarget.None) {
                    // The target was deleted, emptied, or turned back into a
                    // plain folder. There is nothing to switch to, so stop
                    // rather than build a config from something that is gone.
                    if (_uiState.value.connectionState == ConnectionState.CONNECTED) disconnect()
                    return@collect
                }
                if (!_uiState.value.isBusy && _uiState.value.connectionState == ConnectionState.CONNECTED) {
                    // Optional: end what is still open before the exit changes.
                    // A restart keeps the old outbound alive for connections
                    // already established, which is usually what a user wants
                    // and occasionally exactly what they do not — a download
                    // stuck on the node they just left. Off unless asked.
                    if (preferences.interruptOnNodeSwitch.first()) {
                        kernel.closeConnections()
                    }
                    // A switch while the tunnel is up is a use of the new
                    // node, even though it goes through restart() rather than
                    // connect(). Recording it here keeps the recent shelf's
                    // order honest for hand-picked switches.
                    if (target is ConnectionTarget.Node) {
                        profiles.getById(target.id)?.let {
                            preferences.recordNodeUse(it.nodeKey, System.currentTimeMillis())
                        }
                    }
                    applyConfigChange()
                }
            }
        }
        // The routing policy is part of the config for the same reason the node
        // is: the kernel runs what it built at connect time. Without this, the
        // rules page would say "in force" about a policy the tunnel has not
        // been told, which is exactly what happened on device.
        scope.launch {
            var lastPolicy: Policy? = null
            combine(
                preferences.routePreset,
                preferences.blockAds,
                preferences.subscribedRulePacks,
                preferences.localApiEnabled,
            ) { preset, ads, packs, api -> Policy(preset, ads, packs, api) }
                .collect { policy ->
                    val previous = lastPolicy
                    lastPolicy = policy
                    // The first emission is the stored value, not a change.
                    if (previous == null || previous == policy) return@collect
                    if (_uiState.value.isBusy) return@collect
                    // A scene that just rebuilt the tunnel already wrote this
                    // preset; rebuilding again would tear it down twice for one
                    // network switch.
                    if (System.currentTimeMillis() - sceneApply.lastAppliedAtMs < SCENE_DEDUPE_MS) {
                        return@collect
                    }
                    if (_uiState.value.connectionState == ConnectionState.CONNECTED) {
                        applyConfigChange()
                    }
                }
        }
        // The selected node's health (§7.2). Combined with the target rather
        // than re-subscribed per switch: one query returns every node's
        // samples, so picking a different one out of it costs nothing.
        scope.launch {
            combine(
                preferences.connectionTarget,
                nodeHealth.observeAll(),
                profiles.observeAll(),
            ) { target, byNode, nodes ->
                // A group target has no curve of its own — the chart is about a
                // node. A node with no samples is present-but-collecting, which
                // the chart says in words rather than leaving blank.
                val id = (target as? ConnectionTarget.Node)?.id ?: return@combine null
                // A *stale* id is a different thing: a subscription refresh
                // replaces a group's nodes with new ids. The replacement layer
                // now remaps the selected target (and its samples) by identity,
                // so this can only happen after a deletion or edit; keep the
                // guard as a backstop so a gone node never borrows its old
                // samples. Seen on device before the remap existed.
                if (nodes.none { it.id == id }) return@combine null
                nodeHealthOf(byNode[id].orEmpty())
            }.collect { health ->
                _uiState.update { it.copy(health = health) }
            }
        }
        // The one signal the kernel's state cannot give: a packet actually
        // left through the node. Armed by connect(), settled here.
        scope.launch {
            kernel.connections.collect { connection ->
                if (!connection.isProxied()) return@collect
                if (trafficWatch.onProxied(System.currentTimeMillis()) ==
                    TrafficWatch.Verdict.Carrying
                ) {
                    trafficWatchJob?.cancel()
                    _uiState.update { it.copy(tunnelSilent = false) }
                }
            }
        }
        // A leak the self-check found is what turns a healthy-looking tunnel
        // into a warning. Observed rather than polled, like everything else.
        scope.launch {
            preferences.lastLeakCheck.collect { record ->
                _uiState.update { it.copy(leakDetected = record.leaking) }
            }
        }
        // Whether the ring still needs explaining.
        scope.launch {
            preferences.hasConnectedOnce.collect { ever ->
                _uiState.update { it.copy(everConnected = ever) }
            }
        }
        // The exit card is permanent: the last session's measurement is read
        // before this one has an answer, and the session clock survives a
        // restart.
        scope.launch {
            combine(preferences.lastExit, preferences.lastSessionStartedAt) { exit, at ->
                exit to at
            }.collect { (exit, at) ->
                _uiState.update {
                    it.copy(lastExit = exit, sessionStartedAt = at.takeIf { it > 0 })
                }
            }
        }

        // The recent rows are a join of three sources: the stored uses, the
        // nodes that still exist, and their health. A use whose node is gone
        // simply never reaches the join, which is the silent prune the task
        // asks for. The current node is excluded here, not in the row.
        scope.launch {
            combine(
                preferences.recentNodeUses,
                profiles.observeAll(),
                nodeHealth.observeAll(),
                preferences.connectionTarget,
                groups.observeAll(),
            ) { uses, nodes, byNode, target, allGroups ->
                val currentId = (target as? ConnectionTarget.Node)?.id
                val byKey = nodes.associateBy { it.nodeKey }
                val groupNames = allGroups
                    .filter { it.region == null }
                    .associate { it.id to it.name }
                val seen = mutableSetOf<String>()
                uses.asSequence()
                    .sortedByDescending { it.atEpochMs }
                    .mapNotNull { use -> byKey[use.nodeKey]?.let { node -> node to use.atEpochMs } }
                    .filter { (node, _) -> node.id != currentId }
                    .filter { (node, _) -> seen.add(node.nodeKey) }
                    .take(RECENT_NODE_LIMIT)
                    .map { (node, at) ->
                        RecentNodeUi(
                            profile = node,
                            health = nodeHealthOf(byNode[node.id].orEmpty()),
                            atEpochMs = at,
                            subscriptionName = groupNames[node.groupId],
                        )
                    }
                    .toList()
            }.collect { recent ->
                _uiState.update { it.copy(recentNodes = recent) }
                markInitialSourceLoaded("recent")
            }
        }

        // The subscription card's metadata: the current target's group, its
        // per-group refresh stamp, and the selected node's protocol for the
        // node card icon. A manual node (groupId 0 / no group) has no
        // subscription, which is a real state the card draws as such.
        scope.launch {
            combine(
                preferences.connectionTarget,
                profiles.observeAll(),
                groups.observeAll(),
                preferences.subscriptionRefreshedAt,
            ) { target, nodes, allGroups, refreshed ->
                val node = (target as? ConnectionTarget.Node)
                    ?.let { t -> nodes.firstOrNull { it.id == t.id } }
                val groupId = when (target) {
                    is ConnectionTarget.Group -> target.id
                    is ConnectionTarget.Node -> node?.groupId ?: 0L
                    ConnectionTarget.None -> 0L
                }
                // Only a group with a subscription URL is a subscription; a
                // folder or a manual node draws the "manual node" state.
                val group = allGroups.firstOrNull {
                    it.id == groupId && it.region == null && !it.subscriptionUrl.isNullOrBlank()
                }
                val subscriptionGroups = allGroups.filter {
                    it.region == null && !it.subscriptionUrl.isNullOrBlank()
                }
                SubscriptionMeta(
                    protocol = node?.type,
                    groupId = group?.id,
                    name = group?.name,
                    nameIsHost = group?.let {
                        subscriptionNameIsHost(it.name, it.subscriptionUrl)
                    } ?: false,
                    count = subscriptionGroups.size,
                    url = group?.subscriptionUrl?.takeIf { it.isNotBlank() },
                    refreshedAt = group?.let { refreshed[it.id] },
                )
            }.collect { meta ->
                subscriptionRefreshTarget = meta.url?.let { url ->
                    meta.groupId?.let { id -> id to url }
                }
                _uiState.update {
                    it.copy(
                        selectedProtocol = meta.protocol,
                        subscriptionGroupId = meta.groupId,
                        subscriptionName = meta.name,
                        subscriptionCount = meta.count,
                        subscriptionNameIsHost = meta.nameIsHost,
                        subscriptionRefreshable = meta.url != null,
                        subscriptionRefreshedAt = meta.refreshedAt,
                    )
                }
                markInitialSourceLoaded("subscription")
            }
        }

        // The picker's list. Same three sources as the recent shelf, without
        // the "used recently" filter: this one has to hold everything, because
        // it is the only way to switch without leaving the page.
        scope.launch {
            combine(
                profiles.observeAll(),
                groups.observeAll(),
                nodeHealth.observeAll(),
            ) { nodes, allGroups, byNode ->
                nodes.map { node ->
                    PickerNodeUi(node, nodeHealthOf(byNode[node.id].orEmpty()))
                } to allGroups.filter { it.region == null }
            }.collect { (nodes, folders) ->
                _uiState.update { it.copy(pickerNodes = nodes, pickerGroups = folders) }
                markInitialSourceLoaded("picker")
            }
        }
    }

    private data class SubscriptionMeta(
        val protocol: com.justnpcx.starveil.core.model.ProfileType?,
        val groupId: Long?,
        val name: String?,
        val nameIsHost: Boolean,
        val count: Int,
        val url: String?,
        val refreshedAt: Long?,
    )

    /**
     * Refresh the current subscription from the home card.
     *
     * The success stamp and quota are written by the updater's own sinks, so
     * this only tracks the in-flight flag; the card never grows while it runs.
     */
    fun refreshSubscription() {
        val (groupId, url) = subscriptionRefreshTarget ?: return
        if (_uiState.value.subscriptionRefreshing) return
        _uiState.update { it.copy(subscriptionRefreshing = true) }
        scope.launch {
            try {
                subscriptionRefresher.refresh(groupId, url)
            } catch (_: Exception) {
                // The updater records failures for the subscription health
                // view; the home card only clears its spinner.
            } finally {
                _uiState.update { it.copy(subscriptionRefreshing = false) }
            }
        }
    }

    /**
     * Everything a rebuild depends on, compared as one value so one user action
     * (which may write two keys) rebuilds once.
     */
    private data class Policy(
        val preset: RoutePreset,
        val blockAds: Boolean,
        val packs: Set<String>,
        val localApi: Boolean,
    )

    /**
     * Rebuild the running tunnel against the stored config.
     *
     * The rebuild itself lives in [ConnectionController.restart]; what stays
     * here is the one thing the controller cannot know — that this is the
     * user's policy change rather than a retry, so the one automatic
     * reconnect is re-armed. `a rebuild re-arms the one-shot auto-reconnect`
     * is the test that keeps that true.
     */
    private fun applyConfigChange() {
        // A new node has a different exit. Until the first probe of the new
        // tunnel answers, the old address is not a fact about anything on
        // screen, so it is dropped rather than left to look current.
        _uiState.update {
            it.copy(
                exit = null,
                exitCountry = null,
                exitSmoothedRttMs = null,
                exitProbeFailed = false,
            )
        }
        scope.launch {
            recovery.rearm()
            connection.restart()
        }
    }

    /**
     * The kernel died under us. The policy lives in [DropRecovery]; this maps
     * its decision onto the screen and, when it says so, moves the selection
     * before reconnecting.
     */
    private suspend fun onKernelDropped() {
        when (
            val decision = recovery.decide(
                connected = _uiState.value.connectionState == ConnectionState.CONNECTED,
                busy = _uiState.value.isBusy,
            )
        ) {
            DropRecovery.Decision.Ignore -> Unit

            is DropRecovery.Decision.GiveUp -> _uiState.update {
                it.copy(
                    connectionState = ConnectionState.BLOCKED,
                    notice = decision.notice,
                    // E-G4: a real kernel failure path announces once through
                    // the same counter as connect failures.
                    connectFailureCount = failureCount(it),
                )
            }

            is DropRecovery.Decision.Reconnect -> {
                // A manual selection is the user's decision; a drop may
                // reconnect, but it may not overrule that decision.
                val pick = decision.switchedTo
                    ?.takeIf { _uiState.value.selectionMode == NodeSelectionMode.AUTO }
                if (pick != null) {
                    // Claim the change before it is delivered: otherwise the
                    // target collector sees a target it did not act on and
                    // starts a second reconnect.
                    lastTargetKey = ConnectionTarget.Node(pick.profileId).key()
                    preferences.setSelectedProfileId(pick.profileId)
                }
                connect(
                    notice = if (pick != null) {
                        DashboardNotice.SwitchingNode
                    } else {
                        DashboardNotice.TunnelReconnecting
                    },
                )
            }
        }
    }

    /**
     * Pick the best node by the picker's rules and select it.
     *
     * Selecting is the whole action: if the tunnel is up, the target-switch
     * path already reconnects to whatever is selected; if it is down, this
     * arms the next connect. Doing the connect here as well would race that
     * path.
     */
    /**
     * Pick the best node now.
     *
     * Silent when the pick is the node already selected: a button that reports
     * "nothing changed" every time it is pressed is noise, and the card already
     * shows which node is in force. A failure is the one case worth a word,
     * because then nothing happened and the user cannot see why.
     */
    fun autoSelect() {
        if (_uiState.value.isBusy) return
        scope.launch {
            preferences.setNodeSelectionMode(NodeSelectionMode.AUTO)
            val pick = recovery.autoPick() ?: run {
                _uiState.update { it.copy(notice = DashboardNotice.NoTarget) }
                return@launch
            }
            val target = pick.recommendation
            val winner = profiles.getById(target.profileId)
            val current = pick.currentId?.let { profiles.getById(it) }

            // Every press says what it saw, even when it does nothing. The
            // complaint this answers was "it only ever shows a toast and never
            // switches"; the fix is not a better toast, it is the numbers
            // behind the decision being on the record.
            KernelDiagnostics.log(
                "auto-select: probes=TCP ${winner?.server}:${winner?.port}; " +
                    "${pickerPolicySummary()}; " +
                    if (pick.switch) {
                        "switched ${current?.displayName() ?: "none"} → " +
                            "${winner?.displayName()}, delta ${pick.delta} pts " +
                            "(${pick.currentScore} → ${target.score})"
                    } else {
                        "kept ${current?.displayName() ?: winner?.displayName()}: " +
                            "best challenger ${winner?.displayName()} scores " +
                            "${target.score}, delta ${pick.delta} < " +
                            "${STICKINESS_MARGIN}"
                    },
            )

            // A pick inside the margin is not a switch: the card stays put and
            // no notice appears, which is the behaviour the button is supposed
            // to have when nothing has actually changed.
            if (!pick.switch) return@launch

            // The target collector does the rest: it reconnects when the tunnel
            // is up, and only arms the selection when it is not. Doing the
            // connect here as well would race that path.
            preferences.setSelectedProfileId(target.profileId)
            // The result is the card itself — new name, new latency. This flag
            // only turns the badge from "manual" to "auto".
            _uiState.update { it.copy(autoPickedName = winner?.displayName().orEmpty()) }
        }
    }

    /**
     * A node row's tap, from the recent shelf or the picker: the same two
     * writes the Nodes page makes.
     *
     * A hand pick is what "manual" means, and the target collector is what
     * reconnects a running tunnel. This must not grow a second switch path.
     */
    fun selectNode(id: Long) {
        scope.launch {
            preferences.setNodeSelectionMode(NodeSelectionMode.MANUAL)
            preferences.setSelectedProfileId(id)
        }
    }

    /**
     * Mark a node's latency probe as started. Returns false when a probe for
     * that node is already running (or, for an automatic switch probe, when
     * this node was already probed automatically).
     */
    fun beginNodeTest(id: Long, auto: Boolean = false): Boolean {
        if (id <= 0L) return false
        val state = _uiState.value
        if (id in state.testingNodeIds) return false
        if (auto) {
            if (autoTestedNodeId == id) return false
            autoTestedNodeId = id
        }
        _uiState.update { it.copy(testingNodeIds = it.testingNodeIds + id) }
        return true
    }

    fun endNodeTest(id: Long) {
        _uiState.update { it.copy(testingNodeIds = it.testingNodeIds - id) }
    }

    /** Star/unstar a node from the switch sheet's inline star. */
    fun toggleFavorite(id: Long) {
        scope.launch {
            val node = profiles.getById(id) ?: return@launch
            profiles.upsert(node.copy(favorite = !node.favorite))
        }
    }

    /**
     * Switch the auto/manual mode. Choosing auto picks now, so the control does
     * what it says rather than only changing a label.
     */
    fun setSelectionMode(mode: NodeSelectionMode) {
        if (_uiState.value.selectionMode == mode) return
        scope.launch {
            preferences.setNodeSelectionMode(mode)
            if (mode == NodeSelectionMode.AUTO) autoSelect()
        }
    }

    /** Tap on the core: connect or disconnect. */
    fun onCoreClick() {
        if (_uiState.value.isBusy) return
        // Reads the tunnel's own state, not [DashboardUiState.coreState]: a
        // warning means the tunnel *is* up, so a tap must still take it down.
        //
        // The machine never writes WARNING here — it is derived in coreState —
        // but it is grouped with CONNECTED rather than ignored, so the tap
        // cannot start meaning the opposite if that ever changes.
        when (_uiState.value.connectionState) {
            ConnectionState.DISCONNECTED, ConnectionState.BLOCKED ->
                scope.launch { connect(userInitiated = true) }

            ConnectionState.CONNECTED, ConnectionState.WARNING -> scope.launch { disconnect() }
            ConnectionState.CONNECTING -> { /* ignore taps while connecting */ }
        }
    }

    /**
     * The ring's "retry": bring the tunnel back from wherever it is.
     *
     * The heal ladder's first rung is "reset the connections", which here is a
     * clean disconnect followed by a connect: the kernel rebuilds its outbounds
     * and the tunnel comes up fresh. The deeper rungs need kernel hooks the app
     * does not expose yet, so the ladder is data until they exist.
     */
    fun retry() {
        if (_uiState.value.isBusy) return
        scope.launch {
            val current = _uiState.value.connectionState
            if (current == ConnectionState.CONNECTED || current == ConnectionState.WARNING) {
                // The retry's own teardown is not a user disconnect: it is
                // neither counted nor announced through the event channel.
                // The connect below is where this attempt reports failure.
                disconnect(publish = false)
            }
            connect(userInitiated = true)
        }
    }

    /**
     * @param userInitiated true when the user (or a node switch) asked for
     *   this, which re-arms the single automatic reconnect.
     * @param notice what to tell the user while this attempt runs. A plain
     *   connect clears whatever was there; the automatic reconnect passes the
     *   reason it is retrying, because that is the whole message — setting it
     *   beforehand and then calling this would wipe it on the next line.
     */
    private fun failureCount(state: DashboardUiState): Int =
        if (cancelledByUser) state.connectFailureCount else state.connectFailureCount + 1

    private suspend fun connect(
        userInitiated: Boolean = false,
        notice: DashboardNotice? = null,
    ) {
        cancelledByUser = false
        if (userInitiated) recovery.rearm()
        _uiState.update {
            it.copy(
                isBusy = true,
                connectionState = ConnectionState.CONNECTING,
                notice = notice,
                // A new attempt is a new question; the last answer does not
                // carry over.
                tunnelSilent = false,
            )
        }
        trafficWatchJob?.cancel()
        trafficWatch.reset()

        // Auto mode is a policy, not a stored node: tapping Connect before a
        // node has been picked must pick the fastest one and connect, rather
        // than fail with "no node selected". The busy state is already set
        // above, so the connecting ring is visible while the pick is made.
        if (preferences.nodeSelectionMode.first() == NodeSelectionMode.AUTO) {
            val current = preferences.connectionTarget.first()
            if (current !is ConnectionTarget.Group) {
                val pick = recovery.autoPick()
                if (pick == null) {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            connectionState = ConnectionState.DISCONNECTED,
                            notice = DashboardNotice.NoTarget,
                            connectFailureCount = failureCount(it),
                        )
                    }
                    return
                }
                val winnerId = pick.recommendation.profileId
                val shouldApply = current !is ConnectionTarget.Node || pick.switch
                if (shouldApply && current != ConnectionTarget.Node(winnerId)) {
                    preferences.setSelectedProfileId(winnerId)
                    profiles.getById(winnerId)?.let { winner ->
                        _uiState.update { it.copy(autoPickedName = winner.displayName()) }
                    }
                }
            }
        }

        // The whole decision — kill switch, target, rules, preset files,
        // per-app exceptions — belongs to ConnectionController, because the
        // quick-settings tile needs exactly the same answer. This maps the
        // outcome onto what the screen says.
        when (val outcome = connection.connect()) {
            is ConnectionOutcome.Connected -> {
                val startedAt = System.currentTimeMillis()
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        connectionState = ConnectionState.CONNECTED,
                        selectedNodeName = outcome.label,
                        // A retry that succeeded must not leave "reconnecting…"
                        // on screen. This is only reachable now that [connect]
                        // lets a caller's notice survive: it used to be cleared
                        // on the next line, which also hid this.
                        notice = null,
                        sessionStartedAt = startedAt,
                    )
                }
                // The ring's first-connect hint is answered for good now.
                preferences.markConnectedOnce()
                preferences.recordSessionStart(startedAt)
                recordSelectedNodeUse(startedAt)
                startStatsLoop()
                // The tunnel exists; whether it carries anything is a separate
                // question, and the one the user finds out about the hard way.
                startTrafficWatch()
                // Ask the exit now rather than on the old loop's next tick: the
                // first round is what decides between a number and "not
                // measured", and waiting out a delay from the previous
                // connection makes the card look broken for half a minute.
                startExitProbeLoop()
            }

            is ConnectionOutcome.Blocked -> {
                // `started` is the difference between a tunnel that drops
                // packets and no tunnel at all. BLOCKED is a claim about the
                // traffic, so only make it when the kernel that enforces it is
                // running — the same rule disconnect() follows since 9930507.
                val blocked = outcome.started
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        connectionState = if (blocked) {
                            ConnectionState.BLOCKED
                        } else {
                            ConnectionState.DISCONNECTED
                        },
                        stats = TrafficStats(),
                        history = emptyList(),
                        notice = if (blocked) {
                            DashboardNotice.KillSwitchBlocking
                        } else {
                            DashboardNotice.KillSwitchFailed
                        },
                        // A blocking start that failed is always a leak and
                        // always announced, even if the user cancelled this
                        // connect cycle.
                        connectFailureCount = if (blocked) {
                            it.connectFailureCount
                        } else {
                            it.connectFailureCount + 1
                        },
                    )
                }
            }

            ConnectionOutcome.NoTarget -> _uiState.update {
                it.copy(
                    isBusy = false,
                    connectionState = ConnectionState.DISCONNECTED,
                    notice = DashboardNotice.NoTarget,
                    connectFailureCount = failureCount(it),
                )
            }

            // No tunnel was started, so traffic still leaves directly. Saying
            // BLOCKED here would be the same false claim the Kill Switch fix
            // removed; the notice is what carries the failure.
            ConnectionOutcome.ConfigUnbuildable -> _uiState.update {
                it.copy(
                    isBusy = false,
                    connectionState = ConnectionState.DISCONNECTED,
                    notice = DashboardNotice.ConfigUnbuildable,
                    connectFailureCount = failureCount(it),
                )
            }

            ConnectionOutcome.WireGuardDnsMissing -> _uiState.update {
                it.copy(
                    isBusy = false,
                    connectionState = ConnectionState.DISCONNECTED,
                    notice = DashboardNotice.WireGuardDnsMissing,
                    connectFailureCount = failureCount(it),
                )
            }

            is ConnectionOutcome.Refused -> _uiState.update {
                it.copy(
                    isBusy = false,
                    connectionState = ConnectionState.DISCONNECTED,
                    notice = DashboardNotice.KernelRefused(outcome.reason),
                    connectFailureCount = failureCount(it),
                )
            }

            // Only disconnect() produces this; listed so the mapping stays
            // exhaustive when a variant is added.
            ConnectionOutcome.Disconnected -> Unit
        }
    }

    /**
     * @param publish false for the retry ladder's internal teardown, which is
     *   followed immediately by a connect that reports its own outcome.
     */
    private suspend fun disconnect(publish: Boolean = true) {
        if (_uiState.value.connectionState == ConnectionState.CONNECTING) {
            cancelledByUser = true
        }
        _uiState.update { it.copy(isBusy = true) }
        statsJob?.cancel()
        trafficWatchJob?.cancel()
        trafficWatch.reset()

        // Same controller the tile uses. The Kill Switch decides whether the
        // tunnel stays up, so the two entry points cannot disagree about it.
        // The failure counter is not touched here: the controller publishes
        // this outcome and [onDisconnectEvent] increments it once.
        val outcome = connection.disconnect(publish)
        // `Blocked` means the policy asked for a block; `started` says whether
        // the blocking config actually came up. A failed start leaves no
        // tunnel at all, so reporting BLOCKED would be a lie — and a leak the
        // user would not look for.
        val blocked = outcome is ConnectionOutcome.Blocked && outcome.started
        val blockFailed = outcome is ConnectionOutcome.Blocked && !outcome.started
        val lockBlock = outcome is ConnectionOutcome.Blocked &&
            outcome.cause == BlockCause.SITE_LOCKS
        _uiState.update {
            it.copy(
                isBusy = false,
                connectionState = if (blocked) {
                    ConnectionState.BLOCKED
                } else {
                    ConnectionState.DISCONNECTED
                },
                stats = TrafficStats(),
                history = emptyList(),
                // A tunnel that is down has no live exit. The last snapshot
                // stays in lastExit for the card's grey state.
                exit = null,
                exitSmoothedRttMs = null,
                exitProbeFailed = false,
                notice = when {
                    blocked && lockBlock -> DashboardNotice.SiteLocksBlocking
                    blocked -> DashboardNotice.KillSwitchBlocking
                    blockFailed && lockBlock -> DashboardNotice.SiteLocksBlockFailed
                    blockFailed -> DashboardNotice.KillSwitchFailed
                    else -> null
                },
            )
        }
    }

    /**
     * Apply one disconnect event from [ConnectionController].
     *
     * Only a failed blocking start counts: it means the policy asked for a
     * block and no tunnel came up, so traffic leaves directly. A successful
     * block is already reflected by the state and does not increment.
     * [DisconnectEvent.seq] deduplicates re-delivery; the counter and notice
     * move in the same state update so the screen's announcement sees both.
     */
    internal fun onDisconnectEvent(event: DisconnectEvent) {
        if (event.seq <= lastDisconnectSeq) return
        lastDisconnectSeq = event.seq
        val outcome = event.outcome
        if (outcome !is ConnectionOutcome.Blocked || outcome.started) return
        val lockBlock = outcome.cause == BlockCause.SITE_LOCKS
        _uiState.update {
            it.copy(
                connectionState = ConnectionState.DISCONNECTED,
                connectFailureCount = it.connectFailureCount + 1,
                notice = if (lockBlock) {
                    DashboardNotice.SiteLocksBlockFailed
                } else {
                    DashboardNotice.KillSwitchFailed
                },
            )
        }
    }

    /**
     * Start the countdown that decides whether this tunnel carries anything.
     *
     * Polled rather than scheduled: the deadline is ten seconds away, the app
     * is in the foreground with a screen on, and a job that cancels itself is
     * simpler to reason about than a timer that has to be cancelled from three
     * other places.
     */
    private fun startTrafficWatch() {
        trafficWatchJob?.cancel()
        // Under Global direct nothing is *supposed* to go through the node, so
        // silence is the preset working rather than a node failing — the
        // "connected, but nothing has gone through" warning must not fire.
        if (_uiState.value.presetDirect) return
        trafficWatch.arm(System.currentTimeMillis())
        trafficWatchJob = scope.launch {
            while (isActive && trafficWatch.isArmed) {
                delay(TRAFFIC_WATCH_TICK_MS)
                if (trafficWatch.check(System.currentTimeMillis()) == TrafficWatch.Verdict.Silent) {
                    _uiState.update {
                        it.copy(tunnelSilent = true, notice = DashboardNotice.TunnelSilent)
                    }
                    // Logged as well as shown: the Logs screen is what a bug
                    // report gets, and "connected, nothing through" is the
                    // line that explains a report saying "it says connected
                    // but nothing loads".
                    KernelDiagnostics.log(
                        "tunnel up but nothing proxied within ${TrafficWatch.WINDOW_MS} ms",
                    )
                    return@launch
                }
            }
        }
    }

    private fun startStatsLoop() {
        statsJob?.cancel()
        if (!screenVisible) return
        statsJob = scope.launch {
            while (isActive && screenVisible) {
                delay(1000)
                val stats = kernel.queryStats()
                _uiState.update { state ->
                    state.copy(
                        stats = stats,
                        history = (state.history + TrafficSample(stats.downlinkRate, stats.uplinkRate))
                            .takeLast(DashboardUiState.HISTORY_SIZE),
                    )
                }
            }
        }
    }

    override fun onCleared() {
        statsJob?.cancel()
        exitProbeJob?.cancel()
        trafficWatchJob?.cancel()
        scope.cancel()
        super.onCleared()
    }

    /**
     * The kernel came up without this view model asking — the tile, most
     * likely. Without this the screen would sit on DISCONNECTED over a working
     * tunnel, and the next tap would try to connect again.
     *
     * A running kernel is not always a connected one: under "always block" the
     * tunnel is up with nothing forwarding it, so the state is BLOCKED. The
     * policy is the only thing that can tell the two apart from here.
     *
     * Ignored while this view model is mid-connect — it is about to set the
     * same state from the outcome it already has.
     */
    private suspend fun onRunningElsewhere() {
        if (_uiState.value.isBusy) return
        if (_uiState.value.connectionState == ConnectionState.CONNECTED) return
        // The bridge's own flag, not the policy: a kernel that is running and
        // forwarding is a connection, and only a blackhole sets `blocking`.
        // Reading the policy here would call a working tunnel "blocked" the
        // moment the switch says always-block.
        val blocked = kernel.blocking.value
        _uiState.update {
            it.copy(
                isBusy = false,
                connectionState = if (blocked) {
                    ConnectionState.BLOCKED
                } else {
                    ConnectionState.CONNECTED
                },
                selectedNodeName = targetLabel(preferences.connectionTarget.first()),
                notice = if (blocked) DashboardNotice.KillSwitchBlocking else null,
            )
        }
        if (!blocked) {
            // The kernel may have been started by the tile or the notification;
            // this is still a session, and the card's time row needs its start.
            // A stored start means the app was restarted while the tunnel kept
            // running — that is the same session, so it is not reset.
            if (_uiState.value.sessionStartedAt == null) {
                val startedAt = System.currentTimeMillis()
                _uiState.update { it.copy(sessionStartedAt = startedAt) }
                preferences.recordSessionStart(startedAt)
                recordSelectedNodeUse(startedAt)
            }
            startStatsLoop()
        }
    }

    /**
     * The kernel stopped, and it may not have been this view model that did it.
     *
     * Asked the same way [disconnect] asks: "once we are down, would traffic be
     * allowed?" — so a Kill Switch user who disconnects from the notification
     * ends up blocked rather than exposed, and the answer does not depend on
     * who pressed the button.
     *
     * Idempotent on purpose. When this view model stopped the kernel itself,
     * the same emission arrives after it has already set the same state, and
     * recomputing it from the same policy is a no-op rather than a race.
     */
    private suspend fun onStoppedElsewhere() {
        // E-G4: a stop from the tile/notification while CONNECTING is a user
        // cancel — this cycle's later failure must stay silent.
        if (_uiState.value.connectionState == ConnectionState.CONNECTING) {
            cancelledByUser = true
        }
        // A stopped kernel is not a block. The blackhole keeps the tunnel and
        // sets `blocking`; a stop without it leaves traffic free. Reading the
        // policy instead is how a fresh launch under "always block" claimed
        // 阻断中 with no tunnel, no kernel, and nothing being dropped.
        val blocking = kernel.blocking.value
        statsJob?.cancel()
        _uiState.update {
            it.copy(
                connectionState = if (blocking) {
                    ConnectionState.BLOCKED
                } else {
                    ConnectionState.DISCONNECTED
                },
                stats = TrafficStats(),
                history = emptyList(),
                exit = null,
                exitSmoothedRttMs = null,
                exitProbeFailed = false,
            )
        }
    }

    /** Identity of the current target, so a change can be told from a repeat. */
    private fun ConnectionTarget.key(): String = when (this) {
        is ConnectionTarget.Node -> "node:$id"
        is ConnectionTarget.Group -> "group:$id"
        ConnectionTarget.None -> NO_TARGET
    }

    private suspend fun targetLabel(target: ConnectionTarget): String? = when (target) {
        // displayName, not name: the same node is drawn with its flag on the
        // Nodes tab and in the connect outcome, and a preference write that
        // makes this collector run again must not be the moment the flag
        // disappears. It did, on device.
        is ConnectionTarget.Node -> {
            val node = profiles.getById(target.id)
            // A chained node is named by the whole path: the user picked two
            // nodes, and showing only the exit would hide half of what is
            // running. Order is always front then exit, here and everywhere.
            val front = node?.frontNodeKey
                ?.let { key -> profiles.observeAll().first().firstOrNull { it.nodeKey == key } }
            if (node != null && front != null) {
                front.displayName() + " → " + node.displayName()
            } else {
                node?.displayName()
                    // The picker already holds the list the user is looking
                    // at; a name from it is better than a transient "none".
                    ?: _uiState.value.pickerNodes
                        .firstOrNull { it.profile.id == target.id }
                        ?.profile
                        ?.displayName()
            }
        }
        is ConnectionTarget.Group -> groups.getById(target.id)?.name
            ?: _uiState.value.pickerGroups.firstOrNull { it.id == target.id }?.name
        ConnectionTarget.None -> null
    }

    private companion object {
        /** How long a scene's own rebuild suppresses this one. */
        const val SCENE_DEDUPE_MS = 3_000L

        /** No target key: nothing is selected. Not copy — a map key. */
        const val NO_TARGET = "none"
    }
}

/**
 * Whether the kernel sent this connection through the proxy.
 *
 * `direct` and `block` are not the tunnel doing its job: one is traffic that
 * never entered it, the other is traffic it refused. Everything else — a
 * protocol name — is the node carrying it.
 */
private fun KernelConnection.isProxied(): Boolean =
    outboundType.isNotBlank() && outboundType != "direct" && outboundType != "block"

/** How often the traffic watch re-checks its deadline. */
private const val TRAFFIC_WATCH_TICK_MS = 1_000L

/** How often the exit is re-measured while connected. */
private const val EXIT_REFRESH_MS = 30_000L

/** How often the connected/disconnected state is looked at. No network involved. */
private const val EXIT_IDLE_TICK_MS = 2_000L

/**
 * How often the portal and clock probes run while disconnected.
 *
 * Long enough that a phone on cellular is not paying for a diagnostic every
 * few seconds, short enough that a captive portal is named before the user
 * gives up on the page.
 */
private const val ENVIRONMENT_INTERVAL_MS = 90_000L

/**
 * How much of a new sample the exit average takes.
 *
 * A third: two or three probes settle the number after a change of node, and a
 * single slow request moves it by a third of the difference rather than all of
 * it.
 */
private const val EXIT_EMA_ALPHA = 0.3

/** One step of the exponential average, in whole milliseconds. */
internal fun smoothRtt(previous: Long?, sample: Long): Long =
    if (previous == null) {
        sample
    } else {
        Math.round(EXIT_EMA_ALPHA * sample + (1 - EXIT_EMA_ALPHA) * previous)
    }

/** Domain-looking subscription names are never shown on the home card. */
private val SUBSCRIPTION_HOST_LIKE =
    Regex("""^[A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?(\.[A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?)+$""")

internal fun subscriptionNameIsHost(name: String, url: String?): Boolean {
    val trimmed = name.trim()
    if (trimmed.isEmpty()) return true
    val host = url?.let { runCatching { java.net.URI(it).host }.getOrNull() }?.takeIf { it.isNotBlank() }
    if (host != null && trimmed.equals(host, ignoreCase = true)) return true
    if (trimmed.contains(':')) return true
    return SUBSCRIPTION_HOST_LIKE.matches(trimmed)
}
