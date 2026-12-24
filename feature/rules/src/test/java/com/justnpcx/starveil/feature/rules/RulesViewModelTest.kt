package com.justnpcx.starveil.feature.rules

import com.justnpcx.starveil.core.data.repository.RuleRepository
import com.justnpcx.starveil.core.data.repository.SiteLockRepository
import com.justnpcx.starveil.core.data.dao.SiteLockDao
import com.justnpcx.starveil.core.data.entity.SiteLockEntity
import com.justnpcx.starveil.core.model.SiteLock
import com.justnpcx.starveil.core.kernel.FlowLog
import com.justnpcx.starveil.core.model.AppRoute
import com.justnpcx.starveil.core.model.FlowRecord
import com.justnpcx.starveil.core.model.LeakCheckRecord
import com.justnpcx.starveil.core.model.MatcherKind
import com.justnpcx.starveil.core.model.Rule
import com.justnpcx.starveil.core.model.RuleAction
import com.justnpcx.starveil.core.model.RuleMatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import com.justnpcx.starveil.core.data.preferences.ConnectionTarget
import com.justnpcx.starveil.core.data.preferences.PreferencesRepository
import com.justnpcx.starveil.core.data.ruleset.MainlandRuleSetStore
import com.justnpcx.starveil.core.data.ruleset.RulePackFailure
import com.justnpcx.starveil.core.data.ruleset.RulePackStore
import com.justnpcx.starveil.core.data.ruleset.RuleSetFailure
import com.justnpcx.starveil.core.model.InstalledRulePack
import com.justnpcx.starveil.core.model.KillSwitchMode
import kotlinx.coroutines.flow.StateFlow
import com.justnpcx.starveil.core.model.RoutePreset
import com.justnpcx.starveil.core.model.Scene
import com.justnpcx.starveil.core.ui.snackbar.UndoBus
import com.justnpcx.starveil.core.ui.snackbar.UndoRequest

