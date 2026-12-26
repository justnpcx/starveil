package com.justnpcx.starveil.readme

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.model.AppRoute
import com.justnpcx.starveil.core.model.FlowOutcome
import com.justnpcx.starveil.core.model.FlowRecord
import com.justnpcx.starveil.core.model.MatcherKind
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.model.RoutePreset
import com.justnpcx.starveil.core.model.Rule as RoutingRule
import com.justnpcx.starveil.core.model.RuleAction
import com.justnpcx.starveil.core.model.RuleMatcher
import com.justnpcx.starveil.core.model.SiteLock
import com.justnpcx.starveil.core.ui.components.ConnectionState
import com.justnpcx.starveil.feature.dashboard.DashboardScreen
import com.justnpcx.starveil.feature.profiles.ProfilesScreen
import com.justnpcx.starveil.feature.rules.RulesScreen
import com.justnpcx.starveil.feature.settings.ConnectionsScreen
import com.justnpcx.starveil.feature.settings.DnsLogScreen
import com.justnpcx.starveil.feature.settings.RuleTestScreen
import com.justnpcx.starveil.feature.settings.RuleTestUiState
import com.justnpcx.starveil.ui.HubScreenContent
import java.io.File
import java.util.TimeZone
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Generates the eight README screenshots at 1080×2400 (360×800dp @ 3.0), Chinese UI,
 * default mist-purple light theme (except home-dark), with a fixed demo status bar.
 *
 * Run with the docs init script so this source is injected into :app's test source set:
 *   GOMAXPROCS=2 ./gradlew --no-daemon --no-parallel \
 *     -Dorg.gradle.jvmargs="-Xmx3g -XX:MaxMetaspaceSize=768m" \
 *     --init-script docs/readme-screenshots/init.gradle \
 *     :app:testReleaseUnitTest --tests "com.justnpcx.starveil.readme.ReadmeScreenshotsTest"
 *
 * The release variant is used so the connections table does not include the
 * debug-only sample rows.
 */
