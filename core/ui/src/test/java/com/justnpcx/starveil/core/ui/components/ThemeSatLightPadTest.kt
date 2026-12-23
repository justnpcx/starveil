package com.justnpcx.starveil.core.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.model.hslToRgb
import com.justnpcx.starveil.core.ui.theme.StarveilTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * P1-2: a horizontal drag on the saturation/lightness pad computes both axes
 * from the same pointer position in one callback. The final saturation and
 * lightness (and the resulting hex) must equal the last pointer position; the
 * old split callbacks overwrote each other with stale captured values.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ThemeSatLightPadTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `a horizontal drag ends at the last pointer position`() {
        val hue = 0.6
        var saturation by mutableStateOf(0.0)
        var lightness by mutableStateOf(1.0)
        var hex by mutableStateOf("")
        rule.setContent {
            StarveilTheme {
                ThemeSatLightPad(
                    hue = hue,
                    saturation = saturation,
                    lightness = lightness,
                    onSatLightChange = { s, l ->
                        saturation = s
                        lightness = l
                        hex = hslToRgb(hue, s, l).toHex()
                    },
                    saturationDescription = "Saturation",
                    lightnessDescription = "Lightness",
                    modifier = Modifier
                        .width(300.dp)
                        .testTag("pad"),
                )
            }
        }
        rule.waitForIdle()
        val before = hex

        rule.onNodeWithTag("pad").performTouchInput {
            down(Offset(width * 0.10f, height * 0.50f))
            moveTo(Offset(width * 0.50f, height * 0.50f), delayMillis = 16)
            moveTo(Offset(width * 0.80f, height * 0.25f), delayMillis = 16)
            up()
        }
        rule.waitForIdle()

        assertEquals(0.80 * 0.5, saturation, 0.005)
        assertEquals(0.75, lightness, 0.005)
        assertEquals(hslToRgb(hue, saturation, lightness).toHex(), hex)
        assertNotEquals("a horizontal drag must change the colour", before, hex)
    }

    @Test
    fun `a drag ending at the same x keeps saturation and moves lightness`() {
        val hue = 0.2
        var saturation by mutableStateOf(0.25)
        var lightness by mutableStateOf(0.5)
        var hex by mutableStateOf("")
        rule.setContent {
            StarveilTheme {
                ThemeSatLightPad(
                    hue = hue,
                    saturation = saturation,
                    lightness = lightness,
                    onSatLightChange = { s, l ->
                        saturation = s
                        lightness = l
                        hex = hslToRgb(hue, s, l).toHex()
                    },
                    saturationDescription = "Saturation",
                    lightnessDescription = "Lightness",
                    modifier = Modifier
                        .width(300.dp)
                        .testTag("pad"),
                )
            }
        }
        rule.waitForIdle()

        rule.onNodeWithTag("pad").performTouchInput {
            down(Offset(width * 0.50f, height * 0.20f))
            moveTo(Offset(width * 0.50f, height * 0.40f), delayMillis = 16)
            moveTo(Offset(width * 0.50f, height * 0.75f), delayMillis = 16)
            up()
        }
        rule.waitForIdle()

        assertEquals(0.25, saturation, 0.005)
        assertEquals(0.25, lightness, 0.005)
        assertEquals(hslToRgb(hue, saturation, lightness).toHex(), hex)
    }
}
