package com.justnpcx.starveil.core.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * z71 D2: shared search capsule and form-field grammar.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FieldDTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.22-d-20261229").apply { mkdirs() }
    }

    private fun near(a: Int, b: Int, tolerance: Int = 18): Boolean =
        abs(Color.red(a) - Color.red(b)) <= tolerance &&
            abs(Color.green(a) - Color.green(b)) <= tolerance &&
            abs(Color.blue(a) - Color.blue(b)) <= tolerance

    private fun decorBitmap(): Bitmap {
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val width = view.width.takeIf { it > 0 } ?: 1080
        val height = view.height.takeIf { it > 0 } ?: 2400
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap
    }

    private fun capture(name: String) {
        val bitmap = decorBitmap()
        File(outDir, "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test
    fun `D2 search capsule and form field match the pinned grammar`() {
        var theme by mutableIntStateOf(0)
        var scale by mutableFloatStateOf(1f)
        val colors = IntArray(4)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = theme != 0, pureBlack = theme == 2) {
                colors[0] = StarveilColors.fieldBg.toArgb()
                colors[1] = StarveilColors.line.toArgb()
                colors[2] = StarveilColors.ink.toArgb()
                colors[3] = StarveilColors.bg.toArgb()
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg)
                            .padding(StarveilSpacing.pageMargin),
                        verticalArrangement = Arrangement.spacedBy(StarveilSpacing.lg),
                    ) {
                        StarveilSearchField(
                            value = "",
                            onValueChange = {},
                            placeholder = "搜索",
                            modifier = Modifier.testTag("search-field"),
                        )
                        StarveilTextField(
                            value = "",
                            onValueChange = {},
                            label = "服务器",
                            placeholder = "example.com",
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("form-field"),
                        )
                        StarveilCompactField(
                            value = "",
                            onValueChange = {},
                            placeholder = "域名或地址",
                            modifier = Modifier.testTag("compact-field"),
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
        val density = rule.activity.resources.displayMetrics.density
        val bitmap = decorBitmap()

        val search = rule.onNodeWithTag("search-field").getUnclippedBoundsInRoot()
        assertTrue(
            "search height is 44dp: ${search.bottom - search.top}",
            abs((search.bottom - search.top).value - 44f) <= 0.6f,
        )
        val searchMid = (((search.top.value + search.bottom.value) / 2f) * density).toInt()
        val searchInterior = bitmap.getPixel(
            ((search.right.value - 24f) * density).toInt(),
            searchMid,
        )
        assertTrue(
            "search fill is fieldBg: ${Integer.toHexString(searchInterior)}",
            near(searchInterior, colors[0]),
        )
        // Capsule: the square corner pixel falls outside the rounded shape and
        // shows the page background, not the field fill.
        val searchCorner = bitmap.getPixel(
            (search.left.value * density).toInt() + 2,
            (search.top.value * density).toInt() + 2,
        )
        assertTrue(
            "search corner is rounded (capsule): ${Integer.toHexString(searchCorner)}",
            near(searchCorner, colors[3], 24),
        )
        val searchEdge = bitmap.getPixel(
            (search.left.value * density).toInt() + 1,
            searchMid,
        )
        assertTrue(
            "search has no hard ink edge: ${Integer.toHexString(searchEdge)}",
            !near(searchEdge, colors[2], 30),
        )

        listOf("form-field" to "form", "compact-field" to "compact").forEach { (tag, label) ->
            val b = rule.onNodeWithTag(tag).getUnclippedBoundsInRoot()
            assertTrue(
                "$label min height 52dp: ${b.bottom - b.top}",
                (b.bottom - b.top).value >= 52f - 0.6f,
            )
            val midY = (((b.top.value + b.bottom.value) / 2f) * density).toInt()
            val interior = bitmap.getPixel(
                ((b.right.value - 24f) * density).toInt(),
                midY,
            )
            assertTrue(
                "$label fill is fieldBg: ${Integer.toHexString(interior)}",
                near(interior, colors[0]),
            )
            val edge = bitmap.getPixel(
                (b.left.value * density).toInt() + 1,
                midY,
            )
            assertTrue(
                "$label border is hairline divider, not ink: ${Integer.toHexString(edge)}",
                near(edge, colors[1], 45) && !near(edge, colors[2], 30),
            )
            // 16dp corner: 2dp inside the corner is still page background.
            val corner = bitmap.getPixel(
                (b.left.value * density).toInt() + (2 * density).toInt(),
                (b.top.value * density).toInt() + (2 * density).toInt(),
            )
            assertTrue(
                "$label has the 16dp rounded corner: ${Integer.toHexString(corner)}",
                near(corner, colors[3], 24),
            )
        }
        capture("d2-fields-1.0-zh-Hans-ltr-light")

        theme = 1
        rule.waitForIdle()
        capture("d2-fields-1.0-zh-Hans-ltr-dark")
        theme = 2
        rule.waitForIdle()
        capture("d2-fields-1.0-zh-Hans-ltr-black")
        theme = 0
        scale = 2.0f
        rule.waitForIdle()
        capture("d2-fields-2.0-zh-Hans-ltr-light")
    }
}
