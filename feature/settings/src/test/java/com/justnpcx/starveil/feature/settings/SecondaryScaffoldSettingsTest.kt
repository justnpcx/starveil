package com.justnpcx.starveil.feature.settings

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
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.data.diagnostics.probes.ClockProbe
import com.justnpcx.starveil.core.data.diagnostics.probes.ClockResult
import com.justnpcx.starveil.core.data.diagnostics.probes.ClockVerdict
import com.justnpcx.starveil.core.data.diagnostics.probes.EnvironmentScanner
import com.justnpcx.starveil.core.data.diagnostics.probes.PathVerification
import com.justnpcx.starveil.core.data.diagnostics.probes.PortalProbe
import com.justnpcx.starveil.core.data.diagnostics.probes.PortalResult
import com.justnpcx.starveil.core.data.diagnostics.probes.PortalVerdict
import com.justnpcx.starveil.core.data.diagnostics.doctor.TunnelControl
import com.justnpcx.starveil.core.data.diagnostics.services.ServiceChecker
import com.justnpcx.starveil.core.data.geo.DnsMetrics
import com.justnpcx.starveil.core.data.geo.DnsOutcome
import com.justnpcx.starveil.core.data.log.AppLogSink
import com.justnpcx.starveil.core.data.network.ExitProbe
import com.justnpcx.starveil.core.data.preferences.ConnectionTarget
import com.justnpcx.starveil.core.data.preferences.PreferencesRepository
import com.justnpcx.starveil.core.data.repository.NodeHealthRepository
import com.justnpcx.starveil.core.data.repository.RuleHitRepository
import com.justnpcx.starveil.core.kernel.ConnectionLog
import com.justnpcx.starveil.core.kernel.config.ConfigBuilder
import com.justnpcx.starveil.core.kernel.protocol.StarveilProtocols
import com.justnpcx.starveil.core.kernel.registry.ProtocolRegistry
import com.justnpcx.starveil.core.model.AppRoute
import com.justnpcx.starveil.core.model.ConnectionDetail
import com.justnpcx.starveil.core.model.KillSwitchMode
import com.justnpcx.starveil.core.model.LeakCheckRecord
import com.justnpcx.starveil.core.model.LatencySample
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.model.RoutePreset
import com.justnpcx.starveil.core.model.RuleHitDelta
import com.justnpcx.starveil.core.model.Scene
import com.justnpcx.starveil.core.model.SubscriptionUserInfo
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
 * A (z45①): every secondary page in the settings module shares the 52dp bar
 * and starts its first element's visual edge 12dp below the title slot, at
 * 1.0 and 2.0. DNS log's own spacing is asserted in DnsLogE1Test; settings in
 * D1SettingsSpacingTest.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SecondaryScaffoldSettingsTest {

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

    private fun prefs() = ScaffoldPrefs()

    private fun connectionsVm(): ConnectionsViewModel {
        val rows = listOf(
            ConnectionDetail(
                id = "a",
                appPackage = "com.example.browser",
                destination = "203.0.113.10:443",
                domain = "example.com",
                rule = "final",
                outbound = "proxy",
                outboundType = "vless",
                startedAtMs = 1_000L,
                closedAtMs = 0L,
                uplinkBytes = 120,
                downlinkBytes = 240,
                network = "tcp",
                protocol = "tls",
            ),
        )
        val log = object : ConnectionLog {
            override val connections: Flow<List<ConnectionDetail>> = flowOf(rows)
        }
        return ConnectionsViewModel(
            log = log,
            profiles = B2Profiles(),
            preferences = prefs(),
            closer = ConnectionCloser(B2Kernel()),
        )
    }

    private fun ruleTestVm(): RuleTestViewModel {
        val exitProbe = ExitProbe(AppLogSink())
        val context = rule.activity.applicationContext
        return RuleTestViewModel(
            store = object : com.justnpcx.starveil.core.data.ruleset.MainlandRuleSetStore {
                override suspend fun ensure(): com.justnpcx.starveil.core.model.MainlandRuleSets? = null
                override suspend fun ensureAds(): String? = null
                override val failure: kotlinx.coroutines.flow.StateFlow<com.justnpcx.starveil.core.data.ruleset.RuleSetFailure?> =
                    MutableStateFlow(null)
            },
            builder = ConfigBuilder(
                ProtocolRegistry(mapOf(ProfileType.VLESS to StarveilProtocols.Vless)),
            ),
            preferences = prefs(),
            ruleRepository = B2Rules(),
            metrics = DnsMetrics(),
            profiles = B2Profiles(),
            nodeHealth = object : NodeHealthRepository {
                override fun observeAll(): Flow<Map<Long, List<LatencySample>>> = flowOf(emptyMap())
                override suspend fun record(profileId: Long, latencyMs: Long, atMs: Long, weightTenths: Int) = Unit
                override suspend fun forget(profileId: Long) = Unit
            },
            exitProbe = exitProbe,
            ruleHits = object : RuleHitRepository {
                override fun observeAll() = flowOf(emptyList<com.justnpcx.starveil.core.model.RuleHit>())
                override fun observeWindowStart(): Flow<Long?> = flowOf(null)
                override suspend fun record(deltas: List<RuleHitDelta>, atMs: Long) = Unit
                override suspend fun reset(atMs: Long) = Unit
                override suspend fun ensureWindow(atMs: Long) = Unit
            },
            clockProbe = object : ClockProbe() {
                override suspend fun probe(): ClockResult = ClockResult(ClockVerdict.UNKNOWN)
            },
            portalProbe = object : PortalProbe() {
                override suspend fun probe(): PortalResult = PortalResult(PortalVerdict.FAILED)
            },
            environment = EnvironmentScanner(context),
            tunnelControl = object : TunnelControl {
                override fun isUp(): Boolean = false
                override suspend fun restart(): Boolean = false
            },
            pathVerification = PathVerification(exitProbe),
            serviceChecker = ServiceChecker(),
            kernel = B2Kernel(),
        )
    }

    private fun dnsVm(): DnsLogViewModel {
        val metrics = DnsMetrics()
        val now = System.currentTimeMillis()
        metrics.record(120, DnsOutcome.DOH, host = "example.com", resolver = "223.5.5.5", atMs = now - 1_000)
        return DnsLogViewModel(metrics, { now }, false)
    }

    @Test
    fun `secondary settings pages start 12dp below the title slot at 1_0 and 2_0`() {
        val perApp = PerAppViewModel(rule.activity.applicationContext, prefs(), B2Profiles())
        val connections = connectionsVm()
        val dns = dnsVm()
        val ruleTest = ruleTestVm()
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
                                0 -> PerAppScreen(viewModel = perApp)
                                1 -> ConnectionsScreen(viewModel = connections)
                                2 -> DnsLogScreen(viewModel = dns)
                                3 -> RuleTestScreen(
                                    onRunLeakCheck = {},
                                    onOpenDnsLog = {},
                                    viewModel = ruleTest,
                                )
                                4 -> RuleHitsScreen(viewModel = ruleTest)
                                5 -> KeepAliveScreen()
                                6 -> PrivacyScreen()
                                else -> LanguageScreen()
                            }
                        }
                    }
                }
            }
        }
        val fixtures = listOf(
            Triple(0, "perapp", "perapp-explainer"),
            Triple(1, "connections", "connections-filter-segmented"),
            Triple(2, "dnslog", "dns-conclusion"),
            Triple(3, "ruletest", "ruletest-first-group"),
            Triple(4, "rulehits", "rulehits-first-group"),
            Triple(5, "keepalive", "keepalive-intro"),
            Triple(6, "privacy", "privacy-intro"),
            Triple(7, "language", "language-card"),
        )
        for ((index, route, tag) in fixtures) {
            page = index
            for ((value, label) in listOf(1f to "1.0", 2f to "2.0")) {
                scale = value
                rule.waitForIdle()
                val title = rule.onNodeWithTag("title-slot").getUnclippedBoundsInRoot()
                val first = rule.onNodeWithTag(tag).getUnclippedBoundsInRoot()
                gap("$route title→first at $label", (first.top - title.bottom).value)
                capture("a-$route-$label-en-light")
            }
        }
    }
}

