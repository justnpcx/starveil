package com.justnpcx.starveil.core.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** E2: landscape ring fit keeps the ring top inside the content box. */
class HomeRingLayoutTest {

    @Test
    fun `normal portrait keeps the 1_0_11 geometry exactly`() {
        val layout = homeRingLayout(
            windowHeightDp = 800f,
            contentTopDp = 100f,
            contentHeightDp = 620f,
        )
        val centerY = 800f * 0.42f - 100f
        val oldRingTop = centerY - ConnectionCoreGeometry.footprintHeightFor(220f) / 2f
        val oldNodeRowTop = centerY + 220f / 2f + 32f
        assertEquals(220f, layout.diameterDp, 0.001f)
        assertEquals(oldRingTop, layout.ringTopDp, 0.001f)
        assertEquals(oldNodeRowTop, layout.nodeRowTopDp, 0.001f)
        assertEquals(32f, layout.gapDp, 0.001f)
        assertFalse(layout.clampedTop)
        assertFalse(layout.shrunk)
    }

    @Test
    fun `landscape 393 window shrinks and squeezes the gap`() {
        val layout = homeRingLayout(
            windowHeightDp = 393f,
            contentTopDp = 92f,
            contentHeightDp = 247f,
        )
        assertTrue("ring top must not go above the content box", layout.ringTopDp >= 0f)
        assertEquals(16f, layout.gapDp, 0.001f)
        assertEquals(
            layout.visualBottomDp + 16f,
            layout.nodeRowTopDp,
            0.001f,
        )
        assertTrue(
            "name row bottom ${layout.nameRowBottomDp} must clear handle reserve",
            layout.nameRowBottomDp <= 247f - 56f + 0.001f,
        )
        assertTrue("diameter ${layout.diameterDp} must stay >= 96", layout.diameterDp >= 96f)
        assertTrue("diameter ${layout.diameterDp} should be near 112", layout.diameterDp in 96f..120f)
        assertTrue(layout.shrunk)
    }

    @Test
    fun `short split screen clamps the ring top to zero`() {
        // centerY is negative here, so rawTop < 0 and the ring top clamps to 0.
        val layout = homeRingLayout(
            windowHeightDp = 300f,
            contentTopDp = 200f,
            contentHeightDp = 240f,
        )
        assertEquals(0f, layout.ringTopDp, 0.001f)
        assertTrue(layout.clampedTop)
        assertTrue(layout.diameterDp >= 96f)
        assertEquals(layout.visualBottomDp + 16f, layout.nodeRowTopDp, 0.001f)
    }

    @Test
    fun `diameter never drops below 96 even when the box is tiny`() {
        val layout = homeRingLayout(
            windowHeightDp = 260f,
            contentTopDp = 100f,
            contentHeightDp = 120f,
        )
        assertEquals(96f, layout.diameterDp, 0.001f)
        assertTrue(layout.ringTopDp >= 0f)
        assertEquals(layout.visualBottomDp + 16f, layout.nodeRowTopDp, 0.001f)
    }

    @Test
    fun `fontScale 2 name row height feeds the same formula`() {
        val layout = homeRingLayout(
            windowHeightDp = 393f,
            contentTopDp = 92f,
            contentHeightDp = 320f,
            nameRowHeightDp = 80f,
        )
        assertTrue(layout.ringTopDp >= 0f)
        assertEquals(layout.visualBottomDp + 16f, layout.nodeRowTopDp, 0.001f)
        assertEquals(layout.nodeRowTopDp + 80f, layout.nameRowBottomDp, 0.001f)
        assertTrue(layout.nameRowBottomDp <= 320f - 56f + 0.001f)
    }
}
