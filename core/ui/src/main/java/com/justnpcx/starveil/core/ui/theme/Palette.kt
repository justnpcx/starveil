package com.justnpcx.starveil.core.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.justnpcx.starveil.core.model.ThemeColor

/**
 * A semantic pair for one destination: the icon's bed and the glyph on it.
 *
 * Z13 §3.3 retires the four hub colours; every bed is the neutral sunken well
 * with an ink2 glyph. The pair type stays so a caller can still name a bed and
 * an ink without reaching for raw colours.
 */
@Immutable
data class HubTone(val bg: Color, val ink: Color)

/**
 * The palette: three modes, one set of role names (Z13 §8.1/§8.2).
 *
 * Light is Apple cool grey (bg #F2F2F7, card #FFFFFF, ink #1C1C1E), dark is
 * #121214 / #1C1C1E, pure black is #000000 / #0B0B0D. The functional accent is
 * supplied by the chosen [ThemeColor] preset; surfaces, switches, semantic
 * colours and greys never follow it.
 */
@Immutable
data class StarveilPalette(
    /** True for the dark table. */
    val dark: Boolean,
    /** True for the OLED pure-black table. */
    val pureBlack: Boolean,
    /** The page. */
    val bg: Color,
    /** A card, a dialog, a menu, a sheet. Opaque by design. */
    val card: Color,
    /** A raised surface: the info sheet's base and floating controls. */
    val raised: Color,
    /** A well inside a card: the quiet recess a chart, icon bed or input sits in. */
    val sunken: Color,
    /** Primary text. */
    val ink: Color,
    /** Secondary text, icons, labels. */
    val ink2: Color,
    /** Tertiary ink: large text and icons only, never body copy. */
    val ink3: Color,
    /** A hairline rule between rows. */
    val line: Color,
    /** The outline of an unselected chip. */
    val chipB: Color,
    /** The functional accent, from the selected theme preset. */
    val accent: Color,
    /**
     * The solid accent fill: a chip, a selected pill, a filled radio dot.
     *
     * The light mode uses the theme colour itself; the dark and pure-black
     * modes use the same hue's deep value, so the ink that sits on it (see
     * [onAccent]) keeps at least 4.5:1. The bright variant stays the text
     * and mark colour ([accent]).
     */
    val accentSolid: Color,
    /** The ink that sits on a solid [accent] fill. */
    val onAccent: Color,
    /** The fill behind a selected row/pill: theme accent at a fixed 10%. */
    val selBg: Color,
    /** The text on [selBg]. */
    val selInk: Color,
    /** The trough of a segmented control. */
    val segBg: Color,
    /** Failure, as a dot, a line or text. */
    val err: Color,
    /** Healthy. */
    val ok: Color,
    /** Attention. */
    val warn: Color,
    /** The core's 1dp neutral border in this mode. */
    val ringBorder: Color,
    /** The core face material gradient, top to bottom. */
    val ringFaceTop: Color,
    val ringFaceMid: Color,
    val ringFaceBottom: Color,
    /** The core face's centre theme tint and bottom theme glow (single accent). */
    val ringFaceTint: Color,
    val ringFaceGlow: Color,
    /** Exit-tile status dot colours: connecting yellow, connected green. */
    val exitDotConnecting: Color,
    val exitDotConnected: Color,
    /**
     * A pale accent bed: a pressed or hovered row, a brand mark's plate.
     *
     * The same 10% of the theme accent as [selBg]; the two names stay apart
     * because they answer different questions (selected? or pressed?).
     */
    val accentSoft: Color,
    /** A switch, off: the trough (transparent — the off switch is an outline). */
    val swOff: Color,
    /** A switch, off: the outline and the hollow thumb's ring. */
    val swOut: Color,
    /** A switch, on: the soft-ink track. */
    val swOnTrack: Color,
    /** A switch, on: the thumb — white in light, ink in dark/pure black. */
    val swOnTh: Color,
    /** Page bloom: pink, blue, purple. Static, never animated. */
    val washPink: Color,
    val washBlue: Color,
    val washPurple: Color,
    /** The tint every shadow is drawn in. */
    val shadowTint: Color,
) {
    /** A hairline is one pixel at every density. */
    val hairlineWidth = 1f

    /** The health curve's fill. */
    val curveFillAlpha = 0.14f

    /** The three blooms, in paint order. */
    val washes: List<Color> get() = listOf(washPink, washBlue, washPurple)

}

/**
 * The only colour a shadow or a scrim may use.
 *
 * A cool neutral under the Apple-grey page, darker than the page itself. One
 * constant, so no call site can quietly reintroduce #000000.
 */
val CoolShadow = Color(0xFF1C1C1E)

