package com.justnpcx.starveil.core.ui.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** G1/A1: swipe-delete judgement, including the RTL mirror. */
class SwipeDeleteTest {
    @Test
    fun `delete direction is left in LTR and mirrored to the right in RTL`() {
        assertTrue(SwipeDelete.isDeleteDirection(-40f, isRtl = false))
        assertFalse(SwipeDelete.isDeleteDirection(40f, isRtl = false))
        assertTrue(SwipeDelete.isDeleteDirection(40f, isRtl = true))
        assertFalse(SwipeDelete.isDeleteDirection(-40f, isRtl = true))
    }

    @Test
    fun `system back edge is the start edge and mirrors in RTL`() {
        // LTR: left edge owns the gesture.
        assertTrue(SwipeDelete.isSystemBackEdge(startXDp = 10f, widthDp = 360f, isRtl = false))
        assertFalse(SwipeDelete.isSystemBackEdge(startXDp = 100f, widthDp = 360f, isRtl = false))
        // RTL: the back edge is on the right.
        assertTrue(SwipeDelete.isSystemBackEdge(startXDp = 350f, widthDp = 360f, isRtl = true))
        assertFalse(SwipeDelete.isSystemBackEdge(startXDp = 260f, widthDp = 360f, isRtl = true))
    }

    @Test
    fun `RTL right swipe outside the back edge deletes`() {
        assertTrue(SwipeDelete.shouldSwipeDelete(dx = 90f, dy = 5f, startXDp = 150f, widthDp = 360f, isRtl = true))
        // Same geometry starting in the RTL back edge belongs to the system.
        assertFalse(SwipeDelete.shouldSwipeDelete(dx = 90f, dy = 5f, startXDp = 350f, widthDp = 360f, isRtl = true))
        // Left swipe in RTL is not the delete direction.
        assertFalse(SwipeDelete.shouldSwipeDelete(dx = -90f, dy = 5f, startXDp = 150f, widthDp = 360f, isRtl = true))
    }

    @Test
    fun `diagonal over thirty degrees and short travel do not delete`() {
        assertFalse(SwipeDelete.isHorizontalEnough(dx = -10f, dy = 20f))
        assertTrue(SwipeDelete.isHorizontalEnough(dx = -10f, dy = 5f))
        assertFalse(SwipeDelete.crossesThreshold(71.9f))
        assertTrue(SwipeDelete.crossesThreshold(72f))
        assertTrue(SwipeDelete.crossesThreshold(-72f))
        assertEquals(72f, SwipeDelete.thresholdDp)
    }
}
