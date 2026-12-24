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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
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
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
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
 * B3c (R-04c): Per-app rows — the app label may take two lines, the package
 * keeps its tail (so two same-named apps stay distinguishable) and the target
 * sinks to the right of the second row with a capped width.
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
        File(root, "docs/recordings/1.0.13-b-2026-12-24").apply { mkdirs() }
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

    @Test
    fun `2_0 same-name apps stay distinguishable and target moves to the second row`() {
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
                        }
                    }
                }
            }
        }
        listOf(1.0f, 1.3f, 2.0f).forEach { s ->
            scale = s
            rule.waitForIdle()
            if (s == 2.0f) {
                val root = rule.onRoot().getUnclippedBoundsInRoot()
                // Label can wrap to two lines, whole within 2 lines.
                val labelResults = mutableListOf<TextLayoutResult>()
                rule.onAllNodesWithText(label, useUnmergedTree = true)[0]
                    .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(labelResults) }
                val labelLayout = labelResults.first()
                assertTrue("label fits <= 2 lines", labelLayout.lineCount in 1..2)
                assertEquals("label laid out whole", label.length, labelLayout.getLineEnd(labelLayout.lineCount - 1))
                for (line in 0 until labelLayout.lineCount) {
                    assertFalse("label line $line not ellipsized", labelLayout.isLineEllipsized(line))
                }
                // The two package texts keep different tails and full TalkBack.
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
                // Target sits on the second row, right column, capped.
                val target = rule.onNodeWithText(targetDefault, useUnmergedTree = true).getUnclippedBoundsInRoot()
                val labelBounds = rule.onAllNodesWithText(label, useUnmergedTree = true)[0].getUnclippedBoundsInRoot()
                assertTrue("target below the label: target=$target label=$labelBounds", target.top.value >= labelBounds.bottom.value - 0.5f)
                assertTrue(
                    "target width capped at entryRowValueMaxWidth: ${target.right - target.left}",
                    (target.right - target.left).value <= StarveilSpacing.entryRowValueMaxWidth.value + 0.6f,
                )
                assertTrue("target on screen: $target vs $root", target.right.value <= root.right.value + 0.5f)
                val packageNode = rule.onNodeWithContentDescription(pkgA, useUnmergedTree = true)
                    .getUnclippedBoundsInRoot()
                assertTrue(
                    "target shares the second row with the package: target=$target package=$packageNode",
                    kotlin.math.abs(target.top.value - packageNode.top.value) < 3f,
                )
            }
            capture("b3c-perapp-${String.format(Locale.US, "%.1f", s)}")
        }
    }
}
