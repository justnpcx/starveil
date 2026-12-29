package com.justnpcx.starveil.feature.settings

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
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
import com.justnpcx.starveil.core.data.repository.NodeHealthRepository
import com.justnpcx.starveil.core.data.repository.RuleHitRepository
import com.justnpcx.starveil.core.kernel.config.ConfigBuilder
import com.justnpcx.starveil.core.kernel.protocol.StarveilProtocols
import com.justnpcx.starveil.core.kernel.registry.ProtocolRegistry
import com.justnpcx.starveil.core.model.LatencySample
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.model.RuleHitDelta
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * z71 B2/B3: the single chevron's meaning on the two diagnostics surfaces.
 *
 * Summary rows are page jumps (›), the normal-checks row, the DNS conclusion
 * bar and each DNS domain group are in-place expanders (⌄), and every expanded
 * body is plain text with no chevron or glyph inside it.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChevronBBehaviorTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.22-b-20261229").apply { mkdirs() }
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
            preferences = ScaffoldPrefs(),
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
        val now = 1_700_000_000_000L
        metrics.record(120, DnsOutcome.DOH, host = "example.com", resolver = "223.5.5.5", atMs = now - 1_000)
        metrics.record(90, DnsOutcome.DOH, host = "example.com", resolver = "223.5.5.5", atMs = now - 2_000)
        metrics.record(150, DnsOutcome.DOH, host = "fast.example.com", resolver = "223.5.5.5", atMs = now - 1_500)
        return DnsLogViewModel(metrics, { now }, false)
    }

    @Test
    fun `diagnostics rows use page jump and expand chevrons with plain text details`() {
        var openedHits = false
        var openedDns = false
        var theme by mutableStateOf(0) // 0 light, 1 dark, 2 pure black
        var scale by mutableFloatStateOf(1f)
        var rtl by mutableStateOf(false)
        val vm = ruleTestVm()
        rule.setContent {
            val base = LocalDensity.current
            val direction = if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr
            StarveilTheme(darkTheme = theme != 0, pureBlack = theme == 2) {
                CompositionLocalProvider(
                    LocalDensity provides Density(base.density, scale),
                    LocalLayoutDirection provides direction,
                ) {
                    Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        RuleTestScreen(
                            onRunLeakCheck = {},
                            onOpenDnsLog = { openedDns = true },
                            onOpenRuleHits = { openedHits = true },
                            viewModel = vm,
                        )
                    }
                }
            }
        }

        // Two summary entry rows: both carry the one right chevron and jump.
        rule.onAllNodesWithTag("entry-row-chevron", useUnmergedTree = true).assertCountEquals(2)
        rule.onNodeWithTag("diagnostics-hits-row").assertHasClickAction().performScrollTo().performClick()
        rule.onNodeWithTag("diagnostics-dns-row").assertHasClickAction().performScrollTo().performClick()
        assertTrue("rule hits row jumps to its page", openedHits)
        assertTrue("DNS row jumps to its log page", openedDns)

        // The normal-checks row is an in-place expander: no navigation, plain
        // text body, no chevron inside the expanded content.
        rule.waitForIdle()
        rule.onNodeWithTag("diagnostics-normal-row").assertHasClickAction().performScrollTo()
        rule.onAllNodesWithTag("diagnostics-normal-details").assertCountEquals(0)
        capture("b-diagnostics-rows-collapsed-1.0-zh-Hans-ltr-light")
        rule.onNodeWithTag("diagnostics-normal-row").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("diagnostics-normal-details").assertIsDisplayed()
        rule.onAllNodesWithTag("diagnostics-normal-chevron", useUnmergedTree = true).assertCountEquals(1)
        rule.onAllNodesWithTag("entry-row-chevron", useUnmergedTree = true).assertCountEquals(2)
        assertTrue(
            "expanded normal details carry no glyph arrows",
            rule.onAllNodesWithText("›", substring = true).fetchSemanticsNodes().isEmpty() &&
                rule.onAllNodesWithText("⌄", substring = true).fetchSemanticsNodes().isEmpty(),
        )
        capture("b-diagnostics-rows-expanded-1.0-zh-Hans-ltr-light")

        scale = 2f
        rule.waitForIdle()
        capture("b-diagnostics-rows-expanded-2.0-zh-Hans-ltr-light")
        scale = 1f
        rtl = true
        rule.waitForIdle()
        capture("b-diagnostics-rows-expanded-1.0-zh-Hans-rtl-light")
        rtl = false
        theme = 1
        rule.waitForIdle()
        capture("b-diagnostics-rows-expanded-1.0-zh-Hans-ltr-dark")
        theme = 2
        rule.waitForIdle()
        capture("b-diagnostics-rows-expanded-1.0-zh-Hans-ltr-black")
    }

    @Test
    fun `dns conclusion and domain rows expand in place with plain text details`() {
        val dns = dnsVm()
        var theme by mutableStateOf(0)
        rule.setContent {
            StarveilTheme(darkTheme = theme != 0, pureBlack = theme == 2) {
                Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                    DnsLogScreen(viewModel = dns)
                }
            }
        }
        rule.waitForIdle()
        rule.onNodeWithTag("dns-conclusion").assertHasClickAction()
        rule.onNodeWithTag("dns-conclusion-avg", useUnmergedTree = true).assertExists()
        rule.onAllNodesWithTag("dns-conclusion-details", useUnmergedTree = true).assertCountEquals(0)
        capture("b-dns-summary-collapsed-1.0-zh-Hans-ltr-light")
        rule.onNodeWithTag("dns-conclusion").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("dns-conclusion-details", useUnmergedTree = true).assertIsDisplayed()
        capture("b-dns-summary-expanded-1.0-zh-Hans-ltr-light")

        // Domain group row: in-place expander with pure text details. All is a
        // flat query feed (z71 C1), so switch to the grouped Most view first.
        rule.onNodeWithTag("dns-tab-MOST").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("dns-domain-example.com").assertHasClickAction()
        rule.onAllNodesWithTag("dns-expanded-example.com").assertCountEquals(0)
        rule.onNodeWithTag("dns-domain-example.com").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("dns-expanded-example.com").assertIsDisplayed()
        rule.onAllNodesWithTag("entry-row-chevron", useUnmergedTree = true).assertCountEquals(0)
        assertTrue(
            "DNS expanded details carry no glyph arrows",
            rule.onAllNodesWithText("›", substring = true).fetchSemanticsNodes().isEmpty() &&
                rule.onAllNodesWithText("⌄", substring = true).fetchSemanticsNodes().isEmpty(),
        )
        capture("b-dns-domain-expanded-1.0-zh-Hans-ltr-light")

        // Collapsing removes the body again.
        rule.onNodeWithTag("dns-domain-example.com").performClick()
        rule.waitForIdle()
        rule.onAllNodesWithTag("dns-expanded-example.com").assertCountEquals(0)

        theme = 1
        rule.waitForIdle()
        capture("b-dns-domain-expanded-1.0-zh-Hans-ltr-dark")
        theme = 2
        rule.waitForIdle()
        capture("b-dns-domain-expanded-1.0-zh-Hans-ltr-black")
    }
}
