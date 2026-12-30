package com.justnpcx.starveil.core.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Terminal palette (C segment): three complete schemes (dark / pure black /
 * light). The terminal page, its settings page, sheets, menus and key bar all
 * read these roles so a scheme change moves every app-owned surface at once.
 * The system IME window is owned by the input method and never follows this.
 */
@Immutable
data class TerminalColors(
    val key: String,
    val dark: Boolean,
    val pageBg: Color,
    val topBarBg: Color,
    val keyBarBg: Color,
    val terminalBg: Color,
    val card: Color,
    val raised: Color,
    val fg: Color,
    val terminalInk: Color,
    val secondary: Color,
    val divider: Color,
    val ok: Color,
    val warn: Color,
    val err: Color,
    val muted: Color,
    val prompt: Color,
    val accent: Color,
    val accentSolid: Color,
    val accentStrong: Color,
    val onAccent: Color,
    val selectionBg: Color,
    val selectionFg: Color,
    val composeOverlayBg: Color,
    val composeOverlayText: Color,
    val ctrlCBg: Color,
    val ctrlCFg: Color,
    val keyBg: Color,
    val keyFg: Color,
    val keyBorder: Color,
    val keyArmedBg: Color,
    val keyArmedFg: Color,
    val keyLockedBorder: Color,
    val keySecondBadge: Color,
    val keyPressedBg: Color,
    val ansi: List<Color>,
)

/** ANSI 16-colour low-saturation sets; 256/truecolour pass through termlib. */
private val AnsiDark = listOf(
    Color(0xFF3B3B42), Color(0xFFD08770), PaletteHex.hexFFA3BE8C, PaletteHex.hexFFE5C07B,
    Color(0xFF81A1C1), Color(0xFFB48EAD), Color(0xFF88C0D0), Color(0xFFD8DEE9),
    Color(0xFF6B6B75), PaletteHex.hexFFFF9D94, Color(0xFFB8D49F), Color(0xFFF0D08F),
    Color(0xFF9DB8D6), Color(0xFFCDA6C4), Color(0xFFA3D6E3), PaletteHex.hexFFF2F2F7,
)

private val AnsiLight = listOf(
    PaletteHex.hexFF1C1C1E, PaletteHex.hexFFB3261E, PaletteHex.hexFF2F7D32, PaletteHex.hexFF9A5206,
    Color(0xFF2B5C9E), Color(0xFF8A3D8A), Color(0xFF1F6F78), PaletteHex.hexFFD9D9DE,
    PaletteHex.hexFF636366, Color(0xFFC23B32), Color(0xFF3C8A3E), Color(0xFFA8610A),
    Color(0xFF3A6DB5), Color(0xFFA04CA0), Color(0xFF2A808A), PaletteHex.hexFFF2F2F7,
)

private val DarkTerminal = TerminalColors(
    key = "dark",
    dark = true,
    pageBg = PaletteHex.hexFF1C1C1E,
    topBarBg = PaletteHex.hexFF1C1C1E,
    keyBarBg = PaletteHex.hexFF1C1C1E,
    terminalBg = Color(0xFF101014),
    card = PaletteHex.hexFF2C2C2E,
    raised = PaletteHex.hexFF2C2C2E,
    fg = PaletteHex.hexFFF2F2F7,
    terminalInk = Color(0xFFE6E6E6),
    secondary = PaletteHex.hexFFAEAEB2,
    divider = Color(0xFF26262E),
    ok = PaletteHex.hexFFA3BE8C,
    warn = PaletteHex.hexFFE5C07B,
    err = PaletteHex.hexFFFF9D94,
    muted = Color(0xFF9A9AA3),
    prompt = DarkPalette.accent,
    accent = DarkPalette.accent,
    accentSolid = DarkPalette.accentSolid,
    accentStrong = DarkPalette.accentStrong,
    onAccent = DarkPalette.onAccent,
    selectionBg = DarkPalette.accent.copy(alpha = TerminalAlphas.selection),
    selectionFg = PaletteHex.hexFFF2F2F7,
    composeOverlayBg = DarkPalette.accentSolid,
    composeOverlayText = DarkPalette.onAccent,
    ctrlCBg = Color(0xFF3D1A18),
    ctrlCFg = Color(0xFFFFB4AB),
    keyBg = PaletteHex.hexFF2C2C2E,
    keyFg = PaletteHex.hexFFF2F2F7,
    keyBorder = PaletteHex.hexFF3A3A3C,
    keyArmedBg = DarkPalette.accentStrong,
    keyArmedFg = DarkPalette.onAccent,
    keyLockedBorder = PaletteHex.hexFFF2F2F7,
    keySecondBadge = PaletteHex.hexFFAEAEB2,
    keyPressedBg = PaletteHex.hexFF3A3A3C,
    ansi = AnsiDark,
)

