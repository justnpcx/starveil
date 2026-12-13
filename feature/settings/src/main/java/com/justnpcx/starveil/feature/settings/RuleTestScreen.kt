package com.justnpcx.starveil.feature.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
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
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.clickable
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
import com.justnpcx.starveil.core.ui.components.StarveilChip
import com.justnpcx.starveil.core.ui.components.StarveilDivider
import com.justnpcx.starveil.core.ui.components.StarveilIconAction
import com.justnpcx.starveil.core.ui.components.StarveilSwitch
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.components.StarveilTextField
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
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
        _doctor.value = current.copy(fixing = true, fix = null)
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
            _doctor.value = scan().copy(fixing = false, fix = outcome)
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
        ) + environment.scan()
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
@Composable
fun RuleTestScreen(
    onRunLeakCheck: () -> Unit,
    onOpenDnsLog: () -> Unit,
    viewModel: RuleTestViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val diagnostics by viewModel.diagnostics.collectAsStateWithLifecycle()
    val doctor by viewModel.doctor.collectAsStateWithLifecycle()
    val services by viewModel.services.collectAsStateWithLifecycle()
    val tunnelUp by viewModel.tunnelUp.collectAsStateWithLifecycle()
    val chain by viewModel.chain.collectAsStateWithLifecycle()
    val hits by viewModel.ruleHitsState.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var findingsExpanded by remember { mutableStateOf(false) }
    val context = LocalContext.current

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
                bottom = StarveilSpacing.navContentInset,
            ),
    ) {
        // ---- Rule test -----------------------------------------------------
        // First card on the page, and the input is the first thing in it: this
        // is what the page is for, and it used to sit third behind two cards.
        StarveilCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(StarveilSpacing.lg)) {
                Text(
                    text = stringResource(R.string.diagnostics_card_check_title),
                    style = StarveilType.headline,
                    color = StarveilColors.ink,
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                Text(
                    text = stringResource(R.string.rule_test_intro),
                    style = StarveilType.label,
                    color = StarveilColors.ink2,
                )
                // Said before the answer, not after it: a result that quietly
                // ignored the user's own rules would be worse than no result.
                Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                Text(
                    text = stringResource(R.string.rule_test_scope),
                    style = StarveilType.tech,
                    color = StarveilColors.ink3,
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
                ) {
                    StarveilTextField(
                        value = query,
                        onValueChange = {
                            query = it
                            viewModel.test(it)
                        },
                        label = stringResource(R.string.rule_test_field),
                        supportingText = stringResource(R.string.rule_test_hint),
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
                // Three addresses to try, so the page can be understood without
                // typing anything. The row scrolls rather than wraps: inside a
                // card the third chip no longer fits, and "youtube. / com" on
                // two lines reads as a broken chip.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
                ) {
                    Text(
                        text = stringResource(R.string.rule_test_try),
                        style = StarveilType.label,
                        color = StarveilColors.ink2,
                    )
                    EXAMPLE_DOMAINS.forEach { domain ->
                        StarveilChip(
                            label = domain,
                            selected = false,
                            onClick = {
                                query = domain
                                viewModel.test(domain)
                            },
                        )
                    }
                }
            }
            StarveilDivider(startInset = StarveilSpacing.lg)
            ResultArea(
                state = state,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 148.dp)
                    .padding(StarveilSpacing.lg),
            )
        }
        Spacer(modifier = Modifier.height(StarveilSpacing.md))

        // ---- Doctor --------------------------------------------------------
        StarveilCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(StarveilSpacing.lg)) {
                Text(
                    text = stringResource(R.string.doctor_title),
                    style = StarveilType.headline,
                    color = StarveilColors.ink,
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                Text(
                    text = stringResource(R.string.doctor_body),
                    style = StarveilType.label,
                    color = StarveilColors.ink2,
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                StarveilButton(
                    text = stringResource(
                        if (doctor.running) R.string.doctor_running else R.string.doctor_run,
                    ),
                    enabled = !doctor.running,
                    onClick = viewModel::runDoctor,
                )
                if (doctor.ran && !doctor.running) {
                    Spacer(modifier = Modifier.height(StarveilSpacing.md))
                    if (doctor.findings.isEmpty()) {
                        Text(
                            text = stringResource(R.string.doctor_clean),
                            style = StarveilType.label,
                            color = StarveilColors.ok,
                        )
                    } else {
                        val visibleFindings = if (findingsExpanded) {
                            doctor.findings
                        } else {
                            doctor.findings.take(3)
                        }
                        for (finding in visibleFindings) {
                            Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = finding.severity.name,
                                    style = StarveilType.techSmall,
                                    color = when (finding.severity) {
                                        com.justnpcx.starveil.core.data.diagnostics.doctor.Severity.CRITICAL ->
                                            StarveilColors.err
                                        com.justnpcx.starveil.core.data.diagnostics.doctor.Severity.WARNING ->
                                            StarveilColors.warn
                                        else -> StarveilColors.ink3
                                    },
                                )
                                Spacer(modifier = Modifier.width(StarveilSpacing.sm))
                                Text(
                                    text = finding.title,
                                    style = StarveilType.headline,
                                    color = StarveilColors.ink,
                                )
                            }
                            Text(
                                text = finding.cause,
                                style = StarveilType.label,
                                color = StarveilColors.ink2,
                            )
                            // A system remedy is a link the user follows, never
                            // something the app does for them.
                            val remedy = finding.remedyId?.let { id ->
                                com.justnpcx.starveil.core.data.diagnostics.probes.ProbeFindings.REMEDIES
                                    .firstOrNull { it.id == id }
                            }
                            val intent = remedy?.let {
                                if (it.kind == com.justnpcx.starveil.core.data.diagnostics.doctor.RemedyKind.SYSTEM) {
                                    systemIntentFor(it.id)
                                } else {
                                    null
                                }
                            }
                            if (remedy != null && intent != null) {
                                Text(
                                    text = remedy.title,
                                    style = StarveilType.label,
                                    color = StarveilColors.accent,
                                    modifier = Modifier
                                        .padding(top = StarveilSpacing.xs)
                                        .clip(RoundedCornerShape(StarveilSpacing.xs))
                                        .clickable {
                                            context.startActivity(
                                                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                            )
                                        }
                                        .padding(vertical = StarveilSpacing.xs),
                                )
                            } else if (
                                remedy != null &&
                                remedy.kind ==
                                com.justnpcx.starveil.core.data.diagnostics.doctor.RemedyKind.MANUAL
                            ) {
                                // Advice is not a link, but it is still the
                                // answer: hiding it left a finding with no way
                                // out at all.
                                Text(
                                    text = remedy.title,
                                    style = StarveilType.label,
                                    color = StarveilColors.ink2,
                                    modifier = Modifier.padding(top = StarveilSpacing.xs),
                                )
                            }
                        }
                    }
                    if (doctor.findings.size > 3) {
                        Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                        Text(
                            text = stringResource(
                                if (findingsExpanded) {
                                    R.string.doctor_findings_fewer
                                } else {
                                    R.string.doctor_findings_more
                                },
                                doctor.findings.size,
                            ),
                            style = StarveilType.label,
                            color = StarveilColors.accent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(StarveilSpacing.xs))
                                .clickable(role = Role.Button) {
                                    findingsExpanded = !findingsExpanded
                                }
                                .padding(vertical = StarveilSpacing.xs),
                        )
                    }
                    if (doctor.autoFixes > 0) {
                        Spacer(modifier = Modifier.height(StarveilSpacing.md))
                        StarveilButton(
                            text = stringResource(
                                if (doctor.fixing) R.string.doctor_fixing else R.string.doctor_fix,
                            ),
                            enabled = !doctor.fixing,
                            onClick = viewModel::fixEverything,
                        )
                    }
                    doctor.fix?.let { outcome ->
                        Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                        Text(
                            text = stringResource(
                                if (outcome.verified) R.string.doctor_fixed else R.string.doctor_fix_broken,
                                outcome.applied,
                            ),
                            style = StarveilType.label,
                            color = if (outcome.verified) StarveilColors.ok else StarveilColors.warn,
                        )
                    }
                    // The report is the artefact a bug report needs. It is
                    // rendered by the view model, already stripped of this
                    // device's node addresses and credentials.
                    doctor.report?.let { report ->
                        Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                        // The confirmation is the icon turning into a check for
                        // 1.5s, the same grammar as every other copy action.
                        var copied by remember { mutableStateOf(false) }
                        LaunchedEffect(copied) {
                            if (copied) {
                                kotlinx.coroutines.delay(1_500)
                                copied = false
                            }
                        }
                        Row(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(StarveilSpacing.xs))
                                .clickable(role = Role.Button) {
                                    context.getSystemService(ClipboardManager::class.java)
                                        ?.setPrimaryClip(ClipData.newPlainText("Starveil", report))
                                    copied = true
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(
                                    if (copied) R.string.doctor_copied else R.string.doctor_copy_report,
                                ),
                                style = StarveilType.label,
                                color = if (copied) StarveilColors.ok else StarveilColors.accent,
                            )
                            if (copied) {
                                Spacer(modifier = Modifier.width(StarveilSpacing.xs))
                                Icon(
                                    imageVector = StarveilIcons.Check,
                                    contentDescription = null,
                                    tint = StarveilColors.ok,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            }
            // The three facts that used to live in a second "self-check"
            // card: they answer the same question the doctor does, so they
            // belong in the doctor's card.
            StarveilDivider(startInset = StarveilSpacing.lg)
            Row(
                modifier = Modifier.padding(
                    start = StarveilSpacing.lg,
                    end = StarveilSpacing.lg,
                    top = StarveilSpacing.md,
                    bottom = StarveilSpacing.md,
                ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = leakCheckSummary(diagnostics.lastLeakCheck),
                    style = StarveilType.label,
                    color = StarveilColors.ink2,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(StarveilSpacing.md))
                Text(
                    text = stringResource(R.string.leak_check_run),
                    style = StarveilType.label,
                    color = StarveilColors.accent,
                    modifier = Modifier
                        .clickable(role = Role.Button, onClick = onRunLeakCheck)
                        .padding(vertical = StarveilSpacing.xs),
                )
            }
            chain?.let { diagnostic ->
                Text(
                    text = stringResource(
                        R.string.chain_diagnostic_line,
                        diagnostic.frontName,
                        chainStatusText(diagnostic.frontStatus, viaFront = false),
                        diagnostic.exitName,
                        chainStatusText(diagnostic.exitStatus, viaFront = true),
                    ),
                    style = StarveilType.label,
                    color = if (diagnostic.frontStatus == NodeStatus.DOWN || diagnostic.exitStatus == NodeStatus.DOWN) {
                        StarveilColors.errText
                    } else {
                        StarveilColors.ink2
                    },
                    modifier = Modifier.padding(
                        start = StarveilSpacing.lg,
                        end = StarveilSpacing.lg,
                        bottom = StarveilSpacing.md,
                    ),
                )
            }
            // The exit probe's own last failure. The ring has it too, but this
            // is the page someone opens when the dashboard shows a hole.
            diagnostics.exitProbeFailure?.let { failure ->
                Text(
                    text = stringResource(
                        R.string.diagnostics_exit_probe_failed,
                        failure.endpoint,
                        failure.reason,
                    ),
                    style = StarveilType.tech,
                    color = StarveilColors.errText,
                    modifier = Modifier.padding(
                        start = StarveilSpacing.lg,
                        end = StarveilSpacing.lg,
                        bottom = StarveilSpacing.md,
                    ),
                )
            }
        }

        Spacer(modifier = Modifier.height(StarveilSpacing.md))

        // ---- Services ------------------------------------------------------
        StarveilCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(StarveilSpacing.lg)) {
                Text(
                    text = stringResource(R.string.services_title),
                    style = StarveilType.headline,
                    color = StarveilColors.ink,
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                Text(
                    text = stringResource(R.string.services_body),
                    style = StarveilType.label,
                    color = StarveilColors.ink2,
                )
                if (!tunnelUp) {
                    Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                    Text(
                        text = stringResource(R.string.services_disconnected),
                        style = StarveilType.label,
                        color = StarveilColors.warn,
                    )
                }
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                StarveilButton(
                    text = stringResource(
                        if (services.running) R.string.services_running else R.string.services_run,
                    ),
                    enabled = tunnelUp && !services.running,
                    onClick = viewModel::runServiceCheck,
                )
                for (result in services.results) {
                    Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = result.service.label,
                            style = StarveilType.headline,
                            color = StarveilColors.ink,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = serviceStatusLabel(result.status),
                            style = StarveilType.techSmall,
                            color = when (result.status) {
                                com.justnpcx.starveil.core.data.diagnostics.services.ServiceStatus.AVAILABLE ->
                                    StarveilColors.ok
                                com.justnpcx.starveil.core.data.diagnostics.services.ServiceStatus.RESTRICTED ->
                                    StarveilColors.warn
                                else -> StarveilColors.err
                            },
                        )
                        Spacer(modifier = Modifier.width(StarveilSpacing.sm))
                        Text(
                            text = result.latencyMs.toString() + " ms",
                            style = StarveilType.techSmall,
                            color = StarveilColors.ink3,
                        )
                    }
                }
                if (services.results.isNotEmpty() && services.checkedAtMs > 0L) {
                    Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                    Text(
                        text = stringResource(
                            R.string.services_checked_at,
                            java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
                                .format(java.util.Date(services.checkedAtMs)),
                        ),
                        style = StarveilType.tech,
                        color = StarveilColors.ink3,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(StarveilSpacing.md))

        // ---- Rule hits -----------------------------------------------------
        RuleHitsCard(state = hits, onReset = viewModel::resetHits)

        Spacer(modifier = Modifier.height(StarveilSpacing.md))

        // ---- DNS -----------------------------------------------------------
        StarveilCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(StarveilSpacing.lg)) {
                Text(
                    text = stringResource(R.string.diagnostics_card_dns_title),
                    style = StarveilType.headline,
                    color = StarveilColors.ink,
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                Text(
                    text = stringResource(R.string.settings_dns_metrics_desc),
                    style = StarveilType.label,
                    color = StarveilColors.ink2,
                )
            }
            StarveilDivider(startInset = StarveilSpacing.lg)
            // The sampling switch lives on the settings page now; this card is
            // one row that opens the log.
                // One line of state, not the telemetry: the numbers are one tap
                // away, with the per-query log beside them.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button, onClick = onOpenDnsLog)
                        .padding(
                            start = StarveilSpacing.lg,
                            end = StarveilSpacing.lg,
                            top = StarveilSpacing.md,
                            bottom = StarveilSpacing.md,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_dns_log_title),
                            style = StarveilType.body,
                            color = StarveilColors.ink,
                        )
                        Text(
                            text = dnsStatusLine(diagnostics.dnsStats),
                            style = StarveilType.label,
                            color = StarveilColors.ink2,
                        )
                    }
                    Spacer(modifier = Modifier.width(StarveilSpacing.sm))
                    Icon(
                        imageVector = StarveilIcons.Chevron,
                        contentDescription = null,
                        tint = StarveilColors.ink2,
                        modifier = Modifier.size(18.dp),
                    )
                }
        }
    }
}

