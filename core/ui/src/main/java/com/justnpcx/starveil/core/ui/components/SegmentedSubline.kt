package com.justnpcx.starveil.core.ui.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.unit.dp
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing

/** E3: what a subline segment gives up first when the line is too narrow. */
enum class SublineRole {
    /** Kept whole; if primaries alone overflow they are scaled proportionally. */
    PRIMARY,

    /**
     * Secondary segment. At or below [shortMaxPx] it is "short": it stays
     * whole until the last step and then yields entirely (no meaningless
     * middle ellipsis). Above the threshold it is a long secondary and is
     * middle-ellipsized before short segments give up.
     */
    SHORT,

    /** Moved whole to a second line (never deleted) when the line overflows. */
    TARGET,
}

/**
 * One piece of a structured secondary line.
 */
data class SublineSegment(
    val text: String,
    val style: TextStyle,
    val color: Color,
    val role: SublineRole = SublineRole.SHORT,
    /** Outcome-style status words become primary once wider than the short threshold. */
    val wideIsPrimary: Boolean = false,
)

/**
 * E3: a SHORT segment marked [SublineSegment.wideIsPrimary] (the connection
 * outcome) becomes PRIMARY once its measured width exceeds [shortMaxPx].
 */
fun effectiveSublineRoles(
    roles: List<SublineRole>,
    promoteWide: List<Boolean>,
    intrinsicPx: List<Int>,
    shortMaxPx: Int,
): List<SublineRole> = roles.mapIndexed { index, role ->
    if (role == SublineRole.SHORT &&
        promoteWide.getOrElse(index) { false } &&
        intrinsicPx.getOrElse(index) { 0 } > shortMaxPx
    ) {
        SublineRole.PRIMARY
    } else {
        role
    }
}

/**
 * How much width each segment gets in [availablePx].
 *
 * Cascade (E3):
 * 1. Everything fits at its intrinsic width → nothing changes.
 * 2. If a TARGET segment exists and the line overflows, every TARGET gets 0
 *    width (it moves whole to the second line in the composable).
 * 3. PRIMARY segments stay whole; if they alone overflow, only they are
 *    rendered and scaled proportionally.
 * 4. Long secondaries (role SHORT with intrinsic > [shortMaxPx]) are
 *    middle-ellipsized longest-first down to [minSecondaryPx].
 * 5. Short secondaries (intrinsic <= [shortMaxPx]) yield last: they stay whole
 *    while possible and are dropped whole (0 width) rather than rendered as a
 *    meaningless middle ellipsis.
 * 6. Separators are counted between rendered segments only.
 *
 * Widths returned are always `<= intrinsicPx`; 0 means "not rendered on the
 * first line".
 */
