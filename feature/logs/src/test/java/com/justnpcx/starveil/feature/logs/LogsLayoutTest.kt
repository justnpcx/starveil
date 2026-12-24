package com.justnpcx.starveil.feature.logs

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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.model.AppLogLevel
import com.justnpcx.starveil.core.model.AppLogLine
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
 * R-01: the large-font level chips used to size their Box to the Column's
 * remaining height (two fillMaxHeight fades as direct children), leaving the
 * five states 0dp tall at fontScale >= 1.3. Every state must stay laid out
 * below the chips and inside the screen at 1.0 / 1.3 / 1.5 / 2.0.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LogsLayoutTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.13-a-2026-12-24").apply { mkdirs() }
    }

    private val lines = listOf(
        AppLogLine(AppLogLevel.DEBUG, "kernel", "dns query ok", 1_000L, seq = 1L),
        AppLogLine(AppLogLevel.INFO, "kernel", "kernel started", 2_000L, seq = 2L),
        AppLogLine(AppLogLevel.WARN, "sing-box", "dial tcp i/o timeout", 3_000L, seq = 3L),
        AppLogLine(AppLogLevel.ERROR, "sing-box", "proxy handshake failed", 4_000L, seq = 4L),
    )

    private val states = listOf("loading", "empty", "logs", "error", "no-match")
    private val scales = listOf(1.0f, 1.3f, 1.5f, 2.0f)

    private fun stateFor(name: String): LogsUiState = when (name) {
        "loading" -> LogsUiState(loading = true, totalLines = 0)
        "empty" -> LogsUiState(loading = false, totalLines = 0)
        "logs" -> LogsUiState(
            lines = lines.asReversed(),
            totalLines = lines.size,
            loading = false,
        )
        "error" -> LogsUiState(loading = false, error = true, totalLines = 0)
        "no-match" -> LogsUiState(
            lines = emptyList(),
            query = "zzz",
            totalLines = lines.size,
            loading = false,
        )
        else -> error("unknown state $name")
    }

    private fun tagFor(state: String): String = when (state) {
        "loading" -> "logs-loading"
        "empty" -> "logs-empty"
        "logs" -> "logs-list"
        "error" -> "logs-error"
        "no-match" -> "logs-nomatch"
        else -> error("unknown state $state")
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

    private fun labelLayout(label: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(label, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.first()
    }

    private fun assertContentBelowChips(state: String, scale: Float) {
        val root = rule.onRoot().getUnclippedBoundsInRoot()
        val chips = rule.onNodeWithTag("logs-chips").getUnclippedBoundsInRoot()
        val content = rule.onNodeWithTag(tagFor(state), useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val height = (content.bottom - content.top).value
        assertTrue(
            "state=$state scale=$scale content height must be > 0, was $height",
            height > 0f,
        )
        assertTrue(
            "state=$state scale=$scale content must sit below the chips: " +
                "content.top=${content.top} chips.bottom=${chips.bottom}",
            content.top.value >= chips.bottom.value - 0.5f,
        )
        assertTrue(
            "state=$state scale=$scale content bottom ${content.bottom} must be on screen ${root.bottom}",
            content.bottom.value <= root.bottom.value + 0.5f,
        )
    }

    @Test
    fun `five states stay laid out below the chips at four font scales`() {
        var stateName by mutableStateOf("logs")
        var scale by mutableFloatStateOf(1.0f)
        var dark by mutableStateOf(false)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = dark) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg),
                    ) {
                        LogsContent(
                            state = stateFor(stateName),
                            onQueryChange = {},
                            onToggleLevel = {},
                            onRefresh = {},
                            onClearFilters = {},
                        )
                    }
                }
            }
        }
        scales.forEach { s ->
            scale = s
            states.forEach { state ->
                stateName = state
                rule.waitForIdle()
                assertContentBelowChips(state, s)
                capture("a-logs-$state-${String.format(Locale.US, "%.1f", s)}")
            }
        }
        // A: one dark screenshot of the changed surface.
        scale = 1.0f
        stateName = "logs"
        dark = true
        rule.waitForIdle()
        capture("a-logs-logs-1.0-dark")
    }

    @Test
    fun `error retry is clickable at 1_0 and 2_0`() {
        var scale by mutableFloatStateOf(1.0f)
        var retries = 0
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg),
                    ) {
                        LogsContent(
                            state = LogsUiState(loading = false, error = true, totalLines = 0),
                            onQueryChange = {},
                            onToggleLevel = {},
                            onRefresh = { retries++ },
                            onClearFilters = {},
                        )
                    }
                }
            }
        }
        listOf(1.0f, 2.0f).forEach { s ->
            scale = s
            rule.waitForIdle()
            assertContentBelowChips("error", s)
            rule.onNodeWithText("Retry").assertIsDisplayed().performClick()
            rule.waitForIdle()
        }
        assertEquals(2, retries)
    }

    @Test
    fun `selected chip scrolls into view and labels stay whole at large font`() {
        var scale by mutableFloatStateOf(1.3f)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg),
                    ) {
                        LogsContent(
                            state = LogsUiState(
                                lines = lines.asReversed(),
                                levelFilter = AppLogLevel.ERROR,
                                totalLines = lines.size,
                                loading = false,
                            ),
                            onQueryChange = {},
                            onToggleLevel = {},
                            onRefresh = {},
                            onClearFilters = {},
                        )
                    }
                }
            }
        }
        listOf(1.3f, 1.5f, 2.0f).forEach { s ->
            scale = s
            rule.waitForIdle()
            val root = rule.onRoot().getUnclippedBoundsInRoot()
            val chip = rule.onNodeWithTag("log-chip-ERROR")
            chip.assertIsDisplayed()
            val bounds = chip.getUnclippedBoundsInRoot()
            assertTrue(
                "selected chip must be inside the screen at $s: $bounds root=$root",
                bounds.left.value >= root.left.value - 0.5f &&
                    bounds.right.value <= root.right.value + 0.5f,
            )
            val layout = labelLayout("ERROR")
            assertFalse("ERROR must not be clipped at $s", layout.didOverflowWidth)
            assertEquals("ERROR laid out whole at $s", "ERROR".length, layout.getLineEnd(0))
        }
    }

    @Test
    fun `chips stay five equal widths on one row at 1_0`() {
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
                        LogsContent(
                            state = LogsUiState(
                                lines = lines.asReversed(),
                                totalLines = lines.size,
                                loading = false,
                            ),
                            onQueryChange = {},
                            onToggleLevel = {},
                            onRefresh = {},
                            onClearFilters = {},
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
        val tags = listOf(
            "log-chip-all",
            "log-chip-DEBUG",
            "log-chip-INFO",
            "log-chip-WARN",
            "log-chip-ERROR",
        )
        val bounds = tags.map { rule.onNodeWithTag(it).getUnclippedBoundsInRoot() }
        val widths = bounds.map { (it.right - it.left).value }
        val expected = (328f - 16f) / 5f
        widths.forEachIndexed { index, width ->
            assertEquals("chip $index width at 1.0", expected, width, 0.6f)
        }
        val top = bounds.first().top.value
        val bottom = bounds.first().bottom.value
        bounds.forEachIndexed { index, b ->
            assertEquals("chip $index stays on one row", top, b.top.value, 0.5f)
            assertEquals("chip $index shares one row height", bottom, b.bottom.value, 0.5f)
        }
        listOf("All", "DEBUG", "INFO", "WARN", "ERROR").forEach { label ->
            val layout = labelLayout(label)
            assertFalse("$label not clipped at 1.0", layout.didOverflowWidth)
            assertEquals("$label laid out whole at 1.0", label.length, layout.getLineEnd(0))
        }
        assertEquals("row starts on the page margin", 16f, bounds.first().left.value, 0.5f)
        assertEquals("row ends on the page margin", 344f, bounds.last().right.value, 0.5f)
    }
}
