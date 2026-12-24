package com.justnpcx.starveil.core.ui.components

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
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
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
 * B3f (R-04f): EntryRow lets the title take two lines so "Everything else"
 * stays whole; the numeric value keeps its cap and is never ellipsized, and a
 * title longer than two lines ends in a visible ellipsis instead of clipping.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EntryRowReadabilityTest {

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

    private fun layoutOf(text: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(text, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.first()
    }

    @Test
    fun `1_0 and 1_3 fallback row stays on one line`() {
        var scale by mutableFloatStateOf(1.0f)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg)
                            .padding(horizontal = StarveilSpacing.pageMargin, vertical = StarveilSpacing.md),
                    ) {
                        StarveilEntryRow(
                            title = "Everything else",
                            value = "Direct",
                            onClick = {},
                        )
                    }
                }
            }
        }
        listOf(1.0f, 1.3f).forEach { s ->
            scale = s
            rule.waitForIdle()
            val titleLayout = layoutOf("Everything else")
            assertEquals("title one line at $s", 1, titleLayout.lineCount)
            assertEquals("title whole at $s", "Everything else".length, titleLayout.getLineEnd(0))
            assertFalse("title not ellipsized at $s", titleLayout.isLineEllipsized(0))
            val valueLayout = layoutOf("Direct")
            assertEquals("value one line at $s", 1, valueLayout.lineCount)
            assertEquals("value whole at $s", "Direct".length, valueLayout.getLineEnd(0))
            capture("b3f-entryrow-${String.format(java.util.Locale.US, "%.1f", s)}")
        }
    }

    @Test
    fun `2_0 fallback title is whole and numeric value keeps its width`() {
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, 2f)) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg)
                            .padding(horizontal = StarveilSpacing.pageMargin, vertical = StarveilSpacing.md),
                    ) {
                        StarveilEntryRow(
                            title = "Everything else",
                            value = "Direct",
                            onClick = {},
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
        val titleLayout = layoutOf("Everything else")
        assertTrue("fallback title <= 2 lines", titleLayout.lineCount in 1..2)
        assertEquals("Everything else laid out whole", "Everything else".length, titleLayout.getLineEnd(titleLayout.lineCount - 1))
        for (line in 0 until titleLayout.lineCount) {
            assertFalse("title line $line not ellipsized", titleLayout.isLineEllipsized(line))
        }
        val valueLayout = layoutOf("Direct")
        assertEquals("Direct one line", 1, valueLayout.lineCount)
        assertEquals("Direct whole", "Direct".length, valueLayout.getLineEnd(0))
        assertFalse("Direct not ellipsized", valueLayout.isLineEllipsized(0))
        val titleBounds = rule.onNodeWithText("Everything else", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val valueBounds = rule.onNodeWithText("Direct", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("title does not overlap value", titleBounds.right.value <= valueBounds.left.value + 0.5f)
        assertTrue(
            "value within cap",
            (valueBounds.right - valueBounds.left).value <= StarveilSpacing.entryRowValueMaxWidth.value + 0.6f,
        )
        capture("b3f-entryrow-2.0")
    }

    @Test
    fun `2_0 numeric value is never ellipsized and over-long title shows ellipsis`() {
        val longTitle = "A title that is deliberately long enough to need a third line at font scale two point zero"
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, 2f)) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg)
                            .padding(horizontal = StarveilSpacing.pageMargin, vertical = StarveilSpacing.md),
                    ) {
                        androidx.compose.foundation.layout.Column {
                            StarveilEntryRow(
                                title = "Rules configured",
                                value = "1234",
                                onClick = {},
                            )
                            StarveilEntryRow(
                                title = longTitle,
                                value = "9",
                                onClick = {},
                            )
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        val numeric = layoutOf("1234")
        assertEquals("numeric value one line", 1, numeric.lineCount)
        assertEquals("numeric value whole", 4, numeric.getLineEnd(0))
        assertFalse("numeric value not ellipsized", numeric.isLineEllipsized(0))
        val valueBounds = rule.onNodeWithText("1234", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val numericWidthDp = with(rule.activity.resources.displayMetrics) {
            numeric.size.width / density
        }
        assertEquals(
            "value box hugs the number's actual width",
            numericWidthDp,
            (valueBounds.right - valueBounds.left).value,
            1.5f,
        )
        val titleLayout = layoutOf(longTitle)
        assertEquals("over-long title caps at two lines", 2, titleLayout.lineCount)
        assertTrue("over-long title shows a visible ellipsis", titleLayout.isLineEllipsized(1))
    }
}
