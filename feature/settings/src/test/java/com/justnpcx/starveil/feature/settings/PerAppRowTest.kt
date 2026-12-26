package com.justnpcx.starveil.feature.settings

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A2 (P1-2): per-app target has no width cap. It stays in the second row's
 * right column when its intrinsic width is <= 164dp and sinks to a
 * right-aligned third line (full, up to 3 lines) when wider; the package keeps
 * its tail and at least 120dp.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PerAppRowTest {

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

    private fun layoutOf(text: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(text, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.first()
    }

    private val label = "Amazon Shopping International"
    private val pkgA = "com.amazon.mShop.android.shopping"
    private val pkgB = "com.amazon.aws.android"
    private val targetDefault = "Tunnel default"
    private val targetMissing = "Deleted node"
    private val longNode = "Hong Kong HKT IPv6 Vision 443 — Very Long Node Name"

    @Test
    fun `2_0 target is whole and sinks when wider than 164dp while package keeps its tail`() {
        var scale by mutableFloatStateOf(1.0f)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = StarveilSpacing.pageMargin, vertical = StarveilSpacing.sm),
                        ) {
                            AppRow(
                                app = InstalledApp(label, pkgA),
                                target = targetDefault,
                                onEdit = {},
                            )
                            AppRow(
                                app = InstalledApp(label, pkgB),
                                target = "Direct",
                                onEdit = {},
                            )
                            AppRow(
                                app = InstalledApp("Maps", "com.example.maps"),
                                target = targetMissing,
                                onEdit = {},
                            )
                            AppRow(
                                app = InstalledApp("Notes", "com.example.notes"),
                                target = longNode,
                                onEdit = {},
                            )
                        }
                    }
                }
            }
        }
        listOf(1.0f, 1.3f, 1.5f).forEach { s ->
            scale = s
            rule.waitForIdle()
            // <= 164dp fixtures stay on the second row beside the package.
            val target = rule.onAllNodesWithText(targetDefault, useUnmergedTree = true)[0]
                .getUnclippedBoundsInRoot()
            val pkg = rule.onNodeWithContentDescription(pkgA, useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
            assertTrue(
                "target at $s stays beside the package: target=$target package=$pkg",
                kotlin.math.abs(target.top.value - pkg.top.value) < 3f,
            )
            assertTrue(
                "package keeps >= 120dp at $s: ${pkg.right - pkg.left}",
                (pkg.right - pkg.left).value >= StarveilSpacing.perAppPackageMinWidth.value - 0.6f,
            )
            capture("perapp-row-${String.format(Locale.US, "%.1f", s)}-en-ltr-light")
        }
        scale = 2.0f
        rule.waitForIdle()
        val root = rule.onRoot().getUnclippedBoundsInRoot()
        // "Tunnel default" at 2.0 is wider than 164dp: it sinks to a third line.
        val target = rule.onNodeWithText(targetDefault, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val pkgBounds = rule.onNodeWithContentDescription(pkgA, useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertTrue(
            "2.0 Tunnel default sinks below the package row: target=$target pkg=$pkgBounds",
            target.top.value >= pkgBounds.bottom.value - 0.5f,
        )
        assertTrue("target on screen: $target vs $root", target.right.value <= root.right.value + 0.5f)
        // Full target text, right aligned, no ellipsis.
        listOf(targetDefault, targetMissing, longNode).forEach { text ->
            val layout = layoutOf(text)
            assertTrue("$text fits <= 3 lines: ${layout.lineCount}", layout.lineCount in 1..3)
            assertEquals("$text laid out whole", text.length, layout.getLineEnd(layout.lineCount - 1))
            for (line in 0 until layout.lineCount) {
                assertFalse("$text line $line not ellipsized", layout.isLineEllipsized(line))
            }
            assertTrue(
                "$text right aligned: lineRight=${layout.getLineRight(layout.lineCount - 1)} width=${layout.size.width}",
                layout.getLineRight(layout.lineCount - 1) >= layout.size.width - 1f,
            )
        }
        // Same-name apps still read differently through their package tails.
        val shown = listOf(pkgA, pkgB).map { pkg ->
            val node = rule.onNodeWithContentDescription(pkg, useUnmergedTree = true)
            val texts = node.fetchSemanticsNode().config[SemanticsProperties.Text]
            val shownText = texts.first().text
            assertTrue(
                "package $pkg keeps its tail: $shownText",
                if (pkg == pkgA) shownText.endsWith("ing") else shownText.endsWith("oid"),
            )
            shownText
        }
        assertNotEquals("same-name apps must read differently", shown[0], shown[1])
        capture("perapp-row-2.0-en-ltr-light")
    }

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
    fun `zh Hans longest target is whole at 2_0`() {
        val scale = 2.0f
        val zhDefault = rule.activity.getString(R.string.per_app_target_default)
        val zhMissing = rule.activity.getString(R.string.per_app_target_missing)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = StarveilSpacing.pageMargin, vertical = StarveilSpacing.sm),
                        ) {
                            AppRow(InstalledApp(label, pkgA), zhDefault, onEdit = {})
                            AppRow(InstalledApp("地图", "com.example.maps"), zhMissing, onEdit = {})
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        listOf(zhDefault, zhMissing).forEach { text ->
            val layout = layoutOf(text)
            assertEquals("$text laid out whole", text.length, layout.getLineEnd(layout.lineCount - 1))
            for (line in 0 until layout.lineCount) {
                assertFalse("$text line $line not ellipsized", layout.isLineEllipsized(line))
            }
        }
        capture("perapp-row-2.0-zh-Hans-ltr-light")
    }

    @Test
    fun `164dp boundary fixtures sink just above the cap and stay inline just below`() {
        var below by mutableStateOf("")
        var above by mutableStateOf("")
        var belowWidth by mutableFloatStateOf(0f)
        var aboveWidth by mutableFloatStateOf(0f)
        rule.setContent {
            val measurer = rememberTextMeasurer()
            val density = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(density.density, 1.0f)) {
                    val cap = StarveilSpacing.perAppTargetInlineMaxWidth.value
                    val candidates = remember {
                        (1..60).map { n -> "Target " + "x".repeat(n) }
                    }
                    val measured = remember(candidates) {
                        candidates.map { text ->
                            val w = with(density) {
                                measurer.measure(text, StarveilType.rowSub, maxLines = 1, softWrap = false)
                                    .size.width.toDp().value
                            }
                            text to w
                        }
                    }
                    below = measured.last { it.second <= cap }.first
                    belowWidth = measured.last { it.second <= cap }.second
                    above = measured.first { it.second > cap }.first
                    aboveWidth = measured.first { it.second > cap }.second
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg)
                            .padding(horizontal = StarveilSpacing.pageMargin, vertical = StarveilSpacing.sm),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            AppRow(InstalledApp("Below", pkgA), below, onEdit = {})
                            AppRow(InstalledApp("Above", pkgB), above, onEdit = {})
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        assertTrue("below fixture <= 164dp: $belowWidth", belowWidth <= 164f)
        assertTrue("above fixture > 164dp: $aboveWidth", aboveWidth > 164f)
        val belowTarget = rule.onNodeWithText(below, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val belowPkg = rule.onNodeWithContentDescription(pkgA, useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(
            "<=164dp target stays on the package row: target=$belowTarget pkg=$belowPkg",
            kotlin.math.abs(belowTarget.top.value - belowPkg.top.value) < 3f,
        )
        val aboveTarget = rule.onNodeWithText(above, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val abovePkg = rule.onNodeWithContentDescription(pkgB, useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(
            ">164dp target sinks below the package row: target=$aboveTarget pkg=$abovePkg",
            aboveTarget.top.value >= abovePkg.bottom.value - 0.5f,
        )
    }

    @Test
    @Config(qualifiers = "zh-rTW-w360dp-h800dp-xxhdpi")
    fun `zh Hant longest target is whole at 2_0`() {
        val zhDefault = rule.activity.getString(R.string.per_app_target_default)
        val zhMissing = rule.activity.getString(R.string.per_app_target_missing)
        val longZh = "香港 HKT IPv6 願景 443 — 非常長的節點名稱"
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, 2.0f)) {
                    Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = StarveilSpacing.pageMargin, vertical = StarveilSpacing.sm),
                        ) {
                            AppRow(InstalledApp(label, pkgA), zhDefault, onEdit = {})
                            AppRow(InstalledApp("地圖", "com.example.maps"), zhMissing, onEdit = {})
                            AppRow(InstalledApp("備註", "com.example.notes"), longZh, onEdit = {})
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        listOf(zhDefault, zhMissing, longZh).forEach { text ->
            val layout = layoutOf(text)
            assertTrue("$text <= 3 lines: ${layout.lineCount}", layout.lineCount in 1..3)
            assertEquals("$text laid out whole", text.length, layout.getLineEnd(layout.lineCount - 1))
            for (line in 0 until layout.lineCount) {
                assertFalse("$text line $line not ellipsized", layout.isLineEllipsized(line))
            }
        }
        capture("perapp-row-2.0-zh-Hant-ltr-light")
    }

    @Test
    @Config(qualifiers = "en-rUS-w320dp-h800dp-xxhdpi")
    fun `narrow screen sinks a target that no longer fits the actual column`() {
        var narrowTarget by mutableStateOf("")
        var narrowWidth by mutableFloatStateOf(0f)
        rule.setContent {
            val measurer = rememberTextMeasurer()
            val density = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                val contentWidth = 320f - 2f * StarveilSpacing.pageMargin.value
                val available = contentWidth - 2f * StarveilSpacing.cardInset.value
                val limit = minOf(164f, available - StarveilSpacing.sm.value - StarveilSpacing.perAppPackageMinWidth.value)
                val candidates = remember { (1..60).map { n -> "Target " + "x".repeat(n) } }
                val measured = remember(candidates) {
                    candidates.map { text ->
                        val w = with(density) {
                            measurer.measure(text, StarveilType.rowSub, maxLines = 1, softWrap = false)
                                .size.width.toDp().value
                        }
                        text to w
                    }
                }
                // Pick a target that fits the 360dp 164dp cap but not the
                // 320dp actual column limit (128dp): it must sink only here.
                val fitsAt360 = measured.last { it.second <= 164f }
                narrowTarget = fitsAt360.first
                narrowWidth = fitsAt360.second
                assertTrue("narrow limit < 164: $limit", limit < 164f)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(StarveilColors.bg)
                        .padding(horizontal = StarveilSpacing.pageMargin, vertical = StarveilSpacing.sm),
                ) {
                    AppRow(InstalledApp("Narrow", pkgA), narrowTarget, onEdit = {})
                }
            }
        }
        rule.waitForIdle()
        assertTrue(
            "target would be inline at 360dp but exceeds the narrow actual limit 128dp: $narrowWidth",
            narrowWidth in 128.01f..164f,
        )
        val target = rule.onNodeWithText(narrowTarget, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val pkg = rule.onNodeWithContentDescription(pkgA, useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(
            "at 320dp the target sinks below the package row: target=$target pkg=$pkg",
            target.top.value >= pkg.bottom.value - 0.5f,
        )
        assertTrue(
            "package keeps >= 120dp on the narrow screen: ${(pkg.right - pkg.left).value}",
            (pkg.right - pkg.left).value >= StarveilSpacing.perAppPackageMinWidth.value - 0.6f,
        )
    }

    @Test
    fun `sunken target ellipsizes at the 3 line cap`() {
        val huge = (1..40).joinToString(" ") { "node$it.example" }
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, 2.0f)) {
                    Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = StarveilSpacing.pageMargin, vertical = StarveilSpacing.sm),
                        ) {
                            AppRow(InstalledApp("Huge", pkgA), huge, onEdit = {})
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        val layout = layoutOf(huge)
        assertEquals("sunken target caps at 3 lines", 3, layout.lineCount)
        assertTrue(
            "sunken target shows a visible ellipsis when it overflows",
            layout.isLineEllipsized(layout.lineCount - 1),
        )
    }
}
