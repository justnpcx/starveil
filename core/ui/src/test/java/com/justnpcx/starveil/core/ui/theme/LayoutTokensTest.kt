package com.justnpcx.starveil.core.ui.theme

import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutTokensTest {

    @Test
    fun `the reading measure is a measure, not a page width`() {
        val width = StarveilSpacing.readingWidth.value

        // Wide enough for a comfortable line on a phone, narrow enough that a
        // 1080p TV does not set a policy paragraph across the whole screen.
        assertTrue("reading width $width is too narrow", width >= 600f)
        assertTrue("reading width $width is too wide", width <= 720f)
    }
}
