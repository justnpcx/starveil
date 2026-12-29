package com.justnpcx.starveil.feature.settings

import androidx.compose.ui.platform.testTag
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.clickable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.justnpcx.starveil.core.data.geo.DnsMetrics
import com.justnpcx.starveil.core.data.geo.DnsSnapshot
import com.justnpcx.starveil.core.data.preferences.PreferencesRepository
import com.justnpcx.starveil.core.data.repository.NodeHealthRepository
import com.justnpcx.starveil.core.data.repository.ProfileRepository
import com.justnpcx.starveil.core.data.repository.RuleRepository
import com.justnpcx.starveil.core.data.ruleset.MainlandRuleSetStore
import com.justnpcx.starveil.core.kernel.KernelBridge
import com.justnpcx.starveil.core.kernel.TrafficStats
import com.justnpcx.starveil.core.kernel.config.ConfigBuilder
import com.justnpcx.starveil.core.kernel.config.DecisionReason
import com.justnpcx.starveil.core.kernel.config.RouteEvaluator
import com.justnpcx.starveil.core.kernel.config.RuleDryRun
import com.justnpcx.starveil.core.kernel.config.RuleLabels
import com.justnpcx.starveil.core.data.ruleset.RulePacks
import com.justnpcx.starveil.core.kernel.ruleset.SrsRuleSetLookup
import com.justnpcx.starveil.core.model.LatencySample
import com.justnpcx.starveil.core.model.LeakCheckRecord
import com.justnpcx.starveil.core.model.NodeStatus
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.nodeHealthOf
import com.justnpcx.starveil.core.model.secretValues
import com.justnpcx.starveil.core.model.ruleset.Srs
import com.justnpcx.starveil.core.ui.components.StarveilButton
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.components.EmptyState
import com.justnpcx.starveil.core.ui.components.StarveilSkeletonBlock
import com.justnpcx.starveil.core.ui.components.rememberSkeletonAlpha
import com.justnpcx.starveil.core.ui.components.StarveilEntryRow
import com.justnpcx.starveil.core.ui.components.StarveilChip
import com.justnpcx.starveil.core.ui.components.StarveilDivider
import com.justnpcx.starveil.core.ui.components.StarveilGroupHeader
import com.justnpcx.starveil.core.ui.components.StarveilIconAction
import com.justnpcx.starveil.core.ui.components.StarveilPillAction
import com.justnpcx.starveil.core.ui.components.StarveilTextAction
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.components.StarveilCompactField
import com.justnpcx.starveil.core.ui.components.StarveilTextField
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.util.focusRing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.util.formatBytes
import com.justnpcx.starveil.core.ui.util.readClipboardText
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import java.text.DateFormat
import java.util.Date
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.justnpcx.starveil.core.ui.components.InlineChevron

/** What the screen has, and what it is waiting for. */
sealed interface RuleTestUiState {
    data object Loading : RuleTestUiState

    /** [tags] are the sets that loaded; a missing one simply cannot match. */
    data class Ready(
        val tags: List<String>,
        val result: RuleTestResult? = null,
        val error: String? = null,
    ) : RuleTestUiState

    data class Failed(val message: String) : RuleTestUiState
}

data class RuleTestResult(
    val query: String,
    val rule: String,
    val outbound: String,
    val reason: DecisionReason,
    val index: Int?,
)

/**
 * The two things on this page that are not the rule test: the last self-check,
 * and the DNS ring.
 *
 * They are here because this page is where the diagnostics live now. They used
 * to be rows in Settings, which meant the page that answers "what is going on"
 * was split in two, one half of it behind a screen full of switches.
 */
data class ChainDiagnostic(
    val frontName: String,
    val exitName: String,
    val frontStatus: NodeStatus,
    val exitStatus: NodeStatus,
)

internal fun chainDiagnostic(
    target: com.justnpcx.starveil.core.data.preferences.ConnectionTarget,
    nodes: List<Profile>,
    health: Map<Long, List<LatencySample>>,
): ChainDiagnostic? {
    val id = (target as? com.justnpcx.starveil.core.data.preferences.ConnectionTarget.Node)?.id
        ?: return null
    val exit = nodes.firstOrNull { it.id == id } ?: return null
    val front = nodes.firstOrNull { it.nodeKey == exit.frontNodeKey } ?: return null
    return ChainDiagnostic(
        frontName = front.name,
        exitName = exit.name,
        frontStatus = nodeHealthOf(health[front.id].orEmpty()).status,
        exitStatus = nodeHealthOf(health[exit.id].orEmpty()).status,
    )
}

/**
 * The hit counters, as the diagnostics card needs them.
 *
 * [knownLabels] is the set of rules the config in force would emit, built from
 * the same list the dry run uses — so "never matched" means "this rule is in
 * force and did not match", not "I could not find it". Counts whose text is not
 * in that set are [unmapped] and shown as raw text rather than dropped: an
 * unattributable count is still evidence something is matching.
 */
data class RuleHitsState(
    val hits: List<com.justnpcx.starveil.core.model.RuleHit> = emptyList(),
    val windowStart: Long? = null,
    val knownLabels: List<String> = emptyList(),
) {
    /** The busiest few; the whole distribution is not a table worth reading. */
    val top: List<com.justnpcx.starveil.core.model.RuleHit> get() = hits.take(TOP_HITS)

    val zeroHit: List<String>
        get() = knownLabels.filter { label -> hits.none { it.ruleText == label } }

    val unmapped: List<com.justnpcx.starveil.core.model.RuleHit>
        get() = hits.filter { it.ruleText !in knownLabels }

    companion object {
        const val TOP_HITS = 5
    }
}

data class DiagnosticsState(
    val lastLeakCheck: LeakCheckRecord = LeakCheckRecord(),
    val dnsMetricsEnabled: Boolean = true,
    val dnsStats: DnsSnapshot = DnsSnapshot.EMPTY,
    /** Why the last exit probe failed, or null when it did not. */
    val exitProbeFailure: com.justnpcx.starveil.core.data.network.ExitProbeFailure? = null,
)

