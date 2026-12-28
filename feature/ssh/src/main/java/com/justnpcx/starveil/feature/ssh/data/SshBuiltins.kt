package com.justnpcx.starveil.feature.ssh.data

import androidx.sqlite.db.SupportSQLiteDatabase
import java.security.MessageDigest
import java.util.UUID

/** RFC 9562 UUIDv5 (SHA-1) over a namespace and UTF-8 name. */
object SshUuidV5 {
    val DNS_NAMESPACE: UUID = UUID.fromString("6ba7b810-9dad-11d1-80b4-00c04fd430c8")

    fun uuidFor(namespace: UUID, name: String): String {
        val sha1 = MessageDigest.getInstance("SHA-1")
        sha1.update(uuidBytes(namespace))
        sha1.update(name.toByteArray(Charsets.UTF_8))
        val hash = sha1.digest()
        val out = hash.copyOfRange(0, 16)
        out[6] = ((out[6].toInt() and 0x0f) or 0x50).toByte() // version 5
        out[8] = ((out[8].toInt() and 0x3f) or 0x80).toByte() // RFC 4122 variant
        var msb = 0L
        var lsb = 0L
        for (i in 0 until 8) msb = (msb shl 8) or (out[i].toLong() and 0xff)
        for (i in 0 until 8) lsb = (lsb shl 8) or (out[8 + i].toLong() and 0xff)
        return UUID(msb, lsb).toString()
    }

    private fun uuidBytes(uuid: UUID): ByteArray {
        val out = ByteArray(16)
        val msb = uuid.mostSignificantBits
        val lsb = uuid.leastSignificantBits
        for (i in 0 until 8) out[i] = (msb ushr (56 - 8 * i)).toByte()
        for (i in 0 until 8) out[8 + i] = (lsb ushr (56 - 8 * i)).toByte()
        return out
    }
}

data class BuiltinSnippet(
    val key: String,
    val name: String,
    val command: String,
    val seedVersion: Int = 1,
)

/**
 * D-segment builtin starter pack and its deterministic seed identity.
 *
 * Names are stored in Chinese in the synced entity so two devices seeding
 * independently produce the same content_hash (locale-independent).
 */
object SshBuiltins {
    const val SEED_VERSION = 1
    const val NAME_PREFIX = "starveil:builtin-snippet:v1:"

    val BUILTINS: List<BuiltinSnippet> = listOf(
        BuiltinSnippet("list_files", "列出文件", "ls -la"),
        BuiltinSnippet("disk_usage", "查看磁盘空间", "df -h"),
        BuiltinSnippet("memory_usage", "查看内存", "free -h"),
        BuiltinSnippet("docker_ps", "查看容器", "docker ps"),
        BuiltinSnippet("uptime", "查看运行时长", "uptime"),
        BuiltinSnippet("listening_ports", "查看监听端口", "ss -tlnp"),
    )

    fun canonicalName(builtinKey: String): String = NAME_PREFIX + builtinKey

    fun uuidFor(builtinKey: String): String =
        SshUuidV5.uuidFor(SshUuidV5.DNS_NAMESPACE, canonicalName(builtinKey))

    fun seedEntity(
        builtin: BuiltinSnippet,
        deviceId: String,
        lamport: Long,
        now: Long,
    ): SshSnippetEntity {
        val base = SshSnippetEntity(
            uuid = uuidFor(builtin.key),
            name = builtin.name,
            command = builtin.command,
            scope = "global",
            hostUuid = null,
            enabled = 1,
            origin = "builtin",
            builtinKey = builtin.key,
        )
        val hash = SshContentHash.snippet(base)
        return base.copy(
            sync = SyncColumns(
                lamport = lamport,
                deviceId = deviceId,
                parentHash = null,
                ancestorHashes = "[]",
                contentHash = hash,
                updatedAt = now,
            ),
        )
    }

    /**
     * Raw-SQL seeder used from Room's onOpen callback so every time the
     * independent database is opened, any builtin introduced after the
     * watermark is seeded. The whole batch and the watermark advance share one
     * transaction; a crash rolls everything back and the next open retries.
     * Seeding never sets pending_upload or bumps local_change_counter.
     */
    fun seedRaw(db: SupportSQLiteDatabase, now: Long) {
        val version = db.query("SELECT builtin_seed_version FROM ssh_sync_state WHERE id = 1").use { c ->
            if (c.moveToFirst()) c.getInt(0) else return
        }
        if (version >= SEED_VERSION) return
        val deviceId = db.query("SELECT device_id FROM ssh_device WHERE is_self = 1 LIMIT 1").use { c ->
            if (c.moveToFirst()) c.getString(0) else return
        }
        val lamport = db.query("SELECT lamport_counter FROM ssh_sync_state WHERE id = 1").use { c ->
            if (c.moveToFirst()) c.getLong(0) else 0L
        }
        db.beginTransaction()
        try {
            var counter = lamport
            for (builtin in BUILTINS) {
                if (builtin.seedVersion <= version) continue
                val uuid = uuidFor(builtin.key)
                val exists = db.query(
                    "SELECT 1 FROM ssh_snippet WHERE uuid = ? OR builtin_key = ? LIMIT 1",
                    arrayOf<Any>(uuid, builtin.key),
                ).use { it.moveToFirst() }
                val tomb = db.query(
                    "SELECT 1 FROM ssh_tombstone WHERE entity_type = ? AND uuid = ? LIMIT 1",
                    arrayOf<Any>(SshEntityTypes.SNIPPET, uuid),
                ).use { it.moveToFirst() }
                if (exists || tomb) continue
                counter += 1
                val entity = seedEntity(builtin, deviceId, counter, now)
                db.execSQL(
                    "INSERT OR REPLACE INTO ssh_snippet " +
                        "(uuid, name, command, scope, host_uuid, enabled, origin, builtin_key, " +
                        "lamport, device_id, parent_hash, ancestor_hashes, content_hash, updated_at) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    arrayOf<Any?>(
                        entity.uuid,
                        entity.name,
                        entity.command,
                        entity.scope,
                        entity.hostUuid,
                        entity.enabled,
                        entity.origin,
                        entity.builtinKey,
                        entity.sync.lamport,
                        entity.sync.deviceId,
                        entity.sync.parentHash,
                        entity.sync.ancestorHashes,
                        entity.sync.contentHash,
                        entity.sync.updatedAt,
                    ),
                )
            }
            db.execSQL(
                "UPDATE ssh_sync_state SET lamport_counter = ?, builtin_seed_version = ? WHERE id = 1",
                arrayOf<Any>(counter, SEED_VERSION),
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
}

/** Validation rules shared by the snippet editor and the store. */
object SnippetRules {
    const val MAX_BYTES = 1_048_576

    /** Rejects ESC, C0 (except tab/newline), DEL and C1 controls. */
    fun containsControlChars(text: String): Boolean = text.any { ch ->
        val c = ch.code
        (c in 0x00..0x1f && ch != '\t' && ch != '\n') || c == 0x7f || (c in 0x80..0x9f)
    }
}
