package com.justnpcx.starveil.core.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * C2: the chip ripple is clipped to the 40dp visual capsule (not the 48dp
 * touch target); touch stays 48dp and selected/unselected fills are unchanged.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChipRippleClipTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.14-c-20261225").apply { mkdirs() }
    }

    private fun draw(): Bitmap {
        val view = rule.activity.window.decorView
        val width = view.width.takeIf { it > 0 } ?: 1080
        val height = view.height.takeIf { it > 0 } ?: 2400
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap
    }

    private fun capture(name: String) {
        rule.waitForIdle()
        val bitmap = draw()
        File(outDir, "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test
    fun `chip capsule is 40dp, touch target 48dp and a press outside the capsule still clicks`() {
        var clicks by mutableIntStateOf(0)
        var selected by mutableIntStateOf(0)
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(StarveilColors.bg)
                        .padding(StarveilSpacing.pageMargin),
                    contentAlignment = Alignment.TopStart,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.xs),
                    ) {
                        StarveilChip(
                            label = "All",
                            selected = selected == 0,
                            onClick = {
                                selected = 0
                                clicks++
                            },
                            modifier = Modifier.testTag("chip-all"),
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
        val touch = rule.onNodeWithTag("chip-all").getUnclippedBoundsInRoot()
        val capsule = rule.onNodeWithTag("chip-capsule", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val density = rule.density.density
        assertEquals("touch target height 48dp", 48f, (touch.bottom - touch.top).value, 0.6f)
        assertEquals("visual capsule height 40dp", 40f, (capsule.bottom - capsule.top).value, 0.6f)
        assertTrue(
            "capsule sits centred in the touch target",
            kotlin.math.abs(
                ((touch.top + touch.bottom) / 2 - (capsule.top + capsule.bottom) / 2).value,
            ) <= 0.6f,
        )
        assertTrue(
            "capsule width matches the touch width",
            kotlin.math.abs((touch.right - touch.left).value - (capsule.right - capsule.left).value) <= 1f,
        )
        // Touch the 4dp strip above the capsule (inside the 48dp target).
        val stripY = capsule.top.value + 1f
        rule.onNodeWithTag("chip-all").performTouchInput {
            down(Offset(center.x, (stripY - touch.top.value) * density + 1f))
            up()
        }
        rule.waitForIdle()
        assertEquals("press outside the capsule still hits the 48dp target", 1, clicks)

    }

    @Test
    fun `five log chips keep selected and unselected fills and capture press`() {
        var card by mutableIntStateOf(0)
        var accent by mutableIntStateOf(0)
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                card = StarveilColors.card.toArgb()
                accent = StarveilColors.accentStrong.toArgb()
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(StarveilColors.bg)
                        .padding(StarveilSpacing.pageMargin),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.xs),
                    ) {
                        StarveilChip(
                            label = "All",
                            selected = true,
                            onClick = {},
                            modifier = Modifier.weight(1f).testTag("log-chip-all"),
                            fillWidth = true,
                        )
                        listOf("DEBUG", "INFO", "WARN", "ERROR").forEach { label ->
                            StarveilChip(
                                label = label,
                                selected = false,
                                onClick = {},
                                modifier = Modifier.weight(1f).testTag("log-chip-$label"),
                                fillWidth = true,
                            )
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        val all = rule.onNodeWithTag("log-chip-all").getUnclippedBoundsInRoot()
        val info = rule.onNodeWithTag("log-chip-INFO").getUnclippedBoundsInRoot()
        val bitmap = draw()
        val density = rule.density.density
        // Sample inside the capsule fill near its left end, away from the
        // centred label glyphs.
        val selectedPixel = bitmap.getPixel(
            ((all.left.value + 8f) * density).toInt(),
            (((all.top + all.bottom) / 2).value * density).toInt(),
        )
        val unselectedPixel = bitmap.getPixel(
            ((info.left.value + 8f) * density).toInt(),
            (((info.top + info.bottom) / 2).value * density).toInt(),
        )
        fun close(a: Int, b: Int): Boolean {
            fun ch(v: Int, s: Int) = (v shr s) and 0xFF
            return kotlin.math.abs(ch(a, 16) - ch(b, 16)) <= 8 &&
                kotlin.math.abs(ch(a, 8) - ch(b, 8)) <= 8 &&
                kotlin.math.abs(ch(a, 0) - ch(b, 0)) <= 8
        }
        assertTrue(
            "selected chip fill is accentStrong (#%08X vs #%08X)".format(selectedPixel, accent),
            close(selectedPixel, accent),
        )
        assertTrue(
            "unselected chip fill is card (#%08X vs #%08X)".format(unselectedPixel, card),
            close(unselectedPixel, card),
        )
        capture("c2-log-chips-selected-light")
        // Pressed state on the five log chips.
        rule.onNodeWithTag("log-chip-ERROR").performTouchInput {
            down(Offset(center.x, center.y))
        }
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(200)
        rule.waitForIdle()
        capture("c2-log-chips-pressed-light")
        rule.onNodeWithTag("log-chip-ERROR").performTouchInput { cancel() }
        rule.waitForIdle()
    }
}
