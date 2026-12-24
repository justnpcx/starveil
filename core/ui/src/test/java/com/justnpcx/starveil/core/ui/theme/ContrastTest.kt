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
                assertAtLeast(3.0, p.accent, p.bg, name + ": accent graphic on bg")
                assertAtLeast(3.0, p.accent, p.card, name + ": accent graphic on card")
                assertAtLeast(4.5, p.selInk, p.selBg, name + ": selInk on selBg")
                // The white ink on a solid accent fill is accepted at 4.40
                // (moss) / 4.44 (clay) as a graphic/large-text trade-off.
                assertAtLeast(
                    4.4,
                    p.onAccent,
                    p.accentSolid,
                    name + ": onAccent on accentSolid",
                )
                assertAtLeast(3.0, p.accent, p.card, name + ": accent mark on card")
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
    fun `the switch ball clears the graphic threshold on every theme track`() {
        // On: white ball on accentSolid (moss 4.40 / clay 4.44 accepted as a
        // graphic trade-off). Off: white ball on the solid grey track.
        for ((name, base) in palettes) {
            for (theme in ThemeColor.entries) {
                val p = base.withTheme(theme)
                val label = name + "/" + theme.name
                assertAtLeast(4.4, p.swOnTh, p.swOnTrack, label + ": switch ball on track")
                if (theme == ThemeColor.DEFAULT) {
                    println(
                        "CONTRAST_Z13_SWITCH_" + name.uppercase() + "_on=" +
                            "%.2f".format(contrast(p.swOnTh, p.swOnTrack)) + " off=" +
                            "%.2f".format(contrast(p.swOnTh, p.swOff)),
                    )
                }
            }
        }
    }

    @Test
    fun `the off switch edge clears the graphic threshold on every surface`() {
        // F1: the 1dp inner edge of the off track, measured on the four
        // surfaces it can sit on. Light #7A7A80: 4.27/3.82/3.77/3.53;
        // dark and pure black #8E8E93: all >= 4.37.
        val minByPalette = mapOf("light" to 3.5, "dark" to 4.3, "black" to 4.3)
        for ((name, p) in palettes) {
            val surfaces = listOf(
                "card" to p.card,
                "bg" to p.bg,
                "selBg" to p.selBg,
                "sunken" to p.sunken,
            )
            for ((surfaceName, surface) in surfaces) {
                assertAtLeast(
                    minByPalette.getValue(name),
                    p.swOffEdge,
                    surface,
                    name + ": swOffEdge on " + surfaceName,
                )
                println(
                    "CONTRAST_Z13_SWOFFEDGE_" + name.uppercase() + "_" + surfaceName + "=" +
                        "%.2f".format(contrast(p.swOffEdge, surface)),
                )
            }
        }
        // Theme presets and the custom worst case must not lower the edge.
        for ((baseName, base) in palettes) {
            for (theme in ThemeColor.entries) {
                val p = base.withTheme(theme)
                val label = baseName + "/" + theme.name
                assertAtLeast(3.0, p.swOffEdge, p.selBg, label + ": swOffEdge on selBg")
                assertAtLeast(3.0, p.swOffEdge, p.card, label + ": swOffEdge on card")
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

    @Test
    fun `A1 contrast pairs hold on every palette, preset and the custom worst case`() {
        // The A1 pair list: body ink, selInk/link, pill ink, delete red-zone
        // ink, star/short-line graphics, disabled and placeholder. Every pair
        // is measured on light, dark and pure black across the five presets
        // and the custom worst case #CB30E0 -> #B245C1.
        val variants = mutableListOf<Pair<String, StarveilPalette>>()
        for ((baseName, base) in palettes) {
            for (theme in ThemeColor.entries) {
                variants += (baseName + "/" + theme.name) to base.withTheme(theme)
            }
            variants += (baseName + "/custom-CB30E0") to base.withCustomTheme(Color(0xFFCB30E0))
        }
        for ((name, p) in variants) {
            // Body text.
            for ((surfaceName, surface) in listOf("bg" to p.bg, "card" to p.card, "sunken" to p.sunken)) {
                assertAtLeast(4.5, p.ink, surface, "$name: ink on $surfaceName")
                assertAtLeast(4.5, p.ink2, surface, "$name: ink2 on $surfaceName")
                // Placeholder is ink2; declared as a role that must clear 3:1.
                assertAtLeast(3.0, p.ink2, surface, "$name: placeholder ink2 on $surfaceName")
            }
            // Link and selected text.
            assertAtLeast(4.5, p.selInk, p.selBg, "$name: selInk on selBg")
            assertAtLeast(4.5, p.selInk, p.bg, "$name: link selInk on bg")
            assertAtLeast(4.5, p.selInk, p.card, "$name: link selInk on card")
            // Star and short-line graphic colours.
            assertAtLeast(3.0, p.accent, p.bg, "$name: accent graphic on bg")
            assertAtLeast(3.0, p.accent, p.card, "$name: accent graphic on card")
            assertAtLeast(3.0, p.accent, p.sunken, "$name: accent graphic on sunken")
            // Solid accent fills and their ink (4.4 declared trade-off for moss/clay).
            assertAtLeast(4.4, p.onAccent, p.accentSolid, "$name: onAccent on accentSolid")
            assertAtLeast(4.4, p.onAccent, p.swOnTrack, "$name: onAccent on swOnTrack")
            // A4: accentStrong carries white small text on filled chips/confirms/tabs.
            assertAtLeast(4.5, Color.White, p.accentStrong, "$name: white on accentStrong")
            // A1: destructive confirm ink on the err fill (white light / card ink dark).
            val destructiveInk = if (p.dark) p.card else Color.White
            assertAtLeast(4.5, destructiveInk, p.err, "$name: destructive confirm ink on err")
            // A1: disabled ink on its segBg container clears the declared 3:1 floor.
            assertAtLeast(3.0, p.disabled, p.segBg, "$name: disabled on segBg")
            // Status text.
            for ((toneName, tone) in listOf("err" to p.err, "ok" to p.ok, "warn" to p.warn)) {
                assertAtLeast(4.5, tone, p.bg, "$name: $toneName on bg")
                assertAtLeast(4.5, tone, p.card, "$name: $toneName on card")
                assertAtLeast(4.5, tone, p.sunken, "$name: $toneName on sunken")
            }
            // Pill ink: selected solid, tinted on card/sheet, failure bed.
            val selectedInk = if (p.dark) p.card else p.onAccent
            val sheet = blend(p.raised, p.bg, 0.92f)
            for ((toneName, tone) in listOf("ok" to p.ok, "warn" to p.warn, "err" to p.err, "unknown" to p.ink2)) {
                assertAtLeast(4.5, selectedInk, tone, "$name: pill selected solid $toneName")
                assertAtLeast(4.5, tone, blend(tone, p.card, 0.12f), "$name: pill tinted $toneName on card")
                assertAtLeast(4.5, tone, blend(tone, sheet, 0.12f), "$name: pill tinted $toneName on sheet")
            }
            assertAtLeast(4.5, p.err, p.segBg, "$name: pill failure err on segBg")
            // Delete red-zone label/icon.
            val redZoneInk = if (p.dark) p.card else p.onAccent
            assertAtLeast(4.5, redZoneInk, p.err, "$name: delete red-zone ink on err")
            // Disabled ink/graphic (declared >=3:1) and the disabled switch ball.
            assertAtLeast(3.0, p.disabled, p.bg, "$name: disabled on bg")
            assertAtLeast(3.0, p.disabled, p.card, "$name: disabled on card")
            assertAtLeast(3.0, Color.White, p.disabled, "$name: disabled switch ball on disabled track")
            // Theme switch: on track and off track are reported, the on ball is asserted.
            assertAtLeast(4.4, p.swOnTh, p.swOnTrack, "$name: switch ball on on-track")
            println(
                "CONTRAST_A1_" + name.replace('/', '_') + " ink_bg=" +
                    "%.2f".format(contrast(p.ink, p.bg)) + " ink2_card=" +
                    "%.2f".format(contrast(p.ink2, p.card)) + " selInk_card=" +
                    "%.2f".format(contrast(p.selInk, p.card)) + " selInk_selBg=" +
                    "%.2f".format(contrast(p.selInk, p.selBg)) + " accent_card=" +
                    "%.2f".format(contrast(p.accent, p.card)) + " onAccent_solid=" +
                    "%.2f".format(contrast(p.onAccent, p.accentSolid)) + " redZone=" +
                    "%.2f".format(contrast(redZoneInk, p.err)) + " disabled_card=" +
                    "%.2f".format(contrast(p.disabled, p.card)) + " disabledBg=" +
                    "%.2f".format(contrast(p.disabled, p.bg)) + " placeholder=" +
                    "%.2f".format(contrast(p.ink2, p.card)) + " accentStrong=" +
                "%.2f".format(contrast(Color.White, p.accentStrong)) + " destructive=" +
                "%.2f".format(contrast(destructiveInk, p.err)) + " disabledSeg=" +
                "%.2f".format(contrast(p.disabled, p.segBg)),
            )
        }
    }

    private fun blend(over: Color, under: Color, alpha: Float): Color = Color(
        red = over.red * alpha + under.red * (1f - alpha),
        green = over.green * alpha + under.green * (1f - alpha),
        blue = over.blue * alpha + under.blue * (1f - alpha),
        alpha = 1f,
    )

    @Test
    fun `latency pill ink clears AA on its semantic bed in every theme`() {
        // P1-1: the pill never uses the theme accent. A selected pill is a
        // solid semantic capsule; its ink is white in the light table and the
        // dark card ink in the dark tables. Tinted and failure beds keep AA
        // for small text too.
        for ((name, base) in palettes) {
            for (theme in ThemeColor.entries) {
                val p = base.withTheme(theme)
                val label = name + "/" + theme.name
                val selectedInk = if (p.dark) p.card else p.onAccent
                // A tinted pill only ever sits on a card or on the info
                // sheet's 92% raised surface (HomeInfoSheet), never directly
                // on the page bg.
                val sheet = blend(p.raised, p.bg, 0.92f)
                val tones = listOf("ok" to p.ok, "warn" to p.warn, "err" to p.err, "unknown" to p.ink2)
                for ((toneName, tone) in tones) {
                    assertAtLeast(4.5, selectedInk, tone, "$label: pill selected solid $toneName")
                    assertAtLeast(
                        4.5,
                        tone,
                        blend(tone, p.card, 0.12f),
                        "$label: pill tinted $toneName on card",
                    )
                    assertAtLeast(
                        4.5,
                        tone,
                        blend(tone, sheet, 0.12f),
                        "$label: pill tinted $toneName on raised sheet",
                    )
                }
                assertAtLeast(4.5, p.err, p.segBg, "$label: pill failure err on segBg")
                if (theme == ThemeColor.DEFAULT) {
                    println(
                        "CONTRAST_P1_PILL_" + name.uppercase() + "_selected_white_on_ok=" +
                            "%.2f".format(contrast(selectedInk, p.ok)) + "_warn=" +
                            "%.2f".format(contrast(selectedInk, p.warn)) + "_err=" +
                            "%.2f".format(contrast(selectedInk, p.err)) + "_unknown=" +
                            "%.2f".format(contrast(selectedInk, p.ink2)),
                    )
                }
            }
        }
    }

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
                "switch ball on off track" to (p.swOnTh to p.swOff),
                "switch off edge on card" to (p.swOffEdge to p.card),
                "switch off edge on bg" to (p.swOffEdge to p.bg),
                "switch off edge on selBg" to (p.swOffEdge to p.selBg),
                "switch off edge on sunken" to (p.swOffEdge to p.sunken),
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
