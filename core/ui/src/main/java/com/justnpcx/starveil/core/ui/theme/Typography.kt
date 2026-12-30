package com.justnpcx.starveil.core.ui.theme

import android.content.Context
import android.graphics.Typeface
import android.graphics.fonts.Font as AndroidFont
import android.graphics.fonts.FontFamily as AndroidFontFamily
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import java.util.concurrent.ConcurrentHashMap

/**
 * The bundled typefaces for one locale (T14 / font scheme A).
 *
 * Body and title text use Inter first, with the matching Noto Sans SC or TC
 * variable face (wght 400/500/600) as the glyph fallback; technical and
 * numeric roles use Inter with tabular digits, and monospace roles use
 * JetBrains Mono. The platform fallback at the end of each chain catches
 * anything neither face carries, so a missing glyph never becomes tofu.
 */
class StarveilFontFamilies(
    val sansRegular: FontFamily,
    val sansMedium: FontFamily,
    val sansSemiBold: FontFamily,
    val monoRegular: FontFamily,
    val monoMedium: FontFamily,
) {
    /** The Inter + CJK chain for a bundled weight (400 / 500 / 600). */
    fun sans(weight: FontWeight): FontFamily = when {
        weight.weight <= 400 -> sansRegular
        weight.weight <= 500 -> sansMedium
        else -> sansSemiBold
    }
}

/** The 15 converged type roles plus Material's 15 slots, built from [families]. */
class StarveilTypeSet(val families: StarveilFontFamilies) {

    /** The dashboard's largest measurement number. Inter, tabular. */
    val display = TextStyle(
        fontFamily = families.sansMedium,
        fontWeight = FontWeight.Medium,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-1).sp,
        fontFeatureSettings = "tnum",
    )

    /** The word inside the ring and the dock's retained 13sp tier. */
    val ringStateWord = TextStyle(
        fontFamily = families.sansSemiBold,
        fontWeight = FontWeight(600),
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.2.sp,
    )

    /** A top-level page title: 22/28 SemiBold. */
    val pageTitle = TextStyle(
        fontFamily = families.sansSemiBold,
        fontWeight = FontWeight(600),
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.3.sp,
    )

    /** A secondary page title: 22/28 SemiBold (z71 E1). */
    val subPageTitle = TextStyle(
        fontFamily = families.sansSemiBold,
        fontWeight = FontWeight(600),
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.3.sp,
    )

    /** A tertiary page or dialog title: 17/22 SemiBold. */
    val dialogTitle = TextStyle(
        fontFamily = families.sansSemiBold,
        fontWeight = FontWeight(600),
        fontSize = 17.sp,
        lineHeight = 22.sp,
    )

    /** A row's main line: 15/20 Medium. */
    val rowTitle = TextStyle(
        fontFamily = families.sansMedium,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    )

    /** A row's main line, emphasized (control-bar group name): 15/20 SemiBold. */
    val rowTitleStrong = TextStyle(
        fontFamily = families.sansSemiBold,
        fontWeight = FontWeight(600),
        fontSize = 15.sp,
        lineHeight = 20.sp,
    )

    /** z71 G2: body text on SSH/form surfaces: 16/22 Regular. */
    val body = TextStyle(
        fontFamily = families.sansRegular,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    )

    /** z71 G2: secondary text on SSH surfaces: 14/20 Regular. */
    val secondary = TextStyle(
        fontFamily = families.sansRegular,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    )

    /** A row's secondary line: 12.5/18 ink2. */
    val rowSub = TextStyle(
        fontFamily = families.sansRegular,
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        lineHeight = 18.sp,
    )

    /** Mono numbers and addresses: 12.5/18 tnum. */
    val mono = TextStyle(
        fontFamily = families.monoRegular,
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        lineHeight = 18.sp,
        fontFeatureSettings = "tnum",
    )

    /** A group label: 12/16 Medium. */
    val groupLabel = TextStyle(
        fontFamily = families.sansMedium,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    )

    /** A list group heading (z71 A2): 13/18 SemiBold. */
    val sectionHeading = TextStyle(
        fontFamily = families.sansSemiBold,
        fontWeight = FontWeight(600),
        fontSize = 13.sp,
        lineHeight = 18.sp,
    )

    /** A list group heading's unit count: 13/18 Regular, secondary ink. */
    val sectionCount = TextStyle(
        fontFamily = families.sansRegular,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    )

    /**
     * Technical annotation: units, protocol names, group captions.
     * 11sp Inter uppercase; callers uppercase themselves.
     */
    val tech = TextStyle(
        fontFamily = families.sansRegular,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.88.sp,
    )

    /** A footnote: 12/16. */
    val footnote = TextStyle(
        fontFamily = families.sansRegular,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    )

    /** The smallest tier: 11/13, timestamps only. */
    val caption = TextStyle(
        fontFamily = families.sansRegular,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 13.sp,
    )

    /** A primary button's label: 15/20 Medium. */
    val button = TextStyle(
        fontFamily = families.sansMedium,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    )

    /** A number inside a list: latency, counts. Inter tnum 20/26. */
    val numInline = TextStyle(
        fontFamily = families.sansMedium,
        fontWeight = FontWeight.Medium,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp,
        fontFeatureSettings = "tnum",
    )

    /** Bottom-bar labels: 13sp Medium 500 (selected uses 600). */
    val navLabel = TextStyle(
        fontFamily = families.sansMedium,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    )

    /**
     * Material's scale, mapped onto the tokens above: all 15 slots, so a stock
     * component (including AlertDialog's headlineSmall) never falls back to
     * Material's 24sp default.
     */
    val material = Typography(
        displayLarge = display,
        displayMedium = display,
        displaySmall = numInline,
        headlineLarge = pageTitle,
        headlineMedium = subPageTitle,
        headlineSmall = dialogTitle,
        titleLarge = pageTitle,
        titleMedium = dialogTitle,
        titleSmall = rowTitle,
        bodyLarge = rowTitle,
        bodyMedium = rowSub,
        bodySmall = footnote,
        labelLarge = button,
        labelMedium = rowSub,
        labelSmall = caption,
    )
}

