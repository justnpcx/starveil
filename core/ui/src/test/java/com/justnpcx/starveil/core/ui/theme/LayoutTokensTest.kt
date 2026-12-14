package com.justnpcx.starveil.core.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutTokensTest {

    @Test
    fun `the density rhythm is the table`() {
        // The rhythm table, as numbers: a change here is a design decision,
        // and CI should be the place it is noticed.
        assertEquals(24f, StarveilSpacing.pageMargin.value)
        assertEquals(16f, StarveilSpacing.cardInset.value)
        assertEquals(8f, StarveilSpacing.groupTitleToCard.value)
        assertEquals(16f, StarveilSpacing.groupGap.value)
        assertEquals(12f, StarveilSpacing.cardGap.value)
        assertEquals(56f, StarveilSpacing.rowHeight.value)
        assertEquals(56f, StarveilSpacing.entryRowHeight.value)
    }

    @Test
    fun `the reading measure is a measure, not a page width`() {
        val width = StarveilSpacing.readingWidth.value

        // Wide enough for a comfortable line on a phone, narrow enough that a
        // 1080p TV does not set a policy paragraph across the whole screen.
        assertTrue("reading width $width is too narrow", width >= 600f)
        assertTrue("reading width $width is too wide", width <= 720f)
    }
}