private val PureBlackTerminal = DarkTerminal.copy(
    key = "pureblack",
    pageBg = PaletteHex.hexFF000000,
    topBarBg = PaletteHex.hexFF000000,
    keyBarBg = Color(0xFF0A0A0C),
    terminalBg = PaletteHex.hexFF000000,
    card = PaletteHex.hexFF1C1C1E,
    raised = PaletteHex.hexFF1C1C1E,
    divider = Color(0xFF1A1A1E),
    keyBg = PaletteHex.hexFF1C1C1E,
    keyBorder = PaletteHex.hexFF2C2C2E,
    keyPressedBg = PaletteHex.hexFF2C2C2E,
)

private val LightTerminal = TerminalColors(
    key = "light",
    dark = false,
    pageBg = PaletteHex.hexFFF2F2F7,
    topBarBg = PaletteHex.hexFFF2F2F7,
    keyBarBg = PaletteHex.hexFFE9E9EA,
    terminalBg = PaletteHex.hexFFFFFFFF,
    card = PaletteHex.hexFFFFFFFF,
    raised = PaletteHex.hexFFFFFFFF,
    fg = PaletteHex.hexFF1C1C1E,
    terminalInk = PaletteHex.hexFF1C1C1E,
    secondary = PaletteHex.hexFF636366,
    divider = PaletteHex.hexFFD9D9DE,
    ok = PaletteHex.hexFF2F7D32,
    warn = PaletteHex.hexFF9A5206,
    err = PaletteHex.hexFFB3261E,
    muted = PaletteHex.hexFF636366,
    prompt = LightPalette.accent,
    accent = LightPalette.accent,
    accentSolid = LightPalette.accentSolid,
    accentStrong = LightPalette.accentStrong,
    onAccent = LightPalette.onAccent,
    selectionBg = LightPalette.accent.copy(alpha = TerminalAlphas.selection),
    selectionFg = PaletteHex.hexFF1C1C1E,
    composeOverlayBg = LightPalette.accentSolid,
    composeOverlayText = LightPalette.onAccent,
    ctrlCBg = Color(0xFFFBE9E7),
    ctrlCFg = PaletteHex.hexFFB3261E,
    keyBg = PaletteHex.hexFFFFFFFF,
    keyFg = PaletteHex.hexFF1C1C1E,
    keyBorder = PaletteHex.hexFFD9D9DE,
    keyArmedBg = LightPalette.accentStrong,
    keyArmedFg = LightPalette.onAccent,
    keyLockedBorder = PaletteHex.hexFF1C1C1E,
    keySecondBadge = PaletteHex.hexFF636366,
    keyPressedBg = PaletteHex.hexFFE9E9EA,
    ansi = AnsiLight,
)

/** Resolves a stored scheme name to its palette; unknown names fall back to dark. */
fun terminalColorsFor(scheme: String): TerminalColors = when (scheme) {
    "light" -> LightTerminal
    "pureblack" -> PureBlackTerminal
    else -> DarkTerminal
}

val LocalTerminalColors = staticCompositionLocalOf { DarkTerminal }

object TerminalColorsAccess {
    val current: TerminalColors
        @Composable @ReadOnlyComposable get() = LocalTerminalColors.current
}

/**
 * z71 H1: the terminal accent roles follow the app's chosen theme colour.
 *
 * The scheme table still owns surfaces and semantics (dark / pure black /
 * light), but cursor, key-bar indicator, SFTP progress, Forward selection and
 * the prompt are signal-layer roles and must move with the five theme presets.
 */
fun TerminalColors.withAccent(outer: StarveilPalette): TerminalColors = copy(
    prompt = outer.accent,
    accent = outer.accent,
    accentSolid = outer.accentSolid,
    accentStrong = outer.accentStrong,
    onAccent = outer.onAccent,
    selectionBg = outer.accent.copy(alpha = TerminalAlphas.selection),
    composeOverlayBg = outer.accentSolid,
    composeOverlayText = outer.onAccent,
    keyArmedBg = outer.accentStrong,
    keyArmedFg = outer.onAccent,
)

