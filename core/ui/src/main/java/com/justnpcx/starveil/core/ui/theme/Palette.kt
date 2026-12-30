package com.justnpcx.starveil.core.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.justnpcx.starveil.core.model.ThemeColor
import com.justnpcx.starveil.core.model.ThemeRgb
import com.justnpcx.starveil.core.model.correctThemeColor
import com.justnpcx.starveil.core.model.darkTierColor
import com.justnpcx.starveil.core.model.mix
import com.justnpcx.starveil.core.model.selInkFor
import kotlin.math.roundToInt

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
 * supplied by the chosen [ThemeColor] preset (or the custom corrected colour);
 * surfaces, semantic colours and greys never follow it.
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
    /** A form/search field's resting fill: #E9E9EA light, #2C2C2E dark, #1C1C1E pure black. */
    val fieldBg: Color,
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
    /** The functional accent, from the selected theme colour (bright tier in the dark). */
    val accent: Color,
    /**
     * The solid accent fill: a chip, a filled radio dot, the on-switch track.
     * Always the light deep value (custom: corrected value), never a bright
     * dark variant.
     */
    val accentSolid: Color,
    /** The ink that sits on a solid [accentSolid] fill: always white. */
    val onAccent: Color,
    /**
     * The solid fill for selected/filled controls that carry white small text
     * (chips, dialog confirms, tabs, tiles): the pinned deep value of the theme
     * hue, never brightened in the dark tables. Presets use the selInk tier; a
     * custom theme uses its corrected light colour.
     */
    val accentStrong: Color,
    /** The fill behind a selected row/pill: theme colour at a fixed 10%. */
    val selBg: Color,
    /** The text on [selBg], pinned per theme to clear 4.5:1. */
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
     * The same 10% of the theme colour as [selBg]; the two names stay apart
     * because they answer different questions (selected? or pressed?).
     */
    val accentSoft: Color,
    /** A switch, off: the solid grey track. */
    val swOff: Color,
    /** A switch, on: the track — always [accentSolid]. */
    val swOnTrack: Color,
    /** A switch, on: the thumb — always white. */
    val swOnTh: Color,
    /** The home page's single theme-colour bloom (alpha 5% light / 7% dark). */
    val wash: Color,
    /** The tint every shadow is drawn in. */
    val shadowTint: Color,
    /**
     * A1 disabled ink/graphic: still visible (>=3:1 on page and card) but
     * clearly quieter than ink2. Declared as the disabled role in ContrastTest.
     */
    val disabled: Color,
    /** More-page icon bed: #E9E9EA light, #3A3A3C dark/pure black. */
    val iconBedBg: Color,
    /** Ink on the icon bed and SSH group headers: #636366 light, #AEAEB2 dark/pure black. */
    val iconBedInk: Color,
    /** SSH field/status error ink: #B3261E light, #FF9D94 dark/pure black. */
    val errInk: Color,
) {
    /** A hairline is one pixel at every density. */
    val hairlineWidth = 1f

    /** The health curve's fill. */
    val curveFillAlpha = 0.14f
}

/**
 * The only colour a shadow or a scrim may use.
 *
 * A cool neutral under the Apple-grey page, darker than the page itself. One
 * constant, so no call site can quietly reintroduce #000000.
 */
val CoolShadow = PaletteHex.hexFF1C1C1E

/** z71 A1: the pressed wash behind a control-row phrase (ink at 8%). */
const val PressWashAlpha = 0.08f

/** Light table: Apple cool grey (§8.1). */
val LightPalette = StarveilPalette(
    dark = false,
    pureBlack = false,
    bg = PaletteHex.hexFFF2F2F7,
    card = PaletteHex.hexFFFFFFFF,
    raised = PaletteHex.hexFFFFFFFF,
    sunken = PaletteHex.hexFFE9E9EE,
    fieldBg = PaletteHex.hexFFE9E9EA,
    ink = PaletteHex.hexFF1C1C1E,
    ink2 = PaletteHex.hexFF636366,
    ink3 = PaletteHex.hexFF8E8E93,
    line = Color(0xFFD1D1D6),
    chipB = PaletteHex.hexFFC7C7CC,
    accent = PaletteHex.hexFF7868A4,
    accentSolid = PaletteHex.hexFF7868A4,
    accentStrong = PaletteHex.hexFF74659F,
    onAccent = PaletteHex.hexFFFFFFFF,
    selBg = PaletteHex.hexFFF2F0F6,
    selInk = PaletteHex.hexFF74659F,
    segBg = PaletteHex.hexFFE9E9EE,
    err = Color(0xFFAD423A),
    ok = Color(0xFF367255),
    warn = Color(0xFF875F25),
    ringBorder = Color(0x1F1C1C1E),
    ringFaceTop = PaletteHex.hexFFFFFFFF,
    ringFaceMid = Color(0xFFF7F7FA),
    ringFaceBottom = Color(0xFFE8E8ED),
    ringFaceTint = PaletteHex.hex0F7868A4,
    ringFaceGlow = PaletteHex.hex0F7868A4,
    exitDotConnecting = PaletteHex.hexFFC99A4A,
    exitDotConnected = PaletteHex.hexFF4F8F6E,
    accentSoft = PaletteHex.hexFFF2F0F6,
    swOff = PaletteHex.hexFFE9E9EA,
    swOnTrack = PaletteHex.hexFF7868A4,
    swOnTh = PaletteHex.hexFFFFFFFF,
    wash = Color(0x0D7868A4),
    shadowTint = CoolShadow,
    disabled = Color(0xFF7A7A80),
    iconBedBg = PaletteHex.hexFFE9E9EA,
    iconBedInk = PaletteHex.hexFF636366,
    errInk = PaletteHex.hexFFB3261E,
)

