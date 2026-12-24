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
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * B3a (R-04a): Connections filters are three equal chips on one row at
 * 1.0/1.3 and a FlowRow at 1.5/2.0; labels stay whole, a single over-wide
 * selected value ellipsizes while TalkBack keeps the full text, and dropdown
 * items follow the same rule.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ConnectionsFiltersLayoutTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.13-b-2026-12-24").apply { mkdirs() }
    }

    private val sample = ConnectionsUiState(
        total = 3,
        loading = false,
        apps = listOf("com.example.browser"),
        nodes = listOf("Tokyo"),
        rules = listOf("geosite:cn"),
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

    private fun layoutOf(label: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(label, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.first()
    }

    private fun render(state: ConnectionsUiState, scale: Float) {
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg),
                    ) {
                        ConnectionsFiltersSection(
                            state = state,
                            appLabels = emptyMap(),
                            onOnlyActive = {},
                            onApp = {},
                            onNode = {},
                            onRule = {},
                        )
                    }
                }
            }
        }
    }

    @Test
    fun `1_0 and 1_3 keep three equal chips on one row`() {
        var scale by mutableFloatStateOf(1.0f)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg),
                    ) {
                        ConnectionsFiltersSection(
                            state = sample,
                            appLabels = emptyMap(),
                            onOnlyActive = {},
                            onApp = {},
                            onNode = {},
                            onRule = {},
                        )
                    }
                }
            }
        }
        listOf(1.0f, 1.3f).forEach { s ->
            scale = s
            rule.waitForIdle()
            val labels = listOf("App: any", "Node: any", "Rule: any")
            val bounds = labels.map { rule.onNodeWithText(it).getUnclippedBoundsInRoot() }
            val widths = bounds.map { (it.right - it.left).value }
            val expected = (328f - 16f) / 3f
            widths.forEachIndexed { i, w ->
                assertEquals("filter $i width at $s", expected, w, 0.8f)
                assertEquals("filter $i stays on one row at $s", bounds[0].top.value, bounds[i].top.value, 0.5f)
            }
            labels.forEach { label ->
                val layout = layoutOf(label)
                assertEquals("$label one line at $s", 1, layout.lineCount)
                assertEquals("$label whole at $s", label.length, layout.getLineEnd(0))
                assertFalse("$label not clipped at $s", layout.isLineEllipsized(0))
            }
            capture("b3a-connections-filters-${String.format(Locale.US, "%.1f", s)}")
        }
    }

    @Test
    fun `2_0 filters wrap in a FlowRow with whole labels`() {
        render(sample, 2f)
        rule.waitForIdle()
        val labels = listOf("App: any", "Node: any", "Rule: any")
        val bounds = labels.map { rule.onNodeWithText(it).getUnclippedBoundsInRoot() }
        val root = rule.onRoot().getUnclippedBoundsInRoot()
        bounds.forEachIndexed { i, b ->
            assertTrue("filter $i on screen: $b vs $root", b.left >= root.left && b.right <= root.right)
            assertTrue("filter $i width is content width", (b.right - b.left).value < 328f)
        }
        val tops = bounds.map { it.top.value }
        assertTrue("FlowRow must wrap these three labels at 2.0: $tops", tops.distinct().size >= 2)
        labels.forEach { label ->
            val layout = layoutOf(label)
            assertEquals("$label one line at 2.0", 1, layout.lineCount)
            assertEquals("$label whole at 2.0", label.length, layout.getLineEnd(0))
            assertFalse("$label not clipped at 2.0", layout.isLineEllipsized(0))
        }
        capture("b3a-connections-filters-2.0")
    }

    @Test
    fun `over-wide selected value ellipsizes and keeps full TalkBack text`() {
        val longValue = "com.example.very.long.package.name.for.filtering"
        val longOption = "com.example.another.extremely.long.package.name.for.menu"
        val state = sample.copy(
            filters = ConnectionsFilters(app = longValue, onlyActive = true),
            apps = listOf(longValue, longOption),
        )
        render(state, 2f)
        rule.waitForIdle()
        val root = rule.onRoot().getUnclippedBoundsInRoot()
        val chip = rule.onNodeWithText(longValue)
        val chipBounds = chip.getUnclippedBoundsInRoot()
        assertTrue("chip stays on screen: $chipBounds vs $root", chipBounds.right.value <= root.right.value + 0.5f)
        val layout = layoutOf(longValue)
        assertEquals("over-wide value is one line", 1, layout.lineCount)
        assertTrue(
            "over-wide value must ellipsize visibly",
            layout.isLineEllipsized(0),
        )
        val fullText = chip.fetchSemanticsNode().config[SemanticsProperties.Text]
        assertTrue(
            "TalkBack keeps the full value, got $fullText",
            fullText.any { it.text == longValue },
        )
        capture("b3a-connections-long-selected-2.0")
        // Dropdown items: same law — one line ellipsis, full semantics text.
        chip.performClick()
        rule.waitForIdle()
        val option = rule.onNodeWithText(longOption, useUnmergedTree = true)
        val optionLayout = layoutOf(longOption)
        assertEquals("dropdown option is one line", 1, optionLayout.lineCount)
        assertTrue(
            "dropdown option ellipsizes visibly",
            optionLayout.isLineEllipsized(0),
        )
        val optionSemantics = option.fetchSemanticsNode().config[SemanticsProperties.Text]
        assertTrue(
            "dropdown option TalkBack text is full",
            optionSemantics.any { it.text == longOption },
        )
    }
}
