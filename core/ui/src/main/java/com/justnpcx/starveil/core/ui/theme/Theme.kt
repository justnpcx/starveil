package com.justnpcx.starveil.core.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.justnpcx.starveil.core.ui.util.LocalAnimationsEnabled
import com.justnpcx.starveil.core.ui.util.rememberAnimationsEnabled

/** The palette in force, as a CompositionLocal. */
val LocalStarveilPalette = staticCompositionLocalOf { LightPalette }

/** The brand gradient. Shared by both modes and never re-tinted. */
object StarveilBrand {
    // O final prototype brand gradient: three stops.
    val blue = Color(0xFF4A63E0)
    val violet = Color(0xFF7B4FD0)
    val pink = Color(0xFFC04FA8)

    val colors = listOf(blue, violet, pink)
    val stops = arrayOf(0f to blue, 0.5f to violet, 1f to pink)
}

/**
 * Every colour the app is allowed to use.
 *
 * Names are roles: `ink` is "primary text", not "the colour #1F1F1F".
 */
object StarveilColors {
    /** True in the dark table. Components branch on this only for shadows. */
    val isDark: Boolean
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.dark
    /** True in the OLED pure-black table. */
    val isPureBlack: Boolean
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.pureBlack

    val bg: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.bg
    val card: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.card
    /** A block inside a card. */
    val raised: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.raised
    /** A well inside a card. */
    val sunken: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.sunken
    val ink: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.ink
    val ink2: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.ink2
    val line: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.line
    val chipB: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.chipB
    val accent: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.accent
    /**
     * The ink that sits on a solid [accent] fill.
     *
     * White in the day, the deep navy the scheme already uses in the night:
     * every preset's accent is light in the dark table, so a dark ink is the
     * only one that can carry it.
     */
    val onAccent: Color
        @Composable @ReadOnlyComposable get() = if (isDark) Color(0xFF00325B) else Color.White
    val selBg: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.selBg
    val selInk: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.selInk
    val segBg: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.segBg
    val err: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.err
    val ok: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.ok
    val warn: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.warn
    val standby: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.standby
    val ringOff: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.ringOff
    val ringTrack: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.ringTrack
    val ringPower: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.ringPower
    val ringBorder: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.ringBorder
    val ringEdgeHighlight: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.ringEdgeHighlight
    val ringFaceTop: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.ringFaceTop
    val ringFaceMid: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.ringFaceMid
    val ringFaceBottom: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.ringFaceBottom
    val ringBrandTint: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.ringBrandTint
    val ringPinkGlow: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.ringPinkGlow
    val exitDotConnecting: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.exitDotConnecting
    val exitDotConnected: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.exitDotConnected
    val accentSoft: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.accentSoft
    val swOff: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.swOff
    val swOut: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.swOut
    val swOnTh: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.swOnTh
    val swChk: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.swChk
    val hubScenes: HubTone
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.hubScenes
    val hubLogs: HubTone
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.hubLogs
    val hubDiagnostics: HubTone
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.hubDiagnostics
    val hubSettings: HubTone
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.hubSettings
    val hubAboutBed: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.hubAboutBed
    val hubAboutInk: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.hubAboutInk
    val washes: List<Color>
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.washes
    val shadowTint: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.shadowTint

    // ---- Legacy names, each one an alias of a role above -------------------

    val surfaceGlass: Color
        @Composable @ReadOnlyComposable get() = card
    val surfaceThin: Color
        @Composable @ReadOnlyComposable get() = segBg
    val surfaceSolid: Color
        @Composable @ReadOnlyComposable get() = card
    val glassBorder: Color
        @Composable @ReadOnlyComposable get() = line
    val hairline: Color
        @Composable @ReadOnlyComposable get() = line
    val divider: Color
        @Composable @ReadOnlyComposable get() = line
    val accentText: Color
        @Composable @ReadOnlyComposable get() = accent
    val errText: Color
        @Composable @ReadOnlyComposable get() = err
    val ringIdle: Color
        @Composable @ReadOnlyComposable get() = ringOff
    val accentWash: Color
        @Composable @ReadOnlyComposable get() = selBg
    val curveFillAlpha: Float
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.curveFillAlpha
    val bgTop: Color
        @Composable @ReadOnlyComposable get() = bg
    val bgMid: Color
        @Composable @ReadOnlyComposable get() = bg
    val bgBottom: Color
        @Composable @ReadOnlyComposable get() = bg
}

/**
 * Material's scheme, from one palette.
 *
 * Every role in the task book's §9.1 list is written out, including the three
 * tonal containers that used to fall back to Material's lavender baseline.
 * There is no "leave it to the default" here: a role that is not listed is a
 * role a future component can paint purple.
 */
