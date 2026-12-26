package com.justnpcx.starveil.widget

import android.graphics.Paint
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 1.0.15 E P1-2: the two Glance single-line labels are ellipsized to width. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetEllipsizeTest {

    @Test
    fun `long widget labels end with an ellipsis within the available width`() {
        val paint = Paint().apply { textSize = 39f }
        val long = "Connected through Hong Kong HKT IPv6 Vision 443"
        val out = ellipsizeWidgetLine(long, maxWidthPx = 180, textSizePx = 39f)
        assertTrue("long label is shortened: $out", out.length < long.length)
        assertTrue("long label ends with ellipsis: $out", out.endsWith("\u2026"))
        assertTrue(
            "ellipsized label fits width: ${paint.measureText(out)}",
            paint.measureText(out) <= 180f + 1f,
        )
    }

    @Test
    fun `short widget labels and zero width are left untouched`() {
        val short = "Tap to connect"
        assertEquals(short, ellipsizeWidgetLine(short, maxWidthPx = 600, textSizePx = 33f))
        assertEquals(short, ellipsizeWidgetLine(short, maxWidthPx = 0, textSizePx = 33f))
    }
}
