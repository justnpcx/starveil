package com.justnpcx.starveil.feature.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * R-06 call sites in the editor: the chain row chevron and the advanced
 * header chevron mirror in RTL; the advanced header's Up glyph is vertical and
 * stays unmirrored.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h2000dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RtlIconsEditorTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.13-c-2026-12-24").apply { mkdirs() }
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
        uuid = "11111111-2222-3333-4444-555555555555",
    )

    @Test
    fun `editor chain chevron and advanced header render in RTL and LTR`() {
        var direction by mutableStateOf(LayoutDirection.Ltr)
        var page by mutableStateOf(0)
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                StarveilTheme(darkTheme = false) {
                    Box(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                        when (page) {
                            0 -> ProfileEditorScreenContent(
                                type = ProfileType.VLESS,
                                profileId = 1L,
                                state = EditorUiState(form = form),
                                onDone = {},
                                onType = {},
                                onUpdate = {},
                                onPaste = { false },
                                onUndo = {},
                                onSave = {},
                                initialAdvancedOpen = false,
                            )
                            else -> Column(modifier = Modifier.fillMaxSize().background(StarveilColors.bg)) {
                                AdvancedHeader(open = false, onToggle = {})
                                AdvancedHeader(open = true, onToggle = {})
                            }
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        capture("c2-chevron-editor-chain-ltr")
        direction = LayoutDirection.Rtl
        rule.waitForIdle()
        capture("c2-chevron-editor-chain-rtl")

        page = 1
        direction = LayoutDirection.Ltr
        rule.waitForIdle()
        capture("c2-chevron-editor-advanced-ltr")
        direction = LayoutDirection.Rtl
        rule.waitForIdle()
        capture("c2-chevron-editor-advanced-rtl")
    }
}
