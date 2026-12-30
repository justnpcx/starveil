package com.justnpcx.starveil.core.ui.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import com.justnpcx.starveil.core.model.isolateBidiToken

/**
 * A single line that keeps both ends: `US Tokyo-Reali…ty-01:443`.
 *
 * An end ellipsis hides the endpoint, which is the half that identifies a
 * node or an address; a middle ellipsis keeps the protocol prefix and the
 * port. The cut is by code points, so a surrogate pair is never split.
 *
 * Measured with the real style and font scale (rememberTextMeasurer): the
 * ellipsis is decided by pixels, not by a per-character guess, and the full
 * name is shown whenever it fits.
 *
 * One component because node rows, the picker, the home name row and the
 * connection table all need the same behaviour.
 */
@Composable
fun MiddleEllipsisText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    ellipsis: (String, Int) -> String = { value, keep -> middleEllipsis(value, keep) },
    /**
     * R-05: wrap the result in LRI…PDI after measuring/truncating the logical
     * string, so the notation keeps its star/slash order in RTL while the
     * shared measurement semantics (and node-name ellipsis) stay unchanged.
     * TalkBack still gets the clean, full logical string.
     */
    isolate: Boolean = false,
    /**
     * D2: when false the text keeps its own measured width instead of filling
     * the available line, so a count placed beside it hugs the name rather
     * than floating at the row's end. Long names still truncate to the max
     * width the parent hands down.
     */
    fillWidth: Boolean = true,
    /** Optional tag on the inner Text, for tests that read the shown line. */
    textTestTag: String? = null,
) {
    BoxWithConstraints(modifier = if (fillWidth) modifier.fillMaxWidth() else modifier) {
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
            text = if (isolate) isolateBidiToken(shown) else shown,
            style = style,
            color = color,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            // TalkBack reads the whole value even when the pixels are cut
            // (S1: full name readable by screen reader).
            modifier = Modifier
                .lineHeightBox(style)
                .then(if (textTestTag != null) Modifier.testTag(textTestTag) else Modifier)
                .semantics { contentDescription = text },
        )
    }
}

/**
 * Keeps a line's layout height at its style's line height even when the
 * font's fallback metrics are taller. The glyphs are still measured unbounded
 * and centred, so their ink draws inside the line box instead of being clipped.
 */
@Composable
fun Modifier.lineHeightBox(style: TextStyle): Modifier {
    if (!style.lineHeight.isSp) return this
    val lineHeight = with(LocalDensity.current) { style.lineHeight.toDp() }
    if (lineHeight.value <= 0f) return this
    return this
        .height(lineHeight)
        .wrapContentHeight(align = Alignment.CenterVertically, unbounded = true)
}

/**
 * Cut in the middle by code points; never split a surrogate pair.
 *
 * Both ends are kept, with the tail favoured: a node name's suffix (city, port,
 * protocol token) identifies it far more often than the repeated middle. For a
 * budget of `keep` code points (ellipsis included) the tail gets
 * `max(3, ceil((keep - 1) * 0.3))` code points and the head the rest, so
 * `HY2+Reality-hy2-443` at 14 becomes `HY2+Reali…-443` instead of the old
 * half-half `HY2+Rea…hy2-443` that threw away the identifying `-443` tail.
 * Budgets of 4 or less keep the old half-half split (the tail floor cannot fit);
 * 1 is just the ellipsis, 0 is empty.
 */
fun middleEllipsis(text: String, maxCodePoints: Int): String {
    if (maxCodePoints <= 0) return ""
    val count = text.codePointCount(0, text.length)
    if (count <= maxCodePoints) return text
    if (maxCodePoints == 1) return "…"
    val keep = maxCodePoints - 1
    val headCount: Int
    val tailCount: Int
    if (maxCodePoints <= 4) {
        headCount = keep / 2
        tailCount = keep - headCount
    } else {
        // ceil(keep * 0.3) in integer arithmetic: ceil(3*keep / 10).
        tailCount = maxOf(3, (3 * keep + 9) / 10)
        headCount = keep - tailCount
    }
    val headEnd = text.offsetByCodePoints(0, headCount)
    val tailStart = text.offsetByCodePoints(0, count - tailCount)
    val head = text.substring(0, headEnd)
    val tail = text.substring(tailStart)
    return head + "…" + tail
}
