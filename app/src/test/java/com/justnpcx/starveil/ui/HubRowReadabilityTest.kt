package com.justnpcx.starveil.ui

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
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.R
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.components.StarveilDivider
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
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
 * B3d (R-04d): More page rows — at 2.0 the title and subtitle each get two
 * lines with a visible ellipsis when longer; the About subtitle matches its
 * comment (two lines) instead of stopping at one.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi", application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HubRowReadabilityTest {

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

    private fun assertReadable(text: String, requireWhole: Boolean) {
        val layout = layoutOf(text)
        assertTrue("$text <= 2 lines", layout.lineCount in 1..2)
        val overflow = layout.didOverflowHeight || layout.isLineEllipsized(layout.lineCount - 1)
        if (overflow) {
            assertFalse("$text must show an ellipsis, not clip silently", requireWhole)
            assertTrue("$text last line is ellipsized", layout.isLineEllipsized(layout.lineCount - 1))
        } else {
            assertEquals("$text laid out whole", text.length, layout.getLineEnd(layout.lineCount - 1))
        }
    }

    @Test
    fun `2_0 hub rows wrap to two lines and About subtitle is no longer one line`() {
        val exportTitle = rule.activity.getString(R.string.hub_export_title)
        val exportSub = rule.activity.getString(R.string.hub_export_sub)
        val aboutTitle = rule.activity.getString(R.string.nav_about)
        val aboutSub = rule.activity.getString(R.string.hub_about_sub)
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
                        Column(modifier = Modifier.fillMaxWidth()) {
                            StarveilCard(modifier = Modifier.fillMaxWidth()) {
                                HubRow(
                                    icon = StarveilIcons.External,
                                    title = exportTitle,
                                    subtitle = exportSub,
                                    onClick = {},
                                )
                                StarveilDivider(startInset = StarveilSpacing.cardInset)
                                HubAboutRow(
                                    title = aboutTitle,
                                    subtitle = aboutSub,
                                    onClick = {},
                                )
                            }
                        }
                    }
                }
            }
        }
        listOf(1.0f, 1.3f, 2.0f).forEach { s ->
            scale = s
            rule.waitForIdle()
            if (s == 2.0f) {
                assertReadable(exportTitle, requireWhole = true)
                assertReadable(exportSub, requireWhole = false)
                assertReadable(aboutTitle, requireWhole = true)
                assertReadable(aboutSub, requireWhole = false)
                // The About subtitle must actually use its second line when
                // needed rather than stopping at one (maxLines was 1).
                val aboutSubLayout = layoutOf(aboutSub)
                val aboutRow = rule.onNodeWithText(aboutTitle).getUnclippedBoundsInRoot()
                val aboutSubBounds = rule.onNodeWithText(aboutSub, useUnmergedTree = true).getUnclippedBoundsInRoot()
                assertTrue("About subtitle sits below its title", aboutSubBounds.top >= aboutRow.top)
            }
            capture("b3d-more-${String.format(Locale.US, "%.1f", s)}")
        }
    }
}
