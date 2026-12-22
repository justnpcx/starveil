package com.justnpcx.starveil.core.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.justnpcx.starveil.core.model.ThemeColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Z13 palette contract, including the six amendments.
 *
 * The values are pinned as ARGB so a token edit is a deliberate act; the
 * amendment assertions cover the fixed selBg, dark/black foreground ink, and
 * the single-theme-colour ring face/halo tokens.
 */
class Z13PaletteTest {

    private val modes = listOf(
        "light" to LightPalette,
        "dark" to DarkPalette,
        "black" to PureBlackPalette,
    )

    private fun hex(color: Color): String = "%08X".format(color.toArgb())

    @Test
    fun `light tokens are the Z13 cool grey table`() {
        val p = LightPalette
        assertEquals("FFF2F2F7", hex(p.bg))
        assertEquals("FFFFFFFF", hex(p.card))
        assertEquals("FFE9E9EE", hex(p.sunken))
        assertEquals("FF1C1C1E", hex(p.ink))
        assertEquals("FF636366", hex(p.ink2))
        assertEquals("FF8E8E93", hex(p.ink3))
        assertEquals("FFD1D1D6", hex(p.line))
    }

    @Test
    fun `dark and pure black tokens are the Z13 table`() {
        val d = DarkPalette
        assertEquals("FF121214", hex(d.bg))
        assertEquals("FF1C1C1E", hex(d.card))
        assertEquals("FF2C2C2E", hex(d.raised))
        assertEquals("FFF2F2F7", hex(d.ink))
        assertEquals("FFAEAEB2", hex(d.ink2))
        assertEquals("FF8E8E93", hex(d.ink3))
        assertEquals("1AFFFFFF", hex(d.line))

        val b = PureBlackPalette
        assertEquals("FF000000", hex(b.bg))
        assertEquals("FF0B0B0D", hex(b.card))
        assertEquals("FF1C1C1E", hex(b.raised))
        assertEquals("1FFFFFFF", hex(b.line))
    }

    @Test
    fun `the five theme accents are the Z13 light and dark pairs`() {
        assertEquals("FF4A5A8A", hex(ThemeColor.INK_BLUE.accentColor(false)))
        assertEquals("FF8FA3D9", hex(ThemeColor.INK_BLUE.accentColor(true)))
        assertEquals("FF6B5B95", hex(ThemeColor.MIST_PURPLE.accentColor(false)))
        assertEquals("FFB3A6D9", hex(ThemeColor.MIST_PURPLE.accentColor(true)))
        assertEquals("FF5A7263", hex(ThemeColor.MOSS_GREEN.accentColor(false)))
        assertEquals("FF9DB8A6", hex(ThemeColor.MOSS_GREEN.accentColor(true)))
        assertEquals("FF9A5B4F", hex(ThemeColor.CLAY.accentColor(false)))
        assertEquals("FFD9A08F", hex(ThemeColor.CLAY.accentColor(true)))
        assertEquals("FF3A3A3C", hex(ThemeColor.GRAPHITE.accentColor(false)))
        assertEquals("FFAEAEB2", hex(ThemeColor.GRAPHITE.accentColor(true)))
        assertEquals(ThemeColor.MIST_PURPLE, ThemeColor.DEFAULT)
        assertEquals(ThemeColor.MIST_PURPLE, ThemeColor.fromStorage(null))
        assertEquals(ThemeColor.MIST_PURPLE, ThemeColor.fromStorage("bogus"))
        assertEquals(ThemeColor.CLAY, ThemeColor.fromStorage("CLAY"))
    }

    @Test
    fun `selBg is a fixed 10 percent of the theme accent over the card in every mode`() {
        for ((modeName, base) in modes) {
            for (theme in ThemeColor.entries) {
                val p = base.withTheme(theme)
                val expected = blendColors(p.accent, p.card, 0.10f)
                assertEquals(
                    "$modeName/$theme selBg must be accent 10% over card",
                    hex(expected),
                    hex(p.selBg),
                )
                assertEquals(p.accent, p.selInk)
                assertEquals(hex(expected), hex(p.accentSoft))
            }
        }
    }

    @Test
    fun `the solid accent fill is the deep value of the theme hue in every mode`() {
        for ((modeName, base) in modes) {
            for (theme in ThemeColor.entries) {
                val p = base.withTheme(theme)
                assertEquals(
                    "$modeName/$theme solid fill must be the deep theme hue",
                    hex(theme.accentColor(dark = false)),
                    hex(p.accentSolid),
                )
            }
        }
    }

    @Test
    fun `solid fills use white in light and ink in dark and pure black`() {
        for (theme in ThemeColor.entries) {
            val light = LightPalette.withTheme(theme)
            assertEquals("FFFFFFFF", hex(light.onAccent))
            assertEquals("FFFFFFFF", hex(light.swOnTh))

            for (base in listOf(DarkPalette, PureBlackPalette)) {
                val p = base.withTheme(theme)
                assertEquals(hex(p.ink), hex(p.onAccent))
                assertEquals(hex(p.ink), hex(p.swOnTh))
            }
        }
    }

    @Test
    fun `ring face tint and halo follow the single theme accent`() {
        val brandColors = listOf(
            StarveilBrand.blue,
            StarveilBrand.violet,
            StarveilBrand.pink,
        )
        for ((modeName, base) in modes) {
            for (theme in ThemeColor.entries) {
                val p = base.withTheme(theme)
                assertEquals(
                    "$modeName/$theme ring face tint RGB must be the accent",
                    p.accent.red to (p.accent.green to p.accent.blue),
                    p.ringFaceTint.red to (p.ringFaceTint.green to p.ringFaceTint.blue),
                )
                assertEquals(
                    p.ringFaceTint.red to (p.ringFaceTint.green to p.ringFaceTint.blue),
                    p.ringFaceGlow.red to (p.ringFaceGlow.green to p.ringFaceGlow.blue),
                )
                for (brand in brandColors) {
                    assertNotEquals(
                        "$modeName/$theme ring tint must not carry brand colours",
                        brand.red to (brand.green to brand.blue),
                        p.ringFaceTint.red to (p.ringFaceTint.green to p.ringFaceTint.blue),
                    )
                }
                assertTrue(p.ringFaceTint.alpha > 0f)
                assertTrue(p.ringFaceTint.alpha < 0.12f)
            }
        }
    }

    @Test
    fun `status colours and switch track never follow the theme`() {
        for ((modeName, base) in modes) {
            for (theme in ThemeColor.entries) {
                val p = base.withTheme(theme)
                assertEquals("$modeName/$theme err", hex(base.err), hex(p.err))
                assertEquals("$modeName/$theme warn", hex(base.warn), hex(p.warn))
                assertEquals("$modeName/$theme ok", hex(base.ok), hex(p.ok))
                assertEquals("$modeName/$theme switch track", hex(base.swOnTrack), hex(p.swOnTrack))
                assertEquals("$modeName/$theme switch outline", hex(base.swOut), hex(p.swOut))
                assertEquals("$modeName/$theme bg", hex(base.bg), hex(p.bg))
                assertEquals("$modeName/$theme card", hex(base.card), hex(p.card))
            }
        }
    }
}
