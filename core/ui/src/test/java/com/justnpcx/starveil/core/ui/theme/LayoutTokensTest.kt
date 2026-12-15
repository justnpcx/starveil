package com.justnpcx.starveil.core.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutTokensTest {

    @Test
    fun `the density rhythm is the table`() {
        // The ruler, as numbers: a change here is a design decision, and CI
        // should be the place it is noticed. Each value is anchored in the
        // comments in Spacing.kt (Material 3 / Apple HIG / engineering choice).
        assertEquals(48f, StarveilSpacing.touchTarget.value)
        assertEquals(48f, StarveilSpacing.menuRowHeight.value)
        assertEquals(56f, StarveilSpacing.rowHeight.value)
        assertEquals(56f, StarveilSpacing.entryRowHeight.value)
        assertEquals(64f, StarveilSpacing.nodeCardHeight.value)
        assertEquals(16f, StarveilSpacing.pageMargin.value)
        assertEquals(14f, StarveilSpacing.cardInset.value)
        assertEquals(72f, StarveilSpacing.tileHeight.value)
        assertEquals(48f, StarveilSpacing.historyRowHeight.value)
        assertEquals(52f, StarveilSpacing.buttonHeight.value)
        assertEquals(160f, StarveilSpacing.emptyStateHeight.value)
        assertEquals(8f, StarveilSpacing.groupTitleToCard.value)
        assertEquals(16f, StarveilSpacing.groupGap.value)
        assertEquals(12f, StarveilSpacing.cardGap.value)
        assertEquals(8f, StarveilSpacing.nodeCardGap.value)
        assertEquals(4f, StarveilSpacing.dataMainSubGap.value)
        assertEquals(52f, StarveilSpacing.inputFieldHeight.value)
        assertEquals(36f, StarveilSpacing.chipHeight.value)
    }

    @Test
    fun `the spacing scale is ordered and never looser than the group gap`() {
        // Bidirectional audit: a gap may not collapse into a hairline, and a
        // card gap may not grow past the group gap (that reads as two groups).
        assertTrue(StarveilSpacing.groupTitleToCard <= StarveilSpacing.cardGap)
        assertTrue(StarveilSpacing.cardGap <= StarveilSpacing.groupGap)
        assertTrue(StarveilSpacing.sm.value in 8f..16f)
        assertTrue(StarveilSpacing.md.value in 8f..16f)
        assertTrue(StarveilSpacing.lg.value in 8f..16f)
        assertTrue(StarveilSpacing.pageMargin == StarveilSpacing.lg)
        assertTrue(StarveilSpacing.cardInset < StarveilSpacing.lg)
        assertTrue(StarveilSpacing.dataMainSubGap >= StarveilSpacing.xxs)
        assertTrue(StarveilSpacing.dataMainSubGap < StarveilSpacing.sm)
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
