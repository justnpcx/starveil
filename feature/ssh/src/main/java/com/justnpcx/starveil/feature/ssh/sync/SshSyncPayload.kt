package com.justnpcx.starveil.feature.ssh.sync

import com.justnpcx.starveil.core.model.json.Json
import com.justnpcx.starveil.feature.ssh.connect.HostAddressNormalizer
import com.justnpcx.starveil.feature.ssh.connect.KnownHostId
import com.justnpcx.starveil.feature.ssh.data.AncestorChain
import com.justnpcx.starveil.feature.ssh.data.SnippetRules
import com.justnpcx.starveil.feature.ssh.data.SshBuiltins
import com.justnpcx.starveil.feature.ssh.data.SshDeviceEntity
import com.justnpcx.starveil.feature.ssh.data.SshForwardRuleEntity
import com.justnpcx.starveil.feature.ssh.data.SshContentHash
import com.justnpcx.starveil.feature.ssh.data.SshEntityTypes
import com.justnpcx.starveil.feature.ssh.data.SshGroupEntity
import com.justnpcx.starveil.feature.ssh.data.SshHostEntity
import com.justnpcx.starveil.feature.ssh.data.SshKeyEntity
import com.justnpcx.starveil.feature.ssh.data.SshKnownHostEntity
import com.justnpcx.starveil.feature.ssh.data.SshSnippetEntity
import com.justnpcx.starveil.feature.ssh.data.SshTombstoneEntity
import com.justnpcx.starveil.feature.ssh.data.SyncColumns
import com.justnpcx.starveil.feature.ssh.prefs.TerminalPrefsStore
import java.util.Base64
import java.util.TreeMap
import java.util.UUID

/** Wire-level sync columns shared by records and tombstones. */
data class WireSync(
    val lamport: Long,
    val deviceId: String,
    val parentHash: String?,
    val ancestorHashes: List<String>,
    val contentHash: String,
    val updatedAt: Long,
) {
    fun toSyncColumns(): SyncColumns = SyncColumns(
        lamport = lamport,
        deviceId = deviceId,
        parentHash = parentHash,
        ancestorHashes = AncestorChain.encode(ancestorHashes),
        contentHash = contentHash,
        updatedAt = updatedAt,
    )

    companion object {
        fun from(sync: SyncColumns): WireSync = WireSync(
            lamport = sync.lamport,
            deviceId = sync.deviceId,
            parentHash = sync.parentHash,
            ancestorHashes = AncestorChain.decode(sync.ancestorHashes),
            contentHash = sync.contentHash,
            updatedAt = sync.updatedAt,
        )
    }
}

data class WireRecord(
    val entityType: String,
    val uuid: String,
    /** Envelope field set plus optional secret fields (password / private_key). */
    val fields: Map<String, Any?>,
    val sync: WireSync,
)

data class WireTombstone(
    val entityType: String,
    val uuid: String,
    val lamport: Long,
    val deviceId: String,
    val parentHash: String,
    val ancestorHashes: List<String>,
    val deletedAt: Long,
    val rev: Int?,
)

data class WireDevice(
    val deviceId: String,
    val name: String,
    val firstSeenAt: Long,
    val lastSeenAt: Long,
    val ackRev: Int,
    val revokedAt: Long?,
)

data class WirePayload(
    val schemaVer: Int = SCHEMA_VERSION,
    val rev: Long,
    val deviceId: String,
    val deviceName: String,
    val records: List<WireRecord>,
    val tombstones: List<WireTombstone>,
    val devices: List<WireDevice>,
) {
    companion object {
        const val SCHEMA_VERSION = 3
    }
}

enum class SyncRejectCode(val wire: String) {
    UPGRADE_REQUIRED("upgrade_required"),
    INVALID_FORMAT("invalid_format"),
    TOO_MANY_RECORDS("too_many_records"),
    HEADER_PAYLOAD_MISMATCH("header_payload_mismatch"),
    OLD_REV("old_rev"),
    WRONG_PASSPHRASE("wrong_passphrase"),
    LOCKED("locked"),
    NOT_CONFIGURED("not_configured"),
    PACKAGE_TAMPERED("tampered"),
    IO_ERROR("io_error"),
}

class SshSyncRejectedException(
    val code: SyncRejectCode,
    message: String = code.wire,
) : Exception(message)

/** Thrown by per-record validation to reject one record with a reason. */
class RecordRejectedException(val reason: String) : Exception(reason)

data class ValidationResult(
    val valid: List<WireRecord>,
    val rejected: List<RejectedRecord>,
)

data class RejectedRecord(
    val entityType: String,
    val uuid: String,
    val reason: String,
)

object SshSyncPayloadCodec {
    const val MAX_RECORDS = 10_000
    const val MAX_NAME = 200
    const val MAX_ADDRESS = 255
    const val MAX_USERNAME = 128
    const val MAX_PUBLIC_KEY = 16_384
    const val MAX_FINGERPRINT = 256
    const val MAX_PREF_JSON = 4096
    const val MAX_PASSWORD = 4096
    const val MAX_PRIVATE_KEY_TEXT = 1_048_576
    const val MAX_SUBSCRIPTION_BASE64 = 16 * 1024 * 1024

    val ROUTES = setOf("direct", "split", "node")
    val AUTH_METHODS = setOf("key", "password", "password_2fa")
    val KEY_ALGORITHMS = setOf("ed25519", "ecdsa-p256", "rsa")
    val KEY_SOURCES = setOf("generated", "imported")
    val SNIPPET_SCOPES = setOf("global", "host")
    val SNIPPET_ORIGINS = setOf("builtin", "user")
    val FORWARD_TYPES = setOf("local", "remote", "dynamic")
    val ENTITY_TYPES = setOf(
        SshEntityTypes.GROUP,
        SshEntityTypes.HOST,
        SshEntityTypes.KEY,
        SshEntityTypes.KNOWN_HOST,
        SshEntityTypes.SNIPPET,
        SshEntityTypes.PREF,
        SshEntityTypes.SUBSCRIPTION,
        SshEntityTypes.FORWARD_RULE,
    )
    val PREF_TYPES = mapOf(
        "term_font_size_dp" to "number_or_null",
        "term_font_family" to "string",
        "term_color_scheme" to "string",
        "keybar_preset" to "enum:standard,tmux,minimal",
        "keybar_ctrl_b" to "bool",
        "keybar_alt" to "bool",
        "input_mode" to "enum:zh,raw",
    )

