package com.justnpcx.starveil.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import com.justnpcx.starveil.core.model.THEME_SELECTION_CUSTOM
import com.justnpcx.starveil.core.model.ThemeColor
import com.justnpcx.starveil.core.model.ThemeRgb
import com.justnpcx.starveil.core.ui.theme.DarkPalette
import com.justnpcx.starveil.core.ui.theme.LightPalette
import com.justnpcx.starveil.core.ui.theme.PureBlackPalette
import com.justnpcx.starveil.core.ui.theme.StarveilPalette
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.toColor
import com.justnpcx.starveil.core.ui.theme.withCustomTheme
import com.justnpcx.starveil.core.ui.theme.withTheme

/**
 * A miniature home page for the appearance previews: the ring, the
 * diamond-dot node row, the latency dot and the dock's short line, painted
 * from one palette. True mini components rather than a flat colour chip, so
 * the preview changes with the theme colour and the base table.
 */
@Composable
fun ThemeMiniHome(
    palette: StarveilPalette,
    modifier: Modifier = Modifier,
    height: Dp = StarveilSpacing.themePreviewHeight,
) {
    Box(
        modifier = modifier
            .height(height)
            .clip(StarveilShapes.field)
            .background(palette.bg),
    ) {
        // Ring: a Ø24 outline with the accent and the face material inside.
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = StarveilSpacing.sm)
                .size(StarveilSpacing.xl)
                .clip(CircleShape)
                .background(palette.ringFaceMid)
                .border(StarveilSpacing.themeSwatchRing, palette.accent, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(StarveilSpacing.sm)
                    .clip(CircleShape)
                    .background(palette.accent),
            )
        }
        // Diamond-dot node row: diamond, line, latency dot.
        Row(
            modifier = Modifier
                .align(Alignment.Center)
                .offset(y = StarveilSpacing.sm)
                .padding(horizontal = StarveilSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(StarveilSpacing.xs)
                    .graphicsLayer { rotationZ = 45f }
                    .background(palette.ink2),
            )
            Spacer(modifier = Modifier.width(StarveilSpacing.xs))
            Box(
                modifier = Modifier
                    .width(StarveilSpacing.xxl)
                    .height(StarveilSpacing.hairline)
                    .background(palette.ink2),
            )
            Spacer(modifier = Modifier.width(StarveilSpacing.xs))
            Box(
                modifier = Modifier
                    .size(StarveilSpacing.xs)
                    .clip(CircleShape)
                    .background(palette.ok),
            )
        }
        // The dock's short line, centred at the bottom.
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = StarveilSpacing.xs)
                .size(width = StarveilSpacing.dockIndicatorWidth, height = StarveilSpacing.dockIndicatorHeight)
                .clip(CircleShape)
                .background(palette.accent),
        )
    }
}

/** Two mini homes side by side (auto mode): day on the left, night on the right. */
@Composable
fun ThemeDualMiniHome(
    light: StarveilPalette,
    dark: StarveilPalette,
    modifier: Modifier = Modifier,
    height: Dp = StarveilSpacing.themePreviewHeight,
) {
    Row(modifier = modifier.height(height).clip(StarveilShapes.field)) {
        ThemeMiniHome(light, Modifier.weight(1f).fillMaxHeight(), height)
        ThemeMiniHome(dark, Modifier.weight(1f).fillMaxHeight(), height)
    }
}

/** A vertical hairline between the two enlarged custom previews. */
@Composable
fun ThemePreviewDivider(modifier: Modifier = Modifier) {
    Box(modifier = modifier.width(StarveilSpacing.hairline).background(com.justnpcx.starveil.core.ui.theme.StarveilColors.line))
}


/**
 * The palette a mini home preview is painted with for the current selection.
 *
 * A preset name resolves to its five-way accent; [THEME_SELECTION_CUSTOM]
 * resolves through the stored corrected hex. Anything unrecognised falls back
 * to the default preset, which is what an old or corrupted value should read
 * as.
 */
fun appearancePalette(
    dark: Boolean,
    pureBlack: Boolean,
    selection: String,
    customHex: String?,
): StarveilPalette {
    val base = when {
        !dark -> LightPalette
        pureBlack -> PureBlackPalette
        else -> DarkPalette
    }
    val preset = ThemeColor.entries.firstOrNull { it.name == selection }
    val customRgb = if (selection == THEME_SELECTION_CUSTOM) ThemeRgb.parse(customHex) else null
    return when {
        customRgb != null -> base.withCustomTheme(customRgb.toColor())
        preset != null -> base.withTheme(preset)
        else -> base.withTheme(ThemeColor.DEFAULT)
    }
}

/** Standard Night (the #1C1C1E page) for the pure-black comparison. */
fun standardDarkMiniPalette(selection: String, customHex: String?): StarveilPalette =
    appearancePalette(dark = true, pureBlack = false, selection = selection, customHex = customHex)
        .copy(bg = Color(0xFF1C1C1E))

/** The OLED pure-black page for the pure-black comparison. */
fun pureBlackMiniPalette(selection: String, customHex: String?): StarveilPalette =
    appearancePalette(dark = true, pureBlack = true, selection = selection, customHex = customHex)

/** A greyed table for a preview whose row is disabled in the current mode. */
fun greyedMiniPalette(palette: StarveilPalette): StarveilPalette = palette.copy(
    accent = palette.ink3,
    accentSolid = palette.ink3,
    accentStrong = palette.ink3,
    ink2 = palette.ink3,
    ok = palette.ink3,
    ringFaceMid = palette.bg,
)
