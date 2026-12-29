package com.justnpcx.starveil.feature.ssh.sync

import com.justnpcx.starveil.feature.ssh.data.SshContentHash
import com.justnpcx.starveil.feature.ssh.data.SshEntityTypes
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SshSyncJumpTest {

    private val deviceId = "11111111-2222-3333-4444-555555555555"
    private val hopA = "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa"
    private val hopB = "bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb"

    private fun sync(hash: String) = WireSync(
        lamport = 1,
        deviceId = deviceId,
        parentHash = null,
        ancestorHashes = emptyList(),
        contentHash = hash,
        updatedAt = 1_000L,
    )

    private fun hostFields(
        jumpHostUuid: String? = null,
        jumpChainJson: String? = null,
    ) = linkedMapOf<String, Any?>(
        "group_uuid" to null,
        "name" to "box",
        "address" to "10.0.0.1",
        "port" to 22,
        "username" to "root",
        "route" to "direct",
        "node_name" to null,
        "node_server" to null,
        "node_port" to null,
        "auth_method" to "password",
        "key_uuid" to null,
        "password_save_intent" to 1,
        "password_sync" to 0,
        "secret_rev" to null,
        "tmux_enabled" to 1,
        "tmux_session" to "starveil",
        "tmux_exclusive" to 0,
        "osc52_enabled" to 0,
        "font_size_dp" to null,
        "font_family" to null,
        "color_scheme" to null,
        "jump_host_uuid" to jumpHostUuid,
        "jump_chain_json" to jumpChainJson,
    )

    private fun signed(uuid: String, fields: Map<String, Any?>): WireRecord {
        val placeholder = WireRecord(SshEntityTypes.HOST, uuid, fields, sync("0".repeat(64)))
        val hash = SshContentHash.compute(
            SshEntityTypes.HOST,
            uuid,
            SshSyncPayloadCodec.hashFieldsFor(placeholder),
        )
        return placeholder.copy(sync = sync(hash))
    }

    @Test
    fun `schema 2 carries jump chain and validates its hash`() {
        val uuid = UUID.randomUUID().toString()
        val rec = signed(uuid, hostFields(hopA, "[\"$hopB\"]"))
        val payload = WirePayload(
            rev = 1,
            deviceId = deviceId,
            deviceName = "Phone",
            records = listOf(rec),
            tombstones = emptyList(),
            devices = emptyList(),
        )
        val bytes = SshSyncPayloadCodec.encode(payload)
        assertTrue(String(bytes, Charsets.UTF_8).contains("\"schema_ver\":2"))
        val decoded = SshSyncPayloadCodec.decode(bytes)
        assertEquals(2, decoded.schemaVer)
        val out = decoded.records.single()
        assertEquals(hopA, out.fields["jump_host_uuid"])
        assertEquals("[\"$hopB\"]", out.fields["jump_chain_json"])
        val valid = SshSyncPayloadCodec.validateRecords(decoded.records)
        assertTrue(valid.rejected.toString(), valid.rejected.isEmpty())
        assertEquals(1, valid.valid.size)

        // Tampering with the jump chain breaks the pinned content hash.
        val tampered = out.copy(fields = out.fields + ("jump_chain_json" to "[\"$hopA\"]"))
        val res = SshSyncPayloadCodec.validateRecords(listOf(tampered))
        assertTrue(res.valid.isEmpty())
        assertEquals("content_hash_mismatch", res.rejected.single().reason)
    }

    @Test
    fun `bad jump chain shapes are rejected per record`() {
        val noFirstHop = signed(
            UUID.randomUUID().toString(),
            hostFields(jumpHostUuid = null, jumpChainJson = "[\"$hopB\"]"),
        )
        val badShape = signed(
            UUID.randomUUID().toString(),
            hostFields(jumpHostUuid = hopA, jumpChainJson = "[\"not-a-uuid\"]"),
        )
        val emptyArray = signed(
            UUID.randomUUID().toString(),
            hostFields(jumpHostUuid = hopA, jumpChainJson = "[]"),
        )
        val res = SshSyncPayloadCodec.validateRecords(listOf(noFirstHop, badShape, emptyArray))
        assertTrue(res.valid.isEmpty())
        assertEquals(3, res.rejected.size)
        assertTrue(res.rejected.all { it.reason == "bad_jump_chain" })
    }
}
