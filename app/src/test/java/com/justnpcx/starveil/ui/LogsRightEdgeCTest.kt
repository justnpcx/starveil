package com.justnpcx.starveil.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.R
import com.justnpcx.starveil.core.kernel.LogStream
import com.justnpcx.starveil.core.model.AppLogLevel
import com.justnpcx.starveil.core.model.AppLogLine
import com.justnpcx.starveil.core.ui.components.LocalTopBarActions
import com.justnpcx.starveil.core.ui.components.TopBarActionsState
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.feature.logs.LogsScreen
import com.justnpcx.starveil.feature.logs.LogsViewModel
import java.io.File
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * C (z45③): logs right edge — the copy pill's visual capsule, the search
 * field and the rightmost chip capsule all end on the 16dp page margin, LTR
 * and RTL, 1.0/1.5/2.0 (large-font action row and scrolling chip row). The
 * measurement is on the visual capsules (`pill-capsule` / `chip-capsule`),
 * not only the clickable boxes; ProfileEditor Cancel stays a start-side
 * exception (covered by ProfileEditorTopBarTest).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi", application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LogsRightEdgeCTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/evidence/1.0.15").apply { mkdirs() }
    }

    private val margin: Float get() = StarveilSpacing.pageMargin.value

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

    private fun assertNear(message: String, expected: Float, actual: Float, tol: Float = 1.0f) {
        assertEquals(message, expected, actual, tol)
    }

    /**
     * Pixel scan of the drawn frame: returns the left/right extent (dp) of
     * pixels that differ from the page background inside a horizontal band.
     * Used to measure the visual capsule edge rather than a layout box.
     */
    private fun scanBandExtent(
        bitmap: Bitmap,
        topDp: Float,
        bottomDp: Float,
        densityPx: Float,
        xMinDp: Float = 0f,
        xMaxDp: Float = bitmap.width / densityPx,
    ): Pair<Float, Float> {
        // Page background sampled from an empty corner of the frame.
        val bg = bitmap.getPixel(2, bitmap.height - 2) and 0xFFFFFF
        val y0 = (topDp * densityPx).toInt().coerceAtLeast(0)
        val y1 = (bottomDp * densityPx).toInt().coerceAtMost(bitmap.height - 1)
        val x0 = (xMinDp * densityPx).toInt().coerceAtLeast(0)
        val x1 = (xMaxDp * densityPx).toInt().coerceAtMost(bitmap.width - 1)
        var minX = Int.MAX_VALUE
        var maxX = -1
        for (y in y0..y1) {
            for (x in x0..x1) {
                val p = bitmap.getPixel(x, y) and 0xFFFFFF
                val dr = ((p shr 16) and 0xFF) - ((bg shr 16) and 0xFF)
                val dg = ((p shr 8) and 0xFF) - ((bg shr 8) and 0xFF)
                val db = (p and 0xFF) - (bg and 0xFF)
                if (kotlin.math.abs(dr) + kotlin.math.abs(dg) + kotlin.math.abs(db) > 12) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                }
            }
        }
        require(maxX >= 0) { "no non-background pixel in band $topDp..$bottomDp" }
        return minX / densityPx to (maxX + 1) / densityPx
    }

    private fun scanCapsulePixels(bitmap: Bitmap, capsule: Rect, densityPx: Float): Pair<Float, Float> {
        // Inset vertically so the scan stays inside the rounded capsule body;
        // limit the horizontal scan around the capsule so the title and back
        // arrow on the same row do not count as capsule ink.
        val leftDp = capsule.left / densityPx
        val rightDp = capsule.right / densityPx
        return scanBandExtent(
            bitmap = bitmap,
            topDp = capsule.top / densityPx + 8f,
            bottomDp = capsule.bottom / densityPx - 8f,
            densityPx = densityPx,
            xMinDp = leftDp - 8f,
            xMaxDp = rightDp + 8f,
        )
    }

    @Test
    fun `logs visual capsules search field and chips end on the page margin`() {
        val lines = listOf(
            AppLogLine(AppLogLevel.INFO, "kernel", "kernel started", 2_000L, seq = 2L),
            AppLogLine(AppLogLevel.ERROR, "sing-box", "proxy handshake failed", 4_000L, seq = 4L),
        )
        val viewModel = LogsViewModel(
            object : LogStream {
                override val lines = flowOf(lines)
            },
        )
        var scale by mutableFloatStateOf(1.0f)
        var rtl by mutableStateOf(false)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(
                    LocalDensity provides Density(base.density, scale),
                    LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
                ) {
                    val actions = remember { TopBarActionsState() }
                    CompositionLocalProvider(LocalTopBarActions provides actions) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(StarveilColors.bg),
                        ) {
                            StarveilTopBar(
                                title = rule.activity.getString(R.string.nav_logs),
                                topLevelTitle = false,
                                showBack = true,
                                onBack = {},
                                actions = actions.content,
                            )
                            LogsScreen(viewModel = viewModel)
                        }
                    }
                }
            }
        }
        rule.waitForIdle()

        // 1.0 LTR: visual capsule / search box / rightmost chip capsule.
        val root = rule.onRoot().getUnclippedBoundsInRoot()
        val end = root.right.value - margin
        val capsule = rule.onNodeWithTag("pill-capsule", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val search = rule.onNodeWithTag("logs-search").getUnclippedBoundsInRoot()
        val chipCapsules = rule.onAllNodesWithTag("chip-capsule", useUnmergedTree = true)
            .fetchSemanticsNodes()
            .map { it.boundsInRoot }
        val chipRightPx = chipCapsules.maxOf { it.right }
        val chipRight = with(rule.density) { chipRightPx.toDp().value }
        assertNear("1.0 copy capsule end", end, capsule.right.value)
        assertNear("1.0 search field end", end, search.right.value)
        assertNear("1.0 rightmost chip capsule end", end, chipRight)
        assertEquals("five chip capsules", 5, chipCapsules.size)
        val densityPx = rule.density.density
        val bitmap10 = capture("c-logs-1.0-en-light")
        val capsuleRect10 = Rect(
            capsule.left.value * densityPx,
            capsule.top.value * densityPx,
            capsule.right.value * densityPx,
            capsule.bottom.value * densityPx,
        )
        val (capLeft10, capRight10) = scanCapsulePixels(bitmap10, capsuleRect10, densityPx)
        assertNear("1.0 copy capsule visual left edge", capsule.left.value, capLeft10)
        assertNear("1.0 copy capsule visual right edge", end, capRight10)
        val chipBand10 = scanBandExtent(
            bitmap10,
            (chipCapsules.minOf { it.top } / densityPx) + 8f,
            (chipCapsules.maxOf { it.bottom } / densityPx) - 8f,
            densityPx,
        )
        assertNear("1.0 rightmost chip visual right edge", end, chipBand10.second)
        assertNear("1.0 leftmost chip visual left edge", root.left.value + margin, chipBand10.first)

        // 1.5 LTR: large-font action row under the title, same end line;
        // the chip row has scrolled past its end padding.
        scale = 1.5f
        rule.waitForIdle()
        val root15 = rule.onRoot().getUnclippedBoundsInRoot()
        val end15 = root15.right.value - margin
        val capsule15 = rule.onNodeWithTag("pill-capsule", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val search15 = rule.onNodeWithTag("logs-search").getUnclippedBoundsInRoot()
        assertNear("1.5 copy capsule end", end15, capsule15.right.value)
        assertNear("1.5 search field end", end15, search15.right.value)
        rule.onNodeWithTag("logs-chips-row").performScrollToIndex(4)
        rule.waitForIdle()
        val chipRight15 = with(rule.density) {
            rule.onAllNodesWithTag("chip-capsule", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .maxOf { it.boundsInRoot.right }
                .toDp().value
        }
        assertNear("1.5 scrolled rightmost chip capsule end", end15, chipRight15, 1.5f)
        capture("c-logs-1.5-en-light")

        // 2.0 LTR: same top-bar line; chip row scrolls to its end padding.
        scale = 2.0f
        rule.waitForIdle()
        val root20 = rule.onRoot().getUnclippedBoundsInRoot()
        val end20 = root20.right.value - margin
        val capsule20 = rule.onNodeWithTag("pill-capsule", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val search20 = rule.onNodeWithTag("logs-search").getUnclippedBoundsInRoot()
        assertNear("2.0 copy capsule end", end20, capsule20.right.value)
        assertNear("2.0 search field end", end20, search20.right.value)
        rule.onNodeWithTag("logs-chips-row").performScrollToIndex(4)
        rule.waitForIdle()
        val chipCapsules20 = rule.onAllNodesWithTag("chip-capsule", useUnmergedTree = true)
            .fetchSemanticsNodes()
            .map { it.boundsInRoot }
        val chipRight20 = with(rule.density) { chipCapsules20.maxOf { it.right }.toDp().value }
        assertNear("2.0 scrolled rightmost chip capsule end", end20, chipRight20, 1.5f)
        val bitmap20 = capture("c-logs-2.0-en-light")
        val capsuleRect20 = Rect(
            capsule20.left.value * densityPx,
            capsule20.top.value * densityPx,
            capsule20.right.value * densityPx,
            capsule20.bottom.value * densityPx,
        )
        val (_, capRight20) = scanCapsulePixels(bitmap20, capsuleRect20, densityPx)
        assertNear("2.0 copy capsule visual right edge", end20, capRight20)

        // 1.0 RTL: trailing side is the left edge.
        scale = 1.0f
        rtl = true
        rule.waitForIdle()
        val rootRtl = rule.onRoot().getUnclippedBoundsInRoot()
        val start = rootRtl.left.value + margin
        val capsuleRtl = rule.onNodeWithTag("pill-capsule", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val searchRtl = rule.onNodeWithTag("logs-search").getUnclippedBoundsInRoot()
        val chipLeft = with(rule.density) {
            rule.onAllNodesWithTag("chip-capsule", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .minOf { it.boundsInRoot.left }
                .toDp().value
        }
        assertNear("RTL copy capsule start", start, capsuleRtl.left.value)
        assertNear("RTL search field start", start, searchRtl.left.value)
        assertNear("RTL leftmost chip capsule start", start, chipLeft)
        val bitmapRtl = capture("c-logs-1.0-en-rtl-light")
        val capsuleRectRtl = Rect(
            capsuleRtl.left.value * densityPx,
            capsuleRtl.top.value * densityPx,
            capsuleRtl.right.value * densityPx,
            capsuleRtl.bottom.value * densityPx,
        )
        val (capLeftRtl, _) = scanCapsulePixels(bitmapRtl, capsuleRectRtl, densityPx)
        assertNear("RTL copy capsule visual left edge", start, capLeftRtl)
        val chipCapsulesRtl = rule.onAllNodesWithTag("chip-capsule", useUnmergedTree = true)
            .fetchSemanticsNodes()
            .map { it.boundsInRoot }
        val chipBandRtl = scanBandExtent(
            bitmapRtl,
            (chipCapsulesRtl.minOf { it.top } / densityPx) + 8f,
            (chipCapsulesRtl.maxOf { it.bottom } / densityPx) - 8f,
            densityPx,
        )
        assertNear("RTL leftmost chip visual left edge", start, chipBandRtl.first)
        assertNear("RTL rightmost chip visual right edge", rootRtl.right.value - margin, chipBandRtl.second)
    }
}
