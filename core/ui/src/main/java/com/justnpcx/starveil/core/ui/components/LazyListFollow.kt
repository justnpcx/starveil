package com.justnpcx.starveil.core.ui.components

import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.withFrameNanos
import com.justnpcx.starveil.core.ui.theme.Motion

/**
 * Follows a re-ordered row to its new place in the list.
 *
 * First waits for the placement animation to settle — the visible items must
 * report the same index/offset snapshot for three consecutive frames, never a
 * fixed delay that reads an intermediate layout — then scrolls the least
 * amount needed to bring [index] fully inside the viewport. A row that is
 * already fully visible leaves the list untouched; a row above the viewport
 * aligns to the top edge and a row below aligns to the bottom edge.
 */
suspend fun LazyListState.animateToNearestFullyVisible(
    index: Int,
    itemHeightPx: Int,
    motionScale: Float = 1f,
) {
    awaitPlacementSettled()
    val visible = layoutInfo.visibleItemsInfo
    if (visible.isEmpty()) return
    val start = layoutInfo.viewportStartOffset
    val end = layoutInfo.viewportEndOffset
    val info = visible.firstOrNull { it.index == index }
    if (info != null) {
        val delta = when {
            info.offset < start -> info.offset - start
            info.offset + info.size > end -> info.offset + info.size - end
            else -> 0
        }
        if (delta != 0) {
            animateScrollBy(
                delta.toFloat(),
                animationSpec = Motion.standard(Motion.medium, motionScale),
            )
        }
        return
    }
    // Offscreen: estimate the travel from the visible row step, animate it
    // with the Motion token, then land exactly on the target edge. The
    // platform's animateScrollToItem has no animationSpec parameter, so it
    // cannot be driven by the ruler.
    val viewport = end - start
    val step = visible.zipWithNext()
        .map { it.second.offset - it.first.offset }
        .firstOrNull { it > 0 }
        ?: itemHeightPx
    val targetOffset = if (index < visible.first().index) {
        val first = visible.first()
        first.offset - (first.index - index) * step
    } else {
        val last = visible.last()
        last.offset + (index - last.index) * step
    }
    val alignOffset = if (index > visible.last().index) {
        -(viewport - itemHeightPx).coerceAtLeast(0)
    } else {
        0
    }
    val delta = (targetOffset + alignOffset) - start
    if (delta != 0) {
        animateScrollBy(
            delta.toFloat(),
            animationSpec = Motion.standard(Motion.medium, motionScale),
        )
    }
    scrollToItem(index, scrollOffset = alignOffset)
}

/**
 * Animates to the top of [index] with the Motion token, then lands exactly.
 * The same estimate-then-land approach as the follow helper.
 */
suspend fun LazyListState.animateToItem(
    index: Int,
    itemHeightPx: Int,
    motionScale: Float = 1f,
) {
    val visible = layoutInfo.visibleItemsInfo
    if (visible.isNotEmpty() && motionScale > 0f) {
        val start = layoutInfo.viewportStartOffset
        val first = visible.first()
        val last = visible.last()
        val step = visible.zipWithNext()
            .map { it.second.offset - it.first.offset }
            .firstOrNull { it > 0 }
            ?: itemHeightPx
        val targetOffset = if (index < first.index) {
            first.offset - (first.index - index) * step
        } else if (index > last.index) {
            last.offset + (index - last.index) * step
        } else {
            visible.firstOrNull { it.index == index }?.offset ?: start
        }
        val delta = targetOffset - start
        if (delta != 0) {
            animateScrollBy(
                delta.toFloat(),
                animationSpec = Motion.standard(Motion.medium, motionScale),
            )
        }
    }
    scrollToItem(index)
}

private suspend fun LazyListState.awaitPlacementSettled(stableFrames: Int = 3) {
    var previous: List<Pair<Int, Int>>? = null
    var stable = 0
    while (stable < stableFrames) {
        withFrameNanos { }
        val snapshot = layoutInfo.visibleItemsInfo.map { it.index to it.offset }
        if (snapshot == previous) {
            stable++
        } else {
            stable = 0
            previous = snapshot
        }
    }
}
