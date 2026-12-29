package com.justnpcx.starveil.feature.ssh.data

import androidx.room.withTransaction
import com.justnpcx.starveil.feature.ssh.crypto.Ed25519Keys
import com.justnpcx.starveil.feature.ssh.crypto.GeneratedEd25519Key
import com.justnpcx.starveil.feature.ssh.crypto.GeneratedSshKey
import com.justnpcx.starveil.feature.ssh.crypto.KeyAuthCipher
import com.justnpcx.starveil.feature.ssh.crypto.KeyAuthMode
import com.justnpcx.starveil.feature.ssh.crypto.KeyMaterialCipher
import com.justnpcx.starveil.feature.ssh.crypto.LegacyKeyMaterialCipher
import com.justnpcx.starveil.feature.ssh.crypto.SecretCipher
import com.justnpcx.starveil.feature.ssh.crypto.SshKeyAlgorithm
import com.justnpcx.starveil.feature.ssh.crypto.SshKeyImportError
import com.justnpcx.starveil.feature.ssh.crypto.SshKeyImportResult
import com.justnpcx.starveil.feature.ssh.crypto.SshKeyParseException
import com.justnpcx.starveil.feature.ssh.crypto.SshKeyParser
import java.util.Locale
import java.util.UUID
import javax.crypto.Cipher
import kotlinx.coroutines.flow.Flow

object SshEntityTypes {
    const val GROUP = "group"
    const val HOST = "host"
    const val KEY = "key"
    const val KNOWN_HOST = "known_host"
    const val SNIPPET = "snippet"
    const val FORWARD_RULE = "forward_rule"
    const val PREF = "pref"
    const val SUBSCRIPTION = "subscription"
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
    /** Remaining hops after jumpHostUuid (JSON string array) or null. */
    val jumpChainJson: String? = null,
)

data class SaveOutcome(
    val uuid: String,
    val versioned: Boolean,
    val secretChanged: Boolean,
)

data class GroupDeleteOutcome(val affectedHosts: Int)

data class KeyDeleteOutcome(val affectedHosts: Int)

/** Result of importing a private key into the vault (E segment P2 duplicate rule). */
sealed interface KeyImportOutcome {
    data class Created(val uuid: String) : KeyImportOutcome
    /** Same fingerprint already present locally: locate it, never insert a duplicate. */
    data class Duplicate(val existingUuid: String) : KeyImportOutcome
    data class Rejected(val error: SshKeyImportError) : KeyImportOutcome
}

data class ForwardRuleSaveRequest(
    val uuid: String? = null,
    val hostUuid: String,
    val type: String,
    val listenAddress: String = "127.0.0.1",
    val listenPort: Int,
    val targetAddress: String? = null,
    val targetPort: Int? = null,
    val enabled: Boolean = true,
    /** Synced intent: allow binding a non-loopback address. */
    val bindLanIntent: Boolean = false,
    /** Local confirmation; only effective when bindLanIntent is true. */
    val bindLanEffective: Boolean = false,
)

data class HostDeleteOutcome(
    val tombstonedSnippets: Int,
    val deletedSessions: Int,
    val tombstonedForwardRules: Int = 0,
)

