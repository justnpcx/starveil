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
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.data.repository.SiteLockRepository
import com.justnpcx.starveil.core.model.RoutePreset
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
 * B2: the two EntryRow consumers on the rules side — the index row
 * (RulesScreen) and the fallback row (custom rules) — at 2.0 in English.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EntryRowConsumersRulesTest {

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

    private fun layoutOf(text: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(text, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.first()
    }

    private fun vm(): RulesViewModel = RulesViewModel(
        repository = FakeRules(),
        flowLog = FakeFlowLog(emptyList()),
        preferences = FakePreferences(routePresetValue = RoutePreset.GLOBAL_PROXY),
        ruleSets = NoRuleSets,
        packStore = NoRulePacks,
        ruleSetUpdates = NoRuleSetUpdates,
        ruleHits = NoRuleHits,
        undo = RecordingUndo(),
        siteLockRepository = SiteLockRepository(FakeSiteLocks()),
    )

    @Test
    fun `rules index and fallback rows render at 2_0`() {
        var scale by mutableFloatStateOf(2.0f)
        val viewModel = vm()
        val flowTitle = rule.activity.getString(R.string.rules_flow_title)
        val fallbackTitle = rule.activity.getString(R.string.rules_fallback_title)
        var page by mutableFloatStateOf(0f)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        if (page == 0f) {
                            RulesScreen(viewModel = viewModel)
                        } else {
                            RulesCustomScreen(viewModel = viewModel)
                        }
                    }
                }
            }
        }
        rule.waitUntil(5_000) {
            rule.onAllNodes(hasScrollAction()).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNode(hasScrollAction()).performScrollToIndex(2)
        rule.waitForIdle()
        rule.onNode(hasScrollAction()).performScrollToNode(
            hasContentDescription(flowTitle, substring = true),
        )
        rule.waitForIdle()
        // IndexEntry merges its row into one TalkBack sentence
        // (rules_index_a11y = title, value, opens); the title Text itself is
        // inside clearAndSetSemantics, so its layout is asserted on the
        // component fixture test and here we assert the row's sentence.
        val indexDesc = rule.activity.getString(
            R.string.rules_index_a11y,
            flowTitle,
            rule.activity.getString(R.string.rules_index_flow_count, 0),
        )
        rule.onNode(hasContentDescription(indexDesc)).assertExists()
        capture("entryrow-consumer-rules-index-2.0-en")

        page = 1f
        rule.waitUntil(5_000) {
            rule.onAllNodes(hasText(fallbackTitle)).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNode(hasScrollAction()).performScrollToNode(hasText(fallbackTitle))
        rule.waitForIdle()
        if (rule.onAllNodes(hasText(fallbackTitle)).fetchSemanticsNodes().isEmpty()) {
            rule.onNode(hasScrollAction()).performScrollToNode(hasText(fallbackTitle))
            rule.waitForIdle()
        }
        val fallbackTitleLayout = layoutOf(fallbackTitle)
        assertTrue("fallback title <= 2 lines", fallbackTitleLayout.lineCount in 1..2)
        assertEquals(
            "fallback title whole",
            fallbackTitle.length,
            fallbackTitleLayout.getLineEnd(fallbackTitleLayout.lineCount - 1),
        )
        assertFalse(
            "fallback title not ellipsized",
            fallbackTitleLayout.isLineEllipsized(fallbackTitleLayout.lineCount - 1),
        )
        capture("entryrow-consumer-rules-fallback-2.0-en")
    }

    @Test
    fun `rules index entry passes its title and value directly into the shared row`() {
        val title = "Rules"
        val value = "12345678"
        var clicks by mutableFloatStateOf(0f)
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                    IndexEntry(title = title, value = value, onClick = { clicks += 1f })
                }
            }
        }
        rule.waitForIdle()
        val desc = rule.activity.getString(R.string.rules_index_a11y, title, value)
        rule.onNode(hasContentDescription(desc)).assertExists()
        val row = rule.onNode(hasContentDescription(desc)).getUnclippedBoundsInRoot()
        assertTrue("index row visible: $row", row.bottom.value > row.top.value)
        rule.onNode(hasContentDescription(desc)).performClick()
        rule.waitForIdle()
        assertEquals(1f, clicks, 0.01f)
    }
}