@HiltViewModel
class RuleTestViewModel @Inject constructor(
    private val store: MainlandRuleSetStore,
    private val builder: ConfigBuilder,
    private val preferences: PreferencesRepository,
    private val ruleRepository: RuleRepository,
    private val metrics: DnsMetrics,
    private val profiles: ProfileRepository,
    private val nodeHealth: NodeHealthRepository,
    private val exitProbe: com.justnpcx.starveil.core.data.network.ExitProbe,
    private val ruleHits: com.justnpcx.starveil.core.data.repository.RuleHitRepository,
    private val clockProbe: com.justnpcx.starveil.core.data.diagnostics.probes.ClockProbe,
    private val portalProbe: com.justnpcx.starveil.core.data.diagnostics.probes.PortalProbe,
    private val environment: com.justnpcx.starveil.core.data.diagnostics.probes.EnvironmentScanner,
    private val tunnelControl: com.justnpcx.starveil.core.data.diagnostics.doctor.TunnelControl,
    private val pathVerification: com.justnpcx.starveil.core.data.diagnostics.probes.PathVerification,
    private val serviceChecker: com.justnpcx.starveil.core.data.diagnostics.services.ServiceChecker,
    private val kernel: KernelBridge,
) : ViewModel() {

    private val _state = MutableStateFlow<RuleTestUiState>(RuleTestUiState.Loading)
    val state = _state.asStateFlow()

    /**
     * The doctor's two environment probes.
     *
     * The path check is not here: it only means anything while a tunnel is up,
     * and the page cannot tell. It belongs to the supervisor that owns the
     * connection (T2d), not to a button on a settings page.
     */
    data class DoctorUi(
        val running: Boolean = false,
        val ran: Boolean = false,
        val findings: List<com.justnpcx.starveil.core.data.diagnostics.doctor.Finding> = emptyList(),
        /** How many automatic fixes the current findings offer. */
        val autoFixes: Int = 0,
        val fixing: Boolean = false,
        /** The finding currently being fixed, when fixing one row. */
        val fixingFindingId: String? = null,
        /** What the last plan did, or null before one ran. */
        val fix: com.justnpcx.starveil.core.data.diagnostics.doctor.FixOutcome? = null,
        /** The shareable report, rendered with this device's secrets removed. */
        val report: String? = null,
    )

    private val _doctor = MutableStateFlow(DoctorUi())
    val doctor: StateFlow<DoctorUi> = _doctor.asStateFlow()

    /** The service check: manual only, because it spends traffic and time. */
    data class ServicesUi(
        val running: Boolean = false,
        val results: List<com.justnpcx.starveil.core.data.diagnostics.services.ServiceResult> = emptyList(),
        /** When the results below were measured; 0 while there are none. */
        val checkedAtMs: Long = 0L,
    )

    private val _services = MutableStateFlow(ServicesUi())
    val services: StateFlow<ServicesUi> = _services.asStateFlow()

    /**
     * Whether the tunnel is up, for the services card's enabled state.
     *
     * Polled rather than observed because [tunnelControl] deliberately exposes
     * a fact, not a flow: the interface is the seam to a module that must not
     * know about this one. Two seconds is invisible to a reader and costs
     * nothing.
     */
    val tunnelUp: StateFlow<Boolean> = kotlinx.coroutines.flow.flow {
        while (true) {
            emit(tunnelControl.isUp())
            delay(2_000)
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = tunnelControl.isUp(),
    )

    /** The current session's cumulative bytes, carried over from the home page. */
    val sessionTraffic: StateFlow<TrafficStats> = kotlinx.coroutines.flow.flow {
        while (true) {
            emit(runCatching { kernel.queryStats() }.getOrDefault(TrafficStats()))
            delay(2_000)
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TrafficStats(),
    )

    fun runServiceCheck() {
        if (_services.value.running) return
        // The check dials the kernel's loopback inbound, so a tunnel that is
        // down would turn every request into a direct one — the leak this
        // screen used to have. Refuse instead of measuring the phone itself.
        if (!tunnelControl.isUp()) {
            _services.value = ServicesUi()
            return
        }
        _services.value = ServicesUi(running = true)
        viewModelScope.launch {
            val results = serviceChecker.check(tunnelUp = true)
            _services.value = ServicesUi(
                running = false,
                results = results,
                checkedAtMs = System.currentTimeMillis(),
            )
        }
    }

    /**
     * Runs every automatic remedy the current findings offer, as one plan.
     *
     * System and manual remedies are not here on purpose: a system setting is
     * a link the user follows, and advice is not something an app may do for
     * them. The plan is verified once, through the tunnel, at the end.
     */
    fun fixEverything() {
        val current = _doctor.value
        if (current.fixing || current.autoFixes == 0) return
        val plan = com.justnpcx.starveil.core.data.diagnostics.doctor.DiagnosticReport.of(
            current.findings,
            com.justnpcx.starveil.core.data.diagnostics.probes.ProbeFindings.REMEDIES,
        ).autoRemedies()
        if (plan.isEmpty()) return
        _doctor.value = current.copy(fixing = true, fixingFindingId = null, fix = null)
        viewModelScope.launch {
            val outcome = com.justnpcx.starveil.core.data.diagnostics.doctor.FixRunner(
                executor = { remedy ->
                    if (remedy.id == com.justnpcx.starveil.core.data.diagnostics.probes.ProbeFindings.REMEDY_RESTART_CORE) {
                        tunnelControl.restart()
                    } else {
                        false
                    }
                },
                verify = { pathVerification.verify().verified },
                // A probe without a tunnel measures the phone, not the fix.
                tunnelUp = tunnelControl::isUp,
            ).run(plan)
            // Re-scan so the list matches the state the fix left behind; a
            // stale finding invites a second tap at a problem already gone.
            _doctor.value = scan().copy(fixing = false, fixingFindingId = null, fix = outcome)
        }
    }

    /** Runs the automatic remedy for one problem row, without touching others. */
    fun fixFinding(findingId: String) {
        val current = _doctor.value
        if (current.fixing) return
        val finding = current.findings.firstOrNull { it.id == findingId } ?: return
        val plan = com.justnpcx.starveil.core.data.diagnostics.doctor.DiagnosticReport.of(
            listOf(finding),
            com.justnpcx.starveil.core.data.diagnostics.probes.ProbeFindings.REMEDIES,
        ).autoRemedies()
        if (plan.isEmpty()) return
        _doctor.value = current.copy(fixing = true, fixingFindingId = findingId, fix = null)
        viewModelScope.launch {
            val outcome = com.justnpcx.starveil.core.data.diagnostics.doctor.FixRunner(
                executor = { remedy ->
                    if (remedy.id == com.justnpcx.starveil.core.data.diagnostics.probes.ProbeFindings.REMEDY_RESTART_CORE) {
                        tunnelControl.restart()
                    } else {
                        false
                    }
                },
                verify = { pathVerification.verify().verified },
                tunnelUp = tunnelControl::isUp,
            ).run(plan)
            _doctor.value = scan().copy(fixing = false, fixingFindingId = null, fix = outcome)
        }
    }

    fun runDoctor() {
        if (_doctor.value.running) return
        _doctor.value = _doctor.value.copy(running = true)
        viewModelScope.launch {
            _doctor.value = scan()
        }
    }

    /**
     * Runs every probe and assembles the one state the card shows.
     *
     * The kernel's last failure is included here rather than at the call site:
     * a start that failed is exactly what a doctor run is for, and without it
     * the page could only ever describe the network around a tunnel it never
     * built. The report is rendered with the device's own secrets because it
     * is meant to be copied out.
     */
    private suspend fun scan(): DoctorUi {
        val clock = clockProbe.probe()
        val portal = portalProbe.probe()
        // The path probe only means anything while a tunnel is running:
        // without one it would measure the phone's own connection and
        // report a failure the tunnel did not cause.
        val path = if (tunnelControl.isUp()) pathVerification.verify() else null
        val kernelFailure = com.justnpcx.starveil.core.kernel.KernelDiagnostics.lastFailureReason
            ?.let { reason ->
                com.justnpcx.starveil.core.data.diagnostics.probes.ProbeFindings.kernel(
                    com.justnpcx.starveil.core.data.diagnostics.probes.KernelFailure.fromReason(reason),
                    reason,
                )
            }
        val findings = listOfNotNull(
            com.justnpcx.starveil.core.data.diagnostics.probes.ProbeFindings.clock(clock),
            com.justnpcx.starveil.core.data.diagnostics.probes.ProbeFindings.portal(portal),
            path?.let { com.justnpcx.starveil.core.data.diagnostics.probes.ProbeFindings.path(it) },
            kernelFailure,
        ) + environment.scan(ownTunnelActive = tunnelControl.isUp())
        val report = com.justnpcx.starveil.core.data.diagnostics.doctor.DiagnosticReport.of(
            findings,
            com.justnpcx.starveil.core.data.diagnostics.probes.ProbeFindings.REMEDIES,
        )
        val secrets = profiles.observeAll().first()
            .flatMap { it.secretValues() }
            .distinct()
        return DoctorUi(
            running = false,
            ran = true,
            // Critical first, as the report orders them: the card and the
            // shared text must not disagree about what matters most.
            findings = report.ordered,
            autoFixes = report.autoRemedies().size,
            report = report.render(secrets = secrets),
        )
    }

    private val dnsStats = MutableStateFlow(DnsSnapshot.EMPTY)

    private var lookup: SrsRuleSetLookup? = null
    private var rules: List<Map<String, Any?>> = emptyList()
    private var finalTag: String = "proxy"

    /**
     * The switch decides whether the ring records; the metric itself has no
     * opinion, so the stored value is applied here before the first sample.
     */
    val diagnostics: StateFlow<DiagnosticsState> = combine(
        preferences.lastLeakCheck,
        preferences.dnsMetricsEnabled,
        dnsStats,
        exitProbe.lastFailure,
    ) { leak, enabled, stats, exitFailure ->
        DiagnosticsState(
            lastLeakCheck = leak,
            dnsMetricsEnabled = enabled,
            dnsStats = stats,
            exitProbeFailure = exitFailure,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DiagnosticsState(),
    )

    /** The rule texts the config in force would emit, filled by [load]. */
    private val knownLabels = MutableStateFlow<List<String>>(emptyList())

    val ruleHitsState: StateFlow<RuleHitsState> = combine(
        ruleHits.observeAll(),
        ruleHits.observeWindowStart(),
        knownLabels,
    ) { hits, window, labels -> RuleHitsState(hits, window, labels) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RuleHitsState())

    /** Clears every count and opens a new window, from now. */
    fun resetHits() {
        viewModelScope.launch { ruleHits.reset(System.currentTimeMillis()) }
    }

    val chain: StateFlow<ChainDiagnostic?> = combine(
        preferences.connectionTarget,
        profiles.observeAll(),
        nodeHealth.observeAll(),
    ) { target, nodes, health -> chainDiagnostic(target, nodes, health) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        viewModelScope.launch { load() }
        viewModelScope.launch {
            metrics.enabled = preferences.dnsMetricsEnabled.first()
        }
    }

    /**
     * S1: the diagnostics "re-check" action. Ignored while a load is already
     * running, so a double tap cannot start two reads.
     */
    fun recheck() {
        if (_state.value == RuleTestUiState.Loading) return
        _state.value = RuleTestUiState.Loading
        viewModelScope.launch { load() }
    }

    /** Read the ring into the card; the page calls this on a slow tick. */
    fun refreshDnsStats() {
        dnsStats.value = metrics.snapshot()
    }

    fun setDnsMetricsEnabled(enabled: Boolean) {
        metrics.enabled = enabled
        viewModelScope.launch { preferences.setDnsMetricsEnabled(enabled) }
    }

    private suspend fun load() {
        try {
            val preset = preferences.routePreset.first()
            val userRules = ruleRepository.observeAllOrdered().first()
            val mainland = store.ensure()
            val ads = store.ensureAds()
            val sets = buildMap {
                ads?.let { put("ads", Srs.read(File(it).readBytes())) }
                mainland?.let {
                    put("geosite-cn", Srs.read(File(it.geositeCnPath).readBytes()))
                    put("geoip-cn", Srs.read(File(it.geoipCnPath).readBytes()))
                }
            }
            lookup = SrsRuleSetLookup(sets)
            finalTag = RuleDryRun.finalTag(preset)
            rules = RuleDryRun.rulesFor(
                builder = builder,
                rules = userRules,
                preset = preset,
                mainland = mainland,
                adsPath = ads,
            )
            // The rules in force, by the text the kernel would print for each.
            // Same producer as the labels in the hit table (RuleLabels), so a
            // rule cannot be "never matched" here and counted there.
            knownLabels.value = buildList {
                userRules.filter { it.enabled }.forEach { add(RuleLabels.matcherText(it.matcher)) }
                if (ads != null) add(RuleLabels.ruleSet(ConfigBuilder.ADS_TAG))
                if (preset == com.justnpcx.starveil.core.model.RoutePreset.BYPASS_MAINLAND &&
                    mainland != null
                ) {
                    add(RuleLabels.ruleSet(ConfigBuilder.GEOSITE_CN_TAG))
                    add(RuleLabels.ruleSet(ConfigBuilder.GEOIP_CN_TAG))
                }
                val subscribed = preferences.subscribedRulePacks.first()
                RulePacks.ALL.filter { it.id in subscribed }
                    .forEach { add(RuleLabels.ruleSet(it.tag)) }
            }
            _state.value = RuleTestUiState.Ready(sets.keys.toList())
        } catch (e: Exception) {
            _state.value = RuleTestUiState.Failed(e.message ?: e::class.java.simpleName)
        }
    }

    fun test(raw: String) {
        val current = _state.value as? RuleTestUiState.Ready ?: return
        val lookup = lookup ?: return
        val query = raw.trim()
        if (query.isEmpty()) {
            _state.value = current.copy(error = null, result = null)
            return
        }
        val host = query.substringBefore('/').substringBefore(':')
        if (host.isEmpty()) {
            _state.value = current.copy(error = "empty", result = null)
            return
        }
        val isAddress = host.contains(':') || host.all { it.isDigit() || it == '.' }
        val decision = RouteEvaluator.evaluate(
            rules = rules,
            finalTag = finalTag,
            domain = if (isAddress) null else host.lowercase(),
            ip = if (isAddress) host else null,
            lookup = lookup,
        )
        _state.value = current.copy(
            error = null,
            result = RuleTestResult(
                query = query,
                rule = decision.ruleLabel,
                outbound = decision.outbound,
                reason = decision.reason,
                index = decision.ruleIndex,
            ),
        )
    }
}

/**
 * The diagnostics page: the self-check card, then the DNS card.
 *
 * Two cards rather than one long list because they answer two different
 * questions — "does my rule set send this where I think it does" and "how fast
 * is name resolution" — and a page that mixes them makes both harder to read.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun RuleTestScreen(
    onRunLeakCheck: () -> Unit,
    onOpenDnsLog: () -> Unit,
    onOpenRuleHits: () -> Unit = {},
    viewModel: RuleTestViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val diagnostics by viewModel.diagnostics.collectAsStateWithLifecycle()
    val doctor by viewModel.doctor.collectAsStateWithLifecycle()
    val services by viewModel.services.collectAsStateWithLifecycle()
    val tunnelUp by viewModel.tunnelUp.collectAsStateWithLifecycle()
    val sessionTraffic by viewModel.sessionTraffic.collectAsStateWithLifecycle()
    val chain by viewModel.chain.collectAsStateWithLifecycle()
    val hits by viewModel.ruleHitsState.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var normalExpanded by remember { mutableStateOf(false) }
    var failureCopied by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val lastFailure = com.justnpcx.starveil.core.kernel.KernelDiagnostics.lastFailureReason

    // A doctor that has to be asked is a doctor nobody runs. One check when
    // the page opens; the button re-runs it.
    LaunchedEffect(Unit) {
        if (!viewModel.doctor.value.ran && !viewModel.doctor.value.running) {
            viewModel.runDoctor()
        }
    }

    // The ring only changes while something resolves, so the card reads it on a
    // slow tick rather than making every lookup flow into the UI.
    LaunchedEffect(Unit) {
        while (true) {
            viewModel.refreshDnsStats()
            delay(DNS_STATS_REFRESH_MS)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                start = StarveilSpacing.pageMargin,
                end = StarveilSpacing.pageMargin,
                top = StarveilSpacing.secondaryTitleToContent,
                bottom = StarveilSpacing.navContentInset,
            ),
    ) {
        // ---- Rule test -----------------------------------------------------
        // First card on the page, and the input is the first thing in it: this
        // is what the page is for, and it used to sit third behind two cards.
        StarveilGroupHeader(
            text = stringResource(R.string.diagnostics_card_check_title),
            horizontalInset = StarveilSpacing.none,
            modifier = Modifier.testTag("ruletest-first-group"),
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.groupLabelToCard))
        StarveilCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(StarveilSpacing.cardInset)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
                ) {
                    StarveilCompactField(
                        value = query,
                        onValueChange = {
                            query = it
                            viewModel.test(it)
                        },
                        placeholder = stringResource(R.string.rule_test_input_placeholder),
                        modifier = Modifier.weight(1f),
                    )
                    // Reading the clipboard is an interaction, which is exactly
                    // when Android 10+ will hand it over.
                    StarveilIconAction(
                        icon = StarveilIcons.Clipboard,
                        contentDescription = stringResource(R.string.rule_test_paste),
                        onClick = {
                            val text = readClipboardText(context)?.trim().orEmpty()
                            if (text.isNotEmpty()) {
                                query = text
                                viewModel.test(text)
                            }
                        },
                    )
                }
                Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                ExampleDomainChips(
                    query = query,
                    onPick = { domain ->
                        query = domain
                        viewModel.test(domain)
                    },
                )
            }
            StarveilDivider(startInset = StarveilSpacing.cardInset)
            // The answer's height is its content's: a reserved 148dp block
            // left half a card of empty paper under a one-line result.
            ResultArea(
                state = state,
                onRecheck = viewModel::recheck,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(StarveilSpacing.cardInset),
            )
        }
        // The card holds the control and the answer; what the answer is made
        // from is the group's footnote, said once.
        Spacer(modifier = Modifier.height(StarveilSpacing.sm))
        DiagnosticsFootnote(stringResource(R.string.rule_test_intro))
        Spacer(modifier = Modifier.height(StarveilSpacing.lg))

        // ---- Doctor + services: one card, two sections ---------------------
        StarveilGroupHeader(
            text = stringResource(R.string.doctor_title),
            horizontalInset = StarveilSpacing.none,
        )
        // Build the problem rows and the collapsed normal-checks list once, so
        // dividers can be placed from the list sizes rather than guessed.
        val leakProblem = diagnostics.lastLeakCheck.leaking
        val leakSummary = leakCheckSummary(diagnostics.lastLeakCheck)
        val chainText = chain?.let { diagnostic ->
            stringResource(
                R.string.chain_diagnostic_line,
                diagnostic.frontName,
                chainStatusText(diagnostic.frontStatus, viaFront = false),
                diagnostic.exitName,
                chainStatusText(diagnostic.exitStatus, viaFront = true),
            )
        }
        val chainDown = chain?.let {
            it.frontStatus == NodeStatus.DOWN || it.exitStatus == NodeStatus.DOWN
        } == true
        val exitText = diagnostics.exitProbeFailure?.let { failure ->
            stringResource(
                R.string.diagnostics_exit_probe_failed,
                failure.endpoint,
                failure.reason,
            )
        }
        val problemRows = mutableListOf<DoctorProblem>()
        if (doctor.ran && !doctor.running) {
            for (finding in doctor.findings) {
                problemRows += DoctorProblem(
                    findingId = finding.id,
                    title = findingTitle(finding),
                    cause = findingCause(finding),
                    severity = finding.severity,
                    remedyId = finding.remedyId,
                )
            }
            if (leakProblem) {
                problemRows += DoctorProblem(
                    findingId = null,
                    title = stringResource(R.string.doctor_leak_title),
                    cause = leakSummary,
                    severity = com.justnpcx.starveil.core.data.diagnostics.doctor.Severity.CRITICAL,
                    remedyId = null,
                )
            }
            if (chainDown && chainText != null) {
                problemRows += DoctorProblem(
                    findingId = null,
                    title = stringResource(R.string.doctor_chain_title),
                    cause = chainText,
                    severity = com.justnpcx.starveil.core.data.diagnostics.doctor.Severity.WARNING,
                    remedyId = null,
                )
            }
            if (exitText != null) {
                problemRows += DoctorProblem(
                    findingId = null,
                    title = stringResource(R.string.doctor_exit_probe_title),
                    cause = exitText,
                    severity = com.justnpcx.starveil.core.data.diagnostics.doctor.Severity.WARNING,
                    remedyId = null,
                )
            }
        }
        val normalItems = buildList {
            if (doctor.ran && !doctor.running) {
                if (!leakProblem) add(leakSummary)
                if (!chainDown && chainText != null) add(chainText)
            }
        }
        Spacer(modifier = Modifier.height(StarveilSpacing.groupLabelToCard))
        StarveilCard(modifier = Modifier.fillMaxWidth()) {
            // The problem rows are the conclusion. Only a clean run gets a
            // single sentence; running/idle are quiet status lines.
            var hasAbove = false
            when {
                doctor.running -> {
                    DoctorStatusRow(stringResource(R.string.doctor_running))
                    hasAbove = true
                }
                !doctor.ran -> {
                    DoctorStatusRow(stringResource(R.string.doctor_status_idle))
                    hasAbove = true
                }
                problemRows.isEmpty() -> {
                    DoctorCleanRow()
                    hasAbove = true
                }
            }
            doctor.fix?.let { outcome ->
                if (hasAbove) StarveilDivider(startInset = StarveilSpacing.cardInset)
                Text(
                    text = stringResource(
                        if (outcome.verified) R.string.doctor_fixed else R.string.doctor_fix_broken,
                        outcome.applied,
                    ),
                    style = StarveilType.rowSub,
                    color = if (outcome.verified) StarveilColors.ok else StarveilColors.warn,
                    modifier = Modifier.padding(
                        start = StarveilSpacing.cardInset,
                        end = StarveilSpacing.cardInset,
                        top = StarveilSpacing.sm,
                        bottom = StarveilSpacing.sm,
                    ),
                )
                hasAbove = true
            }
            if (problemRows.isNotEmpty()) {
                if (hasAbove) StarveilDivider(startInset = StarveilSpacing.cardInset)
                hasAbove = true
            }
            problemRows.forEachIndexed { index, problem ->
                if (index > 0) StarveilDivider(startInset = StarveilSpacing.cardInset)
                DoctorProblemRow(
                    title = problem.title,
                    cause = problem.cause,
                    severity = problem.severity,
                    action = {
                        val remedy = problem.remedyId?.let { id ->
                            com.justnpcx.starveil.core.data.diagnostics.probes.ProbeFindings.REMEDIES
                                .firstOrNull { it.id == id }
                        }
                        when (remedy?.kind) {
                            com.justnpcx.starveil.core.data.diagnostics.doctor.RemedyKind.AUTO -> {
                                StarveilTextAction(
                                    text = stringResource(
                                        if (doctor.fixingFindingId == problem.findingId) {
                                            R.string.doctor_fixing
                                        } else {
                                            R.string.doctor_action_fix
                                        },
                                    ),
                                    onClick = {
                                        problem.findingId?.let(viewModel::fixFinding)
                                    },
                                    enabled = !doctor.fixing,
                                )
                            }

                            com.justnpcx.starveil.core.data.diagnostics.doctor.RemedyKind.SYSTEM -> {
                                StarveilTextAction(
                                    text = stringResource(R.string.doctor_action_open),
                                    onClick = {
                                        systemIntentFor(remedy.id)?.let { intent ->
                                            context.startActivity(
                                                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                            )
                                        }
                                    },
                                )
                            }

                            com.justnpcx.starveil.core.data.diagnostics.doctor.RemedyKind.MANUAL -> {
                                Text(
                                    text = stringResource(R.string.doctor_remedy_manual),
                                    style = StarveilType.rowSub,
                                    color = StarveilColors.ink2,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            null -> Unit
                        }
                    },
                )
            }
            if (normalItems.isNotEmpty()) {
                if (hasAbove) StarveilDivider(startInset = StarveilSpacing.cardInset)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = StarveilSpacing.secondaryRowHeight)
                        .focusRing(StarveilSpacing.focusRingRadiusLg, StarveilColors.accent)
                        .testTag("diagnostics-normal-row")
                        .clickable(role = Role.Button) { normalExpanded = !normalExpanded }
                        .padding(start = StarveilSpacing.cardInset, end = StarveilSpacing.cardInset),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier.width(StarveilSpacing.diagnosisIconColumn),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Icon(
                            imageVector = StarveilIcons.Check,
                            contentDescription = null,
                            tint = StarveilColors.ok,
                            modifier = Modifier.size(StarveilSpacing.lg + StarveilSpacing.xs),
                        )
                    }
                    Spacer(modifier = Modifier.width(StarveilSpacing.sm))
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(
                                if (normalItems.size == 1) R.string.doctor_normal_checks_one else R.string.doctor_normal_checks,
                                normalItems.size,
                            ),
                            style = StarveilType.rowSub,
                            color = StarveilColors.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).alignByBaseline(),
                        )
                        InlineChevron(
                            size = StarveilSpacing.chevronRowEnd,
                            expanded = normalExpanded,
                            tint = StarveilColors.ink2,
                            textSize = StarveilType.rowSub.fontSize,
                            modifier = Modifier.alignByBaseline().testTag("diagnostics-normal-chevron"),
                        )
                    }
                }
                if (normalExpanded) {
                    Column(
                        modifier = Modifier
                            .testTag("diagnostics-normal-details")
                            .padding(
                                start = StarveilSpacing.lg + StarveilSpacing.diagnosisIconColumn +
                                    StarveilSpacing.sm,
                                end = StarveilSpacing.cardInset,
                                bottom = StarveilSpacing.sm,
                            ),
                        verticalArrangement = Arrangement.spacedBy(StarveilSpacing.xs),
                    ) {
                        normalItems.forEach { item ->
                            Text(
                                text = item,
                                style = StarveilType.rowSub,
                                color = StarveilColors.ink2,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            // Lower section: service availability, three fixed columns, and
            // the check action on the same line as the section label.
            StarveilDivider(startInset = StarveilSpacing.cardInset)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = StarveilSpacing.secondaryRowHeight)
                    .padding(start = StarveilSpacing.cardInset, end = StarveilSpacing.cardInset),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (!tunnelUp) {
                        stringResource(R.string.services_disconnected)
                    } else {
                        stringResource(R.string.services_title)
                    },
                    style = StarveilType.rowSub,
                    color = if (!tunnelUp) StarveilColors.warn else StarveilColors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(StarveilSpacing.sm))
                StarveilTextAction(
                    text = stringResource(
                        if (services.running) R.string.services_running else R.string.services_run,
                    ),
                    onClick = viewModel::runServiceCheck,
                    enabled = tunnelUp && !services.running,
                )
            }
            for (result in services.results) {
                StarveilDivider(startInset = StarveilSpacing.cardInset)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = StarveilSpacing.secondaryRowHeight)
                        .padding(horizontal = StarveilSpacing.cardInset),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = result.service.label,
                        style = StarveilType.rowSub,
                        color = StarveilColors.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(min = StarveilSpacing.serviceNameColumn),
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = serviceStatusLabel(result.status),
                        style = StarveilType.tech,
                        color = when (result.status) {
                            com.justnpcx.starveil.core.data.diagnostics.services.ServiceStatus.AVAILABLE ->
                                StarveilColors.ok
                            com.justnpcx.starveil.core.data.diagnostics.services.ServiceStatus.RESTRICTED ->
                                StarveilColors.warn
                            else -> StarveilColors.err
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Start,
                        modifier = Modifier.widthIn(min = StarveilSpacing.serviceStatusColumn),
                    )
                    Text(
                        text = result.latencyMs.toString() + " ms",
                        style = StarveilType.tech.copy(fontFeatureSettings = "tnum"),
                        color = StarveilColors.ink2,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.End,
                        modifier = Modifier.widthIn(min = StarveilSpacing.serviceLatencyColumn),
                    )
                }
            }
        }
        // Copy-report text link under the card, then the group's one-sentence
        // footnote.
        doctor.report?.let { report ->
            var copied by remember { mutableStateOf(false) }
            LaunchedEffect(copied) {
                if (copied) {
                    delay(1_500)
                    copied = false
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = StarveilSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StarveilPillAction(
                    text = stringResource(
                        if (copied) R.string.doctor_copied else R.string.doctor_copy_report,
                    ),
                    onClick = {
                        context.getSystemService(ClipboardManager::class.java)
                            ?.setPrimaryClip(ClipData.newPlainText("Starveil", report))
                        copied = true
                    },
                )
            }
        }
        Spacer(modifier = Modifier.height(StarveilSpacing.sm))
        DiagnosticsFootnote(stringResource(R.string.doctor_body))
        // D1: a footnote leads into the next group 16dp below it.
        Spacer(modifier = Modifier.height(StarveilSpacing.lg))
        DiagnosticsSummaryEntryRows(
            hits = hits,
            dnsStats = diagnostics.dnsStats,
            onOpenRuleHits = onOpenRuleHits,
            onOpenDnsLog = onOpenDnsLog,
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.lg))

        // ---- Session traffic + last kernel failure -------------------------
        StarveilGroupHeader(
            text = stringResource(R.string.diagnostics_session_title),
            horizontalInset = StarveilSpacing.none,
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.groupLabelToCard))
        StarveilCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = StarveilSpacing.cardInset,
                        vertical = StarveilSpacing.md,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(
                        R.string.diagnostics_session_traffic,
                        formatBytes(sessionTraffic.downlinkBytes),
                        formatBytes(sessionTraffic.uplinkBytes),
                    ),
                    style = StarveilType.caption,
                    color = StarveilColors.ink,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        lastFailure?.let { reason ->
            Spacer(modifier = Modifier.height(StarveilSpacing.groupGap))
            StarveilGroupHeader(
                text = stringResource(R.string.diagnostics_last_failure_title),
                horizontalInset = StarveilSpacing.none,
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.groupLabelToCard))
            StarveilCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(StarveilSpacing.cardInset)) {
                    Text(
                        text = reason,
                        style = StarveilType.rowSub,
                        color = StarveilColors.ink,
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                    Text(
                        text = stringResource(R.string.diagnostics_last_failure_hint),
                        style = StarveilType.rowSub,
                        color = StarveilColors.ink2,
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                    StarveilPillAction(
                        text = stringResource(
                            if (failureCopied) {
                                R.string.diagnostics_last_failure_copied
                            } else {
                                R.string.diagnostics_last_failure_copy
                            },
                        ),
                        onClick = {
                            context.getSystemService(ClipboardManager::class.java)
                                ?.setPrimaryClip(ClipData.newPlainText("Starveil", reason))
                            failureCopied = true
                        },
                    )
                }
            }
        }
    }
}

/**
 * The two summary entry rows (busiest rule + DNS log). Extracted so the same
 * composable the diagnostics page renders can be exercised at 2.0 with fixture
 * states; the rows and their order are unchanged.
 */
@Composable
internal fun DiagnosticsSummaryEntryRows(
    hits: RuleHitsState,
    dnsStats: com.justnpcx.starveil.core.data.geo.DnsSnapshot,
    onOpenRuleHits: () -> Unit,
    onOpenDnsLog: () -> Unit,
) {
    // One summary row: the busiest rule and its count. The ranking, the
    // rules that never fired and the reset live on their own page — an
    // overview page carries entries, not tables.
    StarveilCard(modifier = Modifier.fillMaxWidth()) {
        StarveilEntryRow(
            height = StarveilSpacing.secondaryRowHeight,
            modifier = Modifier.testTag("diagnostics-hits-row"),
            title = stringResource(R.string.diagnostics_hits_title),
            subtitle = hits.top.firstOrNull()?.let { hit ->
                stringResource(
                    if (hit.count == 1L) R.string.diagnostics_hits_summary_one else R.string.diagnostics_hits_summary,
                    hit.ruleText,
                    hit.count,
                )
            } ?: stringResource(R.string.diagnostics_hits_summary_empty),
            onClick = onOpenRuleHits,
        )
    }
    // ---- DNS -----------------------------------------------------------
    Spacer(modifier = Modifier.height(StarveilSpacing.groupGap))
    StarveilGroupHeader(
        text = stringResource(R.string.diagnostics_card_dns_title),
        horizontalInset = StarveilSpacing.none,
    )
    Spacer(modifier = Modifier.height(StarveilSpacing.groupLabelToCard))
    StarveilCard(modifier = Modifier.fillMaxWidth()) {
        StarveilEntryRow(
            height = StarveilSpacing.secondaryRowHeight,
            modifier = Modifier.testTag("diagnostics-dns-row"),
            title = stringResource(R.string.settings_dns_log_title),
            subtitle = dnsStatusLine(dnsStats),
            onClick = onOpenDnsLog,
        )
    }
    Spacer(modifier = Modifier.height(StarveilSpacing.sm))
    DiagnosticsFootnote(stringResource(R.string.settings_dns_metrics_desc))
}

private data class DoctorProblem(
    val findingId: String?,
    val title: String,
    val cause: String,
    val severity: com.justnpcx.starveil.core.data.diagnostics.doctor.Severity,
    val remedyId: String?,
)

@Composable
private fun DoctorStatusRow(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = StarveilSpacing.secondaryRowHeight)
            .padding(horizontal = StarveilSpacing.cardInset),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = StarveilType.rowSub,
            color = StarveilColors.ink2,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun DoctorCleanRow() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = StarveilSpacing.secondaryRowHeight)
            .padding(horizontal = StarveilSpacing.cardInset),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.width(StarveilSpacing.diagnosisIconColumn),
            contentAlignment = Alignment.CenterStart,
        ) {
            Icon(
                imageVector = StarveilIcons.Check,
                contentDescription = null,
                tint = StarveilColors.ok,
                modifier = Modifier.size(StarveilSpacing.lg + StarveilSpacing.xs),
            )
        }
        Spacer(modifier = Modifier.width(StarveilSpacing.sm))
        Text(
            text = stringResource(R.string.doctor_clean),
            style = StarveilType.rowSub,
            color = StarveilColors.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun DoctorProblemRow(
    title: String,
    cause: String,
    severity: com.justnpcx.starveil.core.data.diagnostics.doctor.Severity,
    action: @Composable () -> Unit,
) {
    val tone = when (severity) {
        com.justnpcx.starveil.core.data.diagnostics.doctor.Severity.CRITICAL ->
            StarveilColors.err
        com.justnpcx.starveil.core.data.diagnostics.doctor.Severity.WARNING ->
            StarveilColors.warn
        else -> StarveilColors.ink2
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = StarveilSpacing.secondaryRowHeight)
            .padding(
                start = StarveilSpacing.cardInset,
                end = StarveilSpacing.cardInset,
                top = StarveilSpacing.xs,
                bottom = StarveilSpacing.xs,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.width(StarveilSpacing.diagnosisIconColumn),
            contentAlignment = Alignment.CenterStart,
        ) {
            Icon(
                imageVector = StarveilIcons.Warning,
                contentDescription = null,
                tint = tone,
                modifier = Modifier.size(StarveilSpacing.lg + StarveilSpacing.xs),
            )
        }
        Spacer(modifier = Modifier.width(StarveilSpacing.sm))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = StarveilType.dialogTitle,
                color = StarveilColors.ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.dataMainSubGap))
            Text(
                text = cause,
                style = StarveilType.rowSub,
                color = StarveilColors.ink2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.width(StarveilSpacing.sm))
        Box(
            modifier = Modifier.widthIn(min = StarveilSpacing.diagnosisActionColumn),
            contentAlignment = Alignment.CenterEnd,
        ) {
            action()
        }
    }
}

