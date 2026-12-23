package com.justnpcx.starveil.core.ui.components

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

/** A3/E-A3: the segmented pill's offset mirrors in RTL. */
class SegmentedRtlTest {
    @Test
    fun `pill offset mirrors in RTL`() {
        assertEquals(10.dp, segmentedPillOffset(100.dp, 10.dp, 30.dp, isRtl = false))
        assertEquals(60.dp, segmentedPillOffset(100.dp, 10.dp, 30.dp, isRtl = true))
        assertEquals(70.dp, segmentedPillOffset(100.dp, 70.dp, 30.dp, isRtl = false))
        assertEquals(0.dp, segmentedPillOffset(100.dp, 70.dp, 30.dp, isRtl = true))
    }
}
