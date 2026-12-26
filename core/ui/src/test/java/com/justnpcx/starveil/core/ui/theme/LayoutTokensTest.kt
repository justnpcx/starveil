package com.justnpcx.starveil.core.ui.theme

import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutTokensTest {

    @Test
    fun `the Z13 density ruler is the table`() {
        assertEquals(48f, StarveilSpacing.touchTarget.value)
        assertEquals(48f, StarveilSpacing.menuRowHeight.value)
        assertEquals(60f, StarveilSpacing.rowHeight.value)
        assertEquals(60f, StarveilSpacing.entryRowHeight.value)
        assertEquals(56f, StarveilSpacing.secondaryRowHeight.value)
        assertEquals(72f, StarveilSpacing.nodeCardHeight.value)
        assertEquals(16f, StarveilSpacing.pageMargin.value)
        assertEquals(16f, StarveilSpacing.cardInset.value)
        assertEquals(8f, StarveilSpacing.groupLabelToCard.value)
        assertEquals(24f, StarveilSpacing.groupGap.value)
        assertEquals(20f, StarveilSpacing.titleToContent.value)
        assertEquals(12f, StarveilSpacing.controlStack.value)
        assertEquals(96f, StarveilSpacing.groupNameMinWidth.value)
        assertEquals(12f, StarveilSpacing.cardGap.value)
        assertEquals(8f, StarveilSpacing.nodeCardGap.value)
        assertEquals(4f, StarveilSpacing.dataMainSubGap.value)
        assertEquals(52f, StarveilSpacing.buttonHeight.value)
        assertEquals(40f, StarveilSpacing.chipHeight.value)
        assertEquals(36f, StarveilSpacing.pillActionHeight.value)
        assertEquals(28f, StarveilSpacing.ruleOrderDiscSize.value)
        assertEquals(36f, StarveilSpacing.ruleOrderDiscMaxSize.value)
        assertEquals(1f, StarveilSpacing.ruleOrderDiscStroke.value)
        assertEquals(3f, StarveilSpacing.ruleOrderDiscDashOn.value)
        assertEquals(2f, StarveilSpacing.ruleOrderDiscDashOff.value)
        assertEquals(8f, StarveilSpacing.ruleOrderDiscInfinityInk.value)
        assertEquals(66f, StarveilSpacing.dockHeight.value)
        assertEquals(56f, StarveilSpacing.topBarHeight.value)
        // A (z45①): secondary pages get the 52dp bar + 12dp gap; top-level
        // keeps 56/20 untouched.
        assertEquals(52f, StarveilSpacing.secondaryTopBarHeight.value)
        assertEquals(12f, StarveilSpacing.secondaryTitleToContent.value)
    }

    @Test
    fun `the spacing scale is ordered and on the 8dp grid`() {
        assertTrue(StarveilSpacing.groupLabelToCard <= StarveilSpacing.cardGap)
        assertTrue(StarveilSpacing.cardGap <= StarveilSpacing.groupGap)
        assertTrue(StarveilSpacing.controlStack <= StarveilSpacing.groupGap)
        assertTrue(StarveilSpacing.groupLabelToCard <= StarveilSpacing.titleToContent)
        assertTrue(StarveilSpacing.sm.value in 8f..16f)
        assertTrue(StarveilSpacing.md.value in 8f..16f)
        assertTrue(StarveilSpacing.lg.value in 8f..16f)
        assertEquals(StarveilSpacing.lg, StarveilSpacing.pageMargin)
        assertEquals(StarveilSpacing.lg, StarveilSpacing.cardInset)
        assertTrue(StarveilSpacing.dataMainSubGap >= StarveilSpacing.xxs)
        assertTrue(StarveilSpacing.dataMainSubGap < StarveilSpacing.sm)
    }

    @Test
    fun `Z13 dock tokens are the table`() {
        assertEquals(18f, StarveilSpacing.dockIndicatorWidth.value)
        assertEquals(2f, StarveilSpacing.dockIndicatorHeight.value)
        assertEquals(1f, StarveilSpacing.dockIndicatorCorner.value)
        assertEquals(38f, StarveilSpacing.dockFadeHeight.value)
    }

    @Test
    fun `B2 node row cluster tokens are the table`() {
        assertEquals(34f, StarveilSpacing.nodeRowStarWidth.value)
        assertEquals(56f, StarveilSpacing.nodePillWidth.value)
        // B2: cluster is star + pill = 90dp (the 34dp overflow column is gone).
        assertEquals(90f, (StarveilSpacing.nodeRowStarWidth + StarveilSpacing.nodePillWidth).value)
    }

    @Test
    fun `Z13 home row tokens are the table`() {
        assertEquals(0.42f, StarveilSpacing.homeRingCenterFraction, 0.0001f)
        assertEquals(32f, StarveilSpacing.homeNodeNameGap.value)
        assertEquals(44f, StarveilSpacing.homeNodeNameRowHeight.value)
        assertEquals(4f, StarveilSpacing.homeNodeLatencyGap.value)
        assertEquals(88f, StarveilSpacing.homeNodeNameDecorOverhead.value)
        assertEquals(160f, StarveilSpacing.homeNodeNameMinWidth.value)
        assertEquals(328f, StarveilSpacing.homeNodeNameMaxWidth.value)
        assertEquals(1f, StarveilSpacing.homeNodeLineHeight.value)
        assertEquals(10f, StarveilSpacing.homeNodeLineMinWidth.value)
        assertEquals(4f, StarveilSpacing.homeNodeDiamondSize.value)
        assertEquals(6f, StarveilSpacing.homeNodeDecorGap.value)
        assertEquals(12f, StarveilSpacing.homeNodeDiamondTextGap.value)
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
    fun `Z13 type scale is the converged table`() {
        assertEquals(34f, StarveilType.display.fontSize.value)
        assertEquals("tnum", StarveilType.display.fontFeatureSettings)
        assertEquals(13f, StarveilType.ringStateWord.fontSize.value)
        assertEquals(22f, StarveilType.pageTitle.fontSize.value)
        assertEquals(28f, StarveilType.pageTitle.lineHeight.value)
        assertEquals(FontWeight.SemiBold, StarveilType.pageTitle.fontWeight)
        assertEquals(20f, StarveilType.subPageTitle.fontSize.value)
        assertEquals(25f, StarveilType.subPageTitle.lineHeight.value)
        assertEquals(FontWeight.SemiBold, StarveilType.subPageTitle.fontWeight)
        assertEquals(17f, StarveilType.dialogTitle.fontSize.value)
        assertEquals(22f, StarveilType.dialogTitle.lineHeight.value)
        assertEquals(FontWeight.SemiBold, StarveilType.dialogTitle.fontWeight)
        assertEquals(15f, StarveilType.rowTitle.fontSize.value)
        assertEquals(20f, StarveilType.rowTitle.lineHeight.value)
        assertEquals(FontWeight.Medium, StarveilType.rowTitle.fontWeight)
        assertEquals(12.5f, StarveilType.rowSub.fontSize.value)
        assertEquals(18f, StarveilType.rowSub.lineHeight.value)
        assertEquals(12.5f, StarveilType.mono.fontSize.value)
        assertEquals("tnum", StarveilType.mono.fontFeatureSettings)
        assertEquals(12f, StarveilType.groupLabel.fontSize.value)
        assertEquals(11f, StarveilType.tech.fontSize.value)
        assertEquals(12f, StarveilType.footnote.fontSize.value)
        assertEquals(11f, StarveilType.caption.fontSize.value)
        assertEquals(13f, StarveilType.caption.lineHeight.value)
        assertEquals(15f, StarveilType.button.fontSize.value)
        assertEquals(20f, StarveilType.numInline.fontSize.value)
        assertEquals(13f, StarveilType.navLabel.fontSize.value)
        assertEquals(18f, StarveilType.navLabel.lineHeight.value)
        assertEquals(FontWeight.Medium, StarveilType.navLabel.fontWeight)
        // Weights are only 400 / 500 / 600 across the scale.
        val allowed = setOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold)
        listOf(
            StarveilType.display, StarveilType.ringStateWord, StarveilType.pageTitle,
            StarveilType.subPageTitle, StarveilType.dialogTitle, StarveilType.rowTitle,
            StarveilType.rowSub, StarveilType.mono, StarveilType.groupLabel, StarveilType.tech,
            StarveilType.footnote, StarveilType.caption, StarveilType.button,
            StarveilType.numInline, StarveilType.navLabel,
        ).forEach { assertTrue(it.fontWeight in allowed) }
    }

    @Test
    fun `Material typography maps all fifteen slots`() {
        val t = StarveilTypography
        assertEquals(StarveilType.display, t.displayLarge)
        assertEquals(StarveilType.display, t.displayMedium)
        assertEquals(StarveilType.numInline, t.displaySmall)
        assertEquals(StarveilType.pageTitle, t.headlineLarge)
        assertEquals(StarveilType.subPageTitle, t.headlineMedium)
        assertEquals(StarveilType.dialogTitle, t.headlineSmall)
        assertEquals(StarveilType.pageTitle, t.titleLarge)
        assertEquals(StarveilType.dialogTitle, t.titleMedium)
        assertEquals(StarveilType.rowTitle, t.titleSmall)
        assertEquals(StarveilType.rowTitle, t.bodyLarge)
        assertEquals(StarveilType.rowSub, t.bodyMedium)
        assertEquals(StarveilType.footnote, t.bodySmall)
        assertEquals(StarveilType.button, t.labelLarge)
        assertEquals(StarveilType.rowSub, t.labelMedium)
        assertEquals(StarveilType.caption, t.labelSmall)
        assertEquals(17f, t.headlineSmall.fontSize.value)
    }

    @Test
    fun `Z13 radius tokens are the table`() {
        assertTrue(StarveilShapes.card == StarveilShapes.dialog)
        assertTrue(StarveilShapes.card == StarveilShapes.block)
        assertTrue(StarveilShapes.menu == StarveilShapes.snackbar)
    }

    @Test
    fun `the reading measure is a measure, not a page width`() {
        val width = StarveilSpacing.readingWidth.value
        assertTrue("reading width $width is too narrow", width >= 600f)
        assertTrue("reading width $width is too wide", width <= 720f)
    }
}
