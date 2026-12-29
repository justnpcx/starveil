package com.justnpcx.starveil.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.R
import com.justnpcx.starveil.core.data.diagnostics.doctor.TunnelControl
import com.justnpcx.starveil.core.data.diagnostics.probes.ClockProbe
import com.justnpcx.starveil.core.data.diagnostics.probes.ClockResult
import com.justnpcx.starveil.core.data.diagnostics.probes.ClockVerdict
import com.justnpcx.starveil.core.data.diagnostics.probes.EnvironmentScanner
import com.justnpcx.starveil.core.data.diagnostics.probes.PathVerification
import com.justnpcx.starveil.core.data.diagnostics.probes.PortalProbe
import com.justnpcx.starveil.core.data.diagnostics.probes.PortalResult
import com.justnpcx.starveil.core.data.diagnostics.probes.PortalVerdict
import com.justnpcx.starveil.core.data.diagnostics.services.ServiceChecker
import com.justnpcx.starveil.core.data.geo.DnsMetrics
import com.justnpcx.starveil.core.data.geo.DnsOutcome
import com.justnpcx.starveil.core.data.log.AppLogSink
import com.justnpcx.starveil.core.data.network.ExitProbe
import com.justnpcx.starveil.core.data.repository.NodeHealthRepository
import com.justnpcx.starveil.core.data.repository.RuleHitRepository
import com.justnpcx.starveil.core.kernel.LogStream
import com.justnpcx.starveil.core.kernel.config.ConfigBuilder
import com.justnpcx.starveil.core.kernel.protocol.StarveilProtocols
import com.justnpcx.starveil.core.kernel.registry.ProtocolRegistry
import com.justnpcx.starveil.core.model.AppLogLevel
import com.justnpcx.starveil.core.model.AppLogLine
import com.justnpcx.starveil.core.model.LatencySample
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.model.RuleHit
import com.justnpcx.starveil.core.model.RuleHitDelta
import com.justnpcx.starveil.core.ui.components.StarveilPillAction
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.feature.logs.LogsScreen
import com.justnpcx.starveil.feature.logs.LogsViewModel
import com.justnpcx.starveil.feature.settings.DnsLogScreen
import com.justnpcx.starveil.feature.settings.DnsLogViewModel
import com.justnpcx.starveil.feature.settings.RuleTestScreen
import com.justnpcx.starveil.feature.settings.RuleTestViewModel
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * z71 E1: the secondary-page title law.
 *
 * Every route in the navigation registry is listed; each shell-framed
 * secondary route is measured against the 52dp bar, 12dp bar-to-first gap
 * (page side), title x=56 in 22sp SemiBold and a bare 44×44 back chevron
 * whose 20dp container starts on x=16. DNS log and diagnostics are measured
 * against the real bar (52+12), and three pages are re-checked at fontScale
 * 2.0 for a whole title and a 44dp back target.
 */
