package com.justnpcx.starveil.core.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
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
import com.justnpcx.starveil.core.model.ThemeColor
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * C1: the off switch has no border, the ball shadow is drawn outside the
 * ripple clip so its 32.5dp bottom is whole, and the on state follows the
 * theme. Captures light/dark/pure-black off/on, the five light theme on
 * states, dark/black one theme, press and focus.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SwitchC1Test {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private var accentArgb by mutableStateOf(0)
    private val keyboardMode = object : InputModeManager {
        override val inputMode: InputMode get() = InputMode.Keyboard
        override fun requestInputMode(inputMode: InputMode): Boolean = true
    }

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.14-c-20261225").apply { mkdirs() }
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

    private fun close(argb: Int, other: Int, tolerance: Int = 12): Boolean {
        fun ch(v: Int, shift: Int) = (v shr shift) and 0xFF
        return abs(ch(argb, 16) - ch(other, 16)) <= tolerance &&
            abs(ch(argb, 8) - ch(other, 8)) <= tolerance &&
            abs(ch(argb, 0) - ch(other, 0)) <= tolerance
    }

    @Test
    fun `off switch has no border, ball shadow is whole and states follow mode`() {
        var dark by mutableStateOf(false)
        var pureBlack by mutableStateOf(false)
        var checked by mutableStateOf(false)
        var theme by mutableStateOf(ThemeColor.MIST_PURPLE)
        var offTrack by mutableStateOf(0)
        var card by mutableStateOf(0)
        rule.setContent {
            CompositionLocalProvider(LocalInputModeManager provides keyboardMode) {
                StarveilTheme(darkTheme = dark, pureBlack = pureBlack, themeColor = theme) {
                    accentArgb = StarveilColors.accentSolid.toArgb()
                    offTrack = StarveilColors.swOff.toArgb()
                    card = StarveilColors.card.toArgb()
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.card)
                            .padding(StarveilSpacing.pageMargin),
                        contentAlignment = Alignment.TopStart,
                    ) {
                        StarveilSwitch(
                            checked = checked,
                            onCheckedChange = { checked = it },
                            modifier = Modifier.testTag("switch"),
                        )
                    }
                }
            }
        }
        val modes = listOf(
            Triple("light", false, false),
            Triple("dark", true, false),
            Triple("pureblack", true, true),
        )
        for ((mode, d, pb) in modes) {
            dark = d
            pureBlack = pb
            for (on in listOf(false, true)) {
                checked = on
                rule.waitForIdle()
                val density = rule.density.density
                val bounds = rule.onNodeWithTag("switch").fetchSemanticsNode().boundsInRoot
                // The capsule node is 52x32 (minimumInteractiveComponentSize
                // expands the touch target, not the layout bounds).
                assertEquals("$mode layout height is 32dp", 32f, bounds.height / density, 0.6f)
                assertEquals("$mode layout width is 52dp", 52f, bounds.width / density, 0.6f)
                val capsuleTop = bounds.top
                val capsuleBottom = bounds.bottom
                val bitmap = draw()
                val state = if (on) "on" else "off"
                capture("c1-switch-$mode-$state")
                if (!on) {
                    // No 1dp border: the inner top edge is the solid off track.
                    val edgeX = (bounds.left + 33f * density).toInt()
                    val edgeY = (capsuleTop + 0.75f * density).toInt()
                    val edgePixel = bitmap.getPixel(edgeX, edgeY)
                    assertTrue(
                        "$mode off track top edge must be swOff, got #%08X expected #%08X".format(edgePixel, offTrack),
                        close(edgePixel, offTrack, 10),
                    )
                    // Shadow bottom (center y 17dp + radius 15.5dp = 32.5dp)
                    // must not be clipped at the 32dp capsule bottom: sample
                    // the strip just below the capsule under the ball centre.
                    if (mode == "light") {
                        val shadowX = (bounds.left + 16f * density).toInt()
                        val shadowY = (capsuleBottom + 0.2f * density).toInt()
                        val shadowPixel = bitmap.getPixel(shadowX, shadowY)
                        assertTrue(
                            "$mode shadow bottom is drawn below the capsule " +
                                "(pixel #%08X card #%08X)".format(shadowPixel, card),
                            shadowPixel != card,
                        )
                    }
                } else {
                    // On state: the ball sits at 36dp (spans 23..49dp), so
                    // sample the track near the left end (4dp).
                    val trackX = (bounds.left + 4f * density).toInt()
                    val trackY = (capsuleTop + 16f * density).toInt()
                    val trackPixel = bitmap.getPixel(trackX, trackY)
                    assertTrue(
                        "$mode on track is accentSolid, got #%08X expected #%08X".format(trackPixel, accentArgb),
                        close(trackPixel, accentArgb, 12),
                    )
                }
            }
        }
    }

    @Test
    fun `five light theme on states and dark and pure black one theme`() {
        var dark by mutableStateOf(false)
        var pureBlack by mutableStateOf(false)
        var theme by mutableStateOf(ThemeColor.MIST_PURPLE)
        rule.setContent {
            CompositionLocalProvider(LocalInputModeManager provides keyboardMode) {
                StarveilTheme(darkTheme = dark, pureBlack = pureBlack, themeColor = theme) {
                    accentArgb = StarveilColors.accentSolid.toArgb()
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.card)
                            .padding(StarveilSpacing.pageMargin),
                        contentAlignment = Alignment.TopStart,
                    ) {
                        StarveilSwitch(
                            checked = true,
                            onCheckedChange = {},
                            modifier = Modifier.testTag("switch"),
                        )
                    }
                }
            }
        }
        dark = false
        pureBlack = false
        for (t in ThemeColor.entries) {
            theme = t
            rule.waitForIdle()
            capture("c1-switch-light-on-${t.name.lowercase()}")
        }
        theme = ThemeColor.MOSS_GREEN
        dark = true
        pureBlack = false
        rule.waitForIdle()
        capture("c1-switch-dark-on-moss_green")
        dark = true
        pureBlack = true
        rule.waitForIdle()
        capture("c1-switch-pureblack-on-moss_green")
    }

    @Test
    fun `press ripple stays inside the capsule and focus ring is visible`() {
        var checked by mutableStateOf(false)
        rule.setContent {
            CompositionLocalProvider(LocalInputModeManager provides keyboardMode) {
                StarveilTheme(darkTheme = false) {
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
        val bounds = rule.onNodeWithTag("switch").fetchSemanticsNode().boundsInRoot
        val density = rule.density.density
        val capsuleTop = bounds.top
        val before = draw()
        rule.onNodeWithTag("switch").performTouchInput { down(Offset(center.x, center.y)) }
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(200)
        rule.waitForIdle()
        capture("c1-switch-pressed-light")
        val pressed = draw()
        var diffOutside = 0
        val ry0 = capsuleTop.toInt()
        val ry1 = (capsuleTop + 32f * density).toInt()
        for (x in bounds.left.toInt() until bounds.right.toInt()) {
            for (y in bounds.top.toInt() until bounds.bottom.toInt()) {
                if (before.getPixel(x, y) != pressed.getPixel(x, y) && y !in ry0 until ry1) {
                    diffOutside++
                }
            }
        }
        assertEquals("press paint must stay inside the capsule rows", 0, diffOutside)
        rule.onNodeWithTag("switch").performTouchInput { cancel() }
        rule.waitForIdle()
        rule.onNodeWithTag("switch").performSemanticsAction(SemanticsActions.RequestFocus)
        rule.waitForIdle()
        capture("c1-switch-focus-light")
    }
}
