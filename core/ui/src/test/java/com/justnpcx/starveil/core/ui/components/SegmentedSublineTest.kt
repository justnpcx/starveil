package com.justnpcx.starveil.core.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** S1 subline allocation: status word kept, secondary pieces shrink first. */
class SegmentedSublineTest {

    @Test
    fun `everything fits and keeps its intrinsic width`() {
        val widths = allocateSublineWidths(
            availablePx = 300,
            intrinsicPx = listOf(60, 40, 80),
            primary = listOf(false, true, false),
            separatorPx = 10,
        )
        assertEquals(listOf(60, 40, 80), widths)
    }

    @Test
    fun `primary segment stays whole while secondary segments shrink`() {
        // 150 available, 2 separators (20), primary 40 → 90 for 60 + 80.
        val widths = allocateSublineWidths(
            availablePx = 150,
            intrinsicPx = listOf(60, 40, 80),
            primary = listOf(false, true, false),
            separatorPx = 10,
        )
        assertEquals(40, widths[1])
        assertTrue(widths[0] in 1..60)
        assertTrue(widths[2] in 1..80)
        assertTrue(widths[0] < 60 && widths[2] < 80)
        assertTrue(widths.sum() + 20 <= 150)
    }

    @Test
    fun `a secondary too narrow to read is omitted and its separator freed`() {
        // primary 100, secondary 50 and 50, only 130 available, sep 10.
        val widths = allocateSublineWidths(
            availablePx = 130,
            intrinsicPx = listOf(50, 100, 50),
            primary = listOf(false, true, false),
            separatorPx = 10,
            minSecondaryPx = 20,
        )
        assertEquals(100, widths[1])
        assertTrue(widths[0] + widths[2] <= 30)
        assertEquals(0, widths.count { it in 1 until 20 })
    }

    @Test
    fun `primaries alone overflow and are scaled without exceeding available`() {
        val widths = allocateSublineWidths(
            availablePx = 90,
            intrinsicPx = listOf(80, 60),
            primary = listOf(true, true),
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
            primary = listOf(false, true),
            separatorPx = 8,
        )
        assertEquals(listOf(0, 0), widths)
    }

    @Test
    fun `empty input stays empty`() {
        assertEquals(emptyList<Int>(), allocateSublineWidths(100, emptyList(), emptyList(), 8))
    }
}
