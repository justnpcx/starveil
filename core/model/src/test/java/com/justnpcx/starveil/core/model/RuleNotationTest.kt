package com.justnpcx.starveil.core.model

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleNotationTest {

    @Test
    fun `four kinds map to their display notation`() {
        assertEquals("*.example.com", RuleMatcher(MatcherKind.DOMAIN_SUFFIX, "example.com").notation())
        assertEquals("example.com", RuleMatcher(MatcherKind.DOMAIN, "example.com").notation())
        assertEquals("*ads*", RuleMatcher(MatcherKind.DOMAIN_KEYWORD, "ads").notation())
        assertEquals("10.0.0.0/24", RuleMatcher(MatcherKind.IP_CIDR, "10.0.0.0/24").notation())
        assertEquals("*.example.com", ruleNotation(MatcherKind.DOMAIN_SUFFIX, "example.com"))
        // Storage encoding is untouched by the display notation.
        assertEquals("domain_suffix:example.com", RuleMatcher(MatcherKind.DOMAIN_SUFFIX, "example.com").encode())
    }

    @Test
    fun `stripping removes the typed notation and never changes the kind`() {
        assertEquals("example.com", stripRuleInput(MatcherKind.DOMAIN_SUFFIX, "*.example.com"))
        assertEquals("example.com", stripRuleInput(MatcherKind.DOMAIN_SUFFIX, "example.com"))
        assertEquals("example.com", stripRuleInput(MatcherKind.DOMAIN, "*.example.com"))
        assertEquals("example.com", stripRuleInput(MatcherKind.DOMAIN, "example.com"))
        assertEquals("", stripRuleInput(MatcherKind.DOMAIN_SUFFIX, "*"))
        assertEquals("", stripRuleInput(MatcherKind.DOMAIN_SUFFIX, "*."))
        assertEquals("", stripRuleInput(MatcherKind.DOMAIN_SUFFIX, "**"))
        assertEquals("", stripRuleInput(MatcherKind.DOMAIN, "*"))
        assertEquals("", stripRuleInput(MatcherKind.DOMAIN, "*."))
        assertEquals("", stripRuleInput(MatcherKind.DOMAIN, "**"))
        // Trailing star is not stripped for domains: validation rejects it.
        assertEquals("example.com*", stripRuleInput(MatcherKind.DOMAIN_SUFFIX, "example.com*"))
        assertEquals("example.com*", stripRuleInput(MatcherKind.DOMAIN, "example.com*"))

        assertEquals(".", stripRuleInput(MatcherKind.DOMAIN_KEYWORD, "*."))
        assertEquals("*a*", stripRuleInput(MatcherKind.DOMAIN_KEYWORD, "**a**"))
        assertEquals("a", stripRuleInput(MatcherKind.DOMAIN_KEYWORD, "a*"))
        assertEquals("a", stripRuleInput(MatcherKind.DOMAIN_KEYWORD, "*a*"))
        assertEquals("a*b", stripRuleInput(MatcherKind.DOMAIN_KEYWORD, "a*b"))
        assertEquals("", stripRuleInput(MatcherKind.DOMAIN_KEYWORD, "*"))
        assertEquals("", stripRuleInput(MatcherKind.DOMAIN_KEYWORD, "**"))

        assertEquals("10.0.0.0/24", stripRuleInput(MatcherKind.IP_CIDR, "10.0.0.0/24"))
        assertEquals("10.0.0.0/24*", stripRuleInput(MatcherKind.IP_CIDR, "10.0.0.0/24*"))
        // trim is the first pipeline step, so surrounding spaces are gone too.
        assertEquals("10.0.0.0/24", stripRuleInput(MatcherKind.IP_CIDR, " 10.0.0.0/24 "))
    }

    @Test
    fun `normalisation lowercases domains only`() {
        assertEquals("example.com", normalizeRuleInput(MatcherKind.DOMAIN_SUFFIX, "*.Example.COM"))
        assertEquals("example.com", normalizeRuleInput(MatcherKind.DOMAIN, "*.Example.COM"))
        assertEquals("Ads", normalizeRuleInput(MatcherKind.DOMAIN_KEYWORD, "*Ads*"))
        assertEquals("10.0.0.0/24", normalizeRuleInput(MatcherKind.IP_CIDR, "10.0.0.0/24"))
    }

    @Test
    fun `lone stars under domain kinds read as required, not invalid`() {
        for (kind in listOf(MatcherKind.DOMAIN, MatcherKind.DOMAIN_SUFFIX)) {
            assertEquals(RuleInputError.REQUIRED, validateRuleInput(kind, ""))
            assertEquals(RuleInputError.REQUIRED, validateRuleInput(kind, "   "))
            assertEquals(RuleInputError.REQUIRED, validateRuleInput(kind, "*"))
            assertEquals(RuleInputError.REQUIRED, validateRuleInput(kind, "*."))
            assertEquals(RuleInputError.REQUIRED, validateRuleInput(kind, "**"))
            assertNull(validateRuleInput(kind, "*.example.com"))
            assertNull(validateRuleInput(kind, "example.com"))
            assertEquals(RuleInputError.INVALID_DOMAIN, validateRuleInput(kind, "example.com*"))
            assertEquals(RuleInputError.INVALID_DOMAIN, validateRuleInput(kind, "bad domain"))
        }
    }

    @Test
    fun `keyword and cidr boundaries`() {
        assertEquals(RuleInputError.REQUIRED, validateRuleInput(MatcherKind.DOMAIN_KEYWORD, "*"))
        assertEquals(RuleInputError.REQUIRED, validateRuleInput(MatcherKind.DOMAIN_KEYWORD, "**"))
        assertNull(validateRuleInput(MatcherKind.DOMAIN_KEYWORD, "*."))
        assertNull(validateRuleInput(MatcherKind.DOMAIN_KEYWORD, "**a**"))
        assertNull(validateRuleInput(MatcherKind.DOMAIN_KEYWORD, "a*b"))
        assertNull(validateRuleInput(MatcherKind.DOMAIN_KEYWORD, "Ads"))

        assertNull(validateRuleInput(MatcherKind.IP_CIDR, "10.0.0.0/24"))
        assertEquals(RuleInputError.INVALID_CIDR, validateRuleInput(MatcherKind.IP_CIDR, "10.0.0.0/24*"))
        assertEquals(RuleInputError.INVALID_CIDR, validateRuleInput(MatcherKind.IP_CIDR, "10.0.0.0/33"))
        assertEquals(RuleInputError.REQUIRED, validateRuleInput(MatcherKind.IP_CIDR, ""))
    }

    @Test
    fun `preview shows the stripped final notation`() {
        assertEquals("*.example.com", ruleInputPreview(MatcherKind.DOMAIN_SUFFIX, " *.Example.COM "))
        assertEquals("example.com", ruleInputPreview(MatcherKind.DOMAIN, "*.Example.com"))
        // One layer is stripped (**a** → *a*); the preview wraps that stored value once.
        assertEquals("**a**", ruleInputPreview(MatcherKind.DOMAIN_KEYWORD, "**a**"))
        assertEquals("*.*", ruleInputPreview(MatcherKind.DOMAIN_KEYWORD, "*."))
        assertEquals("*Ads*", ruleInputPreview(MatcherKind.DOMAIN_KEYWORD, "Ads"))
        assertEquals("*a*b*", ruleInputPreview(MatcherKind.DOMAIN_KEYWORD, "a*b"))
        assertEquals("10.0.0.0/24", ruleInputPreview(MatcherKind.IP_CIDR, "10.0.0.0/24"))
        assertNull(ruleInputPreview(MatcherKind.DOMAIN_SUFFIX, ""))
        assertNull(ruleInputPreview(MatcherKind.DOMAIN_SUFFIX, "*"))
        assertNull(ruleInputPreview(MatcherKind.DOMAIN, "*."))
        assertNull(ruleInputPreview(MatcherKind.DOMAIN_KEYWORD, "*"))
    }

    @Test
    fun `notation ellipsis keeps the leading star plus three head and three tail`() {
        val domain = "*.very-long-domain-name.example.com"
        val cut = notationEllipsis(domain, 16)
        assertEquals(16, cut.codePointCount(0, cut.length))
        assertTrue(cut, cut.startsWith("*."))
        assertTrue(cut, cut.contains("…"))
        assertTrue(cut, cut.endsWith("com"))
        val head = cut.removePrefix("*.").substringBefore("…")
        val tail = cut.substringAfter("…")
        assertTrue("head=$head", head.codePointCount(0, head.length) >= 3)
        assertTrue("tail=$tail", tail.codePointCount(0, tail.length) >= 3)

        val keyword = notationEllipsis("*verylongkeyword*", 12)
        assertEquals(12, keyword.codePointCount(0, keyword.length))
        assertTrue(keyword, keyword.startsWith("*"))
        assertTrue(keyword, keyword.endsWith("*"))
        assertTrue(keyword.substringAfter("…").codePointCount(0, keyword.substringAfter("…").length) >= 3)

        // Short budget still keeps the leading star.
        val tiny = notationEllipsis("*abcdef*", 4)
        assertTrue(tiny, tiny.startsWith("*"))
        assertEquals(4, tiny.codePointCount(0, tiny.length))

        // Text that fits is untouched.
        assertEquals("*.a.com", notationEllipsis("*.a.com", 16))
    }

    @Test
    fun `bidi isolation wraps a token without changing notation or storage`() {
        val tokens = listOf(
            "*.example.com",
            "example.com",
            "*ads*",
            "10.0.0.0/24",
            "*.very-long-subdomain-name-for-truncation-test.example.com",
        )
        tokens.forEach { token ->
            val isolated = isolateBidiToken(token)
            assertEquals("\u2066$token\u2069", isolated)
            assertEquals(token, stripBidiIsolates(isolated))
            assertEquals('\u2066', isolated.first())
            assertEquals('\u2069', isolated.last())
        }
        // The notation mapping and storage encoding stay untouched.
        assertEquals("*.example.com", ruleNotation(MatcherKind.DOMAIN_SUFFIX, "example.com"))
        assertEquals("*ads*", ruleNotation(MatcherKind.DOMAIN_KEYWORD, "ads"))
        assertEquals("10.0.0.0/24", ruleNotation(MatcherKind.IP_CIDR, "10.0.0.0/24"))
        assertEquals("domain_suffix:example.com", RuleMatcher(MatcherKind.DOMAIN_SUFFIX, "example.com").encode())
    }

    @Test
    fun `hit counts are grouped`() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.US)
            assertEquals("0", formatRuleHits(0))
            assertEquals("1,234", formatRuleHits(1234))
            assertEquals("1,234,567", formatRuleHits(1234567))
        } finally {
            Locale.setDefault(previous)
        }
    }
}