/**
 * The rule list. Order is the routing decision — the first match wins — so
 * these cover the ordering behaviour as much as the CRUD.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RulesViewModelTest {

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `add appends after the last rule`() = runBlocking {
        val repository = FakeRules()
        val viewModel = RulesViewModel(repository, FakeFlowLog(), FakePreferences(), NoRuleSets, NoRulePacks, NoRuleSetUpdates, NoRuleHits, RecordingUndo(), SiteLockRepository(NoSiteLocks))
        val job = launch { viewModel.uiState.collect {} }

        viewModel.add(MatcherKind.DOMAIN_SUFFIX, "example.com", RuleAction.DIRECT)
        yield()
        viewModel.add(MatcherKind.IP_CIDR, "10.0.0.0/8", RuleAction.BLOCK)
        yield()

        assertEquals(listOf(0, 1), repository.ordered().map { it.order })
        assertEquals(
            RuleMatcher(MatcherKind.DOMAIN_SUFFIX, "example.com"),
            repository.ordered()[0].matcher,
        )
        assertEquals(RuleAction.BLOCK, repository.ordered()[1].action)
        job.cancel()
    }

    @Test
    fun `subscribing to a pack is a preference change and shows in force`() = runBlocking {
        val preferences = FakePreferences()
        val viewModel = RulesViewModel(FakeRules(), FakeFlowLog(), preferences, NoRuleSets, NoRulePacks, NoRuleSetUpdates, NoRuleHits, RecordingUndo(), SiteLockRepository(NoSiteLocks))
        val job = launch { viewModel.uiState.collect {} }

        viewModel.setPackSubscribed("ads-enhanced", subscribed = true)
        yield()

        assertEquals(setOf("ads-enhanced"), viewModel.uiState.value.subscribedPacks)
        // The count the page shows includes it, so "N in force" cannot disagree
        // with the switch that was just turned on.
        assertEquals(1, viewModel.uiState.value.effectiveRuleCount - viewModel.uiState.value.presetRules.size)

        viewModel.setPackSubscribed("ads-enhanced", subscribed = false)
        yield()
        assertTrue(viewModel.uiState.value.subscribedPacks.isEmpty())
        job.cancel()
    }

    @Test
    fun `per-app routes are counted with the user's rules`() = runBlocking {
        val preferences = FakePreferences(
            perApp = mapOf(
                "com.example.a" to AppRoute.Direct,
                "com.example.b" to AppRoute.Direct,
            ),
        )
        val viewModel = RulesViewModel(
            FakeRules(), FakeFlowLog(), preferences, NoRuleSets, NoRulePacks,
            NoRuleSetUpdates, NoRuleHits, RecordingUndo(), SiteLockRepository(NoSiteLocks),
        )
        val job = launch { viewModel.uiState.collect {} }
        yield()

        assertEquals(2, viewModel.uiState.value.perAppRoutes)
        // The page's count must include them: the config emits one rule each.
        assertEquals(
            2,
            viewModel.uiState.value.effectiveRuleCount - viewModel.uiState.value.presetRules.size,
        )
        job.cancel()
    }

    @Test
    fun `breakdown lists five categories and counted items match the subline`() {
        val state = RulesUiState(
            preset = RoutePreset.BYPASS_MAINLAND,
            blockAds = true,
            subscribedPacks = setOf("ads-enhanced", "streaming", "unknown-pack"),
            rulePackFailure = RulePackFailure("ads-enhanced", RuleSetFailure.Reason.HASH_MISMATCH),
            siteLocks = listOf(
                SiteLock(id = 1L, domains = listOf("example.com"), nodeName = "HK", nodeServer = "a", nodePort = 443),
            ),
            rules = listOf(
                Rule(id = 1L, matcher = RuleMatcher(MatcherKind.DOMAIN, "on.example"), action = RuleAction.DIRECT, order = 0, enabled = true),
                Rule(id = 2L, matcher = RuleMatcher(MatcherKind.DOMAIN, "off.example"), action = RuleAction.PROXY, order = 1, enabled = false),
            ),
            perAppRoutes = 2,
            perAppRouteApps = listOf("com.a", "com.b"),
        )
        val breakdown = state.breakdown()
        // Five categories: presets, counted packs, site locks, enabled rules, per-app.
        assertEquals(listOf(PresetRule.ADS, PresetRule.LAN_DIRECT, PresetRule.DOMESTIC_NAMES, PresetRule.DOMESTIC_ADDRESSES), breakdown.presetRules)
        assertEquals(listOf("streaming", "unknown-pack"), breakdown.packsCounted)
        assertEquals(listOf("ads-enhanced"), breakdown.packsNotCounted)
        assertEquals(1, breakdown.siteLocks.size)
        assertEquals(listOf("on.example"), breakdown.enabledRules.map { it.matcher.value })
        assertEquals(listOf("off.example"), breakdown.disabledRules.map { it.matcher.value })
        assertEquals(listOf("com.a", "com.b"), breakdown.perAppApps)
        // Counted items add up to the subline numbers, and to effectiveRuleCount.
        val countedLines = breakdown.presetRules.size + breakdown.packsCounted.size +
            breakdown.siteLocks.size + breakdown.enabledRules.size + breakdown.perAppApps.size
        assertEquals(breakdown.systemCount, 4 + 2 + 1)
        assertEquals(breakdown.userCount, 1 + 2)
        assertEquals(breakdown.totalCount, countedLines)
        assertEquals(state.effectiveRuleCount, breakdown.totalCount)
    }

    @Test
    fun `site locks and failed packs feed effectiveRuleCount from the same state`() = runBlocking {
        val locks = FakeSiteLocks().apply {
            rows.value = listOf(
                SiteLockEntity(id = 1L, domains = "example.com", nodeName = "HK", nodeServer = "a", nodePort = 443),
            )
        }
        val packs = FakeRulePacks()
        val preferences = FakePreferences(perApp = mapOf("com.a" to AppRoute.Direct))
        val viewModel = RulesViewModel(
            FakeRules(), FakeFlowLog(), preferences, NoRuleSets, packs,
            NoRuleSetUpdates, NoRuleHits, RecordingUndo(), SiteLockRepository(locks),
        )
        val job = launch { viewModel.uiState.collect {} }
        viewModel.setPackSubscribed("ads-enhanced", subscribed = true)
        viewModel.setPackSubscribed("streaming", subscribed = true)
        yield()
        packs.failureState.value = RulePackFailure("ads-enhanced", RuleSetFailure.Reason.DOWNLOAD_FAILED)
        yield()

        val state = viewModel.uiState.value
        assertEquals(1, state.siteLocks.size)
        val breakdown = state.breakdown()
        assertEquals(1, breakdown.siteLocks.size)
        assertEquals(listOf("streaming"), breakdown.packsCounted)
        assertEquals(listOf("ads-enhanced"), breakdown.packsNotCounted)
        assertEquals(state.effectiveRuleCount, breakdown.totalCount)
        assertEquals(
            state.presetRules.size + 1 + 1 + 1,
            state.effectiveRuleCount,
        )
        job.cancel()
    }

    @Test
    fun `index right column and effective page read the same breakdown`() {
        val state = RulesUiState(
            preset = RoutePreset.BYPASS_MAINLAND,
            blockAds = true,
            subscribedPacks = setOf("ads-enhanced", "streaming"),
            rulePackFailure = RulePackFailure("ads-enhanced", RuleSetFailure.Reason.HASH_MISMATCH),
            siteLocks = listOf(
                SiteLock(id = 1L, domains = listOf("example.com"), nodeName = "HK", nodeServer = "a", nodePort = 443),
                SiteLock(id = 2L, domains = listOf("other.example"), nodeName = "JP", nodeServer = "b", nodePort = 443),
            ),
            rules = listOf(
                Rule(id = 1L, matcher = RuleMatcher(MatcherKind.DOMAIN, "on.example"), action = RuleAction.DIRECT, order = 0, enabled = true),
                Rule(id = 2L, matcher = RuleMatcher(MatcherKind.DOMAIN, "off.example"), action = RuleAction.PROXY, order = 1, enabled = false),
            ),
            perAppRoutes = 1,
            perAppRouteApps = listOf("com.a"),
        )
        val breakdown = state.breakdown()
        // The index right column uses these exact values.
        assertEquals(state.subscribedPacks.size, breakdown.packsCounted.size + breakdown.packsNotCounted.size)
        assertEquals(state.rules.size, breakdown.rules.size)
        assertEquals(state.siteLocks.size, breakdown.siteLocks.size)
        assertEquals(state.perAppRouteApps.size, breakdown.perAppApps.size)
        assertEquals(breakdown.totalCount, state.effectiveRuleCount)
        // Counted lines across the five categories add up to the index number.
        val countedLines = breakdown.presetRules.size + breakdown.packsCounted.size +
            breakdown.siteLocks.size + breakdown.enabledRules.size + breakdown.perAppApps.size
        assertEquals(breakdown.totalCount, countedLines)
    }

    @Test
    fun `move to top and bottom are one action and renumber`() = runBlocking {
        val repository = FakeRules().apply {
            seed(Rule(id = 1L, matcher = RuleMatcher(MatcherKind.DOMAIN, "a"), action = RuleAction.PROXY, order = 0))
            seed(Rule(id = 2L, matcher = RuleMatcher(MatcherKind.DOMAIN, "b"), action = RuleAction.PROXY, order = 1))
            seed(Rule(id = 3L, matcher = RuleMatcher(MatcherKind.DOMAIN, "c"), action = RuleAction.PROXY, order = 2))
        }
        val viewModel = RulesViewModel(repository, FakeFlowLog(), FakePreferences(), NoRuleSets, NoRulePacks, NoRuleSetUpdates, NoRuleHits, RecordingUndo(), SiteLockRepository(NoSiteLocks))
        val job = launch { viewModel.uiState.collect {} }
        yield()

        val last = repository.ordered().last()
        viewModel.moveToTop(last)
        yield()
        assertEquals(listOf("c", "a", "b"), repository.ordered().map { it.matcher.value })
        assertEquals(listOf(0, 1, 2), repository.ordered().map { it.order })

        val first = repository.ordered().first()
        viewModel.moveToBottom(first)
        yield()
        assertEquals(listOf("a", "b", "c"), repository.ordered().map { it.matcher.value })
        assertEquals(listOf(0, 1, 2), repository.ordered().map { it.order })
        job.cancel()
    }

    @Test
    fun `a blank value is not stored`() = runBlocking {
        val repository = FakeRules()
        val viewModel = RulesViewModel(repository, FakeFlowLog(), FakePreferences(), NoRuleSets, NoRulePacks, NoRuleSetUpdates, NoRuleHits, RecordingUndo(), SiteLockRepository(NoSiteLocks))
        val job = launch { viewModel.uiState.collect {} }

        viewModel.add(MatcherKind.DOMAIN, "   ", RuleAction.PROXY)
        yield()

        assertTrue(repository.ordered().isEmpty())
        job.cancel()
    }

    @Test
    fun `move renumbers so rules that shared an order still swap`() = runBlocking {
        // Both at order 0 — what rows added before ordering existed look like.
        // Swapping the two stored values would be a no-op here.
        val repository = FakeRules().apply {
            seed(Rule(id = 1L, matcher = RuleMatcher(MatcherKind.DOMAIN, "a"), action = RuleAction.PROXY, order = 0))
            seed(Rule(id = 2L, matcher = RuleMatcher(MatcherKind.DOMAIN, "b"), action = RuleAction.PROXY, order = 0))
        }
        val viewModel = RulesViewModel(repository, FakeFlowLog(), FakePreferences(), NoRuleSets, NoRulePacks, NoRuleSetUpdates, NoRuleHits, RecordingUndo(), SiteLockRepository(NoSiteLocks))
        val job = launch { viewModel.uiState.collect {} }
        yield()

        viewModel.move(repository.ordered().first { it.id == 2L }, up = true)
        yield()

        assertEquals(listOf(2L, 1L), repository.ordered().map { it.id })
        assertEquals(listOf(0, 1), repository.ordered().map { it.order })
        job.cancel()
    }

    @Test
    fun `setEnabled persists the flag`() = runBlocking {
        val repository = FakeRules().apply {
            seed(Rule(id = 1L, matcher = RuleMatcher(MatcherKind.DOMAIN, "a"), action = RuleAction.PROXY))
        }
        val viewModel = RulesViewModel(repository, FakeFlowLog(), FakePreferences(), NoRuleSets, NoRulePacks, NoRuleSetUpdates, NoRuleHits, RecordingUndo(), SiteLockRepository(NoSiteLocks))
        val job = launch { viewModel.uiState.collect {} }
        yield()

        viewModel.setEnabled(repository.ordered().first(), enabled = false)
        yield()

        assertEquals(false, repository.ordered().first().enabled)
        job.cancel()
    }

    @Test
    fun `delete removes the rule`() = runBlocking {
        val repository = FakeRules().apply {
            seed(Rule(id = 1L, matcher = RuleMatcher(MatcherKind.DOMAIN, "a"), action = RuleAction.PROXY))
        }
        val viewModel = RulesViewModel(repository, FakeFlowLog(), FakePreferences(), NoRuleSets, NoRulePacks, NoRuleSetUpdates, NoRuleHits, RecordingUndo(), SiteLockRepository(NoSiteLocks))
        val job = launch { viewModel.uiState.collect {} }
        yield()

        viewModel.delete(repository.ordered().first())
        yield()

        assertTrue(repository.ordered().isEmpty())
        job.cancel()
    }


    @Test
    fun `delete with undo restores the snapshot and wins over a later edit`() = runBlocking {
        val repository = FakeRules().apply {
            seed(Rule(id = 1L, matcher = RuleMatcher(MatcherKind.DOMAIN, "a.example"), action = RuleAction.PROXY, order = 0))
            seed(Rule(id = 2L, matcher = RuleMatcher(MatcherKind.DOMAIN, "b.example"), action = RuleAction.DIRECT, order = 1))
        }
        val undo = RecordingUndo()
        val viewModel = RulesViewModel(
            repository, FakeFlowLog(), FakePreferences(), NoRuleSets, NoRulePacks,
            NoRuleSetUpdates, NoRuleHits, undo, SiteLockRepository(NoSiteLocks),
        )
        val job = launch { viewModel.uiState.collect {} }
        yield()
        val rule = repository.getById(1L)!!

        viewModel.deleteWithUndo(rule)
        yield()
        assertTrue(repository.getById(1L) == null)
        assertEquals(R.string.rules_deleted, undo.request?.messageRes)
        assertEquals(listOf("a.example"), undo.request?.args)

        // Edited while the undo window is open: the snapshot wins.
        repository.upsert(rule.copy(action = RuleAction.DIRECT))
        undo.request!!.onUndo()
        yield()

        assertEquals(rule, repository.getById(1L))
        assertEquals(
            com.justnpcx.starveil.core.ui.R.string.core_undo_restored,
            undo.infoRequest?.messageRes,
        )
        job.cancel()
    }
}


/** Reactive, so the ViewModel sees its own writes — as it does against Room. */
internal class FakeRules : RuleRepository {