    // ------------------------------------------------------------- canonical

    fun canonicalize(value: Any?): Any? = when (value) {
        is Map<*, *> -> {
            val sorted = TreeMap<String, Any?>()
            for ((k, v) in value) {
                if (k != null) sorted[k.toString()] = canonicalize(v)
            }
            sorted
        }
        is List<*> -> value.map { canonicalize(it) }
        else -> value
    }

    fun canonicalJson(value: Any?): String = Json.write(canonicalize(value))

    fun canonicalBase64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)

    fun decodeCanonicalBase64(text: String): ByteArray? {
        return try {
            val bytes = Base64.getDecoder().decode(text)
            if (Base64.getEncoder().encodeToString(bytes) != text) return null
            bytes
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    fun canonicalNumberValue(raw: Any?): String = Json.write(raw)

    // ------------------------------------------------------------- encoding

    fun encode(payload: WirePayload): ByteArray {
        val root = linkedMapOf<String, Any?>(
            "schema_ver" to payload.schemaVer,
            "rev" to payload.rev,
            "device" to linkedMapOf("id" to payload.deviceId, "name" to payload.deviceName),
            "records" to payload.records
                .sortedWith(compareBy({ it.entityType }, { it.uuid }))
                .map { encodeRecord(it) },
            "tombstones" to payload.tombstones
                .sortedWith(compareBy({ it.entityType }, { it.uuid }))
                .map { encodeTombstone(it) },
            "devices" to payload.devices.sortedBy { it.deviceId }.map { encodeDevice(it) },
        )
        return Json.write(root).toByteArray(Charsets.UTF_8)
    }

    private fun encodeRecord(r: WireRecord): Map<String, Any?> {
        val out = TreeMap<String, Any?>()
        out["entity_type"] = r.entityType
        out["uuid"] = r.uuid
        out["lamport"] = r.sync.lamport
        out["device_id"] = r.sync.deviceId
        out["parent_hash"] = r.sync.parentHash
        out["ancestor_hashes"] = r.sync.ancestorHashes
        out["content_hash"] = r.sync.contentHash
        out["updated_at"] = r.sync.updatedAt
        for ((k, v) in r.fields) out[k] = canonicalize(v)
        return out
    }

    private fun encodeTombstone(t: WireTombstone): Map<String, Any?> = linkedMapOf(
        "entity_type" to t.entityType,
        "uuid" to t.uuid,
        "lamport" to t.lamport,
        "device_id" to t.deviceId,
        "parent_hash" to t.parentHash,
        "ancestor_hashes" to t.ancestorHashes,
        "deleted_at" to t.deletedAt,
        "rev" to t.rev,
    )

    private fun encodeDevice(d: WireDevice): Map<String, Any?> = linkedMapOf(
        "device_id" to d.deviceId,
        "name" to d.name,
        "first_seen_at" to d.firstSeenAt,
        "last_seen_at" to d.lastSeenAt,
        "ack_rev" to d.ackRev,
        "revoked_at" to d.revokedAt,
    )

    // ------------------------------------------------------------- decoding

    fun decode(bytes: ByteArray): WirePayload {
        val root = try {
            Json.parse(String(bytes, Charsets.UTF_8))
        } catch (e: Exception) {
            throw SshSyncRejectedException(SyncRejectCode.INVALID_FORMAT)
        }
        if (root !is Map<*, *>) throw SshSyncRejectedException(SyncRejectCode.INVALID_FORMAT)
        val schema = (root["schema_ver"] as? Number)?.toInt()
            ?: throw SshSyncRejectedException(SyncRejectCode.INVALID_FORMAT)
        if (schema != WirePayload.SCHEMA_VERSION) {
            if (schema > WirePayload.SCHEMA_VERSION) {
                throw SshSyncRejectedException(SyncRejectCode.UPGRADE_REQUIRED)
            }
            throw SshSyncRejectedException(SyncRejectCode.INVALID_FORMAT)
        }
        val rev = longOrThrow(root["rev"])
        if (rev < 0) throw SshSyncRejectedException(SyncRejectCode.INVALID_FORMAT)
        val device = root["device"] as? Map<*, *>
            ?: throw SshSyncRejectedException(SyncRejectCode.INVALID_FORMAT)
        val deviceId = device["id"] as? String
            ?: throw SshSyncRejectedException(SyncRejectCode.INVALID_FORMAT)
        val deviceName = device["name"] as? String
            ?: throw SshSyncRejectedException(SyncRejectCode.INVALID_FORMAT)
        validateUuid(deviceId)

        val rawRecords = root["records"] as? List<*>
            ?: throw SshSyncRejectedException(SyncRejectCode.INVALID_FORMAT)
        val rawTombstones = root["tombstones"] as? List<*>
            ?: throw SshSyncRejectedException(SyncRejectCode.INVALID_FORMAT)
        val rawDevices = root["devices"] as? List<*>
            ?: throw SshSyncRejectedException(SyncRejectCode.INVALID_FORMAT)
        if (rawRecords.size + rawTombstones.size > MAX_RECORDS) {
            throw SshSyncRejectedException(SyncRejectCode.TOO_MANY_RECORDS)
        }

        val records = rawRecords.map { item ->
            val map = item as? Map<*, *>
                ?: throw SshSyncRejectedException(SyncRejectCode.INVALID_FORMAT)
            val type = map["entity_type"] as? String
                ?: throw SshSyncRejectedException(SyncRejectCode.INVALID_FORMAT)
            if (type !in ENTITY_TYPES) {
                throw SshSyncRejectedException(SyncRejectCode.UPGRADE_REQUIRED)
            }
            val uuid = map["uuid"] as? String
                ?: throw SshSyncRejectedException(SyncRejectCode.INVALID_FORMAT)
            val sync = parseSync(map)
            val fields = LinkedHashMap<String, Any?>()
            for ((k, v) in map) {
                val key = k as? String ?: continue
                if (key in RESERVED_RECORD_KEYS) continue
                fields[key] = v
            }
            WireRecord(type, uuid, fields, sync)
        }

        val tombstones = rawTombstones.map { item ->
            val map = item as? Map<*, *>
                ?: throw SshSyncRejectedException(SyncRejectCode.INVALID_FORMAT)
            val type = map["entity_type"] as? String
                ?: throw SshSyncRejectedException(SyncRejectCode.INVALID_FORMAT)
            if (type !in ENTITY_TYPES) {
                throw SshSyncRejectedException(SyncRejectCode.UPGRADE_REQUIRED)
            }
            val uuid = map["uuid"] as? String
                ?: throw SshSyncRejectedException(SyncRejectCode.INVALID_FORMAT)
            val ancestors = (map["ancestor_hashes"] as? List<*>)?.map {
                it as? String ?: throw SshSyncRejectedException(SyncRejectCode.INVALID_FORMAT)
            } ?: throw SshSyncRejectedException(SyncRejectCode.INVALID_FORMAT)
            val parent = map["parent_hash"] as? String
                ?: throw SshSyncRejectedException(SyncRejectCode.INVALID_FORMAT)
            val rev = when (val v = map["rev"]) {
                null -> null
                is Number -> v.toInt()
                else -> throw SshSyncRejectedException(SyncRejectCode.INVALID_FORMAT)
            }
            WireTombstone(
                entityType = type,
                uuid = uuid,
                lamport = longOrThrow(map["lamport"]),
                deviceId = map["device_id"] as? String
                    ?: throw SshSyncRejectedException(SyncRejectCode.INVALID_FORMAT),
                parentHash = parent,
                ancestorHashes = ancestors,
                deletedAt = longOrThrow(map["deleted_at"]),
                rev = rev,
            )
        }

        val devices = rawDevices.map { item ->
            val map = item as? Map<*, *>
                ?: throw SshSyncRejectedException(SyncRejectCode.INVALID_FORMAT)
            WireDevice(
                deviceId = map["device_id"] as? String
                    ?: throw SshSyncRejectedException(SyncRejectCode.INVALID_FORMAT),
                name = map["name"] as? String ?: "",
                firstSeenAt = longOrThrow(map["first_seen_at"]),
                lastSeenAt = longOrThrow(map["last_seen_at"]),
                ackRev = intOrThrow(map["ack_rev"]),
                revokedAt = map["revoked_at"]?.let { longOrThrow(it) },
            )
        }
        return WirePayload(
            schemaVer = schema,
            rev = rev,
            deviceId = deviceId,
            deviceName = deviceName,
            records = records,
            tombstones = tombstones,
            devices = devices,
        )
    }

    private val RESERVED_RECORD_KEYS = setOf(
        "entity_type",
        "uuid",
        "lamport",
        "device_id",
        "parent_hash",
        "ancestor_hashes",
        "content_hash",
        "updated_at",
    )

    private fun parseSync(map: Map<*, *>): WireSync {
        val ancestors = (map["ancestor_hashes"] as? List<*>)?.map {
            it as? String ?: throw SshSyncRejectedException(SyncRejectCode.INVALID_FORMAT)
        } ?: throw SshSyncRejectedException(SyncRejectCode.INVALID_FORMAT)
        val parent = when (val v = map["parent_hash"]) {
            null -> null
            is String -> v
            else -> throw SshSyncRejectedException(SyncRejectCode.INVALID_FORMAT)
        }
        return WireSync(
            lamport = longOrThrow(map["lamport"]),
            deviceId = map["device_id"] as? String
                ?: throw SshSyncRejectedException(SyncRejectCode.INVALID_FORMAT),
            parentHash = parent,
            ancestorHashes = ancestors,
            contentHash = map["content_hash"] as? String
                ?: throw SshSyncRejectedException(SyncRejectCode.INVALID_FORMAT),
            updatedAt = longOrThrow(map["updated_at"]),
        )
    }

    private fun longOrThrow(v: Any?): Long =
        (v as? Number)?.toLong() ?: throw SshSyncRejectedException(SyncRejectCode.INVALID_FORMAT)

    private fun intOrThrow(v: Any?): Int =
        (v as? Number)?.toInt() ?: throw SshSyncRejectedException(SyncRejectCode.INVALID_FORMAT)

    private fun validateUuid(text: String) {
        try {
            UUID.fromString(text)
        } catch (e: Exception) {
            throw SshSyncRejectedException(SyncRejectCode.INVALID_FORMAT)
        }
    }

    // ----------------------------------------------------------- validation

    /**
     * Validates every incoming record. Schema-level problems (unknown enum,
     * unknown pref key, invalid types) reject the whole package; per-record
     * content problems reject just that record and are reported.
     */
    fun validateRecords(records: List<WireRecord>): ValidationResult {
        val valid = ArrayList<WireRecord>()
        val rejected = ArrayList<RejectedRecord>()
        for (record in records) {
            try {
                validateRecord(record)
                valid += record
            } catch (e: RecordRejectedException) {
                rejected += RejectedRecord(record.entityType, record.uuid, e.reason)
            }
        }
        return ValidationResult(valid, rejected)
    }

    private fun validateRecord(r: WireRecord) {
        if (r.uuid.isEmpty() || r.uuid.length > 128 || containsControlOrBidi(r.uuid)) {
            throw RecordRejectedException("bad_uuid")
        }
        if (r.sync.contentHash.length != 64 || !r.sync.contentHash.all { it in "0123456789abcdef" }) {
            throw RecordRejectedException("bad_content_hash")
        }
        if (r.sync.lamport < 0) throw RecordRejectedException("bad_lamport")
        if (r.sync.deviceId.isEmpty() || containsControlOrBidi(r.sync.deviceId)) {
            throw RecordRejectedException("bad_device_id")
        }
        val chainCheck = AncestorChain.validate(r.sync.contentHash, r.sync.parentHash, r.sync.ancestorHashes)
        if (!chainCheck.ok) throw RecordRejectedException("bad_ancestor_chain")
        if (r.sync.parentHash != null && r.sync.parentHash.length != 64) {
            throw RecordRejectedException("bad_parent_hash")
        }
        val hashFields = hashFieldsFor(r)
        val expected = SshContentHash.compute(r.entityType, r.uuid, hashFields)
        if (expected != r.sync.contentHash) throw RecordRejectedException("content_hash_mismatch")

        when (r.entityType) {
            SshEntityTypes.GROUP -> validateGroup(r)
            SshEntityTypes.HOST -> validateHost(r)
            SshEntityTypes.KEY -> validateKey(r)
            SshEntityTypes.KNOWN_HOST -> validateKnownHost(r)
            SshEntityTypes.SNIPPET -> validateSnippet(r)
            SshEntityTypes.PREF -> validatePref(r)
            SshEntityTypes.SUBSCRIPTION -> validateSubscription(r)
            SshEntityTypes.FORWARD_RULE -> validateForwardRule(r)
            else -> throw SshSyncRejectedException(SyncRejectCode.UPGRADE_REQUIRED)
        }
    }

    private fun validateGroup(r: WireRecord) {
        val f = r.fields
        requireName(f["name"], "group_name")
        requireInt(f["sort_order"], "sort_order")
    }

    private fun validateHost(r: WireRecord) {
        val f = r.fields
        nullableString(f["group_uuid"], "group_uuid")
        requireName(f["name"], "name")
        val address = requireString(f["address"], "address", MAX_ADDRESS)
        if (address.isBlank() || address.any { it.isWhitespace() } || containsControlOrBidi(address)) {
            throw RecordRejectedException("bad_address")
        }
        requirePort(f["port"], "port")
        requireString(f["username"], "username", MAX_USERNAME).also {
            if (it.isBlank() || containsControlOrBidi(it)) throw RecordRejectedException("bad_username")
        }
        val route = requireString(f["route"], "route", 32)
        if (route !in ROUTES) throw SshSyncRejectedException(SyncRejectCode.UPGRADE_REQUIRED)
        nullableString(f["node_name"], "node_name")
        nullableString(f["node_server"], "node_server")
        f["node_port"]?.let { requirePort(it, "node_port") }
        val auth = requireString(f["auth_method"], "auth_method", 32)
        if (auth !in AUTH_METHODS) throw SshSyncRejectedException(SyncRejectCode.UPGRADE_REQUIRED)
        nullableString(f["key_uuid"], "key_uuid")
        requireBit(f["password_save_intent"], "password_save_intent")
        val passwordSync = requireBit(f["password_sync"], "password_sync")
        val secretRev = nullableString(f["secret_rev"], "secret_rev")
        requireBit(f["tmux_enabled"], "tmux_enabled")
        val session = requireString(f["tmux_session"], "tmux_session", 32)
        if (!Regex("[A-Za-z0-9_-]{1,32}").matches(session)) {
            throw RecordRejectedException("bad_tmux_session")
        }
        requireBit(f["tmux_exclusive"], "tmux_exclusive")
        requireBit(f["osc52_enabled"], "osc52_enabled")
        f["font_size_dp"]?.let { v ->
            val d = (v as? Number)?.toDouble() ?: throw RecordRejectedException("bad_font_size")
            if (!d.isFinite() || d < 10.0 || d > 18.0) throw RecordRejectedException("bad_font_size")
        }
        nullableString(f["font_family"], "font_family", 100)
        nullableString(f["color_scheme"], "color_scheme", 100)
        nullableString(f["jump_host_uuid"], "jump_host_uuid")
        val jumpChain = nullableString(f["jump_chain_json"], "jump_chain_json", 512)
        if (jumpChain != null && (f["jump_host_uuid"] == null || !com.justnpcx.starveil.feature.ssh.connect.JumpChain.isValidExtraJson(jumpChain))) {
            throw RecordRejectedException("bad_jump_chain")
        }
        if (f.containsKey("password")) {
            val p = f["password"]
            if (p !is String || p.length > MAX_PASSWORD) throw RecordRejectedException("bad_password")
        }
        if (passwordSync == 1 && (requireBit(f["password_save_intent"], "password_save_intent") != 1 || secretRev == null)) {
            throw RecordRejectedException("intent_invariant")
        }
    }

    private fun validateKey(r: WireRecord) {
        val f = r.fields
        requireName(f["name"], "key_name")
        val algorithm = requireString(f["algorithm"], "algorithm", 32)
        if (algorithm !in KEY_ALGORITHMS) throw SshSyncRejectedException(SyncRejectCode.UPGRADE_REQUIRED)
        requireString(f["public_key"], "public_key", MAX_PUBLIC_KEY).also {
            if (it.isBlank() || containsControlOrBidi(it)) throw RecordRejectedException("bad_public_key")
        }
        requireString(f["fingerprint"], "fingerprint", MAX_FINGERPRINT).also {
            if (it.isBlank() || containsControlOrBidi(it)) throw RecordRejectedException("bad_fingerprint")
        }
        requireBit(f["private_encrypted"], "private_encrypted")
        val source = requireString(f["source"], "source", 32)
        if (source !in KEY_SOURCES) throw SshSyncRejectedException(SyncRejectCode.UPGRADE_REQUIRED)
        val syncOptIn = requireBit(f["sync_opt_in"], "sync_opt_in")
        val secretRev = nullableString(f["secret_rev"], "secret_rev")
        requireBit(f["require_auth_each_connect"], "require_auth_each_connect")
        val createdAt = requireLong(f["created_at"], "created_at")
        if (createdAt < 0) throw RecordRejectedException("bad_created_at")
        if (f.containsKey("private_key")) {
            val k = f["private_key"]
            if (k !is String || k.length > MAX_PRIVATE_KEY_TEXT) {
                throw RecordRejectedException("bad_private_key")
            }
        }
        if (syncOptIn == 1 && (secretRev == null || source != "imported")) {
            throw RecordRejectedException("intent_invariant")
        }
    }

    private fun validateKnownHost(r: WireRecord) {
        val f = r.fields
        val address = requireString(f["address"], "address", MAX_ADDRESS)
        if (containsControlOrBidi(address)) throw RecordRejectedException("bad_address")
        val normalized = when (val res = HostAddressNormalizer.normalize(address)) {
            is HostAddressNormalizer.Result.Ok -> res.normalized
            is HostAddressNormalizer.Result.Invalid -> throw RecordRejectedException("bad_address")
        }
        if (normalized != address) throw RecordRejectedException("non_normalized_address")
        val port = requirePort(f["port"], "port")
        val algorithm = requireString(f["algorithm"], "algorithm", 64)
        if (algorithm != algorithm.trim().lowercase()) throw RecordRejectedException("non_normalized_algorithm")
        requireString(f["fingerprint"], "fingerprint", MAX_FINGERPRINT).also {
            if (it.isBlank() || containsControlOrBidi(it)) throw RecordRejectedException("bad_fingerprint")
        }
        val expected = KnownHostId.uuidFor(address, port, algorithm).toString()
        if (r.uuid != expected) throw RecordRejectedException("deterministic_uuid_mismatch")
        requireLong(f["trusted_at"], "trusted_at")
        nullableString(f["source_device"], "source_device", 64)
    }

    private fun validateSnippet(r: WireRecord) {
        val f = r.fields
        requireName(f["name"], "snippet_name")
        val command = requireString(f["command"], "snippet_command", MAX_PRIVATE_KEY_TEXT)
        if (command.trim().isEmpty()) throw RecordRejectedException("empty_command")
        if (SnippetRules.containsControlChars(command)) throw RecordRejectedException("control_chars")
        if (command.toByteArray(Charsets.UTF_8).size > SnippetRules.MAX_BYTES) {
            throw RecordRejectedException("command_too_long")
        }
        val scope = requireString(f["scope"], "scope", 32)
        if (scope !in SNIPPET_SCOPES) throw SshSyncRejectedException(SyncRejectCode.UPGRADE_REQUIRED)
        val hostUuid = nullableString(f["host_uuid"], "host_uuid")
        if (scope == "host" && hostUuid.isNullOrBlank()) throw RecordRejectedException("host_required")
        if (scope == "global" && hostUuid != null) throw RecordRejectedException("unexpected_host_uuid")
        requireBit(f["enabled"], "enabled")
        val origin = requireString(f["origin"], "origin", 32)
        if (origin !in SNIPPET_ORIGINS) throw SshSyncRejectedException(SyncRejectCode.UPGRADE_REQUIRED)
        val builtinKey = nullableString(f["builtin_key"], "builtin_key")
        if (builtinKey != null) {
            val expected = SshBuiltins.uuidFor(builtinKey).toString()
            if (r.uuid != expected) throw RecordRejectedException("deterministic_uuid_mismatch")
        }
    }

    private fun validatePref(r: WireRecord) {
        val f = r.fields
        val key = requireString(f["key"], "key", 128)
        val kind = PREF_TYPES[key]
            ?: throw SshSyncRejectedException(SyncRejectCode.UPGRADE_REQUIRED)
        if (key != r.uuid) throw RecordRejectedException("pref_uuid_key_mismatch")
        val valueJson = requireString(f["value_json"], "value_json", MAX_PREF_JSON)
        val parsed = try {
            Json.parse(valueJson)
        } catch (e: Exception) {
            throw RecordRejectedException("non_canonical_value_json")
        }
        if (canonicalJson(parsed) != valueJson) throw RecordRejectedException("non_canonical_value_json")
        when {
            kind == "number_or_null" -> {
                if (parsed != null && parsed !is Number) throw RecordRejectedException("bad_pref_value")
                if (parsed is Number && !parsed.toDouble().isFinite()) {
                    throw RecordRejectedException("bad_pref_value")
                }
            }
            kind == "string" -> {
                if (parsed !is String) throw RecordRejectedException("bad_pref_value")
                if (containsControlOrBidi(parsed)) throw RecordRejectedException("control_chars")
                if (parsed.length > 200) throw RecordRejectedException("too_long")
            }
            kind == "bool" -> {
                if (parsed !is Boolean) throw RecordRejectedException("bad_pref_value")
            }
            kind.startsWith("enum:") -> {
                val allowed = kind.removePrefix("enum:").split(",").toSet()
                if (parsed !is String || parsed !in allowed) {
                    throw SshSyncRejectedException(SyncRejectCode.UPGRADE_REQUIRED)
                }
            }
        }
    }

    private fun validateSubscription(r: WireRecord) {
        if (r.uuid != "subscription") throw RecordRejectedException("subscription_uuid")
        val f = r.fields
        val blob = requireString(f["blob_base64"], "blob_base64", MAX_SUBSCRIPTION_BASE64)
        if (decodeCanonicalBase64(blob) == null) throw RecordRejectedException("non_canonical_base64")
    }

    private fun validateForwardRule(r: WireRecord) {
        val f = r.fields
        val hostUuid = requireString(f["host_uuid"], "host_uuid", 128)
        if (hostUuid.isBlank()) throw RecordRejectedException("bad_host_uuid")
        val type = requireString(f["type"], "type", 32)
        if (type !in FORWARD_TYPES) throw SshSyncRejectedException(SyncRejectCode.UPGRADE_REQUIRED)
        val listenAddress = requireString(f["listen_address"], "listen_address", MAX_ADDRESS)
        if (listenAddress.isBlank() || listenAddress.any { it.isWhitespace() }) {
            throw RecordRejectedException("bad_listen_address")
        }
        requirePort(f["listen_port"], "listen_port")
        val targetAddress = nullableString(f["target_address"], "target_address", MAX_ADDRESS)
        val targetPortRaw = f["target_port"]
        if (type == "dynamic") {
            if (targetAddress != null || targetPortRaw != null) {
                throw RecordRejectedException("unexpected_target")
            }
        } else {
            if (targetAddress == null || targetAddress.isBlank() ||
                targetAddress.any { it.isWhitespace() }
            ) {
                throw RecordRejectedException("bad_target_address")
            }
            requirePort(targetPortRaw, "target_port")
        }
        requireBit(f["enabled"], "enabled")
        val bindLan = requireBit(f["bind_lan"], "bind_lan")
        if (bindLan == 0 && listenAddress != "127.0.0.1") {
            throw RecordRejectedException("loopback_invariant")
        }
        if (f.containsKey("bind_lan_effective")) {
            throw RecordRejectedException("unexpected_local_field")
        }
    }

    fun validateTombstones(tombstones: List<WireTombstone>): Pair<List<WireTombstone>, List<RejectedRecord>> {
        val valid = ArrayList<WireTombstone>()
        val rejected = ArrayList<RejectedRecord>()
        for (t in tombstones) {
            try {
                if (t.entityType !in ENTITY_TYPES) {
                    throw SshSyncRejectedException(SyncRejectCode.UPGRADE_REQUIRED)
                }
                if (t.uuid.isEmpty() || t.uuid.length > 128 || containsControlOrBidi(t.uuid)) {
                    throw RecordRejectedException("bad_uuid")
                }
                if (t.lamport < 0) throw RecordRejectedException("bad_lamport")
                if (t.deviceId.isEmpty()) throw RecordRejectedException("bad_device_id")
                if (t.parentHash.isEmpty() || t.parentHash.length != 64) {
                    throw RecordRejectedException("bad_parent_hash")
                }
                val check = AncestorChain.validateTombstone(t.parentHash, t.ancestorHashes)
                if (!check.ok) throw RecordRejectedException("bad_ancestor_chain")
                if (t.deletedAt < 0) throw RecordRejectedException("bad_deleted_at")
                if (t.rev != null && t.rev < 0) throw RecordRejectedException("bad_rev")
                if (t.entityType == SshEntityTypes.PREF && t.uuid !in PREF_TYPES) {
                    throw SshSyncRejectedException(SyncRejectCode.UPGRADE_REQUIRED)
                }
                if (t.entityType == SshEntityTypes.SUBSCRIPTION && t.uuid != "subscription") {
                    throw RecordRejectedException("subscription_uuid")
                }
                if (t.entityType == SshEntityTypes.KNOWN_HOST) {
                    // Deterministic UUIDs are checked against the derived value;
                    // a tombstone does not carry the natural key fields, so
                    // only format validity can be checked here.
                    try {
                        UUID.fromString(t.uuid)
                    } catch (e: Exception) {
                        throw RecordRejectedException("deterministic_uuid_mismatch")
                    }
                }
                valid += t
            } catch (e: RecordRejectedException) {
                rejected += RejectedRecord(t.entityType, t.uuid, e.reason)
            }
        }
        return valid to rejected
    }

    // ------------------------------------------------------- hash field sets

    fun hashFieldsFor(r: WireRecord): Map<String, Any?> {
        val f = r.fields
        return when (r.entityType) {
            SshEntityTypes.GROUP -> SshContentHash.groupFields(
                name = requireString(f["name"], "name", MAX_NAME),
                sortOrder = requireInt(f["sort_order"], "sort_order"),
            )
            SshEntityTypes.HOST -> SshContentHash.hostFields(
                groupUuid = f["group_uuid"] as? String,
                name = requireString(f["name"], "name", MAX_NAME),
                address = requireString(f["address"], "address", MAX_ADDRESS),
                port = requireInt(f["port"], "port"),
                username = requireString(f["username"], "username", MAX_USERNAME),
                route = requireString(f["route"], "route", 32),
                nodeName = f["node_name"] as? String,
                nodeServer = f["node_server"] as? String,
                nodePort = (f["node_port"] as? Number)?.toInt(),
                authMethod = requireString(f["auth_method"], "auth_method", 32),
                keyUuid = f["key_uuid"] as? String,
                passwordSaveIntent = requireInt(f["password_save_intent"], "password_save_intent"),
                passwordSync = requireInt(f["password_sync"], "password_sync"),
                secretRev = f["secret_rev"] as? String,
                tmuxEnabled = requireInt(f["tmux_enabled"], "tmux_enabled"),
                tmuxSession = requireString(f["tmux_session"], "tmux_session", 32),
                tmuxExclusive = requireInt(f["tmux_exclusive"], "tmux_exclusive"),
                osc52Enabled = requireInt(f["osc52_enabled"], "osc52_enabled"),
                fontSizeDp = (f["font_size_dp"] as? Number)?.toDouble(),
                fontFamily = f["font_family"] as? String,
                colorScheme = f["color_scheme"] as? String,
                jumpHostUuid = f["jump_host_uuid"] as? String,
                jumpChainJson = f["jump_chain_json"] as? String,
            )
            SshEntityTypes.KEY -> SshContentHash.keyFields(
                name = requireString(f["name"], "name", MAX_NAME),
                algorithm = requireString(f["algorithm"], "algorithm", 32),
                publicKey = requireString(f["public_key"], "public_key", MAX_PUBLIC_KEY),
                fingerprint = requireString(f["fingerprint"], "fingerprint", MAX_FINGERPRINT),
                privateEncrypted = requireInt(f["private_encrypted"], "private_encrypted"),
                source = requireString(f["source"], "source", 32),
                syncOptIn = requireInt(f["sync_opt_in"], "sync_opt_in"),
                secretRev = f["secret_rev"] as? String,
                requireAuthEachConnect = requireInt(f["require_auth_each_connect"], "require_auth_each_connect"),
                createdAt = requireLong(f["created_at"], "created_at"),
            )
            SshEntityTypes.KNOWN_HOST -> SshContentHash.knownHostFields(
                address = requireString(f["address"], "address", MAX_ADDRESS),
                port = requireInt(f["port"], "port"),
                algorithm = requireString(f["algorithm"], "algorithm", 64),
                fingerprint = requireString(f["fingerprint"], "fingerprint", MAX_FINGERPRINT),
            )
            SshEntityTypes.SNIPPET -> SshContentHash.snippetFields(
                name = requireString(f["name"], "name", MAX_NAME),
                command = requireString(f["command"], "command", MAX_PRIVATE_KEY_TEXT),
                scope = requireString(f["scope"], "scope", 32),
                hostUuid = f["host_uuid"] as? String,
                enabled = requireInt(f["enabled"], "enabled"),
                origin = requireString(f["origin"], "origin", 32),
                builtinKey = f["builtin_key"] as? String,
            )
            SshEntityTypes.PREF -> linkedMapOf(
                "key" to requireString(f["key"], "key", 128),
                "value_json" to requireString(f["value_json"], "value_json", MAX_PREF_JSON),
            )
            SshEntityTypes.SUBSCRIPTION -> linkedMapOf(
                "blob_base64" to requireString(f["blob_base64"], "blob_base64", MAX_SUBSCRIPTION_BASE64),
            )
            SshEntityTypes.FORWARD_RULE -> SshContentHash.forwardRuleFields(
                hostUuid = requireString(f["host_uuid"], "host_uuid", 128),
                type = requireString(f["type"], "type", 32),
                listenAddress = requireString(f["listen_address"], "listen_address", MAX_ADDRESS),
                listenPort = requireInt(f["listen_port"], "listen_port"),
                targetAddress = f["target_address"] as? String,
                targetPort = (f["target_port"] as? Number)?.toInt(),
                enabled = requireInt(f["enabled"], "enabled"),
                bindLan = requireInt(f["bind_lan"], "bind_lan"),
            )
            else -> throw RecordRejectedException("unknown_entity")
        }
    }

    // ------------------------------------------------------ entity <-> wire

    fun groupWire(e: SshGroupEntity): WireRecord = WireRecord(
        SshEntityTypes.GROUP,
        e.uuid,
        SshContentHash.groupFields(e.name, e.sortOrder),
        WireSync.from(e.sync),
    )

    fun hostWire(e: SshHostEntity, password: String? = null): WireRecord {
        val fields = LinkedHashMap<String, Any?>()
        fields.putAll(
            SshContentHash.hostFields(
                groupUuid = e.groupUuid,
                name = e.name,
                address = e.address,
                port = e.port,
                username = e.username,
                route = e.route,
                nodeName = e.nodeName,
                nodeServer = e.nodeServer,
                nodePort = e.nodePort,
                authMethod = e.authMethod,
                keyUuid = e.keyUuid,
                passwordSaveIntent = e.passwordSaveIntent,
                passwordSync = e.passwordSync,
                secretRev = e.secretRev,
                tmuxEnabled = e.tmuxEnabled,
                tmuxSession = e.tmuxSession,
                tmuxExclusive = e.tmuxExclusive,
                osc52Enabled = e.osc52Enabled,
                fontSizeDp = e.fontSizeDp,
                fontFamily = e.fontFamily,
                colorScheme = e.colorScheme,
                jumpHostUuid = e.jumpHostUuid,
                jumpChainJson = e.jumpChainJson,
            ),
        )
        if (password != null) fields["password"] = password
        return WireRecord(SshEntityTypes.HOST, e.uuid, fields, WireSync.from(e.sync))
    }

    fun keyWire(e: SshKeyEntity, privateKey: String? = null): WireRecord {
        val fields = LinkedHashMap<String, Any?>()
        fields.putAll(
            SshContentHash.keyFields(
                name = e.name,
                algorithm = e.algorithm,
                publicKey = e.publicKey,
                fingerprint = e.fingerprint,
                privateEncrypted = e.privateEncrypted,
                source = e.source,
                syncOptIn = e.syncOptIn,
                secretRev = e.secretRev,
                requireAuthEachConnect = e.requireAuthEachConnect,
                createdAt = e.createdAt,
            ),
        )
        if (privateKey != null) fields["private_key"] = privateKey
        return WireRecord(SshEntityTypes.KEY, e.uuid, fields, WireSync.from(e.sync))
    }

    fun knownHostWire(e: SshKnownHostEntity): WireRecord = WireRecord(
        SshEntityTypes.KNOWN_HOST,
        e.uuid,
        linkedMapOf(
            "address" to e.address,
            "port" to e.port,
            "algorithm" to e.algorithm,
            "fingerprint" to e.fingerprint,
            "trusted_at" to e.trustedAt,
            "source_device" to e.sourceDevice,
        ),
        WireSync.from(e.sync),
    )

    fun snippetWire(e: SshSnippetEntity): WireRecord = WireRecord(
        SshEntityTypes.SNIPPET,
        e.uuid,
        SshContentHash.snippetFields(
            name = e.name,
            command = e.command,
            scope = e.scope,
            hostUuid = e.hostUuid,
            enabled = e.enabled,
            origin = e.origin,
            builtinKey = e.builtinKey,
        ),
        WireSync.from(e.sync),
    )

    fun forwardRuleWire(e: SshForwardRuleEntity): WireRecord = WireRecord(
        SshEntityTypes.FORWARD_RULE,
        e.uuid,
        SshContentHash.forwardRuleFields(
            hostUuid = e.hostUuid,
            type = e.type,
            listenAddress = e.listenAddress,
            listenPort = e.listenPort,
            targetAddress = e.targetAddress,
            targetPort = e.targetPort,
            enabled = e.enabled,
            bindLan = e.bindLan,
        ),
        WireSync.from(e.sync),
    )

    fun prefWire(key: String, valueJson: String, sync: SyncColumns): WireRecord = WireRecord(
        SshEntityTypes.PREF,
        key,
        linkedMapOf("key" to key, "value_json" to valueJson),
        WireSync.from(sync),
    )

    fun subscriptionWire(blobBase64: String, sync: SyncColumns): WireRecord = WireRecord(
        SshEntityTypes.SUBSCRIPTION,
        "subscription",
        linkedMapOf("blob_base64" to blobBase64),
        WireSync.from(sync),
    )

    fun tombstoneWire(e: SshTombstoneEntity): WireTombstone = WireTombstone(
        entityType = e.entityType,
        uuid = e.uuid,
        lamport = e.lamport,
        deviceId = e.deviceId,
        parentHash = e.parentHash,
        ancestorHashes = AncestorChain.decode(e.ancestorHashes),
        deletedAt = e.deletedAt,
        rev = e.rev,
    )

    fun deviceWire(d: SshDeviceEntity): WireDevice = WireDevice(
        deviceId = d.deviceId,
        name = d.name,
        firstSeenAt = d.firstSeenAt,
        lastSeenAt = d.lastSeenAt,
        ackRev = d.ackRev,
        revokedAt = d.revokedAt,
    )

    fun wireToGroup(r: WireRecord): SshGroupEntity {
        val f = r.fields
        return SshGroupEntity(
            uuid = r.uuid,
            name = requireString(f["name"], "name", MAX_NAME),
            sortOrder = requireInt(f["sort_order"], "sort_order"),
            sync = r.sync.toSyncColumns(),
        )
    }

    fun wireToHost(r: WireRecord): SshHostEntity {
        val f = r.fields
        return SshHostEntity(
            uuid = r.uuid,
            groupUuid = f["group_uuid"] as? String,
            name = requireString(f["name"], "name", MAX_NAME),
            address = requireString(f["address"], "address", MAX_ADDRESS),
            port = requireInt(f["port"], "port"),
            username = requireString(f["username"], "username", MAX_USERNAME),
            route = requireString(f["route"], "route", 32),
            nodeName = f["node_name"] as? String,
            nodeServer = f["node_server"] as? String,
            nodePort = (f["node_port"] as? Number)?.toInt(),
            authMethod = requireString(f["auth_method"], "auth_method", 32),
            keyUuid = f["key_uuid"] as? String,
            passwordSaveIntent = requireInt(f["password_save_intent"], "password_save_intent"),
            passwordCiphertext = null,
            secretRev = f["secret_rev"] as? String,
            secretRevLocal = null,
            passwordSync = requireInt(f["password_sync"], "password_sync"),
            passwordSyncEffective = 0,
            tmuxEnabled = requireInt(f["tmux_enabled"], "tmux_enabled"),
            tmuxSession = requireString(f["tmux_session"], "tmux_session", 32),
            tmuxExclusive = requireInt(f["tmux_exclusive"], "tmux_exclusive"),
            osc52Enabled = requireInt(f["osc52_enabled"], "osc52_enabled"),
            osc52Effective = 0,
            fontSizeDp = (f["font_size_dp"] as? Number)?.toDouble(),
            fontFamily = f["font_family"] as? String,
            colorScheme = f["color_scheme"] as? String,
            jumpHostUuid = f["jump_host_uuid"] as? String,
            jumpChainJson = f["jump_chain_json"] as? String,
            lastConnectedAt = null,
            sync = r.sync.toSyncColumns(),
        )
    }

    fun wireToKey(r: WireRecord): SshKeyEntity {
        val f = r.fields
        return SshKeyEntity(
            uuid = r.uuid,
            name = requireString(f["name"], "name", MAX_NAME),
            algorithm = requireString(f["algorithm"], "algorithm", 32),
            publicKey = requireString(f["public_key"], "public_key", MAX_PUBLIC_KEY),
            fingerprint = requireString(f["fingerprint"], "fingerprint", MAX_FINGERPRINT),
            privateCiphertext = null,
            privateEncrypted = requireInt(f["private_encrypted"], "private_encrypted"),
            source = requireString(f["source"], "source", 32),
            syncOptIn = requireInt(f["sync_opt_in"], "sync_opt_in"),
            syncOptInEffective = 0,
            secretRev = f["secret_rev"] as? String,
            secretRevLocal = null,
            requireAuthEachConnect = requireInt(f["require_auth_each_connect"], "require_auth_each_connect"),
            createdAt = requireLong(f["created_at"], "created_at"),
            sync = r.sync.toSyncColumns(),
        )
    }

    fun wireToKnownHost(r: WireRecord, trustSource: String): SshKnownHostEntity {
        val f = r.fields
        return SshKnownHostEntity(
            uuid = r.uuid,
            address = requireString(f["address"], "address", MAX_ADDRESS),
            port = requireInt(f["port"], "port"),
            algorithm = requireString(f["algorithm"], "algorithm", 64),
            fingerprint = requireString(f["fingerprint"], "fingerprint", MAX_FINGERPRINT),
            trustSource = trustSource,
            trustedAt = requireLong(f["trusted_at"], "trusted_at"),
            sourceDevice = f["source_device"] as? String,
            sync = r.sync.toSyncColumns(),
        )
    }

    fun wireToSnippet(r: WireRecord): SshSnippetEntity {
        val f = r.fields
        return SshSnippetEntity(
            uuid = r.uuid,
            name = requireString(f["name"], "name", MAX_NAME),
            command = requireString(f["command"], "command", MAX_PRIVATE_KEY_TEXT),
            scope = requireString(f["scope"], "scope", 32),
            hostUuid = f["host_uuid"] as? String,
            enabled = requireInt(f["enabled"], "enabled"),
            origin = requireString(f["origin"], "origin", 32),
            builtinKey = f["builtin_key"] as? String,
            sync = r.sync.toSyncColumns(),
        )
    }

    fun wireToForwardRule(r: WireRecord): SshForwardRuleEntity {
        val f = r.fields
        return SshForwardRuleEntity(
            uuid = r.uuid,
            hostUuid = requireString(f["host_uuid"], "host_uuid", 128),
            type = requireString(f["type"], "type", 32),
            listenAddress = requireString(f["listen_address"], "listen_address", MAX_ADDRESS),
            listenPort = requireInt(f["listen_port"], "listen_port"),
            targetAddress = f["target_address"] as? String,
            targetPort = (f["target_port"] as? Number)?.toInt(),
            enabled = requireInt(f["enabled"], "enabled"),
            bindLan = requireInt(f["bind_lan"], "bind_lan"),
            bindLanEffective = 0,
            sync = r.sync.toSyncColumns(),
        )
    }

    // ------------------------------------------------------------- helpers

    fun containsControlOrBidi(text: String): Boolean {
        for (c in text) {
            val code = c.code
            if (code < 0x20 && c != '\t' && c != '\n' && c != '\r') return true
            if (code == 0x7F || (code in 0x80..0x9F)) return true
            if (code in 0x202A..0x202E || code in 0x2066..0x2069 || code == 0x200E || code == 0x200F) {
                return true
            }
        }
        return false
    }

    private fun requireString(v: Any?, field: String, max: Int): String {
        val s = v as? String ?: throw RecordRejectedException("bad_$field")
        if (s.length > max) throw RecordRejectedException("too_long_$field")
        if (containsControlOrBidi(s)) throw RecordRejectedException("control_chars")
        return s
    }

    private fun requireName(v: Any?, field: String): String {
        val s = requireString(v, field, MAX_NAME)
        if (s.trim().isEmpty()) throw RecordRejectedException("empty_$field")
        return s
    }

    private fun nullableString(v: Any?, field: String, max: Int = 255): String? {
        if (v == null) return null
        return requireString(v, field, max)
    }

    private fun requireInt(v: Any?, field: String): Int {
        val n = v as? Number ?: throw RecordRejectedException("bad_$field")
        if (n.toDouble() != n.toLong().toDouble()) throw RecordRejectedException("bad_$field")
        return n.toInt()
    }

    private fun requireLong(v: Any?, field: String): Long {
        val n = v as? Number ?: throw RecordRejectedException("bad_$field")
        if (n.toDouble() != n.toLong().toDouble()) throw RecordRejectedException("bad_$field")
        return n.toLong()
    }

    private fun requireBit(v: Any?, field: String): Int {
        val i = requireInt(v, field)
        if (i != 0 && i != 1) throw RecordRejectedException("bad_$field")
        return i
    }

    private fun requirePort(v: Any?, field: String): Int {
        val port = requireInt(v, field)
        if (port !in 1..65535) throw RecordRejectedException("bad_$field")
        return port
    }

    fun intValue(v: Any?): Int = (v as? Number)?.toInt() ?: 0
    fun longValue(v: Any?): Long = (v as? Number)?.toLong() ?: 0L
    fun doubleValueOrNull(v: Any?): Double? = (v as? Number)?.toDouble()
}