/** Maps the terminal scheme onto the app palette so shared components follow it. */
fun TerminalColors.asStarveilPalette(outer: StarveilPalette): StarveilPalette {
    val base = when {
        !dark -> LightPalette
        key == "pureblack" -> PureBlackPalette
        else -> DarkPalette
    }
    return base.copy(
        bg = pageBg,
        card = card,
        raised = raised,
        sunken = if (dark) card else PaletteHex.hexFFE9E9EE,
        ink = fg,
        ink2 = secondary,
        ink3 = muted,
        line = divider,
        chipB = if (dark) divider else PaletteHex.hexFFC7C7CC,
        accent = outer.accent,
        accentSolid = outer.accentSolid,
        accentStrong = outer.accentStrong,
        onAccent = outer.onAccent,
        selBg = outer.selBg,
        selInk = outer.selInk,
        segBg = if (dark) card else keyBarBg,
        err = err,
        ok = ok,
        warn = warn,
        errInk = err,
        swOff = if (dark) card else keyBarBg,
        swOnTrack = outer.swOnTrack,
        swOnTh = outer.swOnTh,
        accentSoft = outer.accentSoft,
        wash = outer.wash,
        ringBorder = outer.ringBorder,
    )
}

/**
 * Provides the terminal palette and the mapped app palette for a terminal
 * surface. Accent roles stay with the app's chosen theme colour (signal layer
 * only); surfaces and semantics come from the terminal scheme.
 */
@Composable
fun ProvideTerminalTheme(
    scheme: String,
    content: @Composable () -> Unit,
) {
    val outer = LocalStarveilPalette.current
    val colors = terminalColorsFor(scheme).withAccent(outer)
    val palette = colors.asStarveilPalette(outer)
    CompositionLocalProvider(
        LocalTerminalColors provides colors,
        LocalStarveilPalette provides palette,
        content = content,
    )
}

/** Terminal geometry from the task book §设计律. */
object TerminalDimens {
    val topBarRow1 = 64.dp
    val topBarRow2 = 56.dp
    val topBarPad = 8.dp
    val topBarHorizontal = 12.dp
    val topBarGap = 6.dp
    val backSize = 48.dp
    val backCorner = 14.dp
    val disconnectHeight = 48.dp
    val disconnectCorner = 14.dp
    val disconnectPad = 12.dp
    val toolHeight = 40.dp
    val toolPad = 10.dp
    val toolGap = 6.dp
    val aaWidth = 44.dp
    val iconButton = 40.dp
    val toolbarGlyph = 20.dp
    val toolbarSpacerMin = 8.dp
    val terminalPadH = 8.dp
    val terminalPadV = 12.dp
    val keybarHeight = 48.dp
    val keybarPagedHeight = 63.dp
    val indicatorHeight = 15.dp
    val indicatorDot = 5.dp
    val indicatorGap = 5.dp
    val keyWidth = 34.dp
    val keyHeight = 48.dp
    val keyGap = 3.dp
    val keyCorner = 9.dp
    val keybarSidePad = 4.dp
    val keybarFixedWidth = 193.dp
    val keybarPageSide = 16.dp
    val keybarPageStep = 37.dp
    val keybarBadge = 5.dp
    val ctrlLockedStroke = 2.dp
    val ctrlDot = 4.dp
    val ctrlSquare = 5.dp
    val sheetPad = 16.dp
    val sheetRow = 56.dp
    val scopeRow = 48.dp
    val iconGlyph = 18.dp
    val dividerThickness = 1.dp
    val guidePadV = 6.dp
    val guidePadH = 12.dp
    val linkDialogMax = 360.dp
    val keyFaceSize = 11.5.dp
    val statusDot = 8.dp
    val guideClose = 28.dp
    val sheetHandleWidth = 40.dp
    val sheetHandleHeight = 5.dp
    val sheetHandleTop = 8.dp
    val sheetHandleBottom = 8.dp
    val keybarArrowGlyph = 20.dp
    val toolbarIconSize = 20.dp
}

object TerminalShapes {
    val back = StarveilShapes.menu
    val disconnect = StarveilShapes.menu
    val tool = StarveilShapes.chip
    val key = StarveilShapes.hubIconBed
    val badge = StarveilShapes.chip
    val sheet = StarveilShapes.sheet
    val menu = StarveilShapes.menu
    val field = StarveilShapes.field
}

object TerminalAlphas {
    const val dim = 0.45f
    const val mutedLine = 0.5f
    const val selection = 0.25f
    const val overlay = 0.92f
    const val scrim = 0.48f
}