    private val state = MutableStateFlow<List<Rule>>(emptyList())
    private var nextId = 1L

    override fun observeAllOrdered(): Flow<List<Rule>> =
        state.map { rows -> rows.sortedWith(compareBy({ it.order }, { it.id })) }

    override suspend fun getById(id: Long): Rule? = state.value.firstOrNull { it.id == id }

    override suspend fun upsert(rule: Rule): Long {
        val id = if (rule.id == 0L) nextId++ else rule.id
        state.value = state.value.filterNot { it.id == id } + rule.copy(id = id)
        return id
    }

    override suspend fun deleteById(id: Long) {
        state.value = state.value.filterNot { it.id == id }
    }

    /** Seeds a row without going through upsert, to control the id. */
    fun seed(rule: Rule) {
        state.value = state.value + rule
    }

    fun ordered(): List<Rule> = state.value.sortedWith(compareBy({ it.order }, { it.id }))
}

internal class RecordingUndo : UndoBus {
    var request: UndoRequest? = null
        private set
    var infoRequest: UndoRequest? = null
        private set

    override fun show(messageRes: Int, args: List<Any>, onUndo: () -> Unit) {
        request = UndoRequest(messageRes = messageRes, args = args, onUndo = onUndo)
    }

    override fun showInfo(messageRes: Int, args: List<Any>) {
        infoRequest = UndoRequest(messageRes = messageRes, args = args, hasAction = false)
    }
}

