package com.justnpcx.starveil.core.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.model.LatencyGrade
import com.justnpcx.starveil.core.model.ThemeColor
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.core.ui.theme.StarveilType
import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * P1-1: the latency pill's bed and ink are semantic in all five theme colours
 * and in both selection states. The rendered pill pixels must be identical
 * across themes; selected is the solid semantic capsule, unselected the
 * outline form.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LatencyPillThemeTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private data class State(val key: String, val label: String, val grade: LatencyGrade)

    private val states = listOf(
        State("good", "125 ms", LatencyGrade.GOOD),
        State("fair", "500 ms", LatencyGrade.FAIR),
        State("poor", "1200 ms", LatencyGrade.POOR),
        State("unknown", "—", LatencyGrade.UNKNOWN),
    )

    private var currentTheme by mutableStateOf(ThemeColor.entries.first())
    private var showGallery by mutableStateOf(false)

    @Test
    fun `pill colours do not change across the five themes`() {
        rule.setContent {
            if (showGallery) Gallery() else SoloSlot()
        }
        rule.waitForIdle()

        val density = rule.activity.resources.displayMetrics.density
        val themes = ThemeColor.entries
        var reference: Map<String, IntArray>? = null
        for (theme in themes) {
            rule.runOnUiThread { currentTheme = theme }
            rule.waitForIdle()
            val bitmap = capture()
            val crops = buildMap {
                for (selected in listOf(true, false)) {
                    val mode = if (selected) "sel" else "out"
                    for (state in states) {
                        put(
                            "$mode/${state.key}",
                            crop(bitmap, "pill-$mode-${state.key}", density),
                        )
                    }
                }
            }
            if (reference == null) {
                reference = crops
            } else {
                for ((key, expected) in reference) {
                    assertArrayEquals(
                        "pill $key changed under ${theme.name}",
                        expected,
                        crops.getValue(key),
                    )
                }
            }
        }

        // The gallery is the PR evidence: five themes, both selection states.
        rule.runOnUiThread { showGallery = true }
        rule.waitForIdle()
        val gallery = capture()
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set; the root build sets it for every Test task")
        val dir = File(root, "docs/recordings/1.0.10-p1p2-2026-12-23").apply { mkdirs() }
        val file = File(dir, "latency-pill-themes.png")
        if (!file.exists()) {
            file.outputStream().use { gallery.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        assertTrue(file.exists())
    }

    private fun capture(): Bitmap {
        val view = rule.activity.window.decorView
        val width = view.width.takeIf { it > 0 } ?: 1080
        val height = view.height.takeIf { it > 0 } ?: 1920
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap
    }

    private fun crop(bitmap: Bitmap, tag: String, density: Float): IntArray {
        val bounds = rule.onNodeWithTag(tag).getUnclippedBoundsInRoot()
        val left = (bounds.left.value * density).toInt().coerceIn(0, bitmap.width - 1)
        val top = (bounds.top.value * density).toInt().coerceIn(0, bitmap.height - 1)
        val right = (bounds.right.value * density).toInt().coerceIn(left + 1, bitmap.width)
        val bottom = (bounds.bottom.value * density).toInt().coerceIn(top + 1, bitmap.height)
        val pixels = IntArray((right - left) * (bottom - top))
        bitmap.getPixels(pixels, 0, right - left, left, top, right - left, bottom - top)
        return pixels
    }

    @Composable
    private fun SoloSlot() {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.White)
                .padding(StarveilSpacing.pageMargin),
            verticalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
        ) {
            StarveilTheme(themeColor = currentTheme) {
                Text(
                    text = currentTheme.name,
                    style = StarveilType.tech,
                    color = Color.Black,
                )
                PillRow(currentTheme, selected = true, tagPrefix = "pill-sel")
                PillRow(currentTheme, selected = false, tagPrefix = "pill-out")
            }
        }
    }

    @Composable
    private fun Gallery() {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.White)
                .padding(StarveilSpacing.pageMargin),
            verticalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
        ) {
            for (theme in ThemeColor.entries) {
                StarveilTheme(themeColor = theme) {
                    Text(
                        text = theme.name,
                        style = StarveilType.tech,
                        color = Color.Black,
                    )
                    PillRow(theme, selected = true, tagPrefix = "gallery-pill-sel")
                    PillRow(theme, selected = false, tagPrefix = "gallery-pill-out")
                }
            }
        }
    }

    @Composable
    private fun PillRow(theme: ThemeColor, selected: Boolean, tagPrefix: String) {
        Row(horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.sm)) {
            for (state in states) {
                StarveilLatencyPill(
                    label = state.label,
                    tone = latencyColor(state.grade),
                    selected = selected,
                    outline = !selected,
                    tinted = false,
                    width = StarveilSpacing.nodePillWidth,
                    modifier = Modifier.testTag("$tagPrefix-${state.key}"),
                )
            }
        }
    }
}
