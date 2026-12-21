package com.justnpcx.starveil.feature.dashboard

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.ui.theme.MonoFamily
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

/**
 * Home helpers shared by the Z12.1 single-ring page and its info layer.
 *
 * The old Z7 data panel and its rows are gone; the formatting, ellipsis and
 * relative-age helpers they used stay here so the new row, info sheet and the
 * existing unit tests keep one implementation.
 */

/**
 * A name that keeps both ends, measured against the space it actually has.
 *
 * The tail is favoured: a node name's suffix (city, port) identifies it more
 * often than the repeated middle does. Width is measured with the real style
 * and font scale, so the ellipsis is decided by pixels, not by a guess at
 * characters per dp.
 */
@Composable
internal fun MiddleEllipsisText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    ellipsis: (String, Int) -> String = { value, keep -> middleEllipsis(value, keep) },
) {
    BoxWithConstraints(modifier = modifier) {
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val maxWidthPx = constraints.maxWidth
        val shown = remember(text, maxWidthPx, style, density.fontScale, ellipsis) {
            if (!constraints.hasBoundedWidth) {
                text
            } else if (maxWidthPx <= 0) {
                "…"
            } else {
                val full = measurer.measure(text, style, maxLines = 1, softWrap = false)
                if (full.size.width <= maxWidthPx) {
                    text
                } else {
                    val count = text.codePointCount(0, text.length)
                    var result = "…"
                    for (keep in count downTo 2) {
                        val candidate = ellipsis(text, keep)
                        val width = measurer.measure(candidate, style, maxLines = 1, softWrap = false).size.width
                        if (width <= maxWidthPx) {
                            result = candidate
                            break
                        }
                    }
                    result
                }
            }
        }
        Text(
            text = shown,
            style = style,
            color = color,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            modifier = Modifier.tileLineHeight(style),
        )
    }
}

/**
 * The home node name's own ellipsis: the head keeps whole dash-separated
 * tokens and the tail keeps the protocol/port suffix whole.
 *
 * Z12 §2.3 asks for `HK-HKT-IPv6…-Vision-443`: the identifying tail stays
 * readable and the head is cut at a token boundary, not inside a word.
 */
internal fun nodeNameMiddleEllipsis(text: String, maxCodePoints: Int): String {
    val count = codePointLength(text)
    if (count <= maxCodePoints) return text
    if (maxCodePoints <= 1) return "…"
    val separators = text.indices.filter { text[it] == '-' || text[it] == ':' }
    for (tailTokens in 2 downTo 1) {
        if (separators.size < tailTokens) continue
        val cut = separators[separators.size - tailTokens]
        val tail = text.substring(cut)
        val head = text.substring(0, cut)
        val budget = maxCodePoints - 1 - codePointLength(tail)
        if (budget < 3) continue
        val headKeep = headEndAtToken(head, budget) ?: continue
        val headEnd = head.offsetByCodePoints(0, headKeep)
        return head.substring(0, headEnd) + "…" + tail
    }
    return middleEllipsis(text, maxCodePoints)
}

/**
 * The longest head of at most [budget] code points that ends on a whole
 * token, or null when no token boundary fits.
 *
 * A head may end just before a separator (`HK-HKT-IPv6` of
 * `HK-HKT-IPv6-Long-…`), so the separator is dropped and the ellipsis takes
 * its place.
 */
private fun headEndAtToken(head: String, budget: Int): Int? {
    val total = codePointLength(head)
    for (length in minOf(budget, total) downTo 3) {
        val end = head.offsetByCodePoints(0, length)
        if (length == total) return length
        val next = head[end]
        val last = head.substring(0, end).lastOrNull() ?: continue
        if ((next == '-' || next == ':') && last.isLetterOrDigit()) return length
    }
    return null
}

/** The length of a string in code points, so an emoji counts as one. */
private fun codePointLength(text: String): Int =
    text.codePointCount(0, text.length)

/**
 * Keeps a line's layout height at its style's line height even when the
 * font's fallback metrics are taller (CJK runs at font scale 1.3 measure about
 * 1.45em). The glyphs are still measured unbounded and centred, so their ink
 * draws inside the line box instead of being clipped by a tight parent.
 */
@Composable
internal fun Modifier.tileLineHeight(style: TextStyle): Modifier {
    if (!style.lineHeight.isSp) return this
    val lineHeight = with(LocalDensity.current) { style.lineHeight.toDp() }
    if (lineHeight.value <= 0f) return this
    return this
        .height(lineHeight)
        .wrapContentHeight(align = Alignment.CenterVertically, unbounded = true)
}

/** Splits a leading flag token from the node name; the flag is laid out as an icon. */
internal fun splitNodeFlag(label: String): Pair<String?, String> {
    val trimmed = label.trim()
    val space = trimmed.indexOf(' ')
    if (space > 0) {
        val first = trimmed.substring(0, space)
        val hasFlag = first.codePoints().anyMatch { it in 0x1F1E6..0x1F1FF }
        if (hasFlag) return first to trimmed.substring(space + 1).trimStart()
    }
    return null to trimmed
}

/**
 * Splits the name into a shrinkable head and an unshrunk tail: a port suffix
 * like "-443" stays whole while the head takes all remaining width and shows
 * as much as it can before the ellipsis.
 */
