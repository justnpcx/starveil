package com.justnpcx.starveil.core.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Type: one sans family, one mono for measurements.
 *
 * The display numbers are the sans at Light — a large thin numeral on black
 * reads as engraved rather than printed, and it is the whole reason the rates
 * look expensive. There is no serif anywhere: a serif on a black page with a
 * neon accent reads as a wine list, not as an instrument.
 *
 * The mono is the system's, so it costs nothing and needs no subsetting. It is
 * used only where a column of digits must not jitter, and for technical
 * annotations — units, protocol names, group captions.
 */

/** Technical annotation and tabular digits: system mono. */
val MonoFamily = FontFamily.Monospace

/** Everything that is read as language. */
val SansFamily = FontFamily.SansSerif

/**
 * The type scale, as tokens.
 *
 * Names describe a role, not a size: `tech` is "a technical annotation", and it
 * happens to be 11sp uppercase today. A screen that reaches for a size instead
 * of a role is how a scale turns into a list of exceptions.
 */
object StarveilType {

    /** The dashboard's rate. Mono and tabular, so the digits never jitter. */
    val display = TextStyle(
        fontFamily = MonoFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-1).sp,
        fontFeatureSettings = "tnum",
    )

    /** The word inside the ring. */
    val ringWord = TextStyle(
        fontFamily = SansFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = 0.2.sp,
    )

    /** A page's own title. */
    val title = TextStyle(
        fontFamily = SansFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.2).sp,
    )

    /**
     * The top bar's title. 22sp at weight 600 and a hair of positive tracking:
     * the platform's default title is bold and tight, and at this size the
     * difference between 600 and 700 is the difference between a label and a
     * shout.
     */
    val pageTitle = TextStyle(
        fontFamily = SansFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.3.sp,
    )

    /** A section heading, or the main line of a row. */
    val headline = TextStyle(
        fontFamily = SansFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 24.sp,
    )

    /** Running text. */
    val body = TextStyle(
        fontFamily = SansFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp,
    )

    /**
     * A primary button's label.
     *
     * One step above [label]: the confirm action is the one thing a form is
     * for, and it carries the only 15sp text in the system.
     */
    val button = TextStyle(
        fontFamily = SansFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    )

    /** The line under a heading. */
    val label = TextStyle(
        fontFamily = SansFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        lineHeight = 18.sp,
    )

    /**
     * Technical annotation: units, protocol names, group captions.
     *
     * Wide tracking is what makes it read as a label rather than as small body
     * text. Callers apply uppercase themselves — a string that has to be
     * uppercased in code cannot be translated into a language where that is
     * wrong.
     */
    val tech = TextStyle(
        fontFamily = MonoFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.88.sp, // 0.08em at 11sp
    )

    /**
     * The exit address on the dashboard: the one number that proves the tunnel
     * leaves where it should, so it is the one number allowed to be this large.
     */
    val numHero = TextStyle(
        fontFamily = MonoFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 26.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.6).sp,
        fontFeatureSettings = "tnum",
    )

    /**
     * A row's name inside a dense card: the headline's weight at the size the
     * node cards and group headers use. Separate from [headline] because a
     * 17sp name inside a 13sp row wins the hierarchy the row is meant to keep.
     */
    val rowTitle = TextStyle(
        fontFamily = SansFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
    )

    /**
     * The technical annotation at its smallest: badge labels, counts inside a
     * chip, the port under a node name. Same face and tracking family as [tech],
     * one step down, because these sit inside a 13sp row and [tech] would win
     * the hierarchy it is supposed to lose.
     */
    val techSmall = TextStyle(
        fontFamily = MonoFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 9.5.sp,
        lineHeight = 13.sp,
        letterSpacing = 0.76.sp,
    )

    /** [label] one step down: the quiet caption under a 13sp title. */
    val labelSmall = TextStyle(
        fontFamily = SansFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 15.sp,
    )

    /** A number inside a list: latency, counts. */
    val numInline = TextStyle(
        fontFamily = MonoFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp,
        fontFeatureSettings = "tnum",
    )

    /** A doctor problem row's title: 16sp, between headline and body. */
    val diagnosisTitle = TextStyle(
        fontFamily = SansFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 20.sp,
    )

    /** A doctor problem row's explanation: 13sp, one quiet line. */
    val diagnosisCause = TextStyle(
        fontFamily = SansFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 17.sp,
    )

    /** Bottom-bar labels: 12sp/16sp Medium 500 (selected uses 600). */
    val navLabel = TextStyle(
        fontFamily = SansFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    )

    /** A log line: the tech face at reading size. */
    val log = TextStyle(
        fontFamily = MonoFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        lineHeight = 19.sp,
    )

    // ---- Q-round home tile scale: exactly 17.5 / 15 / 12.5 / 12 / 11.5sp. ----
    // Line heights are deliberately tight (1.0x) so the fixed 80dp cards still
    // hold every line without vertical clipping at fontScale 1.3.

    /** 17.5sp bold: the node name and the subscription's main values. */
    val tileHero = TextStyle(
        fontFamily = SansFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 17.5.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.35).sp,
    )

    /** 17.5sp bold mono tnum: the same tier for numbers. */
    val tileNumber = TextStyle(
        fontFamily = MonoFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 17.5.sp,
        lineHeight = 22.sp,
        fontFeatureSettings = "tnum",
    )

    /** 15sp semibold: the subscription name and a history node name. */
    val tileTitle = TextStyle(
        fontFamily = SansFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    )

    /** 12.5sp: the node card's subline. */
    val tileBody = TextStyle(
        fontFamily = SansFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        lineHeight = 17.sp,
    )

    /** 12.5sp mono tnum: the node card's IP on its subline. */
    val tileMono = TextStyle(
        fontFamily = MonoFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        lineHeight = 17.sp,
        fontFeatureSettings = "tnum",
    )

    /** 12sp: the subscription dimensions' labels. */
    val tileLabel = TextStyle(
        fontFamily = SansFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    )

    /** 11.5sp: the subscription header time and a history card's subline. */
    val tileMeta = TextStyle(
        fontFamily = SansFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 11.5.sp,
        lineHeight = 16.sp,
    )

    /** 11.5sp mono tnum: a history card's subline numbers. */
    val tileMetaMono = TextStyle(
        fontFamily = MonoFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 11.5.sp,
        lineHeight = 16.sp,
        fontFeatureSettings = "tnum",
    )

    /** 15sp bold: a subscription dimension's main value (R8). */
    val tileValue = TextStyle(
        fontFamily = SansFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    )

    /** 15sp bold mono tnum: the same tier when the whole value is a number. */
    val tileValueNumber = TextStyle(
        fontFamily = MonoFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontFeatureSettings = "tnum",
    )

    // ---- W-round traffic line: one 24dp line, numbers 15sp mono, units 12.5sp. ----

    /** 15sp mono tnum: the traffic rate numbers and their arrows. */
    val trafficNumber = TextStyle(
        fontFamily = MonoFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 24.sp,
        fontFeatureSettings = "tnum",
    )

    /** 12.5sp: the unit beside a traffic number. */
    val trafficUnit = TextStyle(
        fontFamily = SansFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        lineHeight = 24.sp,
    )
}

/**
 * Material's scale, mapped onto the tokens above.
 *
 * Kept because Material components (dialogs, menus, snackbars, text fields)
 * read it. Screens use [StarveilType] directly — this exists so a component
 * that is not ours still lands on the same scale instead of Material's
 * defaults.
 */
val StarveilTypography = Typography(
    displayLarge = StarveilType.display,
    displayMedium = StarveilType.ringWord,
    titleLarge = StarveilType.title,
    titleMedium = StarveilType.headline,
    bodyLarge = StarveilType.body,
    bodyMedium = StarveilType.label,
    labelLarge = StarveilType.headline,
    labelMedium = StarveilType.label,
    labelSmall = StarveilType.tech,
)
