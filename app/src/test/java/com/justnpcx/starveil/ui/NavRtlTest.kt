package com.justnpcx.starveil.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** E-A3: the secondary push slide mirrors in RTL. */
class NavRtlTest {
    @Test
    fun `push offset mirrors in RTL`() {
        assertEquals(72, navPushOffsetPx(72, isRtl = false))
        assertEquals(-72, navPushOffsetPx(72, isRtl = true))
        assertEquals(0, navPushOffsetPx(0, isRtl = true))
    }
}