/** The flow view is not what these tests are about; it only has to exist. */
internal class FakeFlowLog(records: List<FlowRecord> = emptyList()) : FlowLog {
    override val records: Flow<List<FlowRecord>> = flowOf(records)
}

private fun notUsed(): Nothing = throw NotImplementedError("not used by this test")


/**
 * Only [bypassMainland] is real; everything else is unreachable from this
 * ViewModel, so `notUsed()` is the honest implementation rather than a
 * plausible-looking default that nothing checks.
 */
internal class FakePreferences(
    initiallyBypass: Boolean = false,
    perApp: Map<String, AppRoute> = emptyMap(),
    subscribedPacks: Set<String> = emptySet(),
    private val routePresetValue: RoutePreset = RoutePreset.GLOBAL_PROXY,
) : PreferencesRepository {
    private val bypass = MutableStateFlow(initiallyBypass)

    override val bypassMainland: Flow<Boolean> = bypass
    override val routePreset: Flow<RoutePreset> = flowOf(routePresetValue)
    private val ads = MutableStateFlow(false)
    override val blockAds: Flow<Boolean> = ads
    private val packs = MutableStateFlow(subscribedPacks)
    override val subscribedRulePacks: Flow<Set<String>> = packs
    override val localApiEnabled: Flow<Boolean> = flowOf(false)
    override val dnsMetricsEnabled: Flow<Boolean> = flowOf(true)

    override val autoReconnect: Flow<Boolean> get() = notUsed()
    override val autoSwitchOnDrop: Flow<Boolean> get() = notUsed()
    override val killSwitchMode: Flow<KillSwitchMode> get() = notUsed()
    override val selectedProfileId: Flow<Long> get() = notUsed()
    override val selectedGroupId: Flow<Long> get() = notUsed()
    override val connectionTarget: Flow<ConnectionTarget> get() = notUsed()
    override val lastLeakCheck: Flow<LeakCheckRecord> get() = notUsed()
    override val scenes: Flow<List<Scene>> = flowOf(emptyList())
    override suspend fun setScenes(scenes: List<Scene>) { notUsed() }
    override val subscriptionViaProxy: Flow<Boolean> get() = flowOf(false)
    override suspend fun setSubscriptionViaProxy(enabled: Boolean) { notUsed() }
    override val ruleSetsCheckedAt: Flow<Long> get() = flowOf(0L)
    override suspend fun setRuleSetsCheckedAt(atEpochMs: Long) { /* no-op */ }
    override val manualPresetAt: Flow<Long> = flowOf(0L)
    override suspend fun recordManualPresetChange(atEpochMs: Long) { notUsed() }
    override val lastHealthProbeAt: Flow<Long> get() = flowOf(0L)
    override suspend fun recordHealthProbe(atEpochMs: Long) { notUsed() }
    override val subscriptionLastSuccessAt: Flow<Long> get() = notUsed()
    override val subscriptionLastFailureAt: Flow<Long> get() = notUsed()
    override val subscriptionLastError: Flow<String?> get() = notUsed()
    override val perAppRoutes: Flow<Map<String, AppRoute>> = flowOf(perApp)

    override suspend fun setBypassMainland(enabled: Boolean) { bypass.value = enabled }
    override suspend fun setRoutePreset(preset: RoutePreset) { notUsed() }
    override suspend fun setBlockAds(enabled: Boolean) { ads.value = enabled }
    override suspend fun setRulePackSubscribed(id: String, subscribed: Boolean) {
        packs.value = if (subscribed) packs.value + id else packs.value - id
    }
    override suspend fun setLocalApiEnabled(enabled: Boolean) { notUsed() }
    override suspend fun setDnsMetricsEnabled(enabled: Boolean) {}
    override suspend fun setAutoReconnect(enabled: Boolean) { notUsed() }
    override suspend fun setAutoSwitchOnDrop(enabled: Boolean) { notUsed() }
    override suspend fun setKillSwitchMode(mode: KillSwitchMode) { notUsed() }
    override suspend fun setPerAppRoutes(routes: Map<String, AppRoute>) { notUsed() }
    override suspend fun recordLeakCheck(record: LeakCheckRecord) { notUsed() }
    override suspend fun setSelectedProfileId(id: Long) { notUsed() }
    override suspend fun setSelectedGroupId(id: Long) { notUsed() }
    override suspend fun recordSubscriptionSuccess(atEpochMs: Long) { notUsed() }
    override suspend fun recordSubscriptionFailure(atEpochMs: Long, reason: String) { notUsed() }

    private fun notUsed(): Nothing = error("not used by RulesViewModel")
}


