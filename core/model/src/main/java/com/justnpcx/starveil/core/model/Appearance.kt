package com.justnpcx.starveil.core.model

/**
 * How the app chooses its light or dark palette.
 *
 * [SYSTEM] follows the device in real time; the other two pin one table. Stored
 * as a string, so a value written by a newer build degrades to [SYSTEM] rather
 * than crashing an older one.
 */
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK;

    companion object {
        fun fromStorage(value: String?): ThemeMode =
            entries.firstOrNull { it.name == value } ?: SYSTEM
    }
}

/**
 * How the node in force was chosen.
 *
 * [AUTO] means the picker may move the selection (on a drop, or on an explicit
 * "pick the best node"); [MANUAL] means it must not, until the user asks for
 * auto again. Persisted, so a restart keeps the promise the segmented control
 * made.
 */
enum class NodeSelectionMode {
    AUTO,
    MANUAL;

    companion object {
        fun fromStorage(value: String?): NodeSelectionMode =
            entries.firstOrNull { it.name == value } ?: AUTO
    }
}

/**
 * The five low-saturation theme accents (Z13 §8.3).
 *
 * Only the functional accent follows this choice: the ring's power glyph and
 * arcs, the dock's underline, selected rows/pills, the favourite star, links
 * and focus rings. Surfaces, switches, status colours and the greys never move.
 * Stored by name, so an unknown future value degrades to [MIST_PURPLE].
 */
enum class ThemeColor {
    INK_BLUE,
    MIST_PURPLE,
    MOSS_GREEN,
    CLAY,
    GRAPHITE;

    companion object {
        val DEFAULT = MIST_PURPLE

        fun fromStorage(value: String?): ThemeColor =
            entries.firstOrNull { it.name == value } ?: DEFAULT
    }
}

/** The stored theme selection when the user picked a custom colour. */
const val THEME_SELECTION_CUSTOM = "CUSTOM"

/**
 * Resolves the stored theme selection against the stored custom colour.
 *
 * A stored custom colour that is not a 6-digit hex value is corrupt: the app
 * must not crash or try to paint it. Both the selection and the colour fall
 * back to the default preset (mist purple), so the appearance section and the
 * painted theme agree on what is in force.
 */
fun resolveThemeSelection(
    selection: String?,
    legacyColor: String?,
    customRaw: String?,
): String {
    val customValid = ThemeRgb.parse(customRaw) != null
    return when {
        selection == THEME_SELECTION_CUSTOM && customValid -> THEME_SELECTION_CUSTOM
        selection == THEME_SELECTION_CUSTOM -> ThemeColor.DEFAULT.name
        selection != null && ThemeColor.entries.any { it.name == selection } -> selection
        legacyColor != null && ThemeColor.entries.any { it.name == legacyColor } -> legacyColor
        else -> ThemeColor.DEFAULT.name
    }
}

/** Resolves the preset colour in force; a corrupt custom selection falls back to the default. */
fun resolveThemeColor(
    selection: String?,
    legacyColor: String?,
    customRaw: String?,
): ThemeColor {
    if (selection == THEME_SELECTION_CUSTOM && ThemeRgb.parse(customRaw) == null) {
        return ThemeColor.DEFAULT
    }
    return ThemeColor.fromStorage(legacyColor)
}

/** Returns the stored custom colour only when it parses as a 6-digit hex colour. */
fun resolveCustomThemeColor(raw: String?): String? =
    ThemeRgb.parse(raw)?.toHex()
