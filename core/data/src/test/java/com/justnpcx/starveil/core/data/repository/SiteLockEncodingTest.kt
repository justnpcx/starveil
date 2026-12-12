package com.justnpcx.starveil.core.data.repository

import org.junit.Assert.assertEquals
import org.junit.Test

class SiteLockEncodingTest {

    @Test
    fun `domains are trimmed, deduplicated and joined`() {
        assertEquals(
            "claude.ai;chatgpt.com",
            SiteLockRepository.encodeDomains(listOf(" claude.ai ", "chatgpt.com", "claude.ai", "")),
        )
    }

    @Test
    fun `decoding splits and trims`() {
        assertEquals(
            listOf("claude.ai", "chatgpt.com"),
            SiteLockRepository.decodeDomains("claude.ai; chatgpt.com ;"),
        )
    }

    @Test
    fun `a round trip is stable`() {
        val domains = listOf("a.com", "b.com")
        assertEquals(domains, SiteLockRepository.decodeDomains(SiteLockRepository.encodeDomains(domains)))
    }
}
