package com.justnpcx.starveil.feature.dashboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeBentoTest {

    @Test
    fun `a short string is returned unchanged`() {
        assertEquals("Tokyo", middleEllipsis("Tokyo", 10))
    }

    @Test
    fun `the middle is cut and both ends survive`() {
        val out = middleEllipsis("JP-Tokyo-Reality-01:443", 12)
        assertEquals(12, out.codePointCount(0, out.length))
        assertEquals(true, out.startsWith("JP-To"))
        assertEquals(true, out.endsWith(":443"))
    }

    @Test
    fun `a surrogate pair is never split`() {
        val out = middleEllipsis("🇺🇸 US node with a very long name:443", 12)
        assertEquals(true, out.startsWith("🇺🇸"))
        assertEquals(12, out.codePointCount(0, out.length))
    }

    @Test
    fun `a repeated tail token is not kept`() {
        val out = middleEllipsis("HY2+Reality-Fast-443HY2", 14)
        assertEquals(true, out.startsWith("HY2+Re"))
        assertEquals(true, out.endsWith("443"))
        assertEquals(false, out.substringAfter("…").contains("HY2", ignoreCase = true))
    }

    @Test
    fun `a one-code-point budget is only the ellipsis`() {
        assertEquals("…", middleEllipsis("anything", 1))
        assertEquals("", middleEllipsis("anything", 0))
    }

    @Test
    fun `the tile falls back when the name is only a flag`() {
        assertEquals("🇺🇸 Node", nodeTileLabel("🇺🇸 Node", auto = false, "Auto", "None"))
        assertEquals("Auto", nodeTileLabel("🇺🇸 ", auto = true, "Auto", "None"))
        assertEquals("None", nodeTileLabel("", auto = false, "Auto", "None"))
        assertEquals("None", nodeTileLabel(null, auto = false, "Auto", "None"))
    }

    @Test
    fun `the session clock is hours, minutes and seconds`() {
        assertEquals("0:00:00", formatSessionDuration(0))
        assertEquals("0:00:05", formatSessionDuration(5_000))
        assertEquals("1:02:33", formatSessionDuration((3_600 + 2 * 60 + 33) * 1_000L))
    }

    @Test
    fun `the node name keeps its port tail and flag separate`() {
        val (flag, name) = splitNodeFlag("🇺🇸 HY2+Reality-Fast-443")
        assertEquals("🇺🇸", flag)
        assertEquals("HY2+Reality-Fast-443", name)
        val (head, tail) = splitNodeNameTail(name)
        assertEquals("HY2+Reality-Fast", head)
        assertEquals("-443", tail)
        assertEquals("Tokyo" to "", splitNodeNameTail("Tokyo"))
    }

    @Test
    fun `a negative clock is the zero it started from`() {
        assertEquals("0:00:00", formatSessionDuration(-5_000))
    }

    @Test
    fun `relative age buckets minutes, hours, yesterday and days`() {
        val now = 10_000_000_000L
        assertNull(relativeAge(now, 0L))
        assertEquals(RelativeBucket.JUST_NOW, relativeAge(now, now - 5_000)!!.bucket)
        assertEquals(5L, relativeAge(now, now - 5 * 60_000)!!.value)
        assertEquals(RelativeBucket.MINUTES, relativeAge(now, now - 5 * 60_000)!!.bucket)
        assertEquals(RelativeBucket.HOURS, relativeAge(now, now - 3 * 3_600_000)!!.bucket)
        assertEquals(3L, relativeAge(now, now - 3 * 3_600_000)!!.value)
        assertEquals(RelativeBucket.YESTERDAY, relativeAge(now, now - 30 * 3_600_000)!!.bucket)
        assertEquals(RelativeBucket.DAYS, relativeAge(now, now - 3 * 86_400_000)!!.bucket)
        assertEquals(3L, relativeAge(now, now - 3 * 86_400_000)!!.value)
    }

    @Test
    fun `a clock that runs backwards clamps to just now`() {
        val now = 10_000_000_000L
        assertEquals(RelativeBucket.JUST_NOW, relativeAge(now, now + 60_000)!!.bucket)
    }

    @Test
    fun `digits are marked mono and tnum, letters are untouched`() {
        val text = annotateDigits("剩 365 天")
        val spans = text.spanStyles
        assertEquals(1, spans.size)
        assertEquals("365", text.text.substring(spans[0].start, spans[0].end))
        assertEquals("tnum", spans[0].item.fontFeatureSettings)
        assertEquals(com.justnpcx.starveil.core.ui.theme.MonoFamily, spans[0].item.fontFamily)
    }

    @Test
    fun `protocol short names match the node rows`() {
        assertEquals("VLESS", protocolShortName(com.justnpcx.starveil.core.model.ProfileType.VLESS))
        assertEquals("SS", protocolShortName(com.justnpcx.starveil.core.model.ProfileType.SHADOWSOCKS))
        assertEquals("WG", protocolShortName(com.justnpcx.starveil.core.model.ProfileType.WIREGUARD))
    }

    @Test
    fun `a subscription title hides bare hosts and keeps real names`() {
        assertEquals(false, subscriptionNameIsHost("My Sub", "https://sub.example.com/x"))
        assertEquals(false, subscriptionNameIsHost("工作订阅", "https://api.example.com/sub"))
        assertEquals(true, subscriptionNameIsHost("api.example.com", "https://api.example.com/sub"))
        assertEquals(true, subscriptionNameIsHost("sub.example.com", null))
        assertEquals(true, subscriptionNameIsHost("", "https://sub.example.com/x"))
        assertEquals(true, subscriptionNameIsHost("   ", null))
        assertEquals(true, subscriptionNameIsHost("2001:db8::1", "https://sub.example.com/x"))
    }
}