private fun StarveilPalette.scheme(base: ColorScheme): ColorScheme {
    val onAccent = if (dark) Color(0xFF00325B) else Color.White
    return base.copy(
        primary = accent,
        onPrimary = onAccent,
        primaryContainer = selBg,
        onPrimaryContainer = selInk,
        secondary = accent,
        onSecondary = onAccent,
        secondaryContainer = selBg,
        onSecondaryContainer = selInk,
        tertiary = accent,
        onTertiary = onAccent,
        tertiaryContainer = selBg,
        onTertiaryContainer = selInk,
        background = bg,
        onBackground = ink,
        surface = card,
        onSurface = ink,
        surfaceVariant = segBg,
        onSurfaceVariant = ink2,
        surfaceContainerLowest = card,
        surfaceContainerLow = card,
        surfaceContainer = card,
        surfaceContainerHigh = card,
        surfaceContainerHighest = card,
        surfaceBright = card,
        surfaceDim = bg,
        outline = chipB,
        outlineVariant = line,
        error = err,
        onError = if (dark) Color(0xFF3B0907) else Color.White,
        errorContainer = card,
        onErrorContainer = err,
        // Warm black, like every shadow: pure black is banned on this page.
        scrim = WarmShadow,
        inverseSurface = ink,
        inverseOnSurface = card,
        inversePrimary = accent,
        // A raised surface is a shadow, never a tint.
        surfaceTint = Color.Transparent,
        // The fixed roles are containers under another name; unset they fall
        // back to the baseline scheme.
        primaryFixed = selBg,
        primaryFixedDim = selBg,
        onPrimaryFixed = selInk,
        onPrimaryFixedVariant = selInk,
        secondaryFixed = selBg,
        secondaryFixedDim = selBg,
        onSecondaryFixed = selInk,
        onSecondaryFixedVariant = selInk,
        tertiaryFixed = selBg,
        tertiaryFixedDim = selBg,
        onTertiaryFixed = selInk,
        onTertiaryFixedVariant = selInk,
    )
}

internal val LightScheme = LightPalette.scheme(lightColorScheme())
internal val DarkScheme = DarkPalette.scheme(darkColorScheme())
internal val PureBlackScheme = PureBlackPalette.scheme(darkColorScheme())

/**
 * The app's theme.
 *
 * [darkTheme] is decided once, in :app, from the persisted appearance choice.
 * No screen asks which mode it is in; it reads the same roles either way.
 */
@Composable
fun StarveilTheme(
    darkTheme: Boolean = false,
    /** OLED: the dark table with a true-black page. Ignored in the day table. */
    pureBlack: Boolean = false,
    content: @Composable () -> Unit,
) {
    // One accent: the star blue. The five presets (and Material You) are gone,
    // so the palette is a constant of the mode and needs no memoisation.
    val palette = when {
        !darkTheme -> LightPalette
        pureBlack -> PureBlackPalette
        else -> DarkPalette
    }
    val scheme = when {
        !darkTheme -> LightScheme
        pureBlack -> PureBlackScheme
        else -> DarkScheme
    }
    // The type scale is fixed in sp, so the size setting is applied where sp is
    // resolved rather than by rewriting every token: one multiplier here moves
    // every label, heading and number in the app by the same factor.
    val density = LocalDensity.current
    val animations = rememberAnimationsEnabled()
    CompositionLocalProvider(
        LocalAnimationsEnabled provides animations,
        LocalStarveilPalette provides palette,
        LocalDensity provides Density(
            density = density.density,
            fontScale = density.fontScale,
        ),
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = StarveilTypography,
            shapes = StarveilShapes.material,
            content = content,
        )
    }
}

/**
 * The radii the design uses, as tokens.
 */
object StarveilShapes {

    /** A card. Large and continuous-feeling, so a card reads as a slab, not a box. */
    val card = RoundedCornerShape(28.dp)

    /** A dialog. */
    val dialog = RoundedCornerShape(34.dp)

    /** A sheet: rounded at the top, square where it meets the screen edge. */
    val sheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

    /** A dialog's text input. */
    val field = RoundedCornerShape(14.dp)

    /** The search field: a capsule. */
    val search = RoundedCornerShape(percent = 50)

    /** A chip: a capsule. */
    val chip = RoundedCornerShape(percent = 50)

    /** A block inside a card. */
    val block = RoundedCornerShape(20.dp)

    /** A bento tile on the home page: a card, one step tighter than [card]. */
    val tile = RoundedCornerShape(24.dp)

    /** Material's slots, so a stock component lands on the same corners. */
    val material = androidx.compose.material3.Shapes(
        extraSmall = RoundedCornerShape(10.dp),
        small = field,
        medium = card,
        large = card,
        extraLarge = dialog,
    )
}
