package com.justnpcx.starveil.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CountryFlagsTest {

    @Test
    fun `a valid two letter code is normalised`() {
        assertEquals("US", CountryFlags.code("US"))
        assertEquals("HK", CountryFlags.code("hk"))
        assertEquals("JP", CountryFlags.code(" jp "))
    }

    @Test
    fun `anything that is not a two letter code is rejected`() {
        assertNull(CountryFlags.code(null))
        assertNull(CountryFlags.code(""))
        assertNull(CountryFlags.code("USA"))
        assertNull(CountryFlags.code("U1"))
    }

    @Test
    fun `the display name is the bare name, never a flag prefix`() {
        val known = Profile(
            name = "HY2+Reality",
            type = ProfileType.VLESS,
            server = "api.example.com",
            port = 443,
            country = "US",
        )
        assertEquals("HY2+Reality", known.displayName())
        assertEquals("HY2+Reality", known.copy(country = null).displayName())
        assertEquals("HY2+Reality", known.copy(country = "not a code").displayName())
    }
}
