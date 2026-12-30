package com.justnpcx.starveil.feature.profiles

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.subscription.LinkPreview
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * B3e (R-04e): Add panel tiles keep two lines for title and subtitle at 2.0
 * (no column-count change), the sheet content scrolls inside its height cap,
 * and the New group row follows the same rule.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AddPanelReadabilityTest {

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

    @Test
    fun `2_0 add panel tiles and new group row stay whole and scroll in the sheet cap`() {
        var scale by mutableFloatStateOf(1.0f)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg)
                            .padding(horizontal = StarveilSpacing.pageMargin, vertical = StarveilSpacing.md),
                    ) {
                        // Same 60% height cap and vertical scroll as StarveilAddSheet.
                        Box(
                            modifier = Modifier
                                .heightIn(max = androidx.compose.ui.unit.Dp(480f))
                                .verticalScroll(rememberScrollState())
                                .testTag("sheet-viewport"),
                        ) {
                            ProfilesAddPanel(
                                clipboard = null,
                                previewOf = { LinkPreview(emptyList(), null) },
                                subscriptionImport = null,
                                linkImport = null,
                                importing = false,
                                onScan = {},
                                onClipboard = {},
                                onManual = {},
                                onImportLinks = {},
                                onImportSubscription = { _, _ -> },
                                onViewSubscription = {},
                                onViewNode = {},
                                onCreateGroup = {},
                            )
                        }
                    }
                }
            }
        }
        val tileTitles = listOf("Scan", "Clipboard", "Manually", "Subscription")
        val tileSubs = listOf("Node QR code", "Link or subscription", "Fill in each field", "Pull every node")
        listOf(1.0f, 1.3f, 2.0f).forEach { s ->
            scale = s
            rule.waitForIdle()
            if (s == 2.0f) {
                (tileTitles + tileSubs).forEach { text ->
                    val layout = layoutOf(text)
                    assertTrue("$text <= 2 lines", layout.lineCount in 1..2)
                    val last = layout.lineCount - 1
                    val ellipsized = (0..last).any { layout.isLineEllipsized(it) }
                    if (ellipsized) {
                        // Pinned at maxLines = 2: a subtitle that needs a third
                        // line ends in a visible ellipsis instead of clipping.
                        assertTrue("$text ellipsis is on the last line", layout.isLineEllipsized(last))
                    } else {
                        assertEquals("$text laid out whole", text.length, layout.getLineEnd(last))
                    }
                    val bounds = rule.onNodeWithText(text, useUnmergedTree = true).getUnclippedBoundsInRoot()
                    val root = rule.onRoot().getUnclippedBoundsInRoot()
                    assertTrue("$text on screen: $bounds vs $root", bounds.right.value <= root.right.value + 0.5f)
                }
                val newGroup = rule.onNodeWithText("New group")
                val newGroupLayout = layoutOf("New group")
                assertEquals("New group one line", 1, newGroupLayout.lineCount)
                assertEquals("New group whole", "New group".length, newGroupLayout.getLineEnd(0))
                assertFalse("New group not clipped", newGroupLayout.isLineEllipsized(0))
                // J1 icon tiers shrink the panel: at 2.0 the content now reaches
                // the 480dp sheet cap exactly instead of overflowing it.
                val viewport = rule.onNodeWithTag("sheet-viewport").getUnclippedBoundsInRoot()
                val contentBottom = newGroup.getUnclippedBoundsInRoot().bottom
                assertTrue(
                    "2.0 add panel content reaches the 480dp cap (contentBottom=$contentBottom viewportBottom=${viewport.bottom})",
                    contentBottom.value >= viewport.bottom.value - 0.5f,
                )
                capture("b3e-addpanel-2.0")
                newGroup.performScrollTo()
                rule.waitForIdle()
                newGroup.assertIsDisplayed()
                capture("b3e-addpanel-new-group-2.0")
            } else {
                capture("b3e-addpanel-${String.format(Locale.US, "%.1f", s)}")
            }
        }
    }
}
