package com.justnpcx.starveil.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CountryFlagsTest {

    @Test
    fun `a code becomes its flag`() {
        assertEquals("🇺🇸", CountryFlags.flag("US"))
        assertEquals("🇭🇰", CountryFlags.flag("hk"))
        assertEquals("🇯🇵", CountryFlags.flag("JP"))
    }

    @Test
    fun `anything that is not a two letter code has no flag`() {
        assertNull(CountryFlags.flag(null))
        assertNull(CountryFlags.flag(""))
        assertNull(CountryFlags.flag("USA"))
        assertNull(CountryFlags.flag("U1"))
    }

    @Test
    fun `a region name needs a real code`() {
        assertNull(CountryFlags.regionName(null))
        assertNull(CountryFlags.regionName(""))
        assertNull(CountryFlags.regionName("USA"))
        assertNull(CountryFlags.regionName("not a code"))
        val us = CountryFlags.regionName("US")
        assertEquals(true, us != null && us.startsWith("🇺🇸"))
    }

    @Test
    fun `the display name carries the flag only when the country is known`() {
        val known = Profile(
            name = "HY2+Reality",
            type = ProfileType.VLESS,
            server = "api.example.com",
            port = 443,
            country = "US",
        )
        assertEquals("🇺🇸 HY2+Reality", known.displayName())

        // No country means no mark: there is no placeholder flag any more.
        // The resolver places a node or leaves it bare.
        assertEquals("HY2+Reality", known.copy(country = null).displayName())
        assertEquals("HY2+Reality", known.copy(country = "not a code").displayName())
    }
}
