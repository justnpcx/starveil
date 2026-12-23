package com.justnpcx.starveil.core.model

import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** An 8-bit RGB triple, the form the custom theme colour is stored and edited in. */
data class ThemeRgb(val r: Int, val g: Int, val b: Int) {

    fun toHex(): String = String.format(Locale.US, "#%02X%02X%02X", r, g, b)

    companion object {
        /** Parses `#RRGGBB` or `RRGGBB`; anything else is null (illegal input). */
        fun parse(raw: String?): ThemeRgb? {
            val s = raw?.trim()?.removePrefix("#") ?: return null
            if (s.length != 6) return null
            if (!s.all { it in '0'..'9' || it.lowercaseChar() in 'a'..'f' }) return null
            return ThemeRgb(
                r = s.substring(0, 2).toInt(16),
                g = s.substring(2, 4).toInt(16),
                b = s.substring(4, 6).toInt(16),
            )
        }
    }
}

/**
 * The custom theme colour correction (Z15 §13), pinned in HSL space.
 *
 * Keep the hue, clamp saturation to 50% at most, then lower lightness in 1%
 * steps until white text on the result clears 4.5:1. The example that pins the
 * algorithm: `#CB30E0` → `#B245C1` (white 4.65).
 */
fun correctThemeColor(rgb: ThemeRgb): ThemeRgb {
    val hsl = rgb.toHsl()
    val s = min(hsl.s, MAX_THEME_SATURATION)
    var l = hsl.l
    var out = hslToRgb(hsl.h, s, l)
    while (contrastRatio(out, WHITE) < MIN_TEXT_CONTRAST && l > 0.0) {
        l = max(0.0, l - 0.01)
        out = hslToRgb(hsl.h, s, l)
    }
    return out
}

/** The dark tier of a corrected light value: 40% white mixed in. */
fun darkTierColor(light: ThemeRgb): ThemeRgb = mix(light, WHITE, 0.60)

/**
 * The selInk tier for a custom light colour (v3 §2): same HSL space and 1%
 * lightness steps as the correction, darkening until the result clears 4.5:1
 * on its own 10% selBg over white.
 */
fun selInkFor(correctedLight: ThemeRgb): ThemeRgb {
    val selBg = mix(correctedLight, WHITE, 0.10)
    val hsl = correctedLight.toHsl()
    if (contrastRatio(correctedLight, selBg) >= MIN_TEXT_CONTRAST) return correctedLight
    var l = hsl.l
    var out = correctedLight
    while (contrastRatio(out, selBg) < MIN_TEXT_CONTRAST && l > 0.0) {
        l = max(0.0, l - 0.01)
        out = hslToRgb(hsl.h, hsl.s, l)
    }
    return out
}

/** Mix [over] onto [under] at [t]; the same arithmetic as the palette blend. */
fun mix(over: ThemeRgb, under: ThemeRgb, t: Double): ThemeRgb = ThemeRgb(
    (over.r * t + under.r * (1.0 - t)).roundToInt(),
    (over.g * t + under.g * (1.0 - t)).roundToInt(),
    (over.b * t + under.b * (1.0 - t)).roundToInt(),
)

/** WCAG relative luminance. */
fun relativeLuminance(rgb: ThemeRgb): Double {
    fun lin(v: Int): Double {
        val x = v / 255.0
        return if (x <= 0.03928) x / 12.92 else ((x + 0.055) / 1.055).pow(2.4)
    }
    return 0.2126 * lin(rgb.r) + 0.7152 * lin(rgb.g) + 0.0722 * lin(rgb.b)
}

/** WCAG contrast ratio, larger over smaller. */
fun contrastRatio(a: ThemeRgb, b: ThemeRgb): Double {
    val la = relativeLuminance(a)
    val lb = relativeLuminance(b)
    return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
}

/** HSL with hue in turns [0,1), saturation and lightness in [0,1]. */
data class ThemeHsl(val h: Double, val s: Double, val l: Double)

fun ThemeRgb.toHsl(): ThemeHsl {
    val rf = r / 255.0
    val gf = g / 255.0
    val bf = b / 255.0
    val maxC = max(rf, max(gf, bf))
    val minC = min(rf, min(gf, bf))
    val l = (maxC + minC) / 2.0
    val d = maxC - minC
    if (d == 0.0) return ThemeHsl(0.0, 0.0, l)
    val s = d / (1.0 - kotlin.math.abs(2.0 * l - 1.0))
    val h = when (maxC) {
        rf -> ((gf - bf) / d) % 6.0
        gf -> (bf - rf) / d + 2.0
        else -> (rf - gf) / d + 4.0
    } / 6.0
    return ThemeHsl((h + 1.0) % 1.0, s, l)
}

fun hslToRgb(h: Double, s: Double, l: Double): ThemeRgb {
    val c = (1.0 - kotlin.math.abs(2.0 * l - 1.0)) * s
    val x = c * (1.0 - kotlin.math.abs((h * 6.0) % 2.0 - 1.0))
    val m = l - c / 2.0
    val (r1, g1, b1) = when {
        h < 1.0 / 6.0 -> Triple(c, x, 0.0)
        h < 2.0 / 6.0 -> Triple(x, c, 0.0)
        h < 3.0 / 6.0 -> Triple(0.0, c, x)
        h < 4.0 / 6.0 -> Triple(0.0, x, c)
        h < 5.0 / 6.0 -> Triple(x, 0.0, c)
        else -> Triple(c, 0.0, x)
    }
    return ThemeRgb(
        ((r1 + m) * 255.0).roundToInt().coerceIn(0, 255),
        ((g1 + m) * 255.0).roundToInt().coerceIn(0, 255),
        ((b1 + m) * 255.0).roundToInt().coerceIn(0, 255),
    )
}

private val WHITE = ThemeRgb(255, 255, 255)
private const val MAX_THEME_SATURATION = 0.50
private const val MIN_TEXT_CONTRAST = 4.5
