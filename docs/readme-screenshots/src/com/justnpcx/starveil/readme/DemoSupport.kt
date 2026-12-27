package com.justnpcx.starveil.readme

import com.justnpcx.starveil.core.model.SshInSession
import android.net.ConnectivityManager
import android.net.NetworkInfo
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.justnpcx.starveil.core.data.dao.SiteLockDao
import com.justnpcx.starveil.core.data.diagnostics.probes.ClockProbe
import com.justnpcx.starveil.core.data.diagnostics.probes.ClockResult
import com.justnpcx.starveil.core.data.diagnostics.probes.ClockVerdict
import com.justnpcx.starveil.core.data.diagnostics.probes.PortalProbe
import com.justnpcx.starveil.core.data.diagnostics.probes.PortalResult
import com.justnpcx.starveil.core.data.diagnostics.probes.PortalVerdict
import com.justnpcx.starveil.core.data.entity.SiteLockEntity
import com.justnpcx.starveil.core.data.geo.DnsOutcome
import com.justnpcx.starveil.core.data.log.AppLogSink
import com.justnpcx.starveil.core.data.network.ExitInfo
import com.justnpcx.starveil.core.data.network.ExitProbe
import com.justnpcx.starveil.core.data.network.LocalSubnets
import com.justnpcx.starveil.core.data.preferences.ConnectionTarget
import com.justnpcx.starveil.core.data.preferences.ExitSnapshot
import com.justnpcx.starveil.core.data.preferences.PreferencesRepository
import com.justnpcx.starveil.core.data.preferences.RecentNodeUse
import com.justnpcx.starveil.core.data.repository.GroupRepository
import com.justnpcx.starveil.core.data.repository.NodeHealthRepository
import com.justnpcx.starveil.core.data.repository.ProfileRepository
import com.justnpcx.starveil.core.data.repository.RuleHitRepository
import com.justnpcx.starveil.core.data.repository.RuleRepository
import com.justnpcx.starveil.core.data.ruleset.MainlandRuleSetStore
import com.justnpcx.starveil.core.data.ruleset.RulePackFailure
import com.justnpcx.starveil.core.data.ruleset.RulePackStore
import com.justnpcx.starveil.core.data.ruleset.RuleSetFailure
import com.justnpcx.starveil.core.data.ruleset.RuleSetUpdater
import com.justnpcx.starveil.core.data.ruleset.RuleSetUpdates
import com.justnpcx.starveil.core.data.ruleset.RuleSetVersion
import com.justnpcx.starveil.core.data.crypto.LocalApiTokenStore
import com.justnpcx.starveil.core.data.scene.SceneApplyState
import com.justnpcx.starveil.core.kernel.KernelBridge
import com.justnpcx.starveil.core.kernel.KernelConnection
import com.justnpcx.starveil.core.kernel.KernelLogLine
import com.justnpcx.starveil.core.kernel.KernelState
import com.justnpcx.starveil.core.kernel.TrafficStats
import com.justnpcx.starveil.core.kernel.config.ConfigBuilder
import com.justnpcx.starveil.core.kernel.protocol.StarveilProtocols
import com.justnpcx.starveil.core.kernel.registry.ProtocolRegistry
import com.justnpcx.starveil.core.kernel.timing.ConnectClock
import com.justnpcx.starveil.core.model.AppRoute
import com.justnpcx.starveil.core.model.FlowOutcome
import com.justnpcx.starveil.core.model.FlowRecord
import com.justnpcx.starveil.core.model.GroupMode
import com.justnpcx.starveil.core.model.InstalledRulePack
import com.justnpcx.starveil.core.model.KillSwitchMode
import com.justnpcx.starveil.core.model.LatencySample
import com.justnpcx.starveil.core.model.LeakCheckRecord
import com.justnpcx.starveil.core.model.MainlandRuleSets
import com.justnpcx.starveil.core.model.MatcherKind
import com.justnpcx.starveil.core.model.NodeRegion
import com.justnpcx.starveil.core.model.NodeSelectionMode
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.model.ProxyGroup
import com.justnpcx.starveil.core.model.RoutePreset
import com.justnpcx.starveil.core.model.Rule
import com.justnpcx.starveil.core.model.RuleAction
import com.justnpcx.starveil.core.model.RuleHit
import com.justnpcx.starveil.core.model.RuleHitDelta
import com.justnpcx.starveil.core.model.RuleMatcher
import com.justnpcx.starveil.core.model.Scene
import com.justnpcx.starveil.core.model.SiteLock
import com.justnpcx.starveil.core.model.SubscriptionUserInfo
import com.justnpcx.starveil.core.model.ThemeColor
import com.justnpcx.starveil.core.model.ThemeMode
import com.justnpcx.starveil.core.model.VlessSettings
import com.justnpcx.starveil.core.model.displayName
import com.justnpcx.starveil.core.subscription.Clock
import com.justnpcx.starveil.core.subscription.LinkExporter
import com.justnpcx.starveil.core.subscription.LinkImporter
import com.justnpcx.starveil.core.subscription.LinkResolver
import com.justnpcx.starveil.core.subscription.SubscriptionFetcher
import com.justnpcx.starveil.core.subscription.SubscriptionHealthSink
import com.justnpcx.starveil.core.subscription.SubscriptionRefreshScheduler
import com.justnpcx.starveil.core.subscription.SubscriptionUpdater
import com.justnpcx.starveil.core.subscription.SubscriptionUsageSink
import com.justnpcx.starveil.core.subscription.registry.SubscriptionFormatRegistry
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.util.LocalAnimationsEnabled
import com.justnpcx.starveil.feature.dashboard.ConnectionController
import com.justnpcx.starveil.feature.dashboard.DashboardViewModel
import com.justnpcx.starveil.feature.dashboard.DropRecovery
import com.justnpcx.starveil.feature.dashboard.SubscriptionRefresher
import com.justnpcx.starveil.feature.profiles.ProfilesViewModel
import com.justnpcx.starveil.feature.profiles.StagedProbeViewModel
import com.justnpcx.starveil.feature.rules.RulesViewModel
import com.justnpcx.starveil.feature.settings.ConnectionsViewModel
import com.justnpcx.starveil.feature.settings.ConnectionCloser
import com.justnpcx.starveil.feature.settings.DnsLogViewModel
import com.justnpcx.starveil.feature.settings.RuleTestViewModel
import com.justnpcx.starveil.core.data.repository.NodeAutoPicker
import com.justnpcx.starveil.core.data.repository.SiteLockRepository
import com.justnpcx.starveil.core.kernel.ConnectionLog
import com.justnpcx.starveil.core.model.ConnectionDetail
import com.justnpcx.starveil.core.model.NodeHealth
import com.justnpcx.starveil.core.model.StagedProbePort
import com.justnpcx.starveil.core.model.StagedProbeReport
import com.justnpcx.starveil.ui.StarveilShell
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import org.robolectric.Shadows
import org.robolectric.shadows.ShadowNetworkInfo

