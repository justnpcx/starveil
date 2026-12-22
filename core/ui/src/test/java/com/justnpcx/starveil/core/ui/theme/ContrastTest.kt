package com.justnpcx.starveil.core.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.justnpcx.starveil.core.model.ThemeColor
import kotlin.math.pow
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WCAG contrast, measured rather than eyeballed (Z13 §8 / §5.3).
 */
class ContrastTest {

    private val palettes = listOf(
        "light" to LightPalette,
        "dark" to DarkPalette,
        "black" to PureBlackPalette,
    )

    @Test
    fun `body text meets AA on the page and on a card`() {
        for ((name, p) in palettes) {
            assertAtLeast(4.5, p.ink, p.bg, name + ": ink on bg")
            assertAtLeast(4.5, p.ink, p.card, name + ": ink on card")
            assertAtLeast(4.5, p.ink2, p.bg, name + ": ink2 on bg")
            assertAtLeast(4.5, p.ink2, p.card, name + ": ink2 on card")
            assertAtLeast(4.5, p.ink2, p.sunken, name + ": ink2 on sunken")
            assertAtLeast(4.5, p.ink, p.sunken, name + ": ink on sunken")
        }
    }

    @Test
    fun `all five theme colours keep accent text and selected text readable`() {
        for ((baseName, base) in palettes) {
            for (theme in ThemeColor.entries) {
                val p = base.withTheme(theme)
                val name = baseName + "/" + theme.name
                assertAtLeast(4.5, p.accent, p.bg, name + ": accent on bg")
                assertAtLeast(4.5, p.accent, p.card, name + ": accent on card")
                assertAtLeast(4.5, p.selInk, p.selBg, name + ": selInk on selBg")
                // Amendment 3: the ink on a solid accent fill is white in the
                // day and ink at night; the fill is the deep value of the
                // theme hue (accentSolid), so both clear 4.5:1.
                assertAtLeast(
                    4.5,
                    p.onAccent,
                    p.accentSolid,
                    name + ": onAccent on accentSolid",
                )
                assertAtLeast(4.5, p.accent, p.card, name + ": accent mark on card")
                println(
                    "CONTRAST_Z13_" + name.replace('/', '_') + "_accent_bg=" +
                        "%.2f".format(contrast(p.accent, p.bg)) + " sel=" +
                        "%.2f".format(contrast(p.selInk, p.selBg)) + " onAccentSolid=" +
                        "%.2f".format(contrast(p.onAccent, p.accentSolid)),
                )
            }
        }
    }

    @Test
    fun `status colours are readable as text and never follow the theme`() {
        for ((name, base) in palettes) {
            for (theme in ThemeColor.entries) {
                val p = base.withTheme(theme)
                val label = name + "/" + theme.name
                assertAtLeast(4.5, p.err, p.card, label + ": err on card")
                assertAtLeast(4.5, p.err, p.bg, label + ": err on bg")
                assertAtLeast(4.5, p.err, p.sunken, label + ": err on sunken")
                assertAtLeast(4.5, p.warn, p.bg, label + ": warn on bg")
                assertAtLeast(4.5, p.warn, p.card, label + ": warn on card")
                assertAtLeast(4.5, p.warn, p.sunken, label + ": warn on sunken")
                assertAtLeast(4.5, p.ok, p.bg, label + ": ok on bg")
                assertAtLeast(4.5, p.ok, p.card, label + ": ok on card")
                assertAtLeast(4.5, p.ok, p.sunken, label + ": ok on sunken")
            }
        }
    }

    @Test
    fun `the switch clears 4_5 to 1 in every mode and never follows the theme`() {
        // Z13 §5.3: on-state soft ink track with a white ball, measured in all
        // three tables; the off-state outline is a 3:1 graphic mark.
        for ((name, base) in palettes) {
            for (theme in ThemeColor.entries) {
                val p = base.withTheme(theme)
                val label = name + "/" + theme.name
                assertAtLeast(4.5, p.swOnTh, p.swOnTrack, label + ": switch ball on track")
                assertAtLeast(3.0, p.swOut, p.bg, label + ": switch off outline on bg")
                assertAtLeast(3.0, p.swOut, p.card, label + ": switch off outline on card")
                if (theme == ThemeColor.DEFAULT) {
                    println(
                        "CONTRAST_Z13_SWITCH_" + name.uppercase() + "_on=" +
                            "%.2f".format(contrast(p.swOnTh, p.swOnTrack)) + " offOutline=" +
                            "%.2f".format(contrast(p.swOut, p.card)),
                    )
                }
            }
        }
    }