/** Dark table (§8.2): page #121214, card #1C1C1E, raised #2C2C2E. */
val DarkPalette = StarveilPalette(
    dark = true,
    pureBlack = false,
    bg = Color(0xFF121214),
    card = PaletteHex.hexFF1C1C1E,
    raised = PaletteHex.hexFF2C2C2E,
    sunken = Color(0xFF262628),
    fieldBg = PaletteHex.hexFF2C2C2E,
    ink = PaletteHex.hexFFFFFFFF,
    ink2 = Color(0xFFA7A7AD),
    ink3 = PaletteHex.hexFF8E8E93,
    line = Color(0x1AFFFFFF),
    chipB = Color(0xFF48484A),
    accent = PaletteHex.hexFFAEA4C8,
    accentSolid = PaletteHex.hexFF7868A4,
    accentStrong = PaletteHex.hexFF74659F,
    onAccent = PaletteHex.hexFFFFFFFF,
    selBg = PaletteHex.hexFF2B2A2F,
    selInk = PaletteHex.hexFFAEA4C8,
    segBg = PaletteHex.hexFF2C2C2E,
    err = Color(0xFFE5A09A),
    ok = Color(0xFF9AC7AB),
    warn = Color(0xFFD9B07A),
    ringBorder = Color(0x24FFFFFF),
    ringFaceTop = PaletteHex.hexFF2C2C2E,
    ringFaceMid = Color(0xFF232325),
    ringFaceBottom = Color(0xFF1A1A1C),
    ringFaceTint = PaletteHex.hex14AEA4C8,
    ringFaceGlow = PaletteHex.hex14AEA4C8,
    exitDotConnecting = PaletteHex.hexFFC99A4A,
    exitDotConnected = PaletteHex.hexFF4F8F6E,
    accentSoft = PaletteHex.hexFF2B2A2F,
    swOff = Color(0xFF39393D),
    swOnTrack = PaletteHex.hexFF7868A4,
    swOnTh = PaletteHex.hexFFFFFFFF,
    wash = Color(0x12AEA4C8),
    shadowTint = CoolShadow,
    disabled = PaletteHex.hexFF8E8E93,
    iconBedBg = PaletteHex.hexFF3A3A3C,
    iconBedInk = PaletteHex.hexFFAEAEB2,
    errInk = PaletteHex.hexFFFF9D94,
)

/** Pure black, for an OLED panel (§8.2). */
val PureBlackPalette = DarkPalette.copy(
    pureBlack = true,
    bg = PaletteHex.hexFF000000,
    card = Color(0xFF0B0B0D),
    raised = PaletteHex.hexFF1C1C1E,
    sunken = Color(0xFF161618),
    fieldBg = PaletteHex.hexFF1C1C1E,
    line = Color(0x1FFFFFFF),
    segBg = PaletteHex.hexFF1C1C1E,
    ringBorder = Color(0x29FFFFFF),
    ringFaceTop = Color(0xFF232326),
    ringFaceMid = Color(0xFF141416),
    ringFaceBottom = Color(0xFF070708),
)

/** Blend [over] onto [under] at [alpha]; returns an opaque colour. */
internal fun blendColors(over: Color, under: Color, alpha: Float): Color {
    // Pre-mixed tokens are pinned as 8-bit hex values (v3 T12 table). Blend in
    // 8-bit channel space and round half-to-even so ties like 240.5 land on
    // the pinned table value instead of drifting by one on float rounding.
    fun blend(o: Float, u: Float): Float {
        val oc = (o * 255f).roundToInt().coerceIn(0, 255)
        val uc = (u * 255f).roundToInt().coerceIn(0, 255)
        val mixed = Math.rint((oc * alpha + uc * (1f - alpha)).toDouble()).toInt().coerceIn(0, 255)
        return mixed / 255f
    }
    return Color(
        red = blend(over.red, under.red),
        green = blend(over.green, under.green),
        blue = blend(over.blue, under.blue),
        alpha = 1f,
    )
}