/** Fixed demo timestamp used by every fixture: 2023-11-15 06:13:20 Asia/Shanghai. */
internal const val DEMO_NOW = 1_700_000_000_000L

/** The 360dp viewport's fixed status bar: 9:41, signal, Wi-Fi and battery, no real data. */
@Composable
internal fun DemoStatusBar(modifier: Modifier = Modifier) {
    val ink = StarveilColors.ink
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(24.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "9:41",
            style = StarveilType.tech.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.sp,
            ),
            color = ink,
        )
        Spacer(modifier = Modifier.weight(1f))
        Canvas(modifier = Modifier.size(width = 16.dp, height = 11.dp)) {
            val barWidth = size.width / 7f
            val gap = barWidth * 0.6f
            val heights = listOf(0.35f, 0.55f, 0.78f, 1f)
            heights.forEachIndexed { index, fraction ->
                val h = size.height * fraction
                drawRoundRect(
                    color = ink,
                    topLeft = Offset(index * (barWidth + gap), size.height - h),
                    size = Size(barWidth, h),
                    cornerRadius = CornerRadius(barWidth * 0.3f),
                )
            }
        }
        Spacer(modifier = Modifier.width(5.dp))
        Canvas(modifier = Modifier.size(width = 14.dp, height = 11.dp)) {
            val stroke = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round)
            val center = Offset(size.width / 2f, size.height * 0.88f)
            for (radiusFraction in listOf(0.42f, 0.72f, 1f)) {
                val r = size.width * radiusFraction
                drawArc(
                    color = ink,
                    startAngle = -135f,
                    sweepAngle = 90f,
                    useCenter = false,
                    topLeft = Offset(center.x - r, center.y - r),
                    size = Size(r * 2f, r * 2f),
                    style = stroke,
                )
            }
            drawCircle(color = ink, radius = 1.2.dp.toPx(), center = center)
        }
        Spacer(modifier = Modifier.width(5.dp))
        Canvas(modifier = Modifier.size(width = 22.dp, height = 11.dp)) {
            val stroke = Stroke(width = 1.3.dp.toPx())
            val bodyWidth = size.width * 0.86f
            val radius = 3.dp.toPx()
            drawRoundRect(
                color = ink,
                topLeft = Offset(0f, size.height * 0.12f),
                size = Size(bodyWidth, size.height * 0.76f),
                cornerRadius = CornerRadius(radius),
                style = stroke,
            )
            drawRoundRect(
                color = ink,
                topLeft = Offset(stroke.width * 1.6f, size.height * 0.12f + stroke.width * 1.6f),
                size = Size(bodyWidth * 0.72f, size.height * 0.76f - stroke.width * 3.2f),
                cornerRadius = CornerRadius(radius * 0.6f),
            )
            drawRoundRect(
                color = ink,
                topLeft = Offset(bodyWidth + stroke.width, size.height * 0.32f),
                size = Size(size.width * 0.08f, size.height * 0.36f),
                cornerRadius = CornerRadius(1.dp.toPx()),
            )
        }
    }
}

