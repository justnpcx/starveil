package com.justnpcx.starveil.feature.rules

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.data.repository.SiteLockRepository
import com.justnpcx.starveil.core.model.RoutePreset
import com.justnpcx.starveil.core.model.RuleAction
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * D R-09: the fallback explanation is one parameterised sentence (current
 * value + where to change it), in three locales, direct and proxy states,
 * 2.0 and RTL; the page stays read-only.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FallbackScreenDTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.13-d-2026-12-24").apply { mkdirs() }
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

    private fun vm(preset: RoutePreset): RulesViewModel = RulesViewModel(
        repository = FakeRules(),
        flowLog = FakeFlowLog(emptyList()),
        preferences = FakePreferences(routePresetValue = preset),
        ruleSets = NoRuleSets,
        packStore = NoRulePacks,
        ruleSetUpdates = NoRuleSetUpdates,
        ruleHits = NoRuleHits,
        undo = RecordingUndo(),
        siteLockRepository = SiteLockRepository(FakeSiteLocks()),
    )

    private fun expectedExplanation(action: RuleAction): String {
        val actionLabel = rule.activity.getString(
            when (action) {
                RuleAction.DIRECT -> R.string.rules_action_direct
                else -> R.string.rules_action_proxy
            },
        )
        return rule.activity.getString(R.string.rules_fallback_explanation, actionLabel)
    }

    private fun assertTemplate() {
        val template = rule.activity.getString(R.string.rules_fallback_explanation)
        assertEquals("one placeholder", 1, Regex("%1\\\$s").findAll(template).count())
        assertEquals(
            "no other format specifiers",
            listOf("%1\$s"),
            Regex("%(\\d+\\$)?[-#+ 0,(]*\\d*(\\.\\d+)?[a-zA-Z%]")
                .findAll(template).map { it.value }.toList(),
        )
    }

    private fun assertReadOnly() {
        assertTrue(
            "fallback explanation page must stay read-only (no clickable targets)",
            rule.onAllNodes(hasClickAction()).fetchSemanticsNodes().isEmpty(),
        )
    }

    private fun renderStates(prefix: String, dark: Boolean = false, rtl: Boolean = false, scale: Float = 1f) {
        val directVm = vm(RoutePreset.GLOBAL_DIRECT)
        val proxyVm = vm(RoutePreset.GLOBAL_PROXY)
        var proxy by mutableStateOf(false)
        rule.setContent {
            val base = LocalDensity.current
            val direction = if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr
            CompositionLocalProvider(
                LocalLayoutDirection provides direction,
                LocalDensity provides Density(base.density, scale),
            ) {
                StarveilTheme(darkTheme = dark, pureBlack = dark) {
                    Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        RulesFallbackScreen(viewModel = if (proxy) proxyVm else directVm)
                    }
                }
            }
        }
        rule.waitForIdle()
        val direct = expectedExplanation(RuleAction.DIRECT)
        assertTrue(
            "direct explanation should be on screen ($prefix)",
            rule.onAllNodes(hasText(direct), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty(),
        )
        capture("d-r09-fallback-direct-$prefix")
        proxy = true
        rule.waitForIdle()
        val proxyText = expectedExplanation(RuleAction.PROXY)
        assertTrue(
            "proxy explanation should be on screen ($prefix)",
            rule.onAllNodes(hasText(proxyText), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty(),
        )
        capture("d-r09-fallback-proxy-$prefix")
    }

    private fun assertStatesAndCopy(prefix: String, expectChinese: Boolean) {
        val direct = expectedExplanation(RuleAction.DIRECT)
        val proxy = expectedExplanation(RuleAction.PROXY)
        if (expectChinese) {
            assertTrue("zh direct copy: $direct", direct.any { it.code > 127 })
            assertTrue("zh proxy copy: $proxy", proxy.any { it.code > 127 })
            assertFalse("no English copy fallback: $direct", direct.contains("Unmatched"))
            assertFalse("no English copy fallback: $proxy", proxy.contains("Unmatched"))
            assertTrue("mentions Mode: $direct", direct.contains("模式"))
            assertTrue("mentions Mode: $proxy", proxy.contains("模式"))
            assertNotEquals(direct, proxy)
        } else {
            assertTrue("en copy mentions the current value: $direct", direct.contains("Direct"))
            assertTrue("en copy mentions the current value: $proxy", proxy.contains("Proxy"))
            assertTrue("en copy mentions Mode: $proxy", proxy.contains("Mode"))
        }
        // The old duplicate desc + hint pair is gone: one sentence, shown once.
        assertEquals(
            "proxy explanation should appear exactly once ($prefix)",
            1,
            rule.onAllNodes(hasText(proxy), useUnmergedTree = true).fetchSemanticsNodes().size,
        )
        val unmatched = rule.onAllNodes(hasText("Unmatched", substring = true), useUnmergedTree = true)
            .fetchSemanticsNodes().size
        if (expectChinese) {
            assertEquals("no English copy fallback", 0, unmatched)
        } else {
            assertEquals("explanation must not be duplicated", 1, unmatched)
        }
        assertReadOnly()
        assertTemplate()
    }

    @Test
    fun `en direct and proxy render one merged explanation`() {
        renderStates("en")
        assertStatesAndCopy("en", expectChinese = false)
        // The direct state was on screen first; verify the proxy copy now.
        val proxy = expectedExplanation(RuleAction.PROXY)
        rule.onNodeWithText(proxy, useUnmergedTree = true).assertExists()
        assertEquals(1, rule.onAllNodes(hasText("Unmatched", substring = true), useUnmergedTree = true)
            .fetchSemanticsNodes().size)
    }

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
    fun `zh Hans direct and proxy render one merged explanation`() {
        renderStates("zh-Hans")
        assertStatesAndCopy("zh-Hans", expectChinese = true)
        rule.onNodeWithText(expectedExplanation(RuleAction.PROXY), useUnmergedTree = true).assertExists()
    }

    @Test
    @Config(qualifiers = "zh-rTW-w360dp-h800dp-xxhdpi")
    fun `zh Hant direct and proxy render one merged explanation`() {
        renderStates("zh-Hant")
        assertStatesAndCopy("zh-Hant", expectChinese = true)
        rule.onNodeWithText(expectedExplanation(RuleAction.PROXY), useUnmergedTree = true).assertExists()
    }

    @Test
    fun `2_0 wraps the full explanation without ellipsis`() {
        renderStates("2.0", scale = 2f)
        val proxy = expectedExplanation(RuleAction.PROXY)
        rule.onNodeWithText(proxy, useUnmergedTree = true).assertExists()
        val node = rule.onAllNodes(hasText(proxy), useUnmergedTree = true).onFirst()
        val results = mutableListOf<TextLayoutResult>()
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        val layout = results.first()
        assertTrue("2.0 explanation should wrap: ${layout.lineCount}", layout.lineCount >= 2)
        for (line in 0 until layout.lineCount) {
            assertFalse("line $line must not ellipsize", layout.isLineEllipsized(line))
        }
        assertReadOnly()
    }

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
    fun `RTL direct and proxy render and stay read only`() {
        renderStates("rtl", rtl = true)
        val proxy = expectedExplanation(RuleAction.PROXY)
        rule.onNodeWithText(proxy, useUnmergedTree = true).assertExists()
        val title = rule.onNodeWithText(rule.activity.getString(R.string.rules_fallback_title), useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val value = rule.onNodeWithText(
            rule.activity.getString(R.string.rules_action_proxy),
            useUnmergedTree = true,
        ).getUnclippedBoundsInRoot()
        assertTrue(
            "RTL title should sit right of the action value: ${title.left} vs ${value.left}",
            title.left > value.left,
        )
        assertReadOnly()
    }

    @Test
    fun `dark theme renders the explanation`() {
        renderStates("dark", dark = true)
        rule.onNodeWithText(expectedExplanation(RuleAction.PROXY), useUnmergedTree = true).assertExists()
        assertReadOnly()
    }
}