/**
 * A group's one-line explanation, under its card.
 *
 * A card holds controls and answers; whatever explains the group is said once,
 * in the small grey line under it. The page's own 24dp margin is already on the
 * column, so this only adds the gap above.
 */
@Composable
private fun DiagnosticsFootnote(text: String) {
    Text(
        text = text,
        style = StarveilType.tech,
        color = StarveilColors.ink2,
    )
}

/** The window start, in the user's own clock format. */
internal fun windowLabel(atMs: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(atMs))

/** The verdict, or the sentence that says where it will appear. */
@Composable
private fun ResultArea(
    state: RuleTestUiState,
    onRecheck: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (state) {
        RuleTestUiState.Loading -> RuleTestLoadingSkeleton(modifier)

        is RuleTestUiState.Failed -> Column(modifier = modifier) {
            Text(
                text = stringResource(R.string.rule_test_error),
                style = StarveilType.rowSub,
                color = StarveilColors.err,
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.sm))
            StarveilButton(
                text = stringResource(R.string.rule_test_recheck),
                onClick = onRecheck,
                confirm = true,
            )
        }

        is RuleTestUiState.Ready -> when {
            // No sets on this device: every answer would be "final", which
            // reads like "no rule matched" when the truth is "there are no
            // rules to match". Say which it is, with the one way forward.
            state.tags.isEmpty() -> EmptyState(
                title = stringResource(R.string.rule_test_no_sets_title),
                body = stringResource(R.string.rule_test_no_sets),
                icon = StarveilIcons.Wrench,
                modifier = modifier,
                centered = true,
                action = {
                    StarveilButton(
                        text = stringResource(R.string.rule_test_recheck),
                        onClick = onRecheck,
                        confirm = true,
                    )
                },
            )

            state.result == null -> Placeholder(
                text = stringResource(R.string.rule_test_placeholder),
                modifier = modifier,
            )

            else -> Column(modifier = modifier) {
                Text(
                    text = outboundText(state.result.outbound),
                    style = StarveilType.display,
                    color = outcomeColour(state.result.outbound),
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                ResultLine(stringResource(R.string.rule_test_rule), state.result.rule)
                StarveilDivider(startInset = StarveilSpacing.none)
                ResultLine(stringResource(R.string.rule_test_reason), reasonText(state.result.reason))
                StarveilDivider(startInset = StarveilSpacing.none)
                ResultLine(
                    stringResource(R.string.rule_test_sets_label),
                    state.tags.joinToString(", "),
                )
            }
        }
    }
}

