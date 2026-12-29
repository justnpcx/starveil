package com.justnpcx.starveil.feature.settings

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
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
 * z71 C1: DNS five views.
 *
 * The tab row is five plain-text radios spread across the content column
 * (first ink left x=16, last right x=344, 44dp hit height, selected ink1
 * SemiBold with the 14×2dp theme underline from A1, unselected ink2, the
 * anomaly|recent gap 1.5× the other gaps). All/Issues are flat query feeds
 * (duplicates repeated, Issues only filters); Recent/Most/Slowest group by
 * domain with count, latest and average durations in one-character/short
 * units; the anomaly empty state uses the shared StarveilEmptyState.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DnsLogC1Test {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val now = 1_700_000_000_000L
    private val views = listOf("ALL", "ANOMALY", "RECENT", "MOST", "SLOWEST")

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.22-c-20261229").apply { mkdirs() }
    }

    private data class Recorded(
        val host: String,
        val durationMs: Long,
        val outcome: DnsOutcome = DnsOutcome.DOH,
        val atMs: Long,
    )

    private fun fixture(): List<Recorded> = listOf(
        Recorded("fast.example.com", 100, atMs = now - 1_000),
        Recorded("fast.example.com", 110, atMs = now - 2_000),
        Recorded("slow.example.com", 900, atMs = now - 3_000),
        Recorded("fail.example.com", 80, DnsOutcome.FAILED, now - 4_000),
        Recorded("mid.example.com", 250, atMs = now - 5_000),
    )

    private fun cleanFixture(): List<Recorded> = listOf(
        Recorded("fast.example.com", 100, atMs = now - 1_000),
        Recorded("fast.example.com", 110, atMs = now - 2_000),
    )

    private fun viewModel(entries: List<Recorded> = fixture()): DnsLogViewModel {
        val metrics = DnsMetrics()
        entries.forEach { metrics.record(it.durationMs, it.outcome, host = it.host, resolver = "223.5.5.5", atMs = it.atMs) }
        return DnsLogViewModel(metrics, { now }, false)
    }

    private fun DpRect.w() = (right - left).value
    private fun DpRect.h() = (bottom - top).value

    private fun render(
        vm: DnsLogViewModel = viewModel(),
        scale: Float = 1f,
        dark: Boolean = false,
        black: Boolean = false,
        rtl: Boolean = false,
    ): Pair<IntArray, TopBarActionsState> {
        val colors = IntArray(3)
        val actions = TopBarActionsState()
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = dark, pureBlack = black) {
                colors[0] = StarveilColors.accent.toArgb()
                colors[1] = StarveilColors.ink.toArgb()
                colors[2] = StarveilColors.ink2.toArgb()
                CompositionLocalProvider(
                    LocalDensity provides Density(base.density, scale),
                    LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
                    LocalTopBarActions provides actions,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg),
                    ) {
                        DnsLogScreen(viewModel = vm)
                    }
                }
            }
        }
        rule.waitForIdle()
        return colors to actions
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

    private fun labelBounds(view: String): DpRect =
        rule.onNodeWithTag("dns-tab-label-$view", useUnmergedTree = true).getUnclippedBoundsInRoot()

    private fun labelLayout(view: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithTag("dns-tab-label-$view", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.first()
    }

    private fun selectView(view: String) {
        rule.onNodeWithTag("dns-tab-$view").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
    }

    private fun assertFiveTabGeometry(label: String, rtl: Boolean = false) {
        val bounds = views.map { labelBounds(it) }
        val row = rule.onNodeWithTag("dns-tabs-row", useUnmergedTree = true).getUnclippedBoundsInRoot()
        if (!rtl) {
            assertTrue("$label: first label left at x=16 (${bounds.first().left})", abs(bounds.first().left.value - 16f) <= 0.6f)
            assertTrue("$label: last label right at x=344 (${bounds.last().right})", abs(bounds.last().right.value - 344f) <= 0.6f)
        } else {
            assertTrue("$label: first label right at x=344 (${bounds.first().right})", abs(bounds.first().right.value - 344f) <= 0.6f)
            assertTrue("$label: last label left at x=16 (${bounds.last().left})", abs(bounds.last().left.value - 16f) <= 0.6f)
        }
        // Logical gaps: ALL|ANOMALY, ANOMALY|RECENT (wide), RECENT|MOST, MOST|SLOWEST.
        val gaps = (0..3).map { i ->
            if (!rtl) bounds[i + 1].left.value - bounds[i].right.value
            else bounds[i].left.value - bounds[i + 1].right.value
        }
        val base = listOf(gaps[0], gaps[2], gaps[3])
        assertTrue("$label: base gaps equal (${base})", base.maxOf { it } - base.minOf { it } <= 0.6f)
        assertTrue("$label: base gaps positive (${base})", base.all { it > 0f })
        assertTrue(
            "$label: anomaly|recent gap ${gaps[1]} is 1.5x base ${base[0]}",
            abs(gaps[1] - base[0] * 1.5f) <= 0.7f,
        )
        views.forEach { view ->
            val tab = rule.onNodeWithTag("dns-tab-$view").getUnclippedBoundsInRoot()
            assertTrue("$label: $view hit height 44dp (${tab.h()})", abs(tab.h() - 44f) <= 0.5f)
            assertTrue(
                "$label: $view label inside tab",
                tab.left.value <= bounds[views.indexOf(view)].left.value + 0.6f &&
                    tab.right.value >= bounds[views.indexOf(view)].right.value - 0.6f,
            )
        }
        assertTrue("$label: tab row height 44dp (${row.h()})", abs(row.h() - 44f) <= 0.5f)
    }

    private fun accentBounds(bitmap: Bitmap, view: String, accent: Int, density: Float): IntArray {
        val b = labelBounds(view)
        val x0 = ((b.left.value - 2f) * density).toInt().coerceIn(0, bitmap.width - 1)
        val x1 = ((b.right.value + 2f) * density).toInt().coerceIn(0, bitmap.width - 1)
        val y0 = ((b.bottom.value - 3f) * density).toInt().coerceIn(0, bitmap.height - 1)
        val y1 = ((b.bottom.value + 10f) * density).toInt().coerceIn(0, bitmap.height - 1)
        var minX = Int.MAX_VALUE
        var maxX = -1
        var minY = Int.MAX_VALUE
        var maxY = -1
        for (y in y0..y1) {
            for (x in x0..x1) {
                val p = bitmap.getPixel(x, y)
                val dr = abs(Color.red(p) - Color.red(accent))
                val dg = abs(Color.green(p) - Color.green(accent))
                val db = abs(Color.blue(p) - Color.blue(accent))
                if (dr + dg + db <= 90 && Color.blue(p) - Color.red(p) >= 20) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        return intArrayOf(minX, maxX, minY, maxY)
    }

    private fun assertUnderline(label: String, bitmap: Bitmap, view: String, accent: Int, density: Float) {
        val box = accentBounds(bitmap, view, accent, density)
        assertTrue("$label: underline pixels found under $view", box[1] >= box[0] && box[3] >= box[2])
        val width = (box[1] - box[0] + 1) / density
        val height = (box[3] - box[2] + 1) / density
        val center = (box[0] + box[1] + 1) / 2f / density
        val labelBounds = labelBounds(view)
        val labelCenter = (labelBounds.left.value + labelBounds.right.value) / 2f
        assertTrue("$label: underline width $width ≈ 14dp", abs(width - 14f) <= 0.9f)
        assertTrue("$label: underline height $height ≈ 2dp", abs(height - 2f) <= 0.6f)
        assertTrue("$label: underline centered ($center vs $labelCenter)", abs(center - labelCenter) <= 0.8f)
    }

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
    fun `five plain text radios spread with 1_5x gap 44dp hit and A1 underline`() {
        val (colors, _) = render()
        assertFiveTabGeometry("zh-Hans")
        val accent = colors[0]
        val ink = colors[1]
        val ink2 = colors[2]
        val density = rule.density.density

        rule.onNodeWithTag("dns-tab-ALL").assertIsSelected()
        rule.onNodeWithTag("dns-tab-ANOMALY").assertIsNotSelected()
        rule.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Tab))
            .assertCountEquals(5)

        views.forEach { view ->
            val layout = labelLayout(view)
            val selected = view == "ALL"
            val weight = layout.layoutInput.style.fontWeight?.weight
            assertEquals("$view weight", if (selected) FontWeight.SemiBold.weight else FontWeight.Normal.weight, weight)
            assertEquals("$view color", if (selected) ink else ink2, layout.layoutInput.style.color.toArgb())
            assertEquals("$view single line", 1, layout.lineCount)
            assertTrue("$view not ellipsized", !layout.isLineEllipsized(0))
        }
        val bitmap = decorBitmap()
        assertUnderline("ALL selected", bitmap, "ALL", accent, density)
        views.drop(1).forEach { view ->
            val box = accentBounds(bitmap, view, accent, density)
            assertTrue("no underline under $view", box[1] < box[0])
        }

        selectView("MOST")
        rule.onNodeWithTag("dns-tab-MOST").assertIsSelected()
        rule.onNodeWithTag("dns-tab-ALL").assertIsNotSelected()
        rule.onAllNodes(isSelected()).assertCountEquals(1)
        assertEquals(FontWeight.SemiBold.weight, labelLayout("MOST").layoutInput.style.fontWeight?.weight)
        assertEquals(FontWeight.Normal.weight, labelLayout("ALL").layoutInput.style.fontWeight?.weight)
        val moved = decorBitmap()
        assertUnderline("MOST selected", moved, "MOST", accent, density)
        assertTrue("no underline under ALL after move", accentBounds(moved, "ALL", accent, density)[1] < 0)
        assertTrue(
            "no underline under ANOMALY",
            accentBounds(moved, "ANOMALY", accent, density)[1] < 0,
        )
    }

    @Test
    @Config(qualifiers = "zh-rTW-w360dp-h800dp-xxhdpi")
    fun `zh-Hant tabs keep the same spread geometry`() {
        render()
        assertFiveTabGeometry("zh-Hant")
        listOf("全部", "異常", "最近", "最常", "最慢").forEach { label ->
            rule.onAllNodesWithText(label).assertCountEquals(1)
        }
    }

    @Test
    fun `en tabs keep the same spread geometry`() {
        render()
        assertFiveTabGeometry("en")
        listOf("All", "Issues", "Recent", "Most", "Slowest").forEach { label ->
            rule.onAllNodesWithText(label).assertCountEquals(1)
        }
    }

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
    fun `rtl mirrors the spread order and keeps the wide gap between anomaly and recent`() {
        render(rtl = true)
        assertFiveTabGeometry("rtl", rtl = true)
        rule.onNodeWithTag("dns-tab-ALL").assertIsSelected()
    }

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
    fun `zh tabs stay single line and unclipped at every font scale`() {
        val vm = viewModel()
        var scale by mutableFloatStateOf(1f)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(
                    LocalDensity provides Density(base.density, scale),
                    LocalTopBarActions provides TopBarActionsState(),
                ) {
                    Box(Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        DnsLogScreen(viewModel = vm)
                    }
                }
            }
        }
        rule.waitForIdle()
        listOf(1.0f, 1.3f, 1.5f, 2.0f).forEach { s ->
            scale = s
            rule.waitForIdle()
            assertTrue(
                "zh $s: row layout",
                rule.onAllNodesWithTag("dns-tabs-row").fetchSemanticsNodes().isNotEmpty(),
            )
            views.forEach { view ->
                val layout = labelLayout(view)
                assertEquals("zh $s $view single line", 1, layout.lineCount)
                assertTrue("zh $s $view not ellipsized", !layout.isLineEllipsized(0))
            }
            assertFiveTabGeometry("zh $s")
        }
    }

    @Test
    fun `en large scales scroll with full labels instead of clipping`() {
        val vm = viewModel()
        var scale by mutableFloatStateOf(1f)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(
                    LocalDensity provides Density(base.density, scale),
                    LocalTopBarActions provides TopBarActionsState(),
                ) {
                    Box(Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        DnsLogScreen(viewModel = vm)
                    }
                }
            }
        }
        rule.waitForIdle()
        scale = 2.0f
        rule.waitForIdle()
        assertTrue(
            "en 2.0: tabs scroll",
            rule.onAllNodesWithTag("dns-tabs-scroll").fetchSemanticsNodes().isNotEmpty(),
        )
        views.forEach { view ->
            val layout = labelLayout(view)
            assertEquals("en 2.0 $view single line", 1, layout.lineCount)
            assertTrue("en 2.0 $view not ellipsized", !layout.isLineEllipsized(0))
            rule.onNodeWithTag("dns-tab-label-$view", useUnmergedTree = true)
                .assertTextEquals(layout.layoutInput.text.text)
        }
        selectView("SLOWEST")
        val selected = rule.onNodeWithTag("dns-tab-SLOWEST").getUnclippedBoundsInRoot()
        assertTrue(
            "en 2.0 selected SLOWEST scrolled into view (${selected.left}..${selected.right})",
            selected.left.value >= 15.5f && selected.right.value <= 344.5f,
        )
    }

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
    fun `all and anomaly views are flat query feeds and anomaly only filters`() {
        render()
        // ALL: one row per query, newest first, duplicate hosts repeated.
        rule.onAllNodesWithTag("dns-query-row-0", useUnmergedTree = true).assertCountEquals(1)
        rule.onNodeWithTag("dns-query-host-0", useUnmergedTree = true).assertTextEquals("fast.example.com")
        rule.onNodeWithTag("dns-query-host-1", useUnmergedTree = true).assertTextEquals("fast.example.com")
        rule.onNodeWithTag("dns-query-host-2", useUnmergedTree = true).assertTextEquals("slow.example.com")
        rule.onNodeWithTag("dns-query-host-3", useUnmergedTree = true).assertTextEquals("fail.example.com")
        rule.onNodeWithTag("dns-query-host-4", useUnmergedTree = true).assertTextEquals("mid.example.com")
        rule.onNodeWithTag("dns-query-duration-0", useUnmergedTree = true).assertTextEquals("100ms")
        rule.onNodeWithTag("dns-query-duration-2", useUnmergedTree = true).assertTextEquals("900ms")
        rule.onNodeWithTag("dns-query-failed-3", useUnmergedTree = true).assertTextEquals(" · 失败")
        assertTrue(
            "ALL has no domain group rows",
            rule.onAllNodesWithText("fast.example.com").fetchSemanticsNodes().size == 2,
        )
        rule.onAllNodesWithTag("dns-domain-fast.example.com").assertCountEquals(0)
        assertTrue(
            "newest query first",
            rule.onNodeWithTag("dns-query-row-0").getUnclippedBoundsInRoot().top <
                rule.onNodeWithTag("dns-query-row-1").getUnclippedBoundsInRoot().top &&
                rule.onNodeWithTag("dns-query-row-1").getUnclippedBoundsInRoot().top <
                rule.onNodeWithTag("dns-query-row-2").getUnclippedBoundsInRoot().top,
        )

        // ANOMALY: only the failed and >=400ms entries, preserving stream order.
        selectView("ANOMALY")
        rule.onAllNodesWithTag("dns-query-row-0", useUnmergedTree = true).assertCountEquals(1)
        rule.onAllNodesWithTag("dns-query-row-1", useUnmergedTree = true).assertCountEquals(1)
        rule.onAllNodesWithTag("dns-query-row-2", useUnmergedTree = true).assertCountEquals(0)
        rule.onNodeWithTag("dns-query-host-0", useUnmergedTree = true).assertTextEquals("slow.example.com")
        rule.onNodeWithTag("dns-query-host-1", useUnmergedTree = true).assertTextEquals("fail.example.com")
        rule.onNodeWithTag("dns-query-duration-0", useUnmergedTree = true).assertTextEquals("900ms")
        rule.onNodeWithTag("dns-query-failed-1", useUnmergedTree = true).assertTextEquals(" · 失败")
        assertTrue(
            "anomaly keeps newest-first stream order (slow before fail)",
            rule.onNodeWithTag("dns-query-row-0").getUnclippedBoundsInRoot().top <
                rule.onNodeWithTag("dns-query-row-1").getUnclippedBoundsInRoot().top,
        )
        rule.onAllNodesWithText("fast.example.com").assertCountEquals(0)
        rule.onAllNodesWithText("mid.example.com").assertCountEquals(0)
    }

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
    fun `recent most slowest group by domain with count latest and average units`() {
        render()
        selectView("RECENT")
        rule.onAllNodesWithTag("dns-domain-fast.example.com").assertCountEquals(1)
        rule.onAllNodesWithTag("dns-domain-slow.example.com").assertCountEquals(1)
        rule.onAllNodesWithTag("dns-domain-fail.example.com").assertCountEquals(1)
        rule.onAllNodesWithTag("dns-domain-mid.example.com").assertCountEquals(1)
        // Recent order: fast (-1000), slow (-3000), fail (-4000), mid (-5000).
        val recentTops = listOf("fast.example.com", "slow.example.com", "fail.example.com", "mid.example.com").map {
            rule.onNodeWithTag("dns-domain-$it").getUnclippedBoundsInRoot().top.value
        }
        assertTrue("recent order", recentTops == recentTops.sorted())
        rule.onNodeWithTag("dns-domain-count-fast.example.com", useUnmergedTree = true).assertTextEquals(" · 2次")
        rule.onNodeWithTag("dns-domain-avg-fast.example.com", useUnmergedTree = true).assertTextEquals("平均 105ms")
        rule.onNodeWithTag("dns-domain-recent-fast.example.com", useUnmergedTree = true).assertTextEquals("最近 100ms")
        rule.onNodeWithTag("dns-domain-failed-fail.example.com", useUnmergedTree = true).assertTextEquals(" · 失败")
        // The newest group is expanded by default; collapsing is in place.
        rule.onNodeWithTag("dns-expanded-fast.example.com").assertExists()
        rule.onNodeWithTag("dns-domain-fast.example.com").performClick()
        rule.waitForIdle()
        rule.onAllNodesWithTag("dns-expanded-fast.example.com").assertCountEquals(0)

        selectView("MOST")
        val mostTops = listOf("fast.example.com", "slow.example.com", "fail.example.com", "mid.example.com").map {
            rule.onNodeWithTag("dns-domain-$it").getUnclippedBoundsInRoot().top.value
        }
        assertTrue("most order", mostTops == mostTops.sorted())

        selectView("SLOWEST")
        val slowTops = listOf("slow.example.com", "mid.example.com", "fast.example.com", "fail.example.com").map {
            rule.onNodeWithTag("dns-domain-$it").getUnclippedBoundsInRoot().top.value
        }
        assertTrue("slowest order", slowTops == slowTops.sorted())
        listOf("dns-domain-count-slow.example.com" to " · 1次", "dns-domain-avg-slow.example.com" to "平均 900ms", "dns-domain-recent-slow.example.com" to "最近 900ms").forEach { (tag, text) ->
            rule.onNodeWithTag(tag, useUnmergedTree = true).assertTextEquals(text)
        }
    }

    @Test
    fun `en grouped rows use compact short units`() {
        render()
        selectView("RECENT")
        rule.onNodeWithTag("dns-domain-count-fast.example.com", useUnmergedTree = true).assertTextEquals(" · 2×")
        rule.onNodeWithTag("dns-domain-avg-fast.example.com", useUnmergedTree = true).assertTextEquals("avg 105ms")
        rule.onNodeWithTag("dns-domain-recent-fast.example.com", useUnmergedTree = true).assertTextEquals("latest 100ms")
    }

    @Test
    @Config(qualifiers = "zh-rTW-w360dp-h800dp-xxhdpi")
    fun `zh-Hant grouped rows use compact short units`() {
        render()
        selectView("RECENT")
        rule.onNodeWithTag("dns-domain-count-fast.example.com", useUnmergedTree = true).assertTextEquals(" · 2次")
        rule.onNodeWithTag("dns-domain-avg-fast.example.com", useUnmergedTree = true).assertTextEquals("平均 105ms")
        rule.onNodeWithTag("dns-domain-recent-fast.example.com", useUnmergedTree = true).assertTextEquals("最近 100ms")
    }

    private fun assertAnomalyEmpty(title: String, body: String) {
        render(viewModel(cleanFixture()))
        selectView("ANOMALY")
        rule.onNodeWithTag("dns-anomaly-empty").assertExists()
        rule.onNodeWithTag("starveil-empty-state").assertExists()
        rule.onNodeWithText(title).assertExists()
        rule.onNodeWithText(body).assertExists()
        rule.onNodeWithTag("dns-probe-note", useUnmergedTree = true).assertExists()
        rule.onAllNodesWithTag("dns-list-card").assertCountEquals(0)
        rule.onAllNodesWithTag("dns-query-row-0", useUnmergedTree = true).assertCountEquals(0)
        rule.onNodeWithTag("dns-tab-ANOMALY").assertIsSelected()
        rule.onNodeWithTag("dns-tab-ALL").assertIsNotSelected()
        val card = rule.onNodeWithTag("starveil-empty-state").getUnclippedBoundsInRoot()
        assertTrue("empty card spans the content column (${card.left}..${card.right})", abs(card.left.value - 16f) <= 0.6f && abs(card.right.value - 344f) <= 0.6f)
    }

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
    fun `anomaly empty state zh-Hans copy and shared component`() {
        assertAnomalyEmpty("暂无异常记录", "最近的解析都正常")
    }

    @Test
    fun `anomaly empty state en copy and shared component`() {
        assertAnomalyEmpty("No anomalies", "Recent lookups all resolved normally")
    }

    @Test
    @Config(qualifiers = "zh-rTW-w360dp-h800dp-xxhdpi")
    fun `anomaly empty state zh-Hant copy and shared component`() {
        assertAnomalyEmpty("暫無異常記錄", "最近的解析都正常")
    }

    // ---- evidence matrix --------------------------------------------------

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
    fun `zh-Hans evidence captures`() {
        val vm = viewModel()
        var scale by mutableFloatStateOf(1f)
        var dark by mutableStateOf(false)
        var black by mutableStateOf(false)
        var rtl by mutableStateOf(false)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = dark, pureBlack = black) {
                CompositionLocalProvider(
                    LocalDensity provides Density(base.density, scale),
                    LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
                    LocalTopBarActions provides TopBarActionsState(),
                ) {
                    Box(Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        DnsLogScreen(viewModel = vm)
                    }
                }
            }
        }
        rule.waitForIdle()
        listOf("light", "dark", "black").forEach { theme ->
            dark = theme != "light"
            black = theme == "black"
            rule.waitForIdle()
            capture("dns-all-1.0-zh-Hans-ltr-$theme")
        }
        dark = false
        black = false
        listOf("ANOMALY" to "anomaly", "RECENT" to "recent", "MOST" to "most", "SLOWEST" to "slowest").forEach { (view, name) ->
            selectView(view)
            capture("dns-$name-1.0-zh-Hans-ltr-light")
        }
        selectView("RECENT")
        capture("dns-recent-expanded-1.0-zh-Hans-ltr-light")
        selectView("ALL")
        listOf(1.3f to "1.3", 1.5f to "1.5", 2.0f to "2.0").forEach { (s, label) ->
            scale = s
            rule.waitForIdle()
            capture("dns-all-$label-zh-Hans-ltr-light")
        }
        scale = 1f
        rtl = true
        rule.waitForIdle()
        capture("dns-all-1.0-zh-Hans-rtl-light")
    }

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
    fun `zh-Hans anomaly empty evidence captures`() {
        render(viewModel(cleanFixture()))
        selectView("ANOMALY")
        capture("dns-anomaly-empty-1.0-zh-Hans-ltr-light")
    }

    @Test
    fun `en evidence captures`() {
        render()
        capture("dns-all-1.0-en-ltr-light")
        selectView("RECENT")
        capture("dns-recent-1.0-en-ltr-light")
    }

    @Test
    fun `en anomaly empty evidence capture`() {
        render(viewModel(cleanFixture()))
        selectView("ANOMALY")
        capture("dns-anomaly-empty-1.0-en-ltr-light")
    }

    @Test
    @Config(qualifiers = "zh-rTW-w360dp-h800dp-xxhdpi")
    fun `zh-Hant evidence captures`() {
        render()
        capture("dns-all-1.0-zh-Hant-ltr-light")
        selectView("RECENT")
        capture("dns-recent-1.0-zh-Hant-ltr-light")
    }

    @Test
    @Config(qualifiers = "zh-rTW-w360dp-h800dp-xxhdpi")
    fun `zh-Hant anomaly empty evidence capture`() {
        render(viewModel(cleanFixture()))
        selectView("ANOMALY")
        capture("dns-anomaly-empty-1.0-zh-Hant-ltr-light")
    }
}
