package com.justnpcx.starveil.feature.settings

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.data.geo.DnsMetrics
import com.justnpcx.starveil.core.data.geo.DnsOutcome
import com.justnpcx.starveil.core.ui.components.LocalTopBarActions
import com.justnpcx.starveil.core.ui.components.TopBarActionsState
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.core.ui.theme.StarveilType
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * C (z45③): DNS five-view tab row (plain-text 14sp, ink-gap geometry with the
 * +20dp filter|sort split, 2dp underline = selected ink width, midpoint hot
 * zones), five grouped views (one row per domain, recent = grouped with the
 * newest group expanded, raw queries <= 5 only inside the expansion), the
 * content-height list card, and the evidence matrix.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DnsLogCTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val now = 1_700_000_000_000L
    private val views = listOf("ALL", "ANOMALY", "RECENT", "MOST", "SLOWEST")

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/evidence/1.0.15").apply { mkdirs() }
    }

    private data class Recorded(
        val host: String,
        val durationMs: Long,
        val outcome: DnsOutcome,
        val atMs: Long,
    )

    private fun fixture(): List<Recorded> = listOf(
        Recorded("fast.example.com", 100, DnsOutcome.DOH, now - 1_000),
        Recorded("fast.example.com", 110, DnsOutcome.DOH, now - 2_000),
        Recorded("fast.example.com", 120, DnsOutcome.DOH, now - 3_000),
        Recorded("fast.example.com", 130, DnsOutcome.DOH, now - 4_000),
        Recorded("fast.example.com", 140, DnsOutcome.DOH, now - 5_000),
        Recorded("fast.example.com", 150, DnsOutcome.DOH, now - 6_000),
        Recorded("fast.example.com", 160, DnsOutcome.DOH, now - 7_000),
        Recorded("dead.example.com", 0, DnsOutcome.FAILED, now - 1_200),
        Recorded("fail.example.com", 80, DnsOutcome.FAILED, now - 1_500),
        Recorded("slow.example.com", 900, DnsOutcome.DOH, now - 2_000),
        Recorded("slow.example.com", 500, DnsOutcome.DOH, now - 3_000),
        Recorded("slow.example.com", 120, DnsOutcome.DOH, now - 4_000),
        Recorded("mid.example.com", 250, DnsOutcome.DOH, now - 2_500),
        Recorded("mid.example.com", 300, DnsOutcome.DOH, now - 3_500),
    )

    private fun viewModel(entries: List<Recorded> = fixture()): DnsLogViewModel {
        val metrics = DnsMetrics()
        entries.forEach { metrics.record(it.durationMs, it.outcome, host = it.host, resolver = "223.5.5.5", atMs = it.atMs) }
        return DnsLogViewModel(metrics, { now }, false)
    }

    @Composable
    private fun Harness(
        vm: DnsLogViewModel,
        scale: Float,
        dark: Boolean,
        black: Boolean,
        rtl: Boolean,
        actions: TopBarActionsState?,
    ) {
        val base = LocalDensity.current
        StarveilTheme(darkTheme = dark, pureBlack = black) {
            CompositionLocalProvider(
                LocalDensity provides Density(base.density, scale),
                LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
                LocalTopBarActions provides actions,
            ) {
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
                    ) {
                        Text(
                            text = stringResource(R.string.settings_dns_log_title),
                            style = StarveilType.subPageTitle,
                            color = StarveilColors.ink,
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .padding(start = StarveilSpacing.pageMargin)
                                .testTag("title-text"),
                        )
                        if (actions != null) {
                            Row(
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .padding(end = StarveilSpacing.pageMargin),
                            ) {
                                actions.content?.invoke(this)
                            }
                        }
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        DnsLogScreen(viewModel = vm)
                    }
                }
            }
        }
    }

    private fun render(
        vm: DnsLogViewModel = viewModel(),
        scale: Float = 1f,
        dark: Boolean = false,
        black: Boolean = false,
        rtl: Boolean = false,
    ): TopBarActionsState {
        val actions = TopBarActionsState()
        rule.setContent {
            Harness(vm, scale, dark, black, rtl, actions)
        }
        rule.waitForIdle()
        return actions
    }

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

    private fun DpRect.w() = (right - left).value
    private fun DpRect.h() = (bottom - top).value

    private fun tabBounds(view: String): DpRect =
        rule.onNodeWithTag("dns-tab-$view").getUnclippedBoundsInRoot()

    private fun labelLayout(view: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithTag("dns-tab-label-$view", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.first()
    }

    private fun labelWeight(view: String): FontWeight =
        labelLayout(view).layoutInput.style.fontWeight ?: FontWeight.Normal

    private fun selectView(view: String) {
        rule.onNodeWithTag("dns-tab-$view").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
    }

    private fun assertExactlyOneSelected() {
        rule.onAllNodes(isSelected()).assertCountEquals(1)
    }

    // ---- pixel ink-box scan (screenshot glyph boxes, px / density) --------

    private data class InkScan(
        val boxes: List<Pair<Float, Float>?>,
        val gaps: List<Float?>,
    )

    private fun scanInk(bitmap: Bitmap, densityPx: Float): InkScan {
        val visual = rule.onNodeWithTag("dns-tab-visual-ALL", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val bg = bitmap.getPixel(2, ((visual.top.value + 6f) * densityPx).toInt().coerceIn(0, bitmap.height - 1))
        val y0 = ((visual.top.value + 6f) * densityPx).toInt().coerceIn(0, bitmap.height - 1)
        val y1 = ((visual.bottom.value - 4f) * densityPx).toInt().coerceIn(0, bitmap.height - 1)
        val boxes = views.map { view ->
            val b = tabBounds(view)
            val x0 = (b.left.value * densityPx).toInt().coerceIn(0, bitmap.width - 1)
            val x1 = (b.right.value * densityPx).toInt().coerceIn(0, bitmap.width - 1)
            var minX = -1
            var maxX = -1
            for (x in x0..x1) {
                var has = false
                for (y in y0..y1) {
                    val p = bitmap.getPixel(x, y)
                    val diff = abs(Color.red(p) - Color.red(bg)) +
                        abs(Color.green(p) - Color.green(bg)) +
                        abs(Color.blue(p) - Color.blue(bg))
                    if (diff > 60) {
                        has = true
                        break
                    }
                }
                if (has) {
                    if (minX < 0) minX = x
                    maxX = x
                }
            }
            if (minX < 0) null else (minX / densityPx) to (maxX / densityPx)
        }
        val gaps = (0..3).map { i ->
            val left = boxes[i]
            val right = boxes[i + 1]
            if (left == null || right == null) null else right.first - left.second
        }
        return InkScan(boxes, gaps)
    }

    private fun assertGapGeometry(label: String, scan: InkScan) {
        val baseGaps = listOf(scan.gaps[0], scan.gaps[2], scan.gaps[3])
        assertTrue("$label: all five ink boxes found: ${scan.boxes}", scan.boxes.all { it != null })
        assertTrue("$label: all four gaps found: ${scan.gaps}", scan.gaps.all { it != null })
        baseGaps.forEach { gap ->
            assertTrue("$label: base ink gap $gap within 16±1", abs(gap!! - 16f) <= 1.0f + 0.001f)
        }
        val wide = scan.gaps[1]!!
        assertTrue("$label: wide ink gap $wide within 36±2", abs(wide - 36f) <= 2.0f + 0.001f)
        val spread = baseGaps.maxOf { it!! } - baseGaps.minOf { it!! }
        assertTrue("$label: base gaps differ by <=1dp (spread=$spread)", spread <= 1.0f + 0.001f)
        val avgBase = baseGaps.sumOf { it!!.toDouble() }.toFloat() / 3f
        assertTrue(
            "$label: wide gap is base+20±2 (wide=$wide base=$avgBase)",
            abs((wide - avgBase) - 20f) <= 2.0f + 0.001f,
        )
        println(
            "C_DNS_GAP $label gaps=" + scan.gaps.joinToString("/") {
                String.format(Locale.US, "%.2f", it)
            } + " boxes=" + scan.boxes.joinToString(" ") { b ->
                b?.let { String.format(Locale.US, "%.2f..%.2f", it.first, it.second) } ?: "null"
            },
        )
    }

    private fun assertNoDividerAndUnderline(
        label: String,
        bitmap: Bitmap,
        scan: InkScan,
        selected: String,
        densityPx: Float,
    ) {
        // Gap columns across the whole visual band stay background: no
        // vertical divider and no underline intrusion into the gap.
        val visual = rule.onNodeWithTag("dns-tab-visual-ALL", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val bg = bitmap.getPixel(2, ((visual.top.value + 6f) * densityPx).toInt())
        val y0 = (visual.top.value * densityPx).toInt().coerceIn(0, bitmap.height - 1)
        val y1 = (visual.bottom.value * densityPx).toInt().coerceIn(0, bitmap.height - 1)
        (0..3).forEach { i ->
            val left = scan.boxes[i]!!
            val right = scan.boxes[i + 1]!!
            val x0 = (left.second * densityPx).roundToInt() + 1
            val x1 = (right.first * densityPx).roundToInt() - 1
            for (x in x0..x1) {
                for (y in y0..y1) {
                    val p = bitmap.getPixel(x, y)
                    val diff = abs(Color.red(p) - Color.red(bg)) +
                        abs(Color.green(p) - Color.green(bg)) +
                        abs(Color.blue(p) - Color.blue(bg))
                    assertTrue("$label: gap $i column $x has no divider/underline ink (diff=$diff)", diff <= 60)
                }
            }
        }
        // Exactly one underline, under the selected tab, 2dp tall, width =
        // selected glyph ink width, not wider than the ink box.
        views.forEach { view ->
            val underline = rule.onAllNodesWithTag("dns-tab-underline-$view", useUnmergedTree = true)
                .fetchSemanticsNodes()
            if (view == selected) {
                assertEquals("$label: one underline under $view", 1, underline.size)
            } else {
                assertEquals("$label: no underline under $view", 0, underline.size)
            }
        }
        val underline = rule.onNodeWithTag("dns-tab-underline-$selected", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val idx = views.indexOf(selected)
        val box = scan.boxes[idx]!!
        val inkWidth = box.second - box.first + 1f / densityPx
        assertTrue(
            "$label: underline ${underline.w()} vs selected ink $inkWidth",
            abs(underline.w() - inkWidth) <= 1.0f + 0.001f,
        )
        assertEquals("$label: underline 2dp tall", 2f, underline.h(), 0.1f)
        assertTrue(
            "$label: underline stays inside ink box ($underline vs $box)",
            underline.left.value >= box.first - 0.8f && underline.right.value <= box.second + 0.8f + 1f / densityPx,
        )
        println(
            "C_DNS_UNDERLINE $label selected=$selected underline=" +
                String.format(Locale.US, "%.2f", underline.w()) +
                " ink=" + String.format(Locale.US, "%.2f", inkWidth),
        )
    }

    private fun assertTabHotZones(label: String, scan: InkScan) {
        val bounds = views.map { tabBounds(it) }
        bounds.forEach { tab ->
            assertEquals("$label: hot zone 48dp high", 48f, tab.h(), 0.5f)
            assertTrue("$label: hot zone inside content column", tab.left.value >= 15.5f && tab.right.value <= 344.5f)
        }
        val visual = views.map { v ->
            rule.onNodeWithTag("dns-tab-visual-$v", useUnmergedTree = true).getUnclippedBoundsInRoot()
        }
        visual.forEach { v ->
            assertEquals("$label: visual band 40dp high", 40f, v.h(), 0.5f)
        }
        (0..3).forEach { i ->
            val meet = (bounds[i].right.value + bounds[i + 1].left.value) / 2f
            assertTrue(
                "$label: hot zones meet without overlap ($i: ${bounds[i].right} vs ${bounds[i + 1].left})",
                abs(bounds[i].right.value - bounds[i + 1].left.value) <= 0.6f,
            )
            val inkMid = (scan.boxes[i]!!.second + scan.boxes[i + 1]!!.first) / 2f
            assertTrue(
                "$label: hot zone boundary $meet sits on the ink-gap midpoint $inkMid",
                abs(meet - inkMid) <= 1.0f,
            )
        }
    }

    private fun assertFiveViewsInOrder(expected: List<String>, label: String) {
        val tops = expected.map { host ->
            rule.onNodeWithTag("dns-domain-$host").getUnclippedBoundsInRoot().top.value
        }
        expected.forEach { host ->
            rule.onAllNodesWithTag("dns-domain-$host").assertCountEquals(1)
        }
        (0 until tops.size - 1).forEach { i ->
            assertTrue(
                "$label: $expected[${i}] before ${expected[i + 1]} (${tops[i]} vs ${tops[i + 1]})",
                tops[i] < tops[i + 1],
            )
        }
    }

    // ---- view semantics ---------------------------------------------------

    @Test
    fun `five views group by domain one row each and sort as specified`() {
        render()

        // ALL: newest activity first; five groups, one row each.
        assertFiveViewsInOrder(
            listOf("fast.example.com", "dead.example.com", "fail.example.com", "slow.example.com", "mid.example.com"),
            "ALL",
        )
        rule.onNodeWithTag("dns-tab-ALL").assertIsSelected()
        assertExactlyOneSelected()

        // ANOMALY: failure without duration pinned top, then slowest single
        // descending; fast (160) and mid (300) are not anomalies.
        selectView("ANOMALY")
        assertFiveViewsInOrder(listOf("dead.example.com", "slow.example.com", "fail.example.com"), "ANOMALY")
        listOf("fast.example.com", "mid.example.com").forEach {
            rule.onNodeWithTag("dns-domain-$it").assertDoesNotExist()
        }
        rule.onNodeWithTag("dns-tab-ANOMALY").assertIsSelected()
        rule.onNodeWithTag("dns-tab-ALL").assertIsNotSelected()
        assertExactlyOneSelected()

        // RECENT: grouped in the same most-recent order as ALL, newest group
        // (fast) expanded by default with only the last five raw queries.
        selectView("RECENT")
        assertFiveViewsInOrder(
            listOf("fast.example.com", "dead.example.com", "fail.example.com", "slow.example.com", "mid.example.com"),
            "RECENT",
        )
        rule.onNodeWithTag("dns-tab-RECENT").assertIsSelected()
        rule.onNodeWithTag("dns-expanded-fast.example.com").assertExists()
        rule.onNodeWithTag("dns-expanded-recent-label-fast.example.com", useUnmergedTree = true)
            .assertTextEquals("Last 5")
        (0..4).forEach { index ->
            rule.onNodeWithTag("dns-expanded-row-fast.example.com-$index", useUnmergedTree = true).assertExists()
        }
        listOf(5, 6).forEach { index ->
            rule.onNodeWithTag("dns-expanded-row-fast.example.com-$index", useUnmergedTree = true).assertDoesNotExist()
        }
        listOf("dead.example.com", "fail.example.com", "slow.example.com", "mid.example.com").forEach {
            rule.onNodeWithTag("dns-expanded-$it").assertDoesNotExist()
        }
        assertExactlyOneSelected()

        // MOST: count descending (7, 3, 2, 1, 1); the count-1 tie goes to the
        // more recent host (dead -1200 before fail -1500).
        selectView("MOST")
        assertFiveViewsInOrder(
            listOf("fast.example.com", "slow.example.com", "mid.example.com", "dead.example.com", "fail.example.com"),
            "MOST",
        )
        rule.onNodeWithTag("dns-expanded-fast.example.com").assertDoesNotExist()
        assertExactlyOneSelected()

        // SLOWEST: slowest single query descending (900, 300, 160, 80, 0).
        selectView("SLOWEST")
        assertFiveViewsInOrder(
            listOf("slow.example.com", "mid.example.com", "fast.example.com", "fail.example.com", "dead.example.com"),
            "SLOWEST",
        )
        assertExactlyOneSelected()
    }

    @Test
    fun `single group card follows content height`() {
        val entries = listOf(
            Recorded("only.example.com", 120, DnsOutcome.DOH, now - 1_000),
            Recorded("only.example.com", 180, DnsOutcome.DOH, now - 2_000),
        )
        render(viewModel(entries))
        val collapsed = rule.onNodeWithTag("dns-list-card").getUnclippedBoundsInRoot()
        val row = rule.onNodeWithTag("dns-domain-only.example.com").getUnclippedBoundsInRoot()
        assertTrue("collapsed card wraps its one row (card=${collapsed.h()} row=${row.h()})", collapsed.h() < 130f)
        assertTrue("collapsed card does not fill the screen", collapsed.bottom.value < 700f)

        rule.onNodeWithTag("dns-domain-only.example.com").performClick()
        rule.waitForIdle()
        val expanded = rule.onNodeWithTag("dns-list-card").getUnclippedBoundsInRoot()
        assertTrue("expanding grows the card by the raw rows (${collapsed.h()} -> ${expanded.h()})", expanded.h() > collapsed.h())
        rule.onNodeWithTag("dns-expanded-row-only.example.com-1", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("dns-expanded-row-only.example.com-2", useUnmergedTree = true).assertDoesNotExist()
    }

    // ---- tab geometry -----------------------------------------------------

    private fun assertFiveStateTabGeometry(locale: String) {
        render()
        val densityPx = rule.density.density
        views.forEach { view ->
            selectView(view)
            val bitmap = decorBitmap()
            val scan = scanInk(bitmap, densityPx)
            assertGapGeometry("$locale $view", scan)
            assertNoDividerAndUnderline("$locale $view", bitmap, scan, view, densityPx)
            assertTabHotZones("$locale $view", scan)
            // Selected tab uses the SemiBold face, the others Regular.
            views.forEach { v ->
                val expected = if (v == view) FontWeight.SemiBold else FontWeight.Normal
                assertEquals("$view selected: $v weight", expected, labelWeight(v))
            }
            if (view == "ALL") {
                views.forEach { v ->
                    println(
                        "C_DNS_LABEL $locale $v weight=${labelWeight(v)} layout=" +
                            String.format(Locale.US, "%.2f", labelLayout(v).size.width / densityPx),
                    )
                }
            }
        }
    }

    @Test
    fun `en tab ink gaps underline and hot zones hold across five selected states`() {
        assertFiveStateTabGeometry("en")
    }

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
    fun `zh tab ink gaps underline and hot zones hold across five selected states`() {
        assertFiveStateTabGeometry("zh")
    }

    @Test
    @Config(qualifiers = "zh-rTW-w360dp-h800dp-xxhdpi")
    fun `zh-Hant tab ink gaps underline and hot zones hold across five selected states`() {
        assertFiveStateTabGeometry("zh-Hant")
    }

    private fun assertWidthMatrix(locale: String, rowScales: Set<Float>, scrollScales: Set<Float>) {
        val vm = viewModel()
        var scale by mutableFloatStateOf(1f)
        rule.setContent {
            Harness(vm, scale, dark = false, black = false, rtl = false, actions = TopBarActionsState())
        }
        rule.waitForIdle()
        val densityPx = rule.density.density
        listOf(1.0f, 1.3f, 1.5f, 2.0f).forEach { s ->
            scale = s
            rule.waitForIdle()
            val row = rule.onAllNodesWithTag("dns-tabs-row").fetchSemanticsNodes().isNotEmpty()
            val scroll = rule.onAllNodesWithTag("dns-tabs-scroll").fetchSemanticsNodes().isNotEmpty()
            println("C_DNS_MATRIX $locale $s mode=${if (scroll) "scroll" else if (row) "row" else "none"}")
            if (s in rowScales) {
                assertTrue("$locale $s: row layout (not scroll)", row && !scroll)
                views.forEach { view ->
                    val b = tabBounds(view)
                    assertTrue(
                        "$locale $s: $view fully on screen (${b.left.value}..${b.right.value})",
                        b.left.value >= 15.5f && b.right.value <= 344.5f,
                    )
                }
                val scan = scanInk(decorBitmap(), densityPx)
                assertGapGeometry("$locale $s", scan)
            } else {
                assertTrue("$locale $s: scroll layout", scroll)
                // Selected auto-scrolls into view; an adjacent tab (and the
                // wide gap's other group) stays on screen.
                views.forEach { view ->
                    selectView(view)
                    val selected = tabBounds(view)
                    assertTrue(
                        "$locale $s: $view visible after selection (${selected.left.value}..${selected.right.value})",
                        selected.right.value > 15.5f && selected.left.value < 344.5f,
                    )
                    assertTrue(
                        "$locale $s: $view fully visible after selection (${selected.left.value}..${selected.right.value})",
                        selected.left.value >= 15.5f && selected.right.value <= 344.5f,
                    )
                    val idx = views.indexOf(view)
                    val neighborIdx = if (idx == 0) 1 else idx - 1
                    val neighbor = tabBounds(views[neighborIdx])
                    assertTrue(
                        "$locale $s: adjacent tab visible with $view (${neighbor.left.value}..${neighbor.right.value})",
                        neighbor.right.value > 15.5f && neighbor.left.value < 344.5f,
                    )
                    // Wide gap: when both sides are on screen it stays 36±2.
                    val bitmap = decorBitmap()
                    val scan = scanInk(bitmap, densityPx)
                    val anomaly = scan.boxes[1]
                    val recent = scan.boxes[2]
                    if (anomaly != null && recent != null &&
                        anomaly.first >= 15.5f && recent.second <= 344.5f
                    ) {
                        val wide = recent.first - anomaly.second
                        assertTrue(
                            "$locale $s $view: wide gap $wide within 36±2",
                            abs(wide - 36f) <= 2.0f + 0.001f,
                        )
                    }
                }
                selectView("ALL")
            }
        }
    }

    @Test
    fun `en width matrix keeps 1_0 and 1_3 in row and scrolls 1_5 and 2_0 with adjacent group`() {
        assertWidthMatrix("en", rowScales = setOf(1.0f, 1.3f), scrollScales = setOf(1.5f, 2.0f))
    }

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
    fun `zh width matrix keeps all five views on screen from 1_0 to 2_0`() {
        assertWidthMatrix("zh", rowScales = setOf(1.0f, 1.3f, 1.5f, 2.0f), scrollScales = emptySet())
    }

    @Test
    fun `rtl mirrors the order and keeps the widened gap between anomaly and recent`() {
        val vm = viewModel()
        var scale by mutableFloatStateOf(1f)
        var rtl by mutableStateOf(true)
        rule.setContent {
            Harness(vm, scale, dark = false, black = false, rtl = rtl, actions = TopBarActionsState())
        }
        rule.waitForIdle()
        val densityPx = rule.density.density
        val all = tabBounds("ALL")
        val root = rule.onRoot().getUnclippedBoundsInRoot()
        assertTrue(
            "RTL first tab sits on the trailing page margin (${all.right} vs ${root.right.value - 16f})",
            abs(all.right.value - (root.right.value - StarveilSpacing.pageMargin.value)) <= 0.6f,
        )
        val lefts = views.map { tabBounds(it).left.value }
        (0 until lefts.size - 1).forEach { i ->
            assertTrue("RTL logical order mirrors spatially: $i (${lefts[i]} > ${lefts[i + 1]})", lefts[i] > lefts[i + 1])
        }
        val bitmap = decorBitmap()
        val scan = scanInk(bitmap, densityPx)
        assertTrue("rtl: all five ink boxes found", scan.boxes.all { it != null })
        // Spatial left-to-right is SLOWEST, MOST, RECENT, ANOMALY, ALL; the
        // widened gap stays between ANOMALY and RECENT (logical index 1).
        val spatial = listOf(4, 3, 2, 1, 0)
        val gaps = (0..3).map { k ->
            scan.boxes[spatial[k + 1]]!!.first - scan.boxes[spatial[k]]!!.second
        }
        // spatial gaps: [SLOWEST-MOST, MOST-RECENT, RECENT-ANOMALY (wide), ANOMALY-ALL]
        assertTrue("RTL wide gap between recent and anomaly is 36±2: ${gaps[2]}", abs(gaps[2] - 36f) <= 2.0f + 0.001f)
        println(
            "C_DNS_RTL_GAP 1.0 gaps=" + gaps.joinToString("/") {
                String.format(Locale.US, "%.2f", it)
            },
        )
        listOf(gaps[0], gaps[1], gaps[3]).forEach { g ->
            assertTrue("RTL base gap $g within 16±1", abs(g - 16f) <= 1.0f + 0.001f)
        }
        capture("c-dns-en-1.0-light-rtl")

        // RTL 2.0 scroll: selected stays visible with an adjacent tab.
        scale = 2.0f
        rule.waitForIdle()
        assertTrue(
            "RTL 2.0 scrolls",
            rule.onAllNodesWithTag("dns-tabs-scroll").fetchSemanticsNodes().isNotEmpty(),
        )
        listOf("ALL", "RECENT", "SLOWEST").forEach { view ->
            selectView(view)
            val b = tabBounds(view)
            assertTrue(
                "RTL 2.0 $view fully visible (${b.left.value}..${b.right.value})",
                b.left.value >= 15.5f && b.right.value <= 344.5f,
            )
            val idx = views.indexOf(view)
            val neighbor = tabBounds(views[if (idx == 0) 1 else idx - 1])
            assertTrue(
                "RTL 2.0 $view has an adjacent tab visible",
                neighbor.right.value > 15.5f && neighbor.left.value < 344.5f,
            )
        }
        capture("c-dns-en-2.0-light-rtl")
    }

    @Test
    fun `more menu stays in the top bar and not in the five-tab row`() {
        val actions = render()
        rule.runOnIdle { assertTrue(actions.content != null) }
        val more = rule.onNodeWithTag("dnslog-more").getUnclippedBoundsInRoot()
        val tabs = rule.onNodeWithTag("dns-tabs").getUnclippedBoundsInRoot()
        assertTrue("more action sits above the tab row (${more.bottom} vs ${tabs.top})", more.bottom.value <= tabs.top.value + 0.5f)
        assertTrue(
            "more action end edge on the page margin (${more.right} vs 344)",
            abs(more.right.value - 344f) <= 0.6f,
        )
        rule.onAllNodesWithTag("dnslog-more").assertCountEquals(1)
    }

    // ---- evidence matrix --------------------------------------------------

    private fun captureMatrix(prefix: String, rowScales: Set<Float>, scrollScales: Set<Float>) {
        val vm = viewModel()
        var scale by mutableFloatStateOf(1f)
        var dark by mutableStateOf(false)
        var black by mutableStateOf(false)
        rule.setContent {
            Harness(vm, scale, dark, black, rtl = false, actions = TopBarActionsState())
        }
        rule.waitForIdle()
        listOf(1.0f, 1.3f, 1.5f, 2.0f).forEach { s ->
            val label = when (s) {
                1.0f -> "1.0"
                1.3f -> "1.3"
                1.5f -> "1.5"
                else -> "2.0"
            }
            scale = s
            listOf("light", "dark", "black").forEach { theme ->
                dark = theme != "light"
                black = theme == "black"
                rule.waitForIdle()
                val row = rule.onAllNodesWithTag("dns-tabs-row").fetchSemanticsNodes().isNotEmpty()
                if (s in rowScales) assertTrue("$prefix $label $theme row", row) else assertTrue("$prefix $label $theme scroll", !row)
                if (s in scrollScales) {
                    assertTrue("$prefix $label $theme scroll", !row)
                }
                capture("c-dns-$prefix-$label-$theme")
            }
            dark = false
            black = false
            // Five selected states at 1.0 light (ALL is the matrix frame).
            if (s == 1.0f) {
                listOf("ANOMALY", "RECENT", "MOST", "SLOWEST").forEach { view ->
                    selectView(view)
                    capture("c-dns-$prefix-1.0-light-${view.lowercase()}")
                }
                selectView("ALL")
            }
        }
    }

    @Test
    fun `en matrix captures`() {
        captureMatrix("en", rowScales = setOf(1.0f, 1.3f), scrollScales = setOf(1.5f, 2.0f))
    }

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
    fun `zh matrix captures`() {
        captureMatrix("zh", rowScales = setOf(1.0f, 1.3f, 1.5f, 2.0f), scrollScales = emptySet())
    }

    @Test
    @Config(qualifiers = "zh-rTW-w360dp-h800dp-xxhdpi")
    fun `zh-Hant matrix captures`() {
        captureMatrix("zh-hant", rowScales = setOf(1.0f, 1.3f, 1.5f, 2.0f), scrollScales = emptySet())
    }

    // ---- rescan (1.0.15 final-HEAD sweep) ---------------------------------

    private val rescanKeyboard = object : InputModeManager {
        override val inputMode: InputMode get() = InputMode.Keyboard
        override fun requestInputMode(inputMode: InputMode): Boolean = true
    }

    private fun isAccent(argb: Int, accent: Int): Boolean {
        val dr = abs(((argb shr 16) and 0xFF) - ((accent shr 16) and 0xFF))
        val dg = abs(((argb shr 8) and 0xFF) - ((accent shr 8) and 0xFF))
        val db = abs((argb and 0xFF) - (accent and 0xFF))
        return dr + dg + db <= 60
    }

    private fun ringPixels(bitmap: Bitmap, tag: String, accent: Int): Int {
        val b = rule.onNodeWithTag(tag, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val density = rule.density.density
        val left = (b.left.value * density).toInt()
        val right = (b.right.value * density).toInt()
        val top = (b.top.value * density).toInt()
        val bottom = (b.bottom.value * density).toInt()
        val strip = (2 * density).toInt().coerceAtLeast(2)
        var hits = 0
        for (y in top until minOf(top + strip, bitmap.height)) {
            for (x in left until minOf(right, bitmap.width)) {
                if (isAccent(bitmap.getPixel(x, y), accent)) hits++
            }
        }
        for (y in maxOf(bottom - strip, 0) until minOf(bottom, bitmap.height)) {
            for (x in left until minOf(right, bitmap.width)) {
                if (isAccent(bitmap.getPixel(x, y), accent)) hits++
            }
        }
        return hits
    }

    private fun rescanMatrix(locale: String, rowScales: Set<Float>, scrollScales: Set<Float>) {
        val vm = viewModel()
        var scale by mutableFloatStateOf(1f)
        var dark by mutableStateOf(false)
        var black by mutableStateOf(false)
        rule.setContent {
            Harness(vm, scale, dark, black, rtl = false, actions = TopBarActionsState())
        }
        rule.waitForIdle()
        val densityPx = rule.density.density
        listOf(1.0f, 1.3f, 1.5f, 2.0f).forEach { s ->
            val label = when (s) {
                1.0f -> "1.0"
                1.3f -> "1.3"
                1.5f -> "1.5"
                else -> "2.0"
            }
            scale = s
            rule.waitForIdle()
            val row = rule.onAllNodesWithTag("dns-tabs-row").fetchSemanticsNodes().isNotEmpty()
            val scroll = rule.onAllNodesWithTag("dns-tabs-scroll").fetchSemanticsNodes().isNotEmpty()
            if (s in rowScales) assertTrue("rescan $locale $label row", row && !scroll)
            if (s in scrollScales) assertTrue("rescan $locale $label scroll", scroll && !row)
            if (s == 1.0f) {
                assertGapGeometry("rescan-$locale-1.0", scanInk(decorBitmap(), densityPx))
                assertExactlyOneSelected()
            }
            listOf("light", "dark", "black").forEach { theme ->
                dark = theme != "light"
                black = theme == "black"
                rule.waitForIdle()
                capture("rescan-dns-$locale-$label-$theme")
            }
            dark = false
            black = false
        }
    }

    @Test
    fun `rescan en matrix`() {
        rescanMatrix("en", rowScales = setOf(1.0f, 1.3f), scrollScales = setOf(1.5f, 2.0f))
    }

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
    fun `rescan zh matrix`() {
        rescanMatrix("zh", rowScales = setOf(1.0f, 1.3f, 1.5f, 2.0f), scrollScales = emptySet())
    }

    @Test
    @Config(qualifiers = "zh-rTW-w360dp-h800dp-xxhdpi")
    fun `rescan zh-Hant matrix`() {
        rescanMatrix("zh-hant", rowScales = setOf(1.0f, 1.3f, 1.5f, 2.0f), scrollScales = emptySet())
    }

    @Test
    fun `rescan tabs form a selectable group with role tabs and a visible focus ring`() {
        val vm = viewModel()
        var accentArgb by mutableIntStateOf(0)
        rule.setContent {
            StarveilTheme(darkTheme = false, pureBlack = false) {
                accentArgb = StarveilColors.accent.toArgb()
                CompositionLocalProvider(
                    LocalInputModeManager provides rescanKeyboard,
                    LocalTopBarActions provides TopBarActionsState(),
                ) {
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
                        ) {
                            Text(
                                text = stringResource(R.string.settings_dns_log_title),
                                style = StarveilType.subPageTitle,
                                color = StarveilColors.ink,
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .padding(start = StarveilSpacing.pageMargin),
                            )
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            DnsLogScreen(viewModel = vm)
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        rule.onNodeWithTag("dns-tabs-row")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup))
        views.forEach { view ->
            rule.onNodeWithTag("dns-tab-$view")
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
        }
        assertExactlyOneSelected()
        val before = decorBitmap()
        assertTrue("no ring before focus", ringPixels(before, "dns-tab-ALL", accentArgb) == 0)
        rule.onNodeWithTag("dns-tab-RECENT").performSemanticsAction(SemanticsActions.RequestFocus)
        rule.waitForIdle()
        val focused = decorBitmap()
        val hits = ringPixels(focused, "dns-tab-RECENT", accentArgb)
        assertTrue("focused DNS tab draws accent ring (hits=$hits)", hits > 10)
        assertTrue("unfocused tab has no ring", ringPixels(focused, "dns-tab-ALL", accentArgb) == 0)
        File(outDir, "rescan-dns-focus-1.0-en.png").outputStream().use {
            focused.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        rule.onNodeWithTag("dns-domain-fast.example.com")
            .performSemanticsAction(SemanticsActions.RequestFocus)
        rule.waitForIdle()
        val rowFocused = decorBitmap()
        val rowHits = ringPixels(rowFocused, "dns-domain-fast.example.com", accentArgb)
        assertTrue("focused DNS domain row draws accent ring (hits=$rowHits)", rowHits > 10)
        assertTrue(
            "tab ring cleared when row holds focus",
            ringPixels(rowFocused, "dns-tab-RECENT", accentArgb) == 0,
        )
        File(outDir, "rescan-dns-focus-row-1.0-en.png").outputStream().use {
            rowFocused.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test
    fun `rescan rtl keeps the widened gap between anomaly and recent`() {
        val vm = viewModel()
        rule.setContent {
            Harness(vm, 1f, dark = false, black = false, rtl = true, actions = TopBarActionsState())
        }
        rule.waitForIdle()
        val scan = scanInk(decorBitmap(), rule.density.density)
        assertTrue("rescan rtl: all five ink boxes found", scan.boxes.all { it != null })
        val spatial = listOf(4, 3, 2, 1, 0)
        val gaps = (0..3).map { k ->
            scan.boxes[spatial[k + 1]]!!.first - scan.boxes[spatial[k]]!!.second
        }
        assertTrue("rescan rtl wide gap 36±2: ${gaps[2]}", abs(gaps[2] - 36f) <= 2.0f + 0.001f)
        listOf(gaps[0], gaps[1], gaps[3]).forEach { g ->
            assertTrue("rescan rtl base gap $g within 16±1", abs(g - 16f) <= 1.0f + 0.001f)
        }
        capture("rescan-dns-rtl-1.0-en")
    }
}