/**
 * The loading state: static blocks with the result's geometry (S1: no
 * shimmer, same shape, zero jump when the verdict arrives).
 */
@Composable
private fun RuleTestLoadingSkeleton(modifier: Modifier = Modifier) {
    val alpha = rememberSkeletonAlpha()
    Column(modifier = modifier) {
        StarveilSkeletonBlock(
            alpha = alpha,
            modifier = Modifier
                .fillMaxWidth(0.34f)
                .height(StarveilSpacing.xl),
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.sm))
        repeat(3) { index ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = StarveilSpacing.sm),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StarveilSkeletonBlock(
                    alpha = alpha,
                    modifier = Modifier
                        .width(StarveilSpacing.detailLabel)
                        .height(StarveilSpacing.skeletonLineHeight),
                )
                StarveilSkeletonBlock(
                    alpha = alpha,
                    modifier = Modifier
                        .width(StarveilSpacing.detailLabel * (1.4f - index * 0.2f))
                        .height(StarveilSpacing.skeletonLineHeight),
                )
            }
            if (index < 2) StarveilDivider(startInset = StarveilSpacing.none)
        }
    }
}

/** The empty state of the result area: it holds the space, and says what goes there. */
@Composable
private fun Placeholder(
    text: String,
    modifier: Modifier = Modifier,
    error: Boolean = false,
) {
    Box(modifier = modifier, contentAlignment = Alignment.TopStart) {
        Text(
            text = text,
            style = StarveilType.rowSub,
            color = if (error) StarveilColors.err else StarveilColors.ink2,
        )
    }
}