/** No rule sets: the preset is not in force in these tests. */
internal object NoRuleSets : MainlandRuleSetStore {
    override suspend fun ensure(): com.justnpcx.starveil.core.model.MainlandRuleSets? = null
    override suspend fun ensureAds(): String? = null
    override val failure: StateFlow<RuleSetFailure?> = MutableStateFlow(null)
}

/** No packs downloaded: these tests are about the subscription, not the files. */
internal object NoRulePacks : RulePackStore {
    override suspend fun ensure(ids: Set<String>) = emptyList<InstalledRulePack>()
    override val failure: StateFlow<RulePackFailure?> = MutableStateFlow(null)
}

/** No pipeline in a test that is about rules. */
internal object NoRuleSetUpdates : com.justnpcx.starveil.core.data.ruleset.RuleSetUpdates {
    override fun installedVersion() = null
    override suspend fun runNow() =
        com.justnpcx.starveil.core.data.ruleset.RuleSetUpdater.Result.Failed("test")
}


/** No counts in a test that is about rules. */
internal object NoRuleHits : com.justnpcx.starveil.core.data.repository.RuleHitRepository {
    override fun observeAll() = kotlinx.coroutines.flow.flowOf(emptyList<com.justnpcx.starveil.core.model.RuleHit>())
    override fun observeWindowStart() = kotlinx.coroutines.flow.flowOf<Long?>(null)
    override suspend fun record(deltas: List<com.justnpcx.starveil.core.model.RuleHitDelta>, atMs: Long) = Unit
    override suspend fun reset(atMs: Long) = Unit
    override suspend fun ensureWindow(atMs: Long) = Unit
}


