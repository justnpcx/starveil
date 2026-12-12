package com.justnpcx.starveil.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SiteLockTargetTest {

    @Test
    fun `a plain suffix survives`() {
        assertEquals("claude.ai", normalizeSiteLockTarget("claude.ai"))
    }

    @Test
    fun `a pasted URL becomes its host`() {
        assertEquals("claude.ai", normalizeSiteLockTarget("https://claude.ai/chat?x=1#top"))
    }

    @Test
    fun `case, wildcard and the trailing dot are normalised`() {
        assertEquals("example.com", normalizeSiteLockTarget("*.Example.COM."))
    }

    @Test
    fun `a range is kept as a range`() {
        assertEquals("160.79.104.0/23", normalizeSiteLockTarget("160.79.104.0/23"))
    }

    @Test
    fun `a bare address is not a lock`() {
        assertNull(normalizeSiteLockTarget("1.2.3.4"))
        assertNull(normalizeSiteLockTarget("2001:db8::1"))
    }

    @Test
    fun `nonsense is rejected`() {
        assertNull(normalizeSiteLockTarget(""))
        assertNull(normalizeSiteLockTarget("   "))
        assertNull(normalizeSiteLockTarget("localhost"))
        assertNull(normalizeSiteLockTarget("exa mple.com"))
        assertNull(normalizeSiteLockTarget("claude.ai:443"))
        assertNull(normalizeSiteLockTarget("-bad.example.com"))
    }
}
