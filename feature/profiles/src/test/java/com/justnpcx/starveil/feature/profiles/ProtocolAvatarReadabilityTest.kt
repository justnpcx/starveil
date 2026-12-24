package com.justnpcx.starveil.feature.profiles

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.HubTone
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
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
 * B3g (R-04g): the protocol avatar grows with the font so all seven protocol
 * names are read whole at 2.0 (no abbreviation, no clipping), while 1.0 keeps
 * the 56dp square; TalkBack gets the label once from the box.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ProtocolAvatarReadabilityTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.13-b-2026-12-24").apply { mkdirs() }
    }

    private val labels = listOf(
        "VLESS",
        "Trojan",
        "SS",
        "VMess",
        "Hysteria2",
        "TUIC",
        "WireGuard",
    )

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

    private fun setScale(scale: Float) {
        rule.runOnIdle { scaleState.value = scale }
        rule.waitForIdle()
    }

    private var scaleState = mutableFloatStateOf(1f)

    private fun setContent() {
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scaleState.value)) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg)
                            .padding(
                                horizontal = StarveilSpacing.pageMargin,
                                vertical = StarveilSpacing.md,
                            ),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(StarveilSpacing.sm)) {
                            labels.forEach { label ->
                                ProtocolAvatar(
                                    label = label,
                                    tone = HubTone(bg = StarveilColors.sunken, ink = StarveilColors.ink2),
                                    modifier = Modifier.testTag("protocol-avatar-$label"),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun `2_0 seven protocols are whole and the box grows`() {
        setContent()
        setScale(1f)
        val ssWidth10 = rule.onNodeWithTag("protocol-avatar-SS").getUnclippedBoundsInRoot()
        val wireGuard10 = rule.onNodeWithTag("protocol-avatar-WireGuard").getUnclippedBoundsInRoot()
        assertEquals(
            "1.0 keeps the 56dp square for short labels",
            StarveilSpacing.secondaryRowHeight.value,
            (ssWidth10.right - ssWidth10.left).value,
            0.6f,
        )
        capture("b3g-protocol-avatar-1.0")

        setScale(1.3f)
        capture("b3g-protocol-avatar-1.3")

        setScale(2f)
        for (label in labels) {
            val layout = layoutOf(label)
            assertEquals("$label stays on one line", 1, layout.lineCount)
            assertEquals("$label is laid out whole", label.length, layout.getLineEnd(0))
            assertFalse("$label is not ellipsized", layout.isLineEllipsized(0))
            val box = rule.onNodeWithTag("protocol-avatar-$label").getUnclippedBoundsInRoot()
            val text = rule.onNodeWithText(label, useUnmergedTree = true).getUnclippedBoundsInRoot()
            assertTrue("$label text starts inside the box", text.left.value >= box.left.value - 0.5f)
            assertTrue("$label text ends inside the box", text.right.value <= box.right.value + 0.5f)
            assertTrue("$label text sits inside the box", text.top.value >= box.top.value - 0.5f)
            assertTrue("$label text sits inside the box", text.bottom.value <= box.bottom.value + 0.5f)
            assertTrue(
                "$label box is at least the 56dp minimum",
                (box.right - box.left).value >= StarveilSpacing.secondaryRowHeight.value - 0.6f,
            )
            assertTrue(
                "$label box is at least the 56dp minimum tall",
                (box.bottom - box.top).value >= StarveilSpacing.secondaryRowHeight.value - 0.6f,
            )
        }
        val wireGuard = rule.onNodeWithTag("protocol-avatar-WireGuard").getUnclippedBoundsInRoot()
        assertTrue(
            "label box grows with the font",
            (wireGuard.right - wireGuard.left).value > (wireGuard10.right - wireGuard10.left).value + 1f,
        )
        assertTrue(
            "long label box grows past the square",
            (wireGuard.right - wireGuard.left).value > StarveilSpacing.secondaryRowHeight.value + 1f,
        )
        capture("b3g-protocol-avatar-2.0")
    }

    @Test
    fun `protocol avatar announces its label once`() {
        setContent()
        setScale(2f)
        for (label in labels) {
            val descriptions = rule.onAllNodesWithContentDescription(label).fetchSemanticsNodes()
            assertEquals("$label has one description", 1, descriptions.size)
            val texts = rule.onAllNodesWithText(label).fetchSemanticsNodes()
            assertTrue("$label is not announced a second time as text", texts.isEmpty())
        }
    }
}
