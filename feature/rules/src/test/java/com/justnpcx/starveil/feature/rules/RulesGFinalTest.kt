package com.justnpcx.starveil.feature.rules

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
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.data.repository.SiteLockRepository
import com.justnpcx.starveil.core.model.MatcherKind
import com.justnpcx.starveil.core.model.RoutePreset
import com.justnpcx.starveil.core.model.Rule as RoutingRule
import com.justnpcx.starveil.core.model.RuleAction
import com.justnpcx.starveil.core.model.RuleMatcher
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 1.0.14 G final-state verification: rules overview and custom rules at the
 * release commit, including the D1 gap between the rules card and the F1
 * read-only fallback card, plus dark, zh-Hant, RTL and 2.0 captures.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RulesGFinalTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.14-g-20261225").apply { mkdirs() }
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

    private fun routingRule(id: Long): RoutingRule = RoutingRule(
        id = id,
        matcher = RuleMatcher(MatcherKind.DOMAIN, "r$id.example"),
        action = RuleAction.PROXY,
        order = (id - 1).toInt(),
    )

    private fun viewModel(
        preset: RoutePreset,
        rules: List<RoutingRule> = listOf(routingRule(1L)),
    ): RulesViewModel {
        val repo = FakeRules().apply { rules.forEach { seed(it) } }
        return RulesViewModel(
            repository = repo,
            flowLog = FakeFlowLog(emptyList()),
            preferences = FakePreferences(routePresetValue = preset),
            ruleSets = NoRuleSets,
            packStore = NoRulePacks,
            ruleSetUpdates = NoRuleSetUpdates,
            ruleHits = NoRuleHits,
            undo = RecordingUndo(),
            siteLockRepository = SiteLockRepository(FakeSiteLocks()),
        )
    }

    @Test
    fun `final rules overview captures light and dark`() {
        val vm = viewModel(RoutePreset.BYPASS_MAINLAND, emptyList())
        var dark by mutableStateOf(false)
        rule.setContent {
            StarveilTheme(darkTheme = dark) {
                Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                    RulesScreen(viewModel = vm)
                }
            }
        }
        rule.waitUntil(5_000) {
            rule.onAllNodes(hasTestTag("rules-mode-card"), useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        capture("g-rules-overview-1.0-en-light")
        dark = true
        rule.waitForIdle()
        capture("g-rules-overview-1.0-en-dark")
    }

    @Test
    @Config(qualifiers = "zh-rTW-w360dp-h800dp-xxhdpi")
    fun `final rules overview captures zh Hant`() {
        val vm = viewModel(RoutePreset.GLOBAL_PROXY, emptyList())
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                    RulesScreen(viewModel = vm)
                }
            }
        }
        rule.waitUntil(5_000) {
            rule.onAllNodes(hasTestTag("rules-mode-card"), useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        capture("g-rules-overview-1.0-zh-hant-light")
    }

    @Test
    fun `final custom rules fallback spacing follows D1 and captures light dark 2_0`() {
        val vm = viewModel(RoutePreset.GLOBAL_PROXY, listOf(routingRule(1L)))
        var dark by mutableStateOf(false)
        var scale by mutableFloatStateOf(1f)
        rule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                StarveilTheme(darkTheme = dark) {
                    Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        RulesCustomScreen(viewModel = vm)
                    }
                }
            }
        }
        rule.waitUntil(5_000) {
            rule.onAllNodes(hasTestTag("rules-fallback-card"), useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        rule.waitForIdle()

        val row = rule.onNode(hasContentDescription("Domain: r1.example", substring = true), useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val fallback = rule.onNodeWithTag("rules-fallback-card", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val footnote = rule.onNodeWithTag("rules-fallback-footnote", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertEquals(
            "D1: rules card → fallback card is cardGap (12dp)",
            StarveilSpacing.cardGap.value,
            (fallback.top - row.bottom).value,
            1.5f,
        )
        assertEquals(
            "D1: fallback card → footnote is sm (8dp)",
            StarveilSpacing.sm.value,
            (footnote.top - fallback.bottom).value,
            1.5f,
        )
        capture("g-rules-custom-1.0-en-light")

        dark = true
        rule.waitForIdle()
        capture("g-rules-custom-1.0-en-dark")

        dark = false
        scale = 2.0f
        rule.waitForIdle()
        capture("g-rules-custom-2.0-en-light")
    }

    @Test
    @Config(qualifiers = "zh-rTW-w360dp-h800dp-xxhdpi")
    fun `final custom rules captures zh Hant`() {
        val vm = viewModel(RoutePreset.GLOBAL_DIRECT, listOf(routingRule(1L)))
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                    RulesCustomScreen(viewModel = vm)
                }
            }
        }
        rule.waitUntil(5_000) {
            rule.onAllNodes(hasTestTag("rules-fallback-card"), useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        capture("g-rules-custom-1.0-zh-hant-light")
    }

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
    fun `final custom rules captures zh RTL`() {
        val vm = viewModel(RoutePreset.GLOBAL_PROXY, listOf(routingRule(1L)))
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                StarveilTheme(darkTheme = false) {
                    Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        RulesCustomScreen(viewModel = vm)
                    }
                }
            }
        }
        rule.waitUntil(5_000) {
            rule.onAllNodes(hasTestTag("rules-fallback-card"), useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        capture("g-rules-custom-1.0-zh-rtl-light")
    }
}
