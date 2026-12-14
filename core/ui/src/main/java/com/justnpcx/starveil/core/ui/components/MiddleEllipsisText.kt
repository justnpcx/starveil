package com.justnpcx.starveil.core.ui.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow

/**
 * A single line that keeps both ends: `🇺🇸 Tokyo-Reali…ty-01:443`.
 *
 * An end ellipsis hides the endpoint, which is the half that identifies a
 * node or an address; a middle ellipsis keeps the protocol prefix and the
 * port. The cut is by code points, so a flag is never split, and the width is
 * estimated from the style's font size at the current scale — the same
 * allowance the home tile already used.
 *
 * One component because node rows, the picker and the connection table all
 * need the same behaviour; three private copies had already drifted.
 */
@Composable
fun MiddleEllipsisText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val fontScale = LocalDensity.current.fontScale
        val perChar = (style.fontSize.value * 0.62f * fontScale).coerceAtLeast(1f)
        val maxChars = (maxWidth.value / perChar).toInt().coerceAtLeast(4)
        Text(
            text = middleEllipsis(text, maxChars),
            style = style,
            color = color,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
        )
    }
}

/**
 * Cut in the middle by code points; never split a surrogate pair.
 *
 * Both ends are kept, but a token that already appears in the head is not
 * repeated in the tail: `HY2+Reality-Fast-443HY2` cut in the middle used to
 * become `HY2+Rea…443HY2`, where the tail's `HY2` says nothing the head did
 * not already say. The tail keeps only the informative remainder (`443`).
 */
fun middleEllipsis(text: String, maxCodePoints: Int): String {
    if (maxCodePoints <= 0) return ""
    val count = text.codePointCount(0, text.length)
    if (count <= maxCodePoints) return text
    if (maxCodePoints == 1) return "…"
    val keep = maxCodePoints - 1
    // Tail-favoured split: a node name's suffix (city, port) identifies it
    // more often than its repeated prefix does, so the tail gets the extra
    // code point when the budget is odd.
    val headCount = keep / 2
    val tailCount = keep - headCount
    val headEnd = text.offsetByCodePoints(0, headCount)
    val tailStart = text.offsetByCodePoints(0, count - tailCount)
    val head = text.substring(0, headEnd)
    val rawTail = text.substring(tailStart)
    val tail = dropRepeatedTailTokens(rawTail, head)
    return head + "…" + tail
}

/** Remove tail tokens already present in the head; keep separators out of the edges. */
private fun dropRepeatedTailTokens(tail: String, head: String): String {
    val ranges = mutableListOf<IntRange>()
    var i = 0
    while (i < tail.length) {
        if (tail[i].isLetterOrDigit()) {
            val start = i
            i++
            // A token may carry trailing digits (HY2), but digits running into
            // a new word start a new token (443 + HY2).
            while (
                i < tail.length &&
                tail[i].isLetterOrDigit() &&
                !(tail[i - 1].isDigit() && tail[i].isLetter())
            ) i++
            if (i - start >= 2) ranges += start until i
        } else {
            i++
        }
    }
    if (ranges.isEmpty()) return tail
    val headLower = head.lowercase()
    val remove = ranges
        .filter { range -> headLower.contains(tail.substring(range).lowercase()) }
        .sortedByDescending { it.first }
    if (remove.isEmpty()) return tail
    var out = tail
    for (range in remove) {
        out = out.removeRange(range.first, range.last + 1)
    }
    out = out.trim('-', '_', '+', ':', ' ', '.', '/', '|')
    return if (out.any { it.isLetterOrDigit() }) out else tail
}