data class SnippetSaveRequest(
    val uuid: String? = null,
    val name: String,
    val command: String,
    val scope: String = "global",
    val hostUuid: String? = null,
    /** null keeps the existing enabled flag (new snippets default to enabled). */
    val enabled: Boolean? = null,
)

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
    /**
     * Per-key DEK envelope cipher. Production DI injects
     * [com.justnpcx.starveil.feature.ssh.crypto.EnvelopeKeyMaterialCipher];
     * the legacy adapter keeps existing tests and pre-E blobs readable.
     */
    private val keyCipher: KeyMaterialCipher = LegacyKeyMaterialCipher(cipher),
) {
    private val hostDao = db.hostDao()
    private val groupDao = db.groupDao()
    private val keyDao = db.keyDao()
    private val knownHostDao = db.knownHostDao()
    private val snippetDao = db.snippetDao()
    private val forwardDao = db.forwardDao()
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

    fun observeSnippets(): Flow<List<SshSnippetEntity>> = snippetDao.observeAll()

    fun observeForwardRules(hostUuid: String): Flow<List<SshForwardRuleEntity>> =
        forwardDao.observeByHost(hostUuid)

    fun observeSyncState(): Flow<SshSyncStateEntity?> = stateDao.observe()

    fun observeDevices(): Flow<List<SshDeviceEntity>> = deviceDao.observeAll()

    fun observeWebdavConfig(): Flow<SshWebdavConfigEntity?> = db.webdavDao().observe()

    suspend fun selfDevice(): SshDeviceEntity =
        deviceDao.getSelf() ?: error("ssh device seed missing")

    suspend fun host(uuid: String): SshHostEntity? = hostDao.getByUuid(uuid)

    suspend fun hosts(): List<SshHostEntity> = hostDao.getAll()

    suspend fun groups(): List<SshGroupEntity> = groupDao.getAll()

    suspend fun keys(): List<SshKeyEntity> = keyDao.getAll()

    suspend fun key(uuid: String): SshKeyEntity? = keyDao.getByUuid(uuid)

    suspend fun keysByFingerprint(fingerprint: String): List<SshKeyEntity> =
        keyDao.getByFingerprint(fingerprint)

    suspend fun knownHosts(address: String): List<SshKnownHostEntity> =
        knownHostDao.getByAddress(address)

    suspend fun knownHostHistory(uuid: String): List<SshKnownHostHistoryEntity> =
        knownHostDao.getHistory(uuid)

    suspend fun hostSnippets(hostUuid: String): List<SshSnippetEntity> =
        snippetDao.getHostSnippets(hostUuid)

    suspend fun snippets(): List<SshSnippetEntity> = snippetDao.getAll()

    suspend fun forwardRules(hostUuid: String): List<SshForwardRuleEntity> =
        forwardDao.getByHost(hostUuid)

    suspend fun forwardRule(uuid: String): SshForwardRuleEntity? = forwardDao.getByUuid(uuid)

    suspend fun allForwardRules(): List<SshForwardRuleEntity> = forwardDao.getAll()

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

        // Jump chain validation (<=3 hops, no self/duplicate/cycle, all hops exist).
        val jumpChain = com.justnpcx.starveil.feature.ssh.connect.JumpChain.chainUuids(
            req.jumpHostUuid,
            req.jumpChainJson,
        )
        if (jumpChain.size > com.justnpcx.starveil.feature.ssh.connect.JumpChain.MAX_JUMPS) {
            throw SshValidationException("jump", "too_long")
        }
        if (req.jumpChainJson != null && !com.justnpcx.starveil.feature.ssh.connect.JumpChain.isValidExtraJson(req.jumpChainJson)) {
            throw SshValidationException("jump", "invalid")
        }
        if (jumpChain.isNotEmpty()) {
            val jumpErr = com.justnpcx.starveil.feature.ssh.connect.JumpChain.validateForSave(
                selfUuid = req.uuid,
                chain = jumpChain,
                allHosts = hostDao.getAll(),
            )
            if (jumpErr != null) throw SshValidationException("jump", jumpErr)
        }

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
            jumpHostUuid = jumpChain.firstOrNull(),
            jumpChainJson = com.justnpcx.starveil.feature.ssh.connect.JumpChain.encodeExtra(
                jumpChain.drop(1),
            ),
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

    /**
     * Per-host terminal display overrides (font size/family/color scheme).
     * These columns are part of the synced host record, so a real change goes
     * through the normal versioned write path; null means "follow global".
     */
    suspend fun updateHostDisplayPrefs(
        hostUuid: String,
        fontSizeDp: Double?,
        fontFamily: String?,
        colorScheme: String?,
    ) = db.withTransaction {
        val host = hostDao.getByUuid(hostUuid) ?: return@withTransaction
        if (host.fontSizeDp == fontSizeDp &&
            host.fontFamily == fontFamily &&
            host.colorScheme == colorScheme
        ) {
            return@withTransaction
        }
        val updated = host.copy(
            fontSizeDp = fontSizeDp,
            fontFamily = fontFamily,
            colorScheme = colorScheme,
        )
        val hash = SshContentHash.host(updated)
        if (hash == host.sync.contentHash) {
            hostDao.upsert(updated)
            return@withTransaction
        }
        val ctx = beginTxn()
        hostDao.upsert(updated.withVersion(ctx, host.sync))
        ctx.recordChange()
        commitTxn(ctx)
    }

    /**
     * OSC 52 per-host switch (intent + effective together, matching the host
     * edit page entry; F segment refines the effective-only open path).
     */
    suspend fun setHostOsc52(hostUuid: String, enabled: Boolean) = db.withTransaction {
        val host = hostDao.getByUuid(hostUuid) ?: return@withTransaction
        val intent = if (enabled) 1 else 0
        val effective = if (enabled) 1 else 0
        if (host.osc52Enabled == intent && host.osc52Effective == effective) {
            return@withTransaction
        }
        val updated = host.copy(
            osc52Enabled = intent,
            osc52Effective = effective,
        )
        val hash = SshContentHash.host(updated)
        if (hash == host.sync.contentHash) {
            // Only effective changed: local-only write, no version bump.
            hostDao.upsert(updated)
            return@withTransaction
        }
        val ctx = beginTxn()
        hostDao.upsert(updated.withVersion(ctx, host.sync))
        ctx.recordChange()
        commitTxn(ctx)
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
        val rules = forwardDao.getByHost(uuid).sortedBy { it.uuid }
        for (r in rules) {
            writeTombstone(ctx, SshEntityTypes.FORWARD_RULE, r.uuid, r.sync)
            forwardDao.deleteByUuid(r.uuid)
        }
        val sessions = sessionDao.getByHost(uuid)
        sessionDao.deleteByHost(uuid)
        writeTombstone(ctx, SshEntityTypes.HOST, host.uuid, host.sync)
        hostDao.deleteByUuid(uuid)
        fault?.invoke("deleteHost:after-host-tombstone")
        commitTxn(ctx)
        HostDeleteOutcome(snippets.size, sessions.size, rules.size)
    }

    // ---------------------------------------------------------- port forwards

    suspend fun saveForwardRule(req: ForwardRuleSaveRequest): SaveOutcome = db.withTransaction {
        val type = req.type
        if (type !in com.justnpcx.starveil.feature.ssh.forward.ForwardRules.TYPES) {
            throw SshValidationException("forward_type", "invalid")
        }
        if (req.listenPort !in 1..65535) throw SshValidationException("listen_port", "range")
        val existing = req.uuid?.let { forwardDao.getByUuid(it) }
        if (req.uuid != null && existing == null) throw SshValidationException("forward_rule", "missing")
        if (existing != null && existing.hostUuid != req.hostUuid) {
            throw SshValidationException("forward_rule", "host_mismatch")
        }
        if (existing == null && hostDao.getByUuid(req.hostUuid) == null) {
            throw SshValidationException("host", "missing")
        }
        val intent = req.bindLanIntent
        val listenAddress = if (!intent) {
            com.justnpcx.starveil.feature.ssh.forward.ForwardRules.LOOPBACK
        } else {
            val raw = req.listenAddress.trim().ifEmpty {
                com.justnpcx.starveil.feature.ssh.forward.ForwardRules.LAN_WILDCARD
            }
            if (!com.justnpcx.starveil.feature.ssh.forward.ForwardRules.isValidAddress(raw)) {
                throw SshValidationException("listen_address", "invalid")
            }
            raw
        }
        val targetAddress: String?
        val targetPort: Int?
        if (type == com.justnpcx.starveil.feature.ssh.forward.ForwardRules.DYNAMIC) {
            if (!req.targetAddress.isNullOrBlank() || req.targetPort != null) {
                throw SshValidationException("target", "not_allowed_for_dynamic")
            }
            targetAddress = null
            targetPort = null
        } else {
            val rawTarget = req.targetAddress?.trim().orEmpty()
            if (rawTarget.isEmpty() ||
                !com.justnpcx.starveil.feature.ssh.forward.ForwardRules.isValidAddress(rawTarget)
            ) {
                throw SshValidationException("target_address", "required")
            }
            val port = req.targetPort ?: throw SshValidationException("target_port", "required")
            if (port !in 1..65535) throw SshValidationException("target_port", "range")
            targetAddress = rawTarget
            targetPort = port
        }
        // Local confirmation: a degraded intent (intent on, effective off)
        // can be confirmed locally without producing a new version. A new
        // local rule defaults effective to the intent.
        val effective = if (!intent) {
            false
        } else if (existing == null) {
            req.bindLanEffective
        } else if (existing.bindLan == 1) {
            existing.bindLanEffective == 1 || req.bindLanEffective
        } else {
            req.bindLanEffective
        }
        val base = SshForwardRuleEntity(
            uuid = existing?.uuid ?: UUID.randomUUID().toString(),
            hostUuid = req.hostUuid,
            type = type,
            listenAddress = listenAddress,
            listenPort = req.listenPort,
            targetAddress = targetAddress,
            targetPort = targetPort,
            enabled = if (req.enabled) 1 else 0,
            bindLan = if (intent) 1 else 0,
            bindLanEffective = if (effective) 1 else 0,
        )
        val hash = SshContentHash.forwardRule(base)
        if (existing != null && hash == existing.sync.contentHash) {
            // No-change rule: effective is local-only; keep version fields.
            forwardDao.upsert(
                base.copy(bindLanEffective = if (effective) 1 else 0, sync = existing.sync),
            )
            return@withTransaction SaveOutcome(existing.uuid, versioned = false, secretChanged = false)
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
            base.withVersion(ctx, existing.sync)
        }
        forwardDao.upsert(entity)
        ctx.recordChange()
        commitTxn(ctx)
        SaveOutcome(entity.uuid, versioned = true, secretChanged = false)
    }

    suspend fun setForwardRuleEnabled(uuid: String, enabled: Boolean): SaveOutcome = db.withTransaction {
        val existing = forwardDao.getByUuid(uuid)
            ?: throw SshValidationException("forward_rule", "missing")
        val value = if (enabled) 1 else 0
        if (existing.enabled == value) return@withTransaction SaveOutcome(uuid, versioned = false, secretChanged = false)
        val ctx = beginTxn()
        val updated = existing.copy(enabled = value).withVersion(ctx, existing.sync)
        forwardDao.upsert(updated)
        ctx.recordChange()
        commitTxn(ctx)
        SaveOutcome(uuid, versioned = true, secretChanged = false)
    }

    /**
     * Bind-LAN safety switch (F-segment degradation law):
     * - turning off clears both intent and effective and forces loopback;
     * - turning on when intent is already 1 only confirms effective locally
     *   (no new version, nothing propagates);
     * - turning on from intent 0 sets both and produces a new version.
     */
    suspend fun setForwardRuleBindLan(uuid: String, enabled: Boolean): SaveOutcome = db.withTransaction {
        val existing = forwardDao.getByUuid(uuid)
            ?: throw SshValidationException("forward_rule", "missing")
        if (!enabled) {
            if (existing.bindLan == 0 && existing.bindLanEffective == 0) {
                return@withTransaction SaveOutcome(uuid, versioned = false, secretChanged = false)
            }
            val ctx = beginTxn()
            val base = existing.copy(
                bindLan = 0,
                bindLanEffective = 0,
                listenAddress = com.justnpcx.starveil.feature.ssh.forward.ForwardRules.LOOPBACK,
            )
            forwardDao.upsert(base.withVersion(ctx, existing.sync))
            ctx.recordChange()
            commitTxn(ctx)
            return@withTransaction SaveOutcome(uuid, versioned = true, secretChanged = false)
        }
        if (existing.bindLan == 1) {
            if (existing.bindLanEffective == 1) {
                return@withTransaction SaveOutcome(uuid, versioned = false, secretChanged = false)
            }
            // Intent already on from sync: local confirm only.
            forwardDao.upsert(existing.copy(bindLanEffective = 1))
            return@withTransaction SaveOutcome(uuid, versioned = false, secretChanged = false)
        }
        val ctx = beginTxn()
        val base = existing.copy(
            bindLan = 1,
            bindLanEffective = 1,
            listenAddress = if (com.justnpcx.starveil.feature.ssh.forward.ForwardRules.isLoopback(existing.listenAddress)) {
                com.justnpcx.starveil.feature.ssh.forward.ForwardRules.LAN_WILDCARD
            } else {
                existing.listenAddress
            },
        )
        forwardDao.upsert(base.withVersion(ctx, existing.sync))
        ctx.recordChange()
        commitTxn(ctx)
        SaveOutcome(uuid, versioned = true, secretChanged = false)
    }

    suspend fun deleteForwardRule(uuid: String) = db.withTransaction {
        val existing = forwardDao.getByUuid(uuid)
            ?: throw SshValidationException("forward_rule", "missing")
        val ctx = beginTxn()
        writeTombstone(ctx, SshEntityTypes.FORWARD_RULE, existing.uuid, existing.sync)
        forwardDao.deleteByUuid(uuid)
        commitTxn(ctx)
    }

    // -------------------------------------------------------------------- keys

    suspend fun createEd25519Key(rawName: String): String =
        createKey(rawName, SshKeyAlgorithm.ED25519)

    /**
     * Generate a new key pair in the vault. RSA generation is deliberately
     * not offered (import-only); the private half is wrapped in a per-key DEK
     * envelope before it touches the database.
     */
    suspend fun createKey(
        rawName: String,
        algorithm: SshKeyAlgorithm = SshKeyAlgorithm.ED25519,
    ): String = db.withTransaction {
        val name = rawName.trim()
        if (name.isEmpty()) throw SshValidationException("key_name", "required")
        if (algorithm == SshKeyAlgorithm.RSA) {
            throw SshValidationException("key_algorithm", "unsupported")
        }
        val uuid = UUID.randomUUID().toString()
        val generated: GeneratedSshKey = if (algorithm == SshKeyAlgorithm.ED25519) {
            val g = keyGenerator()
            GeneratedSshKey(
                algorithm = SshKeyAlgorithm.ED25519.id,
                publicKey = g.publicKey,
                fingerprint = g.fingerprint,
                privateKeyPkcs8 = g.privateKeyPkcs8,
            )
        } else {
            SshKeyParser.generate(algorithm)
        }
        val wrapped = keyCipher.wrap(uuid, generated.privateKeyPkcs8, KeyAuthMode.NONE)
        val secretRev = UUID.randomUUID().toString()
        val ctx = beginTxn()
        val now = ctx.now
        val base = SshKeyEntity(
            uuid = uuid,
            name = name,
            algorithm = generated.algorithm,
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

    /**
     * Import an OpenSSH/PEM private key. Encrypted imports keep the original
     * encrypted blob byte-for-byte (the passphrase only verified decryption
     * and is never stored); plain imports store `private_encrypted = 0`.
     * A local fingerprint match is reported instead of inserting a duplicate.
     */
    suspend fun importKey(
        rawName: String,
        input: ByteArray,
        passphrase: String? = null,
    ): KeyImportOutcome = db.withTransaction {
        val name = rawName.trim()
        if (name.isEmpty()) throw SshValidationException("key_name", "required")
        when (val parsed = SshKeyParser.parsePrivateKey(input, passphrase)) {
            is SshKeyImportResult.Failure -> KeyImportOutcome.Rejected(parsed.error)
            is SshKeyImportResult.Success -> {
                val existing = keyDao.getByFingerprint(parsed.fingerprint)
                if (existing.isNotEmpty()) {
                    return@withTransaction KeyImportOutcome.Duplicate(existing.first().uuid)
                }
                val uuid = UUID.randomUUID().toString()
                val wrapped = keyCipher.wrap(uuid, parsed.privateBlob, KeyAuthMode.NONE)
                val secretRev = UUID.randomUUID().toString()
                val ctx = beginTxn()
                val now = ctx.now
                val base = SshKeyEntity(
                    uuid = uuid,
                    name = name,
                    algorithm = parsed.algorithm,
                    publicKey = parsed.publicKey,
                    fingerprint = parsed.fingerprint,
                    privateCiphertext = wrapped,
                    privateEncrypted = if (parsed.privateEncrypted) 1 else 0,
                    source = "imported",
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
                KeyImportOutcome.Created(uuid)
            }
        }
    }

    suspend fun renameKey(uuid: String, rawName: String): SaveOutcome = db.withTransaction {
        val existing = keyDao.getByUuid(uuid)
            ?: throw SshValidationException("key", "missing")
        val name = rawName.trim()
        if (name.isEmpty()) throw SshValidationException("key_name", "required")
        if (name == existing.name) {
            return@withTransaction SaveOutcome(uuid, versioned = false, secretChanged = false)
        }
        val candidate = existing.copy(name = name)
        val hash = SshContentHash.key(candidate)
        if (hash == existing.sync.contentHash) {
            keyDao.upsert(candidate)
            return@withTransaction SaveOutcome(uuid, versioned = false, secretChanged = false)
        }
        val ctx = beginTxn()
        keyDao.upsert(candidate.withVersion(ctx, existing.sync))
        ctx.recordChange()
        commitTxn(ctx)
        SaveOutcome(uuid, versioned = true, secretChanged = false)
    }

    /**
     * Sync opt-in switch: tapping writes both intent and effective. An
     * effective-only change (e.g. intent already on from sync) is local-only.
     */
    suspend fun setSyncOptIn(uuid: String, enabled: Boolean): SaveOutcome =
        db.withTransaction {
            val existing = keyDao.getByUuid(uuid)
                ?: throw SshValidationException("key", "missing")
            val value = if (enabled) 1 else 0
            if (existing.syncOptIn == value && existing.syncOptInEffective == value) {
                return@withTransaction SaveOutcome(uuid, versioned = false, secretChanged = false)
            }
            val candidate = existing.copy(
                syncOptIn = value,
                syncOptInEffective = value,
            )
            val hash = SshContentHash.key(candidate)
            if (hash == existing.sync.contentHash) {
                keyDao.upsert(candidate)
                return@withTransaction SaveOutcome(uuid, versioned = false, secretChanged = false)
            }
            val ctx = beginTxn()
            keyDao.upsert(candidate.withVersion(ctx, existing.sync))
            ctx.recordChange()
            commitTxn(ctx)
            SaveOutcome(uuid, versioned = true, secretChanged = false)
        }

    /**
     * Toggle "verify every connection". Enabling rewraps the key's DEK under
     * the auth-required Keystore key; disabling unwraps it back to the normal
     * alias. The caller must supply a BiometricPrompt-authorized cipher
     * handle ([authCipher]) — encrypt mode when enabling, decrypt mode when
     * disabling. The encrypted payload bytes are never re-encrypted.
     */
    suspend fun setRequireAuthEachConnect(
        uuid: String,
        enabled: Boolean,
        authCipher: KeyAuthCipher? = null,
    ): SaveOutcome {
        if (!keyCipher.supportsEnvelope) {
            throw UnsupportedOperationException("key material envelope is not available")
        }
        val outcome: SaveOutcome = db.withTransaction {
            val existing = keyDao.getByUuid(uuid)
                ?: throw SshValidationException("key", "missing")
            val blob = existing.privateCiphertext
                ?: throw SshValidationException("key", "no_private_key")
            val target = if (enabled) 1 else 0
            val targetMode = if (enabled) KeyAuthMode.BIOMETRIC else KeyAuthMode.NONE
            val newBlob = if (keyCipher.isEnvelope(blob)) {
                keyCipher.rewrap(uuid, blob, targetMode, authCipher)
            } else {
                val plain = cipher.unwrap(blob)
                keyCipher.wrap(uuid, plain, targetMode, authCipher)
            }
            val candidate = existing.copy(
                privateCiphertext = newBlob,
                requireAuthEachConnect = target,
            )
            if (existing.requireAuthEachConnect == target &&
                existing.privateCiphertext.contentEquals(newBlob)
            ) {
                return@withTransaction SaveOutcome(uuid, versioned = false, secretChanged = false)
            }
            val hash = SshContentHash.key(candidate)
            if (hash == existing.sync.contentHash) {
                keyDao.upsert(candidate)
                return@withTransaction SaveOutcome(uuid, versioned = false, secretChanged = false)
            }
            val ctx = beginTxn()
            keyDao.upsert(candidate.withVersion(ctx, existing.sync))
            ctx.recordChange()
            commitTxn(ctx)
            SaveOutcome(uuid, versioned = true, secretChanged = false)
        }
        // Old wrapping alias is no longer referenced once the new blob is
        // committed; remove it after the transaction succeeds.
        if (enabled) {
            keyCipher.deleteAlias(uuid, KeyAuthMode.NONE)
        } else {
            keyCipher.deleteAlias(uuid, KeyAuthMode.BIOMETRIC)
        }
        return outcome
    }

    private suspend fun unwrapKeyMaterial(
        key: SshKeyEntity,
        authCipher: KeyAuthCipher?,
    ): ByteArray? {
        val blob = key.privateCiphertext ?: return null
        if (keyCipher.isEnvelope(blob)) {
            return keyCipher.unwrap(key.uuid, blob, authCipher)
        }
        val plain = cipher.unwrap(blob)
        if (keyCipher.supportsEnvelope) {
            migrateLegacyBlob(key.uuid, blob, plain)
        }
        return plain
    }

    /**
     * Pre-E keys were wrapped by the single legacy alias. Migrate them to the
     * per-key envelope on first read; ciphertext is not part of content_hash,
     * so the sync version and counters stay untouched.
     */
    private suspend fun migrateLegacyBlob(keyUuid: String, oldBlob: ByteArray, plain: ByteArray) {
        val migrated = keyCipher.wrap(keyUuid, plain, KeyAuthMode.NONE)
        db.withTransaction {
            val latest = keyDao.getByUuid(keyUuid) ?: return@withTransaction
            val current = latest.privateCiphertext ?: return@withTransaction
            if (current.contentEquals(oldBlob)) {
                keyDao.upsert(latest.copy(privateCiphertext = migrated))
            }
        }
    }

    /**
     * True when reading this key's private material requires a fresh
     * biometric/device-credential authorization (per-key switch or an
     * already auth-bound envelope).
     */
    fun keyMaterialRequiresAuth(key: SshKeyEntity): Boolean {
        if (key.requireAuthEachConnect != 0) return true
        val blob = key.privateCiphertext ?: return false
        return keyCipher.isEnvelope(blob) && keyCipher.isAuthBound(blob)
    }

    /**
     * Initialize a Cipher bound to the key's auth-required Keystore key for
     * BiometricPrompt.CryptoObject. Encrypt mode is used when enabling the
     * per-connection switch; decrypt mode when reading/rewrapping an
     * auth-bound envelope. Returns null for legacy/public-only keys.
     */
    fun newKeyAuthCipher(key: SshKeyEntity, encrypt: Boolean): Cipher? {
        val blob = key.privateCiphertext ?: return null
        if (!keyCipher.supportsEnvelope || !keyCipher.isEnvelope(blob)) return null
        return keyCipher.newAuthCipher(key.uuid, encrypt, if (encrypt) null else blob)
    }

    suspend fun decryptPrivateKeyPem(
        key: SshKeyEntity,
        authCipher: KeyAuthCipher? = null,
    ): String? = unwrapKeyMaterial(key, authCipher)?.let { plain ->
        val text = String(plain, Charsets.UTF_8)
        // Imported keys store the PEM/OpenSSH text verbatim (E segment);
        // generated keys store PKCS#8 DER and are wrapped into PEM here.
        if (text.contains("-----BEGIN ")) text else Ed25519Keys.privatePem(plain)
    }

    /** Decrypt the stored private key blob as bytes for passphrase pre-checks. */
    suspend fun decryptPrivateKeyBlob(
        key: SshKeyEntity,
        authCipher: KeyAuthCipher? = null,
    ): ByteArray? = unwrapKeyMaterial(key, authCipher)

    /**
     * Export a key as a passphrase-protected OpenSSH private key. The stored
     * blob is decrypted in memory only; encrypted imports require their
     * original passphrase and are always re-encrypted with [exportPassphrase].
     */
    suspend fun exportPrivateKeyOpenSsh(
        key: SshKeyEntity,
        originalPassphrase: String?,
        exportPassphrase: String,
        authCipher: KeyAuthCipher? = null,
    ): String {
        require(exportPassphrase.isNotEmpty()) { "export passphrase must not be empty" }
        val material = decryptPrivateKeyBlob(key, authCipher)
            ?: throw SshValidationException("key", "no_private_key")
        val text = String(material, Charsets.UTF_8)
        val input = if (text.contains("-----BEGIN ")) {
            material
        } else {
            Ed25519Keys.privatePem(material).toByteArray(Charsets.UTF_8)
        }
        val inputPassphrase = if (key.privateEncrypted != 0) {
            originalPassphrase?.takeIf { it.isNotEmpty() }
                ?: throw SshKeyParseException(SshKeyImportError.PassphraseRequired)
        } else {
            null
        }
        return SshKeyParser.reEncryptToOpenSsh(input, inputPassphrase, exportPassphrase)
    }

    /**
     * Delete key: referencing hosts each get a new version with key_uuid =
     * null (auth_method stays key — never silently changed to password), key
     * tombstone in the same transaction. Keystore aliases are removed only
     * after the transaction commits.
     */
    suspend fun deleteKey(uuid: String): KeyDeleteOutcome {
        val outcome: KeyDeleteOutcome = db.withTransaction {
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
        keyCipher.deleteKey(uuid)
        return outcome
    }

    // ------------------------------------------------------------ trusted hosts

    suspend fun knownHost(address: String, port: Int, algorithm: String): SshKnownHostEntity? =
        knownHostDao.getByKey(address, port, algorithm)

    /**
     * Insert or update a known-host pin keyed by the deterministic UUID of
     * (address, port, algorithm). A fingerprint change writes a history row
     * and a new sync version in the same transaction; trust-source-only
     * changes are local-only (trust_source never enters content_hash).
     */
    suspend fun upsertKnownHostPin(
        address: String,
        port: Int,
        algorithm: String,
        fingerprint: String,
        trustSource: String,
        trustedAt: Long,
        sourceDevice: String? = null,
        historyReason: String = "user_update",
    ): SshKnownHostEntity = db.withTransaction {
        val normalizedAddress = when (
            val res = com.justnpcx.starveil.feature.ssh.connect.HostAddressNormalizer.normalize(address)
        ) {
            is com.justnpcx.starveil.feature.ssh.connect.HostAddressNormalizer.Result.Ok -> res.normalized
            is com.justnpcx.starveil.feature.ssh.connect.HostAddressNormalizer.Result.Invalid ->
                throw SshValidationException("address", "invalid")
        }
        val normalizedAlgorithm = com.justnpcx.starveil.feature.ssh.connect.HostKeyTrust
            .normalizeAlgorithm(algorithm)
        val uuid = com.justnpcx.starveil.feature.ssh.connect.KnownHostId.uuidFor(
            normalizedAddress,
            port,
            normalizedAlgorithm,
        )
        val existing = knownHostDao.getByUuid(uuid)
            ?: knownHostDao.getByKey(normalizedAddress, port, normalizedAlgorithm)
        if (existing == null) {
            val ctx = beginTxn()
            val base = SshKnownHostEntity(
                uuid = uuid,
                address = normalizedAddress,
                port = port,
                algorithm = normalizedAlgorithm,
                fingerprint = fingerprint,
                trustSource = trustSource,
                trustedAt = trustedAt,
                sourceDevice = sourceDevice,
            )
            val hash = SshContentHash.knownHost(base)
            // Natural-key resurrection law: when this deterministic uuid has a
            // tombstone (cleared pin then re-TOFU), the new version carries the
            // tombstone's parent hash and chain so peers accept it via the
            // "incoming ancestor contains tombstone parent" branch, and the
            // tombstone is removed in the same transaction.
            val tomb = tombstoneDao.get(SshEntityTypes.KNOWN_HOST, uuid)
            val entity = if (tomb != null) {
                base.copy(
                    sync = SyncColumns(
                        lamport = ctx.nextLamport(),
                        deviceId = ctx.deviceId,
                        parentHash = tomb.parentHash,
                        ancestorHashes = AncestorChain.encode(
                            AncestorChain.newChain(
                                tomb.parentHash,
                                AncestorChain.decode(tomb.ancestorHashes),
                                hash,
                            ),
                        ),
                        contentHash = hash,
                        updatedAt = ctx.now,
                    ),
                )
            } else {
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
            }
            knownHostDao.upsert(entity)
            if (tomb != null) tombstoneDao.delete(SshEntityTypes.KNOWN_HOST, uuid)
            ctx.recordChange()
            commitTxn(ctx)
            return@withTransaction entity
        }
        if (existing.fingerprint == fingerprint) {
            val localOnly = existing.copy(
                trustSource = trustSource,
                trustedAt = trustedAt,
                sourceDevice = sourceDevice,
            )
            knownHostDao.upsert(localOnly)
            return@withTransaction localOnly
        }
        val ctx = beginTxn()
        knownHostDao.insertHistory(
            SshKnownHostHistoryEntity(
                knownHostUuid = existing.uuid,
                oldFingerprint = existing.fingerprint,
                replacedAt = ctx.now,
                reason = historyReason,
            ),
        )
        val candidate = existing.copy(
            address = normalizedAddress,
            port = port,
            algorithm = normalizedAlgorithm,
            fingerprint = fingerprint,
            trustSource = trustSource,
            trustedAt = trustedAt,
            sourceDevice = sourceDevice,
        )
        val hash = SshContentHash.knownHost(candidate)
        val updated = candidate.copy(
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
        knownHostDao.upsert(updated)
        ctx.recordChange()
        commitTxn(ctx)
        updated
    }

    /** Local confirmation of a synced fingerprint: local-only, no version bump. */
    suspend fun confirmKnownHostSync(uuid: String, at: Long = clock()): SshKnownHostEntity? =
        db.withTransaction {
            val existing = knownHostDao.getByUuid(uuid) ?: return@withTransaction null
            val updated = existing.copy(trustSource = "sync_confirmed", trustedAt = at)
            knownHostDao.upsert(updated)
            updated
        }

    // ---------------------------------------------------------------- sessions

    suspend fun sessions(): List<SshSessionEntity> = sessionDao.getAll()

    fun observeSessions(): Flow<List<SshSessionEntity>> = sessionDao.observeAll()

    suspend fun session(uuid: String): SshSessionEntity? = sessionDao.getByUuid(uuid)

    /**
     * Create the local-only session row BEFORE the first dial. Enforces the
     * caps (8 total, 4 per host), assigns the next ordinal and tmux name, and
     * makes this row the single current one in the same transaction.
     */
    suspend fun createSession(host: SshHostEntity, at: Long = clock()): SshSessionEntity =
        db.withTransaction {
            val all = sessionDao.getAll()
            if (all.size >= MAX_SESSIONS_TOTAL) {
                throw SshValidationException("session", "limit_total")
            }
            val hostRows = all.filter { it.hostUuid == host.uuid }
            if (hostRows.size >= MAX_SESSIONS_PER_HOST) {
                throw SshValidationException("session", "limit_host")
            }
            val ordinal = (hostRows.maxOfOrNull { it.ordinal } ?: -1) + 1
            val tmuxName = com.justnpcx.starveil.feature.ssh.connect.MultiplexerPolicy
                .sessionNameFor(host.tmuxSession, ordinal)
            sessionDao.clearCurrent()
            val entity = SshSessionEntity(
                uuid = UUID.randomUUID().toString(),
                hostUuid = host.uuid,
                tmuxName = tmuxName,
                ordinal = ordinal,
                state = "reconnecting",
                suspendReason = null,
                reconnectAttempt = 0,
                nextRetryAt = null,
                isCurrent = 1,
                hostNameSnapshot = host.name,
                hostAddressSnapshot = host.address,
                routeSnapshot = com.justnpcx.starveil.feature.ssh.connect.RouteSnapshot.of(host).canonicalJson(),
                createdAt = at,
                lastActiveAt = at,
            )
            sessionDao.upsert(entity)
            entity
        }

    suspend fun updateSessionState(
        uuid: String,
        state: String,
        suspendReason: String? = null,
        reconnectAttempt: Int = 0,
        nextRetryAt: Long? = null,
        lastActiveAt: Long? = null,
    ): SshSessionEntity? = db.withTransaction {
        require(state in SESSION_STATES) { "unknown session state: $state" }
        if (state == "suspended") require(suspendReason in SUSPEND_REASONS) { "bad suspend reason" }
        val existing = sessionDao.getByUuid(uuid) ?: return@withTransaction null
        val updated = existing.copy(
            state = state,
            suspendReason = if (state == "suspended") suspendReason else null,
            reconnectAttempt = reconnectAttempt,
            nextRetryAt = if (state == "reconnecting") nextRetryAt else null,
            lastActiveAt = lastActiveAt ?: existing.lastActiveAt,
        )
        sessionDao.upsert(updated)
        updated
    }

    suspend fun setCurrentSession(uuid: String) = db.withTransaction {
        sessionDao.clearCurrent()
        val existing = sessionDao.getByUuid(uuid) ?: return@withTransaction
        sessionDao.upsert(existing.copy(isCurrent = 1))
    }

    suspend fun updateSessionRouteSnapshot(
        uuid: String,
        snapshot: com.justnpcx.starveil.feature.ssh.connect.RouteSnapshot,
    ) = db.withTransaction {
        val existing = sessionDao.getByUuid(uuid) ?: return@withTransaction
        sessionDao.upsert(existing.copy(routeSnapshot = snapshot.canonicalJson()))
    }

    suspend fun updateSessionTmuxName(uuid: String, tmuxName: String) = db.withTransaction {
        val existing = sessionDao.getByUuid(uuid) ?: return@withTransaction
        sessionDao.upsert(existing.copy(tmuxName = tmuxName))
    }

    suspend fun touchSessionLastActive(uuid: String, at: Long = clock()) = db.withTransaction {
        val existing = sessionDao.getByUuid(uuid) ?: return@withTransaction
        sessionDao.upsert(existing.copy(lastActiveAt = at))
    }

    suspend fun deleteSession(uuid: String) = db.withTransaction {
        sessionDao.deleteByUuid(uuid)
    }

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

    // ---------------------------------------------------------------- snippets

    /**
     * Seed law: only builtin_key entries introduced after the stored watermark
     * are considered; a matching record or a tombstone (same deterministic
     * uuid) blocks seeding. Rows get lamport counter+1 with parent null and an
     * empty ancestor chain, but never set pending_upload or bump
     * local_change_counter (their content is deterministic and seeded by every
     * device). The batch and the watermark advance commit in one transaction.
     */
    suspend fun seedBuiltins() = db.withTransaction {
        val state = stateDao.get() ?: error("ssh sync state seed missing")
        if (state.builtinSeedVersion >= SshBuiltins.SEED_VERSION) return@withTransaction
        val self = deviceDao.getSelf() ?: error("ssh self device seed missing")
        var counter = state.lamportCounter
        val now = clock()
        for (builtin in SshBuiltins.BUILTINS) {
            if (builtin.seedVersion <= state.builtinSeedVersion) continue
            val uuid = SshBuiltins.uuidFor(builtin.key)
            val exists = snippetDao.getByUuid(uuid) != null ||
                snippetDao.getByBuiltinKey(builtin.key) != null
            val tomb = tombstoneDao.get(SshEntityTypes.SNIPPET, uuid) != null
            if (exists || tomb) continue
            counter += 1
            snippetDao.upsert(SshBuiltins.seedEntity(builtin, self.deviceId, counter, now))
        }
        fault?.invoke("seedBuiltins:before-commit")
        stateDao.upsert(
            state.copy(
                lamportCounter = counter,
                builtinSeedVersion = SshBuiltins.SEED_VERSION,
            ),
        )
    }

    suspend fun saveSnippet(req: SnippetSaveRequest): SaveOutcome = db.withTransaction {
        val name = req.name.trim()
        if (name.isEmpty()) throw SshValidationException("snippet_name", "required")
        if (req.command.trim().isEmpty()) {
            throw SshValidationException("snippet_command", "required")
        }
        if (SnippetRules.containsControlChars(req.command)) {
            throw SshValidationException("snippet_command", "control_chars")
        }
        if (req.command.toByteArray(Charsets.UTF_8).size > SnippetRules.MAX_BYTES) {
            throw SshValidationException("snippet_command", "too_long")
        }
        if (req.scope !in setOf("global", "host")) {
            throw SshValidationException("snippet_scope", "invalid")
        }
        val hostUuid = if (req.scope == "host") {
            val target = req.hostUuid?.takeIf { it.isNotBlank() }
                ?: throw SshValidationException("snippet_scope", "host_required")
            if (hostDao.getByUuid(target) == null) {
                throw SshValidationException("snippet_host", "missing")
            }
            target
        } else {
            null
        }
        val existing = req.uuid?.let { snippetDao.getByUuid(it) }
        if (req.uuid != null && existing == null) {
            throw SshValidationException("snippet", "missing")
        }
        // Editing a builtin turns it into a user snippet with the same uuid;
        // builtin_key stays so import validation can still derive its uuid.
        val origin = if (existing?.origin == "builtin") "user" else (existing?.origin ?: "user")
        val base = SshSnippetEntity(
            uuid = existing?.uuid ?: UUID.randomUUID().toString(),
            name = name,
            command = req.command,
            scope = req.scope,
            hostUuid = hostUuid,
            enabled = req.enabled?.let { if (it) 1 else 0 } ?: existing?.enabled ?: 1,
            origin = origin,
            builtinKey = existing?.builtinKey,
        )
        val hash = SshContentHash.snippet(base)
        if (existing != null && hash == existing.sync.contentHash) {
            return@withTransaction SaveOutcome(existing.uuid, versioned = false, secretChanged = false)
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
            base.withVersion(ctx, existing.sync)
        }
        snippetDao.upsert(entity)
        ctx.recordChange()
        commitTxn(ctx)
        SaveOutcome(entity.uuid, versioned = true, secretChanged = false)
    }

    suspend fun setSnippetEnabled(uuid: String, enabled: Boolean): SaveOutcome =
        db.withTransaction {
            val existing = snippetDao.getByUuid(uuid)
                ?: throw SshValidationException("snippet", "missing")
            val next = if (enabled) 1 else 0
            if (existing.enabled == next) {
                return@withTransaction SaveOutcome(uuid, versioned = false, secretChanged = false)
            }
            val candidate = existing.copy(enabled = next)
            val hash = SshContentHash.snippet(candidate)
            if (hash == existing.sync.contentHash) {
                snippetDao.upsert(candidate)
                return@withTransaction SaveOutcome(uuid, versioned = false, secretChanged = false)
            }
            val ctx = beginTxn()
            snippetDao.upsert(candidate.withVersion(ctx, existing.sync))
            ctx.recordChange()
            commitTxn(ctx)
            SaveOutcome(uuid, versioned = true, secretChanged = false)
        }

    suspend fun deleteSnippet(uuid: String) = db.withTransaction {
        val existing = snippetDao.getByUuid(uuid)
            ?: throw SshValidationException("snippet", "missing")
        val ctx = beginTxn()
        writeTombstone(ctx, SshEntityTypes.SNIPPET, existing.uuid, existing.sync)
        snippetDao.deleteByUuid(uuid)
        fault?.invoke("deleteSnippet:before-commit")
        commitTxn(ctx)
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

    private suspend fun SshSnippetEntity.withVersion(ctx: TxnCtx, old: SyncColumns): SshSnippetEntity {
        val hash = SshContentHash.snippet(this)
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

    private suspend fun SshForwardRuleEntity.withVersion(
        ctx: TxnCtx,
        old: SyncColumns,
    ): SshForwardRuleEntity {
        val hash = SshContentHash.forwardRule(this)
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

    private suspend fun SshKeyEntity.withVersion(ctx: TxnCtx, old: SyncColumns): SshKeyEntity {
        val hash = SshContentHash.key(this)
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
        const val MAX_SESSIONS_TOTAL = 8
        const val MAX_SESSIONS_PER_HOST = 4
        val SESSION_STATES = setOf(
            "connected",
            "reconnecting",
            "suspended",
            "retained_disconnected",
        )
        val SUSPEND_REASONS = setOf("auth", "hostkey", "route", "ks")
    }
}
