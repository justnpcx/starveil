package com.justnpcx.starveil.core.ui.theme

import androidx.compose.runtime.Immutable
import com.justnpcx.starveil.core.model.AccentPreset
import androidx.compose.ui.graphics.Color

/**
 * A semantic pair for one hub row: the icon's bed and the glyph on it.
 *
 * Not brand gradient, and not a status colour: these four are a wayfinding
 * code, one hue per destination, and they exist in both modes.
 */
@Immutable
data class HubTone(val bg: Color, val ink: Color)

/**
 * The palette: two modes, one set of role names.
 *
 * The task book's token table is the only source of these values. A screen asks
 * for a role (`ink`, `card`, `selBg`) and never for a hex; the mode is decided
 * once, above the whole app.
 *
 * The old glass-era names are kept as aliases at the bottom of this file. They
 * are not a second palette: each one resolves to one of the roles above, so the
 * screens that still spell `surfaceGlass` cannot drift away from `card`.
 */
@Immutable
data class StarveilPalette(
    /** True for the dark table. */
    val dark: Boolean,
    /** The page. */
    val bg: Color,
    /** A card, a dialog, a menu, a sheet. Opaque by design. */
    val card: Color,
    /**
     * A block inside a card: the tinted well a gauge or a stat sits in.
     *
     * One step away from [card] in the direction the mode reads as "raised" —
     * lighter in the day, warmer-dark at night. It exists so a card can hold a
     * smaller object without drawing a second edge.
     */
    val raised: Color,
    /** A well inside a card: the quiet recess a chart or an input sits in. */
    val sunken: Color,
    /** Primary text. */
    val ink: Color,
    /** Secondary text, icons, labels. */
    val ink2: Color,
    /** A rule between rows. */
    val line: Color,
    /** The outline of an unselected chip. */
    val chipB: Color,
    /** The functional accent, safe as text. */
    val accent: Color,
    /** The fill behind a selected pill/segment. */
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
    /**
     * Standby: the ring's colour while nothing is connected.
     *
     * A state colour, so it never follows the accent preset — the same rule as
     * [ok], [err] and [warn]. Amber rather than grey because a grey ring reads
     * as switched off or unavailable, and this is the control's resting state,
     * ready for a tap. Deliberately not [warn]: warning is a fault, and its
     * hue is a different, darker amber in the day and a peach at night.
     *
     * The day value is one step deeper than the amber it was drawn with at
     * first (#D97706), because that one measured 2.79:1 against the page — a
     * ring is a graphic, and the bar is 3:1. At #C46A04 it is 3.40:1 on the
     * page and 3.88:1 on a card, and the night value was never close to the
     * line.
     */
    val standby: Color,
    /** The ring when nothing is connected. */
    val ringOff: Color,
    /** A brand mark's bed: the pale accent a link icon sits on. */
    val accentSoft: Color,
    /** The plus disc's face. The ring around it is the brand gradient. */
    val floatDisc: Color,
    /** A switch, off: the trough. */
    val swOff: Color,
    /** A switch, off: the outline and the thumb. */
    val swOut: Color,
    /** A switch, on: the thumb. */
    val swOnTh: Color,
    /** A switch, on: the check inside the thumb. */
    val swChk: Color,
    /** The hub's four entry tones, one per destination. */
    val hubScenes: HubTone,
    val hubLogs: HubTone,
    val hubDiagnostics: HubTone,
    val hubSettings: HubTone,
    /** The hub's about row: a bed for the star glyph. */
    val hubAboutBed: Color,
    /**
     * The hub's about row: the star's ink.
     *
     * The purple family, paired with [hubAboutBed] the same way the other hub
     * rows pair their tone: the mark is a destination icon here, not a brand
     * tile, so it follows the list's grammar instead of re-tinting the logo.
     */
    val hubAboutInk: Color,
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

    // ---- Legacy role names, each mapped to exactly one token above ----------

    /** @deprecated The card is opaque now; use [card]. */
    val surfaceGlass: Color get() = card

    /** @deprecated Inputs and wells use the segment trough; use [segBg]. */
    val surfaceThin: Color get() = segBg

    /** @deprecated Floating surfaces are cards; use [card]. */
    val surfaceSolid: Color get() = card

    /** @deprecated A card's edge is the line token; use [line]. */
    val glassBorder: Color get() = line

    /** @deprecated Use [line]. */
    val hairline: Color get() = line

    /** @deprecated Use [line]. */
    val divider: Color get() = line

    /** @deprecated Tertiary text is the secondary grade; use [ink2]. */
    val ink3: Color get() = ink2

    /** @deprecated Accent text is the accent; use [accent]. */
    val accentText: Color get() = accent

    /** @deprecated Failure text is the failure colour; use [err]. */
    val errText: Color get() = err

    /** @deprecated The idle ring is [ringOff]. */
    val ringIdle: Color get() = ringOff

    /** A selected row's wash, now the selected fill. */
    val accentWash: Color get() = selBg

    /** The page is flat; kept so old call sites still compile. */
    val bgTop: Color get() = bg
    val bgMid: Color get() = bg
    val bgBottom: Color get() = bg
}

