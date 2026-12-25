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
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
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
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * F1: the fallback is its own read-only card, derived from the same preset
 * state as the footnote; three modes move the right value and the footnote
 * together. F2: rule order discs (Ø28, capped Ø36) and the dashed infinity
 * disc share one column so rule titles and the fallback title start at the
 * same x.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RulesF1F2Test {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.14-f-20261225").apply { mkdirs() }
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

    private fun rule(id: Long): RoutingRule = RoutingRule(
        id = id,
        matcher = RuleMatcher(MatcherKind.DOMAIN, "r$id.example"),
        action = RuleAction.PROXY,
        order = (id - 1).toInt(),
    )

    private fun vm(
        preset: RoutePreset,
        rules: List<RoutingRule> = listOf(rule(1L)),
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

    private fun setContent(
        vms: Map<RoutePreset, RulesViewModel>,
        preset: () -> RoutePreset,
        scale: () -> Float = { 1f },
        rtl: Boolean = false,
    ) {
        rule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(
                LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
                LocalDensity provides Density(base.density, scale()),
            ) {
                StarveilTheme {
                    Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        RulesCustomScreen(viewModel = vms.getValue(preset()))
                    }
                }
            }
        }
    }

    @Test
    fun `fallback card is read only and follows all three presets`() {
        val vms = RoutePreset.entries.associateWith { vm(it) }
        var preset by mutableStateOf(RoutePreset.GLOBAL_PROXY)
        setContent(vms, { preset })

        rule.waitUntil(5_000) {
            rule.onAllNodes(hasTestTag("rules-fallback-card"), useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        val subtitle = rule.activity.getString(R.string.rules_fallback_subtitle)
        val title = rule.activity.getString(R.string.rules_fallback_title)
        assertEquals("Matches no rule", subtitle)
        assertEquals("Matches no rule", rule.activity.getString(R.string.rules_fallback_subtitle))

        // Proxy for global proxy: right value, subtitle, footnote, a11y.
        rule.onNodeWithTag("rules-fallback-card").assertIsDisplayed()
        rule.onNodeWithTag("rules-fallback-value", useUnmergedTree = true)
            .assertTextEquals("Proxy")
        rule.onNodeWithText(subtitle, useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("rules-fallback-footnote", useUnmergedTree = true)
            .assertTextEquals(rule.activity.getString(R.string.rules_fallback_footnote_proxy))
        rule.onNodeWithContentDescription("$title, Proxy", useUnmergedTree = true).assertExists()
        // Read-only: no click target anywhere inside the card.
        rule.onAllNodes(
            hasClickAction() and hasAnyAncestor(hasTestTag("rules-fallback-card")),
            useUnmergedTree = true,
        ).assertCountEquals(0)
        capture("f1-fallback-proxy-1.0-en-light")

        // Bypass mainland still proxies, but the footnote names that preset.
        preset = RoutePreset.BYPASS_MAINLAND
        rule.waitForIdle()
        rule.onNodeWithTag("rules-fallback-value", useUnmergedTree = true)
            .assertTextEquals("Proxy")
        rule.onNodeWithTag("rules-fallback-footnote", useUnmergedTree = true)
            .assertTextEquals(rule.activity.getString(R.string.rules_fallback_footnote_bypass))
        capture("f1-fallback-bypass-1.0-en-light")

        // Global direct: both the value and the footnote move together.
        preset = RoutePreset.GLOBAL_DIRECT
        rule.waitForIdle()
        rule.onNodeWithTag("rules-fallback-value", useUnmergedTree = true)
            .assertTextEquals("Direct")
        rule.onNodeWithTag("rules-fallback-footnote", useUnmergedTree = true)
            .assertTextEquals(rule.activity.getString(R.string.rules_fallback_footnote_direct))
        rule.onNodeWithContentDescription("$title, Direct", useUnmergedTree = true).assertExists()
        capture("f1-fallback-direct-1.0-en-light")
    }

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
    fun `fallback copy is pinned in zh Hans`() {
        val vm = vm(RoutePreset.GLOBAL_PROXY)
        setContent(mapOf(RoutePreset.GLOBAL_PROXY to vm), { RoutePreset.GLOBAL_PROXY })
        rule.waitUntil(5_000) {
            rule.onAllNodes(hasTestTag("rules-fallback-card"), useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithText("未命中任何规则", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("rules-fallback-value", useUnmergedTree = true)
            .assertTextEquals("代理")
        rule.onNodeWithTag("rules-fallback-footnote", useUnmergedTree = true)
            .assertTextEquals("当前模式为全局代理，在规则页『模式』中修改。")
        rule.onNodeWithContentDescription("其余流量，代理", useUnmergedTree = true).assertExists()
        capture("f1-fallback-1.0-zh-light")
    }

    @Test
    @Config(qualifiers = "zh-rTW-w360dp-h800dp-xxhdpi")
    fun `fallback copy is pinned in zh Hant`() {
        val vm = vm(RoutePreset.GLOBAL_DIRECT)
        setContent(mapOf(RoutePreset.GLOBAL_DIRECT to vm), { RoutePreset.GLOBAL_DIRECT })
        rule.waitUntil(5_000) {
            rule.onAllNodes(hasTestTag("rules-fallback-card"), useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithText("未命中任何規則", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("rules-fallback-value", useUnmergedTree = true)
            .assertTextEquals("直連")
        rule.onNodeWithTag("rules-fallback-footnote", useUnmergedTree = true)
            .assertTextEquals("目前模式為全域直連，在規則頁『模式』中修改。")
        capture("f1-fallback-1.0-zh-hant-light")
    }

    @Test
    fun `disc column aligns rule title and fallback title and announces order`() {
        val vm = vm(RoutePreset.GLOBAL_PROXY, listOf(rule(1L)))
        setContent(mapOf(RoutePreset.GLOBAL_PROXY to vm), { RoutePreset.GLOBAL_PROXY })
        rule.waitUntil(5_000) {
            rule.onAllNodes(hasTestTag("rule-order-disc-1"), useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        val ruleDisc = rule.onNodeWithTag("rule-order-disc-1", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val fallbackDisc = rule.onNodeWithTag("rule-order-disc-fallback", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertEquals("rule disc is Ø28", 28f, (ruleDisc.right - ruleDisc.left).value, 0.6f)
        assertEquals("rule disc is Ø28", 28f, (ruleDisc.bottom - ruleDisc.top).value, 0.6f)
        assertEquals("fallback disc is Ø28", 28f, (fallbackDisc.right - fallbackDisc.left).value, 0.6f)
        assertEquals("fallback disc is Ø28", 28f, (fallbackDisc.bottom - fallbackDisc.top).value, 0.6f)
        assertEquals(
            "disc column left edges align",
            ruleDisc.left.value,
            fallbackDisc.left.value,
            0.6f,
        )
        val ruleTitle = rule.onNodeWithTag("rule-title-1", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val fallbackTitle = rule.onNodeWithTag("rules-fallback-title", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertEquals(
            "rule and fallback titles share x",
            ruleTitle.left.value,
            fallbackTitle.left.value,
            1f,
        )
        // No '#' anywhere on the row; TalkBack says the order word.
        assertTrue(
            "order is not prefixed with #",
            rule.onAllNodes(hasText("#1", substring = true), useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty(),
        )
        rule.onNodeWithContentDescription("Rule 1", useUnmergedTree = true).assertExists()
        rule.onNodeWithContentDescription("Fallback", useUnmergedTree = true).assertExists()
        capture("f2-discs-1.0-en-light")
    }

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
    fun `disc announces Chinese order and fallback`() {
        val vm = vm(RoutePreset.GLOBAL_PROXY, listOf(rule(1L)))
        setContent(mapOf(RoutePreset.GLOBAL_PROXY to vm), { RoutePreset.GLOBAL_PROXY })
        rule.waitUntil(5_000) {
            rule.onAllNodes(hasTestTag("rule-order-disc-1"), useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithContentDescription("第 1 条", useUnmergedTree = true).assertExists()
        rule.onNodeWithContentDescription("兜底", useUnmergedTree = true).assertExists()
    }

    @Test
    fun `one nine ten and one hundred rules keep the disc column aligned`() {
        val vms = listOf(1, 9, 10, 100).associateWith { count ->
            vm(RoutePreset.GLOBAL_PROXY, (1..count).map { rule(it.toLong()) })
        }
        var count by mutableStateOf(1)
        rule.setContent {
            StarveilTheme {
                Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                    RulesCustomScreen(viewModel = vms.getValue(count))
                }
            }
        }
        for (n in listOf(1, 9, 10, 100)) {
            count = n
            rule.waitForIdle()
            rule.waitUntil(5_000) {
                rule.onAllNodes(hasTestTag("rule-order-disc-1"), useUnmergedTree = true)
                    .fetchSemanticsNodes().isNotEmpty()
            }
            val firstDisc = rule.onNodeWithTag("rule-order-disc-1", useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
            val firstTitle = rule.onNodeWithTag("rule-title-1", useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
            val fallbackDisc = rule.onNodeWithTag("rule-order-disc-fallback", useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
            val fallbackTitle = rule.onNodeWithTag("rules-fallback-title", useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
            assertEquals("count $n disc width", 28f, (firstDisc.right - firstDisc.left).value, 0.6f)
            assertEquals(
                "count $n title x",
                firstTitle.left.value,
                fallbackTitle.left.value,
                1f,
            )
            assertEquals(
                "count $n disc column",
                firstDisc.left.value,
                fallbackDisc.left.value,
                0.6f,
            )
            if (n == 100) {
                rule.waitUntil(5_000) {
                    rule.onAllNodes(hasTestTag("rule-order-disc-100"), useUnmergedTree = true)
                        .fetchSemanticsNodes().isNotEmpty()
                }
                val lastDisc = rule.onNodeWithTag("rule-order-disc-100", useUnmergedTree = true)
                    .getUnclippedBoundsInRoot()
                assertEquals("three-digit disc stays Ø28", 28f, (lastDisc.right - lastDisc.left).value, 0.6f)
                val results = mutableListOf<TextLayoutResult>()
                rule.onAllNodesWithText("100", useUnmergedTree = true)[0]
                    .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
                val layout = results.first()
                assertEquals(1, layout.lineCount)
                assertEquals("100".length, layout.getLineEnd(0))
                assertFalse("three-digit number is not ellipsized", layout.isLineEllipsized(0))
                val textWidthDp = with(rule.density) { layout.size.width.toDp().value }
                assertTrue(
                    "three-digit text fits the Ø28 disc: $textWidthDp",
                    textWidthDp <= 28f,
                )
            }
            capture("f2-discs-$n-1.0-en-light")
        }
    }

    @Test
    fun `disc scales with font scale up to the 36dp cap`() {
        val vm = vm(RoutePreset.GLOBAL_PROXY, listOf(rule(1L)))
        var scale by mutableFloatStateOf(2.0f)
        setContent(mapOf(RoutePreset.GLOBAL_PROXY to vm), { RoutePreset.GLOBAL_PROXY }, { scale })
        rule.waitUntil(5_000) {
            rule.onAllNodes(hasTestTag("rule-order-disc-1"), useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        val ruleDisc = rule.onNodeWithTag("rule-order-disc-1", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val fallbackDisc = rule.onNodeWithTag("rule-order-disc-fallback", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertEquals("2.0 disc caps at Ø36", 36f, (ruleDisc.right - ruleDisc.left).value, 0.6f)
        assertEquals("2.0 disc caps at Ø36", 36f, (ruleDisc.bottom - ruleDisc.top).value, 0.6f)
        assertEquals("2.0 fallback disc caps at Ø36", 36f, (fallbackDisc.right - fallbackDisc.left).value, 0.6f)
        val ruleTitle = rule.onNodeWithTag("rule-title-1", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val fallbackTitle = rule.onNodeWithTag("rules-fallback-title", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertEquals("2.0 titles share x", ruleTitle.left.value, fallbackTitle.left.value, 1f)
        capture("f2-discs-2.0-en-light")
    }

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
    fun `disc column mirrors to start in RTL`() {
        val vm = vm(RoutePreset.GLOBAL_PROXY, listOf(rule(1L)))
        setContent(mapOf(RoutePreset.GLOBAL_PROXY to vm), { RoutePreset.GLOBAL_PROXY }, rtl = true)
        rule.waitUntil(5_000) {
            rule.onAllNodes(hasTestTag("rule-order-disc-1"), useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        val root = rule.onRoot().getUnclippedBoundsInRoot()
        val disc = rule.onNodeWithTag("rule-order-disc-1", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertTrue(
            "RTL disc sits on the start (right) side: ${disc.left} vs ${root.left}",
            disc.right.value > root.left.value + (root.right.value - root.left.value) / 2f,
        )
        capture("f2-discs-1.0-zh-rtl-light")
    }
}
