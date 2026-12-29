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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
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
 * 1.0.15 E P2: RuleEditor's own top bar follows the B2 large-font law —
 * below 1.5 one row; at 1.5/2.0 the title takes the remaining width, may wrap
 * to two lines and is never silently cut; back stays reachable.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RuleEditorTopBarTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.22-e-20261229").apply { mkdirs() }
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
    fun `rule editor title follows the large font law and back stays clickable`() {
        var scale by mutableFloatStateOf(1.0f)
        var done by mutableIntStateOf(0)
        val title = rule.activity.getString(R.string.rules_new)
        val back = rule.activity.getString(R.string.rules_cancel)
        val viewModel = vm()
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        RuleEditorScreen(ruleId = 0L, onDone = { done++ }, viewModel = viewModel)
                    }
                }
            }
        }
        rule.waitUntil(5_000) {
            rule.onAllNodes(androidx.compose.ui.test.hasTestTag("rule-editor-title"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        val bar = rule.onNodeWithTag("rule-editor-topbar").getUnclippedBoundsInRoot()
        assertEquals("rule editor bar height", 52f, (bar.bottom - bar.top).value, 1f)
        val titleBounds1 = rule.onNodeWithTag("rule-editor-title", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertEquals("rule editor title x", 56f, titleBounds1.left.value, 1f)
        val backBounds1 = rule.onNodeWithContentDescription(back, useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertEquals("rule editor back left", 4f, backBounds1.left.value, 1f)
        assertEquals("rule editor back width", 44f, (backBounds1.right - backBounds1.left).value, 1f)
        assertEquals("rule editor back height", 44f, (backBounds1.bottom - backBounds1.top).value, 1f)
        val chevron = rule.onNodeWithTag("back-chevron", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertEquals("rule editor chevron x", 16f, chevron.left.value, 1f)
        assertEquals("rule editor chevron size", 20f, (chevron.right - chevron.left).value, 1f)
        capture("e1-rule-editor-1.0-en-ltr-light")
        fun titleLayout(): TextLayoutResult {
            val results = mutableListOf<TextLayoutResult>()
            rule.onNodeWithTag("rule-editor-title", useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
            return results.first()
        }
        listOf(1.0f, 1.3f).forEach { s ->
            scale = s
            rule.waitForIdle()
            val layout = titleLayout()
            assertEquals("$s title stays one line", 1, layout.lineCount)
            assertEquals("$s title whole", title.length, layout.getLineEnd(0))
            assertFalse("$s title not ellipsized", layout.isLineEllipsized(0))
        }
        listOf(1.5f, 2.0f).forEach { s ->
            scale = s
            rule.waitForIdle()
            val layout = titleLayout()
            assertTrue("$s title fits <= 2 lines: ${layout.lineCount}", layout.lineCount in 1..2)
            assertEquals(
                "$s title whole",
                title.length,
                layout.getLineEnd(layout.lineCount - 1),
            )
            assertFalse(
                "$s title not ellipsized",
                layout.isLineEllipsized(layout.lineCount - 1),
            )
            val titleBounds = rule.onNodeWithTag("rule-editor-title", useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
            val backBounds = rule.onNodeWithContentDescription(back, useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
            assertTrue(
                "$s title does not overlap the back action: title=$titleBounds back=$backBounds",
                backBounds.right.value <= titleBounds.left.value + 1f,
            )
            assertTrue("$s title stays on screen: $titleBounds", titleBounds.right.value <= 360f)
            capture("e1-rule-editor-${if (s == 1.5f) "1.5" else "2.0"}-en-ltr-light")
        }
        scale = 1.0f
        rule.waitForIdle()
        rule.onNodeWithContentDescription(back, useUnmergedTree = true).performClick()
        rule.waitForIdle()
        assertEquals("back action closes a clean editor", 1, done)
    }
}
