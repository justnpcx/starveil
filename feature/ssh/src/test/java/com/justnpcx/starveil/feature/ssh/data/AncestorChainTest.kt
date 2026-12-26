package com.justnpcx.starveil.feature.ssh.data

import com.justnpcx.starveil.feature.ssh.crypto.Ed25519Keys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AncestorChainTest {

    @Test
    fun `newChain prepends old hash removes new self and caps at 32`() {
        assertEquals(listOf("a"), AncestorChain.newChain("a", emptyList(), "b"))
        assertEquals(listOf("a", "b"), AncestorChain.newChain("a", listOf("b"), "c").take(2))
        // New self never appears in its own chain.
        assertEquals(listOf("a"), AncestorChain.newChain("a", listOf("new"), "new"))
        // No duplicates and the old head is first.
        assertEquals(listOf("a", "b"), AncestorChain.newChain("a", listOf("a", "b"), "c"))

        val old = (1..40).map { "h$it" }
        val chain = AncestorChain.newChain("head", old, "new")
        assertEquals(AncestorChain.MAX, chain.size)
        assertEquals("head", chain.first())
        assertEquals(chain.size, chain.distinct().size)
    }

    @Test
    fun `tombstoneChain starts with parent and dedupes`() {
        val chain = AncestorChain.tombstoneChain("p", listOf("p", "a", "a", "b"))
        assertEquals(listOf("p", "a", "b"), chain)
        assertEquals(AncestorChain.MAX, AncestorChain.tombstoneChain("p", (1..50).map { "x$it" }).size)
    }

    @Test
    fun `validate rejects duplicates self overlong and parent mismatch`() {
        assertTrue(AncestorChain.validate("me", "p", listOf("p", "a")).ok)
        assertTrue(AncestorChain.validate("me", null, emptyList()).ok)

        assertFalse(AncestorChain.validate("me", "p", (1..33).map { "x$it" }).ok)
        assertFalse(AncestorChain.validate("me", "p", listOf("p", "p")).ok)
        assertFalse(AncestorChain.validate("me", "p", listOf("p", "me")).ok)
        assertFalse(AncestorChain.validate("me", "p", listOf("a", "p")).ok)
    }

    @Test
    fun `encode and decode round trip`() {
        val hashes = listOf("a", "b\"quoted\"", "c")
        assertEquals(hashes, AncestorChain.decode(AncestorChain.encode(hashes)))
    }

    @Test
    fun `mergeChains is deterministic and keeps pinned slots`() {
        val a = listOf("p", "a1", "a2")
        val b = listOf("p", "b1")
        val ab = AncestorChain.mergeChains("self", "p", "other", a, b)
        val ba = AncestorChain.mergeChains("self", "p", "other", b, a)
        assertEquals(ab, ba)
        assertEquals("p", ab.first())
        assertTrue("other" in ab)
        assertFalse("self" in ab)

        val longA = (1..40).map { "a$it" }
        val longB = (1..40).map { "b$it" }
        val merged = AncestorChain.mergeChains("self", "parent", "other", longA, longB)
        assertEquals(AncestorChain.MAX, merged.size)
        assertEquals("parent", merged.first())
        assertEquals("other", merged[1])
        assertFalse("self" in merged)
    }

    @Test
    fun `content hash is deterministic and excludes local-only columns`() {
        val host = SshHostEntity(
            uuid = "h1",
            name = "Box",
            address = "10.0.0.1",
            username = "root",
            passwordSaveIntent = 1,
            passwordCiphertext = byteArrayOf(1, 2, 3),
            secretRev = "rev1",
            secretRevLocal = "local1",
            passwordSyncEffective = 1,
            osc52Effective = 1,
            lastConnectedAt = 5L,
            sync = SyncColumns(updatedAt = 10L, contentHash = "ignored"),
        )
        val hash = SshContentHash.host(host)
        val localOnlyChanged = host.copy(
            passwordCiphertext = byteArrayOf(9, 9),
            secretRevLocal = "local2",
            passwordSyncEffective = 0,
            osc52Effective = 0,
            lastConnectedAt = 999L,
            sync = SyncColumns(updatedAt = 1234L, contentHash = "other"),
        )
        assertEquals(hash, SshContentHash.host(localOnlyChanged))
        assertNotEquals(hash, SshContentHash.host(host.copy(name = "Other")))
        assertNotEquals(hash, SshContentHash.host(host.copy(secretRev = "rev2")))
        assertNotEquals(hash, SshContentHash.host(host.copy(passwordSaveIntent = 0)))

        val group = SshGroupEntity(uuid = "g", name = "Work")
        assertEquals(SshContentHash.group(group), SshContentHash.group(group.copy(sortOrder = 0)))
        assertNotEquals(SshContentHash.group(group), SshContentHash.group(group.copy(name = "Home")))
    }

    @Test
    fun `ed25519 keys generate OpenSSH public key and SHA256 fingerprint`() {
        val first = Ed25519Keys.generate()
        val second = Ed25519Keys.generate()
        assertTrue(first.publicKey.startsWith("ssh-ed25519 "))
        assertTrue(first.fingerprint.startsWith("SHA256:"))
        assertTrue(first.privateKeyPkcs8.isNotEmpty())
        assertNotEquals(first.publicKey, second.publicKey)
        assertTrue(Ed25519Keys.privatePem(first.privateKeyPkcs8).startsWith("-----BEGIN PRIVATE KEY-----"))
    }
}
