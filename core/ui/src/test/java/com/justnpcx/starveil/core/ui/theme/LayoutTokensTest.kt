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
    fun `Z7 home rhythm, panel and six-line tokens are the table`() {
        // §1 breathing rhythm: 56 + 20 + 240 + 28 + 232 + 44 + 66 = 686.
        assertEquals(56f, StarveilSpacing.topBarHeight.value)
        assertEquals(20f, StarveilSpacing.homeTitleToRing.value)
        assertEquals(240f, StarveilSpacing.homeRingZoneHeight.value)
        assertEquals(28f, StarveilSpacing.homeRingToPanel.value)
        assertEquals(44f, StarveilSpacing.homePanelToBottom.value)
        assertEquals(64f, StarveilSpacing.homePanelToBottomMax.value)
        assertEquals(16f, StarveilSpacing.homePanelToBottomMin.value)
        assertEquals(232f, StarveilSpacing.homePanelHeight.value)
        assertEquals(686f, 56f + 20f + 240f + 28f + 232f + 44f + 66f)
        // Panel rows: node 64 / subscription 80 / history 52, zero gap.
        assertEquals(64f, StarveilSpacing.homeNodeRowHeight.value)
        assertEquals(80f, StarveilSpacing.homeSubRowHeight.value)
        assertEquals(52f, StarveilSpacing.homeHistoryRowHeight.value)
        assertEquals(232f, 18f * 2f + 64f + 80f + 52f)
        // Six-line grid: 14 / 62 / 164 / 178 / 226 / 314 inside 328dp.
        assertEquals(14f, StarveilSpacing.cardInset.value)
        assertEquals(32f, StarveilSpacing.homeIcon.value)
        assertEquals(16f, StarveilSpacing.homeIconTextGap.value)
        assertEquals(62f, 14f + 32f + 16f)
        assertEquals(50f, StarveilSpacing.homeNodePillWidth.value)
        assertEquals(110f, StarveilSpacing.homeSubTrailingWidth.value)
        assertEquals(48f, StarveilSpacing.homePanelHairlineInset.value)
        assertEquals(48f, StarveilSpacing.homeRefreshTouch.value)
    }

    @Test
    fun `Z7 type scale is the table`() {
        assertEquals(28f, StarveilType.tabTitle.fontSize.value)
        assertEquals(androidx.compose.ui.text.font.FontWeight.Bold, StarveilType.tabTitle.fontWeight)
        assertEquals(16f, StarveilType.tileHero.fontSize.value)
        assertEquals(14f, StarveilType.tileTitle.fontSize.value)
        assertEquals(12.5f, StarveilType.tileMono.fontSize.value)
        assertEquals(12.5f, StarveilType.tileSection.fontSize.value)
        assertEquals(11.5f, StarveilType.tileLabel.fontSize.value)
        assertEquals(11.5f, StarveilType.tileMeta.fontSize.value)
        assertEquals(11.5f, StarveilType.tileMetaMono.fontSize.value)
        assertEquals(13.5f, StarveilType.tileIp.fontSize.value)
        assertEquals(14f, StarveilType.tileValue.fontSize.value)
        assertEquals(14f, StarveilType.tileValueNumber.fontSize.value)
        assertEquals("tnum", StarveilType.tileValueNumber.fontFeatureSettings)
    }

    @Test
    fun `Z12 home tokens are the table`() {
        assertEquals(0.42f, StarveilSpacing.homeRingCenterFraction, 0.0001f)
        assertEquals(32f, StarveilSpacing.homeNodeNameGap.value)
        assertEquals(28f, StarveilSpacing.homeNodeNameRowHeight.value)
        assertEquals(328f, StarveilSpacing.homeNodeNameMaxWidth.value)
        assertEquals(1f, StarveilSpacing.homeNodeLineHeight.value)
        assertEquals(10f, StarveilSpacing.homeNodeLineMinWidth.value)
        assertEquals(4f, StarveilSpacing.homeNodeDiamondSize.value)
        assertEquals(6f, StarveilSpacing.homeNodeDecorGap.value)
        assertEquals(120f, StarveilSpacing.homeNodeSkeletonWidth.value)
        assertEquals(14f, StarveilSpacing.homeNodeSkeletonHeight.value)
        assertEquals(36f, StarveilSpacing.homeHandleWidth.value)
        assertEquals(4f, StarveilSpacing.homeHandleHeight.value)
        assertEquals(48f, StarveilSpacing.homeHandleTouchHeight.value)
        assertEquals(24f, StarveilSpacing.sheetGroupGap.value)
        assertEquals(2f, StarveilSpacing.sheetProgressHeight.value)
        assertEquals(48f, StarveilSpacing.sheetRefreshTouch.value)
        assertEquals(0.92f, StarveilSpacing.sheetBackgroundAlpha, 0.0001f)
        assertEquals(28f, StarveilSpacing.sheetCountryWidth.value)
        assertEquals(48f, StarveilSpacing.historyRowHeight.value)
    }

    @Test
    fun `Z12 type scale is the table`() {
        assertEquals(14f, StarveilType.homeNodeName.fontSize.value)
        assertEquals(androidx.compose.ui.text.font.FontWeight.Medium, StarveilType.homeNodeName.fontWeight)
        assertEquals(13f, StarveilType.homeNodeLatency.fontSize.value)
        assertEquals(16f, StarveilType.sheetNodeName.fontSize.value)
        assertEquals(androidx.compose.ui.text.font.FontWeight.SemiBold, StarveilType.sheetNodeName.fontWeight)
        assertEquals(13f, StarveilType.sheetSectionTitle.fontSize.value)
        assertEquals(14f, StarveilType.sheetValue.fontSize.value)
        assertEquals(12.5f, StarveilType.sheetMono.fontSize.value)
        assertEquals(13f, StarveilType.sheetRateMono.fontSize.value)
        assertEquals(12f, StarveilType.navLabel.fontSize.value)
    }
}
