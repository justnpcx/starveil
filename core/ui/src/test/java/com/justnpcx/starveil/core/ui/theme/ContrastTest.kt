package com.justnpcx.starveil.core.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlin.math.pow
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WCAG contrast, measured rather than eyeballed.
 *
 * The task book's section 10 list, in both modes. Every pair is body text, so
 * the threshold is 4.5:1; the graphic checks are 3:1.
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
        }
    }

    @Test
    fun `Z7 panel secondary text meets AA on the sunken face in all three modes`() {
        // §7: the 11.5sp sublines use ink2 on sunken. Measured in all three
        // faces (light / dark / pure black); the numbers go into the PR.
        for ((name, p) in palettes) {
            assertAtLeast(4.5, p.ink2, p.sunken, name + ": ink2 on sunken")
            assertAtLeast(4.5, p.ink, p.sunken, name + ": ink on sunken")
        }
    }

    @Test
    fun `the accent is readable as text`() {
        for ((name, p) in palettes) {
            assertAtLeast(4.5, p.accent, p.bg, name + ": accent on bg")
            assertAtLeast(4.5, p.accent, p.card, name + ": accent on card")
        }
    }

    @Test
    fun `selected text is readable on the selected fill`() {
        for ((name, p) in palettes) {
            assertAtLeast(4.5, p.selInk, p.selBg, name + ": selInk on selBg")
        }
    }

    @Test
    fun `status colours are readable as text`() {
        for ((name, p) in palettes) {
            assertAtLeast(4.5, p.err, p.card, name + ": err on card")
            assertAtLeast(4.5, p.warn, p.bg, name + ": warn on bg")
            assertAtLeast(4.5, p.warn, p.card, name + ": warn on card")
            assertAtLeast(4.5, p.ok, p.bg, name + ": ok on bg")
        }
    }

    @Test
    fun `marks clear the graphic threshold`() {
        for ((name, p) in palettes) {
            assertAtLeast(3.0, p.accent, p.bg, name + ": accent mark on bg")
            assertAtLeast(3.0, p.err, p.bg, name + ": err dot on bg")
            // The standby ring is the largest mark the app draws and the one
            // the eye lands on first: a 204dp ring on the page, with the star
            // inside it in the same colour. It is a state, not decoration, so
            // it is held to the graphic bar on both surfaces it can sit on.
            assertAtLeast(3.0, p.standby, p.bg, name + ": standby ring on bg")
            assertAtLeast(3.0, p.standby, p.card, name + ": standby ring on card")
        }
    }

    /**
     * The 0.9.3 additions: the hub's four semantic tones and the switch's parts.
     *
     * Every pair here is a mark rather than running text — a glyph on its bed,
     * a thumb on its track — so the bar is the graphic threshold, 3:1.
     */
    @Test
    fun `the new marks clear the graphic threshold`() {
        for ((name, p) in palettes) {
            val tones = listOf(
                "hub scenes" to p.hubScenes,
                "hub logs" to p.hubLogs,
                "hub diagnostics" to p.hubDiagnostics,
                "hub settings" to p.hubSettings,
            )
            for ((what, tone) in tones) {
                assertAtLeast(3.0, tone.ink, tone.bg, name + ": " + what + " glyph on its bed")
            }
            assertAtLeast(3.0, p.swOut, p.swOff, name + ": switch thumb off on track off")
            assertAtLeast(3.0, p.swChk, p.swOnTh, name + ": switch check on thumb on")
            assertAtLeast(3.0, p.accent, p.accentSoft, name + ": accent glyph on accentSoft")
        }
    }

    /**
     * The divider is a hairline, not a mark: holding it to 3:1 would demand a
     * grey so dark it stops being a hairline and becomes a rule. It still has
     * to be visible on both surfaces it separates, so the bar is 1.3:1 — the
     * lightest value that reads as a line rather than as a gap. #D8D2C8 is
     * 1.48:1 on the card and 1.33:1 on the page; one step lighter failed.
     */
    @Test
    fun `the divider is visible on both surfaces`() {
        for ((name, p) in palettes) {
            assertAtLeast(1.3, p.line, p.card, name + ": line on card")
            assertAtLeast(1.3, p.line, p.bg, name + ": line on bg")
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
            // The home node name row sits directly on the page.
            assertAtLeast(4.5, p.ink, p.bg, name + ": ink on bg (home row)")
            assertAtLeast(4.5, p.ink2, p.bg, name + ": ink2 on bg (home row)")
            assertAtLeast(4.5, p.ok, p.bg, name + ": ok on bg (home latency)")
            assertAtLeast(4.5, p.warn, p.bg, name + ": warn on bg (home latency)")
            assertAtLeast(4.5, p.err, p.bg, name + ": err on bg (home latency)")
            println(
                "CONTRAST_Z12_" + name.uppercase() + "_ink2_on_raised92=" +
                    "%.2f".format(contrast(p.ink2, sheet)) + " ink=" +
                    "%.2f".format(contrast(p.ink, sheet)),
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
                "selInk on selBg" to (p.selInk to p.selBg),
                "err on card" to (p.err to p.card),
                "standby on bg" to (p.standby to p.bg),
                "standby on card" to (p.standby to p.card),
                "warn on bg" to (p.warn to p.bg),
                "warn on card" to (p.warn to p.card),
                "hub scenes glyph on bed" to (p.hubScenes.ink to p.hubScenes.bg),
                "hub logs glyph on bed" to (p.hubLogs.ink to p.hubLogs.bg),
                "hub diagnostics glyph on bed" to (p.hubDiagnostics.ink to p.hubDiagnostics.bg),
                "hub settings glyph on bed" to (p.hubSettings.ink to p.hubSettings.bg),
                "switch thumb off on track off" to (p.swOut to p.swOff),
                "switch check on thumb on" to (p.swChk to p.swOnTh),
                "accent on accentSoft" to (p.accent to p.accentSoft),
                "line on card" to (p.line to p.card),
                "line on bg" to (p.line to p.bg),
            )
            for ((what, colors) in pairs) {
                val key = "CONTRAST_" + name.uppercase() + "_" + what.replace(' ', '_')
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

    /** WCAG 2.1 relative luminance and contrast ratio. */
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
