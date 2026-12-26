package com.justnpcx.starveil.feature.rules

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.data.dao.SiteLockDao
import com.justnpcx.starveil.core.data.entity.SiteLockEntity
import com.justnpcx.starveil.core.data.preferences.ConnectionTarget
import com.justnpcx.starveil.core.data.preferences.PreferencesRepository
import com.justnpcx.starveil.core.data.repository.GroupRepository
import com.justnpcx.starveil.core.data.repository.ProfileRepository
import com.justnpcx.starveil.core.data.repository.SiteLockRepository
import com.justnpcx.starveil.core.data.scene.SceneApplyState
import com.justnpcx.starveil.core.model.AppRoute
import com.justnpcx.starveil.core.model.FlowOutcome
import com.justnpcx.starveil.core.model.FlowRecord
import com.justnpcx.starveil.core.model.KillSwitchMode
import com.justnpcx.starveil.core.model.LeakCheckRecord
import com.justnpcx.starveil.core.model.MatcherKind
import com.justnpcx.starveil.core.model.NodeRegion
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.ProxyGroup
import com.justnpcx.starveil.core.model.RoutePreset
import com.justnpcx.starveil.core.model.Rule as RoutingRule
import com.justnpcx.starveil.core.model.RuleAction
import com.justnpcx.starveil.core.model.RuleMatcher
import com.justnpcx.starveil.core.model.Scene
import com.justnpcx.starveil.core.model.SubscriptionUserInfo
import com.justnpcx.starveil.core.ui.snackbar.UndoBus
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A (z45①): the secondary rules pages, the rule editor and the scenes page
 * start their first element 12dp below the title slot at 1.0/2.0; the rule
 * editor's own bar is the 52dp secondary bar.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SecondaryScaffoldRulesTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/evidence/1.0.15").apply { mkdirs() }
    }

    private fun capture(name: String) {
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val width = view.width.takeIf { it > 0 } ?: 1080
        val height = view.height.takeIf { it > 0 } ?: 2400
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File(outDir, "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun gap(message: String, actual: Float) {
        assertEquals(message, 12f, actual, 1f)
    }

    private val sampleRules = listOf(
        RoutingRule(
            id = 1L,
            matcher = RuleMatcher(MatcherKind.DOMAIN_SUFFIX, "example.com"),
            action = RuleAction.DIRECT,
            order = 0,
        ),
        RoutingRule(
            id = 2L,
            matcher = RuleMatcher(MatcherKind.DOMAIN_KEYWORD, "ads"),
            action = RuleAction.BLOCK,
            order = 1,
        ),
    )

    private val sampleFlow = listOf(
        FlowRecord("1", "direct.example", "direct.example", "geosite:cn", FlowOutcome.DIRECT, 1_700_000_000_000L),
    )

    private fun rulesVm(
        rules: List<RoutingRule> = sampleRules,
        flow: List<FlowRecord> = sampleFlow,
    ): RulesViewModel {
        val repo = FakeRules().apply { rules.forEach { seed(it) } }
        return RulesViewModel(
            repository = repo,
            flowLog = FakeFlowLog(flow),
            preferences = FakePreferences(),
            ruleSets = NoRuleSets,
            packStore = NoRulePacks,
            ruleSetUpdates = NoRuleSetUpdates,
            ruleHits = NoRuleHits,
            undo = RecordingUndo(),
            siteLockRepository = SiteLockRepository(FakeSiteLocks()),
        )
    }

    private fun siteLockVm(rows: List<SiteLockEntity>): SiteLockViewModel {
        val locks = FakeSiteLocks().apply { this.rows.value = rows }
        return SiteLockViewModel(
            locks = SiteLockRepository(locks),
            profiles = EmptyProfiles,
            reapplier = {},
        )
    }

    private fun scenesVm(scenes: List<Scene> = emptyList()): ScenesViewModel {
        val prefs = ScenesPrefs(scenes)
        return ScenesViewModel(
            preferences = prefs,
            profiles = EmptyProfiles,
            groups = EmptyGroups,
            applyState = SceneApplyState(),
            undo = object : UndoBus {
                override fun show(messageRes: Int, args: List<Any>, onUndo: () -> Unit) = Unit
            },
        )
    }

    @Test
    fun `secondary rules pages and scenes start 12dp below the title slot`() {
        val vm = rulesVm()
        val emptyVm = rulesVm(rules = emptyList(), flow = emptyList())
        val lockVm = siteLockVm(
            listOf(
                SiteLockEntity(
                    id = 1L,
                    domains = "claude.ai;chatgpt.com",
                    nodeName = "Test-Node-1",
                    nodeServer = "node.example",
                    nodePort = 443,
                ),
            ),
        )
        val emptyLockVm = siteLockVm(emptyList())
        val scenesEmpty = scenesVm()
        val scenesData = scenesVm(
            listOf(
                Scene(
                    id = 1L,
                    name = "Home",
                    trigger = com.justnpcx.starveil.core.model.SceneTrigger.Wifi(),
                    preset = RoutePreset.GLOBAL_PROXY,
                ),
            ),
        )
        var page by mutableIntStateOf(0)
        var scale by mutableFloatStateOf(1f)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(StarveilSpacing.secondaryTopBarHeight)
                                .testTag("title-slot"),
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            when (page) {
                                0 -> RulesEffectiveScreen(vm)
                                1 -> RulesCustomScreen(viewModel = vm)
                                2 -> RulesCustomScreen(viewModel = emptyVm)
                                3 -> RulesSiteLocksScreen(lockVm)
                                4 -> RulesSiteLocksScreen(emptyLockVm)
                                5 -> FlowScreen(vm)
                                6 -> FlowScreen(emptyVm)
                                7 -> ScenesScreen(viewModel = scenesEmpty)
                                8 -> ScenesScreen(viewModel = scenesData)
                                else -> ScenesScreen(draftName = "Home", viewModel = scenesEmpty)
                            }
                        }
                    }
                }
            }
        }
        val fixtures = listOf(
            Triple(0, "rules-effective", "effective-section"),
            Triple(1, "rules-custom-data", "rules-custom-first-card"),
            Triple(2, "rules-custom-empty", "rules-custom-first-card"),
            Triple(3, "rules-sitelocks-data", "sitelocks-card"),
            Triple(4, "rules-sitelocks-empty", "sitelocks-card"),
            Triple(5, "flow-data", "flow-search"),
            Triple(6, "flow-empty", "flow-search"),
        )
        for ((index, route, tag) in fixtures) {
            page = index
            for ((value, label) in listOf(1f to "1.0", 2f to "2.0")) {
                scale = value
                rule.waitForIdle()
                val title = rule.onNodeWithTag("title-slot").getUnclippedBoundsInRoot()
                val first = rule.onAllNodes(hasTestTag(tag))[0].getUnclippedBoundsInRoot()
                gap("$route title→first at $label", (first.top - title.bottom).value)
                capture("a-$route-$label-en-light")
                capture("rescan-route-$route-$label-en-light")
            }
        }
        for ((index, route) in listOf(7 to "scenes-empty", 8 to "scenes-data", 9 to "scenes-draft")) {
            page = index
            for ((value, label) in listOf(1f to "1.0", 2f to "2.0")) {
                scale = value
                rule.waitForIdle()
                val title = rule.onNodeWithTag("title-slot").getUnclippedBoundsInRoot()
                val permission = rule.onAllNodes(hasTestTag("scenes-permission-card"))
                    .fetchSemanticsNodes()
                val tag = if (permission.isNotEmpty()) "scenes-permission-card" else "scenes-group-header"
                val first = rule.onNodeWithTag(tag).getUnclippedBoundsInRoot()
                gap("$route title→first at $label", (first.top - title.bottom).value)
                capture("a-$route-$label-en-light")
                capture("rescan-route-$route-$label-en-light")
            }
        }
    }

    @Test
    fun `rule editor bar is 52dp and its first label starts 12dp below at 1_0 and 2_0`() {
        val vm = rulesVm()
        var editing by mutableIntStateOf(0)
        var scale by mutableFloatStateOf(1f)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        RuleEditorScreen(
                            ruleId = if (editing == 0) 0L else 2L,
                            onDone = {},
                            viewModel = vm,
                        )
                    }
                }
            }
        }
        rule.waitUntil(5_000) {
            rule.onAllNodes(hasTestTag("rule-editor-first-label")).fetchSemanticsNodes().isNotEmpty()
        }
        for ((state, stateLabel) in listOf(0 to "new", 1 to "edit")) {
            editing = state
            for ((value, label) in listOf(1f to "1.0", 2f to "2.0")) {
                scale = value
                rule.waitForIdle()
                val bar = rule.onNodeWithTag("rule-editor-topbar").getUnclippedBoundsInRoot()
                val first = rule.onNodeWithTag("rule-editor-first-label").getUnclippedBoundsInRoot()
                assertEquals(
                    "rule editor bar height $stateLabel $label",
                    StarveilSpacing.secondaryTopBarHeight.value,
                    (bar.bottom - bar.top).value,
                    0.5f,
                )
                gap("rule-editor-$stateLabel title→first at $label", (first.top - bar.bottom).value)
                capture("a-rule-editor-$stateLabel-$label-en-light")
                capture("rescan-rule-editor-$stateLabel-$label-en-light")
            }
        }
    }
}