private fun scaffoldNotUsed(): Nothing = error("not used by this test")

private class ScaffoldPrefs : PreferencesRepository {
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
    override val scenes: Flow<List<Scene>> = flowOf(emptyList())
    override val manualPresetAt: Flow<Long> = flowOf(0L)
    override val lastHealthProbeAt: Flow<Long> = flowOf(0L)
    override val subscriptionLastSuccessAt: Flow<Long> = flowOf(0L)
    override val subscriptionLastFailureAt: Flow<Long> = flowOf(0L)
    override val subscriptionLastError: Flow<String?> = flowOf(null)
    override val perAppRoutes: Flow<Map<String, AppRoute>> = flowOf(emptyMap())
    override val subscriptionUsage: Flow<Map<Long, SubscriptionUserInfo>> = flowOf(emptyMap())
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
    override suspend fun setScenes(scenes: List<Scene>) = Unit
    override suspend fun recordManualPresetChange(atEpochMs: Long) = Unit
    override suspend fun recordHealthProbe(atEpochMs: Long) = Unit
    override suspend fun setSelectedProfileId(id: Long) = Unit
    override suspend fun setSelectedGroupId(id: Long) = Unit
    override suspend fun recordSubscriptionSuccess(atEpochMs: Long) = Unit
    override suspend fun recordSubscriptionFailure(atEpochMs: Long, reason: String) = Unit
    override suspend fun setPerAppRoutes(routes: Map<String, AppRoute>) = Unit
    override suspend fun setSubscriptionUsage(groupId: Long, info: SubscriptionUserInfo?) = Unit
}
