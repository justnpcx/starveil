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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.data.repository.SiteLockRepository
import com.justnpcx.starveil.core.model.AppRoute
import com.justnpcx.starveil.core.model.FlowOutcome
import com.justnpcx.starveil.core.model.FlowRecord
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
 * F3: the rules index right column carries a short unit on every row, the
 * right edges line up, and the full value survives at 2.0. F4: mode
 * subtitles carry no sentence period; group footnotes do.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RulesF3F4Test {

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

    private fun flowRecord(index: Int): FlowRecord = FlowRecord(
        connectionId = index.toString(),
        destination = "flow$index.example",
        domain = "flow$index.example",
        rule = "final",
        outcome = FlowOutcome.PROXY,
        createdAtMs = 1_700_000_000_000L + index,
    )

    private fun vm(): RulesViewModel {
        val repo = FakeRules().apply {
            seed(
                RoutingRule(
                    id = 1L,
                    matcher = RuleMatcher(MatcherKind.DOMAIN, "one.example"),
                    action = RuleAction.PROXY,
                    order = 0,
                ),
            )
        }
        val prefs = FakePreferences(
            perApp = mapOf("com.example.bank" to AppRoute.Direct, "com.example.chat" to AppRoute.Node(1L)),
            subscribedPacks = setOf("ads_enhanced"),
            routePresetValue = RoutePreset.GLOBAL_PROXY,
        )
        return RulesViewModel(
            repository = repo,
            flowLog = FakeFlowLog((1..3).map { flowRecord(it) }),
            preferences = prefs,
            ruleSets = NoRuleSets,
            packStore = NoRulePacks,
            ruleSetUpdates = NoRuleSetUpdates,
            ruleHits = NoRuleHits,
            undo = RecordingUndo(),
            siteLockRepository = SiteLockRepository(FakeSiteLocks()),
        )
    }

    private fun render(scale: () -> Float = { 1f }) {
        val viewModel = vm()
        rule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, scale())) {
                StarveilTheme {
                    Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        RulesScreen(viewModel = viewModel)
                    }
                }
            }
        }
        rule.waitUntil(5_000) {
            rule.onAllNodes(hasTestTag("rules-index-card"), useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun assertValueFull(value: String) {
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(value, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        val layout = results.first()
        assertEquals("$value stays on one line", 1, layout.lineCount)
        assertEquals("$value is whole", value.length, layout.getLineEnd(0))
        assertFalse("$value is not ellipsized", layout.isLineEllipsized(0))
    }

    @Test
    fun `rules index right column carries short units and shares one right edge`() {
        render()
        val expected = listOf("1 pack", "2 apps", "5 rules", "1 rule", "0 sites", "3 entries")
        val values = rule.onAllNodesWithTag("entry-row-value", useUnmergedTree = true)
        assertEquals("six index values", 6, values.fetchSemanticsNodes().size)
        val bounds = (0 until 6).map { values[it].getUnclippedBoundsInRoot() }
        for (i in 0 until 6) {
            assertEquals(
                "value right edges align (row $i)",
                bounds[0].right.value,
                bounds[i].right.value,
                1f,
            )
        }
        expected.forEach { assertValueFull(it) }
        capture("f3-index-1.0-en-light")
    }

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
    fun `zh Hans index units use ge and tiao`() {
        render()
        listOf("1 个", "2 个", "5 条", "1 条", "0 个", "3 条").forEach {
            rule.onNodeWithText(it, useUnmergedTree = true).assertExists()
        }
        capture("f3-index-1.0-zh-light")
    }

    @Test
    @Config(qualifiers = "zh-rTW-w360dp-h800dp-xxhdpi")
    fun `zh Hant index units use ge and tiao`() {
        render()
        listOf("1 個", "2 個", "5 條", "1 條", "0 個", "3 條").forEach {
            rule.onNodeWithText(it, useUnmergedTree = true).assertExists()
        }
        capture("f3-index-1.0-zh-hant-light")
    }

    @Test
    fun `2_0 keeps every value whole`() {
        var scale by mutableFloatStateOf(2.0f)
        render { scale }
        rule.onNodeWithTag("rules-list").performScrollToNode(hasTestTag("rules-index-card"))
        rule.waitForIdle()
        listOf("1 pack", "2 apps", "5 rules", "1 rule", "0 sites", "3 entries").forEach {
            assertValueFull(it)
        }
        capture("f3-index-2.0-en-light")
    }

    @Test
    fun `mode subtitles have no period and footnotes do`() {
        render()
        val subs = listOf(
            R.string.rules_preset_desc,
            R.string.rules_preset_proxy_desc,
            R.string.rules_preset_direct_desc,
        )
        subs.forEach { id ->
            val text = rule.activity.getString(id)
            assertFalse("subtitle must not end with a period: $text", text.endsWith("."))
            rule.onNodeWithText(text, useUnmergedTree = true).assertExists()
        }
        val footnotes = listOf(
            R.string.rules_lan_footnote,
            R.string.rules_block_ads_desc,
            R.string.rules_notation_footnote,
        )
        footnotes.forEach { id ->
            val text = rule.activity.getString(id)
            assertTrue("footnote ends with a period: $text", text.endsWith("."))
        }
        assertTrue(
            rule.activity.getString(R.string.rules_lan_footnote).endsWith("."),
        )
        capture("f4-mode-1.0-en-light")
    }

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
    fun `mode subtitles and footnotes follow the period law in zh Hans`() {
        render()
        val subs = listOf(
            R.string.rules_preset_desc,
            R.string.rules_preset_proxy_desc,
            R.string.rules_preset_direct_desc,
        )
        subs.forEach { id ->
            val text = rule.activity.getString(id)
            assertFalse("subtitle must not end with 。: $text", text.endsWith("。"))
            assertFalse("subtitle must not end with .: $text", text.endsWith("."))
        }
        assertTrue(rule.activity.getString(R.string.rules_lan_footnote).endsWith("。"))
        assertTrue(rule.activity.getString(R.string.rules_block_ads_desc).endsWith("。"))
        assertTrue(rule.activity.getString(R.string.rules_notation_footnote).endsWith("。"))
        capture("f4-mode-1.0-zh-light")
    }

    @Test
    @Config(qualifiers = "zh-rTW-w360dp-h800dp-xxhdpi")
    fun `mode subtitles and footnotes follow the period law in zh Hant`() {
        render()
        val subs = listOf(
            R.string.rules_preset_desc,
            R.string.rules_preset_proxy_desc,
            R.string.rules_preset_direct_desc,
        )
        subs.forEach { id ->
            val text = rule.activity.getString(id)
            assertFalse("subtitle must not end with 。: $text", text.endsWith("。"))
            assertFalse("subtitle must not end with .: $text", text.endsWith("."))
        }
        assertTrue(rule.activity.getString(R.string.rules_lan_footnote).endsWith("。"))
        assertTrue(rule.activity.getString(R.string.rules_block_ads_desc).endsWith("。"))
        assertTrue(rule.activity.getString(R.string.rules_notation_footnote).endsWith("。"))
        capture("f4-mode-1.0-zh-hant-light")
    }
}