fun allocateSublineWidths(
    availablePx: Int,
    intrinsicPx: List<Int>,
    roles: List<SublineRole>,
    separatorPx: Int,
    shortMaxPx: Int = Int.MAX_VALUE,
    minSecondaryPx: Int = 1,
): List<Int> {
    val n = intrinsicPx.size
    if (n == 0) return emptyList()
    if (availablePx <= 0) return List(n) { 0 }
    val sep = separatorPx.coerceAtLeast(0)
    val role = (0 until n).map { roles.getOrElse(it) { SublineRole.SHORT } }
    val widths = IntArray(n)
    val active = BooleanArray(n) { intrinsicPx[it] > 0 }

    fun total(activeSet: BooleanArray): Int {
        var count = 0
        var sum = 0
        for (i in 0 until n) if (activeSet[i] && intrinsicPx[i] > 0) {
            count++
            sum += intrinsicPx[i]
        }
        return sum + sep * (count - 1).coerceAtLeast(0)
    }

    if (total(active) <= availablePx) return intrinsicPx.toList()

    // 1. TARGET moves whole to the second line.
    val targets = (0 until n).filter { active[it] && role[it] == SublineRole.TARGET }
    if (targets.isNotEmpty()) {
        for (i in targets) active[i] = false
        if (total(active) <= availablePx) {
            for (i in 0 until n) if (active[i]) widths[i] = intrinsicPx[i]
            return widths.toList()
        }
    }

    // 2. PRIMARY stays whole; if primaries alone overflow, scale them.
    val primaryIdx = (0 until n).filter { active[it] && role[it] == SublineRole.PRIMARY }
    fun fitPrimariesOnly() {
        for (i in 0 until n) if (active[i] && role[i] != SublineRole.PRIMARY) active[i] = false
        if (primaryIdx.isEmpty()) return
        val sepCost = sep * (primaryIdx.size - 1).coerceAtLeast(0)
        val usable = (availablePx - sepCost).coerceAtLeast(0)
        val primaryTotal = primaryIdx.sumOf { intrinsicPx[it] }
        if (usable <= 0 || primaryTotal <= 0) return
        if (primaryTotal <= usable) {
            primaryIdx.forEach { widths[it] = intrinsicPx[it] }
            return
        }
        // Shrink the longest primary first so a short status word (e.g. an
        // outcome promoted at fontScale 2.0) stays whole while the long app
        // name gives up width.
        val current = primaryIdx.associateWith { intrinsicPx[it] }.toMutableMap()
        var sum = primaryTotal
        val sorted = primaryIdx.sortedByDescending { intrinsicPx[it] }
        for (i in sorted) {
            if (sum <= usable) break
            val overflow = sum - usable
            val floor = minSecondaryPx.coerceAtMost(intrinsicPx[i])
            val cut = minOf(overflow, current.getValue(i) - floor)
            if (cut > 0) {
                current[i] = current.getValue(i) - cut
                sum -= cut
            }
        }
        if (sum <= usable) {
            primaryIdx.forEach { widths[it] = current.getValue(it) }
            return
        }
        // Still overflowing at the floor: scale proportionally as a fallback.
        var assigned = 0
        primaryIdx.forEachIndexed { order, i ->
            val w = if (order == primaryIdx.lastIndex) {
                (usable - assigned).coerceAtLeast(0)
            } else {
                ((usable.toLong() * intrinsicPx[i]) / primaryTotal).toInt()
            }.coerceAtMost(intrinsicPx[i])
            widths[i] = w
            assigned += w
        }
    }
    val primarySet = BooleanArray(n) { active[it] && role[it] == SublineRole.PRIMARY }
    if (total(primarySet) > availablePx) {
        fitPrimariesOnly()
        return widths.toList()
    }
    for (i in primaryIdx) widths[i] = intrinsicPx[i]

    // 3. Classify the remaining secondaries.
    val longIdx = (0 until n).filter {
        active[it] && role[it] == SublineRole.SHORT && intrinsicPx[it] > shortMaxPx
    }.sortedByDescending { intrinsicPx[it] }
    val shortIdx = (0 until n).filter {
        active[it] && role[it] == SublineRole.SHORT && intrinsicPx[it] <= shortMaxPx
    }.sortedByDescending { intrinsicPx[it] }

    fun fits(activeLongs: Collection<Int>, activeShorts: Collection<Int>, longWidths: Map<Int, Int>? = null): Boolean {
        var count = primaryIdx.size
        var sum = primaryIdx.sumOf { intrinsicPx[it] }
        for (i in activeShorts) { count++; sum += intrinsicPx[i] }
        for (i in activeLongs) {
            count++
            sum += longWidths?.get(i) ?: intrinsicPx[i]
        }
        if (count == 0) return true
        return sum + sep * (count - 1) <= availablePx
    }

    // 4. Shrink the longest long secondary first, down to the floor.
    val longWidths = mutableMapOf<Int, Int>()
    longIdx.forEach { longWidths[it] = intrinsicPx[it] }
    if (longIdx.isNotEmpty() && !fits(longIdx, shortIdx, longWidths)) {
        for (i in longIdx) {
            if (fits(longIdx, shortIdx, longWidths)) break
            val current = longWidths.getValue(i)
            // compute overflow against current map
            var count = primaryIdx.size + shortIdx.size + longIdx.size
            var sum = primaryIdx.sumOf { intrinsicPx[it] } +
                shortIdx.sumOf { intrinsicPx[it] } +
                longIdx.sumOf { longWidths.getValue(it) }
            val totalWidth = sum + sep * (count - 1).coerceAtLeast(0)
            val overflow = totalWidth - availablePx
            if (overflow <= 0) break
            val floor = minSecondaryPx.coerceAtMost(intrinsicPx[i])
            val newWidth = (current - overflow).coerceAtLeast(floor)
            longWidths[i] = newWidth
        }
    }
    if (longIdx.isNotEmpty() && fits(longIdx, shortIdx, longWidths)) {
        longIdx.forEach { widths[it] = longWidths.getValue(it) }
        shortIdx.forEach { widths[it] = intrinsicPx[it] }
        return widths.toList()
    }

    // Longs cannot fit even at their floor: drop them, then let short
    // secondaries yield whole (longest first) as the last step.
    val keptShorts = shortIdx.toMutableList()
    while (keptShorts.isNotEmpty() && !fits(emptyList(), keptShorts)) {
        keptShorts.removeAt(0)
    }
    if (fits(emptyList(), keptShorts)) {
        keptShorts.forEach { widths[it] = intrinsicPx[it] }
        return widths.toList()
    }

    // Still overflowing: primaries alone fit (checked above), so drop all
    // secondaries and keep primaries.
    return widths.toList()
}

/**
 * A structured secondary line: segments on one line, never wrapping.
 *
 * E3: a TARGET segment (e.g. the node a rule routes to) drops whole to a
 * second line when the first line overflows, with no separator and the row
 * grows taller. Other segments are middle-ellipsized (long secondaries) or
 * dropped whole (short secondaries).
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
    val shortMaxPx = with(density) { StarveilSpacing.sublineShortMaxWidth.roundToPx() }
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
        val effectiveRoles = effectiveSublineRoles(
            roles = visible.map { it.role },
            promoteWide = visible.map { it.wideIsPrimary },
            intrinsicPx = intrinsic,
            shortMaxPx = shortMaxPx,
        )
        val widths = if (!bounded || maxWidthPx <= 0) {
            intrinsic
        } else {
            allocateSublineWidths(
                availablePx = maxWidthPx,
                intrinsicPx = intrinsic,
                roles = effectiveRoles,
                separatorPx = sepPx,
                shortMaxPx = shortMaxPx,
            )
        }
        val movedTargets = visible.indices.filter { index ->
            effectiveRoles[index] == SublineRole.TARGET &&
                intrinsic[index] > 0 &&
                widths.getOrElse(index) { 0 } == 0
        }
        Column {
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
                            overflow = TextOverflow.Ellipsis,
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
            movedTargets.forEach { index ->
                val segment = visible[index]
                val full = intrinsic[index]
                if (bounded && maxWidthPx > 0 && full > maxWidthPx) {
                    MiddleEllipsisText(
                        text = segment.text,
                        style = segment.style,
                        color = segment.color,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Text(
                        text = segment.text,
                        style = segment.style,
                        color = segment.color,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip,
                    )
                }
            }
        }
    }
}