/**
 * Which rules actually matched, and which never did.
 *
 * "Never matched" is the reason this card exists: a rule set that is in force
 * and has not caught anything in a week is either redundant or wrong, and
 * nothing else on the page can say so. The window is stated rather than implied
 * — a count without its start is not a fact about anything.
 */
@Composable
private fun RuleHitsCard(state: RuleHitsState, onReset: () -> Unit) {
    var confirmReset by remember { mutableStateOf(false) }
    var hitsExpanded by remember { mutableStateOf(false) }

    StarveilCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(
                start = StarveilSpacing.lg,
                end = StarveilSpacing.md,
                top = StarveilSpacing.lg,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.diagnostics_hits_title),
                style = StarveilType.headline,
                color = StarveilColors.ink,
                modifier = Modifier.weight(1f),
            )
            if (state.hits.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.diagnostics_hits_reset),
                    style = StarveilType.label,
                    color = StarveilColors.accent,
                    modifier = Modifier
                        .clickable(role = Role.Button, onClick = { confirmReset = true })
                        .padding(horizontal = StarveilSpacing.sm, vertical = StarveilSpacing.xs),
                )
            }
        }
        Column(
            modifier = Modifier.padding(
                start = StarveilSpacing.lg,
                end = StarveilSpacing.lg,
                top = StarveilSpacing.xs,
                bottom = StarveilSpacing.md,
            ),
        ) {
            Text(
                text = stringResource(R.string.diagnostics_hits_scope),
                style = StarveilType.label,
                color = StarveilColors.ink3,
            )
            state.windowStart?.let { start ->
                Text(
                    text = stringResource(R.string.diagnostics_hits_since, windowLabel(start)),
                    style = StarveilType.tech,
                    color = StarveilColors.ink3,
                )
            }
        }

        StarveilDivider(startInset = StarveilSpacing.lg)
        Column(
            modifier = Modifier.padding(
                start = StarveilSpacing.lg,
                end = StarveilSpacing.lg,
                top = StarveilSpacing.md,
                bottom = StarveilSpacing.md,
            ),
            verticalArrangement = Arrangement.spacedBy(StarveilSpacing.xs),
        ) {
            Text(
                text = stringResource(R.string.diagnostics_hits_top_title),
                style = StarveilType.label,
                color = StarveilColors.ink2,
            )
            if (state.top.isEmpty()) {
                Text(
                    text = stringResource(R.string.diagnostics_hits_top_empty),
                    style = StarveilType.label,
                    color = StarveilColors.ink3,
                )
            } else {
                state.top.forEach { hit ->
                    Text(
                        // Raw kernel text on purpose: this list must be able to
                        // show a count whose rule no longer exists.
                        text = stringResource(
                            R.string.diagnostics_hits_row,
                            hit.ruleText,
                            hit.outbound,
                            hit.count,
                        ),
                        style = StarveilType.tech,
                        color = StarveilColors.ink,
                    )
                }
            }
        }

        StarveilDivider(startInset = StarveilSpacing.lg)
        // The long tail — rules in force that never matched, and counts whose
        // rule is gone — is one tap away. A page that lists everything is a
        // page nobody reads to the end.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button) { hitsExpanded = !hitsExpanded }
                .padding(
                    start = StarveilSpacing.lg,
                    end = StarveilSpacing.lg,
                    top = StarveilSpacing.md,
                    bottom = StarveilSpacing.md,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(
                    if (hitsExpanded) {
                        R.string.diagnostics_hits_less
                    } else {
                        R.string.diagnostics_hits_more
                    },
                    state.zeroHit.size + state.unmapped.size,
                ),
                style = StarveilType.label,
                color = StarveilColors.ink2,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = StarveilIcons.Chevron,
                contentDescription = null,
                tint = StarveilColors.ink3,
                modifier = Modifier.size(16.dp),
            )
        }
        if (hitsExpanded) {
        Column(
            modifier = Modifier.padding(
                start = StarveilSpacing.lg,
                end = StarveilSpacing.lg,
                top = StarveilSpacing.md,
                bottom = StarveilSpacing.md,
            ),
            verticalArrangement = Arrangement.spacedBy(StarveilSpacing.xs),
        ) {
            Text(
                text = stringResource(R.string.diagnostics_hits_zero_title),
                style = StarveilType.label,
                color = StarveilColors.ink2,
            )
            if (state.zeroHit.isEmpty()) {
                Text(
                    text = stringResource(R.string.diagnostics_hits_zero_empty),
                    style = StarveilType.label,
                    color = StarveilColors.ink3,
                )
            } else {
                state.zeroHit.forEach { label ->
                    Text(
                        text = label,
                        style = StarveilType.tech,
                        color = StarveilColors.ink3,
                    )
                }
            }
            if (state.unmapped.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.diagnostics_hits_unmapped_title),
                    style = StarveilType.label,
                    color = StarveilColors.ink2,
                    modifier = Modifier.padding(top = StarveilSpacing.sm),
                )
                state.unmapped.forEach { hit ->
                    Text(
                        text = stringResource(
                            R.string.diagnostics_hits_row,
                            hit.ruleText,
                            hit.outbound,
                            hit.count,
                        ),
                        style = StarveilType.tech,
                        color = StarveilColors.ink3,
                    )
                }
            }
        }
        }
    }

    if (confirmReset) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text(stringResource(R.string.diagnostics_hits_reset_confirm_title)) },
            text = { Text(stringResource(R.string.diagnostics_hits_reset_confirm_body)) },
            confirmButton = {
                Text(
                    text = stringResource(R.string.diagnostics_hits_reset),
                    style = StarveilType.label,
                    color = StarveilColors.accent,
                    modifier = Modifier
                        .clickable(role = Role.Button) {
                            confirmReset = false
                            onReset()
                        }
                        .padding(horizontal = StarveilSpacing.sm, vertical = StarveilSpacing.xs),
                )
            },
            dismissButton = {
                Text(
                    text = stringResource(R.string.settings_cancel),
                    style = StarveilType.label,
                    color = StarveilColors.ink2,
                    modifier = Modifier
                        .clickable(role = Role.Button) { confirmReset = false }
                        .padding(horizontal = StarveilSpacing.sm, vertical = StarveilSpacing.xs),
                )
            },
        )
    }
}

