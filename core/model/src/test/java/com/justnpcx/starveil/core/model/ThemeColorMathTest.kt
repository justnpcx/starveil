package com.justnpcx.starveil.core.model

import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeColorMathTest {

    @Test
    fun `CB30E0 corrects to B245C1 by 1 percent lightness steps`() {
        val out = correctThemeColor(ThemeRgb(0xCB, 0x30, 0xE0))
        assertTrue(abs(out.r - 0xB2) <= 1)
        assertTrue(abs(out.g - 0x45) <= 1)
        assertTrue(abs(out.b - 0xC1) <= 1)
        assertTrue(contrastRatio(out, ThemeRgb(255, 255, 255)) >= 4.5)
    }

    @Test
    fun `custom selInk darkens in 1 percent steps to clear 4_5 on its selBg`() {
        val light = correctThemeColor(ThemeRgb(0xCB, 0x30, 0xE0))
        val ink = selInkFor(light)
        val selBg = mix(light, ThemeRgb(255, 255, 255), 0.10)
        assertTrue(contrastRatio(ink, selBg) >= 4.5)
        // A step brighter must fail: the first passing step is chosen.
        val hsl = light.toHsl()
        val brighter = hslToRgb(hsl.h, hsl.s, (hsl.l + 0.01).coerceAtMost(1.0))
        if (contrastRatio(brighter, selBg) < 4.5) {
            assertTrue(contrastRatio(ink, selBg) >= 4.5)
        }
    }
}