/** The verdict in colour: direct is healthy, block is a failure, proxy is the accent. */
@Composable
private fun outcomeColour(outbound: String): Color = when (outbound) {
    "reject" -> StarveilColors.err
    "direct" -> StarveilColors.ok
    else -> StarveilColors.selInk
}

/**
 * The three addresses the chips offer.
 *
 * At 1.0/1.3 they stay three equal chips on one row (296dp inside the card).
 * From 1.5 they scroll horizontally at their own width and the chosen one is
 * scrolled into view, so no example is shortened to "goog...".
 */
@Composable
internal fun ExampleDomainChips(
    query: String,
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val fontScale = LocalDensity.current.fontScale
    if (fontScale < 1.5f) {
        Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
        ) {
            EXAMPLE_DOMAINS.forEach { domain ->
                StarveilChip(
                    label = domain,
                    selected = query == domain,
                    onClick = { onPick(domain) },
                    modifier = Modifier.weight(1f),
                    fillWidth = true,
                )
            }
        }
        return
    }
    val listState = rememberLazyListState()
    val selectedIndex = EXAMPLE_DOMAINS.indexOf(query)
    LaunchedEffect(selectedIndex, fontScale) {
        if (selectedIndex >= 0) listState.scrollToItem(selectedIndex)
    }
    LazyRow(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
    ) {
        itemsIndexed(EXAMPLE_DOMAINS) { _, domain ->
            StarveilChip(
                label = domain,
                selected = query == domain,
                onClick = { onPick(domain) },
            )
        }
    }
}

