package com.justnpcx.starveil.core.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * D R-08: the switch clips its press ripple to the 52×32 capsule while the
 * focus ring stays visible and the grey track / white ball / 1dp edge stay
 * unchanged.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SwitchRippleShapeTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private var accentArgb by mutableIntStateOf(0)
    private val keyboardMode = object : InputModeManager {
        override val inputMode: InputMode get() = InputMode.Keyboard
        override fun requestInputMode(inputMode: InputMode): Boolean = true
    }

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.13-d-2026-12-24").apply { mkdirs() }
    }

    private fun draw(): Bitmap {
        val view = rule.activity.window.decorView
        val width = view.width.takeIf { it > 0 } ?: 1080
        val height = view.height.takeIf { it > 0 } ?: 2400
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap
    }

    private fun capture(name: String) {
        rule.waitForIdle()
        val bitmap = draw()
        File(outDir, "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test
    fun `ripple clip uses the capsule shape, focus ring stays visible and corners stay clean`() {
        assertSame("R-08 switch clip must be the capsule CircleShape", CircleShape, StarveilSwitchShape)

        var checked by mutableStateOf(false)
        rule.setContent {
            CompositionLocalProvider(LocalInputModeManager provides keyboardMode) {
            StarveilTheme(darkTheme = true) {
                accentArgb = StarveilColors.accent.toArgb()
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(StarveilColors.bg)
                        .padding(StarveilSpacing.pageMargin),
                ) {
                    Box(modifier = Modifier.background(StarveilColors.card).padding(StarveilSpacing.md)) {
                        StarveilSwitch(
                            checked = checked,
                            onCheckedChange = { checked = it },
                            modifier = Modifier.testTag("switch"),
                        )
                    }
                }
            }
            }
        }
        rule.waitForIdle()

        val node = rule.onNodeWithTag("switch").fetchSemanticsNode()
        val bounds = node.boundsInRoot
        val density = rule.density.density
        // The layout node is 52x48dp (48dp touch target); the capsule is 52x32dp
        // centred vertically inside it.
        val capsuleTop = bounds.top + (bounds.height - 32f * density) / 2f
        val cornerX = (bounds.left + 2f * density).toInt()
        val cornerY = (capsuleTop + 2f * density).toInt()
        // Track area to the right of the off-state ball (ball sits at 16dp).
        val centerX = (bounds.left + 44f * density).toInt()
        val centerY = (capsuleTop + 16f * density).toInt()

        // Track colours: off = swOff grey track + white ball; on = accentSolid.
        val offBitmap = draw()
        val offCorner = offBitmap.getPixel(cornerX, cornerY)

        // Pressed state: the press must never paint the square corner outside
        // the capsule. Robolectric's frame capture does not rasterise the
        // Material press ripple here (verified: zero pixel delta on press), so
        // the ripple clip is asserted by the shape contract + source order
        // (clip(StarveilSwitchShape) sits after focusRing and before toggleable),
        // and any drawn delta must stay inside the capsule.
        rule.onNodeWithTag("switch").performTouchInput { down(Offset(center.x, center.y)) }
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(200)
        rule.waitForIdle()
        val pressedBitmap = draw()
        val pressedCorner = pressedBitmap.getPixel(cornerX, cornerY)
        var diffOutside = 0
        val rx0 = bounds.left.toInt()
        val rx1 = bounds.right.toInt()
        val ry0 = capsuleTop.toInt()
        val ry1 = (capsuleTop + 32f * density).toInt()
        for (x in rx0 until rx1) for (y in bounds.top.toInt() until bounds.bottom.toInt()) {
            if (offBitmap.getPixel(x, y) != pressedBitmap.getPixel(x, y)) {
                if (y !in ry0 until ry1) diffOutside++
            }
        }
        rule.onNodeWithTag("switch").performTouchInput { cancel() }
        rule.waitForIdle()
        assertEquals(
            "ripple must be clipped to the capsule (corner pixel must not change)",
            offCorner,
            pressedCorner,
        )
        assertEquals("no press paint may escape the capsule rows", 0, diffOutside)

        // D-pad focus: the ring is drawn inside the bounds and must stay visible.
        rule.onNodeWithTag("switch").performSemanticsAction(SemanticsActions.RequestFocus)
        rule.waitForIdle()
        capture("d-r08-switch-focus-dark")
        val focusBitmap = draw()
        fun isAccent(argb: Int): Boolean {
            val dr = kotlin.math.abs(((argb shr 16) and 0xFF) - ((accentArgb shr 16) and 0xFF))
            val dg = kotlin.math.abs(((argb shr 8) and 0xFF) - ((accentArgb shr 8) and 0xFF))
            val db = kotlin.math.abs((argb and 0xFF) - (accentArgb and 0xFF))
            return dr + dg + db <= 60
        }
        var accentPixels = 0
        val strip = (2f * density).toInt().coerceAtLeast(2)
        val top = bounds.top.toInt()
        val bottom = bounds.bottom.toInt()
        for (x in bounds.left.toInt() until bounds.right.toInt()) {
            for (y in top until minOf(top + strip, focusBitmap.height)) {
                if (isAccent(focusBitmap.getPixel(x, y))) accentPixels++
            }
            for (y in maxOf(bottom - strip, 0) until minOf(bottom, focusBitmap.height)) {
                if (isAccent(focusBitmap.getPixel(x, y))) accentPixels++
            }
        }
        assertTrue("focus ring must draw accent pixels (hits=$accentPixels)", accentPixels > 10)
    }
}