/** Light table: Apple cool grey (§8.1). */
val LightPalette = StarveilPalette(
    dark = false,
    pureBlack = false,
    bg = Color(0xFFF2F2F7),
    card = Color(0xFFFFFFFF),
    raised = Color(0xFFFFFFFF),
    sunken = Color(0xFFE9E9EE),
    ink = Color(0xFF1C1C1E),
    ink2 = Color(0xFF636366),
    ink3 = Color(0xFF8E8E93),
    line = Color(0xFFD1D1D6),
    chipB = Color(0xFFC7C7CC),
    accent = Color(0xFF6B5B95),
    accentSolid = Color(0xFF6B5B95),
    onAccent = Color(0xFFFFFFFF),
    selBg = Color(0xFFF0EFF4),
    selInk = Color(0xFF6B5B95),
    segBg = Color(0xFFE9E9EE),
    err = Color(0xFFAD423A),
    ok = Color(0xFF367255),
    warn = Color(0xFF875F25),
    ringBorder = Color(0x1F1C1C1E),
    ringFaceTop = Color(0xFFFFFFFF),
    ringFaceMid = Color(0xFFF7F7FA),
    ringFaceBottom = Color(0xFFE8E8ED),
    ringFaceTint = Color(0x0F6B5B95),
    ringFaceGlow = Color(0x0F6B5B95),
    exitDotConnecting = Color(0xFFC99A4A),
    exitDotConnected = Color(0xFF4F8F6E),
    accentSoft = Color(0xFFF0EFF4),
    swOff = Color(0x00000000),
    swOut = Color(0xFF636366),
    swOnTrack = Color(0xFF39393A),
    swOnTh = Color(0xFFFFFFFF),
    washPink = Color(0x0DE85D9E),
    washBlue = Color(0x0A4285F4),
    washPurple = Color(0x097C6CF0),
    shadowTint = CoolShadow,
)

/** Dark table (§8.2): page #121214, card #1C1C1E, raised #2C2C2E. */
val DarkPalette = StarveilPalette(
    dark = true,
    pureBlack = false,
    bg = Color(0xFF121214),
    card = Color(0xFF1C1C1E),
    raised = Color(0xFF2C2C2E),
    sunken = Color(0xFF262628),
    ink = Color(0xFFF2F2F7),
    ink2 = Color(0xFFAEAEB2),
    ink3 = Color(0xFF8E8E93),
    line = Color(0x1AFFFFFF),
    chipB = Color(0xFF48484A),
    accent = Color(0xFFB3A6D9),
    accentSolid = Color(0xFF6B5B95),
    onAccent = Color(0xFFF2F2F7),
    selBg = Color(0xFF2B2A31),
    selInk = Color(0xFFB3A6D9),
    segBg = Color(0xFF2C2C2E),
    err = Color(0xFFE5A09A),
    ok = Color(0xFF9AC7AB),
    warn = Color(0xFFD9B07A),
    ringBorder = Color(0x24FFFFFF),
    ringFaceTop = Color(0xFF2C2C2E),
    ringFaceMid = Color(0xFF232325),
    ringFaceBottom = Color(0xFF1A1A1C),
    ringFaceTint = Color(0x14B3A6D9),
    ringFaceGlow = Color(0x14B3A6D9),
    exitDotConnecting = Color(0xFFC99A4A),
    exitDotConnected = Color(0xFF4F8F6E),
    accentSoft = Color(0xFF2B2A31),
    swOff = Color(0x00000000),
    swOut = Color(0xFFAEAEB2),
    swOnTrack = Color(0xFF5A5A5E),
    swOnTh = Color(0xFFF2F2F7),
    washPink = Color(0x12E85D9E),
    washBlue = Color(0x104285F4),
    washPurple = Color(0x127C6CF0),
    shadowTint = CoolShadow,
)

/** Pure black, for an OLED panel (§8.2). */
val PureBlackPalette = DarkPalette.copy(
    pureBlack = true,
    bg = Color(0xFF000000),
    card = Color(0xFF0B0B0D),
    raised = Color(0xFF1C1C1E),
    sunken = Color(0xFF161618),
    line = Color(0x1FFFFFFF),
    segBg = Color(0xFF1C1C1E),
    ringBorder = Color(0x29FFFFFF),
    ringFaceTop = Color(0xFF232326),
    ringFaceMid = Color(0xFF141416),
    ringFaceBottom = Color(0xFF070708),
)

/** Blend [over] onto [under] at [alpha]; returns an opaque colour. */
internal fun blendColors(over: Color, under: Color, alpha: Float): Color = Color(
    red = over.red * alpha + under.red * (1f - alpha),
    green = over.green * alpha + under.green * (1f - alpha),
    blue = over.blue * alpha + under.blue * (1f - alpha),
    alpha = 1f,
)

/** The five accent pairs, light and dark (§8.3). */
fun ThemeColor.accentColor(dark: Boolean): Color = when (this) {
    ThemeColor.INK_BLUE -> if (dark) Color(0xFF8FA3D9) else Color(0xFF4A5A8A)
    ThemeColor.MIST_PURPLE -> if (dark) Color(0xFFB3A6D9) else Color(0xFF6B5B95)
    ThemeColor.MOSS_GREEN -> if (dark) Color(0xFF9DB8A6) else Color(0xFF5A7263)
    ThemeColor.CLAY -> if (dark) Color(0xFFD9A08F) else Color(0xFF9A5B4F)
    ThemeColor.GRAPHITE -> if (dark) Color(0xFFAEAEB2) else Color(0xFF3A3A3C)
}

/** Applies one theme preset to the mode table: only the accent roles move. */
fun StarveilPalette.withTheme(theme: ThemeColor): StarveilPalette {
    val accent = theme.accentColor(dark)
    // The solid fill is always the deep value of the theme hue: the ink that
    // sits on it is white in the day and ink at night, and both clear 4.5:1.
    val solid = theme.accentColor(dark = false)
    val selected = blendColors(accent, card, 0.10f)
    val ringTint = accent.copy(alpha = if (dark) 0.08f else 0.06f)
    return copy(
        accent = accent,
        accentSolid = solid,
        onAccent = if (dark) ink else Color.White,
        selBg = selected,
        selInk = accent,
        accentSoft = blendColors(accent, card, 0.10f),
        ringFaceTint = ringTint,
        ringFaceGlow = ringTint,
        swOnTh = if (dark) ink else Color.White,
    )
}

/** The default palette. The theme always provides one explicitly. */
val GlassPalette = LightPalette
