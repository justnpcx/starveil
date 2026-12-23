package com.justnpcx.starveil.core.ui.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import com.justnpcx.starveil.core.ui.theme.StarveilColors

/**
 * One piece of a structured secondary line.
 *
 * S1: a status word (primary) is kept whole; secondary pieces shrink first and
 * are middle-ellipsized so both ends survive. A subline never wraps.
 */
data class SublineSegment(
    val text: String,
    val style: TextStyle,
    val color: Color,
    /** Kept whole whenever it fits; secondary segments give up width first. */
    val primary: Boolean = false,
)

/**
 * How much width each segment gets in [availablePx].
 *
 * Pure so the priority rule is testable without a screen:
 * 1. Everything fits at its intrinsic width → nothing changes.
 * 2. Primary segments keep their full width; if even they cannot fit, only
 *    they are rendered and are scaled down proportionally.
 * 3. The remaining width goes to secondary segments in proportion to their
 *    intrinsic widths. A secondary that would get less than [minSecondaryPx]
 *    is dropped (the segment is omitted, not squeezed to a sliver).
 * 4. Separators are counted between rendered segments only, so dropping one
 *    frees its separator for the rest.
 *
 * Widths returned are always `<= intrinsicPx` and sum (plus separators)
 * never exceeds [availablePx].
 */
fun allocateSublineWidths(
    availablePx: Int,
    intrinsicPx: List<Int>,
    primary: List<Boolean>,
    separatorPx: Int,
    minSecondaryPx: Int = 1,
): List<Int> {
    val n = intrinsicPx.size
    if (n == 0) return emptyList()
    if (availablePx <= 0) return List(n) { 0 }
    val sep = separatorPx.coerceAtLeast(0)
    val total = intrinsicPx.sum() + sep * (n - 1).coerceAtLeast(0)
    if (total <= availablePx) return intrinsicPx

    val active = BooleanArray(n) { intrinsicPx[it] > 0 }
    fun isPrimary(i: Int) = primary.getOrElse(i) { false }
    fun activeCount() = active.count { it }
    fun sepCost() = sep * (activeCount() - 1).coerceAtLeast(0)

    while (true) {
        val primaries = (0 until n).filter { active[it] && isPrimary(it) }
        val secondaries = (0 until n).filter { active[it] && !isPrimary(it) }
        if (primaries.isEmpty() && secondaries.isEmpty()) return List(n) { 0 }

        val primaryTotal = primaries.sumOf { intrinsicPx[it] }
        val primarySep = sep * (primaries.size - 1).coerceAtLeast(0)
        if (primaries.isNotEmpty() && primaryTotal + primarySep > availablePx) {
            // Even the primary segments overflow: drop every secondary and
            // shrink the primaries proportionally into the available width.
            for (i in 0 until n) if (!isPrimary(i)) active[i] = false
            val usable = (availablePx - primarySep).coerceAtLeast(0)
            val widths = IntArray(n)
            if (primaryTotal <= 0 || usable <= 0) return widths.toList()
            var assigned = 0
            primaries.forEachIndexed { order, i ->
                val w = if (order == primaries.lastIndex) {
                    (usable - assigned).coerceAtLeast(0)
                } else {
                    ((usable.toLong() * intrinsicPx[i]) / primaryTotal).toInt()
                }.coerceAtMost(intrinsicPx[i])
                widths[i] = w
                assigned += w
            }
            return widths.toList()
        }

        if (secondaries.isEmpty()) {
            // Only primaries remain (and they fit): keep them whole.
            return IntArray(n) { i -> if (active[i]) intrinsicPx[i] else 0 }.toList()
        }

        val remaining = availablePx - primaryTotal - sepCost()
        if (remaining < secondaries.size * minSecondaryPx) {
            for (i in secondaries) active[i] = false
            continue
        }
        val secondaryTotal = secondaries.sumOf { intrinsicPx[it] }
        if (secondaryTotal <= 0) {
            for (i in secondaries) active[i] = false
            continue
        }
        val floors = secondaries.associateWith { i ->
            ((remaining.toLong() * intrinsicPx[i]) / secondaryTotal).toInt()
                .coerceAtMost(intrinsicPx[i])
        }
        val tooSmall = secondaries.filter { (floors[it] ?: 0) < minSecondaryPx }
        if (tooSmall.isNotEmpty()) {
            // Drop the narrowest secondary(s) and redistribute their width.
            for (i in tooSmall) active[i] = false
            continue
        }
        val widths = IntArray(n)
        primaries.forEach { widths[it] = intrinsicPx[it] }
        secondaries.forEach { widths[it] = floors.getValue(it) }
        return widths.toList()
    }
}

/**
 * A structured secondary line: segments on one line, never wrapping.
 *
 * Rendered with measured widths so the status word stays whole and secondary
 * pieces get middle ellipses (head and tail kept) instead of an end cut.
 */
@Composable
fun SegmentedSubline(
    segments: List<SublineSegment>,
    modifier: Modifier = Modifier,
    separator: String = " · ",
) {
    val visible = segments.filter { it.text.isNotBlank() }
    if (visible.isEmpty()) return
    val sepStyle = visible.first().style
    val sepColor = StarveilColors.ink2
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val maxWidthPx = constraints.maxWidth
        val bounded = constraints.hasBoundedWidth
        val sepPx = if (separator.isEmpty()) {
            0
        } else {
            measurer.measure(separator, sepStyle, maxLines = 1, softWrap = false).size.width
        }
        val intrinsic = visible.map {
            measurer.measure(it.text, it.style, maxLines = 1, softWrap = false).size.width
        }
        val widths = if (!bounded || maxWidthPx <= 0) {
            intrinsic
        } else {
            allocateSublineWidths(
                availablePx = maxWidthPx,
                intrinsicPx = intrinsic,
                primary = visible.map { it.primary },
                separatorPx = sepPx,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            var shown = 0
            visible.forEachIndexed { index, segment ->
                val width = widths.getOrElse(index) { 0 }
                if (width <= 0) return@forEachIndexed
                if (shown > 0 && separator.isNotEmpty()) {
                    Text(
                        text = separator,
                        style = sepStyle,
                        color = sepColor,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                shown++
                val full = intrinsic.getOrElse(index) { width }
                if (width >= full) {
                    Text(
                        text = segment.text,
                        style = segment.style,
                        color = segment.color,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip,
                    )
                } else {
                    val widthDp = with(density) { width.toDp() }
                    MiddleEllipsisText(
                        text = segment.text,
                        style = segment.style,
                        color = segment.color,
                        modifier = Modifier.width(widthDp),
                    )
                }
            }
        }
    }
}
