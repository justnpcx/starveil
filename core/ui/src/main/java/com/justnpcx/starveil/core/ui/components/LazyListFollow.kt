package com.justnpcx.starveil.core.ui.components

import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.withFrameNanos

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
suspend fun LazyListState.animateToNearestFullyVisible(index: Int, itemHeightPx: Int) {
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
        if (delta != 0) animateScrollBy(delta.toFloat())
        return
    }
    if (index < visible.first().index) {
        animateScrollToItem(index)
    } else if (index > visible.last().index) {
        val viewport = end - start
        animateScrollToItem(index, scrollOffset = -(viewport - itemHeightPx).coerceAtLeast(0))
    } else {
        animateScrollToItem(index)
    }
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
