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
        assertEquals(72f, StarveilSpacing.nodeCardHeight.value)
        assertEquals(16f, StarveilSpacing.pageMargin.value)
        assertEquals(14f, StarveilSpacing.cardInset.value)
        assertEquals(72f, StarveilSpacing.tileHeight.value)
        assertEquals(10f, StarveilSpacing.tileVerticalInset.value)
        assertEquals(20f, StarveilSpacing.tileTopRow.value)
        assertEquals(32f, StarveilSpacing.tileValueRow.value)
        assertEquals(48f, StarveilSpacing.historyRowHeight.value)
        assertEquals(52f, StarveilSpacing.buttonHeight.value)
        assertEquals(160f, StarveilSpacing.emptyStateHeight.value)
        assertEquals(8f, StarveilSpacing.exitStatusColumn.value)
        assertEquals(48f, StarveilSpacing.exitMetaWidth.value)
        assertEquals(78f, StarveilSpacing.exitMetaColumn.value)
        assertEquals(5f, StarveilSpacing.flagGap.value)
        assertEquals(44f, StarveilSpacing.protocolChipWidth.value)
        assertEquals(14f, StarveilSpacing.headerRowHeight.value)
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
    fun `the bottom bar label is 12sp over 16sp medium`() {
        assertEquals(12f, StarveilType.navLabel.fontSize.value)
        assertEquals(16f, StarveilType.navLabel.lineHeight.value)
        assertEquals(androidx.compose.ui.text.font.FontWeight.Medium, StarveilType.navLabel.fontWeight)
    }

    @Test
    fun `the reading measure is a measure, not a page width`() {
        val width = StarveilSpacing.readingWidth.value

        // Wide enough for a comfortable line on a phone, narrow enough that a
        // 1080p TV does not set a policy paragraph across the whole screen.
        assertTrue("reading width $width is too narrow", width >= 600f)
        assertTrue("reading width $width is too wide", width <= 720f)
    }

    @Test
    fun `home six-line and traffic tokens are the table`() {
        assertEquals(20f, StarveilSpacing.homeTrafficGap.value)
        assertEquals(48f, StarveilSpacing.homeTrafficGroupGap.value)
        assertEquals(12f, StarveilSpacing.homeIconTextGap.value)
        assertEquals(114f, StarveilSpacing.homeSubTrailingWidth.value)
        assertEquals(15f, StarveilType.trafficNumber.fontSize.value)
        assertEquals(24f, StarveilType.trafficNumber.lineHeight.value)
        assertEquals("tnum", StarveilType.trafficNumber.fontFeatureSettings)
        assertEquals(12.5f, StarveilType.trafficUnit.fontSize.value)
        assertEquals(24f, StarveilType.trafficUnit.lineHeight.value)
    }
}
