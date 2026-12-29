package com.justnpcx.starveil.feature.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.model.SecurityMode
import com.justnpcx.starveil.core.model.TransportType
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * z71 E1: the profile editor is a secondary page with its own bar — 52dp,
 * bare 44×44 back chevron at x=4 (20dp container at x=16), title at x=56 in
 * 22sp SemiBold, first card 12dp below the bar; at >= 1.5 the title may wrap
 * to two lines instead of being clipped, and the back target stays 44dp.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SecondaryScaffoldEditorTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.22-e-20261229").apply { mkdirs() }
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

    private val form = EditorForm(
        type = ProfileType.VLESS,
        name = "Tokyo-01",
        server = "node.example",
        port = "443",
        security = SecurityMode.TLS,
        sni = "sni.example.com",
        fingerprint = "chrome",
        transport = TransportType.WS,
        transportPath = "/ws",
        transportHost = "cdn.example.com",
        uuid = "11111111-2222-3333-4444-555555555555",
        flow = "xtls-rprx-vision",
    )

    private fun titleLayout(): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithTag("profile-editor-title", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.first()
    }

    @Test
    fun `profile editor bar follows the 52dp title law at 1_0 1_3 1_5 and 2_0`() {
        var scale by mutableFloatStateOf(1.0f)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        ProfileEditorScreenContent(
                            type = ProfileType.VLESS,
                            profileId = 0L,
                            state = EditorUiState(form = form),
                            onDone = {},
                            onType = {},
                            onUpdate = {},
                            onPaste = { false },
                            onUndo = {},
                            onSave = {},
                        )
                    }
                }
            }
        }
        for ((value, label) in listOf(1.0f to "1.0", 1.3f to "1.3", 1.5f to "1.5", 2.0f to "2.0")) {
            scale = value
            rule.waitForIdle()
            val bar = rule.onNodeWithTag("profile-editor-topbar").getUnclippedBoundsInRoot()
            val height = (bar.bottom - bar.top).value
            if (value < 1.5f) {
                assertEquals("profile editor bar height $label", 52f, height, 0.5f)
            } else {
                assertTrue("profile editor bar height $label >= 52: $height", height >= 51.5f)
            }
            val title = rule.onNodeWithTag("profile-editor-title", useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
            assertEquals("profile editor title x $label", 56f, title.left.value, 1f)
            val layout = titleLayout()
            assertEquals("profile editor title size $label", 22f, layout.layoutInput.style.fontSize.value, 0.5f)
            assertEquals(
                "profile editor title weight $label",
                FontWeight.SemiBold,
                layout.layoutInput.style.fontWeight,
            )
            val titleText = layout.layoutInput.text.text
            assertTrue("profile editor title <= 2 lines $label", layout.lineCount in 1..2)
            assertEquals(
                "profile editor title whole $label",
                titleText.length,
                layout.getLineEnd(layout.lineCount - 1),
            )
            for (line in 0 until layout.lineCount) {
                assertFalse("profile editor title line $line not ellipsized $label", layout.isLineEllipsized(line))
            }
            val back = rule.onNodeWithTag("profile-editor-back").getUnclippedBoundsInRoot()
            assertEquals("profile editor back left $label", 4f, back.left.value, 1f)
            assertEquals("profile editor back width $label", 44f, (back.right - back.left).value, 1f)
            assertEquals("profile editor back height $label", 44f, (back.bottom - back.top).value, 1f)
            val glyph = rule.onNodeWithTag("back-chevron", useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
            assertEquals("profile editor chevron size $label", 20f, (glyph.right - glyph.left).value, 1f)
            assertEquals("profile editor chevron x $label", 16f, glyph.left.value, 1f)
            val card = rule.onNodeWithTag("editor-first-card").getUnclippedBoundsInRoot()
            assertEquals("profile editor bar→card $label", 12f, (card.top - bar.bottom).value, 1f)
            capture("e1-profile-editor-$label-en-ltr-light")
        }
    }

    @Test
    fun `profile editor missing state starts 12dp below the bar`() {
        var scale by mutableFloatStateOf(1.0f)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        ProfileEditorScreenContent(
                            type = ProfileType.VLESS,
                            profileId = 9L,
                            state = EditorUiState(form = null, missing = true),
                            onDone = {},
                            onType = {},
                            onUpdate = {},
                            onPaste = { false },
                            onUndo = {},
                            onSave = {},
                        )
                    }
                }
            }
        }
        for ((value, label) in listOf(1.0f to "1.0", 2.0f to "2.0")) {
            scale = value
            rule.waitForIdle()
            val bar = rule.onNodeWithTag("profile-editor-topbar").getUnclippedBoundsInRoot()
            val missing = rule.onNodeWithTag("editor-missing").getUnclippedBoundsInRoot()
            assertEquals("profile-editor missing below bar $label", 12f, (missing.top - bar.bottom).value, 1f)
        }
    }
}
