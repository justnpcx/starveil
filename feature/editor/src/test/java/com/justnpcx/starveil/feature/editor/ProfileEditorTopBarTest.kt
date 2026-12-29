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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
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
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.model.SecurityMode
import com.justnpcx.starveil.core.model.TransportType
import com.justnpcx.starveil.core.ui.theme.StarveilColors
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
 * z71 E1: the editor's own bar follows the secondary title law — 52dp, bare
 * 44×44 back chevron at x=4 (20dp container at x=16), title at x=56 in 22sp
 * SemiBold; below 1.5 one line, at 1.5/2.0 up to two whole lines, never
 * clipped, and the back target stays clickable.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ProfileEditorTopBarTest {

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

    @Test
    fun `editor top bar follows the secondary title law at all four scales`() {
        var scale by mutableFloatStateOf(1.0f)
        var doneClicks by mutableIntStateOf(0)
        val title = rule.activity.getString(R.string.editor_title_new, "VLESS")
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        ProfileEditorScreenContent(
                            type = ProfileType.VLESS,
                            profileId = 0L,
                            state = EditorUiState(form = form),
                            onDone = { doneClicks++ },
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
        for (s in listOf(1.0f, 1.3f, 1.5f, 2.0f)) {
            scale = s
            rule.waitForIdle()
            val bar = rule.onNodeWithTag("profile-editor-topbar").getUnclippedBoundsInRoot()
            if (s < 1.5f) {
                assertEquals("bar height at $s", 52f, (bar.bottom - bar.top).value, 0.5f)
            } else {
                assertTrue("bar height at $s >= 52", (bar.bottom - bar.top).value >= 51.5f)
            }
            val titleNode = rule.onNodeWithTag("profile-editor-title", useUnmergedTree = true)
            val titleBounds = titleNode.getUnclippedBoundsInRoot()
            assertEquals("title x at $s", 56f, titleBounds.left.value, 1f)
            val results = mutableListOf<TextLayoutResult>()
            titleNode.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
            val layout = results.first()
            assertEquals("title text at $s", title, layout.layoutInput.text.text)
            if (s < 1.5f) {
                assertEquals("title stays one line at $s", 1, layout.lineCount)
            } else {
                assertTrue("title <= 2 lines at $s", layout.lineCount in 1..2)
            }
            assertEquals(
                "title whole at $s",
                title.length,
                layout.getLineEnd(layout.lineCount - 1),
            )
            for (line in 0 until layout.lineCount) {
                assertFalse("title line $line not ellipsized at $s", layout.isLineEllipsized(line))
            }
            val back = rule.onNodeWithTag("profile-editor-back").getUnclippedBoundsInRoot()
            assertEquals("back left at $s", 4f, back.left.value, 1f)
            assertEquals("back width at $s", 44f, (back.right - back.left).value, 1f)
            assertEquals("back height at $s", 44f, (back.bottom - back.top).value, 1f)
            val glyph = rule.onNodeWithTag("back-chevron", useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
            assertEquals("chevron x at $s", 16f, glyph.left.value, 1f)
            val before = doneClicks
            rule.onNodeWithTag("profile-editor-back").performClick()
            rule.waitForIdle()
            assertEquals("back clickable at $s", before + 1, doneClicks)
            capture("e1-profile-editor-topbar-${String.format(Locale.US, "%.1f", s)}-en-ltr-light")
        }
    }
}
