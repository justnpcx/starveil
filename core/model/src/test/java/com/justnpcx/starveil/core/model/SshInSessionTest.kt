package com.justnpcx.starveil.core.model

import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** [B-2] ssh-in credential session: 32 random bytes, in-memory only, rotates and clears. */
class SshInSessionTest {

    @Test
    fun `rotate generates 32 random bytes base64url without padding for ssh-split on loopback`() {
        var counter = 0
        val session = SshInSession { ByteArray(32) { (counter++).toByte() } }
        val ep = session.rotate()
        assertEquals("127.0.0.1", ep.host)
        assertEquals(LoopbackPorts.SSH_PROXY, ep.port)
        assertEquals("ssh-split", ep.username)
        assertTrue(ep.password.length >= 43)
        assertTrue(ep.password.none { it == '=' || it == '+' || it == '/' })
        val decoded = Base64.getUrlDecoder().decode(ep.password)
        assertEquals(32, decoded.size)
        assertEquals(ep, session.current())
    }

    @Test
    fun `each rotation produces a new password and clears on proxy stop`() {
        val session = SshInSession()
        val first = session.rotate()
        val second = session.rotate()
        assertNotEquals(first.password, second.password)
        assertEquals(second, session.current())
        session.clear()
        assertNull(session.current())
    }

    @Test
    fun `short random input is rejected`() {
        val session = SshInSession { ByteArray(8) }
        try {
            session.rotate()
            throw AssertionError("expected IllegalArgumentException")
        } catch (e: IllegalArgumentException) {
            // expected
        }
        assertNull(session.current())
    }

    @Test
    fun `endpoint tostring redacts the password`() {
        val ep = SshInEndpoint("127.0.0.1", 2082, "ssh-split", "super-secret")
        val text = ep.toString()
        assertTrue(text.contains("password=<redacted>"))
        assertTrue(!text.contains("super-secret"))
    }
}