/**
 * Holds the active [StarveilTypeSet] and builds the locale-specific chains.
 *
 * The locale source is the app language chosen through AppCompatDelegate
 * (zh-Hant / zh-TW / zh-HK / zh-MO use Noto Sans TC, everything else uses
 * Noto Sans SC); Latin still comes from Inter in both cases.
 */
object StarveilFonts {

    private const val FONT_DIR = "fonts/"

    private val cache = ConcurrentHashMap<String, StarveilTypeSet>()

    @Volatile
    private var active: StarveilTypeSet = StarveilTypeSet(systemFamilies())

    internal val current: StarveilTypeSet get() = active

    /** Activates the set for [localeTag], building it once per CJK variant. */
    fun activate(context: Context, localeTag: String?) {
        val traditional = isTraditionalLocale(localeTag)
        val key = if (traditional) "tc" else "sc"
        val set = cache[key] ?: build(context.applicationContext, traditional).also {
            cache[key] = it
        }
        active = set
    }

    /**
     * The Android Typeface for the terminal surface: JetBrains Mono with the
     * matching Noto Sans SC/TC face as the CJK fallback and the platform sans
     * as the last resort. Termlib's Terminal takes an android.graphics.Typeface
     * rather than a Compose FontFamily, so it needs this public builder.
     */
    fun terminalTypeface(context: Context): Typeface {
        val traditional = isTraditionalLocale(java.util.Locale.getDefault().toLanguageTag())
        val cjk = if (traditional) "noto_sans_tc.ttf" else "noto_sans_sc.ttf"
        return try {
            val base = AndroidFontFamily.Builder(assetFont(context, "jetbrains_mono_regular.ttf")).build()
            val builder = Typeface.CustomFallbackBuilder(base)
            builder.addCustomFallback(
                AndroidFontFamily.Builder(assetFont(context, cjk, 400)).build(),
            )
            builder.setSystemFallback("sans-serif")
            builder.build()
        } catch (_: Throwable) {
            Typeface.MONOSPACE
        }
    }

    /** The system fallback used before a theme has installed the bundled faces. */
    fun systemFamilies(): StarveilFontFamilies = StarveilFontFamilies(
        sansRegular = FontFamily.SansSerif,
        sansMedium = FontFamily.SansSerif,
        sansSemiBold = FontFamily.SansSerif,
        monoRegular = FontFamily.Monospace,
        monoMedium = FontFamily.Monospace,
    )

    private fun build(context: Context, traditional: Boolean): StarveilTypeSet {
        val cjk = if (traditional) "noto_sans_tc.ttf" else "noto_sans_sc.ttf"
        val families = StarveilFontFamilies(
            sansRegular = chain(context, "inter_regular.ttf", cjk, 400),
            sansMedium = chain(context, "inter_medium.ttf", cjk, 500),
            sansSemiBold = chain(context, "inter_semibold.ttf", cjk, 600),
            monoRegular = chain(context, "jetbrains_mono_regular.ttf", cjk, 400),
            monoMedium = chain(context, "jetbrains_mono_medium.ttf", cjk, 500),
        )
        return StarveilTypeSet(families)
    }

