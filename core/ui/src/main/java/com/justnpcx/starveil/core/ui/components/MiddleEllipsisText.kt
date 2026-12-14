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

/** Cut in the middle by code points; never split a surrogate pair. */
fun middleEllipsis(text: String, maxCodePoints: Int): String {
    if (maxCodePoints <= 0) return ""
    val count = text.codePointCount(0, text.length)
    if (count <= maxCodePoints) return text
    if (maxCodePoints == 1) return "…"
    val keep = maxCodePoints - 1
    val headCount = (keep + 1) / 2
    val tailCount = keep - headCount
    val headEnd = text.offsetByCodePoints(0, headCount)
    val tailStart = text.offsetByCodePoints(0, count - tailCount)
    return text.substring(0, headEnd) + "…" + text.substring(tailStart)
}
