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
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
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
 * A3 (P1-3): the editor's own top bar follows the B2 rule: below 1.5 the
 * Cancel pill shares the title row; at 1.5/2.0 the title gets the full width
 * and wraps whole, and Cancel moves to a fixed row below it, outside the
 * page scroll, still clickable and with the same pill shape.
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
    fun `editor top bar keeps one row below 1_5 and moves Cancel below the title at 1_5 and 2_0`() {
        var scale by mutableFloatStateOf(1.0f)
        var doneClicks by mutableIntStateOf(0)
        val title = rule.activity.getString(R.string.editor_title_new, "VLESS")
        val cancel = rule.activity.getString(R.string.editor_cancel)
        val quick = rule.activity.getString(R.string.editor_section_quick)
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
        fun topCancelIndex(): Int {
            val nodes = rule.onAllNodesWithText(cancel, useUnmergedTree = true)
            val count = nodes.fetchSemanticsNodes().size
            var best = 0
            var bestTop = Float.MAX_VALUE
            for (i in 0 until count) {
                val top = nodes[i].getUnclippedBoundsInRoot().top.value
                if (top < bestTop) {
                    bestTop = top
                    best = i
                }
            }
            return best
        }
        listOf(1.0f, 1.3f).forEach { s ->
            scale = s
            rule.waitForIdle()
            val titleBounds = rule.onNodeWithText(title, useUnmergedTree = true).getUnclippedBoundsInRoot()
            val cancelBounds = rule.onAllNodesWithText(cancel, useUnmergedTree = true)[topCancelIndex()]
                .getUnclippedBoundsInRoot()
            assertTrue(
                "at $s Cancel shares the title row: title=$titleBounds cancel=$cancelBounds",
                cancelBounds.top < titleBounds.bottom && cancelBounds.bottom > titleBounds.top,
            )
            capture("editor-topbar-${String.format(Locale.US, "%.1f", s)}-en-ltr-light")
        }
        listOf(1.5f, 2.0f).forEach { s ->
            scale = s
            rule.waitForIdle()
            val titleNode = rule.onNodeWithText(title, useUnmergedTree = true)
            val titleBounds = titleNode.getUnclippedBoundsInRoot()
            val results = mutableListOf<TextLayoutResult>()
            titleNode.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
            val layout = results.first()
            assertEquals("title whole at $s", title.length, layout.getLineEnd(layout.lineCount - 1))
            for (line in 0 until layout.lineCount) {
                assertFalse("title line $line not ellipsized at $s", layout.isLineEllipsized(line))
            }
            val cancelNode = rule.onAllNodesWithText(cancel, useUnmergedTree = true)[topCancelIndex()]
            val cancelBounds = cancelNode.getUnclippedBoundsInRoot()
            assertTrue(
                "at $s Cancel sits below the title: title=$titleBounds cancel=$cancelBounds",
                cancelBounds.top.value >= titleBounds.bottom.value - 0.5f,
            )
            // C3: the fixed action row starts on the content column's page margin.
            val clickableCancels = rule.onAllNodes(hasText(cancel) and hasClickAction())
            val cancelPillCount = clickableCancels.fetchSemanticsNodes().size
            var topPill = 0
            var topPillTop = Float.MAX_VALUE
            for (i in 0 until cancelPillCount) {
                val top = clickableCancels[i].getUnclippedBoundsInRoot().top.value
                if (top < topPillTop) {
                    topPillTop = top
                    topPill = i
                }
            }
            val cancelPill = clickableCancels[topPill].getUnclippedBoundsInRoot()
            assertEquals(
                "at $s Cancel starts on the page margin",
                com.justnpcx.starveil.core.ui.theme.StarveilSpacing.pageMargin.value,
                cancelPill.left.value,
                1.0f,
            )
            val quickBounds = rule.onNodeWithText(quick.uppercase(), useUnmergedTree = true).getUnclippedBoundsInRoot()
            assertTrue(
                "at $s the form starts below the fixed Cancel row: quick=$quickBounds cancel=$cancelBounds",
                quickBounds.top.value >= cancelBounds.bottom.value - 0.5f,
            )
            val before = doneClicks
            cancelNode.performClick()
            rule.waitForIdle()
            assertEquals("Cancel clickable at $s", before + 1, doneClicks)
            capture("editor-topbar-${String.format(Locale.US, "%.1f", s)}-en-ltr-light")
        }
    }
}
