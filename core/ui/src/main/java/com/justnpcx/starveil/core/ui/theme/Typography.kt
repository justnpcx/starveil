package com.justnpcx.starveil.core.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Technical annotation and tabular digits: system mono. */
val MonoFamily = FontFamily.Monospace

/** Everything that is read as language. */
val SansFamily = FontFamily.SansSerif

/**
 * The converged type scale (Z13 §8.5): about a dozen roles, weights only
 * 400 / 500 / 600, numbers tabular in mono.
 */
object StarveilType {

    /** The dashboard's largest measurement number. Mono, tabular. */
    val display = TextStyle(
        fontFamily = MonoFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-1).sp,
        fontFeatureSettings = "tnum",
    )

    /** The word inside the ring and the dock's retained 13sp tier. */
    val ringStateWord = TextStyle(
        fontFamily = SansFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.2.sp,
    )

    /** A top-level page title: 22/28 SemiBold. */
    val pageTitle = TextStyle(
        fontFamily = SansFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.3.sp,
    )

    /** A secondary page title: 20/25 SemiBold. */
    val subPageTitle = TextStyle(
        fontFamily = SansFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 25.sp,
        letterSpacing = 0.2.sp,
    )

    /** A tertiary page or dialog title: 17/22 SemiBold. */
    val dialogTitle = TextStyle(
        fontFamily = SansFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 22.sp,
    )

    /** A row's main line: 15/20 Medium. */
    val rowTitle = TextStyle(
        fontFamily = SansFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    )

    /** A row's secondary line: 12.5/18 ink2. */
    val rowSub = TextStyle(
        fontFamily = SansFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        lineHeight = 18.sp,
    )

    /** Mono numbers and addresses: 12.5/18 tnum. */
    val mono = TextStyle(
        fontFamily = MonoFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        lineHeight = 18.sp,
        fontFeatureSettings = "tnum",
    )

    /** A group label: 12/16 Medium. */
    val groupLabel = TextStyle(
        fontFamily = SansFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    )

    /**
     * Technical annotation: units, protocol names, group captions.
     * 11sp mono uppercase; callers uppercase themselves.
     */
    val tech = TextStyle(
        fontFamily = MonoFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.88.sp,
    )

    /** A footnote: 12/16. */
    val footnote = TextStyle(
        fontFamily = SansFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    )

    /** The smallest tier: 11/13, timestamps only. */
    val caption = TextStyle(
        fontFamily = SansFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 13.sp,
    )

    /** A primary button's label: 15/20 Medium. */
    val button = TextStyle(
        fontFamily = SansFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    )

    /** A number inside a list: latency, counts. Mono tnum 20/26. */
    val numInline = TextStyle(
        fontFamily = MonoFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp,
        fontFeatureSettings = "tnum",
    )

    /** Bottom-bar labels: 13sp Medium 500 (selected uses 600). */
    val navLabel = TextStyle(
        fontFamily = SansFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    )
}

/**
 * Material's scale, mapped onto the tokens above: all 15 slots, so a stock
 * component (including AlertDialog's headlineSmall) never falls back to
 * Material's 24sp default.
 */
val StarveilTypography = Typography(
    displayLarge = StarveilType.display,
    displayMedium = StarveilType.display,
    displaySmall = StarveilType.numInline,
    headlineLarge = StarveilType.pageTitle,
    headlineMedium = StarveilType.subPageTitle,
    headlineSmall = StarveilType.dialogTitle,
    titleLarge = StarveilType.pageTitle,
    titleMedium = StarveilType.dialogTitle,
    titleSmall = StarveilType.rowTitle,
    bodyLarge = StarveilType.rowTitle,
    bodyMedium = StarveilType.rowSub,
    bodySmall = StarveilType.footnote,
    labelLarge = StarveilType.button,
    labelMedium = StarveilType.rowSub,
    labelSmall = StarveilType.caption,
)