/**
 * The real app shell (top bar, page, dock) with a fixed demo status bar on top.
 * Pages are the real screens; the NavHost only exists so the shell can read
 * the route it is on.
 */
@Composable
internal fun DemoFrame(
    route: String,
    dark: Boolean = false,
    page: @Composable () -> Unit,
) {
    StarveilTheme(
        darkTheme = dark,
        pureBlack = false,
        themeColor = ThemeColor.DEFAULT,
    ) {
        CompositionLocalProvider(LocalAnimationsEnabled provides false) {
            val nav = rememberNavController()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(StarveilColors.bg)
                    .testTag("readme-root"),
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    DemoStatusBar()
                    Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                        StarveilShell(navController = nav, snackbarHost = {}) {
                            NavHost(
                                navController = nav,
                                startDestination = route,
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                composable(route) { page() }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Marks the Robolectric network as an active Wi-Fi connection. */
internal fun enableDemoNetwork() {
    val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
    val cm = context.getSystemService(ConnectivityManager::class.java)
    val info = ShadowNetworkInfo.newInstance(
        NetworkInfo.DetailedState.CONNECTED,
        ConnectivityManager.TYPE_WIFI,
        0,
        true,
        NetworkInfo.State.CONNECTED,
    )
    Shadows.shadowOf(cm).setActiveNetworkInfo(info)
}

internal fun demoProfiles(): List<Profile> = listOf(
    Profile(
        id = 1L,
        name = "Tokyo-01",
        type = ProfileType.VLESS,
        server = "tokyo-01.example",
        port = 443,
        groupId = 7L,
        settings = VlessSettings(uuid = "11111111-2222-3333-4444-555555555555"),
    ),
    Profile(
        id = 2L,
        name = "Osaka-02",
        type = ProfileType.VLESS,
        server = "osaka-02.example",
        port = 443,
        groupId = 7L,
        settings = VlessSettings(uuid = "11111111-2222-3333-4444-555555555555"),
    ),
    Profile(
        id = 3L,
        name = "Seoul-03",
        type = ProfileType.VLESS,
        server = "seoul-03.example",
        port = 443,
        groupId = 7L,
        settings = VlessSettings(uuid = "11111111-2222-3333-4444-555555555555"),
    ),
)

internal fun demoGroups(): List<ProxyGroup> = listOf(
    ProxyGroup(
        id = 7L,
        name = "订阅组",
        mode = GroupMode.SELECTOR,
        profileIds = listOf(1L, 2L, 3L),
        subscriptionUrl = "https://sub.example.com/demo",
    ),
)

internal fun demoHealth(now: Long = DEMO_NOW): Map<Long, List<LatencySample>> =
    mapOf(
        1L to List(5) { i -> LatencySample(atMs = now - (5 - i) * 1_000L, latencyMs = 180L) },
        2L to List(5) { i -> LatencySample(atMs = now - (5 - i) * 1_000L, latencyMs = 240L) },
        3L to List(5) { i -> LatencySample(atMs = now - (5 - i) * 1_000L, latencyMs = 300L) },
    )

internal fun demoHealthForHome(now: Long = DEMO_NOW): Map<Long, List<LatencySample>> =
    mapOf(
        1L to List(5) { i -> LatencySample(atMs = now - (5 - i) * 1_000L, latencyMs = 317L) },
        2L to List(5) { i -> LatencySample(atMs = now - (5 - i) * 1_000L, latencyMs = 240L) },
        3L to List(5) { i -> LatencySample(atMs = now - (5 - i) * 1_000L, latencyMs = 300L) },
    )

/** A preferences store with fixed demo values and real write paths where screens use them. */
internal class DemoPrefs(
    selectedNodeId: Long = 0L,
    selectedGroupId: Long = 0L,
    selectionMode: NodeSelectionMode = NodeSelectionMode.AUTO,
    routePreset: RoutePreset = RoutePreset.GLOBAL_PROXY,
    perApp: Map<String, AppRoute> = emptyMap(),
    subscribedPacks: Set<String> = emptySet(),
    blockAds: Boolean = false,
    leakCheck: LeakCheckRecord = LeakCheckRecord(),
    scenes: List<Scene> = emptyList(),
) : PreferencesRepository {

    private val target = MutableStateFlow<ConnectionTarget>(
        when {
            selectedGroupId != 0L -> ConnectionTarget.Group(selectedGroupId)
            selectedNodeId != 0L -> ConnectionTarget.Node(selectedNodeId)
            else -> ConnectionTarget.None
        },
    )
    private val mode = MutableStateFlow(selectionMode)
    private val preset = MutableStateFlow(routePreset)
    private val routes = MutableStateFlow(perApp)
    private val packs = MutableStateFlow(subscribedPacks)
    private val ads = MutableStateFlow(blockAds)
    private val scenesFlow = MutableStateFlow(scenes)
    private val leak = MutableStateFlow(leakCheck)
    private val lastExitFlow = MutableStateFlow<ExitSnapshot?>(null)
    private val sessionStartFlow = MutableStateFlow(0L)
    private val recentUsesFlow = MutableStateFlow<List<RecentNodeUse>>(emptyList())

    override val autoReconnect: Flow<Boolean> = flowOf(true)
    override val autoSwitchOnDrop: Flow<Boolean> = flowOf(true)
    override val killSwitchMode: Flow<KillSwitchMode> = flowOf(KillSwitchMode.OFF)
    override val bypassMainland: Flow<Boolean> = flowOf(routePreset == RoutePreset.BYPASS_MAINLAND)
    override val routePreset: Flow<RoutePreset> = preset
    override val blockAds: Flow<Boolean> = ads
    override val subscribedRulePacks: Flow<Set<String>> = packs
    override val subscriptionUsage: Flow<Map<Long, SubscriptionUserInfo>> = flowOf(emptyMap())
    override val subscriptionRefreshedAt: Flow<Map<Long, Long>> = flowOf(mapOf(7L to DEMO_NOW - 30_000L))
    override val localApiEnabled: Flow<Boolean> = flowOf(false)
    override val subscriptionViaProxy: Flow<Boolean> = flowOf(false)
    override val dnsMetricsEnabled: Flow<Boolean> = flowOf(true)
    override val scenes: Flow<List<Scene>> = scenesFlow
    override val manualPresetAt: Flow<Long> = flowOf(0L)
    override val selectedProfileId: Flow<Long> =
        target.map { (it as? ConnectionTarget.Node)?.id ?: 0L }
    override val selectedGroupId: Flow<Long> =
        target.map { (it as? ConnectionTarget.Group)?.id ?: 0L }
    override val connectionTarget: Flow<ConnectionTarget> = target
    override val perAppRoutes: Flow<Map<String, AppRoute>> = routes
    override val lastLeakCheck: Flow<LeakCheckRecord> = leak
    override val lastExit: Flow<ExitSnapshot?> = lastExitFlow
    override val lastSessionStartedAt: Flow<Long> = sessionStartFlow
    override val recentNodeUses: Flow<List<RecentNodeUse>> = recentUsesFlow
    override val hasConnectedOnce: Flow<Boolean> = flowOf(true)
    override val nodeHintSeen: Flow<Boolean> = flowOf(true)
    override val subscriptionLastSuccessAt: Flow<Long> = flowOf(DEMO_NOW - 60_000L)
    override val subscriptionLastFailureAt: Flow<Long> = flowOf(0L)
    override val subscriptionLastError: Flow<String?> = flowOf(null)
    override val themeMode: Flow<ThemeMode> = flowOf(ThemeMode.SYSTEM)
    override val themeSelection: Flow<String> = flowOf("DEFAULT")
    override val nodeSelectionMode: Flow<NodeSelectionMode> = mode
    override val ruleSetsCheckedAt: Flow<Long> = flowOf(0L)
    override val lastHealthProbeAt: Flow<Long> = flowOf(0L)

    override suspend fun setSelectedProfileId(id: Long) {
        target.value = when {
            id != 0L -> ConnectionTarget.Node(id)
            target.value is ConnectionTarget.Node -> ConnectionTarget.None
            else -> target.value
        }
    }

    override suspend fun setSelectedGroupId(id: Long) {
        target.value = when {
            id != 0L -> ConnectionTarget.Group(id)
            target.value is ConnectionTarget.Group -> ConnectionTarget.None
            else -> target.value
        }
    }

    override suspend fun setNodeSelectionMode(mode: NodeSelectionMode) {
        this.mode.value = mode
    }

    override suspend fun setBypassMainland(enabled: Boolean) = Unit
    override suspend fun setRoutePreset(preset: RoutePreset) {
        this.preset.value = preset
    }
    override suspend fun setBlockAds(enabled: Boolean) {
        ads.value = enabled
    }
    override suspend fun setRulePackSubscribed(id: String, subscribed: Boolean) {
        packs.value = if (subscribed) packs.value + id else packs.value - id
    }
    override suspend fun setLocalApiEnabled(enabled: Boolean) = Unit
    override suspend fun setDnsMetricsEnabled(enabled: Boolean) = Unit
    override suspend fun setAutoReconnect(enabled: Boolean) = Unit
    override suspend fun setAutoSwitchOnDrop(enabled: Boolean) = Unit
    override suspend fun setKillSwitchMode(mode: KillSwitchMode) = Unit
    override suspend fun setPerAppRoutes(routes: Map<String, AppRoute>) {
        this.routes.value = routes
    }
    override suspend fun setSubscriptionViaProxy(enabled: Boolean) = Unit
    override suspend fun setRuleSetsCheckedAt(atEpochMs: Long) = Unit
    override suspend fun setScenes(scenes: List<Scene>) {
        scenesFlow.value = scenes
    }
    override suspend fun recordManualPresetChange(atEpochMs: Long) = Unit
    override suspend fun recordHealthProbe(atEpochMs: Long) = Unit
    override suspend fun recordSubscriptionSuccess(atEpochMs: Long) = Unit
    override suspend fun recordSubscriptionFailure(atEpochMs: Long, reason: String) = Unit
    override suspend fun recordLeakCheck(record: LeakCheckRecord) {
        leak.value = record
    }
    override suspend fun recordLastExit(address: String, rttMs: Long, sessionStartedAt: Long) {
        lastExitFlow.value = ExitSnapshot(address, rttMs, sessionStartedAt)
    }
    override suspend fun recordSessionStart(atEpochMs: Long) {
        sessionStartFlow.value = atEpochMs
    }
    override suspend fun recordNodeUse(nodeKey: String, atEpochMs: Long) {
        recentUsesFlow.value = (recentUsesFlow.value.filterNot { it.nodeKey == nodeKey } +
            RecentNodeUse(nodeKey, atEpochMs)).sortedByDescending { it.atEpochMs }
    }
}

internal class DemoProfiles(initial: List<Profile>) : ProfileRepository {
    private val all = initial.toMutableList()

    override fun observeAll(): Flow<List<Profile>> = flowOf(all.toList())
    override fun observeByGroup(groupId: Long): Flow<List<Profile>> =
        flowOf(all.filter { it.groupId == groupId })
    override suspend fun getById(id: Long): Profile? = all.firstOrNull { it.id == id }
    override suspend fun upsert(profile: Profile): Long {
        all.removeAll { it.id == profile.id }
        all += profile
        return profile.id
    }
    override suspend fun deleteById(id: Long) {
        all.removeAll { it.id == id }
    }
    override suspend fun deleteByGroup(groupId: Long) {
        all.removeAll { it.groupId == groupId }
    }
    override suspend fun replaceGroupProfiles(groupId: Long, profiles: List<Profile>) {
        all.removeAll { it.groupId == groupId }
        all += profiles
    }
}

internal class DemoGroups(private val all: List<ProxyGroup> = emptyList()) : GroupRepository {
    override fun observeAll(): Flow<List<ProxyGroup>> = flowOf(all)
    override suspend fun getById(id: Long): ProxyGroup? = all.firstOrNull { it.id == id }
    override suspend fun findBySubscriptionUrl(url: String): ProxyGroup? =
        all.firstOrNull { it.subscriptionUrl == url }
    override suspend fun findByRegion(region: NodeRegion): ProxyGroup? =
        all.firstOrNull { it.region == region }
    override suspend fun upsert(group: ProxyGroup): Long = if (group.id == 0L) 42L else group.id
    override suspend fun deleteById(id: Long) = Unit
    override suspend fun deleteWithProfiles(id: Long, deleteProfiles: Boolean) = Unit
}

internal class DemoNodeHealth(
    private val samples: Map<Long, List<LatencySample>> = emptyMap(),
) : NodeHealthRepository {
    override fun observeAll(): Flow<Map<Long, List<LatencySample>>> = flowOf(samples)
    override suspend fun record(profileId: Long, latencyMs: Long, atMs: Long, weightTenths: Int) = Unit
    override suspend fun forget(profileId: Long) = Unit
}

internal class DemoRules : RuleRepository {
    private val state = MutableStateFlow<List<Rule>>(emptyList())
    private var nextId = 1L

    fun seed(rule: Rule) {
        state.value = state.value + rule
    }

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
}

internal class DemoFlowLog(records: List<FlowRecord> = emptyList()) : com.justnpcx.starveil.core.kernel.FlowLog {
    override val records: Flow<List<FlowRecord>> = flowOf(records)
}

internal class DemoSiteLockDao : SiteLockDao {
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

internal object DemoUndo : com.justnpcx.starveil.core.ui.snackbar.UndoBus {
    override fun show(messageRes: Int, args: List<Any>, onUndo: () -> Unit) = Unit
    override fun showInfo(messageRes: Int, args: List<Any>) = Unit
}

internal object DemoCountries : com.justnpcx.starveil.core.data.geo.CountryResolver {
    override suspend fun countryOf(host: String): String? = null
}

internal object DemoRefreshScheduler : SubscriptionRefreshScheduler {
    override fun schedule(groupId: Long) = Unit
    override fun cancel(groupId: Long) = Unit
}

internal object DemoHealth : SubscriptionHealthSink {
    override suspend fun recordSuccess(atEpochMs: Long) = Unit
    override suspend fun recordFailure(atEpochMs: Long, reason: String) = Unit
}

internal object DemoFetcher : SubscriptionFetcher {
    override suspend fun fetch(url: String): String = ""
}

internal object DemoUsageSink : SubscriptionUsageSink {
    override suspend fun record(groupId: Long, info: SubscriptionUserInfo) = Unit
}

internal object DemoTokens : LocalApiTokenStore {
    override fun token(): String = "demo-token"
    override fun reset(): String = "demo-token"
}

internal object DemoRulePacks : RulePackStore {
    override suspend fun ensure(ids: Set<String>): List<InstalledRulePack> = emptyList()
    override val failure: StateFlow<RulePackFailure?> = MutableStateFlow(null)
}

internal object DemoRuleSetUpdates : RuleSetUpdates {
    override fun installedVersion(): RuleSetVersion? = null
    override suspend fun runNow(): RuleSetUpdater.Result =
        RuleSetUpdater.Result.Failed("demo")
}

internal object DemoRuleHits : RuleHitRepository {
    override fun observeAll(): Flow<List<RuleHit>> = flowOf(emptyList())
    override fun observeWindowStart(): Flow<Long?> = flowOf(null)
    override suspend fun record(deltas: List<RuleHitDelta>, atMs: Long) = Unit
    override suspend fun reset(atMs: Long) = Unit
    override suspend fun ensureWindow(atMs: Long) = Unit
}

internal object DemoLocalSubnets : LocalSubnets {
    override fun current(): List<String> = emptyList()
}

/** Real SRS assets from the repo when [withAssets] is on; otherwise no rule sets. */
internal class DemoMainlandRuleSetStore(
    private val withAssets: Boolean,
) : MainlandRuleSetStore {
    override suspend fun ensure(): MainlandRuleSets? {
        if (!withAssets) return null
        val root = System.getProperty("starveil.rootDir") ?: return null
        val dir = File(root, "core/data/src/main/assets/rulesets")
        val geosite = File(dir, "geosite-cn.srs")
        val geoip = File(dir, "geoip-cn.srs")
        if (!geosite.exists() || !geoip.exists()) return null
        return MainlandRuleSets(
            geositeCnPath = geosite.absolutePath,
            geoipCnPath = geoip.absolutePath,
            googlePath = File(dir, "geosite-google.srs").takeIf { it.exists() }?.absolutePath,
        )
    }

    override suspend fun ensureAds(): String? {
        if (!withAssets) return null
        val root = System.getProperty("starveil.rootDir") ?: return null
        val ads = File(root, "core/data/src/main/assets/rulesets/geosite-ads.srs")
        return ads.takeIf { it.exists() }?.absolutePath
    }

    override val failure: StateFlow<RuleSetFailure?> = MutableStateFlow(null)
}

internal class DemoExitProbe(
    private val info: ExitInfo = ExitInfo("203.0.113.42", 80L, DEMO_NOW),
) : ExitProbe(AppLogSink()) {
    override suspend fun probe(): ExitInfo = info
}

internal class DemoKernel : KernelBridge {
    private val _state = MutableStateFlow<KernelState>(KernelState.Stopped)
    override val state: StateFlow<KernelState> = _state
    private val _blocking = MutableStateFlow(false)
    override val blocking: StateFlow<Boolean> = _blocking
    override val logs: SharedFlow<KernelLogLine> = MutableSharedFlow()
    override val connections: SharedFlow<KernelConnection> = MutableSharedFlow()

    override suspend fun start(config: String): Result<Unit> {
        _blocking.value = false
        _state.value = KernelState.Running
        return Result.success(Unit)
    }
    override suspend fun block(locks: List<SiteLock>): Result<Unit> {
        _blocking.value = true
        _state.value = KernelState.Running
        return Result.success(Unit)
    }
    override suspend fun stop(): Result<Unit> {
        _blocking.value = false
        _state.value = KernelState.Stopped
        return Result.success(Unit)
    }
    override suspend fun queryStats(): TrafficStats =
        TrafficStats(downlinkRate = 2_400_000L, uplinkRate = 120_000L)
    override suspend fun version(): String = "1.14.10"
    override suspend fun closeConnection(id: String): Result<Unit> = Result.success(Unit)
    override suspend fun closeConnections(): Result<Unit> = Result.success(Unit)
}

internal class DemoConnectionLog(
    private val rows: List<ConnectionDetail>,
) : ConnectionLog {
    override val connections: Flow<List<ConnectionDetail>> = flowOf(rows)
}

internal class DemoClockProbe : ClockProbe() {
    override suspend fun probe(): ClockResult = ClockResult(ClockVerdict.UNKNOWN)
}

internal class DemoPortalProbe : PortalProbe() {
    override suspend fun probe(): PortalResult = PortalResult(PortalVerdict.FAILED)
}

internal fun demoDashboardViewModel(
    prefs: DemoPrefs,
    kernel: DemoKernel = DemoKernel(),
    profiles: DemoProfiles = DemoProfiles(demoProfiles()),
    groups: DemoGroups = DemoGroups(demoGroups()),
    health: DemoNodeHealth = DemoNodeHealth(demoHealthForHome()),
): DashboardViewModel {
    val connection = ConnectionController(
        kernel = kernel,
        profiles = profiles,
        groups = groups,
        rules = DemoRules(),
        preferences = prefs,
        configBuilder = ConfigBuilder(ProtocolRegistry.default()),
        mainlandRuleSets = DemoMainlandRuleSetStore(withAssets = false),
        rulePackStore = DemoRulePacks,
        localApiToken = DemoTokens,
        timing = ConnectClock { },
        localSubnets = DemoLocalSubnets,
        siteLocks = SiteLockRepository(DemoSiteLockDao()),
        sshInSession = SshInSession(),
    )
    return DashboardViewModel(
        kernel = kernel,
        profiles = profiles,
        preferences = prefs,
        groups = groups,
        connection = connection,
        nodeHealth = health,
        exitProbe = DemoExitProbe(),
        recovery = DropRecovery(profiles, health, prefs, NodeAutoPicker(profiles, health, prefs)),
        sceneApply = SceneApplyState(),
        clockProbe = DemoClockProbe(),
        portalProbe = DemoPortalProbe(),
        countryLookup = { null },
        subscriptionRefresher = SubscriptionRefresher { _, _ -> true },
    )
}

internal fun demoProfilesViewModel(
    profiles: DemoProfiles,
    groups: DemoGroups,
    prefs: DemoPrefs,
    health: DemoNodeHealth,
): ProfilesViewModel {
    val updater = SubscriptionUpdater(
        registry = SubscriptionFormatRegistry.default { null },
        profiles = profiles,
        health = DemoHealth,
        fetcher = DemoFetcher,
        clock = Clock { 0L },
        usage = DemoUsageSink,
    )
    return ProfilesViewModel(
        profiles = profiles,
        groups = groups,
        preferences = prefs,
        importer = LinkImporter(
            resolver = LinkResolver { null },
            profiles = profiles,
            groups = groups,
            updater = updater,
            refreshScheduler = DemoRefreshScheduler,
        ),
        exporter = LinkExporter { null },
        updater = updater,
        undo = DemoUndo,
        refreshScheduler = DemoRefreshScheduler,
        nodeHealth = health,
        countryResolver = DemoCountries,
        autoPicker = NodeAutoPicker(profiles, health, prefs),
    )
}

internal fun demoProbeViewModel(profiles: DemoProfiles): StagedProbeViewModel =
    StagedProbeViewModel(
        probe = object : StagedProbePort {
            override suspend fun probe(profile: Profile, timeoutMs: Int): StagedProbeReport =
                StagedProbeReport(address = null, stages = emptyList())
        },
        profiles = profiles,
    )

internal fun demoRulesViewModel(
    rules: DemoRules,
    prefs: DemoPrefs,
    flow: List<FlowRecord>,
    locks: DemoSiteLockDao,
): RulesViewModel = RulesViewModel(
    repository = rules,
    flowLog = DemoFlowLog(flow),
    preferences = prefs,
    ruleSets = DemoMainlandRuleSetStore(withAssets = false),
    packStore = DemoRulePacks,
    ruleSetUpdates = DemoRuleSetUpdates,
    ruleHits = DemoRuleHits,
    undo = DemoUndo,
    siteLockRepository = SiteLockRepository(locks),
)

internal fun demoRuleTestViewModel(
    context: android.content.Context,
    rules: DemoRules,
    prefs: DemoPrefs,
    profiles: DemoProfiles,
): RuleTestViewModel {
    val exitProbe = DemoExitProbe()
    return RuleTestViewModel(
        store = DemoMainlandRuleSetStore(withAssets = true),
        builder = ConfigBuilder(ProtocolRegistry(mapOf(ProfileType.VLESS to StarveilProtocols.Vless))),
        preferences = prefs,
        ruleRepository = rules,
        metrics = com.justnpcx.starveil.core.data.geo.DnsMetrics(),
        profiles = profiles,
        nodeHealth = DemoNodeHealth(emptyMap()),
        exitProbe = exitProbe,
        ruleHits = DemoRuleHits,
        clockProbe = DemoClockProbe(),
        portalProbe = DemoPortalProbe(),
        environment = com.justnpcx.starveil.core.data.diagnostics.probes.EnvironmentScanner(context),
        tunnelControl = object : com.justnpcx.starveil.core.data.diagnostics.doctor.TunnelControl {
            override fun isUp(): Boolean = false
            override suspend fun restart(): Boolean = false
        },
        pathVerification = com.justnpcx.starveil.core.data.diagnostics.probes.PathVerification(exitProbe),
        serviceChecker = com.justnpcx.starveil.core.data.diagnostics.services.ServiceChecker(),
        kernel = DemoKernel(),
    )
}

internal fun demoConnectionsViewModel(
    rows: List<ConnectionDetail>,
    prefs: DemoPrefs,
    profiles: DemoProfiles,
): ConnectionsViewModel = ConnectionsViewModel(
    log = DemoConnectionLog(rows),
    profiles = profiles,
    preferences = prefs,
    closer = ConnectionCloser(DemoKernel()),
)

internal fun demoDnsLogViewModel(now: Long = DEMO_NOW): DnsLogViewModel {
    val metrics = com.justnpcx.starveil.core.data.geo.DnsMetrics()
    val entries = listOf(
        Triple("fast.example.com", 100L, DnsOutcome.DOH) to now - 1_000L,
        Triple("fast.example.com", 110L, DnsOutcome.DOH) to now - 2_000L,
        Triple("fast.example.com", 120L, DnsOutcome.DOH) to now - 3_000L,
        Triple("fast.example.com", 130L, DnsOutcome.DOH) to now - 4_000L,
        Triple("fast.example.com", 140L, DnsOutcome.DOH) to now - 5_000L,
        Triple("fast.example.com", 150L, DnsOutcome.DOH) to now - 6_000L,
        Triple("fast.example.com", 160L, DnsOutcome.DOH) to now - 7_000L,
        Triple("dead.example.com", 0L, DnsOutcome.FAILED) to now - 1_200L,
        Triple("fail.example.com", 80L, DnsOutcome.FAILED) to now - 1_500L,
        Triple("slow.example.com", 900L, DnsOutcome.DOH) to now - 2_000L,
        Triple("slow.example.com", 500L, DnsOutcome.DOH) to now - 3_000L,
        Triple("slow.example.com", 120L, DnsOutcome.DOH) to now - 4_000L,
        Triple("mid.example.com", 250L, DnsOutcome.DOH) to now - 2_500L,
        Triple("mid.example.com", 300L, DnsOutcome.DOH) to now - 3_500L,
    )
    entries.forEach { (entry, atMs) ->
        metrics.record(entry.second, entry.third, host = entry.first, resolver = "223.5.5.5", atMs = atMs)
    }
    // The clock-taking constructor is internal to :feature:settings, so the
    // generator pins the demo clock through reflection to keep the rendered
    // "最近 HH:mm" text identical on every run.
    val ctor = DnsLogViewModel::class.java.getDeclaredConstructor(
        com.justnpcx.starveil.core.data.geo.DnsMetrics::class.java,
        Function0::class.java,
        Boolean::class.javaPrimitiveType,
    ).apply { isAccessible = true }
    return ctor.newInstance(metrics, { now } as () -> Long, false)
}

internal fun demoConnections(now: Long): List<ConnectionDetail> = listOf(
    ConnectionDetail(
        id = "demo-1",
        appPackage = "com.example.browser",
        destination = "203.0.113.10:443",
        domain = "www.example.com",
        rule = "final",
        outbound = "proxy",
        outboundType = "vless",
        startedAtMs = now - 132_000L,
        closedAtMs = 0L,
        uplinkBytes = 182_400,
        downlinkBytes = 2_940_000,
        network = "tcp",
        protocol = "tls",
    ),
    ConnectionDetail(
        id = "demo-2",
        appPackage = "com.example.mail",
        destination = "203.0.113.21:443",
        domain = "mail.example.org",
        rule = "domain:example.org",
        outbound = "proxy",
        outboundType = "vless",
        startedAtMs = now - 48_000L,
        closedAtMs = 0L,
        uplinkBytes = 24_000,
        downlinkBytes = 612_000,
        network = "tcp",
        protocol = "tls",
    ),
    ConnectionDetail(
        id = "demo-3",
        appPackage = "com.example.chat",
        destination = "203.0.113.33:443",
        domain = "cdn.example.net",
        rule = "final",
        outbound = "proxy",
        outboundType = "vless",
        startedAtMs = now - 17_000L,
        closedAtMs = 0L,
        uplinkBytes = 8_400,
        downlinkBytes = 148_000,
        network = "tcp",
        protocol = "tls",
    ),
    ConnectionDetail(
        id = "demo-4",
        appPackage = "com.example.notes",
        destination = "198.51.100.24:80",
        domain = "intranet.example.cn",
        rule = "geosite:cn",
        outbound = "direct",
        outboundType = "direct",
        startedAtMs = now - 9_000L,
        closedAtMs = 0L,
        uplinkBytes = 3_200,
        downlinkBytes = 19_600,
        network = "tcp",
        protocol = "http",
    ),
    ConnectionDetail(
        id = "demo-5",
        appPackage = "com.example.maps",
        destination = "203.0.113.48:443",
        domain = "maps.example.org",
        rule = "final",
        outbound = "proxy",
        outboundType = "vless",
        startedAtMs = now - 4_000L,
        closedAtMs = 0L,
        uplinkBytes = 1_800,
        downlinkBytes = 7_600,
        network = "tcp",
        protocol = "tls",
    ),
)
