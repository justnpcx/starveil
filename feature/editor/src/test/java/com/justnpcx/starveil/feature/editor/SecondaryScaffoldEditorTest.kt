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
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.model.SecurityMode
import com.justnpcx.starveil.core.model.TransportType
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A (z45①): the profile editor is a secondary page with its own bar: 52dp,
 * Cancel is the first element container under the title slot (12dp visual
 * edge), and the form's first card starts 12dp below the bar (below 1.5) or
 * below the fixed Cancel row (at >= 1.5), at 1.0 and 2.0.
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

    private fun gap(message: String, actual: Float) {
        assertEquals(message, 12f, actual, 1f)
    }

    @Test
    fun `profile editor bar is 52dp and Cancel and first card sit 12dp below their slots`() {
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
        for (value in listOf(1.0f, 1.3f)) {
            scale = value
            rule.waitForIdle()
            val label = if (value < 1.3f) "1.0" else "1.3"
            val bar = rule.onNodeWithTag("profile-editor-topbar").getUnclippedBoundsInRoot()
            assertEquals(
                "profile editor bar height $label",
                StarveilSpacing.secondaryTopBarHeight.value,
                (bar.bottom - bar.top).value,
                0.5f,
            )
            val card = rule.onNodeWithTag("editor-first-card").getUnclippedBoundsInRoot()
            gap("profile-editor first card below bar at $label", (card.top - bar.bottom).value)
            capture("a-profile-editor-$label-en-light")
            capture("rescan-profile-editor-$label-en-light")
        }
        for (value in listOf(1.5f, 2.0f)) {
            scale = value
            rule.waitForIdle()
            val label = if (value < 2f) "1.5" else "2.0"
            val titleRow = rule.onNodeWithTag("profile-editor-title-row").getUnclippedBoundsInRoot()
            val capsule = rule.onNodeWithTag("pill-capsule", useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
            gap(
                "profile-editor Cancel capsule below title row at $label",
                (capsule.top - titleRow.bottom).value,
            )
            val cancelRow = rule.onNodeWithTag("profile-editor-cancel").getUnclippedBoundsInRoot()
            assertEquals(
                "profile-editor Cancel row height at $label",
                StarveilSpacing.touchTarget.value,
                (cancelRow.bottom - cancelRow.top).value,
                0.5f,
            )
            val card = rule.onNodeWithTag("editor-first-card").getUnclippedBoundsInRoot()
            gap(
                "profile-editor first card below Cancel row at $label",
                (card.top - cancelRow.bottom).value,
            )
            capture("a-profile-editor-$label-en-light")
            capture("rescan-profile-editor-$label-en-light")
        }
    }

    @Test
    fun `profile editor missing state starts 12dp below the title slot`() {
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
            gap("profile-editor missing state below bar at $label", (missing.top - bar.bottom).value)
            capture("a-profile-editor-missing-$label-en-light")
            capture("rescan-profile-editor-missing-$label-en-light")
        }
    }
}
