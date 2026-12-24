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
        assertEquals("FFFFFFFF", hex(d.ink))
        assertEquals("FFA7A7AD", hex(d.ink2))
        assertEquals("FF8E8E93", hex(d.ink3))
        assertEquals("1AFFFFFF", hex(d.line))

        val b = PureBlackPalette
        assertEquals("FF000000", hex(b.bg))
        assertEquals("FF0B0B0D", hex(b.card))
        assertEquals("FF1C1C1E", hex(b.raised))
        assertEquals("1FFFFFFF", hex(b.line))
    }

    @Test
    fun `the five theme accents are the 1_0_10 light and white-mixed dark pairs`() {
        assertEquals("FF4E6E94", hex(ThemeColor.INK_BLUE.accentColor(false)))
        assertEquals("FF95A8BF", hex(ThemeColor.INK_BLUE.accentColor(true)))
        assertEquals("FF7868A4", hex(ThemeColor.MIST_PURPLE.accentColor(false)))
        assertEquals("FFAEA4C8", hex(ThemeColor.MIST_PURPLE.accentColor(true)))
        assertEquals("FF5F8158", hex(ThemeColor.MOSS_GREEN.accentColor(false)))
        assertEquals("FF9FB39B", hex(ThemeColor.MOSS_GREEN.accentColor(true)))
        assertEquals("FFA16B4F", hex(ThemeColor.CLAY.accentColor(false)))
        assertEquals("FFC7A695", hex(ThemeColor.CLAY.accentColor(true)))
        assertEquals("FF58585F", hex(ThemeColor.GRAPHITE.accentColor(false)))
        assertEquals("FF9B9B9F", hex(ThemeColor.GRAPHITE.accentColor(true)))
        assertEquals(ThemeColor.MIST_PURPLE, ThemeColor.DEFAULT)
        assertEquals(ThemeColor.MIST_PURPLE, ThemeColor.fromStorage(null))
        assertEquals(ThemeColor.MIST_PURPLE, ThemeColor.fromStorage("bogus"))
        assertEquals(ThemeColor.CLAY, ThemeColor.fromStorage("CLAY"))
    }

    @Test
    fun `selInk is pinned in the light table and the bright accent in the dark`() {
        assertEquals("FF4E6E94", hex(ThemeColor.INK_BLUE.selInkColor()))
        assertEquals("FF74659F", hex(ThemeColor.MIST_PURPLE.selInkColor()))
        assertEquals("FF567550", hex(ThemeColor.MOSS_GREEN.selInkColor()))
        assertEquals("FF946249", hex(ThemeColor.CLAY.selInkColor()))
        assertEquals("FF58585F", hex(ThemeColor.GRAPHITE.selInkColor()))
    }

    @Test
    fun `selBg is a fixed 10 percent of the theme accent over the card in every mode`() {
        for ((modeName, base) in modes) {
            for (theme in ThemeColor.entries) {
                val p = base.withTheme(theme)
                val expected = blendColors(
                    p.accent,
                    if (p.dark) Color(0xFF1C1C1E) else Color(0xFFFFFFFF),
                    0.10f,
                )
                assertEquals(
                    "$modeName/$theme selBg must be accent 10% over card",
                    hex(expected),
                    hex(p.selBg),
                )
                val expectedSelInk = if (p.dark) p.accent else theme.selInkColor()
                assertEquals(expectedSelInk, p.selInk)
                assertEquals(hex(expected), hex(p.accentSoft))
            }
        }
    }

    @Test
    fun `the v3 pinned selBg hex table holds in light, dark and pure black`() {
        val lightExpected = mapOf(
            ThemeColor.INK_BLUE to "FFEDF0F4",
            ThemeColor.MIST_PURPLE to "FFF2F0F6",
            ThemeColor.MOSS_GREEN to "FFEFF2EE",
            ThemeColor.CLAY to "FFF6F0ED",
            ThemeColor.GRAPHITE to "FFEEEEEF",
        )
        val darkExpected = mapOf(
            ThemeColor.INK_BLUE to "FF282A2E",
            ThemeColor.MIST_PURPLE to "FF2B2A2F",
            ThemeColor.MOSS_GREEN to "FF292B2A",
            ThemeColor.CLAY to "FF2D2A2A",
            ThemeColor.GRAPHITE to "FF29292B",
        )
        for ((modeName, base) in modes) {
            for (theme in ThemeColor.entries) {
                val p = base.withTheme(theme)
                val expected = if (modeName == "light") lightExpected.getValue(theme)
                else darkExpected.getValue(theme)
                assertEquals("$modeName/$theme selBg", expected, hex(p.selBg))
                assertEquals("$modeName/$theme selBg alpha", 1f, p.selBg.alpha, 0.001f)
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
    fun `accentStrong is the pinned selInk tier in every mode and the corrected light colour for custom`() {
        for ((modeName, base) in modes) {
            for (theme in ThemeColor.entries) {
                val p = base.withTheme(theme)
                assertEquals(
                    "$modeName/$theme accentStrong must be the pinned selInk tier",
                    hex(theme.selInkColor()),
                    hex(p.accentStrong),
                )
            }
            val custom = base.withCustomTheme(Color(0xFFCB30E0))
            assertEquals("$modeName/custom accentStrong equals accentSolid", hex(custom.accentSolid), hex(custom.accentStrong))
            assertEquals("$modeName/custom CB30E0 corrected", "FFB245C1", hex(custom.accentStrong))
        }
    }

    @Test
    fun `solid fills always use white ink and a white thumb`() {
        for ((modeName, base) in modes) {
            for (theme in ThemeColor.entries) {
                val p = base.withTheme(theme)
                assertEquals("$modeName/$theme onAccent", "FFFFFFFF", hex(p.onAccent))
                assertEquals("$modeName/$theme swOnTh", "FFFFFFFF", hex(p.swOnTh))
                assertEquals("$modeName/$theme swOnTrack", hex(p.accentSolid), hex(p.swOnTrack))
                assertEquals("$modeName/$theme wash alpha", if (p.dark) 0.07f else 0.05f, p.wash.alpha, 0.002f)
                assertEquals(p.accent.red to (p.accent.green to p.accent.blue), p.wash.red to (p.wash.green to p.wash.blue))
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
    fun `status colours and the off switch never follow the theme`() {
        for ((modeName, base) in modes) {
            for (theme in ThemeColor.entries) {
                val p = base.withTheme(theme)
                assertEquals("$modeName/$theme err", hex(base.err), hex(p.err))
                assertEquals("$modeName/$theme warn", hex(base.warn), hex(p.warn))
                assertEquals("$modeName/$theme ok", hex(base.ok), hex(p.ok))
                assertEquals("$modeName/$theme switch off", hex(base.swOff), hex(p.swOff))
                assertEquals(
                    if (modeName == "light") "FFE9E9EA" else "FF39393D",
                    hex(p.swOff),
                )
                assertEquals("$modeName/$theme switch off edge", hex(base.swOffEdge), hex(p.swOffEdge))
                assertEquals(
                    if (modeName == "light") "FF7A7A80" else "FF8E8E93",
                    hex(p.swOffEdge),
                )
                assertEquals("$modeName/$theme bg", hex(base.bg), hex(p.bg))
                assertEquals("$modeName/$theme card", hex(base.card), hex(p.card))
            }
        }
    }
}
