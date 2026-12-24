package com.justnpcx.starveil.core.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** E3 subline allocation: target drops to line 2, primaries stay, short yields last. */
class SegmentedSublineTest {

    @Test
    fun `everything fits and keeps its intrinsic width`() {
        val widths = allocateSublineWidths(
            availablePx = 300,
            intrinsicPx = listOf(60, 40, 80),
            roles = listOf(SublineRole.SHORT, SublineRole.PRIMARY, SublineRole.SHORT),
            separatorPx = 10,
        )
        assertEquals(listOf(60, 40, 80), widths)
    }

    @Test
    fun `target moves whole to the second line when the first line overflows`() {
        val widths = allocateSublineWidths(
            availablePx = 150,
            intrinsicPx = listOf(60, 40, 80),
            roles = listOf(SublineRole.SHORT, SublineRole.PRIMARY, SublineRole.TARGET),
            separatorPx = 10,
        )
        // 60 + 10 + 40 fits; the target is not deleted, it gets 0 here.
        assertEquals(listOf(60, 40, 0), widths)
    }

    @Test
    fun `wide outcome segment is promoted to primary before allocation`() {
        val roles = effectiveSublineRoles(
            roles = listOf(SublineRole.SHORT, SublineRole.PRIMARY, SublineRole.TARGET),
            promoteWide = listOf(true, false, false),
            intrinsicPx = listOf(200, 40, 80),
            shortMaxPx = 64,
        )
        assertEquals(listOf(SublineRole.PRIMARY, SublineRole.PRIMARY, SublineRole.TARGET), roles)
        val widths = allocateSublineWidths(
            availablePx = 250,
            intrinsicPx = listOf(200, 40, 80),
            roles = roles,
            separatorPx = 10,
            shortMaxPx = 64,
        )
        // Target drops; the promoted outcome keeps its full width beside the app.
        assertEquals(listOf(200, 40, 0), widths)
    }

    @Test
    fun `long secondary shrinks with middle ellipsis after target drops`() {
        val widths = allocateSublineWidths(
            availablePx = 160,
            intrinsicPx = listOf(200, 40, 80),
            roles = listOf(SublineRole.SHORT, SublineRole.PRIMARY, SublineRole.TARGET),
            separatorPx = 10,
            shortMaxPx = 64,
        )
        assertEquals(40, widths[1])
        assertEquals(0, widths[2])
        assertTrue(widths[0] in 1 until 200)
        assertTrue(widths.sum() + 10 <= 160)
    }

    @Test
    fun `no target overflow middle-ellipsizes the longest secondary`() {
        val widths = allocateSublineWidths(
            availablePx = 150,
            intrinsicPx = listOf(60, 40, 80),
            roles = listOf(SublineRole.SHORT, SublineRole.PRIMARY, SublineRole.SHORT),
            separatorPx = 10,
            shortMaxPx = 64,
        )
        assertEquals(40, widths[1])
        assertEquals(60, widths[0])
        assertEquals(30, widths[2])
        assertTrue(widths.sum() + 20 <= 150)
    }

    @Test
    fun `short secondary yields whole instead of a meaningless middle ellipsis`() {
        val widths = allocateSublineWidths(
            availablePx = 120,
            intrinsicPx = listOf(50, 100),
            roles = listOf(SublineRole.SHORT, SublineRole.PRIMARY),
            separatorPx = 10,
            shortMaxPx = 64,
        )
        assertEquals(listOf(0, 100), widths)
        assertTrue(widths.none { it in 1 until 50 })
    }

    @Test
    fun `short secondary yields last after a long secondary is sacrificed`() {
        val widths = allocateSublineWidths(
            availablePx = 130,
            intrinsicPx = listOf(100, 50, 60),
            roles = listOf(SublineRole.SHORT, SublineRole.SHORT, SublineRole.PRIMARY),
            separatorPx = 10,
            shortMaxPx = 64,
        )
        // The long secondary cannot fit even at its floor, so it is dropped
        // and the short segment stays whole.
        assertEquals(listOf(0, 50, 60), widths)
    }

    @Test
    fun `primaries alone overflow and are scaled without exceeding available`() {
        val widths = allocateSublineWidths(
            availablePx = 90,
            intrinsicPx = listOf(80, 60),
            roles = listOf(SublineRole.PRIMARY, SublineRole.PRIMARY),
            separatorPx = 10,
        )
        assertTrue(widths.sum() + 10 <= 90)
        assertTrue(widths[0] <= 80 && widths[1] <= 60)
        assertTrue(widths[0] > 0 && widths[1] > 0)
    }

    @Test
    fun `zero available width renders nothing`() {
        val widths = allocateSublineWidths(
            availablePx = 0,
            intrinsicPx = listOf(40, 40),
            roles = listOf(SublineRole.SHORT, SublineRole.PRIMARY),
            separatorPx = 8,
        )
        assertEquals(listOf(0, 0), widths)
    }

    @Test
    fun `empty input stays empty`() {
        assertEquals(emptyList<Int>(), allocateSublineWidths(100, emptyList(), emptyList(), 8))
    }
}
