package com.justnpcx.starveil.feature.ssh.sync

import com.justnpcx.starveil.core.model.json.Json
import com.justnpcx.starveil.feature.ssh.connect.HostAddressNormalizer
import com.justnpcx.starveil.feature.ssh.connect.KnownHostId
import com.justnpcx.starveil.feature.ssh.data.SshBuiltins
import com.justnpcx.starveil.feature.ssh.data.SshContentHash
import com.justnpcx.starveil.feature.ssh.data.SshEntityTypes
import com.justnpcx.starveil.feature.ssh.data.SshKnownHostEntity
import com.justnpcx.starveil.feature.ssh.data.SyncColumns
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SshSyncPayloadTest {

    private val deviceId = "11111111-2222-3333-4444-555555555555"

    private fun sync(hash: String, lamport: Long = 1, parent: String? = null, ancestors: List<String> = emptyList()) =
        WireSync(
            lamport = lamport,
            deviceId = deviceId,
            parentHash = parent,
            ancestorHashes = ancestors,
            contentHash = hash,
            updatedAt = 1_000L,
        )

    private fun sign(
        type: String,
        uuid: String,
        fields: Map<String, Any?>,
        lamport: Long = 1,
        parent: String? = null,
        ancestors: List<String> = emptyList(),
    ): WireRecord {
        val placeholder = WireRecord(type, uuid, fields, sync("0".repeat(64), lamport, parent, ancestors))
        val hashFields = SshSyncPayloadCodec.hashFieldsFor(placeholder)
        val hash = SshContentHash.compute(type, uuid, hashFields)
        return placeholder.copy(sync = sync(hash, lamport, parent, ancestors))
    }

    private fun rawSign(
        type: String,
        uuid: String,
        fields: Map<String, Any?>,
        lamport: Long = 1,
        parent: String? = null,
        ancestors: List<String> = emptyList(),
    ): WireRecord {
        val hash = SshContentHash.compute(type, uuid, fields)
        return WireRecord(type, uuid, fields, sync(hash, lamport, parent, ancestors))
    }

    private fun groupFields(name: String = "Prod", sort: Int = 0) =
        mapOf("name" to name, "sort_order" to sort)

    private fun hostFields(
        name: String = "box",
        address: String = "10.0.0.1",
        username: String = "root",
        passwordSaveIntent: Int = 1,
        passwordSync: Int = 0,
        secretRev: String? = null,
        session: String = "starveil",
        route: String = "direct",
    ) = mapOf(
        "group_uuid" to null,
        "name" to name,
        "address" to address,
        "port" to 22,
        "username" to username,
        "route" to route,
        "node_name" to null,
        "node_server" to null,
        "node_port" to null,
        "auth_method" to "password",
        "key_uuid" to null,
        "password_save_intent" to passwordSaveIntent,
        "password_sync" to passwordSync,
        "secret_rev" to secretRev,
        "tmux_enabled" to 1,
        "tmux_session" to session,
        "tmux_exclusive" to 0,
        "osc52_enabled" to 0,
        "font_size_dp" to null,
        "font_family" to null,
        "color_scheme" to null,
        "jump_host_uuid" to null,
        "jump_chain_json" to null,
    )

    private fun keyFields(
        name: String = "imported",
        source: String = "imported",
        syncOptIn: Int = 0,
        secretRev: String? = null,
    ) = mapOf(
        "name" to name,
        "algorithm" to "ed25519",
        "public_key" to "ssh-ed25519 AAAAC3NzaC1lZDI1NTE5AAAAITestKeyMaterialForPayloadTests",
        "fingerprint" to "SHA256:testfingerprint",
        "private_encrypted" to 1,
        "source" to source,
        "sync_opt_in" to syncOptIn,
        "secret_rev" to secretRev,
        "require_auth_each_connect" to 0,
        "created_at" to 100L,
    )

    private fun snippetFields(
        name: String = "ls",
        command: String = "ls -la",
        scope: String = "global",
        hostUuid: String? = null,
        origin: String = "user",
        builtinKey: String? = null,
    ) = mapOf(
        "name" to name,
        "command" to command,
        "scope" to scope,
        "host_uuid" to hostUuid,
        "enabled" to 1,
        "origin" to origin,
        "builtin_key" to builtinKey,
    )

    private fun prefFields(key: String, valueJson: String) =
        mapOf("key" to key, "value_json" to valueJson)

    @Test
    fun `encode sorts records tombstones and devices so shuffled input is byte identical`() {
        val r1 = sign(SshEntityTypes.GROUP, "b-uuid", groupFields("B"))
        val r2 = sign(SshEntityTypes.GROUP, "a-uuid", groupFields("A"))
        val t1 = WireTombstone(
            SshEntityTypes.HOST, "host-2", 2, deviceId, "a".repeat(64), listOf("a".repeat(64)), 10L, null,
        )
        val t2 = WireTombstone(
            SshEntityTypes.HOST, "host-1", 1, deviceId, "b".repeat(64), listOf("b".repeat(64)), 9L, null,
        )
        val d1 = WireDevice(deviceId, "A", 1L, 2L, 0, null)
        val d2 = WireDevice("22222222-2222-3333-4444-555555555555", "B", 1L, 2L, 0, null)
        val payload = WirePayload(rev = 5, deviceId = deviceId, deviceName = "A", records = listOf(r1, r2), tombstones = listOf(t1, t2), devices = listOf(d1, d2))
        val reversed = payload.copy(records = listOf(r2, r1), tombstones = listOf(t2, t1), devices = listOf(d2, d1))
        assertEquals(
            String(SshSyncPayloadCodec.encode(payload), Charsets.UTF_8),
            String(SshSyncPayloadCodec.encode(reversed), Charsets.UTF_8),
        )
        val decoded = SshSyncPayloadCodec.decode(SshSyncPayloadCodec.encode(reversed))
        assertEquals(listOf("a-uuid", "b-uuid"), decoded.records.map { it.uuid })
        assertEquals(listOf("host-1", "host-2"), decoded.tombstones.map { it.uuid })
        assertEquals(5L, decoded.rev)
        assertEquals(deviceId, decoded.deviceId)
    }

    @Test
    fun `decode rejects newer schema unknown entity unknown enum and too many records`() {
        fun assertCode(code: SyncRejectCode, block: () -> Unit) {
            val e = runCatching(block).exceptionOrNull()
            assertTrue("expected SshSyncRejectedException but was $e", e is SshSyncRejectedException)
            assertEquals(code, (e as SshSyncRejectedException).code)
        }
        val valid = WirePayload(rev = 1, deviceId = deviceId, deviceName = "A", records = emptyList(), tombstones = emptyList(), devices = emptyList())
        val json = String(SshSyncPayloadCodec.encode(valid), Charsets.UTF_8)
        assertCode(SyncRejectCode.UPGRADE_REQUIRED) {
            SshSyncPayloadCodec.decode(json.replace("\"schema_ver\":3", "\"schema_ver\":4").toByteArray())
        }
        assertCode(SyncRejectCode.INVALID_FORMAT) {
            SshSyncPayloadCodec.decode(json.replace("\"schema_ver\":3", "\"schema_ver\":2").toByteArray())
        }
        assertCode(SyncRejectCode.INVALID_FORMAT) {
            SshSyncPayloadCodec.decode(json.replace("\"schema_ver\":3", "\"schema_ver\":1").toByteArray())
        }
        assertCode(SyncRejectCode.INVALID_FORMAT) {
            SshSyncPayloadCodec.decode(json.replace("\"schema_ver\":3", "\"schema_ver\":0").toByteArray())
        }
        assertCode(SyncRejectCode.INVALID_FORMAT) {
            SshSyncPayloadCodec.decode(json.replace("\"rev\":1", "\"rev\":-1").toByteArray())
        }
        assertCode(SyncRejectCode.UPGRADE_REQUIRED) {
            SshSyncPayloadCodec.decode(
                json.replace(
                    "\"records\":[]",
                    "\"records\":[{\"entity_type\":\"future_thing\",\"uuid\":\"x\",\"lamport\":1,\"device_id\":\"$deviceId\",\"parent_hash\":null,\"ancestor_hashes\":[],\"content_hash\":\"${"0".repeat(64)}\",\"updated_at\":1}]",
                ).toByteArray(),
            )
        }
        val many = (0..SshSyncPayloadCodec.MAX_RECORDS).joinToString(",") {
            "{\"entity_type\":\"pref\",\"uuid\":\"term_font_family\",\"lamport\":1,\"device_id\":\"$deviceId\",\"parent_hash\":null,\"ancestor_hashes\":[],\"content_hash\":\"${"0".repeat(64)}\",\"updated_at\":1,\"key\":\"term_font_family\",\"value_json\":\"\\\"x\\\"\"}"
        }
        assertCode(SyncRejectCode.TOO_MANY_RECORDS) {
            SshSyncPayloadCodec.decode(json.replace("\"records\":[]", "\"records\":[$many]").toByteArray())
        }
        // Unknown host route enum is a schema-level reject.
        val badRoute = sign(SshEntityTypes.HOST, "host-uuid", hostFields(route = "carrier-pigeon"))
        assertCode(SyncRejectCode.UPGRADE_REQUIRED) {
            SshSyncPayloadCodec.validateRecords(listOf(badRoute))
        }
        // Unknown pref key is a schema-level reject.
        val badPref = sign(SshEntityTypes.PREF, "future_pref", prefFields("future_pref", "\"x\""))
        assertCode(SyncRejectCode.UPGRADE_REQUIRED) {
            SshSyncPayloadCodec.validateRecords(listOf(badPref))
        }
    }

    @Test
    fun `valid records pass and round trip through encode decode`() {
        val knownAddress = "example.com"
        val knownUuid = KnownHostId.uuidFor(knownAddress, 22, "ssh-ed25519").toString()
        val knownFields = mapOf(
            "address" to knownAddress,
            "port" to 22,
            "algorithm" to "ssh-ed25519",
            "fingerprint" to "SHA256:fp",
            "trusted_at" to 100L,
            "source_device" to deviceId,
        )
        val records = listOf(
            sign(SshEntityTypes.GROUP, UUID.randomUUID().toString(), groupFields()),
            sign(SshEntityTypes.HOST, UUID.randomUUID().toString(), hostFields()),
            sign(SshEntityTypes.KEY, UUID.randomUUID().toString(), keyFields()),
            sign(SshEntityTypes.KNOWN_HOST, knownUuid, knownFields),
            sign(SshEntityTypes.SNIPPET, UUID.randomUUID().toString(), snippetFields()),
            sign(SshEntityTypes.PREF, "term_font_family", prefFields("term_font_family", "\"fira-code\"")),
            sign(SshEntityTypes.SUBSCRIPTION, "subscription", mapOf("blob_base64" to SshSyncPayloadCodec.canonicalBase64("abc".toByteArray()))),
        )
        val result = SshSyncPayloadCodec.validateRecords(records)
        assertTrue(result.rejected.toString(), result.rejected.isEmpty())
        assertEquals(records.size, result.valid.size)
        val payload = WirePayload(rev = 1, deviceId = deviceId, deviceName = "Phone", records = records, tombstones = emptyList(), devices = emptyList())
        val decoded = SshSyncPayloadCodec.decode(SshSyncPayloadCodec.encode(payload))
        val again = SshSyncPayloadCodec.validateRecords(decoded.records)
        assertTrue(again.rejected.isEmpty())
        assertEquals(records.size, again.valid.size)
    }

    @Test
    fun `per record validation rejects bad content hash control chars and overlong fields`() {
        val base = sign(SshEntityTypes.HOST, "host-uuid", hostFields())
        val badHash = base.copy(sync = base.sync.copy(contentHash = "f".repeat(64)))
        val ctrl = rawSign(SshEntityTypes.HOST, "host-uuid", hostFields(name = "bad\u0007name"))
        val longName = rawSign(SshEntityTypes.HOST, "host-uuid", hostFields(name = "x".repeat(SshSyncPayloadCodec.MAX_NAME + 1)))
        val badSession = rawSign(SshEntityTypes.HOST, "host-uuid", hostFields(session = "bad session"))
        val controlCmd = rawSign(SshEntityTypes.SNIPPET, "snippet-uuid", snippetFields(command = "ls\u0000"))
        val badPrefJson = rawSign(SshEntityTypes.PREF, "term_font_family", prefFields("term_font_family", " \"x\""))
        val nonCanonicalPref = rawSign(SshEntityTypes.PREF, "term_font_family", prefFields("term_font_family", "\"\\u0066ira\""))
        val badBase64 = rawSign(SshEntityTypes.SUBSCRIPTION, "subscription", mapOf("blob_base64" to "YWI=\n"))
        val result = SshSyncPayloadCodec.validateRecords(
            listOf(base, badHash, ctrl, longName, badSession, controlCmd, badPrefJson, nonCanonicalPref, badBase64),
        )
        assertEquals(1, result.valid.size)
        val reasons = result.rejected.map { it.reason }
        assertTrue(reasons.contains("content_hash_mismatch"))
        assertTrue(reasons.contains("too_long_name"))
        assertTrue(reasons.contains("bad_tmux_session"))
        assertTrue(reasons.contains("control_chars"))
        assertTrue(reasons.contains("non_canonical_value_json"))
        assertTrue(reasons.contains("non_canonical_base64"))
    }

    @Test
    fun `intent invariant violations are rejected per record`() {
        val hostNoSave = sign(
            SshEntityTypes.HOST, "host-uuid",
            hostFields(passwordSaveIntent = 0, passwordSync = 1, secretRev = "rev1"),
        )
        val hostNoRev = sign(
            SshEntityTypes.HOST, "host-uuid",
            hostFields(passwordSaveIntent = 1, passwordSync = 1, secretRev = null),
        )
        val keyGenerated = sign(
            SshEntityTypes.KEY, "key-uuid",
            keyFields(source = "generated", syncOptIn = 1, secretRev = "rev1"),
        )
        val keyNoRev = sign(
            SshEntityTypes.KEY, "key-uuid",
            keyFields(source = "imported", syncOptIn = 1, secretRev = null),
        )
        val result = SshSyncPayloadCodec.validateRecords(listOf(hostNoSave, hostNoRev, keyGenerated, keyNoRev))
        assertTrue(result.valid.isEmpty())
        assertEquals(4, result.rejected.size)
        assertTrue(result.rejected.all { it.reason == "intent_invariant" })
    }

    @Test
    fun `known host deterministic uuid and normalization vectors`() {
        // Vector 1: hostname case + trailing dot.
        val n1 = HostAddressNormalizer.normalize("Example.COM.") as HostAddressNormalizer.Result.Ok
        assertEquals("example.com", n1.normalized)
        // Vector 2: full IPv6 form compresses to RFC 5952.
        val n2 = HostAddressNormalizer.normalize("2001:0db8:0000:0000:0000:0000:0000:0001") as HostAddressNormalizer.Result.Ok
        assertEquals("2001:db8::1", n2.normalized)
        // Vector 3: IDNA punycode.
        val n3 = HostAddressNormalizer.normalize("Bücher.Example.") as HostAddressNormalizer.Result.Ok
        assertEquals("xn--bcher-kva.example", n3.normalized)
        assertEquals(
            "30e4397b-70f0-5f7d-a0d7-b16f0ff546f3",
            KnownHostId.uuidFor("example.com", 22, "ssh-ed25519").toString(),
        )
        assertEquals(
            "92b93052-c67f-5b0d-bf6f-a679f6b18116",
            KnownHostId.uuidFor("2001:db8::1", 22, "ssh-ed25519").toString(),
        )
        assertEquals(
            "96b509b4-99d9-5d94-b92b-f12c1f2a491b",
            KnownHostId.uuidFor("xn--bcher-kva.example", 22, "ssh-ed25519").toString(),
        )
        assertEquals(
            "f9ec327e-75b9-5d02-9f21-a4a186d5d4aa",
            SshBuiltins.uuidFor("list_files"),
        )
        // Non-normalized address is rejected in payload validation.
        val nonNormUuid = KnownHostId.uuidFor("example.com", 22, "ssh-ed25519").toString()
        val nonNorm = sign(
            SshEntityTypes.KNOWN_HOST,
            nonNormUuid,
            mapOf(
                "address" to "Example.COM.",
                "port" to 22,
                "algorithm" to "ssh-ed25519",
                "fingerprint" to "SHA256:fp",
                "trusted_at" to 100L,
                "source_device" to null,
            ),
        )
        val forged = sign(
            SshEntityTypes.KNOWN_HOST,
            UUID.randomUUID().toString(),
            mapOf(
                "address" to "example.com",
                "port" to 22,
                "algorithm" to "ssh-ed25519",
                "fingerprint" to "SHA256:fp",
                "trusted_at" to 100L,
                "source_device" to null,
            ),
        )
        val result = SshSyncPayloadCodec.validateRecords(listOf(nonNorm, forged))
        assertTrue(result.valid.isEmpty())
        assertTrue(result.rejected.any { it.reason == "non_normalized_address" })
        assertTrue(result.rejected.any { it.reason == "deterministic_uuid_mismatch" })

        // Builtin snippet uuid must match derived value.
        val builtinKey = SshBuiltins.BUILTINS.first().key
        val badBuiltin = sign(
            SshEntityTypes.SNIPPET,
            UUID.randomUUID().toString(),
            snippetFields(origin = "builtin", builtinKey = builtinKey),
        )
        val builtinResult = SshSyncPayloadCodec.validateRecords(listOf(badBuiltin))
        assertTrue(builtinResult.valid.isEmpty())
        assertEquals("deterministic_uuid_mismatch", builtinResult.rejected.single().reason)
    }

    @Test
    fun `tombstone validation rejects bad chains and unknown pref keys`() {
        val parent = "a".repeat(64)
        val self = "b".repeat(64)
        val tooLong = WireTombstone(
            SshEntityTypes.HOST, "h", 1, deviceId, parent,
            List(33) { i -> i.toString().padStart(64, 'c') }, 1L, null,
        )
        val duplicates = WireTombstone(
            SshEntityTypes.HOST, "h", 1, deviceId, parent,
            listOf(parent, parent), 1L, null,
        )
        val headMismatch = WireTombstone(
            SshEntityTypes.HOST, "h", 1, deviceId, parent,
            listOf(self), 1L, null,
        )
        val validChain = WireTombstone(
            SshEntityTypes.HOST, "h", 1, deviceId, parent,
            listOf(parent, self), 1L, null,
        )
        val (valid, rejected) = SshSyncPayloadCodec.validateTombstones(
            listOf(tooLong, duplicates, headMismatch, validChain),
        )
        assertEquals(1, valid.size)
        assertEquals(3, rejected.size)
        assertTrue(rejected.all { it.reason == "bad_ancestor_chain" })
        // Records reject a chain that contains their own content hash.
        val group = sign(SshEntityTypes.GROUP, "g-uuid", groupFields())
        val selfLoop = group.copy(
            sync = group.sync.copy(
                parentHash = group.sync.contentHash,
                ancestorHashes = listOf(group.sync.contentHash),
            ),
        )
        val loopResult = SshSyncPayloadCodec.validateRecords(listOf(selfLoop))
        assertTrue(loopResult.valid.isEmpty())
        assertEquals("bad_ancestor_chain", loopResult.rejected.single().reason)
        assertNull(SshSyncPayloadCodec.decodeCanonicalBase64("YWI=\n"))
        assertNotNull(SshSyncPayloadCodec.decodeCanonicalBase64("YWI="))
    }

    @Test
    fun `record ancestor chain rejects all four bad chain classes`() {
        val parent = "a".repeat(64)
        val other = "c".repeat(64)
        val tooLong = sign(
            SshEntityTypes.GROUP, "g-1", groupFields(),
            parent = parent,
            ancestors = listOf(parent) + List(32) { i -> (i + 1).toString().padStart(64, 'd') },
        )
        val duplicates = sign(
            SshEntityTypes.GROUP, "g-2", groupFields(),
            parent = parent,
            ancestors = listOf(parent, parent),
        )
        val headMismatch = sign(
            SshEntityTypes.GROUP, "g-3", groupFields(),
            parent = parent,
            ancestors = listOf(other),
        )
        val selfLoop = sign(
            SshEntityTypes.GROUP, "g-4", groupFields(),
            parent = null,
            ancestors = listOf(other),
        ).let { rec ->
            rec.copy(
                sync = rec.sync.copy(
                    parentHash = rec.sync.contentHash,
                    ancestorHashes = listOf(rec.sync.contentHash),
                ),
            )
        }
        val valid = sign(
            SshEntityTypes.GROUP, "g-5", groupFields(),
            parent = parent,
            ancestors = listOf(parent, other),
        )
        val result = SshSyncPayloadCodec.validateRecords(listOf(tooLong, duplicates, headMismatch, selfLoop, valid))
        assertEquals(1, result.valid.size)
        assertEquals("g-5", result.valid.single().uuid)
        assertEquals(4, result.rejected.size)
        assertTrue(result.rejected.all { it.reason == "bad_ancestor_chain" })
    }
}