/** The five accent pairs: light values and the white-mixed 40% dark tier. */
fun ThemeColor.accentColor(dark: Boolean): Color {
    val light = when (this) {
        ThemeColor.INK_BLUE -> PaletteHex.hexFF4E6E94
        ThemeColor.MIST_PURPLE -> PaletteHex.hexFF7868A4
        ThemeColor.MOSS_GREEN -> Color(0xFF5F8158)
        ThemeColor.CLAY -> Color(0xFFA16B4F)
        ThemeColor.GRAPHITE -> PaletteHex.hexFF58585F
    }
    if (!dark) return light
    return light.toThemeRgb().let { darkTierColor(it).toColor() }
}

/** The pinned selInk tier for each preset (contrast on the 10% selBg over white). */
fun ThemeColor.selInkColor(): Color = when (this) {
    ThemeColor.INK_BLUE -> PaletteHex.hexFF4E6E94
    ThemeColor.MIST_PURPLE -> PaletteHex.hexFF74659F
    ThemeColor.MOSS_GREEN -> Color(0xFF567550)
    ThemeColor.CLAY -> Color(0xFF946249)
    ThemeColor.GRAPHITE -> PaletteHex.hexFF58585F
}

/** Applies one theme preset to the mode table: only the accent roles move. */
fun StarveilPalette.withTheme(theme: ThemeColor): StarveilPalette {
    val accent = theme.accentColor(dark)
    // The solid fill is always the deep (light) value of the theme hue.
    val solid = theme.accentColor(dark = false)
    // selBg is an opaque pre-mix: theme 10% over white in the light table and
    // dark tier 10% over the dark card (#1C1C1E) in both dark tables — the
    // pure-black mode keeps #1C1C1E as the base, never its #0B0B0D card.
    val selBase = if (dark) PaletteHex.hexFF1C1C1E else PaletteHex.hexFFFFFFFF
    val selected = blendColors(accent, selBase, 0.10f)
    val ringTint = accent.copy(alpha = if (dark) 0.08f else 0.06f)
    return copy(
        accent = accent,
        accentSolid = solid,
        accentStrong = theme.selInkColor(),
        onAccent = PaletteHex.hexFFFFFFFF,
        selBg = selected,
        selInk = if (dark) accent else theme.selInkColor(),
        accentSoft = selected,
        ringFaceTint = ringTint,
        ringFaceGlow = ringTint,
        swOnTrack = solid,
        swOnTh = PaletteHex.hexFFFFFFFF,
        wash = accent.copy(alpha = if (dark) 0.07f else 0.05f),
    )
}

/** Applies a custom corrected light colour to the mode table. */
fun StarveilPalette.withCustomTheme(correctedLight: Color): StarveilPalette {
    val lightRgb = correctThemeColor(correctedLight.toThemeRgb())
    val darkRgb = darkTierColor(lightRgb)
    val accent = if (dark) darkRgb.toColor() else lightRgb.toColor()
    val solid = lightRgb.toColor()
    val selBase = if (dark) PaletteHex.hexFF1C1C1E else PaletteHex.hexFFFFFFFF
    val selected = blendColors(accent, selBase, 0.10f)
    val ringTint = accent.copy(alpha = if (dark) 0.08f else 0.06f)
    val selBgLightRgb = mix(lightRgb, ThemeRgb(255, 255, 255), 0.10)
    return copy(
        accent = accent,
        accentSolid = solid,
        accentStrong = solid,
        onAccent = PaletteHex.hexFFFFFFFF,
        selBg = selected,
        selInk = if (dark) accent else selInkFor(lightRgb).toColor(),
        accentSoft = selected,
        ringFaceTint = ringTint,
        ringFaceGlow = ringTint,
        swOnTrack = solid,
        swOnTh = PaletteHex.hexFFFFFFFF,
        wash = accent.copy(alpha = if (dark) 0.07f else 0.05f),
    )
}

/** Converts between Compose colours and the pure RGB math used for correction. */
fun Color.toThemeRgb(): ThemeRgb = ThemeRgb(
    r = (red * 255f).roundToInt().coerceIn(0, 255),
    g = (green * 255f).roundToInt().coerceIn(0, 255),
    b = (blue * 255f).roundToInt().coerceIn(0, 255),
)

fun ThemeRgb.toColor(): Color = Color(r / 255f, g / 255f, b / 255f, 1f)

/** The default palette. The theme always provides one explicitly. */
val GlassPalette = LightPalette
