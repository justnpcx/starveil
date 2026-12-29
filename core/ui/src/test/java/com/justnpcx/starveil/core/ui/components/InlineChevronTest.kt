package com.justnpcx.starveil.core.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.Motion
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.core.ui.theme.StarveilType
import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * z71 B1: one chevron component — geometry, constant 1.5dp stroke, the single
 * rotation table, 200ms expand animation and RTL mirroring.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class InlineChevronTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.22-b-20261229").apply { mkdirs() }
    }

    private fun capture(name: String): Bitmap {
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val width = view.width.takeIf { it > 0 } ?: 1080
        val height = view.height.takeIf { it > 0 } ?: 2400
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File(outDir, "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        return bitmap
    }

    @Test
    fun `ink boxes and the single rotation table`() {
        val (w18, h18) = chevronInkBox(StarveilSpacing.chevronInline)
        val (w20, h20) = chevronInkBox(StarveilSpacing.chevronRowEnd)
        assertEquals(9.8f, w18.value, 0.1f)
        assertEquals(4.9f, h18.value, 0.1f)
        assertEquals(10.8f, w20.value, 0.1f)
        assertEquals(5.4f, h20.value, 0.1f)
        assertEquals(200, Motion.short)
        assertEquals(0f, chevronRotationDegrees(ChevronDirection.Down, null, false))
        assertEquals(0f, chevronRotationDegrees(ChevronDirection.Down, null, true))
        assertEquals(180f, chevronRotationDegrees(ChevronDirection.Up, null, true))
        assertEquals(-90f, chevronRotationDegrees(ChevronDirection.Right, null, false))
        assertEquals(90f, chevronRotationDegrees(ChevronDirection.Right, null, true))
        assertEquals(90f, chevronRotationDegrees(ChevronDirection.Left, null, false))
        assertEquals(-90f, chevronRotationDegrees(ChevronDirection.Left, null, true))
        assertEquals(0f, chevronRotationDegrees(ChevronDirection.Down, false, false))
        assertEquals(180f, chevronRotationDegrees(ChevronDirection.Down, true, false))
    }

    @Test
    fun `stroke stays 1_5dp at 18 and 20 containers`() {
        var size by mutableStateOf(StarveilSpacing.chevronInline)
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                Box(
                    modifier = Modifier.fillMaxSize().background(Color.White),
                    contentAlignment = Alignment.Center,
                ) {
                    InlineChevron(
                        size = size,
                        direction = ChevronDirection.Down,
                        tint = Color.Black,
                        modifier = Modifier.testTag("chevron"),
                    )
                }
            }
        }
        listOf(18f to "18", 20f to "20").forEach { (dp, name) ->
            size = androidx.compose.ui.unit.Dp(dp)
            rule.waitForIdle()
            val bitmap = capture("chevron-down-$name-1.0-zh-Hans-ltr-light")
            val box = inkBoxDp(bitmap)
            val (pathW, pathH) = chevronInkBox(androidx.compose.ui.unit.Dp(dp))
            assertEquals("$name width includes 1.5dp stroke", pathW.value + 1.5f, box.first, 0.6f)
            assertEquals("$name height includes 1.5dp stroke", pathH.value + 1.5f, box.second, 0.6f)
        }
    }

    @Test
    fun `expanded rotates 180 and right rotates minus 90`() {
        var expanded by mutableStateOf(false)
        var direction by mutableStateOf(ChevronDirection.Down)
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                Box(
                    modifier = Modifier.fillMaxSize().background(Color.White),
                    contentAlignment = Alignment.Center,
                ) {
                    if (direction == ChevronDirection.Down) {
                        InlineChevron(
                            size = StarveilSpacing.chevronRowEnd,
                            expanded = expanded,
                            tint = Color.Black,
                            modifier = Modifier.testTag("chevron"),
                        )
                    } else {
                        InlineChevron(
                            size = StarveilSpacing.chevronRowEnd,
                            direction = direction,
                            tint = Color.Black,
                            modifier = Modifier.testTag("chevron"),
                        )
                    }
                }
            }
        }
        val collapsed = capture("chevron-down-20-1.0-zh-Hans-ltr-light")
        expanded = true
        rule.waitForIdle()
        val expandedBmp = capture("chevron-up-20-1.0-zh-Hans-ltr-light")
        assertTrue("expanded flips vertically", isVerticalFlip(collapsed, expandedBmp))
        direction = ChevronDirection.Right
        rule.waitForIdle()
        val right = capture("chevron-right-20-1.0-zh-Hans-ltr-light")
        val downBox = inkBoxDp(collapsed)
        val rightBox = inkBoxDp(right)
        assertEquals("right swaps width and height", downBox.second, rightBox.first, 0.8f)
        assertEquals("right swaps height and width", downBox.first, rightBox.second, 0.8f)
    }

    @Test
    fun `rtl mirrors a page jump chevron`() {
        var rtl by mutableStateOf(false)
        rule.setContent {
            val dir = if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr
            CompositionLocalProvider(LocalLayoutDirection provides dir) {
                StarveilTheme(darkTheme = false) {
                    Box(
                        modifier = Modifier.fillMaxSize().background(Color.White),
                        contentAlignment = Alignment.Center,
                    ) {
                        InlineChevron(
                            size = StarveilSpacing.chevronRowEnd,
                            direction = ChevronDirection.Right,
                            tint = Color.Black,
                            modifier = Modifier.testTag("chevron"),
                        )
                    }
                }
            }
        }
        val ltr = capture("chevron-right-20-1.0-zh-Hans-ltr-light")
        rtl = true
        rule.waitForIdle()
        val rtlBmp = capture("chevron-right-20-1.0-zh-Hans-rtl-light")
        assertTrue("right chevron mirrors in RTL", isHorizontalMirror(ltr, rtlBmp))
    }

    @Test
    fun `ink center aligns to the Chinese cap-height midline within half a dp`() {
        rule.setContent {
            StarveilTheme(darkTheme = false) {
                Box(
                    modifier = Modifier.fillMaxSize().background(Color.White),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.testTag("row"),
                    ) {
                        androidx.compose.material3.Text(
                            text = "中",
                            style = StarveilType.rowTitle,
                            color = StarveilColors.ink,
                            modifier = Modifier.testTag("text").alignByBaseline(),
                        )
                        Spacer(modifier = Modifier.width(StarveilSpacing.xs))
                        InlineChevron(
                            size = StarveilSpacing.chevronInline,
                            direction = ChevronDirection.Down,
                            tint = StarveilColors.ink2,
                            modifier = Modifier.testTag("chevron").alignByBaseline(),
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
        val textBounds = rule.onNodeWithTag("text").getUnclippedBoundsInRoot()
        val chevBounds = rule.onNodeWithTag("chevron").getUnclippedBoundsInRoot()
        val layoutResults = mutableListOf<TextLayoutResult>()
        rule.onNodeWithTag("text").performSemanticsAction(SemanticsActions.GetTextLayoutResult) {
            it(layoutResults)
        }
        val layout = layoutResults.first()
        val density = rule.activity.resources.displayMetrics.density
        val baselineDp = layout.getLineBaseline(0) / density
        val capMid = textBounds.top.value + baselineDp - 0.35f * 15f
        val chevMid = chevBounds.top.value + (11.75f / 24f) * (chevBounds.bottom.value - chevBounds.top.value)
        assertTrue(
            "chevron ink center $chevMid vs cap midline $capMid",
            abs(chevMid - capMid) <= 0.5f,
        )
        assertEquals(
            "inline chevron sits 4dp after the text",
            4f,
            (chevBounds.left - textBounds.right).value,
            0.5f,
        )
    }

    private fun inkBoxDp(bitmap: Bitmap): Pair<Float, Float> {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        var minX = Int.MAX_VALUE
        var maxX = -1
        var minY = Int.MAX_VALUE
        var maxY = -1
        for (y in 0 until bitmap.height) {
            for (x in 0 until bitmap.width) {
                val c = pixels[y * bitmap.width + x]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                if (r < 128 && g < 128 && b < 128) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        val density = rule.activity.resources.displayMetrics.density
        return ((maxX - minX + 1) / density) to ((maxY - minY + 1) / density)
    }

    private fun isHorizontalMirror(a: Bitmap, b: Bitmap): Boolean {
        if (a.width != b.width || a.height != b.height) return false
        for (y in 0 until a.height) {
            for (x in 0 until a.width) {
                if (channelDiff(a.getPixel(x, y), b.getPixel(a.width - 1 - x, y)) > 24) return false
            }
        }
        return true
    }

    private fun isVerticalFlip(a: Bitmap, b: Bitmap): Boolean {
        if (a.width != b.width || a.height != b.height) return false
        for (y in 0 until a.height) {
            for (x in 0 until a.width) {
                if (channelDiff(a.getPixel(x, y), b.getPixel(x, a.height - 1 - y)) > 24) return false
            }
        }
        return true
    }

    private fun channelDiff(a: Int, b: Int): Int {
        val dr = abs(((a shr 16) and 0xFF) - ((b shr 16) and 0xFF))
        val dg = abs(((a shr 8) and 0xFF) - ((b shr 8) and 0xFF))
        val db = abs((a and 0xFF) - (b and 0xFF))
        return maxOf(dr, dg, db)
    }
}