    @Test
    fun `marks clear the graphic threshold`() {
        for ((name, base) in palettes) {
            for (theme in ThemeColor.entries) {
                val p = base.withTheme(theme)
                val label = name + "/" + theme.name
                assertAtLeast(3.0, p.accent, p.bg, label + ": accent mark on bg")
                assertAtLeast(3.0, p.err, p.bg, label + ": err dot on bg")
            }
        }
    }

    @Test
    fun `the divider is visible on both surfaces`() {
        for ((name, p) in palettes) {
            assertAtLeast(1.2, p.line, p.card, name + ": line on card")
            assertAtLeast(1.2, p.line, p.bg, name + ": line on bg")
        }
    }

    @Test
    fun `Z12 info layer text on the 92 percent raised sheet meets AA`() {
        for ((name, p) in palettes) {
            val sheet = blend(p.raised, p.bg, 0.92f)
            assertAtLeast(4.5, p.ink, sheet, name + ": ink on raised 92%")
            assertAtLeast(4.5, p.ink2, sheet, name + ": ink2 on raised 92%")
            assertAtLeast(4.5, p.ok, sheet, name + ": ok on raised 92%")
            assertAtLeast(4.5, p.warn, sheet, name + ": warn on raised 92%")
            assertAtLeast(4.5, p.err, sheet, name + ": err on raised 92%")
            assertAtLeast(4.5, p.ink, p.bg, name + ": ink on bg (home row)")
            assertAtLeast(4.5, p.ink2, p.bg, name + ": ink2 on bg (home row)")
            assertAtLeast(4.5, p.ok, p.bg, name + ": ok on bg (home latency)")
            assertAtLeast(4.5, p.warn, p.bg, name + ": warn on bg (home latency)")
            assertAtLeast(4.5, p.err, p.bg, name + ": err on bg (home latency)")
        }
    }

    private fun blend(over: Color, under: Color, alpha: Float): Color = Color(
        red = over.red * alpha + under.red * (1f - alpha),
        green = over.green * alpha + under.green * (1f - alpha),
        blue = over.blue * alpha + under.blue * (1f - alpha),
        alpha = 1f,
    )

    @Test
    fun `report every measured ratio`() {
        for ((name, p) in palettes) {
            val pairs = listOf(
                "ink on bg" to (p.ink to p.bg),
                "ink on card" to (p.ink to p.card),
                "ink2 on bg" to (p.ink2 to p.bg),
                "ink2 on card" to (p.ink2 to p.card),
                "ink on sunken" to (p.ink to p.sunken),
                "ink2 on sunken" to (p.ink2 to p.sunken),
                "accent on bg" to (p.accent to p.bg),
                "onAccent on accentSolid" to (p.onAccent to p.accentSolid),
                "selInk on selBg" to (p.selInk to p.selBg),
                "err on card" to (p.err to p.card),
                "warn on bg" to (p.warn to p.bg),
                "warn on card" to (p.warn to p.card),
                "ok on bg" to (p.ok to p.bg),
                "switch ball on track" to (p.swOnTh to p.swOnTrack),
                "switch off outline on card" to (p.swOut to p.card),
                "line on card" to (p.line to p.card),
                "line on bg" to (p.line to p.bg),
            )
            for ((what, colors) in pairs) {
                val key = "CONTRAST_Z13_" + name.uppercase() + "_" + what.replace(' ', '_')
                println(key + "=" + "%.2f".format(contrast(colors.first, colors.second)))
            }
        }
    }

    private fun assertAtLeast(minimum: Double, foreground: Color, background: Color, what: String) {
        val ratio = contrast(foreground, background)
        assertTrue(
            what + ": " + "%.2f".format(ratio) + ":1 is below " + minimum + ":1 " +
                "(fg=" + foreground.hex() + ", bg=" + background.hex() + ")",
            ratio >= minimum,
        )
    }

    private fun Color.hex(): String = "#%08X".format(toArgb())

    private fun contrast(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        val lighter = maxOf(la, lb)
        val darker = minOf(la, lb)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun luminance(color: Color): Double =
        0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)

    private fun channel(value: Float): Double {
        val c = value.toDouble()
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }
}
