package com.justnpcx.starveil.core.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.core.ui.util.focusRing
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * E-A2: a D-pad focused row shows the accent ring, not just the default state
 * layer. The ring modifier has to sit before the focusable modifier in the
 * chain (FocusTargetNode only notifies ancestor focus event nodes), so this
 * test pins that ordering for clickable, toggleable and selectable rows.
 *
 * Input mode is forced to Keyboard: those three modifiers use SystemDefined
 * focusability, which only takes focus when the platform is not in touch mode.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FocusRingTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private var accentArgb by mutableIntStateOf(0)
    private val keyboardMode = object : InputModeManager {
        override val inputMode: InputMode get() = InputMode.Keyboard
        override fun requestInputMode(inputMode: InputMode): Boolean = true
    }

    private fun draw(): Bitmap {
        val view = rule.activity.window.decorView
        val width = view.width.takeIf { it > 0 } ?: 1080
        val height = view.height.takeIf { it > 0 } ?: 1920
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap
    }

    private fun isAccent(argb: Int, accent: Int): Boolean {
        val dr = abs(((argb shr 16) and 0xFF) - ((accent shr 16) and 0xFF))
        val dg = abs(((argb shr 8) and 0xFF) - ((accent shr 8) and 0xFF))
        val db = abs((argb and 0xFF) - (accent and 0xFF))
        return dr + dg + db <= 60
    }

    /** Counts accent pixels in the top and bottom edge strips of a node. */
    private fun ringPixels(bitmap: Bitmap, tag: String): Int {
        val bounds = rule.onNodeWithTag(tag, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val density = rule.density.density
        val left = (bounds.left.value * density).toInt()
        val right = (bounds.right.value * density).toInt()
        val top = (bounds.top.value * density).toInt()
        val bottom = (bounds.bottom.value * density).toInt()
        val strip = (2 * density).toInt().coerceAtLeast(2)
        var hits = 0
        for (y in top until minOf(top + strip, bitmap.height)) {
            for (x in left until minOf(right, bitmap.width)) {
                if (isAccent(bitmap.getPixel(x, y), accentArgb)) hits++
            }
        }
        for (y in maxOf(bottom - strip, 0) until minOf(bottom, bitmap.height)) {
            for (x in left until minOf(right, bitmap.width)) {
                if (isAccent(bitmap.getPixel(x, y), accentArgb)) hits++
            }
        }
        return hits
    }

    @Test
    fun `dpad focused clickable, toggleable and selectable rows draw the accent ring`() {
        val tags = listOf("clickable-row", "toggleable-row", "selectable-row")
        rule.setContent {
            // clickable/toggleable/selectable use SystemDefined focusability,
            // which only focuses outside touch mode (D-pad/keyboard devices).
            CompositionLocalProvider(LocalInputModeManager provides keyboardMode) {
                StarveilTheme {
                    accentArgb = StarveilColors.accent.toArgb()
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg),
                    ) {
                        Spacer(modifier = Modifier.height(40.dp))
                        Spacer(
                            modifier = Modifier
                                .size(200.dp, 60.dp)
                                .focusRing(StarveilSpacing.focusRingRadiusLg, StarveilColors.accent)
                                .clickable(role = Role.Button, onClick = {})
                                .testTag("clickable-row"),
                        )
                        Spacer(modifier = Modifier.height(20.dp))
                        Spacer(
                            modifier = Modifier
                                .size(200.dp, 60.dp)
                                .focusRing(StarveilSpacing.focusRingRadiusLg, StarveilColors.accent)
                                .toggleable(value = false, role = Role.Switch, onValueChange = {})
                                .testTag("toggleable-row"),
                        )
                        Spacer(modifier = Modifier.height(20.dp))
                        Spacer(
                            modifier = Modifier
                                .size(200.dp, 60.dp)
                                .focusRing(StarveilSpacing.focusRingRadiusLg, StarveilColors.accent)
                                .selectable(selected = false, role = Role.Tab, onClick = {})
                                .testTag("selectable-row"),
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
        val unfocused = draw()
        for (tag in tags) {
            assertTrue("$tag must not show a ring before focus", ringPixels(unfocused, tag) == 0)
        }
        for (tag in tags) {
            rule.onNodeWithTag(tag, useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.RequestFocus)
            rule.waitForIdle()
            val focused = draw()
            for (other in tags) {
                val hits = ringPixels(focused, other)
                if (other == tag) {
                    assertTrue(
                        "$tag must draw the accent focus ring when focused (hits=$hits)",
                        hits > 10,
                    )
                } else {
                    assertTrue(
                        "$other must not draw the ring while $tag holds focus (hits=$hits)",
                        hits == 0,
                    )
                }
            }
        }
    }
}