private fun rulesNotUsed(): Nothing = error("not used by this test")

private object EmptyProfiles : ProfileRepository {
    override fun observeAll(): Flow<List<Profile>> = flowOf(emptyList())
    override fun observeByGroup(groupId: Long): Flow<List<Profile>> = flowOf(emptyList())
    override suspend fun getById(id: Long): Profile? = null
    override suspend fun upsert(profile: Profile): Long = profile.id
    override suspend fun deleteById(id: Long) = Unit
    override suspend fun deleteByGroup(groupId: Long) = Unit
    override suspend fun replaceGroupProfiles(groupId: Long, profiles: List<Profile>) = Unit
}

private object EmptyGroups : GroupRepository {
    override fun observeAll(): Flow<List<ProxyGroup>> = flowOf(emptyList())
    override suspend fun getById(id: Long): ProxyGroup? = null
    override suspend fun findBySubscriptionUrl(url: String): ProxyGroup? = null
    override suspend fun findByRegion(region: NodeRegion): ProxyGroup? = null
    override suspend fun upsert(group: ProxyGroup): Long = group.id
    override suspend fun deleteById(id: Long) = Unit
    override suspend fun deleteWithProfiles(id: Long, deleteProfiles: Boolean) = Unit
}

private class ScenesPrefs(initialScenes: List<Scene>) : PreferencesRepository {
    private val scenesFlow = MutableStateFlow(initialScenes)
    override val autoReconnect: Flow<Boolean> = flowOf(true)
    override val autoSwitchOnDrop: Flow<Boolean> = flowOf(true)
    override val bypassMainland: Flow<Boolean> = flowOf(false)
    override val routePreset: Flow<RoutePreset> = flowOf(RoutePreset.GLOBAL_PROXY)
    override val blockAds: Flow<Boolean> = flowOf(false)
    override val subscribedRulePacks: Flow<Set<String>> = flowOf(emptySet())
    override val localApiEnabled: Flow<Boolean> = flowOf(false)
    override val dnsMetricsEnabled: Flow<Boolean> = flowOf(true)
    override val killSwitchMode: Flow<KillSwitchMode> = flowOf(KillSwitchMode.OFF)
    override val lastLeakCheck: Flow<LeakCheckRecord> = flowOf(LeakCheckRecord())
    override val subscriptionViaProxy: Flow<Boolean> = flowOf(false)
    override val ruleSetsCheckedAt: Flow<Long> = flowOf(0L)
    override val selectedProfileId: Flow<Long> = flowOf(0L)
    override val selectedGroupId: Flow<Long> = flowOf(0L)
    override val connectionTarget: Flow<ConnectionTarget> = flowOf(ConnectionTarget.None)
    override val scenes: Flow<List<Scene>> = scenesFlow
    override val manualPresetAt: Flow<Long> = flowOf(0L)
    override val lastHealthProbeAt: Flow<Long> = flowOf(0L)
    override val subscriptionLastSuccessAt: Flow<Long> = flowOf(0L)
    override val subscriptionLastFailureAt: Flow<Long> = flowOf(0L)
    override val subscriptionLastError: Flow<String?> = flowOf(null)
    override val perAppRoutes: Flow<Map<String, AppRoute>> = flowOf(emptyMap())
    override val subscriptionUsage: Flow<Map<Long, SubscriptionUserInfo>> = flowOf(emptyMap())
    override suspend fun setScenes(scenes: List<Scene>) { scenesFlow.value = scenes }
    override suspend fun setBypassMainland(enabled: Boolean) = Unit
    override suspend fun setRoutePreset(preset: RoutePreset) = Unit
    override suspend fun setBlockAds(enabled: Boolean) = Unit
    override suspend fun setRulePackSubscribed(id: String, subscribed: Boolean) = Unit
    override suspend fun setSubscriptionViaProxy(enabled: Boolean) = Unit
    override suspend fun setRuleSetsCheckedAt(atEpochMs: Long) = Unit
    override suspend fun setLocalApiEnabled(enabled: Boolean) = Unit
    override suspend fun setDnsMetricsEnabled(enabled: Boolean) = Unit
    override suspend fun setAutoReconnect(enabled: Boolean) = Unit
    override suspend fun setAutoSwitchOnDrop(enabled: Boolean) = Unit
    override suspend fun setKillSwitchMode(mode: KillSwitchMode) = Unit
    override suspend fun recordLeakCheck(record: LeakCheckRecord) = Unit
    override suspend fun recordManualPresetChange(atEpochMs: Long) = Unit
    override suspend fun recordHealthProbe(atEpochMs: Long) = Unit
    override suspend fun setSelectedProfileId(id: Long) = Unit
    override suspend fun setSelectedGroupId(id: Long) = Unit
    override suspend fun recordSubscriptionSuccess(atEpochMs: Long) = Unit
    override suspend fun recordSubscriptionFailure(atEpochMs: Long, reason: String) = Unit
    override suspend fun setPerAppRoutes(routes: Map<String, AppRoute>) = Unit
    override suspend fun setSubscriptionUsage(groupId: Long, info: SubscriptionUserInfo?) = Unit
}
