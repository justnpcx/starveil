package com.justnpcx.starveil.feature.ssh.connect

import com.justnpcx.starveil.feature.ssh.data.SshHostEntity
import com.justnpcx.starveil.feature.ssh.data.SyncColumns
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JumpChainTest {

    private fun host(
        uuid: String,
        name: String = uuid,
        jumpHostUuid: String? = null,
        jumpChainJson: String? = null,
    ) = SshHostEntity(
        uuid = uuid,
        name = name,
        address = "10.0.0.$uuid",
        port = 22,
        username = "u",
        sync = SyncColumns(contentHash = "h-$uuid"),
        jumpHostUuid = jumpHostUuid,
        jumpChainJson = jumpChainJson,
    )

    private val a = "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa"
    private val b = "bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb"
    private val c = "cccccccc-cccc-4ccc-8ccc-cccccccccccc"
    private val d = "dddddddd-dddd-4ddd-8ddd-dddddddddddd"
    private val e = "eeeeeeee-eeee-4eee-8eee-eeeeeeeeeeee"

    @Test
    fun `chain uuids encode and decode first hop plus extra json`() {
        assertEquals(listOf(a), JumpChain.chainUuids(a, null))
        assertEquals(listOf(a, b, c), JumpChain.chainUuids(a, JumpChain.encodeExtra(listOf(b, c))))
        assertEquals("[\"$b\",\"$c\"]", JumpChain.encodeExtra(listOf(b, c)))
        assertNull(JumpChain.encodeExtra(emptyList()))
        assertEquals(emptyList<String>(), JumpChain.decodeExtra(null))
        assertEquals(emptyList<String>(), JumpChain.decodeExtra("not-json"))
    }

    @Test
    fun `extra json shape is validated strictly`() {
        assertTrue(JumpChain.isValidExtraJson(null))
        assertTrue(JumpChain.isValidExtraJson("[\"$b\"]"))
        assertTrue(JumpChain.isValidExtraJson("[\"$b\",\"$c\"]"))
        assertFalse(JumpChain.isValidExtraJson("[]"))
        assertFalse(JumpChain.isValidExtraJson("[\"$b\",\"$c\",\"$d\"]"))
        assertFalse(JumpChain.isValidExtraJson("[\"not-a-uuid\"]"))
        assertFalse(JumpChain.isValidExtraJson("{}"))
        assertFalse(JumpChain.isValidExtraJson("[\"" + "x".repeat(600) + "\"]"))
    }

    @Test
    fun `validate rejects too long self duplicate missing and cycles`() {
        val hosts = listOf(host(a), host(b), host(c), host(d), host(e))
        assertNull(JumpChain.validateForSave(a, listOf(b), hosts))
        assertNull(JumpChain.validateForSave(a, listOf(b, c, d), hosts))
        assertEquals("too_long", JumpChain.validateForSave(a, listOf(b, c, d, e), hosts))
        assertEquals("self", JumpChain.validateForSave(a, listOf(a), hosts))
        assertEquals("duplicate", JumpChain.validateForSave(a, listOf(b, b), hosts))
        assertEquals("missing", JumpChain.validateForSave(a, listOf("ffffffff-ffff-4fff-8fff-ffffffffffff"), hosts))
        assertEquals("invalid", JumpChain.validateForSave(a, listOf("bad"), hosts))

        // b jumps via c, c jumps via b -> cycle for a.
        val cyclic = listOf(
            host(a),
            host(b, jumpHostUuid = c),
            host(c, jumpHostUuid = b),
        )
        assertEquals("cycle", JumpChain.validateForSave(a, listOf(b), cyclic))
        assertEquals("cycle", JumpChain.validateForSave(c, listOf(b), cyclic))
    }

    @Test
    fun `resolve returns hops in order or blocks with hop context`() {
        val target = host(e, jumpHostUuid = a, jumpChainJson = "[\"$b\"]")
        val hosts = listOf(host(a, "A"), host(b, "B"), target)
        val ready = JumpChain.resolve(target, hosts) as JumpResolution.Ready
        assertEquals(listOf(a, b), ready.hops.map { it.uuid })

        val missing = JumpChain.resolve(target, listOf(host(a, "A"), target)) as JumpResolution.Blocked
        assertEquals(JumpReason.MISSING, missing.reason)
        assertEquals(2, missing.hopIndex)
        assertEquals(b, missing.missingUuid)

        val self = JumpChain.resolve(host(a, jumpHostUuid = a), listOf(host(a))) as JumpResolution.Blocked
        assertEquals(JumpReason.SELF, self.reason)

        val tooLong = JumpChain.resolve(
            host(e, jumpHostUuid = a, jumpChainJson = "[\"$b\",\"$c\",\"$d\"]"),
            listOf(host(a), host(b), host(c), host(d)),
        ) as JumpResolution.Blocked
        assertEquals(JumpReason.TOO_LONG, tooLong.reason)

        val duplicate = JumpChain.resolve(
            host(e, jumpHostUuid = a, jumpChainJson = "[\"$a\"]"),
            listOf(host(a)),
        ) as JumpResolution.Blocked
        assertEquals(JumpReason.DUPLICATE, duplicate.reason)
    }

    @Test
    fun `resolve detects cycle across host jump settings before dialling`() {
        val x = host(e, "X", jumpHostUuid = a)
        val hosts = listOf(
            x,
            host(a, "A", jumpHostUuid = b),
            host(b, "B", jumpHostUuid = a),
        )
        val blocked = JumpChain.resolve(x, hosts) as JumpResolution.Blocked
        assertEquals(JumpReason.CYCLE, blocked.reason)
        assertEquals(1, blocked.hopIndex)
        assertEquals("A", blocked.hopName)
    }

    @Test
    fun `route snapshot keeps old canonical json without jumps and includes chain with jumps`() {
        val plain = RouteSnapshot(SshRoute.DIRECT)
        assertEquals("{\"route\":\"direct\",\"node_name\":null,\"node_server\":null,\"node_port\":null}", plain.canonicalJson())
        assertEquals(plain, RouteSnapshot.fromJson(plain.canonicalJson()))

        val node = RouteSnapshot(SshRoute.NODE, "Node 1", "1.2.3.4", 443)
        assertEquals(
            "{\"route\":\"node\",\"node_name\":\"Node 1\",\"node_server\":\"1.2.3.4\",\"node_port\":443}",
            node.canonicalJson(),
        )
        val withJump = RouteSnapshot(SshRoute.DIRECT, jumpChain = listOf(a, b))
        assertTrue(withJump.canonicalJson().contains("\"jump_chain\":[\"$a\",\"$b\"]"))
        assertEquals(withJump, RouteSnapshot.fromJson(withJump.canonicalJson()))
    }
}