/** The three addresses the chips offer. */
private val EXAMPLE_DOMAINS = listOf("google.com", "baidu.com", "youtube.com")

@Composable
private fun ResultLine(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = StarveilSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = label, style = StarveilType.rowSub, color = StarveilColors.ink2)
        Spacer(modifier = Modifier.width(StarveilSpacing.sm))
        // The conclusion may wrap (S1 excludes it from single-line); giving
        // the value the remaining width keeps the label and value from
        // overlapping at fontScale 1.3.
        Text(
            text = value,
            style = StarveilType.rowSub,
            color = StarveilColors.ink,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun outboundText(outbound: String): String = when (outbound) {
    "reject" -> stringResource(R.string.rule_test_outbound_reject)
    "direct" -> stringResource(R.string.rule_test_outbound_direct)
    else -> stringResource(R.string.rule_test_outbound_proxy)
}

@Composable
private fun reasonText(reason: DecisionReason): String = when (reason) {
    DecisionReason.FIRST_MATCH -> stringResource(R.string.rule_test_reason_first)
    DecisionReason.PRESET_FALLBACK -> stringResource(R.string.rule_test_reason_preset)
    DecisionReason.DEFAULT_OUTBOUND -> stringResource(R.string.rule_test_reason_default)
}

/** The service's answer, in the page's language rather than an enum name. */
@Composable
private fun serviceStatusLabel(
    status: com.justnpcx.starveil.core.data.diagnostics.services.ServiceStatus,
): String = stringResource(
    when (status) {
        com.justnpcx.starveil.core.data.diagnostics.services.ServiceStatus.AVAILABLE ->
            R.string.services_status_available
        com.justnpcx.starveil.core.data.diagnostics.services.ServiceStatus.RESTRICTED ->
            R.string.services_status_restricted
        com.justnpcx.starveil.core.data.diagnostics.services.ServiceStatus.BLOCKED ->
            R.string.services_status_blocked
        com.justnpcx.starveil.core.data.diagnostics.services.ServiceStatus.TIMEOUT ->
            R.string.services_status_timeout
        com.justnpcx.starveil.core.data.diagnostics.services.ServiceStatus.FAILED ->
            R.string.services_status_failed
        com.justnpcx.starveil.core.data.diagnostics.services.ServiceStatus.UNSUPPORTED_REGION ->
            R.string.services_status_region
        com.justnpcx.starveil.core.data.diagnostics.services.ServiceStatus.DISALLOWED_ISP ->
            R.string.services_status_vpn
        com.justnpcx.starveil.core.data.diagnostics.services.ServiceStatus.UNAVAILABLE ->
            R.string.services_status_unavailable
    },
)

@Composable
private fun chainStatusText(status: NodeStatus, viaFront: Boolean): String = stringResource(
    when {
        status == NodeStatus.UNTESTED -> R.string.chain_diagnostic_untested
        status == NodeStatus.DOWN && viaFront -> R.string.chain_diagnostic_exit_down
        status == NodeStatus.DOWN -> R.string.chain_diagnostic_down
        viaFront -> R.string.chain_diagnostic_exit_up
        else -> R.string.chain_diagnostic_up
    },
)

/** "No self-check has run yet", or when the last one ran and what it found. */
@Composable
private fun leakCheckSummary(record: LeakCheckRecord): String =
    if (record.checkedAtEpochMs <= 0L) {
        stringResource(R.string.leak_check_never)
    } else {
        val when_ = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
            .format(Date(record.checkedAtEpochMs))
        stringResource(
            if (record.leaking) R.string.leak_check_leaking else R.string.leak_check_clean,
            when_,
        )
    }

/** The DNS summary line: one number, the budget, and how many samples. */
@Composable
private fun dnsStatusLine(stats: DnsSnapshot): String = when {
    stats.samples == 0 -> stringResource(R.string.settings_dns_metrics_empty)
    stats.p50Ms <= DNS_TARGET_MS -> stringResource(R.string.settings_dns_log_ok, stats.p50Ms, stats.samples)
    else -> stringResource(R.string.settings_dns_log_slow, stats.p50Ms, stats.samples)
}

/** The self-check's budget, in milliseconds. */
private const val DNS_TARGET_MS = 30L

/** Slow tick for the DNS card: the ring only moves when a name is resolved. */
private const val DNS_STATS_REFRESH_MS = 2_000L

/** The system screen a remedy opens, or null when it has none. */
private fun systemIntentFor(remedyId: String): Intent? = when (remedyId) {
    "open-date-settings" -> Intent(android.provider.Settings.ACTION_DATE_SETTINGS)
    "open-vpn-settings" -> Intent(android.provider.Settings.ACTION_VPN_SETTINGS)
    "open-network-settings" -> Intent(android.provider.Settings.ACTION_WIRELESS_SETTINGS)
    "open-battery-settings" ->
        Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    else -> null
}
