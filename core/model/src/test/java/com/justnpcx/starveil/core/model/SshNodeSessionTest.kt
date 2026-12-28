package com.justnpcx.starveil.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SshNodeSessionTest {

    @Test
    fun `node username is deterministic sha256 prefix with ssh-node prefix`() {
        val a = SshInSession.nodeUsername("vless|1.2.3.4|443|Tokyo")
        val b = SshInSession.nodeUsername("vless|1.2.3.4|443|Tokyo")
        val c = SshInSession.nodeUsername("vless|1.2.3.4|443|Osaka")
        assertEquals(a, b)
        assertTrue(a.startsWith(SshInSession.NODE_PREFIX))
        assertEquals(SshInSession.NODE_PREFIX.length + 32, a.length)
        assertTrue(a != c)
    }

    @Test
    fun `node endpoint only exists for definitions in the running snapshot`() {
        val session = SshInSession()
        val base = session.rotate(listOf("def-a"))
        val nodeEp = session.endpointForNode("def-a")
        assertNotNull(nodeEp)
        assertEquals(SshInSession.nodeUsername("def-a"), nodeEp!!.username)
        assertEquals(base.password, nodeEp.password)
        assertEquals(base.host, nodeEp.host)
        assertEquals(base.port, nodeEp.port)
        assertNull(session.endpointForNode("def-b"))
        assertFalse(session.hasNodeInSnapshot("def-b"))
        assertTrue(session.hasNodeInSnapshot("def-a"))
    }

    @Test
    fun `clear drops the snapshot too`() {
        val session = SshInSession()
        session.rotate(listOf("def-a"))
        session.clear()
        assertNull(session.endpointForNode("def-a"))
        assertFalse(session.hasNodeInSnapshot("def-a"))
        assertTrue(session.snapshotNodeIds().isEmpty())
    }

    @Test
    fun `node ref parses definition identity fields`() {
        val ref = NodeRef(
            name = "Tokyo",
            definitionId = "vless|node.example.com|443|Tokyo",
            groupId = 1L,
            groupName = "Asia",
        )
        assertEquals("vless", ref.definitionType)
        assertEquals("node.example.com", ref.definitionServer)
        assertEquals(443, ref.definitionPort)
        assertEquals("Tokyo", ref.definitionName)
        assertEquals("Asia", ref.groupName)
    }
}