    /**
     * Inter (static) with the variable CJK face instanced at [fallbackWeight]
     * as the glyph fallback. The CJK wght axis is selected through
     * Font.Builder's variation settings, so 400/500/600 are three real
     * instances of the one bundled variable file.
     */
    private fun chain(
        context: Context,
        primary: String,
        fallback: String,
        fallbackWeight: Int,
    ): FontFamily {
        return try {
            val base = AndroidFontFamily.Builder(assetFont(context, primary)).build()
            val builder = Typeface.CustomFallbackBuilder(base)
            builder.addCustomFallback(
                AndroidFontFamily.Builder(
                    assetFont(context, fallback, fallbackWeight),
                ).build(),
            )
            // The platform family is the last link in the chain: anything the
            // bundled faces do not carry falls through to the system face
            // instead of rendering as tofu.
            builder.setSystemFallback("sans-serif")
            FontFamily(builder.build())
        } catch (_: Throwable) {
            FontFamily.Default
        }
    }

    private fun assetFont(context: Context, name: String, weight: Int? = null): AndroidFont {
        val builder = AndroidFont.Builder(context.assets, FONT_DIR + name)
        if (weight != null) {
            builder.setFontVariationSettings("'wght' $weight")
        }
        return builder.build()
    }
}

/** True for zh-Hant, zh-TW, zh-HK and zh-MO tags; false for every other locale. */
internal fun isTraditionalLocale(tag: String?): Boolean {
    val normalized = tag?.lowercase()?.replace('_', '-') ?: return false
    return normalized.startsWith("zh-hant") ||
        normalized.startsWith("zh-tw") ||
        normalized.startsWith("zh-hk") ||
        normalized.startsWith("zh-mo")
}

/**
 * Returns a copy of this style at [weight] with the matching bundled face.
 * A loaded fallback chain is weight-specific, so changing only fontWeight
 * would otherwise keep drawing the old weight.
 */
fun TextStyle.withWeight(weight: FontWeight): TextStyle =
    copy(fontWeight = weight, fontFamily = StarveilFonts.current.families.sans(weight))

/**
 * z71 G2: a runtime sp conversion for terminal/font-scale math. Keeps the only
 * `.sp` literal in the token table so no screen or component writes one.
 */
fun runtimeSp(value: Float): TextUnit = value.sp

/** The body/title family for the current app locale: Inter with a CJK fallback. */
val SansFamily: FontFamily
    get() = StarveilFonts.current.families.sansRegular

/** The monospace family for the current app locale: JetBrains Mono with a CJK fallback. */
val MonoFamily: FontFamily
    get() = StarveilFonts.current.families.monoRegular

/** The converged type scale (Z13 §8.5), resolved against the active locale. */
object StarveilType {
    val display: TextStyle get() = StarveilFonts.current.display
    val ringStateWord: TextStyle get() = StarveilFonts.current.ringStateWord
    val pageTitle: TextStyle get() = StarveilFonts.current.pageTitle
    val subPageTitle: TextStyle get() = StarveilFonts.current.subPageTitle
    val dialogTitle: TextStyle get() = StarveilFonts.current.dialogTitle
    val body: TextStyle get() = StarveilFonts.current.body
    val secondary: TextStyle get() = StarveilFonts.current.secondary
    val rowTitle: TextStyle get() = StarveilFonts.current.rowTitle
    val rowTitleStrong: TextStyle get() = StarveilFonts.current.rowTitleStrong
    val rowSub: TextStyle get() = StarveilFonts.current.rowSub
    val mono: TextStyle get() = StarveilFonts.current.mono
    val groupLabel: TextStyle get() = StarveilFonts.current.groupLabel
    val sectionHeading: TextStyle get() = StarveilFonts.current.sectionHeading
    val sectionCount: TextStyle get() = StarveilFonts.current.sectionCount
    val tech: TextStyle get() = StarveilFonts.current.tech
    val footnote: TextStyle get() = StarveilFonts.current.footnote
    val caption: TextStyle get() = StarveilFonts.current.caption
    val button: TextStyle get() = StarveilFonts.current.button
    val numInline: TextStyle get() = StarveilFonts.current.numInline
    val navLabel: TextStyle get() = StarveilFonts.current.navLabel
}

/** Material's 15 slots, kept in step with the active locale's type set. */
val StarveilTypography: Typography
    get() = StarveilFonts.current.material