/** The light table: warm porcelain rather than cool grey, so a white card reads as paper. */
val LightPalette = StarveilPalette(
    dark = false,
    bg = Color(0xFFF4F1EC),
    card = Color(0xFFFFFDFA),
    raised = Color(0xFFFBF8F3),
    sunken = Color(0xFFEFEAE2),
    ink = Color(0xFF1F1F1F),
    ink2 = Color(0xFF444746),
    line = Color(0xFFE3DED6),
    chipB = Color(0xFFB8B2A8),
    accent = Color(0xFF0B57D0),
    selBg = Color(0xFFDCE7FB),
    selInk = Color(0xFF0B57D0),
    segBg = Color(0xFFECE7E0),
    err = Color(0xFFB3261E),
    ok = Color(0xFF137333),
    warn = Color(0xFFAC4D00),
    standby = Color(0xFFC46A04),
    ringOff = Color(0xFFC4C7C5),
    accentSoft = Color(0xFFE9F0FE),
    floatDisc = Color(0xFFFFFFFF),
    swOff = Color(0xFFE9E5DE),
    swOut = Color(0xFF74716B),
    swOnTh = Color(0xFFFFFFFF),
    swChk = Color(0xFF0B57D0),
    hubScenes = HubTone(bg = Color(0xFFF0EBFA), ink = Color(0xFF6C4BD8)),
    hubLogs = HubTone(bg = Color(0xFFE9F0FE), ink = Color(0xFF0B57D0)),
    hubDiagnostics = HubTone(bg = Color(0xFFE4F3EC), ink = Color(0xFF137333)),
    hubSettings = HubTone(bg = Color(0xFFFDEEE2), ink = Color(0xFFD96C00)),
    hubAboutBed = Color(0xFFF1EFFD),
    hubAboutInk = Color(0xFF6C4BD8),
    washPink = Color(0x16E85D9E),
    washBlue = Color(0x124285F4),
    washPurple = Color(0x107C6CF0),
    shadowTint = Color(0xFF2B241C),
)

/** The dark table. Not pure black: the page is #121211, the card #1D1C1A. */
val DarkPalette = StarveilPalette(
    dark = true,
    bg = Color(0xFF121211),
    card = Color(0xFF1D1C1A),
    raised = Color(0xFF232220),
    sunken = Color(0xFF2A2825),
    ink = Color(0xFFE6E3DE),
    ink2 = Color(0xFFC7C3BC),
    line = Color(0xFF3B3833),
    chipB = Color(0xFF6B665E),
    accent = Color(0xFFA8C7FA),
    selBg = Color(0xFF14324F),
    selInk = Color(0xFFC2E7FF),
    segBg = Color(0xFF262421),
    err = Color(0xFFF2B8B5),
    ok = Color(0xFF81C995),
    // Measured 10.92:1 on bg / 9.71:1 on card, so the candidate stands.
    warn = Color(0xFFFFB59E),
    standby = Color(0xFFF2B544),
    ringOff = Color(0xFF5F6368),
    accentSoft = Color(0xFF262E3A),
    floatDisc = Color(0xFF232220),
    swOff = Color(0xFF35322E),
    swOut = Color(0xFF8E8A83),
    swOnTh = Color(0xFF0B57D0),
    swChk = Color(0xFFD3E3FD),
    hubScenes = HubTone(bg = Color(0xFF2C2440), ink = Color(0xFFB79CFF)),
    hubLogs = HubTone(bg = Color(0xFF22344D), ink = Color(0xFF8AB4F8)),
    hubDiagnostics = HubTone(bg = Color(0xFF1E3328), ink = Color(0xFF81C995)),
    hubSettings = HubTone(bg = Color(0xFF3A2A1A), ink = Color(0xFFF0A35E)),
    hubAboutBed = Color(0xFF2A2440),
    hubAboutInk = Color(0xFFB79CFF),
    washPink = Color(0x18E85D9E),
    washBlue = Color(0x184285F4),
    washPurple = Color(0x1C7C6CF0),
    shadowTint = Color(0xFF000000),
)

