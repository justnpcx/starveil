package com.justnpcx.starveil.feature.logs

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.kernel.LogStream
import com.justnpcx.starveil.core.model.AppLogLevel
import com.justnpcx.starveil.core.model.AppLogLine
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Logs is a secondary page (A z45①): 52dp bar, title slot → search 12 (the
 * 2dp progress slot counts toward it), search → chip row 12 and chip row →
 * first log line 12 — the control stack runs at one 12dp step.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class D1LogsSpacingTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/evidence/1.0.15").apply { mkdirs() }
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

    private fun gap(message: String, expected: Float, actual: Float) {
        assertEquals(message, expected, actual, 1f)
    }

    @Test
    fun `logs page control stack follows the D1 tokens at 1_0`() {
        val lines = listOf(
            AppLogLine(AppLogLevel.INFO, "kernel", "kernel started", 2_000L, seq = 2L),
            AppLogLine(AppLogLevel.ERROR, "sing-box", "proxy handshake failed", 4_000L, seq = 4L),
        )
        val viewModel = LogsViewModel(
            object : LogStream {
                override val lines = flowOf(lines)
            },
        )
        var scale by mutableFloatStateOf(1f)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(StarveilSpacing.secondaryTopBarHeight)
                                .testTag("title-slot"),
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            LogsScreen(viewModel = viewModel)
                        }
                    }
                }
            }
        }
        for ((value, label) in listOf(1f to "1.0", 2f to "2.0")) {
            scale = value
            rule.waitForIdle()
            val title = rule.onNodeWithTag("title-slot").getUnclippedBoundsInRoot()
            val search = rule.onNodeWithTag("logs-search").getUnclippedBoundsInRoot()
            val chips = rule.onNodeWithTag("logs-chips").getUnclippedBoundsInRoot()
            val list = rule.onNodeWithTag("logs-list").getUnclippedBoundsInRoot()
            val firstLine = rule.onNodeWithText("proxy handshake failed", useUnmergedTree = true)
                .getUnclippedBoundsInRoot()

            gap("title→search at $label", 12f, (search.top - title.bottom).value)
            if (value == 1f) {
                gap("search→chips at $label", 12f, (chips.top - search.bottom).value)
                gap("chips→list top at $label", 0f, (list.top - chips.bottom).value)
                // 12dp list content padding + 4dp row vertical padding above the text.
                gap("chips→first log line text at $label", 16f, (firstLine.top - chips.bottom).value)
            }
            capture("a-logs-$label-en-light")
            capture("rescan-route-logs-$label-en-light")
        }
    }
}
