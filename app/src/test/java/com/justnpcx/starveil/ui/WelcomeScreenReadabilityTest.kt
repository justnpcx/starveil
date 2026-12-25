package com.justnpcx.starveil.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.R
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
 * A4 (P1-6): the welcome copy is no longer capped — title and body wrap whole
 * at 1.0/1.3/2.0 in all three locales, the content scrolls, and the CTA stays
 * pinned at the bottom.
 */
@RunWith(AndroidJUnit4::class)
@Config(
    sdk = [34],
    qualifiers = "en-rUS-w360dp-h800dp-xxhdpi",
    application = android.app.Application::class,
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WelcomeScreenReadabilityTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.14-a-20261225").apply { mkdirs() }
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

    private fun assertWelcome(localeTag: String) {
        val title = rule.activity.getString(R.string.welcome_title)
        val body = rule.activity.getString(R.string.welcome_body)
        val cta = rule.activity.getString(R.string.welcome_start)
        var scale by mutableFloatStateOf(1.0f)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    WelcomeScreen(onStart = {})
                }
            }
        }
        listOf(1.0f, 1.3f, 2.0f).forEach { s ->
            scale = s
            rule.waitForIdle()
            listOf(title, body).forEach { text ->
                val layout = layoutOf(text)
                assertFalse("$text must not overflow at $s", layout.didOverflowHeight)
                assertEquals("$text whole at $s", text.length, layout.getLineEnd(layout.lineCount - 1))
                for (line in 0 until layout.lineCount) {
                    assertFalse("$text line $line not ellipsized at $s", layout.isLineEllipsized(line))
                }
                if (s == 1.0f) {
                    assertEquals("$text keeps its single line at 1.0", 1, layout.lineCount)
                }
            }
            val root = rule.onRoot().getUnclippedBoundsInRoot()
            val ctaBounds = rule.onNodeWithText(cta, useUnmergedTree = true).getUnclippedBoundsInRoot()
            assertTrue(
                "CTA stays on screen at $s: $ctaBounds vs $root",
                ctaBounds.top.value >= root.top.value && ctaBounds.bottom.value <= root.bottom.value + 0.5f,
            )
            capture("welcome-${String.format(Locale.US, "%.1f", s)}-$localeTag-ltr-light")
        }
    }

    @Test
    fun `en welcome wraps whole at every scale`() {
        assertWelcome("en")
    }

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
    fun `zh Hans welcome wraps whole at every scale`() {
        assertWelcome("zh-Hans")
    }

    @Test
    @Config(qualifiers = "zh-rTW-w360dp-h800dp-xxhdpi")
    fun `zh Hant welcome wraps whole at every scale`() {
        assertWelcome("zh-Hant")
    }
}
