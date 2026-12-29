package com.justnpcx.starveil.feature.settings

import android.content.ClipboardManager
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * E1 regression coverage under the z71 C1 five-view model: conclusion bar,
 * probe notes, flat All/Issues feeds, grouped Recent/Most/Slowest with
 * expanded stats, empty state, ⋯ menu, dark/RTL/zh-Hant.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DnsLogE1Test {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val now = 1_700_000_000_000L

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "feature/settings/build/dns-e1-captures").apply { mkdirs() }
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

    private fun metrics(vararg entries: Recorded): DnsMetrics = DnsMetrics().apply {
        entries.forEach { record(it.durationMs, it.outcome, host = it.host, resolver = it.resolver, atMs = it.atMs) }
    }

    private data class Recorded(
        val host: String,
        val durationMs: Long,
        val outcome: DnsOutcome,
        val atMs: Long,
        val resolver: String = "223.5.5.5",
    )

    private fun fixture(): List<Recorded> = listOf(
        Recorded("fast.example.com", 100, DnsOutcome.DOH, now - 1_000),
        Recorded("fast.example.com", 200, DnsOutcome.DOH, now - 5_000),
        Recorded("fast.example.com", 300, DnsOutcome.DOH, now - 9_000),
        Recorded("slow.example.com", 900, DnsOutcome.DOH, now - 2_000),
        Recorded("slow.example.com", 500, DnsOutcome.DOH, now - 3_000),
        Recorded("slow.example.com", 120, DnsOutcome.DOH, now - 4_000),
        Recorded("fail.example.com", 80, DnsOutcome.FAILED, now - 1_500),
        Recorded("", 0, DnsOutcome.CACHE, now - 500),
        Recorded("1.2.3.4", 0, DnsOutcome.LITERAL, now - 600),
        Recorded("old.example.com", 10, DnsOutcome.DOH, now - DNS_WINDOW_MS - 1),
    )

    private fun viewModel(entries: List<Recorded> = fixture()): DnsLogViewModel =
        DnsLogViewModel(metrics(*entries.toTypedArray()), { now }, false)

    private fun androidx.compose.ui.unit.DpRect.h() = (bottom - top).value

    private fun gap(message: String, expected: Float, actual: Float) {
        assertEquals(message, expected, actual, 1f)
    }

    private fun render(
        vm: DnsLogViewModel,
        scale: Float = 1f,
        dark: Boolean = false,
        rtl: Boolean = false,
        actions: TopBarActionsState? = null,
    ) {
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = dark) {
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
        rule.waitForIdle()
    }

    @Test
    fun `conclusion bounds, five views and expanded stats match the fixture`() {
        val vm = viewModel()
        render(vm)

        val title = rule.onNodeWithTag("title-slot").getUnclippedBoundsInRoot()
        val conclusion = rule.onNodeWithTag("dns-conclusion").getUnclippedBoundsInRoot()
        val tabs = rule.onNodeWithTag("dns-tabs").getUnclippedBoundsInRoot()
        val listCard = rule.onNodeWithTag("dns-list-card").getUnclippedBoundsInRoot()
        gap("title slot→conclusion", 12f, (conclusion.top - title.bottom).value)
        gap("conclusion→views", 12f, (tabs.top - conclusion.bottom).value)
        gap("views→list card", 12f, (listCard.top - tabs.bottom).value)
        assertTrue("summary height <= 120dp at 1.0", conclusion.h() <= 120f)
        gap("views touch height", 44f, tabs.h())

        rule.onNodeWithTag("dns-conclusion-text", useUnmergedTree = true).assertTextEquals("Last hour: 7 queries.")
        rule.onNodeWithTag("dns-conclusion-avg", useUnmergedTree = true).assertTextEquals("avg 314ms")
        rule.onNodeWithTag("dns-probe-note", useUnmergedTree = true).assertTextEquals("Probe sampling — not real queries.")
        rule.onNodeWithTag("dns-missing-note", useUnmergedTree = true).assertTextEquals(
            "Resolver, cache, fallback and misrouting are not recorded.",
        )
        rule.onNodeWithTag("dns-tab-ALL").assertIsSelected()
        rule.onNodeWithTag("dns-tab-ANOMALY").assertIsNotSelected()
        capture("dns-e1-1.0-en-light")

        // ALL: flat query feed, newest first, duplicate hosts repeated.
        rule.onNodeWithTag("dns-query-host-0", useUnmergedTree = true).assertTextEquals("fast.example.com")
        rule.onNodeWithTag("dns-query-host-1", useUnmergedTree = true).assertTextEquals("fail.example.com")
        rule.onNodeWithTag("dns-query-host-2", useUnmergedTree = true).assertTextEquals("slow.example.com")
        rule.onNodeWithTag("dns-query-duration-0", useUnmergedTree = true).assertTextEquals("100ms")
        rule.onNodeWithTag("dns-query-failed-1", useUnmergedTree = true).assertTextEquals(" · failed")
        rule.onAllNodesWithText("fast.example.com").assertCountEquals(3)

        // ANOMALY: only failed / >=400ms entries, preserving stream order.
        rule.onNodeWithTag("dns-tab-ANOMALY").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("dns-tab-ANOMALY").assertIsSelected()
        rule.onNodeWithTag("dns-tab-ALL").assertIsNotSelected()
        rule.onNodeWithTag("dns-query-host-0", useUnmergedTree = true).assertTextEquals("fail.example.com")
        rule.onNodeWithTag("dns-query-host-1", useUnmergedTree = true).assertTextEquals("slow.example.com")
        rule.onNodeWithTag("dns-query-host-2", useUnmergedTree = true).assertTextEquals("slow.example.com")
        rule.onAllNodesWithTag("dns-query-row-3", useUnmergedTree = true).assertCountEquals(0)
        rule.onAllNodesWithText("fast.example.com").assertCountEquals(0)
        capture("dns-e1-1.0-en-light-anomaly")

        // RECENT: grouped, newest group expanded by default, raw queries <= 5.
        rule.onNodeWithTag("dns-tab-RECENT").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("dns-tab-RECENT").assertIsSelected()
        rule.onAllNodesWithTag("dns-domain-fast.example.com").assertCountEquals(1)
        rule.onAllNodesWithTag("dns-domain-fail.example.com").assertCountEquals(1)
        rule.onAllNodesWithTag("dns-domain-slow.example.com").assertCountEquals(1)
        assertTrue(
            "recent groups by latest activity",
            rule.onNodeWithTag("dns-domain-fast.example.com").getUnclippedBoundsInRoot().top <
                rule.onNodeWithTag("dns-domain-fail.example.com").getUnclippedBoundsInRoot().top &&
                rule.onNodeWithTag("dns-domain-fail.example.com").getUnclippedBoundsInRoot().top <
                rule.onNodeWithTag("dns-domain-slow.example.com").getUnclippedBoundsInRoot().top,
        )
        rule.onNodeWithTag("dns-domain-count-fast.example.com", useUnmergedTree = true).assertTextEquals(" · 3×")
        rule.onNodeWithTag("dns-domain-avg-fast.example.com", useUnmergedTree = true).assertTextEquals("avg 200ms")
        rule.onNodeWithTag("dns-domain-recent-fast.example.com", useUnmergedTree = true).assertTextEquals("latest 100ms")
        rule.onNodeWithTag("dns-domain-failed-fail.example.com", useUnmergedTree = true).assertTextEquals(" · failed")
        rule.onNodeWithTag("dns-expanded-fast.example.com").assertExists()
        rule.onNodeWithTag("dns-expanded-recent-label-fast.example.com", useUnmergedTree = true)
            .assertTextEquals("Last 5")
        rule.onNodeWithTag("dns-expanded-row-fast.example.com-0", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("dns-expanded-row-fast.example.com-2", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("dns-expanded-row-fast.example.com-3", useUnmergedTree = true).assertDoesNotExist()
        rule.onNodeWithTag("dns-expanded-slow.example.com").assertDoesNotExist()
        capture("dns-e1-1.0-en-light-recent")

        // Expanded stats: non-cache average/fastest/slowest, compact units.
        rule.onNodeWithTag("dns-cell-avg-value-fast.example.com").assertTextEquals("200ms")
        rule.onNodeWithTag("dns-cell-fastest-value-fast.example.com").assertTextEquals("100ms")
        rule.onNodeWithTag("dns-cell-slowest-value-fast.example.com").assertTextEquals("300ms")
        rule.onNodeWithContentDescription("Collapse").assertExists()
        rule.onNodeWithTag("dns-domain-slow.example.com").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("dns-expanded-fast.example.com").assertDoesNotExist()
        rule.onNodeWithTag("dns-expanded-slow.example.com").assertExists()

        // MOST: fast 3, slow 3, fail 1; tie broken by recency.
        rule.onNodeWithTag("dns-tab-MOST").performClick()
        rule.waitForIdle()
        assertTrue(
            rule.onNodeWithTag("dns-domain-fast.example.com").getUnclippedBoundsInRoot().top <
                rule.onNodeWithTag("dns-domain-slow.example.com").getUnclippedBoundsInRoot().top &&
                rule.onNodeWithTag("dns-domain-slow.example.com").getUnclippedBoundsInRoot().top <
                rule.onNodeWithTag("dns-domain-fail.example.com").getUnclippedBoundsInRoot().top,
        )
        capture("dns-e1-1.0-en-light-most")

        // SLOWEST: slow 900, fast 300, fail 80.
        rule.onNodeWithTag("dns-tab-SLOWEST").performClick()
        rule.waitForIdle()
        assertTrue(
            rule.onNodeWithTag("dns-domain-slow.example.com").getUnclippedBoundsInRoot().top <
                rule.onNodeWithTag("dns-domain-fast.example.com").getUnclippedBoundsInRoot().top &&
                rule.onNodeWithTag("dns-domain-fast.example.com").getUnclippedBoundsInRoot().top <
                rule.onNodeWithTag("dns-domain-fail.example.com").getUnclippedBoundsInRoot().top,
        )
        rule.onNodeWithTag("dns-tab-SLOWEST").assertIsSelected()
        rule.onNodeWithTag("dns-tab-MOST").assertIsNotSelected()
        capture("dns-e1-1.0-en-light-slowest")
    }

    @Test
    fun `first screen shows at least eight query rows at 1_0`() {
        val entries = (1..12).map { i ->
            Recorded(
                host = "d${i.toString().padStart(2, '0')}.example.com",
                durationMs = 50L + i,
                outcome = DnsOutcome.DOH,
                atMs = now - i * 1_000L,
            )
        }
        render(viewModel(entries))
        val card = rule.onNodeWithTag("dns-list-card").getUnclippedBoundsInRoot()
        val eighth = rule.onNodeWithTag("dns-query-row-7", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("eighth row exists", eighth.top < eighth.bottom)
        assertTrue("eighth row is inside the first screen", eighth.bottom.value <= card.bottom.value + 0.5f)
        capture("dns-e1-1.0-en-light-rows")
    }

    @Test
    fun `scales 1_3 and 2_0 do not clip and 2_0 tabs scroll with full labels`() {
        val vm = viewModel()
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
                            DnsLogScreen(viewModel = vm)
                        }
                    }
                }
            }
        }
        rule.waitForIdle()

        rule.onNodeWithTag("dns-tabs-row").assertExists()
        rule.onNodeWithTag("dns-tabs-scroll").assertDoesNotExist()
        val tabs10 = listOf("ALL", "ANOMALY", "RECENT", "MOST", "SLOWEST").map {
            rule.onNodeWithTag("dns-tab-$it").getUnclippedBoundsInRoot()
        }
        tabs10.forEach { tab ->
            assertTrue("1.0 tab inside content column", tab.left.value >= 15.5f && tab.right.value <= 344.5f)
        }
        (0..3).forEach { i -> assertTrue("1.0 tabs never overlap", tabs10[i].right.value <= tabs10[i + 1].left.value + 0.5f) }

        scale = 1.3f
        rule.waitForIdle()
        rule.onNodeWithTag("dns-tabs-row").assertExists()
        val conclusion13 = rule.onNodeWithTag("dns-conclusion").getUnclippedBoundsInRoot()
        val list13 = rule.onNodeWithTag("dns-list-card").getUnclippedBoundsInRoot()
        assertTrue("1.3 conclusion stays usable", conclusion13.h() > 0f)
        assertTrue("1.3 list stays usable", list13.h() > 100f)
        val last13 = rule.onNodeWithTag("dns-tab-SLOWEST").getUnclippedBoundsInRoot()
        assertTrue("1.3 all five tabs stay on screen", last13.right.value <= 344.5f)
        capture("dns-e1-1.3-en-light")

        scale = 2.0f
        rule.waitForIdle()
        rule.onNodeWithTag("dns-tabs-scroll").assertExists()
        val slowestLabel = rule.onNodeWithTag("dns-tab-label-SLOWEST", useUnmergedTree = true)
        val results = mutableListOf<TextLayoutResult>()
        slowestLabel.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        val layout = results.first()
        assertEquals(1, layout.lineCount)
        assertEquals("Slowest".length, layout.getLineEnd(0))
        assertTrue("2.0 label is not ellipsized", !layout.isLineEllipsized(0))
        rule.onNodeWithTag("dns-tab-ALL").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        val root = rule.onRoot().getUnclippedBoundsInRoot()
        val selected = rule.onNodeWithTag("dns-tab-ALL").getUnclippedBoundsInRoot()
        assertTrue("selected tab visible after scroll", selected.right.value <= root.right.value + 1f)
        assertTrue("selected tab inside viewport", selected.left.value >= root.left.value - 1f)
        capture("dns-e1-2.0-en-light")
        rule.onNodeWithTag("dns-tab-SLOWEST").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        val slowestTab = rule.onNodeWithTag("dns-tab-SLOWEST").getUnclippedBoundsInRoot()
        assertTrue("slowest visible after scroll", slowestTab.left.value >= 15.5f && slowestTab.right.value <= 344.5f)
        capture("dns-e1-2.0-en-light-scroll-end")
    }

    @Test
    fun `empty state hides five views and the menu`() {
        val actions = TopBarActionsState()
        render(viewModel(emptyList()), actions = actions)
        rule.runOnIdle { assertNull(actions.content) }
        rule.onNodeWithTag("dns-conclusion-text", useUnmergedTree = true).assertTextEquals("No records in the last hour.")
        rule.onNodeWithTag("dns-conclusion-avg", useUnmergedTree = true).assertTextEquals("—")
        rule.onNodeWithTag("dns-tabs").assertDoesNotExist()
        rule.onNodeWithTag("dns-list-card").assertDoesNotExist()
        rule.onNodeWithTag("dns-empty-body").assertExists()
        rule.onNodeWithTag("dns-probe-note", useUnmergedTree = true).assertTextEquals("Probe sampling — not real queries.")
        capture("dns-e1-empty-1.0-en-light")
    }

    @Test
    fun `more menu copies current view, confirms clear in place and exports json`() {
        val actions = TopBarActionsState()
        render(viewModel(), actions = actions)
        rule.onNodeWithTag("dnslog-more").assertExists()
        rule.onNodeWithTag("dnslog-more").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Copy this view").assertExists()
        rule.onNodeWithText("Clear all records").assertExists()
        rule.onNodeWithText("Export text").assertExists()
        rule.onNodeWithText("Export JSON").assertExists()

        // Copy follows the current (flat ALL) view and reports the entry count.
        rule.onNodeWithText("Copy this view").performClick()
        rule.waitForIdle()
        val clipboard = rule.activity.getSystemService(ClipboardManager::class.java)
        val copied = clipboard.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
        assertTrue("clipboard has fast query: $copied", copied.contains("fast.example.com"))
        assertTrue("clipboard uses compact duration: $copied", copied.contains("100ms"))
        rule.onNodeWithText("Copied 7 entries").assertExists()

        rule.onNodeWithTag("dnslog-more").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Clear all records").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Clear all records?").assertExists()
        rule.onNodeWithTag("dns-conclusion-text", useUnmergedTree = true).assertTextEquals("Last hour: 7 queries.")
        rule.onNodeWithText("Cancel").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Clear all records?").assertDoesNotExist()

        rule.onNodeWithTag("dnslog-more").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Export JSON").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("DNS log").assertExists()
        rule.onNodeWithText("\"host\": \"fast.example.com\"", substring = true).assertExists()
        rule.onNodeWithText("Cancel").performClick()
        rule.waitForIdle()

        rule.onNodeWithTag("dnslog-more").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Clear all records").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Clear all records?").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("dns-conclusion-text", useUnmergedTree = true).assertTextEquals("No records in the last hour.")
        rule.onNodeWithTag("dns-tabs").assertDoesNotExist()
        rule.runOnIdle { assertNull(actions.content) }
    }

    @Test
    @Config(qualifiers = "zh-rTW-w360dp-h800dp-xxhdpi")
    fun `zh-Hant strings are translated`() {
        render(viewModel())
        rule.onNodeWithTag("dns-conclusion-text", useUnmergedTree = true).assertTextEquals("最近 1 小時 7 次查詢。")
        rule.onNodeWithTag("dns-conclusion-avg", useUnmergedTree = true).assertTextEquals("平均 314ms")
        rule.onNodeWithTag("dns-probe-note", useUnmergedTree = true).assertTextEquals("探針取樣，非真實查詢。")
        rule.onNodeWithTag("dns-missing-note", useUnmergedTree = true).assertTextEquals("解析器、快取、回退、錯分流未記錄。")
        rule.onNodeWithText("全部").assertExists()
        rule.onNodeWithText("異常").assertExists()
        rule.onNodeWithText("最近").assertExists()
        rule.onNodeWithText("最常").assertExists()
        rule.onNodeWithText("最慢").assertExists()
        rule.onNodeWithTag("dns-tab-RECENT").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("dns-domain-count-fast.example.com", useUnmergedTree = true).assertTextEquals(" · 3次")
        rule.onNodeWithTag("dns-domain-avg-fast.example.com", useUnmergedTree = true).assertTextEquals("平均 200ms")
        rule.onNodeWithTag("dns-domain-recent-fast.example.com", useUnmergedTree = true).assertTextEquals("最近 100ms")
        capture("dns-e1-1.0-zh-hant-light")
    }

    @Test
    fun `dark theme renders the same layout`() {
        render(viewModel(), dark = true)
        rule.onNodeWithTag("dns-tab-ALL").assertIsSelected()
        rule.onNodeWithTag("dns-conclusion-text", useUnmergedTree = true).assertTextEquals("Last hour: 7 queries.")
        capture("dns-e1-1.0-en-dark")
    }

    @Test
    fun `rtl mirrors the five views order`() {
        render(viewModel(), rtl = true)
        val root = rule.onRoot().getUnclippedBoundsInRoot()
        val all = rule.onNodeWithTag("dns-tab-label-ALL", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val slowest = rule.onNodeWithTag("dns-tab-label-SLOWEST", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("first tab sits at the trailing edge in RTL", all.left > slowest.left)
        gap("RTL first label trailing edge at page margin", root.right.value - StarveilSpacing.pageMargin.value, all.right.value)
        capture("dns-e1-1.0-en-rtl-light")
    }
}