@RunWith(AndroidJUnit4::class)
@Config(
    sdk = [34],
    qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi",
    application = android.app.Application::class,
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReadmeScreenshotsTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val rootDir: String by lazy {
        System.getProperty("starveil.rootDir") ?: error("starveil.rootDir is not set")
    }

    private val outDir: File by lazy {
        File(rootDir, "docs/screenshots").apply { mkdirs() }
    }

    @Before
    fun setUp() {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Shanghai"))
        enableDemoNetwork()
    }

    private fun capture(name: String) {
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val width = view.width.takeIf { it > 0 } ?: 1080
        val height = view.height.takeIf { it > 0 } ?: 2400
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val file = File(outDir, name)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("README screenshot: ${file.absolutePath} ${bitmap.width}x${bitmap.height} ${file.length()} bytes")
    }

    private fun waitForTag(tag: String, timeoutMs: Long = 8_000) {
        rule.waitUntil(timeoutMs) {
            rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun home(dark: Boolean, file: String) {
        val prefs = DemoPrefs(
            selectedNodeId = 1L,
            selectionMode = com.justnpcx.starveil.core.model.NodeSelectionMode.MANUAL,
            routePreset = RoutePreset.GLOBAL_PROXY,
        )
        val vm = demoDashboardViewModel(prefs)
        rule.setContent {
            DemoFrame(route = "dashboard", dark = dark) {
                DashboardScreen(viewModel = vm)
            }
        }
        rule.waitUntil(8_000) {
            val s = vm.uiState.value
            s.selectedNodeId == 1L && s.selectedNodeName != null
        }
        rule.runOnIdle { vm.onCoreClick() }
        val deadline = System.currentTimeMillis() + 12_000
        while (System.currentTimeMillis() < deadline) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            rule.waitForIdle()
            val s = vm.uiState.value
            if (s.connectionState == ConnectionState.CONNECTED && s.exit != null) break
            Thread.sleep(50)
        }
        val finalState = vm.uiState.value
        println("HOME_STATE=" + finalState)
        check(finalState.connectionState == ConnectionState.CONNECTED && finalState.exit != null) {
            "home did not connect: $finalState"
        }
        capture(file)
    }

    @Test
    fun homeLight() = home(dark = false, file = "home.png")

    @Test
    fun homeDark() = home(dark = true, file = "home-dark.png")

    @Test
    fun nodes() {
        val prefs = DemoPrefs(selectedNodeId = 1L)
        val profiles = DemoProfiles(demoProfiles())
        val groups = DemoGroups(demoGroups())
        val health = DemoNodeHealth(demoHealth())
        val vm = demoProfilesViewModel(profiles, groups, prefs, health)
        val probeVm = demoProbeViewModel(profiles)
        rule.setContent {
            DemoFrame(route = "profiles") {
                ProfilesScreen(viewModel = vm, probeViewModel = probeVm)
            }
        }
        waitForTag("node-card-1")
        rule.waitUntil(8_000) {
            rule.onAllNodesWithTag("node-card-3", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        capture("nodes.png")
    }

    @Test
    fun rules() {
        val rules = DemoRules().apply {
            seed(RoutingRule(id = 1L, matcher = RuleMatcher(MatcherKind.DOMAIN_SUFFIX, "example.com"), action = RuleAction.DIRECT, order = 0))
            seed(RoutingRule(id = 2L, matcher = RuleMatcher(MatcherKind.DOMAIN_KEYWORD, "ads"), action = RuleAction.BLOCK, order = 1, enabled = false))
            seed(RoutingRule(id = 3L, matcher = RuleMatcher(MatcherKind.DOMAIN, "exact.test"), action = RuleAction.PROXY, order = 2))
            seed(RoutingRule(id = 4L, matcher = RuleMatcher(MatcherKind.IP_CIDR, "10.0.0.0/24"), action = RuleAction.PROXY, order = 3))
            seed(RoutingRule(id = 5L, matcher = RuleMatcher(MatcherKind.DOMAIN_SUFFIX, "sub.example.com"), action = RuleAction.PROXY, order = 4))
        }
        val flow = listOf(
            FlowRecord("1", "direct.example", "direct.example", "geosite:cn", FlowOutcome.DIRECT, DEMO_NOW),
            FlowRecord("2", "proxy.example", "proxy.example", "final", FlowOutcome.PROXY, DEMO_NOW + 1_000L),
            FlowRecord("3", "ads.example", "ads.example", "ads", FlowOutcome.BLOCK, DEMO_NOW + 2_000L),
        )
        val locks = DemoSiteLockDao().apply {
            rows.value = listOf(
                com.justnpcx.starveil.core.data.entity.SiteLockEntity(
                    id = 1L,
                    domains = "claude.ai;chatgpt.com",
                    nodeName = "Tokyo-01",
                    nodeServer = "tokyo-01.example",
                    nodePort = 443,
                ),
            )
        }
        val prefs = DemoPrefs(
            selectedNodeId = 1L,
            routePreset = RoutePreset.BYPASS_MAINLAND,
            perApp = mapOf(
                "com.example.bank" to AppRoute.Direct,
                "com.example.chat" to AppRoute.Node(1L),
            ),
            subscribedPacks = setOf("ads-enhanced", "streaming"),
        )
        val vm = demoRulesViewModel(rules, prefs, flow, locks)
        rule.setContent {
            DemoFrame(route = "rules") {
                RulesScreen(viewModel = vm)
            }
        }
        waitForTag("rules-list")
        rule.waitForIdle()
        capture("rules.png")
    }

    @Test
    fun diagnostics() {
        val rules = DemoRules().apply {
            seed(
                RoutingRule(
                    id = 1L,
                    matcher = RuleMatcher(MatcherKind.DOMAIN_SUFFIX, "example.com"),
                    action = RuleAction.PROXY,
                    order = 0,
                ),
            )
        }
        val prefs = DemoPrefs(
            selectedNodeId = 1L,
            routePreset = RoutePreset.BYPASS_MAINLAND,
        )
        val profiles = DemoProfiles(demoProfiles())
        val vm = demoRuleTestViewModel(
            context = rule.activity.applicationContext,
            rules = rules,
            prefs = prefs,
            profiles = profiles,
        )
        rule.setContent {
            DemoFrame(route = "ruletest") {
                RuleTestScreen(
                    onRunLeakCheck = {},
                    onOpenDnsLog = {},
                    viewModel = vm,
                )
            }
        }
        rule.waitUntil(15_000) { vm.state.value is RuleTestUiState.Ready }
        rule.waitUntil(10_000) {
            rule.onAllNodesWithText("baidu.com", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithText("baidu.com").performClick()
        rule.waitUntil(10_000) {
            (vm.state.value as? RuleTestUiState.Ready)?.result != null
        }
        rule.waitUntil(15_000) { vm.doctor.value.ran }
        capture("diagnostics.png")
    }

    @Test
    fun connections() {
        val now = DEMO_NOW
        val prefs = DemoPrefs(selectedNodeId = 1L)
        val profiles = DemoProfiles(demoProfiles())
        val vm = demoConnectionsViewModel(demoConnections(now), prefs, profiles)
        rule.setContent {
            DemoFrame(route = "connections") {
                ConnectionsScreen(viewModel = vm)
            }
        }
        waitForTag("connections-filter-segmented")
        rule.waitUntil(8_000) {
            rule.onAllNodesWithText("www.example.com", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        capture("connections.png")
    }

    @Test
    fun dns() {
        val vm = demoDnsLogViewModel()
        rule.setContent {
            DemoFrame(route = "dnslog") {
                DnsLogScreen(viewModel = vm)
            }
        }
        waitForTag("dns-tab-ALL")
        waitForTag("dnslog-more")
        waitForTag("dns-domain-fast.example.com")
        capture("dns.png")
    }

    @Test
    fun more() {
        rule.setContent {
            DemoFrame(route = "hub") {
                HubScreenContent(
                    building = false,
                    onOpenScenes = {},
                    onOpenLogs = {},
                    onOpenDiagnostics = {},
                    onOpenConnections = {},
                    onOpenSettings = {},
                    onOpenAbout = {},
                    onOpenExport = {},
                )
            }
        }
        waitForTag("hub-tools-card")
        waitForTag("hub-app-card")
        capture("more.png")
    }
}