/** The default palette. The theme always provides one explicitly. */
val GlassPalette = LightPalette

/**
 * The three colours a preset remaps, and nothing else.
 *
 * Everything a preset is allowed to touch lives in this one value, which is
 * what keeps the promise that the brand gradient, the icon and the semantic
 * colours do not follow the setting.
 */
@Immutable
data class AccentTone(
    val accent: Color,
    val selBg: Color,
    val selInk: Color,
)

/** Light and dark tones, per preset. Values from the task book's TOK-1 table. */
private val PRESET_TONES: Map<AccentPreset, Pair<AccentTone, AccentTone>> = mapOf(
    AccentPreset.STAR_BLUE to (
        AccentTone(Color(0xFF0B57D0), Color(0xFFD3E3FD), Color(0xFF0B57D0)) to
            AccentTone(Color(0xFFA8C7FA), Color(0xFF004A77), Color(0xFFC2E7FF))
        ),
    AccentPreset.VIOLET to (
        AccentTone(Color(0xFF6C4BD8), Color(0xFFE9E2FF), Color(0xFF4A2FA0)) to
            AccentTone(Color(0xFFCDBDFF), Color(0xFF3A2A6E), Color(0xFFE4DAFF))
        ),
    AccentPreset.PINE to (
        AccentTone(Color(0xFF1E7A3C), Color(0xFFD3F0DB), Color(0xFF14532A)) to
            AccentTone(Color(0xFF8FD6A4), Color(0xFF0E3D22), Color(0xFFC9F2D6))
        ),
    AccentPreset.AMBER to (
        AccentTone(Color(0xFFA64B00), Color(0xFFFFE3C2), Color(0xFF8F4200)) to
            AccentTone(Color(0xFFFFB77A), Color(0xFF4A2A08), Color(0xFFFFDDBD))
        ),
)

/**
 * The palette for a mode and a preset: the base table with its accent family
 * swapped.
 *
 * [dynamicTone] is the resolved Material dynamic colour, when the platform
 * offers one. It only matters for [AccentPreset.SYSTEM_DYNAMIC]; every other
 * preset ignores it, which is what keeps this a pure function of its arguments
 * — the caller does the platform lookup, this decides what to do with it. A
 * null dynamic tone on SYSTEM_DYNAMIC falls back to the default preset rather
 * than to a half-themed palette.
 */
fun paletteFor(
    dark: Boolean,
    preset: AccentPreset,
    dynamicTone: AccentTone? = null,
): StarveilPalette {
    val base = if (dark) DarkPalette else LightPalette
    val tone = toneFor(dark, preset, dynamicTone)
    return base.copy(accent = tone.accent, selBg = tone.selBg, selInk = tone.selInk)
}

/** The tone a preset uses in a mode, for the settings page's swatches. */
fun accentToneFor(
    dark: Boolean,
    preset: AccentPreset,
    dynamicTone: AccentTone? = null,
): AccentTone = toneFor(dark, preset, dynamicTone)

/**
 * The three colours a preset remaps.
 *
 * SYSTEM_DYNAMIC is the one preset whose tone is not in the table: it comes
 * from the wallpaper, and when the platform cannot supply one the default
 * preset stands in.
 */
private fun toneFor(dark: Boolean, preset: AccentPreset, dynamicTone: AccentTone?): AccentTone {
    if (preset == AccentPreset.SYSTEM_DYNAMIC) {
        return dynamicTone ?: fallbackTone(dark)
    }
    // A preset the table no longer carries — TEAL, retired in 0.9.25 — must
    // not throw: a stored value, or a stray reference, falls back to the
    // default exactly as fromStorage does.
    val tones = PRESET_TONES[preset] ?: return fallbackTone(dark)
    return if (dark) tones.second else tones.first
}

private fun fallbackTone(dark: Boolean): AccentTone =
    PRESET_TONES.getValue(AccentPreset.STAR_BLUE).let { if (dark) it.second else it.first }
