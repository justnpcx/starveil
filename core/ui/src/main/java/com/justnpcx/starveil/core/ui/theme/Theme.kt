package com.justnpcx.starveil.core.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.appcompat.app.AppCompatDelegate
import com.justnpcx.starveil.core.model.ThemeColor
import com.justnpcx.starveil.core.ui.util.LocalAnimationsEnabled
import com.justnpcx.starveil.core.ui.util.LocalMotionScale
import com.justnpcx.starveil.core.ui.util.rememberMotionScale

/** The palette in force, as a CompositionLocal. */
val LocalStarveilPalette = staticCompositionLocalOf { LightPalette }

/** The brand gradient. Shared by both modes and never re-tinted. */
object StarveilBrand {
    val blue = Color(0xFF4A63E0)
    val violet = Color(0xFF7B4FD0)
    val pink = Color(0xFFC04FA8)

    val colors = listOf(blue, violet, pink)
    val stops = arrayOf(0f to blue, 0.5f to violet, 1f to pink)
}

/**
 * Every colour the app is allowed to use.
 *
 * Names are roles: `ink` is "primary text", `accent` is the current theme
 * preset's functional accent.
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
    val raised: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.raised
    val sunken: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.sunken
    val fieldBg: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.fieldBg
    val ink: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.ink
    val ink2: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.ink2
    val ink3: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.ink3
    val line: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.line
    val chipB: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.chipB
    val accent: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.accent
    val accentSolid: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.accentSolid
    val accentStrong: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.accentStrong
    val onAccent: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.onAccent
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
    val ringBorder: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.ringBorder
    val ringFaceTop: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.ringFaceTop
    val ringFaceMid: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.ringFaceMid
    val ringFaceBottom: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.ringFaceBottom
    val ringFaceTint: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.ringFaceTint
    val ringFaceGlow: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.ringFaceGlow
    val exitDotConnecting: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.exitDotConnecting
    val exitDotConnected: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.exitDotConnected
    val accentSoft: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.accentSoft
    val swOff: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.swOff
    val swOnTrack: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.swOnTrack
    val swOnTh: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.swOnTh
    val wash: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.wash
    val shadowTint: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.shadowTint
    val disabled: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.disabled
    val iconBedBg: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.iconBedBg
    val iconBedInk: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.iconBedInk
    val errInk: Color
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.errInk

    val curveFillAlpha: Float
        @Composable @ReadOnlyComposable get() = LocalStarveilPalette.current.curveFillAlpha
}

/**
 * Material's scheme, from one palette. Every role is written out so no stock
 * component falls back to Material's lavender baseline.
 */
private fun StarveilPalette.scheme(base: ColorScheme): ColorScheme = base.copy(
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
    scrim = shadowTint,
    inverseSurface = ink,
    inverseOnSurface = card,
    inversePrimary = accent,
    surfaceTint = Color.Transparent,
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

/**
 * The app's theme.
 *
 * [darkTheme] and [pureBlack] decide the mode; [themeColor] is the persisted
 * five-way accent preset (default mist purple). Surfaces and semantic colours
 * never follow the preset.
 */
@Composable
fun StarveilTheme(
    darkTheme: Boolean = false,
    pureBlack: Boolean = false,
    themeColor: ThemeColor = ThemeColor.DEFAULT,
    /** A corrected custom light colour; non-null overrides [themeColor]. */
    customThemeColor: Color? = null,
    content: @Composable () -> Unit,
) {
    val palette = remember(darkTheme, pureBlack, themeColor, customThemeColor) {
        val base = when {
            !darkTheme -> LightPalette
            pureBlack -> PureBlackPalette
            else -> DarkPalette
        }
        if (customThemeColor != null) base.withCustomTheme(customThemeColor) else base.withTheme(themeColor)
    }
    val scheme = remember(palette, darkTheme) {
        when {
            !darkTheme -> palette.scheme(lightColorScheme())
            else -> palette.scheme(darkColorScheme())
        }
    }
    val density = LocalDensity.current
    val motionScale = rememberMotionScale()
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val appLocales = AppCompatDelegate.getApplicationLocales()
    val localeTag = (if (!appLocales.isEmpty) appLocales[0]?.toLanguageTag() else null)
        ?: configuration.locales.takeIf { it.size() > 0 }?.get(0)?.toLanguageTag()
    val fonts = remember(localeTag) {
        StarveilFonts.activate(context, localeTag)
        StarveilFonts.current
    }
    CompositionLocalProvider(
        LocalAnimationsEnabled provides (motionScale > 0f),
        LocalMotionScale provides motionScale,
        LocalStarveilPalette provides palette,
        LocalDensity provides Density(
            density = density.density,
            fontScale = density.fontScale,
        ),
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = fonts.material,
            shapes = StarveilShapes.material,
            content = content,
        )
    }
}

/**
 * The radii the design uses, as tokens (Z13 §8.6).
 */
object StarveilShapes {

    /** A card: 20dp, hairline edge, no shadow. */
    val card = RoundedCornerShape(20.dp)

    /** A dialog: 20dp. */
    val dialog = RoundedCornerShape(20.dp)

    /** A sheet: top corners 28dp, square at the screen edge. */
    val sheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

    /** A dialog's text input / field: 12dp. */
    val field = RoundedCornerShape(12.dp)

    /** z71 D1/D2: every form input's resting face: 16dp corners. */
    val input = RoundedCornerShape(StarveilSpacing.inputFieldCorner)

    /** The search field: a capsule. */
    val search = RoundedCornerShape(percent = 50)

    /** A chip: a capsule. */
    val chip = RoundedCornerShape(percent = 50)

    /** A block inside a card: 20dp. */
    val block = RoundedCornerShape(20.dp)

    /** A bento tile: 20dp. */
    val tile = RoundedCornerShape(20.dp)

    /** An overflow menu: 14dp. */
    val menu = RoundedCornerShape(14.dp)

    /** A snackbar: 14dp. */
    val snackbar = RoundedCornerShape(14.dp)

    /** More-page icon bed: 9dp. */
    val hubIconBed = RoundedCornerShape(StarveilSpacing.hubIconBedCorner)

    /** SSH cards: 18dp (task book §设计律 line 44). */
    val sshCard = RoundedCornerShape(StarveilSpacing.sshCardCorner)

    /** SSH primary/secondary buttons: 16dp. */
    val sshButton = RoundedCornerShape(StarveilSpacing.sshButtonCorner)

    /** SSH dialogs: 24dp. */
    val sshDialog = RoundedCornerShape(StarveilSpacing.sshDialogCorner)

    /** SSH search box: 14dp. */
    val sshSearch = RoundedCornerShape(StarveilSpacing.sshSearchCorner)

    /** SSH route segmented control: container 14dp, selected thumb 11dp. */
    val sshSegmentContainer = RoundedCornerShape(StarveilSpacing.sshSegmentContainerCorner)
    val sshSegmentThumb = RoundedCornerShape(StarveilSpacing.sshSegmentThumbCorner)

    /** Material's slots, so a stock component lands on the same corners. */
    val material = androidx.compose.material3.Shapes(
        extraSmall = menu,
        small = field,
        medium = card,
        large = card,
        extraLarge = dialog,
    )
}
