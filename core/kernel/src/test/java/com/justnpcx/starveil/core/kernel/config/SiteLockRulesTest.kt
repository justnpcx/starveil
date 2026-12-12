package com.justnpcx.starveil.core.kernel.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SiteLockRulesTest {

    @Test
    fun `a resolved lock routes to its own outbound`() {
        val rule = SiteLockRules.emit(
            listOf(SiteLockRule(listOf("claude.ai"), "node-tokyo")),
        ).single()

        assertEquals(listOf("claude.ai"), rule["domain_suffix"])
        assertEquals("route", rule["action"])
        assertEquals("node-tokyo", rule["outbound"])
    }

    @Test
    fun `an unresolved lock rejects instead of falling through`() {
        val rule = SiteLockRules.emit(
            listOf(SiteLockRule(listOf("chatgpt.com", "openai.com"), null)),
        ).single()

        assertEquals("reject", rule["action"])
        assertNull(rule["outbound"])
        assertEquals(listOf("chatgpt.com", "openai.com"), rule["domain_suffix"])
    }

    @Test
    fun `an empty lock is not emitted`() {
        assertTrue(SiteLockRules.emit(listOf(SiteLockRule(emptyList(), "x"))).isEmpty())
        assertTrue(SiteLockRules.emit(listOf(SiteLockRule(listOf("  "), "x"))).isEmpty())
    }

    @Test
    fun `address ranges become their own ip_cidr rule`() {
        val rules = SiteLockRules.emit(
            listOf(
                SiteLockRule(
                    listOf("claude.ai", "160.79.104.0/23", "2606:4700::/32"),
                    "node-tokyo",
                ),
            ),
        )
        assertEquals(2, rules.size)
        assertEquals(listOf("claude.ai"), rules[0]["domain_suffix"])
        assertEquals(listOf("160.79.104.0/23", "2606:4700::/32"), rules[1]["ip_cidr"])
        assertEquals("route", rules[1]["action"])
        assertEquals("node-tokyo", rules[1]["outbound"])
    }

    @Test
    fun `an unresolved range lock still rejects`() {
        val rule = SiteLockRules.emit(
            listOf(SiteLockRule(listOf("160.79.104.0/23"), null)),
        ).single()
        assertEquals(listOf("160.79.104.0/23"), rule["ip_cidr"])
        assertEquals("reject", rule["action"])
    }

    @Test
    fun `locks keep their order and drop duplicate domains`() {
        val rules = SiteLockRules.emit(
            listOf(
                SiteLockRule(listOf("a.com", "a.com", " b.com "), "n1"),
                SiteLockRule(listOf("c.com"), null),
            ),
        )
        assertEquals(2, rules.size)
        assertEquals(listOf("a.com", "b.com"), rules[0]["domain_suffix"])
        assertEquals("reject", rules[1]["action"])
    }
}
