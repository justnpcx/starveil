package com.justnpcx.starveil.feature.ssh.data

import androidx.room.withTransaction
import com.justnpcx.starveil.feature.ssh.crypto.Ed25519Keys
import com.justnpcx.starveil.feature.ssh.crypto.GeneratedEd25519Key
import com.justnpcx.starveil.feature.ssh.crypto.SecretCipher
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.flow.Flow

object SshEntityTypes {
    const val GROUP = "group"
    const val HOST = "host"
    const val KEY = "key"
    const val KNOWN_HOST = "known_host"
    const val SNIPPET = "snippet"
}

class SshValidationException(
    val field: String,
    val code: String,
) : Exception("$field:$code")

data class HostSaveRequest(
    val uuid: String? = null,
    val name: String,
    val address: String,
    val port: Int,
    val username: String,
    val groupUuid: String? = null,
    val route: String = "direct",
    val nodeName: String? = null,
    val nodeServer: String? = null,
    val nodePort: Int? = null,
    val authMethod: String = "key",
    val keyUuid: String? = null,
    val passwordSaveIntent: Boolean = false,
    val passwordSyncIntent: Boolean = false,
    val passwordSyncEffective: Boolean = false,
    /** New password typed in the form; empty means "leave stored value alone". */
    val newPassword: String = "",
    /** Explicit "清除已保存密码" action. */
    val clearStoredPassword: Boolean = false,
    val tmuxEnabled: Boolean = true,
    val tmuxSession: String = "starveil",
    val tmuxExclusive: Boolean = false,
    val osc52Intent: Boolean = false,
    val osc52Effective: Boolean = false,
    val fontSizeDp: Double? = null,
    val fontFamily: String? = null,
    val colorScheme: String? = null,
    val jumpHostUuid: String? = null,
)

data class SaveOutcome(
    val uuid: String,
    val versioned: Boolean,
    val secretChanged: Boolean,
)

data class GroupDeleteOutcome(val affectedHosts: Int)

data class KeyDeleteOutcome(val affectedHosts: Int)

data class HostDeleteOutcome(val tombstonedSnippets: Int, val deletedSessions: Int)

/**
 * Every write to the SSH database goes through here.
 *
 * Single-transaction cascade rules, per-version writes, the no-change rule,
 * and the lamport/pending/local_change_counter bookkeeping all live in this
 * one class so the UI cannot accidentally bypass them.
 */