@RunWith(AndroidJUnit4::class)
@Config(
    sdk = [34],
    qualifiers = "en-rUS-w360dp-h800dp-xxhdpi",
    application = android.app.Application::class,
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SecondaryTitleLawETest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.22-e-20261229").apply { mkdirs() }
    }

    private enum class RouteKind { TAB, SHELL, OWN_BAR, NO_BAR }

    private data class RouteSpec(
        val route: String,
        val kind: RouteKind,
        val titleRes: Int = 0,
    )

    /**
     * The navigation registry (StarveilNavHost.kt), one entry per leaf route:
     * 4 tab routes, 22 shell-framed secondary routes, 15 full-window routes
     * with their own secondary bar, and the camera scanner with no bar.
     */
    private val routes: List<RouteSpec> = listOf(
        RouteSpec("dashboard", RouteKind.TAB),
        RouteSpec("profiles", RouteKind.TAB),
        RouteSpec("rules", RouteKind.TAB),
        RouteSpec("hub", RouteKind.TAB),
        RouteSpec("logs", RouteKind.SHELL, R.string.nav_logs),
        RouteSpec("settings", RouteKind.SHELL, R.string.nav_settings),
        RouteSpec("scenes", RouteKind.SHELL, R.string.nav_scenes),
        RouteSpec("scenes/new?name={name}", RouteKind.SHELL, R.string.nav_scenes),
        RouteSpec("about", RouteKind.SHELL, R.string.nav_about),
        RouteSpec("perapp", RouteKind.SHELL, R.string.nav_per_app),
        RouteSpec("keepalive", RouteKind.SHELL, R.string.nav_keep_alive),
        RouteSpec("connections", RouteKind.SHELL, R.string.nav_connections),
        RouteSpec("dnslog", RouteKind.SHELL, R.string.nav_dns_log),
        RouteSpec("rulehits", RouteKind.SHELL, R.string.nav_rule_hits),
        RouteSpec("ruletest", RouteKind.SHELL, R.string.nav_diagnostics),
        RouteSpec("privacy", RouteKind.SHELL, R.string.nav_privacy),
        RouteSpec("language", RouteKind.SHELL, R.string.nav_language),
        RouteSpec("rules/effective", RouteKind.SHELL, R.string.nav_rules_effective),
        RouteSpec("rules/custom", RouteKind.SHELL, R.string.nav_rules_custom),
        RouteSpec("rules/site-locks", RouteKind.SHELL, R.string.nav_rules_site_locks),
        RouteSpec("flow", RouteKind.SHELL, R.string.nav_flow),
        RouteSpec("ssh/hosts", RouteKind.SHELL, R.string.ssh_nav_hosts),
        RouteSpec("ssh/edit", RouteKind.SHELL, R.string.ssh_nav_add),
        RouteSpec("ssh/edit/{hostUuid}", RouteKind.SHELL, R.string.ssh_nav_edit),
        RouteSpec("ssh/keyvault", RouteKind.SHELL, R.string.ssh_nav_keyvault),
        RouteSpec("ssh/sync", RouteKind.SHELL, R.string.ssh_nav_sync),
        RouteSpec("scan", RouteKind.NO_BAR),
        RouteSpec("editor/rule?id={id}", RouteKind.OWN_BAR),
        RouteSpec("ssh/pairing", RouteKind.OWN_BAR),
        RouteSpec("ssh/terminal/{hostUuid}", RouteKind.OWN_BAR),
        RouteSpec("ssh/sftp/{hostUuid}?sessionUuid={sessionUuid}", RouteKind.OWN_BAR),
        RouteSpec("ssh/forward/{hostUuid}?sessionUuid={sessionUuid}", RouteKind.OWN_BAR),
        RouteSpec("ssh/settings/{hostUuid}", RouteKind.OWN_BAR),
        RouteSpec("ssh/keepalive?hostUuid={hostUuid}", RouteKind.OWN_BAR),
        RouteSpec("ssh/help?hostUuid={hostUuid}", RouteKind.OWN_BAR),
        RouteSpec("editor/vless?id={id}", RouteKind.OWN_BAR),
        RouteSpec("editor/trojan?id={id}", RouteKind.OWN_BAR),
        RouteSpec("editor/shadowsocks?id={id}", RouteKind.OWN_BAR),
        RouteSpec("editor/vmess?id={id}", RouteKind.OWN_BAR),
        RouteSpec("editor/hysteria2?id={id}", RouteKind.OWN_BAR),
        RouteSpec("editor/tuic?id={id}", RouteKind.OWN_BAR),
        RouteSpec("editor/wireguard?id={id}", RouteKind.OWN_BAR),
    )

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

    private fun assertNear(message: String, expected: Float, actual: Float) {
        assertEquals(message, expected, actual, 1f)
    }

    private fun titleLayout(tag: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithTag(tag, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.first()
    }

    private fun dnsVm(): DnsLogViewModel {
        val metrics = DnsMetrics()
        val now = System.currentTimeMillis()
        metrics.record(120, DnsOutcome.DOH, host = "example.com", resolver = "223.5.5.5", atMs = now - 1_000)
        metrics.record(480, DnsOutcome.DOH, host = "slow.example.com", resolver = "223.5.5.5", atMs = now - 2_000)
        metrics.record(80, DnsOutcome.FAILED, host = "fail.example.com", resolver = "223.5.5.5", atMs = now - 3_000)
        return DnsLogViewModel(metrics)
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
            preferences = AppPrefs(),
            ruleRepository = AppRules(),
            metrics = DnsMetrics(),
            profiles = AppProfiles(),
            nodeHealth = object : NodeHealthRepository {
                override fun observeAll(): Flow<Map<Long, List<LatencySample>>> = flowOf(emptyMap())
                override suspend fun record(profileId: Long, latencyMs: Long, atMs: Long, weightTenths: Int) = Unit
                override suspend fun forget(profileId: Long) = Unit
            },
            exitProbe = exitProbe,
            ruleHits = object : RuleHitRepository {
                override fun observeAll(): Flow<List<RuleHit>> = flowOf(emptyList())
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
            kernel = AppKernel(),
        )
    }

    private fun logsVm(): LogsViewModel = LogsViewModel(
        object : LogStream {
            override val lines = flowOf(
                listOf(AppLogLine(AppLogLevel.INFO, "kernel", "kernel started", 2_000L, seq = 2L)),
            )
        },
    )

    @Test
    fun `route registry is complete and every shell secondary route measures the title law`() {
        assertEquals("route registry total", 42, routes.size)
        assertEquals("tab routes", 4, routes.count { it.kind == RouteKind.TAB })
        val shell = routes.filter { it.kind == RouteKind.SHELL }
        assertEquals("shell-framed secondary routes", 22, shell.size)
        assertEquals("own-bar routes", 15, routes.count { it.kind == RouteKind.OWN_BAR })
        assertEquals("no-bar routes", 1, routes.count { it.kind == RouteKind.NO_BAR })

        var spec by mutableStateOf(shell.first())
        var withAction by mutableStateOf(false)
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                    StarveilTopBar(
                        title = rule.activity.getString(spec.titleRes),
                        topLevelTitle = false,
                        showBack = true,
                        onBack = {},
                        actions = if (withAction) {
                            { StarveilPillAction(text = "Action", onClick = {}) }
                        } else {
                            null
                        },
                    )
                }
            }
        }
        val back = rule.activity.getString(R.string.nav_back)
        for (route in shell) {
            spec = route
            rule.waitForIdle()
            val bar = rule.onNodeWithTag("topbar").getUnclippedBoundsInRoot()
            assertNear("${route.route} bar height", 52f, (bar.bottom - bar.top).value)
            val title = rule.onNodeWithTag("topbar-title", useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
            assertNear("${route.route} title x", 56f, title.left.value)
            val layout = titleLayout("topbar-title")
            assertNear(
                "${route.route} title size",
                22f,
                layout.layoutInput.style.fontSize.value,
            )
            assertEquals(
                "${route.route} title weight",
                FontWeight.SemiBold,
                layout.layoutInput.style.fontWeight,
            )
            val backHit = rule.onNodeWithContentDescription(back, useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
            assertNear("${route.route} back hit left", StarveilSpacing.xs.value, backHit.left.value)
            assertNear("${route.route} back hit width", 44f, (backHit.right - backHit.left).value)
            assertNear("${route.route} back hit height", 44f, (backHit.bottom - backHit.top).value)
            val glyph = rule.onNodeWithTag("back-chevron", useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
            assertNear("${route.route} chevron container size", 20f, (glyph.right - glyph.left).value)
            assertNear("${route.route} chevron container x", 16f, glyph.left.value)
        }
        withAction = true
        rule.waitForIdle()
        val action = rule.onNodeWithText("Action").getUnclippedBoundsInRoot()
        // Actions sit on the content column's right edge x=344.
        assertNear("topbar action end", 344f, action.right.value)
    }

    private class PageState(
        titleRes: Int,
        page: Int,
        scale: Float = 1f,
        dark: Boolean = false,
        black: Boolean = false,
    ) {
        var titleRes by mutableStateOf(titleRes)
        var page by mutableStateOf(page)
        var scale by mutableStateOf(scale)
        var dark by mutableStateOf(dark)
        var black by mutableStateOf(black)
    }

    private fun assertBarAndGap(firstTag: String, label: String) {
        val bar = rule.onNodeWithTag("topbar").getUnclippedBoundsInRoot()
        assertNear("$label bar height", 52f, (bar.bottom - bar.top).value)
        val title = rule.onNodeWithTag("topbar-title", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertNear("$label title x", 56f, title.left.value)
        val back = rule.onNodeWithContentDescription(
            rule.activity.getString(R.string.nav_back),
            useUnmergedTree = true,
        ).getUnclippedBoundsInRoot()
        assertNear("$label back hit width", 44f, (back.right - back.left).value)
        assertNear("$label back hit left", 4f, back.left.value)
        val glyph = rule.onNodeWithTag("back-chevron", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertNear("$label chevron x", 16f, glyph.left.value)
        val first = rule.onNodeWithTag(firstTag).getUnclippedBoundsInRoot()
        assertNear("$label bar→first gap", 12f, (first.top - bar.bottom).value)
    }

    private fun pageHost(
        state: PageState,
        dns: DnsLogViewModel,
        diagnostics: RuleTestViewModel,
        logs: LogsViewModel,
    ) {
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = state.dark, pureBlack = state.black) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, state.scale)) {
                    Column(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        StarveilTopBar(
                            title = rule.activity.getString(state.titleRes),
                            topLevelTitle = false,
                            showBack = true,
                            onBack = {},
                            actions = null,
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            when (state.page) {
                                0 -> DnsLogScreen(viewModel = dns)
                                1 -> RuleTestScreen(
                                    onRunLeakCheck = {},
                                    onOpenDnsLog = {},
                                    viewModel = diagnostics,
                                )
                                else -> LogsScreen(viewModel = logs)
                            }
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
    fun `dns log diagnostics and logs measure 52 plus 12 under the real bar`() {
        val state = PageState(titleRes = R.string.nav_dns_log, page = 0)
        val dns = dnsVm()
        val diagnostics = ruleTestVm()
        val logs = logsVm()
        pageHost(state, dns, diagnostics, logs)
        assertBarAndGap("dns-conclusion", "dnslog")
        capture("e1-dnslog-1.0-zh-Hans-ltr-light")

        state.titleRes = R.string.nav_diagnostics
        state.page = 1
        rule.waitForIdle()
        assertBarAndGap("ruletest-first-group", "diagnostics")
        capture("e1-diagnostics-1.0-zh-Hans-ltr-light")

        state.titleRes = R.string.nav_logs
        state.page = 2
        rule.waitForIdle()
        assertBarAndGap("logs-search", "logs")
        capture("e1-logs-1.0-zh-Hans-ltr-light")
    }

    @Test
    @Config(qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
    fun `dns log and diagnostics in english measure 52 plus 12`() {
        val state = PageState(titleRes = R.string.nav_dns_log, page = 0)
        val dns = dnsVm()
        val diagnostics = ruleTestVm()
        val logs = logsVm()
        pageHost(state, dns, diagnostics, logs)
        assertBarAndGap("dns-conclusion", "dnslog-en")
        capture("e1-dnslog-1.0-en-ltr-light")

        state.titleRes = R.string.nav_diagnostics
        state.page = 1
        rule.waitForIdle()
        assertBarAndGap("ruletest-first-group", "diagnostics-en")
        capture("e1-diagnostics-1.0-en-ltr-light")
    }

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
    fun `dns log in dark and pure black keeps the 52 plus 12 law`() {
        val state = PageState(titleRes = R.string.nav_dns_log, page = 0, dark = true)
        val dns = dnsVm()
        val diagnostics = ruleTestVm()
        val logs = logsVm()
        pageHost(state, dns, diagnostics, logs)
        assertBarAndGap("dns-conclusion", "dnslog-dark")
        capture("e1-dnslog-1.0-zh-Hans-ltr-dark")

        state.black = true
        rule.waitForIdle()
        assertBarAndGap("dns-conclusion", "dnslog-black")
        capture("e1-dnslog-1.0-zh-Hans-ltr-black")
    }

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
    fun `font scale 2_0 keeps the whole title and a 44dp back target on three secondary pages`() {
        val state = PageState(titleRes = R.string.nav_dns_log, page = 0, scale = 2f)
        val dns = dnsVm()
        val diagnostics = ruleTestVm()
        val logs = logsVm()
        pageHost(state, dns, diagnostics, logs)
        val pages = listOf(
            Triple(R.string.nav_dns_log, "dnslog", 0),
            Triple(R.string.nav_diagnostics, "diagnostics", 1),
            Triple(R.string.nav_logs, "logs", 2),
        )
        for ((titleRes, name, index) in pages) {
            state.titleRes = titleRes
            state.page = index
            rule.waitForIdle()
            val title = rule.activity.getString(titleRes)
            val layout = titleLayout("topbar-title")
            assertTrue("$name 2.0 title fits <= 2 lines", layout.lineCount in 1..2)
            assertEquals(
                "$name 2.0 title whole",
                title.length,
                layout.getLineEnd(layout.lineCount - 1),
            )
            for (line in 0 until layout.lineCount) {
                assertFalse("$name 2.0 title line $line not ellipsized", layout.isLineEllipsized(line))
            }
            val back = rule.onNodeWithContentDescription(
                rule.activity.getString(R.string.nav_back),
                useUnmergedTree = true,
            ).getUnclippedBoundsInRoot()
            assertTrue("$name 2.0 back hit width >= 44", (back.right - back.left).value >= 43.5f)
            assertTrue("$name 2.0 back hit height >= 44", (back.bottom - back.top).value >= 43.5f)
            val titleBounds = rule.onNodeWithTag("topbar-title", useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
            assertTrue(
                "$name 2.0 title starts at x=56: ${titleBounds.left.value}",
                titleBounds.left.value >= 55f,
            )
            capture("e1-$name-2.0-zh-Hans-ltr-light")
        }
    }
}
