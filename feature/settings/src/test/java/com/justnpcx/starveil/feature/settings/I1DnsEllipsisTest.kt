package com.justnpcx.starveil.feature.settings

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.data.geo.DnsMetrics
import com.justnpcx.starveil.core.data.geo.DnsOutcome
import com.justnpcx.starveil.core.ui.theme.StarveilColors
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
 * z71 I1: DNS domains keep both ends with a middle ellipsis on one line while
 * the count, average and chevron (group row) and the duration (query row) stay
 * pinned and the row heights do not grow.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class I1DnsEllipsisTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val now = 1_700_000_000_000L
    private val longHost = "very-long-edge-gateway.internal.example.com"
    private val shortHost = "a.co"

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir") ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.22-i-20261229").apply { mkdirs() }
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

    private fun textLayout(tag: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithTag(tag, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.first()
    }

    private fun render(scale: Float = 1f) {
        val metrics = DnsMetrics().apply {
            record(120, DnsOutcome.DOH, host = longHost, resolver = "223.5.5.5", atMs = now - 1_000)
            record(180, DnsOutcome.DOH, host = longHost, resolver = "223.5.5.5", atMs = now - 2_000)
            record(90, DnsOutcome.DOH, host = shortHost, resolver = "223.5.5.5", atMs = now - 3_000)
        }
        val vm = DnsLogViewModel(metrics, { now }, false)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Box(Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        DnsLogScreen(viewModel = vm)
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    @Test
    fun `dns query feed and grouped domain rows middle ellipsize with trailing values pinned`() {
        render()
        val queryHost = textLayout("dns-query-host-0")
        assertEquals("query host one line", 1, queryHost.lineCount)
        val queryShown = queryHost.layoutInput.text.text
        assertTrue("query host middle ellipsis: $queryShown", queryShown.contains("…"))
        assertTrue("query host keeps its head", queryShown.startsWith("very-"))
        assertTrue("query host keeps its tail", queryShown.endsWith(longHost.takeLast(3)))
        val duration = rule.onNodeWithTag("dns-query-duration-0", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val row = rule.onNodeWithTag("dns-query-row-0").getUnclippedBoundsInRoot()
        assertTrue("duration stays inside the row", duration.right.value <= row.right.value + 0.6f)

        rule.onNodeWithTag("dns-tab-RECENT").performClick()
        rule.waitForIdle()
        val groupHost = textLayout("dns-domain-name-text-$longHost")
        assertEquals("group host one line", 1, groupHost.lineCount)
        val groupShown = groupHost.layoutInput.text.text
        assertTrue("group host middle ellipsis: $groupShown", groupShown.contains("…"))
        assertTrue("group host keeps its tail", groupShown.contains(longHost.takeLast(3)))
        val groupRow = rule.onNodeWithTag("dns-domain-$longHost").getUnclippedBoundsInRoot()
        val count = rule.onNodeWithTag("dns-domain-count-$longHost", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val avg = rule.onNodeWithTag("dns-domain-avg-$longHost", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val chevron = rule.onNodeWithTag("dns-domain-chevron-$longHost", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        listOf(count, avg, chevron).forEach { bounds ->
            assertTrue("trailing element stays inside the row", bounds.right.value <= groupRow.right.value + 0.6f)
        }
        assertTrue("chevron stays to the right of the average", chevron.left.value >= avg.right.value - 0.6f)
        capture("i1-dns-1.0-zh-Hans-ltr-light-inkblue")
    }
}
