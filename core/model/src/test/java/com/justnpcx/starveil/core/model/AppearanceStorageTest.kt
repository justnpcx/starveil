package com.justnpcx.starveil.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppearanceStorageTest {

    @Test
    fun `a valid stored custom colour is kept and normalised`() {
        assertEquals("CUSTOM", resolveThemeSelection("CUSTOM", "CLAY", "cb30e0"))
        assertEquals("#CB30E0", resolveCustomThemeColor("cb30e0"))
        assertEquals("#CB30E0", resolveCustomThemeColor("#CB30E0"))
    }

    @Test
    fun `a corrupt stored custom colour falls back to mist purple`() {
        val bad = listOf("", "abc", "11223344", "not-hex", "#GGGGGG")
        bad.forEach { raw ->
            assertEquals(
                "selection for '$raw'",
                ThemeColor.DEFAULT.name,
                resolveThemeSelection("CUSTOM", "CLAY", raw),
            )
            assertEquals(
                "colour for '$raw'",
                ThemeColor.DEFAULT,
                resolveThemeColor("CUSTOM", "CLAY", raw),
            )
            assertNull("custom for '$raw'", resolveCustomThemeColor(raw))
        }
    }

    @Test
    fun `preset selections are unaffected by a missing custom colour`() {
        assertEquals("INK_BLUE", resolveThemeSelection("INK_BLUE", "INK_BLUE", null))
        assertEquals(ThemeColor.INK_BLUE, resolveThemeColor("INK_BLUE", "INK_BLUE", null))
        assertEquals("CLAY", resolveThemeSelection(null, "CLAY", null))
        assertEquals(ThemeColor.CLAY, resolveThemeColor(null, "CLAY", null))
    }
}