/** The window start, in the user's own clock format. */
private fun windowLabel(atMs: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(atMs))

/** The verdict, or the sentence that says where it will appear. */
@Composable
private fun ResultArea(state: RuleTestUiState, modifier: Modifier = Modifier) {
    when (state) {
        RuleTestUiState.Loading -> Placeholder(
            text = stringResource(R.string.rule_test_loading),
            modifier = modifier,
        )

        is RuleTestUiState.Failed -> Placeholder(
            text = stringResource(R.string.rule_test_failed, state.message),
            modifier = modifier,
            error = true,
        )

        is RuleTestUiState.Ready -> when {
            // No sets on this device: every answer would be "final", which
            // reads like "no rule matched" when the truth is "there are no
            // rules to match". Say which it is.
            state.tags.isEmpty() -> Placeholder(
                text = stringResource(R.string.rule_test_no_sets),
                modifier = modifier,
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
                StarveilDivider(startInset = 0.dp)
                ResultLine(stringResource(R.string.rule_test_reason), reasonText(state.result.reason))
                StarveilDivider(startInset = 0.dp)
                ResultLine(
                    stringResource(R.string.rule_test_sets_label),
                    state.tags.joinToString(", "),
                )
            }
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
            style = StarveilType.label,
            color = if (error) StarveilColors.errText else StarveilColors.ink2,
        )
    }
}

/** The verdict in colour: direct is healthy, block is a failure, proxy is the accent. */
@Composable
private fun outcomeColour(outbound: String): Color = when (outbound) {
    "reject" -> StarveilColors.err
    "direct" -> StarveilColors.ok
    else -> StarveilColors.accent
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
        Text(text = label, style = StarveilType.label, color = StarveilColors.ink2)
        Text(text = value, style = StarveilType.body, color = StarveilColors.ink)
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
