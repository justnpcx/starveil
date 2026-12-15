package com.justnpcx.starveil.feature.dashboard

import org.junit.Assert.assertEquals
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
    fun `the longest zero run is compressed`() {
        assertEquals(
            "2001:db8::2:1",
            compressIpv6("2001:db8:0:0:0:0:2:1"),
        )
        assertEquals("::", compressIpv6("0:0:0:0:0:0:0:0"))
        assertEquals("fe80::1", compressIpv6("fe80:0:0:0:0:0:0:1"))
    }

    @Test
    fun `a single zero group is not compressed`() {
        assertEquals("2001:db8:1:2:3:4:0:5", compressIpv6("2001:db8:1:2:3:4:0:5"))
    }

    @Test
    fun `ipv4 and host names are untouched`() {
        assertEquals("1.2.3.4", compressIpv6("1.2.3.4"))
        assertEquals("example.com", compressIpv6("example.com"))
        assertEquals("2001:db8::1", compressIpv6("2001:db8::1"))
    }

    @Test
    fun `the address shrinks in steps as it grows`() {
        assertEquals(17f, ipFontSizeSp("1.2.3.4"))
        assertEquals(17f, ipFontSizeSp("2001:db8::1"))
        assertEquals(15f, ipFontSizeSp("2001:db8:1:2:3:4::1"))
        assertEquals(13f, ipFontSizeSp("2001:db8:1234:5678::abcd"))
        assertEquals(12f, ipFontSizeSp("2001:0db8:1234:5678:9abc:def0:1234:5678"))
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
    fun `ipv6 keeps the first two and last two groups`() {
        assertEquals(
            "2605:52c0:…:feb7:9f11",
            abbreviateIpv6("2605:52c0:1:2:3:4:feb7:9f11"),
        )
        assertEquals("1.2.3.4", abbreviateIpv6("1.2.3.4"))
        assertEquals("2001:db8:…:0:1", abbreviateIpv6("2001:db8::1"))
    }

    @Test
    fun `a negative clock is the zero it started from`() {
        assertEquals("0:00:00", formatSessionDuration(-5_000))
    }
}
