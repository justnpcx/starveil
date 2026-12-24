package com.justnpcx.starveil.feature.rules

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.model.MatcherKind
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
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
 * B1 (R-02): the four matcher tiles at 2.0 wrap to two lines inside equal-height
 * tiles, with no ellipsis; 1.0 and 1.3 stay one line in 48dp tiles.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RuleEditorMatcherTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.13-b-2026-12-24").apply { mkdirs() }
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

    private fun layoutOf(label: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(label, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.first()
    }

    private fun kindPairs(): List<Pair<MatcherKind, String>> = listOf(
        MatcherKind.DOMAIN_SUFFIX to R.string.rules_kind_domain_suffix,
        MatcherKind.DOMAIN to R.string.rules_kind_domain,
        MatcherKind.DOMAIN_KEYWORD to R.string.rules_kind_domain_keyword,
        MatcherKind.IP_CIDR to R.string.rules_kind_ip_cidr,
    ).map { (kind, res) -> kind to rule.activity.getString(res) }

    private var scaleState = mutableFloatStateOf(1f)
    private var contentSet = false

    private fun renderAt(scale: Float) {
        if (!contentSet) {
            contentSet = true
            rule.setContent {
                val base = LocalDensity.current
                StarveilTheme(darkTheme = false) {
                    CompositionLocalProvider(LocalDensity provides Density(base.density, scaleState.value)) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(StarveilColors.bg)
                                .padding(
                                    horizontal = StarveilSpacing.pageMargin,
                                    vertical = StarveilSpacing.lg,
                                ),
                        ) {
                            MatcherGrid(selected = MatcherKind.DOMAIN_SUFFIX, onSelect = {})
                        }
                    }
                }
            }
        }
        rule.runOnIdle { scaleState.value = scale }
        rule.waitForIdle()
    }

    @Test
    fun `2_0 labels wrap in two lines and rows share one height`() {
        renderAt(2f)
        kindPairs().forEach { (kind, label) ->
            val layout = layoutOf(label)
            assertTrue("$label must fit in <= 2 lines at 2.0", layout.lineCount in 1..2)
            assertEquals(
                "$label must be laid out whole at 2.0",
                label.length,
                layout.getLineEnd(layout.lineCount - 1),
            )
            for (line in 0 until layout.lineCount) {
                assertFalse("$label line $line must not be ellipsized", layout.isLineEllipsized(line))
            }
            val tile = rule.onNodeWithTag("matcher-${kind.name}").getUnclippedBoundsInRoot()
            val text = rule.onNodeWithText(label, useUnmergedTree = true).getUnclippedBoundsInRoot()
            assertTrue("$label text left inside tile: $text vs $tile", text.left >= tile.left)
            assertTrue("$label text right inside tile: $text vs $tile", text.right <= tile.right)
            assertTrue("$label text top inside tile: $text vs $tile", text.top >= tile.top)
            assertTrue("$label text bottom inside tile: $text vs $tile", text.bottom <= tile.bottom)
        }
        val first = rule.onNodeWithTag("matcher-DOMAIN").getUnclippedBoundsInRoot()
        val second = rule.onNodeWithTag("matcher-DOMAIN_SUFFIX").getUnclippedBoundsInRoot()
        assertEquals("both tiles on a row share one height", first.bottom - first.top, second.bottom - second.top)
        val third = rule.onNodeWithTag("matcher-DOMAIN_KEYWORD").getUnclippedBoundsInRoot()
        val fourth = rule.onNodeWithTag("matcher-IP_CIDR").getUnclippedBoundsInRoot()
        assertEquals("both tiles on the second row share one height", third.bottom - third.top, fourth.bottom - fourth.top)
        assertTrue("2.0 tiles grow past 48dp", (first.bottom - first.top).value > 48f)
        capture("b1-matcher-2.0-en")
    }

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
    fun `2_0 zh Hans labels wrap and stay whole`() {
        renderAt(2f)
        kindPairs().forEach { (kind, label) ->
            val layout = layoutOf(label)
            assertTrue("$label must fit in <= 2 lines at 2.0", layout.lineCount in 1..2)
            assertEquals(label.length, layout.getLineEnd(layout.lineCount - 1))
            for (line in 0 until layout.lineCount) {
                assertFalse("$label must not be ellipsized", layout.isLineEllipsized(line))
            }
            val tile = rule.onNodeWithTag("matcher-${kind.name}").getUnclippedBoundsInRoot()
            val text = rule.onNodeWithText(label, useUnmergedTree = true).getUnclippedBoundsInRoot()
            assertTrue("$label inside tile: $text vs $tile", text.left >= tile.left && text.right <= tile.right)
            assertTrue("$label inside tile vertically", text.top >= tile.top && text.bottom <= tile.bottom)
        }
        capture("b1-matcher-2.0-zh-Hans")
    }

    @Test
    fun `1_0 and 1_3 stay one line in 48dp tiles`() {
        listOf(1.0f, 1.3f).forEach { s ->
            renderAt(s)
            kindPairs().forEach { (_, label) ->
                val layout = layoutOf(label)
                assertEquals("$label one line at $s", 1, layout.lineCount)
                assertEquals(label.length, layout.getLineEnd(0))
                assertFalse("$label not clipped at $s", layout.isLineEllipsized(0))
            }
            val tile = rule.onNodeWithTag("matcher-DOMAIN").getUnclippedBoundsInRoot()
            assertEquals("$s tile is the 48dp target", 48f, (tile.bottom - tile.top).value, 0.6f)
            capture("b1-matcher-${String.format(java.util.Locale.US, "%.1f", s)}-en")
        }
    }
}
