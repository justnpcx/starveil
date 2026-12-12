package com.justnpcx.starveil.core.kernel.config

import com.justnpcx.starveil.core.model.LockCandidate
import com.justnpcx.starveil.core.model.SiteLock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SiteLockResolverTest {

    private val lock = SiteLock(1L, listOf("claude.ai"), "Tokyo", "t.example.com", 443)

    @Test
    fun `a full definition match resolves to the node's tag`() {
        val rules = SiteLockResolver.resolve(
            listOf(lock),
            listOf(LockCandidate("Tokyo", "t.example.com", 443, "node-7")),
        )
        assertEquals("node-7", rules.single().outboundTag)
    }

    @Test
    fun `a renamed node is still the same node`() {
        // Same address and port, different name: a rename is not a different
        // server, and the lock follows the definition it matched before.
        val rules = SiteLockResolver.resolve(
            listOf(lock.copy(nodeName = "Old name")),
            listOf(LockCandidate("Tokyo", "t.example.com", 443, "node-7")),
        )
        assertEquals("node-7", rules.single().outboundTag)
    }

    @Test
    fun `the stored name decides between two nodes on one endpoint`() {
        val rules = SiteLockResolver.resolve(
            listOf(lock),
            listOf(
                LockCandidate("Tokyo", "t.example.com", 443, "node-7"),
                LockCandidate("Tokyo-alt", "t.example.com", 443, "node-8"),
            ),
        )
        assertEquals("node-7", rules.single().outboundTag)
    }

    @Test
    fun `an endpoint with no name match fails closed`() {
        val rules = SiteLockResolver.resolve(
            listOf(lock),
            listOf(
                LockCandidate("Tokyo-alt", "t.example.com", 443, "node-7"),
                LockCandidate("Tokyo-alt2", "t.example.com", 443, "node-8"),
            ),
        )
        assertNull(rules.single().outboundTag)
    }

    @Test
    fun `a candidate without a tag is not a match`() {
        val rules = SiteLockResolver.resolve(
            listOf(lock),
            listOf(LockCandidate("Tokyo", "t.example.com", 443, null)),
        )
        assertNull(rules.single().outboundTag)
    }

    @Test
    fun `a different port is a different node`() {
        val rules = SiteLockResolver.resolve(
            listOf(lock),
            listOf(LockCandidate("Tokyo", "t.example.com", 8443, "node-7")),
        )
        assertNull(rules.single().outboundTag)
    }

    @Test
    fun `an empty candidate list leaves every lock unresolved`() {
        val rules = SiteLockResolver.resolve(listOf(lock, lock.copy(id = 2)), emptyList())
        assertEquals(2, rules.size)
        assertEquals(listOf(null, null), rules.map { it.outboundTag })
    }
}
