package com.justnpcx.starveil.feature.settings

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import com.justnpcx.starveil.core.ui.theme.StarveilType
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * D R-07: at fontScale >= 1.5 the pure-black row stacks vertically; each option
 * gets half the row, labels wrap only at word boundaries and never ellipsize,
 * radio semantics and the 48dp touch target stay intact in enabled/disabled.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PureBlackRowLargeFontTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val keyboardMode = object : InputModeManager {
        override val inputMode: InputMode get() = InputMode.Keyboard
        override fun requestInputMode(inputMode: InputMode): Boolean = true
    }

    private val outDir: File by lazy {
        val root = System.getProperty("starveil.rootDir")
            ?: error("starveil.rootDir is not set")
        File(root, "docs/recordings/1.0.13-d-2026-12-24").apply { mkdirs() }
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

    private fun standardLabel() = rule.activity.getString(R.string.appearance_mode_standard_dark)
    private fun blackLabel() = rule.activity.getString(R.string.appearance_mode_pure_black)

    private fun renderMatrix(prefix: String, scales: List<Float>, withDark: Boolean = false) {
        var scale by mutableFloatStateOf(2f)
        var enabled by mutableStateOf(true)
        var dark by mutableStateOf(false)
        rule.setContent {
            val base = LocalDensity.current
            StarveilTheme(darkTheme = dark, pureBlack = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg)
                            .padding(StarveilSpacing.pageMargin),
                    ) {
                        Column(modifier = Modifier.background(StarveilColors.card)) {
                            PureBlackRow(
                                title = blackLabel(),
                                checked = false,
                                enabled = enabled,
                                selection = "MIST_PURPLE",
                                customHex = null,
                                onCheckedChange = {},
                            )
                        }
                    }
                }
            }
        }
        scales.forEach { value ->
            scale = value
            enabled = true
            capture("d-r07-pureblack-$prefix-$value-enabled")
            enabled = false
            capture("d-r07-pureblack-$prefix-$value-disabled")
        }
        if (withDark) {
            // D surfaces add one dark screenshot on top of the light matrix.
            scale = 2.0f
            enabled = true
            dark = true
            capture("d-r07-pureblack-$prefix-2.0-enabled-dark")
        }
    }

    @Test
    fun `en matrix 1_5 and 2_0 enabled and disabled`() {
        renderMatrix("en", listOf(1.5f, 2.0f), withDark = true)
    }

    @Test
    @Config(qualifiers = "zh-rTW-w360dp-h800dp-xxhdpi")
    fun `zh Hant matrix 1_5 and 2_0 enabled and disabled`() {
        renderMatrix("zh-Hant", listOf(1.5f, 2.0f))
    }

    @Test
    fun `large font keeps radio semantics, 48dp targets, focus order and full labels`() {
        var scale by mutableFloatStateOf(2f)
        var enabled by mutableStateOf(true)
        var measurer: TextMeasurer? = null
        rule.setContent {
            val base = LocalDensity.current
            measurer = rememberTextMeasurer()
            CompositionLocalProvider(LocalInputModeManager provides keyboardMode) {
            StarveilTheme(darkTheme = true, pureBlack = false) {
                CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(StarveilColors.bg)
                            .padding(StarveilSpacing.pageMargin),
                    ) {
                        Column(modifier = Modifier.background(StarveilColors.card)) {
                            PureBlackRow(
                                title = blackLabel(),
                                checked = false,
                                enabled = enabled,
                                selection = "MIST_PURPLE",
                                customHex = null,
                                onCheckedChange = {},
                            )
                        }
                    }
                }
            }
            }
        }
        rule.waitForIdle()

        // Radio semantics + selected state.
        val standard = rule.onNodeWithContentDescription(standardLabel())
        val black = rule.onNodeWithContentDescription(blackLabel())
        standard.assertIsSelected()
        black.assertIsNotSelected()
        standard.assertIsEnabled()
        val standardNode = standard.fetchSemanticsNode()
        val blackNode = black.fetchSemanticsNode()
        assertEquals(
            Role.RadioButton,
            standardNode.config[SemanticsProperties.Role],
        )
        assertEquals(
            Role.RadioButton,
            blackNode.config[SemanticsProperties.Role],
        )

        // Touch targets >= 48dp in both axes.
        val density = rule.density.density
        val standardBounds = standard.getUnclippedBoundsInRoot()
        val blackBounds = black.getUnclippedBoundsInRoot()
        listOf(standardBounds to standardLabel(), blackBounds to blackLabel()).forEach { (bounds, label) ->
            val widthDp = (bounds.right - bounds.left).value
            val heightDp = (bounds.bottom - bounds.top).value
            assertTrue("$label width $widthDp must be >= 48", widthDp >= 48f)
            assertTrue("$label height $heightDp must be >= 48", heightDp >= 48f)
        }
        // The two options split the row: same width, side by side in LTR order.
        val standardWidth = (standardBounds.right - standardBounds.left).value
        val blackWidth = (blackBounds.right - blackBounds.left).value
        assertTrue(
            "options should split the row evenly: $standardWidth vs $blackWidth",
            kotlin.math.abs(standardWidth - blackWidth) <= 1f,
        )
        assertTrue(
            "standard option should sit left of pure black in LTR",
            standardBounds.left < blackBounds.left,
        )

        // Focus order: standard -> black via right D-pad.
        standard.performSemanticsAction(SemanticsActions.RequestFocus)
        rule.waitForIdle()
        standard.assertIsFocused()
        standard.performKeyInput { pressKey(Key.DirectionRight) }
        rule.waitForIdle()
        black.assertIsFocused()

        // Full labels at 2.0: measured at the real option width, wrap only at
        // word boundaries, no ellipsis and no mid-word break.
        val m = measurer
        assertNotNull("measurer captured", m)
        val labelWidthPx = (standardWidth * density).toInt().coerceAtLeast(1)
        val label = standardLabel()
        val layout: TextLayoutResult = m!!.measure(
            text = AnnotatedString(label),
            style = StarveilType.rowSub,
            constraints = Constraints(maxWidth = labelWidthPx),
            layoutDirection = LayoutDirection.Ltr,
            density = Density(density, scale),
        )
        assertTrue("label should lay out at least one line", layout.lineCount >= 1)
        for (line in 0 until layout.lineCount) {
            assertFalse(
                "label line $line must not ellipsize: $label",
                layout.isLineEllipsized(line),
            )
        }
        val lines = (0 until layout.lineCount)
            .map { label.substring(layout.getLineStart(it), layout.getLineEnd(it)).trim() }
            .filter { it.isNotEmpty() }
        assertEquals(label, lines.joinToString(" "))
        var cursor = 0
        lines.forEachIndexed { index, line ->
            val at = label.indexOf(line, cursor)
            assertTrue("line '$line' should come from the label", at >= cursor)
            if (index < lines.lastIndex) {
                val next = at + line.length
                assertTrue(
                    "line '$line' must break at a word boundary, next char '${label.getOrNull(next)}'",
                    next < label.length && label[next] == ' ',
                )
            }
            cursor = at + line.length
        }

        // Disabled keeps the same radio semantics and >= 48dp targets.
        enabled = false
        rule.waitForIdle()
        rule.onNodeWithContentDescription(standardLabel()).assertIsNotEnabled()
        rule.onNodeWithContentDescription(blackLabel()).assertIsNotEnabled()
        val disabledBounds = rule.onNodeWithContentDescription(standardLabel()).getUnclippedBoundsInRoot()
        assertTrue((disabledBounds.bottom - disabledBounds.top).value >= 48f)
        assertTrue((disabledBounds.right - disabledBounds.left).value >= 48f)
    }
}