internal fun splitNodeNameTail(name: String): Pair<String, String> {
    val trimmed = name.trimEnd()
    val portMatch = Regex("^(.*?)([-:][0-9]{2,5})$").matchEntire(trimmed)
    if (portMatch != null && portMatch.groupValues[1].isNotEmpty()) {
        return portMatch.groupValues[1] to portMatch.groupValues[2]
    }
    val space = trimmed.lastIndexOf(' ')
    if (space > 0 && space < trimmed.lastIndex) {
        return trimmed.substring(0, space) to trimmed.substring(space)
    }
    return trimmed to ""
}

/**
 * The tile's name, with the two blanks that are not a node.
 *
 * A display name is a flag plus a name; a profile whose name is empty renders
 * as the flag alone. In auto mode the honest label is the mode, not an empty
 * string.
 */
internal fun nodeTileLabel(
    name: String?,
    auto: Boolean,
    autoLabel: String,
    noneLabel: String,
): String {
    val text = name?.trim().orEmpty()
    val hasWord = text.codePoints().anyMatch { Character.isLetterOrDigit(it) }
    return when {
        hasWord -> text
        auto -> autoLabel
        else -> noneLabel
    }
}

internal fun protocolShortName(type: ProfileType): String = when (type) {
    ProfileType.VLESS -> "VLESS"
    ProfileType.VMESS -> "VMess"
    ProfileType.TROJAN -> "Trojan"
    ProfileType.SHADOWSOCKS -> "SS"
    ProfileType.HYSTERIA2 -> "HY2"
    ProfileType.TUIC -> "TUIC"
    ProfileType.WIREGUARD -> "WG"
    ProfileType.OTHER -> "?"
}

/** Full protocol name for the manual-source subline; null when unknown. */
internal fun protocolDisplayName(type: ProfileType): String? = when (type) {
    ProfileType.VLESS -> "VLESS"
    ProfileType.VMESS -> "VMess"
    ProfileType.TROJAN -> "Trojan"
    ProfileType.SHADOWSOCKS -> "Shadowsocks"
    ProfileType.HYSTERIA2 -> "Hysteria2"
    ProfileType.TUIC -> "TUIC"
    ProfileType.WIREGUARD -> "WireGuard"
    ProfileType.OTHER -> null
}

/** One second, only while the tunnel is up: the clock is the only ticker here. */
@Composable
internal fun rememberOneSecondNow(startedAt: Long, ticking: Boolean): Long {
    var now by remember(startedAt) { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(startedAt, ticking) {
        if (!ticking) return@LaunchedEffect
        while (true) {
            delay(1_000)
            now = System.currentTimeMillis()
        }
    }
    return now
}

internal fun formatSessionDuration(elapsedMs: Long): String {
    val seconds = (elapsedMs / 1_000L).coerceAtLeast(0L)
    val h = seconds / 3_600L
    val m = (seconds % 3_600L) / 60L
    val s = seconds % 60L
    return String.format(Locale.US, "%d:%02d:%02d", h, m, s)
}

internal enum class RelativeBucket { JUST_NOW, MINUTES, HOURS, YESTERDAY, DAYS }

internal data class RelativeAge(val bucket: RelativeBucket, val value: Long)

/** Age of [atMs] relative to [nowMs]; null when there is no timestamp. */
internal fun relativeAge(nowMs: Long, atMs: Long): RelativeAge? {
    if (atMs <= 0L) return null
    val seconds = ((nowMs - atMs).coerceAtLeast(0L)) / 1_000L
    return when {
        seconds < 60L -> RelativeAge(RelativeBucket.JUST_NOW, 0L)
        seconds < 3_600L -> RelativeAge(RelativeBucket.MINUTES, seconds / 60L)
        seconds < 86_400L -> RelativeAge(RelativeBucket.HOURS, seconds / 3_600L)
        seconds < 172_800L -> RelativeAge(RelativeBucket.YESTERDAY, 1L)
        else -> RelativeAge(RelativeBucket.DAYS, seconds / 86_400L)
    }
}

/** Marks every numeric run with the mono face and tabular digits. */
internal fun annotateDigits(text: String): AnnotatedString = buildAnnotatedString {
    append(text)
    var i = 0
    while (i < text.length) {
        if (text[i].isDigit()) {
            val start = i
            while (i < text.length && (text[i].isDigit() || text[i] == '.' || text[i] == ',')) i++
            addStyle(
                SpanStyle(
                    fontFamily = MonoFamily,
                    fontFeatureSettings = "tnum",
                ),
                start,
                i,
            )
        } else {
            i++
        }
    }
}

/** Absolute update stamp: `MM-dd HH:mm` in the device's own zone. */
internal fun formatUpdatedAt(epochMs: Long): String =
    UPDATED_AT_PATTERN.withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(epochMs))

private val UPDATED_AT_PATTERN: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MM-dd HH:mm", Locale.US)

/** Expiry date as yyyy-MM-dd in the device's zone. */
internal fun formatExpiryDate(epochSeconds: Long): String =
    Instant.ofEpochSecond(epochSeconds)
        .atZone(ZoneId.systemDefault())
        .toLocalDate()
        .toString()

/**
 * A string cut in the middle, by code points.
 *
 * The head keeps a little more than the tail: a node name's protocol prefix
 * and its endpoint are both identifying, while the middle is usually a city
 * repeated. A surrogate pair is never split.
 */
internal fun middleEllipsis(text: String, maxCodePoints: Int): String =
    com.justnpcx.starveil.core.ui.components.middleEllipsis(text, maxCodePoints)