class SshStore(
    private val db: SshDatabase,
    private val cipher: SecretCipher,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val fault: ((String) -> Unit)? = null,
    private val keyGenerator: () -> GeneratedEd25519Key = { Ed25519Keys.generate() },
) {
    private val hostDao = db.hostDao()
    private val groupDao = db.groupDao()
    private val keyDao = db.keyDao()
    private val knownHostDao = db.knownHostDao()
    private val snippetDao = db.snippetDao()
    private val sessionDao = db.sessionDao()
    private val tombstoneDao = db.tombstoneDao()
    private val deviceDao = db.deviceDao()
    private val stateDao = db.syncStateDao()

    fun observeHosts(): Flow<List<SshHostEntity>> = hostDao.observeAll()
    fun observeGroups(): Flow<List<SshGroupEntity>> = groupDao.observeAll()
    fun observeKeys(): Flow<List<SshKeyEntity>> = keyDao.observeAll()
    fun observeActiveSessionCount(): Flow<Int> = sessionDao.observeActiveCount()
    fun observeKnownHosts(address: String): Flow<List<SshKnownHostEntity>> =
        knownHostDao.observeByAddress(address)

    fun observeSyncState(): Flow<SshSyncStateEntity?> = stateDao.observe()

    suspend fun selfDevice(): SshDeviceEntity =
        deviceDao.getSelf() ?: error("ssh device seed missing")

    suspend fun host(uuid: String): SshHostEntity? = hostDao.getByUuid(uuid)

    suspend fun groups(): List<SshGroupEntity> = groupDao.getAll()

    suspend fun keys(): List<SshKeyEntity> = keyDao.getAll()

    suspend fun key(uuid: String): SshKeyEntity? = keyDao.getByUuid(uuid)

    suspend fun knownHosts(address: String): List<SshKnownHostEntity> =
        knownHostDao.getByAddress(address)

    suspend fun knownHostHistory(uuid: String): List<SshKnownHostHistoryEntity> =
        knownHostDao.getHistory(uuid)

    suspend fun hostSnippets(hostUuid: String): List<SshSnippetEntity> =
        snippetDao.getHostSnippets(hostUuid)

    suspend fun tombstones(): List<SshTombstoneEntity> = tombstoneDao.getAll()

    suspend fun decryptPassword(host: SshHostEntity): String? =
        host.passwordCiphertext?.let { String(cipher.unwrap(it), Charsets.UTF_8) }

    // ------------------------------------------------------------------ groups

    suspend fun createGroup(rawName: String): String = db.withTransaction {
        val name = validateGroupName(rawName, excludeUuid = null)
        val ctx = beginTxn()
        val now = ctx.now
        val base = SshGroupEntity(
            uuid = UUID.randomUUID().toString(),
            name = name,
            sortOrder = 0,
        )
        val hash = SshContentHash.group(base)
        val entity = base.copy(
            sync = SyncColumns(
                lamport = ctx.nextLamport(),
                deviceId = ctx.deviceId,
                parentHash = null,
                ancestorHashes = "[]",
                contentHash = hash,
                updatedAt = now,
            ),
        )
        groupDao.upsert(entity)
        ctx.recordChange()
        commitTxn(ctx)
        entity.uuid
    }

    suspend fun renameGroup(uuid: String, rawName: String): SaveOutcome = db.withTransaction {
        val existing = groupDao.getByUuid(uuid)
            ?: throw SshValidationException("group", "missing")
        val name = validateGroupName(rawName, excludeUuid = uuid)
        if (name == existing.name) return@withTransaction SaveOutcome(uuid, versioned = false, secretChanged = false)
        val ctx = beginTxn()
        val candidate = existing.copy(name = name)
        val hash = SshContentHash.group(candidate)
        if (hash == existing.sync.contentHash) {
            return@withTransaction SaveOutcome(uuid, versioned = false, secretChanged = false)
        }
        val updated = candidate.withVersion(ctx, existing.sync)
        groupDao.upsert(updated)
        ctx.recordChange()
        commitTxn(ctx)
        SaveOutcome(uuid, versioned = true, secretChanged = false)
    }

    /**
     * Delete group: every affected host gets its own new version (group_uuid =
     * null, everything else — including secret_rev and password intents —
     * unchanged), then the group tombstone, all in one transaction.
     */
    suspend fun deleteGroup(uuid: String): GroupDeleteOutcome = db.withTransaction {
        val group = groupDao.getByUuid(uuid)
            ?: throw SshValidationException("group", "missing")
        val hosts = hostDao.getByGroup(uuid).sortedBy { it.uuid }
        val ctx = beginTxn()
        for (host in hosts) {
            val candidate = host.copy(groupUuid = null)
            val updated = candidate.withVersion(ctx, host.sync)
            hostDao.upsert(updated)
            ctx.recordChange()
        }
        writeTombstone(ctx, SshEntityTypes.GROUP, group.uuid, group.sync)
        groupDao.deleteByUuid(uuid)
        fault?.invoke("deleteGroup:before-commit")
        commitTxn(ctx)
        GroupDeleteOutcome(hosts.size)
    }

    private suspend fun validateGroupName(raw: String, excludeUuid: String?): String {
        val name = raw.trim()
        if (name.isEmpty()) throw SshValidationException("group_name", "required")
        val clash = groupDao.getAll().any {
            it.uuid != excludeUuid && it.name.equals(name, ignoreCase = true)
        }
        if (clash) throw SshValidationException("group_name", "duplicate")
        return name
    }

    // ------------------------------------------------------------------- hosts

    suspend fun saveHost(req: HostSaveRequest): SaveOutcome = db.withTransaction {
        val name = req.name.trim()
        val address = req.address.trim()
        val username = req.username.trim()
        val session = req.tmuxSession.trim()
        if (name.isEmpty()) throw SshValidationException("name", "required")
        if (address.isEmpty()) throw SshValidationException("address", "required")
        if (req.port !in 1..65535) throw SshValidationException("port", "range")
        if (username.isEmpty()) throw SshValidationException("username", "required")
        if (!SESSION_REGEX.matches(session)) throw SshValidationException("tmux_session", "format")
        val route = req.route
        if (route !in setOf("direct", "split", "node")) {
            throw SshValidationException("route", "invalid")
        }
        val auth = req.authMethod
        if (auth !in setOf("key", "password", "password_2fa")) {
            throw SshValidationException("auth_method", "invalid")
        }
        val existing = req.uuid?.let { hostDao.getByUuid(it) }
        if (req.uuid != null && existing == null) throw SshValidationException("host", "missing")

        // (address, port, username) triple must be unique among local hosts.
        val clash = hostDao.getAll().any {
            it.uuid != req.uuid &&
                it.address.trim().lowercase(Locale.ROOT) == address.lowercase(Locale.ROOT) &&
                it.port == req.port &&
                it.username.trim() == username
        }
        if (clash) throw SshValidationException("address", "duplicate")

        if (req.groupUuid != null && req.groupUuid != existing?.groupUuid) {
            if (groupDao.getByUuid(req.groupUuid) == null) {
                throw SshValidationException("group", "missing")
            }
        }

        // Key auth requires a key that actually exists; deleting a key leaves
        // hosts with key_uuid = null and auth_method = key, which must block
        // saving until the user picks a key or another login method.
        val effectiveKeyUuid = if (auth == "key") req.keyUuid else null
        if (auth == "key") {
            if (effectiveKeyUuid == null || keyDao.getByUuid(effectiveKeyUuid) == null) {
                throw SshValidationException("key", "key_missing")
            }
        }

        // Password / intent resolution.
        var ciphertext = existing?.passwordCiphertext
        var secretRev = existing?.secretRev
        var secretRevLocal = existing?.secretRevLocal
        var secretChanged = false
        var saveIntent = req.passwordSaveIntent
        var syncIntent = req.passwordSyncIntent
        var syncEffective = req.passwordSyncEffective

        if (req.clearStoredPassword) {
            ciphertext = null
            secretRev = null
            secretRevLocal = null
            saveIntent = false
            syncIntent = false
            syncEffective = false
            secretChanged = existing?.passwordCiphertext != null
        } else {
            val typed = req.newPassword
            if (typed.isNotEmpty()) {
                val sameAsStored = existing?.passwordCiphertext?.let {
                    runCatching { String(cipher.unwrap(it), Charsets.UTF_8) == typed }.getOrDefault(false)
                } ?: false
                if (!sameAsStored) {
                    ciphertext = cipher.wrap(typed.toByteArray(Charsets.UTF_8))
                    val fresh = UUID.randomUUID().toString()
                    secretRev = fresh
                    secretRevLocal = fresh
                    secretChanged = true
                }
            }
            // Linkage: sync on implies save on; turning save off clears sync.
            if (syncIntent) saveIntent = true
            if (!saveIntent) syncIntent = false
            if (!saveIntent) syncEffective = false
            if (auth != "key" && saveIntent && ciphertext == null) {
                throw SshValidationException("password", "required")
            }
            if (auth != "key" && syncIntent && ciphertext == null) {
                throw SshValidationException("password", "required")
            }
            if (saveIntent && !syncIntent) syncEffective = false
        }

        val base = SshHostEntity(
            uuid = existing?.uuid ?: UUID.randomUUID().toString(),
            groupUuid = req.groupUuid,
            name = name,
            address = address,
            port = req.port,
            username = username,
            route = route,
            nodeName = req.nodeName,
            nodeServer = req.nodeServer,
            nodePort = req.nodePort,
            authMethod = auth,
            keyUuid = effectiveKeyUuid,
            passwordSaveIntent = if (saveIntent) 1 else 0,
            passwordCiphertext = ciphertext,
            secretRev = secretRev,
            secretRevLocal = secretRevLocal,
            passwordSync = if (syncIntent) 1 else 0,
            passwordSyncEffective = if (syncEffective) 1 else 0,
            tmuxEnabled = if (req.tmuxEnabled) 1 else 0,
            tmuxSession = session,
            tmuxExclusive = if (req.tmuxExclusive) 1 else 0,
            osc52Enabled = if (req.osc52Intent) 1 else 0,
            osc52Effective = if (req.osc52Effective) 1 else 0,
            fontSizeDp = req.fontSizeDp,
            fontFamily = req.fontFamily,
            colorScheme = req.colorScheme,
            jumpHostUuid = req.jumpHostUuid,
            lastConnectedAt = existing?.lastConnectedAt,
        )
        val hash = SshContentHash.host(base)

        if (existing != null) {
            val syncUnchanged = hash == existing.sync.contentHash && secretRev == existing.secretRev
            if (syncUnchanged) {
                // No-change rule: local-only columns may change, version fields
                // (lamport/chain/content_hash/updated_at/device_id) stay put and
                // no pending_upload / local_change_counter bump happens.
                val localOnly = base.copy(
                    passwordCiphertext = ciphertext ?: existing.passwordCiphertext,
                    secretRevLocal = secretRevLocal,
                    passwordSyncEffective = if (syncEffective) 1 else 0,
                    osc52Effective = if (req.osc52Effective) 1 else 0,
                    lastConnectedAt = existing.lastConnectedAt,
                    sync = existing.sync,
                )
                hostDao.upsert(localOnly)
                return@withTransaction SaveOutcome(existing.uuid, versioned = false, secretChanged = secretChanged)
            }
        }

        val ctx = beginTxn()
        val entity = if (existing == null) {
            base.copy(
                sync = SyncColumns(
                    lamport = ctx.nextLamport(),
                    deviceId = ctx.deviceId,
                    parentHash = null,
                    ancestorHashes = "[]",
                    contentHash = hash,
                    updatedAt = ctx.now,
                ),
            )
        } else {
            base.copy(
                lastConnectedAt = existing.lastConnectedAt,
                sync = SyncColumns(
                    lamport = ctx.nextLamport(),
                    deviceId = ctx.deviceId,
                    parentHash = existing.sync.contentHash,
                    ancestorHashes = AncestorChain.encode(
                        AncestorChain.newChain(
                            existing.sync.contentHash,
                            AncestorChain.decode(existing.sync.ancestorHashes),
                            hash,
                        ),
                    ),
                    contentHash = hash,
                    updatedAt = ctx.now,
                ),
            )
        }
        hostDao.upsert(entity)
        ctx.recordChange()
        commitTxn(ctx)
        SaveOutcome(entity.uuid, versioned = true, secretChanged = secretChanged)
    }

    suspend fun touchLastConnected(hostUuid: String, at: Long = clock()) {
        db.withTransaction {
            val host = hostDao.getByUuid(hostUuid) ?: return@withTransaction
            // Local-only column: no version, no pending, no counter bump.
            hostDao.upsert(host.copy(lastConnectedAt = at))
        }
    }

    /**
     * Delete host: scope=host snippets each get a tombstone, sessions are
     * deleted locally, trusted fingerprints are kept, host tombstone written —
     * one transaction.
     */
    suspend fun deleteHost(uuid: String): HostDeleteOutcome = db.withTransaction {
        val host = hostDao.getByUuid(uuid)
            ?: throw SshValidationException("host", "missing")
        val ctx = beginTxn()
        val snippets = snippetDao.getHostSnippets(uuid).sortedBy { it.uuid }
        for (s in snippets) {
            writeTombstone(ctx, SshEntityTypes.SNIPPET, s.uuid, s.sync)
            snippetDao.deleteByUuid(s.uuid)
        }
        val sessions = sessionDao.getByHost(uuid)
        sessionDao.deleteByHost(uuid)
        writeTombstone(ctx, SshEntityTypes.HOST, host.uuid, host.sync)
        hostDao.deleteByUuid(uuid)
        fault?.invoke("deleteHost:after-host-tombstone")
        commitTxn(ctx)
        HostDeleteOutcome(snippets.size, sessions.size)
    }

    // -------------------------------------------------------------------- keys

    suspend fun createEd25519Key(rawName: String): String = db.withTransaction {
        val name = rawName.trim()
        if (name.isEmpty()) throw SshValidationException("key_name", "required")
        val generated = keyGenerator()
        val wrapped = cipher.wrap(generated.privateKeyPkcs8)
        val secretRev = UUID.randomUUID().toString()
        val ctx = beginTxn()
        val now = ctx.now
        val base = SshKeyEntity(
            uuid = UUID.randomUUID().toString(),
            name = name,
            algorithm = "ed25519",
            publicKey = generated.publicKey,
            fingerprint = generated.fingerprint,
            privateCiphertext = wrapped,
            privateEncrypted = 0,
            source = "generated",
            syncOptIn = 0,
            syncOptInEffective = 0,
            secretRev = secretRev,
            secretRevLocal = secretRev,
            requireAuthEachConnect = 0,
            createdAt = now,
        )
        val hash = SshContentHash.key(base)
        val entity = base.copy(
            sync = SyncColumns(
                lamport = ctx.nextLamport(),
                deviceId = ctx.deviceId,
                parentHash = null,
                ancestorHashes = "[]",
                contentHash = hash,
                updatedAt = now,
            ),
        )
        keyDao.upsert(entity)
        ctx.recordChange()
        commitTxn(ctx)
        entity.uuid
    }

    suspend fun decryptPrivateKeyPem(key: SshKeyEntity): String? =
        key.privateCiphertext?.let { Ed25519Keys.privatePem(cipher.unwrap(it)) }

    /**
     * Delete key: referencing hosts each get a new version with key_uuid =
     * null (auth_method stays key — never silently changed to password), key
     * tombstone in the same transaction.
     */
    suspend fun deleteKey(uuid: String): KeyDeleteOutcome = db.withTransaction {
        val key = keyDao.getByUuid(uuid)
            ?: throw SshValidationException("key", "missing")
        val hosts = hostDao.getByKey(uuid).sortedBy { it.uuid }
        val ctx = beginTxn()
        for (host in hosts) {
            val candidate = host.copy(keyUuid = null)
            val updated = candidate.withVersion(ctx, host.sync)
            hostDao.upsert(updated)
            ctx.recordChange()
        }
        writeTombstone(ctx, SshEntityTypes.KEY, key.uuid, key.sync)
        keyDao.deleteByUuid(uuid)
        fault?.invoke("deleteKey:before-commit")
        commitTxn(ctx)
        KeyDeleteOutcome(hosts.size)
    }

    // ------------------------------------------------------------ trusted hosts

    suspend fun clearKnownHosts(address: String): Int = db.withTransaction {
        val rows = knownHostDao.getByAddress(address).sortedBy { it.uuid }
        if (rows.isEmpty()) return@withTransaction 0
        val ctx = beginTxn()
        for (row in rows) {
            writeTombstone(ctx, SshEntityTypes.KNOWN_HOST, row.uuid, row.sync)
            knownHostDao.deleteByUuid(row.uuid)
        }
        fault?.invoke("clearKnownHosts:before-commit")
        commitTxn(ctx)
        rows.size
    }

    // ---------------------------------------------------------------- internals

    private class TxnCtx(
        val db: SshDatabase,
        val deviceId: String,
        val now: Long,
        var counter: Long,
        var changes: Long,
    ) {
        fun nextLamport(): Long {
            counter += 1
            return counter
        }

        fun recordChange() {
            changes += 1
        }
    }

    private suspend fun beginTxn(): TxnCtx {
        val state = stateDao.get() ?: error("ssh sync state seed missing")
        val self = deviceDao.getSelf() ?: error("ssh self device seed missing")
        return TxnCtx(
            db = db,
            deviceId = self.deviceId,
            now = clock(),
            counter = state.lamportCounter,
            changes = 0,
        )
    }

    private suspend fun commitTxn(ctx: TxnCtx) {
        if (ctx.changes == 0L) return
        val state = stateDao.get() ?: error("ssh sync state seed missing")
        stateDao.upsert(
            state.copy(
                lamportCounter = ctx.counter,
                pendingUpload = 1,
                localChangeCounter = state.localChangeCounter + ctx.changes,
            ),
        )
    }

    private suspend fun SshHostEntity.withVersion(ctx: TxnCtx, old: SyncColumns): SshHostEntity {
        val hash = SshContentHash.host(this)
        return copy(
            sync = SyncColumns(
                lamport = ctx.nextLamport(),
                deviceId = ctx.deviceId,
                parentHash = old.contentHash,
                ancestorHashes = AncestorChain.encode(
                    AncestorChain.newChain(
                        old.contentHash,
                        AncestorChain.decode(old.ancestorHashes),
                        hash,
                    ),
                ),
                contentHash = hash,
                updatedAt = ctx.now,
            ),
        )
    }

    private suspend fun SshGroupEntity.withVersion(ctx: TxnCtx, old: SyncColumns): SshGroupEntity {
        val hash = SshContentHash.group(this)
        return copy(
            sync = SyncColumns(
                lamport = ctx.nextLamport(),
                deviceId = ctx.deviceId,
                parentHash = old.contentHash,
                ancestorHashes = AncestorChain.encode(
                    AncestorChain.newChain(
                        old.contentHash,
                        AncestorChain.decode(old.ancestorHashes),
                        hash,
                    ),
                ),
                contentHash = hash,
                updatedAt = ctx.now,
            ),
        )
    }

    private suspend fun writeTombstone(
        ctx: TxnCtx,
        entityType: String,
        uuid: String,
        old: SyncColumns,
    ) {
        val parent = old.contentHash
        val ancestors = AncestorChain.tombstoneChain(
            parent,
            AncestorChain.decode(old.ancestorHashes),
        )
        tombstoneDao.upsert(
            SshTombstoneEntity(
                entityType = entityType,
                uuid = uuid,
                lamport = ctx.nextLamport(),
                deviceId = ctx.deviceId,
                parentHash = parent,
                ancestorHashes = AncestorChain.encode(ancestors),
                deletedAt = ctx.now,
                rev = null,
            ),
        )
        ctx.recordChange()
    }

    companion object {
        val SESSION_REGEX = Regex("[A-Za-z0-9_-]{1,32}")
    }
}