/** Site locks with a mutable backing flow, so the ViewModel sees writes. */
internal class FakeSiteLocks : SiteLockDao {
    val rows = MutableStateFlow<List<SiteLockEntity>>(emptyList())

    override fun observeAll(): Flow<List<SiteLockEntity>> = rows

    override suspend fun all(): List<SiteLockEntity> = rows.value

    override suspend fun insert(lock: SiteLockEntity): Long {
        rows.value = rows.value + lock
        return lock.id
    }

    override suspend fun delete(id: Long) {
        rows.value = rows.value.filterNot { it.id == id }
    }

    override suspend fun update(id: Long, domains: String, name: String, server: String, port: Int) {
        rows.value = rows.value.map {
            if (it.id == id) it.copy(domains = domains, nodeName = name, nodeServer = server, nodePort = port) else it
        }
    }
}

internal object NoSiteLocks : SiteLockDao {
    override fun observeAll(): Flow<List<SiteLockEntity>> = flowOf(emptyList())

    override suspend fun all(): List<SiteLockEntity> = emptyList()

    override suspend fun insert(lock: SiteLockEntity): Long = 0L

    override suspend fun delete(id: Long) = Unit

    override suspend fun update(id: Long, domains: String, name: String, server: String, port: Int) = Unit
}

/** Packs with a failure the test can flip, so the count reacts to it. */
internal class FakeRulePacks : RulePackStore {
    val failureState = MutableStateFlow<RulePackFailure?>(null)
    override suspend fun ensure(ids: Set<String>) = emptyList<InstalledRulePack>()
    override val failure: StateFlow<RulePackFailure?> get() = failureState
}
