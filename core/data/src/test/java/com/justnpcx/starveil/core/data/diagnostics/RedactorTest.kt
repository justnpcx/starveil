package com.justnpcx.starveil.core.data.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RedactorTest {

    @Test
    fun `a share link is removed whole, with the name and address inside it`() {
        val text = Redactor.scrub(
            "dial failed for vless://uuid@node.example.com:443?security=tls#Tokyo%20One",
        )
        assertFalse(text.contains("vless://"))
        assertFalse(text.contains("node.example.com"))
        assertFalse(text.contains("Tokyo"))
        assertTrue(text.contains("[redacted link]"))
    }

    @Test
    fun `a subscription url goes, token and all`() {
        val text = Redactor.scrub("refresh https://sub.example.com/api?token=abcdef123456 failed")
        assertFalse(text.contains("https://"))
        assertFalse(text.contains("abcdef123456"))
    }

    @Test
    fun `credentials are removed by key and by bearer`() {
        val text = Redactor.scrub("password=hunter2 token: xyz Bearer abc.def")
        assertFalse(text.contains("hunter2"))
        assertFalse(text.contains("xyz"))
        assertFalse(text.contains("abc.def"))
    }

    @Test
    fun `uuids and addresses go, with or without a port`() {
        val text = Redactor.scrub(
            "profile 6f1c2a9e-3b4d-4e8a-9c71-2d5b8e4f1a30 at 203.0.113.7:8443",
        )
        assertFalse(text.contains("6f1c2a9e"))
        assertFalse(text.contains("203.0.113.7"))
        assertFalse(text.contains("8443"))
    }

    @Test
    fun `ipv6 goes in both the bracketed endpoint form and the bare form`() {
        val text = Redactor.scrub("dial [2001:db8::1]:443 then 2001:db8:0:0:0:0:0:1")
        assertFalse(text.contains("2001:db8"))
    }

    @Test
    fun `a long key goes, in either base64 alphabet`() {
        val standard = "A".repeat(43) + "="
        val urlSafe = "B".repeat(20) + "-" + "C".repeat(20) + "_"
        val text = Redactor.scrub("key=$standard other=$urlSafe")
        assertFalse(text.contains(standard))
        assertFalse(text.contains(urlSafe))
    }

    @Test
    fun `a bare host name goes, a java class name does not`() {
        assertEquals("[redacted host] is down", Redactor.scrub("node.example.com is down"))
        assertEquals(
            "java.lang.IllegalStateException: tunnel stopped",
            Redactor.scrub("java.lang.IllegalStateException: tunnel stopped"),
        )
    }

    @Test
    fun `an upper-case host name is still a host name`() {
        assertEquals("[redacted host] is down", Redactor.scrub("Node.Example.com is down"))
    }

    @Test
    fun `a JSON credential loses its value and keeps its shape`() {
        val text = Redactor.scrub("{\"password\": \"hunter2\", \"uuid\": \"abc-def\"}")
        assertFalse(text.contains("hunter2"))
        assertFalse(text.contains("abc-def"))
        assertEquals(true, text.contains("\"password\":\"[redacted]\""))
    }

    @Test
    fun `a clock time is not an address`() {
        val line = "20:10:44 I kernel starting"
        assertEquals(line, Redactor.scrub(line))
    }

    @Test
    fun `an exact secret is removed before the shapes run`() {
        val text = Redactor.scrub("node secret-host.internal is down", listOf("secret-host.internal"))
        assertFalse(text.contains("secret-host"))
    }

    @Test
    fun `a secret shorter than the floor is left alone`() {
        // Three characters match everywhere; nothing that short is a credential.
        assertEquals("a bc d", Redactor.scrub("a bc d", listOf("bc")))
    }
}
