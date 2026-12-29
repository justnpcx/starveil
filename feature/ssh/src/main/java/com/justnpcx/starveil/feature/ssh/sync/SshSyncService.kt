package com.justnpcx.starveil.feature.ssh.sync

import androidx.room.withTransaction
import com.justnpcx.starveil.core.model.SubscriptionCredentialContract
import com.justnpcx.starveil.core.model.json.Json
import com.justnpcx.starveil.feature.ssh.crypto.KeyAuthMode
import com.justnpcx.starveil.feature.ssh.crypto.KeyMaterialCipher
import com.justnpcx.starveil.feature.ssh.crypto.SecretCipher
import com.justnpcx.starveil.feature.ssh.data.AncestorChain
import com.justnpcx.starveil.feature.ssh.data.SshContentHash
import com.justnpcx.starveil.feature.ssh.data.SshDatabase
import com.justnpcx.starveil.feature.ssh.data.SshDeviceEntity
import com.justnpcx.starveil.feature.ssh.data.SshEntityTypes
import com.justnpcx.starveil.feature.ssh.data.SshGroupEntity
import com.justnpcx.starveil.feature.ssh.data.SshHostEntity
import com.justnpcx.starveil.feature.ssh.data.SshKeyEntity
import com.justnpcx.starveil.feature.ssh.data.SshKnownHostEntity
import com.justnpcx.starveil.feature.ssh.data.SshForwardRuleEntity
import com.justnpcx.starveil.feature.ssh.data.SshSnippetEntity
import com.justnpcx.starveil.feature.ssh.data.SshStore
import com.justnpcx.starveil.feature.ssh.data.SshSyncBlobEntity
import com.justnpcx.starveil.feature.ssh.data.SshSyncStateEntity
import com.justnpcx.starveil.feature.ssh.data.SshTombstoneEntity
import com.justnpcx.starveil.feature.ssh.data.SyncColumns
import com.justnpcx.starveil.feature.ssh.prefs.TerminalPrefsStore
import java.security.SecureRandom
import java.util.Locale
import java.util.UUID
import javax.crypto.Cipher

/** Side effects on live SSH sessions after a sync merge commits. */
interface SshSyncSessionNotifier {
    suspend fun onHostsDeleted(hostUuids: Set<String>)
    suspend fun onHostsChanged(hostUuids: Set<String>, tmuxChanged: Set<String>)
    suspend fun onKeysDeleted(keyUuids: Set<String>)
    suspend fun onSecretsCleared(hostUuids: Set<String>)
    suspend fun onKnownHostsChanged(uuids: Set<String>)

    object Noop : SshSyncSessionNotifier {
        override suspend fun onHostsDeleted(hostUuids: Set<String>) = Unit
        override suspend fun onHostsChanged(hostUuids: Set<String>, tmuxChanged: Set<String>) = Unit
        override suspend fun onKeysDeleted(keyUuids: Set<String>) = Unit
        override suspend fun onSecretsCleared(hostUuids: Set<String>) = Unit
        override suspend fun onKnownHostsChanged(uuids: Set<String>) = Unit
    }
}

data class ConflictKey(val entityType: String, val uuid: String) {
    override fun toString(): String = "$entityType:$uuid"
}

enum class ConflictChoice {
    KEEP_LOCAL,
    USE_INCOMING,
    DELETE,
    KEEP,
    CANCEL_IMPORT,
}

enum class ConflictKind {
    RECORD_FORK,
    TOMBSTONE_VS_RECORD,
    RECORD_VS_TOMBSTONE,
    KNOWN_HOST_FINGERPRINT,
}

data class SyncConflict(
    val key: ConflictKey,
    val kind: ConflictKind,
    val localDeleted: Boolean,
    val incomingDeleted: Boolean,
    val localUpdatedAt: Long?,
    val incomingUpdatedAt: Long?,
    val localSummary: String,
    val incomingSummary: String,
    val redFrame: Boolean,
)

data class SecurityPending(
    val entityType: String,
    val uuid: String,
    val field: String,
)

data class SyncMergeReport(
    var added: Int = 0,
    var updated: Int = 0,
    var deleted: Int = 0,
    var skipped: Int = 0,
    var conflictsResolved: Int = 0,
    var conflictsPending: Int = 0,
    val rejectedRecords: MutableList<RejectedRecord> = mutableListOf(),
    val rejectedTombstones: MutableList<RejectedRecord> = mutableListOf(),
    var secretApplied: Int = 0,
    var secretFilled: Int = 0,
    var secretDiscarded: Int = 0,
    var secretRejectedNullRev: Int = 0,
    val securityPending: MutableList<SecurityPending> = mutableListOf(),
    var danglingSnippets: Int = 0,
    var danglingHostsGroup: Int = 0,
    var danglingHostsKey: Int = 0,
    val duplicateHostTripleGroups: MutableList<List<String>> = mutableListOf(),
    var directHostCount: Int = 0,
    var skippedSubscription: Boolean = false,
    var slotAdopted: Boolean = false,
    var oldPackageSlotsNotAdopted: Boolean = false,
    var recoveryKeyInvalidated: Boolean = false,
    var liveSessionsAffected: Int = 0,
    var retriedForLocalChange: Boolean = false,
    var secretSkippedEffectiveOff: Int = 0,
    var secretVersionMismatch: Int = 0,
    val messageCodes: MutableList<String> = mutableListOf(),
)

data class SyncExportReport(
    val newRev: Int,
    val recordCount: Int,
    val tombstoneCount: Int,
    val secretSkippedEffectiveOff: Int,
    val secretVersionMismatch: Int,
    val securityPending: List<SecurityPending>,
    val directHostCount: Int,
    val retriedForLocalChange: Boolean = false,
)

data class PreparedFileExport(
    val bytes: ByteArray,
    val rev: Int,
    val changeCounter: Long,
    val report: SyncExportReport,
)

enum class PassphraseReason {
    UNLOCK_REQUIRED,
    NEW_DEVICE,
    PASS_SLOT_CHANGED,
    VMK_CHANGED,
}

sealed interface SyncImportOutcome {
    data class Completed(val report: SyncMergeReport) : SyncImportOutcome
    data class NeedsPassphrase(val reason: PassphraseReason) : SyncImportOutcome
    data class NeedsDecision(
        val token: String,
        val conflicts: List<SyncConflict>,
        val report: SyncMergeReport,
    ) : SyncImportOutcome
    data class NeedsOldRevConfirm(val incomingRev: Int, val maxSeenRev: Int) : SyncImportOutcome
    data class Cancelled(val report: SyncMergeReport) : SyncImportOutcome
    data class Rejected(val code: String, val message: String = "") : SyncImportOutcome
}

data class RevokeOutcome(
    val rotated: Boolean,
    val newRecoveryKeyText: String?,
    val incompleteReason: String?,
    val revokedDeviceId: String,
)

/** A sealed WebDAV version object ready to be registered and uploaded. */
data class PreparedWebdavPublish(
    val bytes: ByteArray,
    val rev: Int,
    val objectHash: String,
    val parentHash: String?,
    val changeCounter: Long,
    val report: SyncExportReport,
)

/**
 * State changes committed in the same Room transaction as a WebDAV pull merge
 * (task book G segment). `advanceWebdavHeadRev` is true for a normal new-head
 * pull and false for a forced old-head pull (never moves backwards).
 */
data class WebdavImportCommit(
    val headHash: String,
    val headRev: Int,
    val advanceWebdavHeadRev: Boolean,
    val clearPaused: Boolean = true,
    val forcePendingUpload: Boolean = false,
    val clearInflight: Boolean = true,
)

private class RetryImportException : Exception()

/**
 * Encrypted backup package + record-level merge engine (task book F segment).
 *
 * All writes that participate in sync go through Room transactions; external
 * values (preferences / subscription contract) are applied before the single
 * Room commit and re-materialized idempotently if the process dies between.
 */
class SshSyncService(
    private val db: SshDatabase,
    private val store: SshStore,
    private val prefsStore: TerminalPrefsStore,
    private val subscriptionContract: SubscriptionCredentialContract,
    private val keyManager: SshSyncKeyManager,
    private val cipher: SecretCipher,
    private val keyCipher: KeyMaterialCipher,
    private val notifier: SshSyncSessionNotifier = SshSyncSessionNotifier.Noop,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val random: SecureRandom = SecureRandom(),
    private val fault: ((String) -> Unit)? = null,
    private val aead: SshEnvelope.AeadCipher = SshEnvelope.BcChaCha20Poly1305,
) {
    private val stateDao = db.syncStateDao()
    private val deviceDao = db.deviceDao()
    private val groupDao = db.groupDao()
    private val hostDao = db.hostDao()
    private val keyDao = db.keyDao()
    private val knownHostDao = db.knownHostDao()
    private val snippetDao = db.snippetDao()
    private val forwardDao = db.forwardDao()
    private val tombstoneDao = db.tombstoneDao()
    private val blobDao = db.syncBlobDao()
    private val sessionDao = db.sessionDao()

    private val stagedImports = HashMap<String, StagedImport>()

    // ---------------------------------------------------------- materialize

    /**
     * Materializes pref/subscription external values into version metadata in
     * a single Room transaction. Values are never versioned at change time;
     * this runs before every sync snapshot.
     */
    suspend fun materializeLocal(now: Long = clock()): Int {
        val state0 = stateDao.get() ?: error("ssh sync state seed missing")
        val explicitPrefs = prefsStore.explicitSnapshot()
        val prefValues = LinkedHashMap<String, String>()
        for ((key, value) in explicitPrefs) {
            prefValues[key] = SshSyncPayloadCodec.canonicalJson(value)
        }
        val subBlob = if (state0.subscriptionSyncEnabled == 1) subscriptionContract.read() else null
        val subBase64 = subBlob?.let { SshSyncPayloadCodec.canonicalBase64(it) }
        var changes = 0
        db.withTransaction {
            val state = stateDao.get() ?: error("ssh sync state seed missing")
            val self = deviceDao.getSelf() ?: error("ssh self device seed missing")
            var counter = state.lamportCounter
            var txnChanges = 0

            suspend fun materialize(
                entityType: String,
                uuid: String,
                kind: String,
                valueHash: String?,
            ) {
                val existing = blobDao.get(kind)
                if (valueHash != null) {
                    if (existing != null && existing.contentHash == valueHash) return
                    counter += 1
                    val parent = existing?.contentHash
                    val ancestors = if (existing != null) {
                        AncestorChain.newChain(
                            existing.contentHash,
                            AncestorChain.decode(existing.ancestorHashes),
                            valueHash,
                        )
                    } else {
                        emptyList()
                    }
                    blobDao.upsert(
                        SshSyncBlobEntity(
                            kind = kind,
                            lamport = counter,
                            deviceId = self.deviceId,
                            parentHash = parent,
                            ancestorHashes = AncestorChain.encode(ancestors),
                            contentHash = valueHash,
                            updatedAt = now,
                        ),
                    )
                    txnChanges += 1
                } else if (existing != null) {
                    counter += 1
                    val parent = existing.contentHash
                    val ancestors = AncestorChain.tombstoneChain(
                        parent,
                        AncestorChain.decode(existing.ancestorHashes),
                    )
                    tombstoneDao.upsert(
                        SshTombstoneEntity(
                            entityType = entityType,
                            uuid = uuid,
                            lamport = counter,
                            deviceId = self.deviceId,
                            parentHash = parent,
                            ancestorHashes = AncestorChain.encode(ancestors),
                            deletedAt = now,
                            rev = null,
                        ),
                    )
                    blobDao.delete(kind)
                    txnChanges += 1
                }
            }

            for (key in SshSyncPayloadCodec.PREF_TYPES.keys) {
                val valueJson = prefValues[key]
                val hash = valueJson?.let { SshContentHash.pref(key, it) }
                materialize(SshEntityTypes.PREF, key, "pref:$key", hash)
            }
            if (state.subscriptionSyncEnabled == 1) {
                val hash = subBase64?.let { SshContentHash.subscription(it) }
                materialize(SshEntityTypes.SUBSCRIPTION, "subscription", "subscription", hash)
            }
            if (txnChanges > 0) {
                stateDao.upsert(
                    state.copy(
                        lamportCounter = counter,
                        pendingUpload = 1,
                        localChangeCounter = state.localChangeCounter + txnChanges,
                    ),
                )
                changes = txnChanges
            }
        }
        return changes
    }

    // --------------------------------------------------------------- snapshot

    private data class LocalSnapshot(
        val groups: Map<String, SshGroupEntity>,
        val hosts: Map<String, SshHostEntity>,
        val keys: Map<String, SshKeyEntity>,
        val knownHosts: Map<String, SshKnownHostEntity>,
        val snippets: Map<String, SshSnippetEntity>,
        val forwardRules: Map<String, SshForwardRuleEntity>,
        val blobs: Map<String, SshSyncBlobEntity>,
        val prefValues: Map<String, String>,
        val subscriptionBase64: String?,
        val tombstones: Map<Pair<String, String>, SshTombstoneEntity>,
        val devices: List<SshDeviceEntity>,
        val self: SshDeviceEntity,
        val state: SshSyncStateEntity,
        val counter: Long,
        val externalHashes: Map<String, String>,
    )

    private suspend fun takeSnapshot(): LocalSnapshot {
        val explicitPrefs = prefsStore.explicitSnapshot()
        val prefValues = LinkedHashMap<String, String>()
        for ((key, value) in explicitPrefs) {
            prefValues[key] = SshSyncPayloadCodec.canonicalJson(value)
        }
        val state0 = stateDao.get() ?: error("ssh sync state seed missing")
        val subBlob = if (state0.subscriptionSyncEnabled == 1) subscriptionContract.read() else null
        val subBase64 = subBlob?.let { SshSyncPayloadCodec.canonicalBase64(it) }
        val dbPart = db.withTransaction {
            val state = stateDao.get() ?: error("ssh sync state seed missing")
            val self = deviceDao.getSelf() ?: error("ssh self device seed missing")
            SnapshotDb(
                groups = groupDao.getAll().associateBy { it.uuid },
                hosts = hostDao.getAll().associateBy { it.uuid },
                keys = keyDao.getAll().associateBy { it.uuid },
                knownHosts = knownHostDao.getAll().associateBy { it.uuid },
                snippets = snippetDao.getAll().associateBy { it.uuid },
                forwardRules = forwardDao.getAll().associateBy { it.uuid },
                blobs = blobDao.getAll().associateBy { it.kind },
                tombstones = tombstoneDao.getAll().associateBy { it.entityType to it.uuid },
                devices = deviceDao.getAll(),
                self = self,
                state = state,
            )
        }
        val externalHashes = LinkedHashMap<String, String>()
        for (key in SshSyncPayloadCodec.PREF_TYPES.keys) {
            val v = prefValues[key]
            externalHashes["pref:$key"] = if (v == null) "absent" else SshContentHash.pref(key, v)
        }
        externalHashes["subscription"] = when {
            dbPart.state.subscriptionSyncEnabled == 0 -> "off"
            subBase64 == null -> "absent"
            else -> SshContentHash.subscription(subBase64)
        }
        return LocalSnapshot(
            groups = dbPart.groups,
            hosts = dbPart.hosts,
            keys = dbPart.keys,
            knownHosts = dbPart.knownHosts,
            snippets = dbPart.snippets,
            forwardRules = dbPart.forwardRules,
            blobs = dbPart.blobs,
            prefValues = prefValues,
            subscriptionBase64 = subBase64,
            tombstones = dbPart.tombstones,
            devices = dbPart.devices,
            self = dbPart.self,
            state = dbPart.state,
            counter = dbPart.state.localChangeCounter,
            externalHashes = externalHashes,
        )
    }

    private data class SnapshotDb(
        val groups: Map<String, SshGroupEntity>,
        val hosts: Map<String, SshHostEntity>,
        val keys: Map<String, SshKeyEntity>,
        val knownHosts: Map<String, SshKnownHostEntity>,
        val snippets: Map<String, SshSnippetEntity>,
        val forwardRules: Map<String, SshForwardRuleEntity>,
        val blobs: Map<String, SshSyncBlobEntity>,
        val tombstones: Map<Pair<String, String>, SshTombstoneEntity>,
        val devices: List<SshDeviceEntity>,
        val self: SshDeviceEntity,
        val state: SshSyncStateEntity,
    )

    private suspend fun externalHashesMatch(snapshot: LocalSnapshot): Boolean {
        val explicitPrefs = prefsStore.explicitSnapshot()
        val prefValues = LinkedHashMap<String, String>()
        for ((key, value) in explicitPrefs) {
            prefValues[key] = SshSyncPayloadCodec.canonicalJson(value)
        }
        for (key in SshSyncPayloadCodec.PREF_TYPES.keys) {
            val v = prefValues[key]
            val h = if (v == null) "absent" else SshContentHash.pref(key, v)
            if (snapshot.externalHashes["pref:$key"] != h) return false
        }
        val state = stateDao.get() ?: return false
        if (state.subscriptionSyncEnabled != snapshot.state.subscriptionSyncEnabled) return false
        val subHash = if (state.subscriptionSyncEnabled == 0) {
            "off"
        } else {
            val blob = subscriptionContract.read()
            if (blob == null) "absent" else SshContentHash.subscription(
                SshSyncPayloadCodec.canonicalBase64(blob),
            )
        }
        return snapshot.externalHashes["subscription"] == subHash
    }

    // --------------------------------------------------------------- export

    /**
     * Allocates a rev, builds and seals a file export package. The rev is
     * persisted before bytes are returned (consumed even if the caller's file
     * write later fails); call [completeFileExport] after the write.
     */
    suspend fun prepareFileExport(now: Long = clock()): PreparedFileExport {
        val stateCheck = stateDao.get() ?: error("ssh sync state seed missing")
        if (stateCheck.wrappedVmkPassphrase == null) {
            throw SshSyncRejectedException(SyncRejectCode.NOT_CONFIGURED)
        }
        if (keyManager.currentVmk() == null) {
            throw SshSyncRejectedException(SyncRejectCode.LOCKED)
        }
        var retried = false
        repeat(8) {
            materializeLocal(now)
            val snapshot = takeSnapshot()
            fault?.invoke("export:after-snapshot")
            val vmk = keyManager.currentVmk() ?: throw SshSyncRejectedException(SyncRejectCode.LOCKED)
            try {
                // Snapshot isolation / export reconciliation: values must still
                // match the snapshot right before we allocate and seal.
                if (!externalHashesMatch(snapshot)) {
                    retried = true
                    return@repeat
                }
                val built = buildExportPayload(
                    snapshot = snapshot,
                    rev = 0,
                    now = now,
                )
                val exportState = built.payload
                val counters = built.counters
                // Allocate and persist rev before writing any bytes.
                val newRev = try {
                    db.withTransaction {
                        val state = stateDao.get() ?: error("ssh sync state seed missing")
                        if (state.localChangeCounter != snapshot.counter) throw RetryImportException()
                        val rev = maxOf(state.rev, state.maxSeenRev, state.webdavHeadRev) + 1
                        stateDao.upsert(state.copy(rev = rev))
                        rev
                    }
                } catch (e: RetryImportException) {
                    retried = true
                    return@repeat
                }
                val payload = exportState.copy(rev = newRev.toLong())
                val payloadBytes = SshSyncPayloadCodec.encode(payload)
                // Re-check the external values after allocation; if a local
                // edit slipped in, abandon this package (rev stays consumed)
                // and rebuild from a fresh snapshot.
                if (!externalHashesMatch(snapshot)) {
                    retried = true
                    return@repeat
                }
                val sealed = SshEnvelope.seal(
                    rev = newRev.toLong(),
                    deviceId = UUID.fromString(snapshot.self.deviceId),
                    createdAt = now,
                    payloadPlaintext = payloadBytes,
                    vmk = vmk,
                    passSlotBlob = snapshot.state.wrappedVmkPassphrase!!,
                    recoverySlotBlob = snapshot.state.wrappedVmkRecovery ?: ByteArray(SshEnvelope.SLOT_LEN),
                    kdfSalt = snapshot.state.kdfSalt!!,
                    recoverySalt = snapshot.state.recoverySalt ?: ByteArray(SshEnvelope.SALT_LEN),
                    kdfParams = SshEnvelope.KdfParams.parseJson(snapshot.state.kdfParams),
                    aead = aead,
                )
                keyManager.markSyncOperation()
                val finalReport = SyncExportReport(
                    newRev = newRev,
                    recordCount = payload.records.size,
                    tombstoneCount = payload.tombstones.size,
                    secretSkippedEffectiveOff = counters.skippedOff,
                    secretVersionMismatch = counters.mismatch,
                    securityPending = counters.securityPending,
                    directHostCount = counters.directCount,
                    retriedForLocalChange = retried,
                )
                return PreparedFileExport(
                    bytes = sealed,
                    rev = newRev,
                    changeCounter = snapshot.counter,
                    report = finalReport,
                )
            } finally {
                vmk.fill(0)
            }
        }
        throw SshSyncRejectedException(SyncRejectCode.IO_ERROR, "local_changed_during_export")
    }

    /** File export never clears pending_upload (that gate belongs to WebDAV). */
    suspend fun completeFileExport(prepared: PreparedFileExport, writeSucceeded: Boolean) {
        if (!writeSucceeded) return
        val now = clock()
        db.withTransaction {
            val state = stateDao.get() ?: error("ssh sync state seed missing")
            val self = deviceDao.getSelf()
            if (self != null) deviceDao.upsert(self.copy(lastSeenAt = maxOf(self.lastSeenAt, now)))
            stateDao.upsert(
                state.copy(maxSeenRev = maxOf(state.maxSeenRev, prepared.rev)),
            )
        }
        keyManager.markSyncOperation()
    }

    // ------------------------------------------------------ WebDAV publish

    /**
     * Allocates a WebDAV rev, seals the package and returns the immutable
     * object bytes. The rev lower bound includes the head rev read before this
     * upload; the rev is persisted before bytes are returned and unpublished
     * tombstones in the snapshot get this rev in the same transaction. The
     * caller registers inflight and writes object -> head, then calls
     * [completeWebdavPublish].
     */
    suspend fun prepareWebdavPublish(
        parentHash: String?,
        readHeadRev: Int,
        now: Long = clock(),
    ): PreparedWebdavPublish {
        val stateCheck = stateDao.get() ?: error("ssh sync state seed missing")
        if (stateCheck.wrappedVmkPassphrase == null) {
            throw SshSyncRejectedException(SyncRejectCode.NOT_CONFIGURED)
        }
        if (keyManager.currentVmk() == null) {
            throw SshSyncRejectedException(SyncRejectCode.LOCKED)
        }
        var retried = false
        repeat(8) {
            materializeLocal(now)
            val snapshot = takeSnapshot()
            fault?.invoke("export:after-snapshot")
            val vmk = keyManager.currentVmk() ?: throw SshSyncRejectedException(SyncRejectCode.LOCKED)
            try {
                if (!externalHashesMatch(snapshot)) {
                    retried = true
                    return@repeat
                }
                val built = buildExportPayload(
                    snapshot = snapshot,
                    rev = 0,
                    now = now,
                )
                val exportState = built.payload
                val counters = built.counters
                var restampedPreviousRev: Int? = null
                val newRev = try {
                    db.withTransaction {
                        val state = stateDao.get() ?: error("ssh sync state seed missing")
                        if (state.localChangeCounter != snapshot.counter) throw RetryImportException()
                        val previousAllocated = state.rev
                        val previousUnconfirmed = previousAllocated > state.webdavHeadRev
                        val rev = maxOf(
                            state.rev,
                            state.maxSeenRev,
                            state.webdavHeadRev,
                            readHeadRev,
                        ) + 1
                        // Tombstone rev is the first WebDAV head rev that carries
                        // the tombstone; only tombstones already in the snapshot
                        // are marked (task book §数据模型 / F-G rev law). If a
                        // previous allocation was never confirmed (e.g. head write
                        // failed), its tombstones follow the new allocation.
                        for (tomb in snapshot.tombstones.values) {
                            val unpublished = tomb.rev == null ||
                                (previousUnconfirmed && tomb.rev == previousAllocated)
                            if (unpublished) {
                                tombstoneDao.upsert(tomb.copy(rev = rev))
                            }
                        }
                        if (previousUnconfirmed) restampedPreviousRev = previousAllocated
                        stateDao.upsert(state.copy(rev = rev))
                        rev
                    }
                } catch (e: RetryImportException) {
                    retried = true
                    return@repeat
                }
                val restamped = restampedPreviousRev
                val payload = exportState.copy(
                    rev = newRev.toLong(),
                    devices = exportState.devices.map { device ->
                        if (device.deviceId == snapshot.self.deviceId) {
                            device.copy(ackRev = newRev)
                        } else {
                            device
                        }
                    },
                    tombstones = exportState.tombstones.map { tomb ->
                        val snapshotTomb = snapshot.tombstones[tomb.entityType to tomb.uuid]
                        val unpublished = snapshotTomb != null &&
                            (snapshotTomb.rev == null || (restamped != null && snapshotTomb.rev == restamped))
                        if (unpublished) {
                            tomb.copy(rev = newRev)
                        } else {
                            tomb
                        }
                    },
                )
                val payloadBytes = SshSyncPayloadCodec.encode(payload)
                if (!externalHashesMatch(snapshot)) {
                    retried = true
                    return@repeat
                }
                val sealed = SshEnvelope.seal(
                    rev = newRev.toLong(),
                    deviceId = UUID.fromString(snapshot.self.deviceId),
                    createdAt = now,
                    payloadPlaintext = payloadBytes,
                    vmk = vmk,
                    passSlotBlob = snapshot.state.wrappedVmkPassphrase!!,
                    recoverySlotBlob = snapshot.state.wrappedVmkRecovery ?: ByteArray(SshEnvelope.SLOT_LEN),
                    kdfSalt = snapshot.state.kdfSalt!!,
                    recoverySalt = snapshot.state.recoverySalt ?: ByteArray(SshEnvelope.SALT_LEN),
                    kdfParams = SshEnvelope.KdfParams.parseJson(snapshot.state.kdfParams),
                    aead = aead,
                )
                keyManager.markSyncOperation()
                val report = SyncExportReport(
                    newRev = newRev,
                    recordCount = payload.records.size,
                    tombstoneCount = payload.tombstones.size,
                    secretSkippedEffectiveOff = counters.skippedOff,
                    secretVersionMismatch = counters.mismatch,
                    securityPending = counters.securityPending,
                    directHostCount = counters.directCount,
                    retriedForLocalChange = retried,
                )
                return PreparedWebdavPublish(
                    bytes = sealed,
                    rev = newRev,
                    objectHash = webdavSha256Hex(sealed),
                    parentHash = parentHash,
                    changeCounter = snapshot.counter,
                    report = report,
                )
            } finally {
                vmk.fill(0)
            }
        }
        throw SshSyncRejectedException(SyncRejectCode.IO_ERROR, "local_changed_during_export")
    }

    /** Registers the in-flight publish before the object is written. */
    suspend fun registerInflight(prepared: PreparedWebdavPublish) {
        db.withTransaction {
            val state = stateDao.get() ?: error("ssh sync state seed missing")
            stateDao.upsert(
                state.copy(
                    inflightRev = prepared.rev,
                    inflightObjectHash = prepared.objectHash,
                    inflightParentHash = prepared.parentHash,
                    inflightChangeCounter = prepared.changeCounter,
                ),
            )
        }
    }

    /**
     * Confirms a successful head update: advances both watermarks, records
     * `last_head_hash`, clears paused and inflight in one transaction. Pending
     * is cleared only when the snapshot counter still equals the current
     * counter (local edits during upload stay pending).
     */
    suspend fun completeWebdavPublish(prepared: PreparedWebdavPublish, now: Long = clock()) {
        db.withTransaction {
            val state = stateDao.get() ?: error("ssh sync state seed missing")
            val newHeadRev = maxOf(state.webdavHeadRev, prepared.rev)
            val pending = if (state.localChangeCounter == prepared.changeCounter) 0 else 1
            stateDao.upsert(
                state.copy(
                    maxSeenRev = maxOf(state.maxSeenRev, prepared.rev),
                    webdavHeadRev = newHeadRev,
                    lastHeadHash = prepared.objectHash,
                    pendingUpload = pending,
                    pausedHeadRev = null,
                    pausedHeadHash = null,
                    pausedReason = null,
                    inflightRev = null,
                    inflightObjectHash = null,
                    inflightParentHash = null,
                    inflightChangeCounter = null,
                ),
            )
            val self = deviceDao.getSelf()
            if (self != null) {
                deviceDao.upsert(
                    self.copy(
                        lastSeenAt = maxOf(self.lastSeenAt, now),
                        ackRev = newHeadRev,
                    ),
                )
            }
        }
        keyManager.markSyncOperation()
    }

    /**
     * Reconcile path: the server head already equals the inflight object hash,
     * so the publish succeeded even though the local confirmation was lost.
     * Confirms without re-uploading or self-merging.
     */
    suspend fun confirmInflightPublish(now: Long = clock()): Boolean {
        var confirmed = false
        db.withTransaction {
            val state = stateDao.get() ?: error("ssh sync state seed missing")
            val rev = state.inflightRev ?: return@withTransaction
            val hash = state.inflightObjectHash ?: return@withTransaction
            val counter = state.inflightChangeCounter
            val newHeadRev = maxOf(state.webdavHeadRev, rev)
            val pending = if (counter != null && state.localChangeCounter == counter) 0 else 1
            stateDao.upsert(
                state.copy(
                    maxSeenRev = maxOf(state.maxSeenRev, rev),
                    webdavHeadRev = newHeadRev,
                    lastHeadHash = hash,
                    pendingUpload = pending,
                    pausedHeadRev = null,
                    pausedHeadHash = null,
                    pausedReason = null,
                    inflightRev = null,
                    inflightObjectHash = null,
                    inflightParentHash = null,
                    inflightChangeCounter = null,
                ),
            )
            val self = deviceDao.getSelf()
            if (self != null) {
                deviceDao.upsert(
                    self.copy(
                        lastSeenAt = maxOf(self.lastSeenAt, now),
                        ackRev = newHeadRev,
                    ),
                )
            }
            confirmed = true
        }
        if (confirmed) keyManager.markSyncOperation()
        return confirmed
    }

    /** Explicit publish failure: rev stays consumed, inflight is cleared. */
    suspend fun clearInflight() {
        db.withTransaction {
            val state = stateDao.get() ?: error("ssh sync state seed missing")
            if (state.inflightRev == null && state.inflightObjectHash == null &&
                state.inflightParentHash == null && state.inflightChangeCounter == null
            ) {
                return@withTransaction
            }
            stateDao.upsert(
                state.copy(
                    inflightRev = null,
                    inflightObjectHash = null,
                    inflightParentHash = null,
                    inflightChangeCounter = null,
                ),
            )
        }
    }

    suspend fun markPaused(headRev: Int, headHash: String, reason: String) {
        db.withTransaction {
            val state = stateDao.get() ?: error("ssh sync state seed missing")
            stateDao.upsert(
                state.copy(
                    pausedHeadRev = headRev,
                    pausedHeadHash = headHash,
                    pausedReason = reason,
                ),
            )
        }
    }

    suspend fun clearPaused() {
        db.withTransaction {
            val state = stateDao.get() ?: error("ssh sync state seed missing")
            if (state.pausedHeadRev == null && state.pausedHeadHash == null && state.pausedReason == null) {
                return@withTransaction
            }
            stateDao.upsert(
                state.copy(
                    pausedHeadRev = null,
                    pausedHeadHash = null,
                    pausedReason = null,
                ),
            )
        }
    }

    private data class ExportBuilt(
        val payload: WirePayload,
        val counters: ExportCounters,
    )

    private suspend fun buildExportPayload(
        snapshot: LocalSnapshot,
        rev: Int,
        now: Long,
    ): ExportBuilt {
        val records = ArrayList<WireRecord>()
        val tombstones = ArrayList<WireTombstone>()
        val securityPending = ArrayList<SecurityPending>()
        var skippedOff = 0
        var mismatch = 0

        for (group in snapshot.groups.values.sortedBy { it.uuid }) {
            records += SshSyncPayloadCodec.groupWire(group)
        }
        for (host in snapshot.hosts.values.sortedBy { it.uuid }) {
            var password: String? = null
            if (host.passwordSync == 1) {
                if (host.passwordSyncEffective != 1) {
                    skippedOff++
                } else if (host.passwordCiphertext == null ||
                    host.secretRev == null ||
                    host.secretRevLocal != host.secretRev
                ) {
                    mismatch++
                } else {
                    try {
                        password = String(cipher.unwrap(host.passwordCiphertext), Charsets.UTF_8)
                    } catch (e: Exception) {
                        mismatch++
                    }
                }
            }
            if (host.passwordSync == 1 && host.passwordSyncEffective == 0) {
                securityPending += SecurityPending(SshEntityTypes.HOST, host.uuid, "password_sync")
            }
            if (host.osc52Enabled == 1 && host.osc52Effective == 0) {
                securityPending += SecurityPending(SshEntityTypes.HOST, host.uuid, "osc52_enabled")
            }
            records += SshSyncPayloadCodec.hostWire(host, password)
        }
        for (key in snapshot.keys.values.sortedBy { it.uuid }) {
            var privateKey: String? = null
            if (key.syncOptIn == 1) {
                if (key.syncOptInEffective != 1) {
                    skippedOff++
                } else if (key.source != "imported" ||
                    key.privateCiphertext == null ||
                    key.secretRev == null ||
                    key.secretRevLocal != key.secretRev
                ) {
                    mismatch++
                } else {
                    try {
                        val material = store.decryptPrivateKeyBlob(key)
                        if (material == null) {
                            mismatch++
                        } else if (key.privateEncrypted == 1) {
                            privateKey = SshSyncPayloadCodec.canonicalBase64(material)
                        } else {
                            val text = String(material, Charsets.UTF_8)
                            privateKey = if (text.contains("-----BEGIN ")) {
                                text
                            } else {
                                SshSyncPayloadCodec.canonicalBase64(material)
                            }
                        }
                    } catch (e: Exception) {
                        mismatch++
                    }
                }
            }
            if (key.syncOptIn == 1 && key.syncOptInEffective == 0) {
                securityPending += SecurityPending(SshEntityTypes.KEY, key.uuid, "sync_opt_in")
            }
            records += SshSyncPayloadCodec.keyWire(key, privateKey)
        }
        for (known in snapshot.knownHosts.values.sortedBy { it.uuid }) {
            records += SshSyncPayloadCodec.knownHostWire(known)
        }
        for (snippet in snapshot.snippets.values.sortedBy { it.uuid }) {
            records += SshSyncPayloadCodec.snippetWire(snippet)
        }
        for (rule in snapshot.forwardRules.values.sortedBy { it.uuid }) {
            if (rule.bindLan == 1 && rule.bindLanEffective == 0) {
                securityPending += SecurityPending(
                    SshEntityTypes.FORWARD_RULE,
                    rule.uuid,
                    "bind_lan",
                )
            }
            records += SshSyncPayloadCodec.forwardRuleWire(rule)
        }
        for (key in SshSyncPayloadCodec.PREF_TYPES.keys) {
            val blob = snapshot.blobs["pref:$key"] ?: continue
            val valueJson = snapshot.prefValues[key] ?: continue
            records += SshSyncPayloadCodec.prefWire(key, valueJson, blob.toSync())
        }
        val subEnabled = snapshot.state.subscriptionSyncEnabled == 1
        if (subEnabled) {
            val subBlob = snapshot.subscriptionBase64
            val meta = snapshot.blobs["subscription"]
            if (subBlob != null && meta != null) {
                records += SshSyncPayloadCodec.subscriptionWire(subBlob, meta.toSync())
            }
        }
        for (tomb in snapshot.tombstones.values.sortedWith(compareBy({ it.entityType }, { it.uuid }))) {
            if (tomb.entityType == SshEntityTypes.SUBSCRIPTION && !subEnabled) continue
            tombstones += SshSyncPayloadCodec.tombstoneWire(tomb)
        }
        val devices = snapshot.devices.map { d ->
            if (d.deviceId == snapshot.self.deviceId) {
                d.copy(ackRev = snapshot.state.webdavHeadRev)
            } else {
                d
            }
        }.let { list ->
            if (list.none { it.deviceId == snapshot.self.deviceId }) {
                list + snapshot.self.copy(ackRev = snapshot.state.webdavHeadRev)
            } else {
                list
            }
        }
        val directCount = snapshot.hosts.values.count { it.route == "direct" }
        return ExportBuilt(
            payload = WirePayload(
                rev = rev.toLong(),
                deviceId = snapshot.self.deviceId,
                deviceName = snapshot.self.name,
                records = records,
                tombstones = tombstones,
                devices = devices.map { SshSyncPayloadCodec.deviceWire(it) },
            ),
            counters = ExportCounters(skippedOff, mismatch, securityPending.toList(), directCount),
        )
    }

    private data class ExportCounters(
        val skippedOff: Int,
        val mismatch: Int,
        val securityPending: List<SecurityPending>,
        val directCount: Int,
    )

    private fun SshSyncBlobEntity.toSync(): SyncColumns = SyncColumns(
        lamport = lamport,
        deviceId = deviceId,
        parentHash = parentHash,
        ancestorHashes = ancestorHashes,
        contentHash = contentHash,
        updatedAt = updatedAt,
    )

    // --------------------------------------------------------------- import

    private data class StagedImport(
        val token: String,
        val header: SshEnvelope.Header,
        val payload: WirePayload,
        val validRecords: List<WireRecord>,
        val validTombstones: List<WireTombstone>,
        val rejectedRecords: MutableList<RejectedRecord>,
        val rejectedTombstones: MutableList<RejectedRecord>,
        val newVmk: ByteArray?,
        val adoptSlots: Boolean,
        val oldPackage: Boolean,
        val vmkChanged: Boolean,
        val webdavCommit: WebdavImportCommit? = null,
    )

    suspend fun importPackage(
        bytes: ByteArray,
        passphrase: String? = null,
        newPassphrase: String? = null,
        forceOldRev: Boolean = false,
        decisions: Map<ConflictKey, ConflictChoice> = emptyMap(),
        biometricCipher: Cipher? = null,
        now: Long = clock(),
        webdavCommit: WebdavImportCommit? = null,
        noSlotAdoption: Boolean = false,
        skipOldRevConfirm: Boolean = false,
    ): SyncImportOutcome {
        val parsed = try {
            SshEnvelope.parse(bytes)
        } catch (e: SshEnvelope.SshEnvelopeException) {
            return SyncImportOutcome.Rejected(
                when (e.error) {
                    SshEnvelope.EnvelopeError.UPGRADE_REQUIRED -> SyncRejectCode.UPGRADE_REQUIRED.wire
                    SshEnvelope.EnvelopeError.BAD_PARAMS,
                    SshEnvelope.EnvelopeError.INVALID_FORMAT,
                    SshEnvelope.EnvelopeError.LENGTH_MISMATCH,
                    -> SyncRejectCode.INVALID_FORMAT.wire
                    else -> SyncRejectCode.PACKAGE_TAMPERED.wire
                },
                e.error.wire,
            )
        }
        val header = parsed.header
        if (header.rev > Int.MAX_VALUE) {
            return SyncImportOutcome.Rejected(SyncRejectCode.INVALID_FORMAT.wire, "rev_out_of_range")
        }
        val state0 = stateDao.get() ?: error("ssh sync state seed missing")
        val oldRev = header.rev < state0.maxSeenRev.toLong()
        if (oldRev && !forceOldRev && !skipOldRevConfirm) {
            return SyncImportOutcome.NeedsOldRevConfirm(header.rev.toInt(), state0.maxSeenRev)
        }
        val hasLocalSlot = state0.wrappedVmkPassphrase != null
        val oldPackage = hasLocalSlot && (oldRev || noSlotAdoption)

        var plain: ByteArray? = null
        var newVmk: ByteArray? = null
        var adoptSlots = false
        var vmkChanged = false
        var localVmkForDecrypt: ByteArray? = null

        if (!hasLocalSlot) {
            if (passphrase.isNullOrEmpty()) {
                return SyncImportOutcome.NeedsPassphrase(PassphraseReason.NEW_DEVICE)
            }
            val opened = openPassSlot(parsed.header, passphrase)
                ?: return SyncImportOutcome.Rejected(SyncRejectCode.WRONG_PASSPHRASE.wire)
            val decrypted = try {
                SshEnvelope.openPayload(parsed, opened, aead)
            } catch (e: SshEnvelope.SshEnvelopeException) {
                opened.fill(0)
                return SyncImportOutcome.Rejected(SyncRejectCode.PACKAGE_TAMPERED.wire)
            }
            plain = decrypted
            newVmk = opened
            adoptSlots = true
            vmkChanged = true
        } else {
            val localVmkBefore = keyManager.currentVmk()
            val localUnlockedBefore = localVmkBefore != null
            var localVmk = localVmkBefore
            var unlockedByPassphrase = false
            if (localVmk == null && !passphrase.isNullOrEmpty()) {
                if (keyManager.unlockWithPassphrase(passphrase, now)) {
                    localVmk = keyManager.currentVmk()
                    unlockedByPassphrase = true
                }
            }
            if (localVmk != null) {
                plain = try {
                    SshEnvelope.openPayload(parsed, localVmk, aead)
                } catch (e: SshEnvelope.SshEnvelopeException) {
                    null
                }
            }
            if (plain != null) {
                val passSlotSame = passSlotSame(state0, header)
                if (passSlotSame || oldPackage) {
                    // Same VMK; adopt recovery slot/params if changed and this
                    // is not an old package.
                    adoptSlots = !oldPackage && (recoverySlotDiffers(state0, header) || kdfParamsDiffer(state0, header))
                    vmkChanged = false
                    newVmk = localVmk
                } else {
                    // Pass slot changed by another device while VMK is the
                    // same: re-entry with the new passphrase is required
                    // before updating the local pass slot.
                    val candidate = if (localUnlockedBefore) {
                        newPassphrase ?: passphrase
                    } else {
                        newPassphrase
                    }
                    if (candidate.isNullOrEmpty()) {
                        return SyncImportOutcome.NeedsPassphrase(PassphraseReason.PASS_SLOT_CHANGED)
                    }
                    val opened = openPassSlot(header, candidate)
                        ?: return SyncImportOutcome.Rejected(SyncRejectCode.WRONG_PASSPHRASE.wire)
                    if (!opened.contentEquals(localVmk)) {
                        opened.fill(0)
                        return SyncImportOutcome.Rejected(SyncRejectCode.WRONG_PASSPHRASE.wire)
                    }
                    val verify = try {
                        SshEnvelope.openPayload(parsed, opened, aead)
                    } catch (e: SshEnvelope.SshEnvelopeException) {
                        null
                    }
                    opened.fill(0)
                    if (verify == null) {
                        return SyncImportOutcome.Rejected(SyncRejectCode.PACKAGE_TAMPERED.wire)
                    }
                    adoptSlots = true
                    vmkChanged = false
                    newVmk = localVmk
                }
            } else {
                // Local VMK cannot decrypt the payload: VMK changed (revocation)
                // or this is a forced old package from before a rotation.
                val candidate = newPassphrase ?: passphrase
                if (candidate.isNullOrEmpty()) {
                    return SyncImportOutcome.NeedsPassphrase(
                        if (oldPackage) PassphraseReason.UNLOCK_REQUIRED else PassphraseReason.VMK_CHANGED,
                    )
                }
                val opened = openPassSlot(header, candidate)
                    ?: return SyncImportOutcome.Rejected(SyncRejectCode.WRONG_PASSPHRASE.wire)
                val decrypted = try {
                    SshEnvelope.openPayload(parsed, opened, aead)
                } catch (e: SshEnvelope.SshEnvelopeException) {
                    opened.fill(0)
                    return SyncImportOutcome.Rejected(SyncRejectCode.PACKAGE_TAMPERED.wire)
                }
                plain = decrypted
                if (oldPackage) {
                    // Forced old package: records only, never adopt its slots.
                    opened.fill(0)
                    adoptSlots = false
                    vmkChanged = false
                    newVmk = null
                } else {
                    adoptSlots = true
                    vmkChanged = localVmk == null || !opened.contentEquals(localVmk)
                    newVmk = opened
                }
            }
            if (!unlockedByPassphrase) {
                // nothing
            }
        }

        val payloadBytes = plain ?: return SyncImportOutcome.Rejected(SyncRejectCode.PACKAGE_TAMPERED.wire)
        val payload = try {
            SshSyncPayloadCodec.decode(payloadBytes)
        } catch (e: SshSyncRejectedException) {
            return SyncImportOutcome.Rejected(e.code.wire, e.message ?: e.code.wire)
        }
        if (payload.rev != header.rev) {
            return SyncImportOutcome.Rejected(
                SyncRejectCode.HEADER_PAYLOAD_MISMATCH.wire,
                "rev_mismatch",
            )
        }
        val payloadDeviceId = try {
            UUID.fromString(payload.deviceId)
        } catch (e: Exception) {
            return SyncImportOutcome.Rejected(SyncRejectCode.INVALID_FORMAT.wire, "bad_device_id")
        }
        if (payloadDeviceId != header.deviceId) {
            return SyncImportOutcome.Rejected(
                SyncRejectCode.HEADER_PAYLOAD_MISMATCH.wire,
                "device_mismatch",
            )
        }
        val recordValidation = try {
            SshSyncPayloadCodec.validateRecords(payload.records)
        } catch (e: SshSyncRejectedException) {
            return SyncImportOutcome.Rejected(e.code.wire, e.message ?: e.code.wire)
        }
        val tombValidation = try {
            SshSyncPayloadCodec.validateTombstones(payload.tombstones)
        } catch (e: SshSyncRejectedException) {
            return SyncImportOutcome.Rejected(e.code.wire, e.message ?: e.code.wire)
        }
        val staged = StagedImport(
            token = "",
            header = header,
            payload = payload,
            validRecords = recordValidation.valid,
            validTombstones = tombValidation.first,
            rejectedRecords = recordValidation.rejected.toMutableList(),
            rejectedTombstones = tombValidation.second.toMutableList(),
            newVmk = newVmk,
            adoptSlots = adoptSlots,
            oldPackage = oldPackage,
            vmkChanged = vmkChanged,
            webdavCommit = webdavCommit,
        )
        return executeImportLoop(staged, decisions, biometricCipher, now)
    }

    /** True when a staged conflict decision belongs to a WebDAV pull merge. */
    fun stagedIsWebdav(token: String): Boolean = stagedImports[token]?.webdavCommit != null

    suspend fun resolveImport(
        token: String,
        decisions: Map<ConflictKey, ConflictChoice>,
        biometricCipher: Cipher? = null,
        now: Long = clock(),
    ): SyncImportOutcome {
        val staged = stagedImports.remove(token)
            ?: return SyncImportOutcome.Rejected(SyncRejectCode.INVALID_FORMAT.wire, "unknown_token")
        return executeImportLoop(staged, decisions, biometricCipher, now)
    }

    suspend fun cancelImport(token: String): SyncImportOutcome {
        stagedImports.remove(token)
        return SyncImportOutcome.Cancelled(SyncMergeReport())
    }

    private suspend fun executeImportLoop(
        staged: StagedImport,
        decisions: Map<ConflictKey, ConflictChoice>,
        biometricCipher: Cipher?,
        now: Long,
    ): SyncImportOutcome {
        var retried = false
        repeat(8) {
            materializeLocal(now)
            val snapshot = takeSnapshot()
            val classification = classify(snapshot, staged, decisions, now)
            if (classification.cancel) {
                return SyncImportOutcome.Cancelled(classification.report)
            }
            val missing = classification.conflicts.filter { it.key !in decisions }
            if (missing.isNotEmpty()) {
                val token = UUID.randomUUID().toString()
                stagedImports[token] = staged.copy(token = token)
                classification.report.conflictsPending = classification.conflicts.size
                return SyncImportOutcome.NeedsDecision(token, classification.conflicts.map { it.conflict }, classification.report)
            }
            val outcome = try {
                applyClassification(
                    snapshot = snapshot,
                    staged = staged,
                    classification = classification,
                    decisions = decisions,
                    biometricCipher = biometricCipher,
                    now = now,
                    retried = retried,
                )
            } catch (e: RetryImportException) {
                retried = true
                return@repeat
            }
            return outcome
        }
        return SyncImportOutcome.Rejected(SyncRejectCode.IO_ERROR.wire, "local_changed_during_import")
    }

    private fun openPassSlot(header: SshEnvelope.Header, passphrase: String): ByteArray? = try {
        SshEnvelope.openPassSlot(
            wrapped = header.passWrappedVmk,
            passphrase = passphrase,
            salt = header.kdfSalt,
            nonce = header.passWrapNonce,
            params = header.kdfParams,
            aead = aead,
        )
    } catch (e: SshEnvelope.SshEnvelopeException) {
        null
    }

    private fun passSlotSame(state: SshSyncStateEntity, header: SshEnvelope.Header): Boolean {
        val localSlot = state.wrappedVmkPassphrase ?: return false
        val localSalt = state.kdfSalt ?: return false
        return localSlot.contentEquals(header.passSlotBlob) &&
            localSalt.contentEquals(header.kdfSalt) &&
            !kdfParamsDiffer(state, header)
    }

    private fun recoverySlotDiffers(state: SshSyncStateEntity, header: SshEnvelope.Header): Boolean {
        val localSalt = state.recoverySalt ?: return true
        val localSlot = state.wrappedVmkRecovery ?: return true
        return !localSalt.contentEquals(header.recoverySalt) ||
            !localSlot.contentEquals(header.recoverySlotBlob)
    }

    private fun kdfParamsDiffer(state: SshSyncStateEntity, header: SshEnvelope.Header): Boolean {
        val local = SshEnvelope.KdfParams.parseJson(state.kdfParams)
        return local != header.kdfParams
    }

    // ---------------------------------------------------------- classification

    private sealed interface RecordMode {
        data object UpsertIncoming : RecordMode
        data object LocalChainOnly : RecordMode
        data object LocalSecretTouch : RecordMode
        data object LocalDecisionKeep : RecordMode
        data object Skip : RecordMode
    }

    private enum class ReportBucket { NONE, NEW, UPDATED, DELETED, SKIPPED, CONFLICT }

    private data class RecordPlan(
        val entityType: String,
        val uuid: String,
        val mode: RecordMode,
        val incoming: WireRecord?,
        val resultSync: SyncColumns,
        val trustSource: String?,
        val provenanceFromIncoming: Boolean,
        val hashEqualFill: Boolean,
        val deleteLocalTombstone: Boolean,
        val decisionVersion: Boolean,
        val bucket: ReportBucket,
    )

    private data class TombstonePlan(
        val entityType: String,
        val uuid: String,
        val tombstone: SshTombstoneEntity,
        val deleteLocalRecord: Boolean,
        val decisionVersion: Boolean,
        val bucket: ReportBucket,
    )

    private data class ConflictItem(
        val key: ConflictKey,
        val conflict: SyncConflict,
        val kind: ConflictKind,
        val localRecord: WireRecord?,
        val incomingRecord: WireRecord?,
        val localTombstone: SshTombstoneEntity?,
        val incomingTombstone: WireTombstone?,
    )

    private data class Classification(
        val report: SyncMergeReport,
        val conflicts: List<ConflictItem>,
        val recordPlans: List<RecordPlan>,
        val tombstonePlans: List<TombstonePlan>,
        val cancel: Boolean,
        val maxIncomingLamport: Long,
        val skippedSubscription: Boolean,
    )

    private fun convertTombstone(t: WireTombstone): SshTombstoneEntity = SshTombstoneEntity(
        entityType = t.entityType,
        uuid = t.uuid,
        lamport = t.lamport,
        deviceId = t.deviceId,
        parentHash = t.parentHash,
        ancestorHashes = AncestorChain.encode(t.ancestorHashes),
        deletedAt = t.deletedAt,
        rev = t.rev,
    )

    private fun localSync(snapshot: LocalSnapshot, entityType: String, uuid: String): SyncColumns? = when (entityType) {
        SshEntityTypes.GROUP -> snapshot.groups[uuid]?.sync
        SshEntityTypes.HOST -> snapshot.hosts[uuid]?.sync
        SshEntityTypes.KEY -> snapshot.keys[uuid]?.sync
        SshEntityTypes.KNOWN_HOST -> snapshot.knownHosts[uuid]?.sync
        SshEntityTypes.SNIPPET -> snapshot.snippets[uuid]?.sync
        SshEntityTypes.FORWARD_RULE -> snapshot.forwardRules[uuid]?.sync
        SshEntityTypes.PREF -> snapshot.blobs["pref:$uuid"]?.toSync()
        SshEntityTypes.SUBSCRIPTION -> snapshot.blobs["subscription"]?.toSync()
        else -> null
    }

    private fun localRecordExists(snapshot: LocalSnapshot, entityType: String, uuid: String): Boolean {
        return when (entityType) {
            SshEntityTypes.GROUP -> snapshot.groups.containsKey(uuid)
            SshEntityTypes.HOST -> snapshot.hosts.containsKey(uuid)
            SshEntityTypes.KEY -> snapshot.keys.containsKey(uuid)
            SshEntityTypes.KNOWN_HOST -> snapshot.knownHosts.containsKey(uuid)
            SshEntityTypes.SNIPPET -> snapshot.snippets.containsKey(uuid)
            SshEntityTypes.FORWARD_RULE -> snapshot.forwardRules.containsKey(uuid)
            SshEntityTypes.PREF -> snapshot.blobs.containsKey("pref:$uuid") && snapshot.prefValues.containsKey(uuid)
            SshEntityTypes.SUBSCRIPTION -> snapshot.blobs.containsKey("subscription") && snapshot.subscriptionBase64 != null
            else -> false
        }
    }

    private fun localWire(snapshot: LocalSnapshot, entityType: String, uuid: String): WireRecord? = when (entityType) {
        SshEntityTypes.GROUP -> snapshot.groups[uuid]?.let { SshSyncPayloadCodec.groupWire(it) }
        SshEntityTypes.HOST -> snapshot.hosts[uuid]?.let { SshSyncPayloadCodec.hostWire(it) }
        SshEntityTypes.KEY -> snapshot.keys[uuid]?.let { SshSyncPayloadCodec.keyWire(it) }
        SshEntityTypes.KNOWN_HOST -> snapshot.knownHosts[uuid]?.let { SshSyncPayloadCodec.knownHostWire(it) }
        SshEntityTypes.SNIPPET -> snapshot.snippets[uuid]?.let { SshSyncPayloadCodec.snippetWire(it) }
        SshEntityTypes.FORWARD_RULE -> snapshot.forwardRules[uuid]?.let { SshSyncPayloadCodec.forwardRuleWire(it) }
        SshEntityTypes.PREF -> {
            val meta = snapshot.blobs["pref:$uuid"]
            val value = snapshot.prefValues[uuid]
            if (meta != null && value != null) SshSyncPayloadCodec.prefWire(uuid, value, meta.toSync()) else null
        }
        SshEntityTypes.SUBSCRIPTION -> {
            val meta = snapshot.blobs["subscription"]
            val value = snapshot.subscriptionBase64
            if (meta != null && value != null) SshSyncPayloadCodec.subscriptionWire(value, meta.toSync()) else null
        }
        else -> null
    }

    private fun mergeHashEqualSync(
        localSync: SyncColumns,
        incoming: WireRecord,
    ): SyncColumns {
        val localParent = localSync.parentHash
        val incomingParent = incoming.sync.parentHash
        val resultParent: String?
        val otherParent: String?
        if (localParent == incomingParent) {
            resultParent = localParent
            otherParent = null
        } else if (localParent == null || (incomingParent != null && localParent <= incomingParent)) {
            resultParent = localParent
            otherParent = incomingParent
        } else {
            resultParent = incomingParent
            otherParent = localParent
        }
        val merged = AncestorChain.mergeChains(
            selfHash = localSync.contentHash,
            parentHash = resultParent,
            otherHash = otherParent,
            chainA = AncestorChain.decode(localSync.ancestorHashes),
            chainB = incoming.sync.ancestorHashes,
        )
        return localSync.copy(
            lamport = maxOf(localSync.lamport, incoming.sync.lamport),
            parentHash = resultParent,
            ancestorHashes = AncestorChain.encode(merged),
            updatedAt = maxOf(localSync.updatedAt, incoming.sync.updatedAt),
        )
    }

    private fun summarizeRecord(record: WireRecord?): String {
        if (record == null) return ""
        val f = record.fields
        return when (record.entityType) {
            SshEntityTypes.HOST -> "${f["name"]} (${f["address"]}:${f["port"]})"
            SshEntityTypes.GROUP -> "${f["name"]}"
            SshEntityTypes.KEY -> "${f["name"]} ${f["fingerprint"]}"
            SshEntityTypes.KNOWN_HOST -> "${f["address"]}:${f["port"]} ${f["algorithm"]}"
            SshEntityTypes.SNIPPET -> "${f["name"]}"
            SshEntityTypes.FORWARD_RULE -> "${f["type"]} ${f["listen_address"]}:${f["listen_port"]}"
            SshEntityTypes.PREF -> "${f["key"]}=${f["value_json"]}"
            SshEntityTypes.SUBSCRIPTION -> "subscription"
            else -> record.uuid
        }
    }

    private fun classify(
        snapshot: LocalSnapshot,
        staged: StagedImport,
        decisions: Map<ConflictKey, ConflictChoice>,
        now: Long,
    ): Classification {
        val report = SyncMergeReport()
        report.rejectedRecords += staged.rejectedRecords
        report.rejectedTombstones += staged.rejectedTombstones
        val recordPlans = ArrayList<RecordPlan>()
        val tombstonePlans = ArrayList<TombstonePlan>()
        val conflicts = ArrayList<ConflictItem>()
        var cancel = false
        var maxIncomingLamport = 0L

        for (r in staged.validRecords) maxIncomingLamport = maxOf(maxIncomingLamport, r.sync.lamport)
        for (t in staged.validTombstones) maxIncomingLamport = maxOf(maxIncomingLamport, t.lamport)

        // Package self-consistency: same (type, uuid) record+tombstone or
        // duplicate record/tombstone rejects the whole uuid group.
        val recByKey = staged.validRecords.groupBy { it.entityType to it.uuid }
        val tombByKey = staged.validTombstones.groupBy { it.entityType to it.uuid }
        val allKeys = (recByKey.keys + tombByKey.keys).toSet()
        val rejectedGroupKeys = HashSet<Pair<String, String>>()
        for (key in allKeys) {
            val rs = recByKey[key].orEmpty()
            val ts = tombByKey[key].orEmpty()
            if (rs.size > 1 || ts.size > 1 || (rs.isNotEmpty() && ts.isNotEmpty())) {
                rejectedGroupKeys += key
                report.rejectedRecords += RejectedRecord(key.first, key.second, "package_inconsistent")
            }
        }

        val subEnabled = snapshot.state.subscriptionSyncEnabled == 1
        val skippedSubscriptionKeys = HashSet<Pair<String, String>>()
        if (!subEnabled) {
            for (key in allKeys) {
                if (key.first == SshEntityTypes.SUBSCRIPTION) {
                    skippedSubscriptionKeys += key
                    report.skippedSubscription = true
                    report.skipped += recByKey[key].orEmpty().size + tombByKey[key].orEmpty().size
                }
            }
        }

        val sortedRecordKeys = recByKey.keys
            .filter { it !in rejectedGroupKeys && it !in skippedSubscriptionKeys }
            .sortedWith(compareBy({ it.first }, { it.second }))
        val sortedTombstoneKeys = tombByKey.keys
            .filter { it !in rejectedGroupKeys && it !in skippedSubscriptionKeys && it !in recByKey }
            .sortedWith(compareBy({ it.first }, { it.second }))

        fun recordConflict(
            key: ConflictKey,
            kind: ConflictKind,
            localRecord: WireRecord?,
            incomingRecord: WireRecord?,
            localTomb: SshTombstoneEntity?,
            incomingTomb: WireTombstone?,
            choice: ConflictChoice?,
            applyDecision: (ConflictChoice) -> Unit,
        ) {
            if (choice == null) {
                conflicts += ConflictItem(
                    key = key,
                    conflict = SyncConflict(
                        key = key,
                        kind = kind,
                        localDeleted = localTomb != null && localRecord == null,
                        incomingDeleted = incomingTomb != null && incomingRecord == null,
                        localUpdatedAt = localRecord?.sync?.updatedAt ?: localTomb?.deletedAt,
                        incomingUpdatedAt = incomingRecord?.sync?.updatedAt ?: incomingTomb?.deletedAt,
                        localSummary = summarizeRecord(localRecord),
                        incomingSummary = summarizeRecord(incomingRecord),
                        redFrame = kind == ConflictKind.KNOWN_HOST_FINGERPRINT,
                    ),
                    kind = kind,
                    localRecord = localRecord,
                    incomingRecord = incomingRecord,
                    localTombstone = localTomb,
                    incomingTombstone = incomingTomb,
                )
                return
            }
            val allowed = when (kind) {
                ConflictKind.RECORD_FORK, ConflictKind.KNOWN_HOST_FINGERPRINT ->
                    setOf(ConflictChoice.KEEP_LOCAL, ConflictChoice.USE_INCOMING, ConflictChoice.CANCEL_IMPORT)
                ConflictKind.TOMBSTONE_VS_RECORD, ConflictKind.RECORD_VS_TOMBSTONE ->
                    setOf(ConflictChoice.DELETE, ConflictChoice.KEEP, ConflictChoice.CANCEL_IMPORT)
            }
            if (choice !in allowed) {
                conflicts += ConflictItem(
                    key = key,
                    conflict = SyncConflict(
                        key = key,
                        kind = kind,
                        localDeleted = localTomb != null && localRecord == null,
                        incomingDeleted = incomingTomb != null && incomingRecord == null,
                        localUpdatedAt = localRecord?.sync?.updatedAt ?: localTomb?.deletedAt,
                        incomingUpdatedAt = incomingRecord?.sync?.updatedAt ?: incomingTomb?.deletedAt,
                        localSummary = summarizeRecord(localRecord),
                        incomingSummary = summarizeRecord(incomingRecord),
                        redFrame = kind == ConflictKind.KNOWN_HOST_FINGERPRINT,
                    ),
                    kind = kind,
                    localRecord = localRecord,
                    incomingRecord = incomingRecord,
                    localTombstone = localTomb,
                    incomingTombstone = incomingTomb,
                )
                return
            }
            if (choice == ConflictChoice.CANCEL_IMPORT) {
                cancel = true
                return
            }
            applyDecision(choice)
        }

        for ((type, uuid) in sortedRecordKeys) {
            val incoming = recByKey.getValue((type to uuid)).first()
            val key = ConflictKey(type, uuid)
            val localSync = localSync(snapshot, type, uuid)
            val localExists = localRecordExists(snapshot, type, uuid)
            val localTomb = snapshot.tombstones[type to uuid]
            val incomingHash = incoming.sync.contentHash

            if (localExists && localSync != null) {
                val localHash = localSync.contentHash
                val localAncestors = AncestorChain.decode(localSync.ancestorHashes)
                when {
                    incomingHash == localHash -> {
                        val merged = mergeHashEqualSync(localSync, incoming)
                        recordPlans += RecordPlan(
                            entityType = type,
                            uuid = uuid,
                            mode = RecordMode.LocalChainOnly,
                            incoming = incoming,
                            resultSync = merged,
                            trustSource = null,
                            provenanceFromIncoming = false,
                            hashEqualFill = true,
                            deleteLocalTombstone = false,
                            decisionVersion = false,
                            bucket = ReportBucket.SKIPPED,
                        )
                    }
                    localHash in incoming.sync.ancestorHashes -> {
                        recordPlans += RecordPlan(
                            entityType = type,
                            uuid = uuid,
                            mode = RecordMode.UpsertIncoming,
                            incoming = incoming,
                            resultSync = incoming.sync.toSyncColumns(),
                            trustSource = if (type == SshEntityTypes.KNOWN_HOST) "sync" else null,
                            provenanceFromIncoming = true,
                            hashEqualFill = false,
                            deleteLocalTombstone = false,
                            decisionVersion = false,
                            bucket = ReportBucket.UPDATED,
                        )
                    }
                    incomingHash in localAncestors -> {
                        recordPlans += RecordPlan(
                            entityType = type,
                            uuid = uuid,
                            mode = if (type == SshEntityTypes.PREF || type == SshEntityTypes.SUBSCRIPTION) {
                                RecordMode.Skip
                            } else {
                                RecordMode.LocalSecretTouch
                            },
                            incoming = incoming,
                            resultSync = localSync,
                            trustSource = null,
                            provenanceFromIncoming = false,
                            hashEqualFill = false,
                            deleteLocalTombstone = false,
                            decisionVersion = false,
                            bucket = ReportBucket.SKIPPED,
                        )
                    }
                    else -> {
                        val kind = if (type == SshEntityTypes.KNOWN_HOST) {
                            ConflictKind.KNOWN_HOST_FINGERPRINT
                        } else {
                            ConflictKind.RECORD_FORK
                        }
                        val localWire = localWire(snapshot, type, uuid)
                        recordConflict(
                            key = key,
                            kind = kind,
                            localRecord = localWire,
                            incomingRecord = incoming,
                            localTomb = null,
                            incomingTomb = null,
                            choice = decisions[key],
                        ) { choice ->
                            when (choice) {
                                ConflictChoice.KEEP_LOCAL -> {
                                    val ancestors = AncestorChain.mergeChains(
                                        selfHash = localHash,
                                        parentHash = incomingHash,
                                        otherHash = null,
                                        chainA = localAncestors,
                                        chainB = incoming.sync.ancestorHashes,
                                    )
                                    recordPlans += RecordPlan(
                                        entityType = type,
                                        uuid = uuid,
                                        mode = RecordMode.LocalDecisionKeep,
                                        incoming = incoming,
                                        resultSync = localSync.copy(
                                            parentHash = incomingHash,
                                            ancestorHashes = AncestorChain.encode(ancestors),
                                            contentHash = localHash,
                                        ),
                                        trustSource = null,
                                        provenanceFromIncoming = false,
                                        hashEqualFill = false,
                                        deleteLocalTombstone = false,
                                        decisionVersion = true,
                                        bucket = ReportBucket.CONFLICT,
                                    )
                                }
                                ConflictChoice.USE_INCOMING -> {
                                    val ancestors = AncestorChain.mergeChains(
                                        selfHash = incomingHash,
                                        parentHash = localHash,
                                        otherHash = null,
                                        chainA = incoming.sync.ancestorHashes,
                                        chainB = localAncestors,
                                    )
                                    recordPlans += RecordPlan(
                                        entityType = type,
                                        uuid = uuid,
                                        mode = RecordMode.UpsertIncoming,
                                        incoming = incoming,
                                        resultSync = incoming.sync.toSyncColumns().copy(
                                            parentHash = localHash,
                                            ancestorHashes = AncestorChain.encode(ancestors),
                                            contentHash = incomingHash,
                                        ),
                                        trustSource = if (type == SshEntityTypes.KNOWN_HOST) "sync" else null,
                                        provenanceFromIncoming = true,
                                        hashEqualFill = false,
                                        deleteLocalTombstone = false,
                                        decisionVersion = true,
                                        bucket = ReportBucket.CONFLICT,
                                    )
                                }
                                else -> Unit
                            }
                        }
                    }
                }
            } else if (localTomb != null) {
                val tombAncestors = AncestorChain.decode(localTomb.ancestorHashes)
                when {
                    incomingHash in tombAncestors -> {
                        recordPlans += RecordPlan(
                            entityType = type,
                            uuid = uuid,
                            mode = RecordMode.Skip,
                            incoming = incoming,
                            resultSync = SyncColumns(),
                            trustSource = null,
                            provenanceFromIncoming = false,
                            hashEqualFill = false,
                            deleteLocalTombstone = false,
                            decisionVersion = false,
                            bucket = ReportBucket.SKIPPED,
                        )
                    }
                    localTomb.parentHash in incoming.sync.ancestorHashes -> {
                        recordPlans += RecordPlan(
                            entityType = type,
                            uuid = uuid,
                            mode = RecordMode.UpsertIncoming,
                            incoming = incoming,
                            resultSync = incoming.sync.toSyncColumns(),
                            trustSource = if (type == SshEntityTypes.KNOWN_HOST) "sync" else null,
                            provenanceFromIncoming = true,
                            hashEqualFill = false,
                            deleteLocalTombstone = true,
                            decisionVersion = false,
                            bucket = ReportBucket.NEW,
                        )
                    }
                    else -> {
                        val localWire = localWire(snapshot, type, uuid)
                        recordConflict(
                            key = key,
                            kind = ConflictKind.RECORD_VS_TOMBSTONE,
                            localRecord = localWire,
                            incomingRecord = incoming,
                            localTomb = localTomb,
                            incomingTomb = null,
                            choice = decisions[key],
                        ) { choice ->
                            when (choice) {
                                ConflictChoice.DELETE -> {
                                    val ancestors = AncestorChain.mergeChains(
                                        selfHash = "",
                                        parentHash = incomingHash,
                                        otherHash = localTomb.parentHash,
                                        chainA = incoming.sync.ancestorHashes,
                                        chainB = tombAncestors,
                                    )
                                    tombstonePlans += TombstonePlan(
                                        entityType = type,
                                        uuid = uuid,
                                        tombstone = SshTombstoneEntity(
                                            entityType = type,
                                            uuid = uuid,
                                            lamport = 0,
                                            deviceId = "",
                                            parentHash = incomingHash,
                                            ancestorHashes = AncestorChain.encode(ancestors),
                                            deletedAt = now,
                                            rev = null,
                                        ),
                                        deleteLocalRecord = false,
                                        decisionVersion = true,
                                        bucket = ReportBucket.CONFLICT,
                                    )
                                }
                                ConflictChoice.KEEP -> {
                                    val ancestors = AncestorChain.mergeChains(
                                        selfHash = incomingHash,
                                        parentHash = localTomb.parentHash,
                                        otherHash = null,
                                        chainA = incoming.sync.ancestorHashes,
                                        chainB = tombAncestors,
                                    )
                                    recordPlans += RecordPlan(
                                        entityType = type,
                                        uuid = uuid,
                                        mode = RecordMode.UpsertIncoming,
                                        incoming = incoming,
                                        resultSync = incoming.sync.toSyncColumns().copy(
                                            parentHash = localTomb.parentHash,
                                            ancestorHashes = AncestorChain.encode(ancestors),
                                            contentHash = incomingHash,
                                        ),
                                        trustSource = if (type == SshEntityTypes.KNOWN_HOST) "sync" else null,
                                        provenanceFromIncoming = true,
                                        hashEqualFill = false,
                                        deleteLocalTombstone = true,
                                        decisionVersion = true,
                                        bucket = ReportBucket.CONFLICT,
                                    )
                                }
                                else -> Unit
                            }
                        }
                    }
                }
            } else {
                recordPlans += RecordPlan(
                    entityType = type,
                    uuid = uuid,
                    mode = RecordMode.UpsertIncoming,
                    incoming = incoming,
                    resultSync = incoming.sync.toSyncColumns(),
                    trustSource = if (type == SshEntityTypes.KNOWN_HOST) "sync" else null,
                    provenanceFromIncoming = true,
                    hashEqualFill = false,
                    deleteLocalTombstone = false,
                    decisionVersion = false,
                    bucket = ReportBucket.NEW,
                )
            }
        }

        for ((type, uuid) in sortedTombstoneKeys) {
            val incoming = tombByKey.getValue((type to uuid)).first()
            val key = ConflictKey(type, uuid)
            val localSync = localSync(snapshot, type, uuid)
            val localExists = localRecordExists(snapshot, type, uuid)
            val localTomb = snapshot.tombstones[type to uuid]
            if (localExists && localSync != null) {
                val localHash = localSync.contentHash
                val localAncestors = AncestorChain.decode(localSync.ancestorHashes)
                when {
                    localHash in incoming.ancestorHashes -> {
                        tombstonePlans += TombstonePlan(
                            entityType = type,
                            uuid = uuid,
                            tombstone = convertTombstone(incoming),
                            deleteLocalRecord = true,
                            decisionVersion = false,
                            bucket = ReportBucket.DELETED,
                        )
                    }
                    incoming.parentHash in localAncestors -> {
                        // Local edited after the deleted version -> conflict.
                        val localWire = localWire(snapshot, type, uuid)
                        recordConflict(
                            key = key,
                            kind = ConflictKind.TOMBSTONE_VS_RECORD,
                            localRecord = localWire,
                            incomingRecord = null,
                            localTomb = null,
                            incomingTomb = incoming,
                            choice = decisions[key],
                        ) { choice ->
                            when (choice) {
                                ConflictChoice.DELETE -> {
                                    val ancestors = AncestorChain.mergeChains(
                                        selfHash = "",
                                        parentHash = localHash,
                                        otherHash = incoming.parentHash,
                                        chainA = localAncestors,
                                        chainB = incoming.ancestorHashes,
                                    )
                                    tombstonePlans += TombstonePlan(
                                        entityType = type,
                                        uuid = uuid,
                                        tombstone = SshTombstoneEntity(
                                            entityType = type,
                                            uuid = uuid,
                                            lamport = 0,
                                            deviceId = "",
                                            parentHash = localHash,
                                            ancestorHashes = AncestorChain.encode(ancestors),
                                            deletedAt = now,
                                            rev = null,
                                        ),
                                        deleteLocalRecord = true,
                                        decisionVersion = true,
                                        bucket = ReportBucket.CONFLICT,
                                    )
                                }
                                ConflictChoice.KEEP -> {
                                    val ancestors = AncestorChain.mergeChains(
                                        selfHash = localHash,
                                        parentHash = incoming.parentHash,
                                        otherHash = null,
                                        chainA = localAncestors,
                                        chainB = incoming.ancestorHashes,
                                    )
                                    recordPlans += RecordPlan(
                                        entityType = type,
                                        uuid = uuid,
                                        mode = RecordMode.LocalDecisionKeep,
                                        incoming = null,
                                        resultSync = localSync.copy(
                                            parentHash = incoming.parentHash,
                                            ancestorHashes = AncestorChain.encode(ancestors),
                                            contentHash = localHash,
                                        ),
                                        trustSource = null,
                                        provenanceFromIncoming = false,
                                        hashEqualFill = false,
                                        deleteLocalTombstone = false,
                                        decisionVersion = true,
                                        bucket = ReportBucket.CONFLICT,
                                    )
                                }
                                else -> Unit
                            }
                        }
                    }
                    else -> {
                        val localWire = localWire(snapshot, type, uuid)
                        recordConflict(
                            key = key,
                            kind = ConflictKind.TOMBSTONE_VS_RECORD,
                            localRecord = localWire,
                            incomingRecord = null,
                            localTomb = null,
                            incomingTomb = incoming,
                            choice = decisions[key],
                        ) { choice ->
                            when (choice) {
                                ConflictChoice.DELETE -> {
                                    val ancestors = AncestorChain.mergeChains(
                                        selfHash = "",
                                        parentHash = localHash,
                                        otherHash = incoming.parentHash,
                                        chainA = localAncestors,
                                        chainB = incoming.ancestorHashes,
                                    )
                                    tombstonePlans += TombstonePlan(
                                        entityType = type,
                                        uuid = uuid,
                                        tombstone = SshTombstoneEntity(
                                            entityType = type,
                                            uuid = uuid,
                                            lamport = 0,
                                            deviceId = "",
                                            parentHash = localHash,
                                            ancestorHashes = AncestorChain.encode(ancestors),
                                            deletedAt = now,
                                            rev = null,
                                        ),
                                        deleteLocalRecord = true,
                                        decisionVersion = true,
                                        bucket = ReportBucket.CONFLICT,
                                    )
                                }
                                ConflictChoice.KEEP -> {
                                    val ancestors = AncestorChain.mergeChains(
                                        selfHash = localHash,
                                        parentHash = incoming.parentHash,
                                        otherHash = null,
                                        chainA = localAncestors,
                                        chainB = incoming.ancestorHashes,
                                    )
                                    recordPlans += RecordPlan(
                                        entityType = type,
                                        uuid = uuid,
                                        mode = RecordMode.LocalDecisionKeep,
                                        incoming = null,
                                        resultSync = localSync.copy(
                                            parentHash = incoming.parentHash,
                                            ancestorHashes = AncestorChain.encode(ancestors),
                                            contentHash = localHash,
                                        ),
                                        trustSource = null,
                                        provenanceFromIncoming = false,
                                        hashEqualFill = false,
                                        deleteLocalTombstone = false,
                                        decisionVersion = true,
                                        bucket = ReportBucket.CONFLICT,
                                    )
                                }
                                else -> Unit
                            }
                        }
                    }
                }
            } else if (localTomb != null) {
                val localAncestors = AncestorChain.decode(localTomb.ancestorHashes)
                val resultParent: String
                val otherParent: String
                if (localTomb.lamport > incoming.lamport) {
                    resultParent = localTomb.parentHash
                    otherParent = incoming.parentHash
                } else if (localTomb.lamport < incoming.lamport) {
                    resultParent = incoming.parentHash
                    otherParent = localTomb.parentHash
                } else {
                    if (localTomb.parentHash <= incoming.parentHash) {
                        resultParent = localTomb.parentHash
                        otherParent = incoming.parentHash
                    } else {
                        resultParent = incoming.parentHash
                        otherParent = localTomb.parentHash
                    }
                }
                val ancestors = AncestorChain.mergeChains(
                    selfHash = "",
                    parentHash = resultParent,
                    otherHash = otherParent,
                    chainA = localAncestors,
                    chainB = incoming.ancestorHashes,
                )
                val rev = listOfNotNull(localTomb.rev, incoming.rev).minOrNull()
                val merged = SshTombstoneEntity(
                    entityType = type,
                    uuid = uuid,
                    lamport = maxOf(localTomb.lamport, incoming.lamport),
                    deviceId = if (incoming.lamport > localTomb.lamport) incoming.deviceId else localTomb.deviceId,
                    parentHash = resultParent,
                    ancestorHashes = AncestorChain.encode(ancestors),
                    deletedAt = minOf(localTomb.deletedAt, incoming.deletedAt),
                    rev = rev,
                )
                tombstonePlans += TombstonePlan(
                    entityType = type,
                    uuid = uuid,
                    tombstone = merged,
                    deleteLocalRecord = false,
                    decisionVersion = false,
                    bucket = ReportBucket.UPDATED,
                )
            } else {
                tombstonePlans += TombstonePlan(
                    entityType = type,
                    uuid = uuid,
                    tombstone = convertTombstone(incoming),
                    deleteLocalRecord = false,
                    decisionVersion = false,
                    bucket = ReportBucket.DELETED,
                )
            }
        }

        // Count buckets from non-conflict plans (conflict pending items count
        // separately; conflict resolutions counted below once decided).
        for (plan in recordPlans) {
            when (plan.bucket) {
                ReportBucket.NEW -> report.added++
                ReportBucket.UPDATED -> report.updated++
                ReportBucket.DELETED -> report.deleted++
                ReportBucket.SKIPPED -> report.skipped++
                ReportBucket.CONFLICT -> report.conflictsResolved++
                ReportBucket.NONE -> Unit
            }
        }
        for (plan in tombstonePlans) {
            when (plan.bucket) {
                ReportBucket.NEW -> report.added++
                ReportBucket.UPDATED -> report.updated++
                ReportBucket.DELETED -> report.deleted++
                ReportBucket.SKIPPED -> report.skipped++
                ReportBucket.CONFLICT -> report.conflictsResolved++
                ReportBucket.NONE -> Unit
            }
        }
        return Classification(
            report = report,
            conflicts = conflicts,
            recordPlans = recordPlans,
            tombstonePlans = tombstonePlans,
            cancel = cancel,
            maxIncomingLamport = maxIncomingLamport,
            skippedSubscription = skippedSubscriptionKeys.isNotEmpty(),
        )
    }

    // --------------------------------------------------------------- apply

    private suspend fun applyClassification(
        snapshot: LocalSnapshot,
        staged: StagedImport,
        classification: Classification,
        decisions: Map<ConflictKey, ConflictChoice>,
        biometricCipher: Cipher?,
        now: Long,
        retried: Boolean,
    ): SyncImportOutcome {
        val report = classification.report
        report.retriedForLocalChange = retried
        // Snapshot isolation recheck before touching any external value.
        fault?.invoke("import:before-external")
        if (stateDao.get()?.localChangeCounter != snapshot.counter || !externalHashesMatch(snapshot)) {
            throw RetryImportException()
        }
        // Apply external values first (pref writes / subscription contract).
        applyExternalValues(snapshot, classification)
        fault?.invoke("import:before-room")
        val affected = ApplyEffects()
        var resultReport: SyncMergeReport = report
        try {
            resultReport = db.withTransaction {
                val state = stateDao.get() ?: error("ssh sync state seed missing")
                if (state.localChangeCounter != snapshot.counter) throw RetryImportException()
                val self = deviceDao.getSelf() ?: error("ssh self device seed missing")
                var counter = maxOf(state.lamportCounter, classification.maxIncomingLamport)
                var decisionChanges = 0

                // Phase 1: tombstones & deletions first.
                for (plan in classification.recordPlans) {
                    if (plan.deleteLocalTombstone) {
                        tombstoneDao.delete(plan.entityType, plan.uuid)
                    }
                }
                for (plan in classification.tombstonePlans) {
                    val sync = if (plan.decisionVersion) {
                        counter += 1
                        decisionChanges += 1
                        plan.tombstone.copy(
                            lamport = counter,
                            deviceId = self.deviceId,
                            deletedAt = now,
                        )
                    } else {
                        plan.tombstone
                    }
                    if (plan.deleteLocalRecord) {
                        deleteLocalRecord(plan.entityType, plan.uuid)
                        trackDeleted(plan.entityType, plan.uuid, affected)
                    }
                    if (plan.entityType == SshEntityTypes.KEY) {
                        affected.secretClearedHosts += hostDao.getByKey(plan.uuid).map { it.uuid }
                    }
                    if (plan.entityType == SshEntityTypes.PREF || plan.entityType == SshEntityTypes.SUBSCRIPTION) {
                        val kind = if (plan.entityType == SshEntityTypes.PREF) "pref:${plan.uuid}" else "subscription"
                        blobDao.delete(kind)
                    }
                    tombstoneDao.upsert(sync)
                }

                // Phase 2: group / key / known_host / pref / subscription.
                // Phase 3: host / snippet.
                val phase2 = classification.recordPlans.filter {
                    it.entityType in setOf(
                        SshEntityTypes.GROUP,
                        SshEntityTypes.KEY,
                        SshEntityTypes.KNOWN_HOST,
                        SshEntityTypes.PREF,
                        SshEntityTypes.SUBSCRIPTION,
                    )
                }
                val phase3 = classification.recordPlans.filter {
                    it.entityType == SshEntityTypes.HOST ||
                        it.entityType == SshEntityTypes.SNIPPET ||
                        it.entityType == SshEntityTypes.FORWARD_RULE
                }
                for (plan in phase2 + phase3) {
                    val sync = if (plan.decisionVersion) {
                        counter += 1
                        decisionChanges += 1
                        plan.resultSync.copy(
                            lamport = counter,
                            deviceId = self.deviceId,
                            updatedAt = now,
                        )
                    } else {
                        plan.resultSync
                    }
                    applyRecordPlan(
                        plan = plan,
                        sync = sync,
                        snapshot = snapshot,
                        self = self,
                        report = report,
                        affected = affected,
                    )
                }

                // Devices merge.
                mergeDevices(snapshot, staged.payload.devices, self, state, now)

                // Dangling reference counts + duplicate triple warning + direct count.
                computeReferenceStats(report)

                // State: slots, max_seen_rev, lamport counter, counters.
                var newState = if (staged.adoptSlots) {
                    val vmk = staged.newVmk
                        ?: throw RetryImportException()
                    keyManager.adoptState(
                        current = state,
                        header = staged.header,
                        newVmk = vmk,
                        vmkChanged = staged.vmkChanged,
                        biometricCipher = biometricCipher,
                    )
                } else {
                    state
                }
                val recoverySlotChanged = staged.adoptSlots && recoverySlotDiffers(state, staged.header)
                if (recoverySlotChanged) report.recoveryKeyInvalidated = true
                report.slotAdopted = staged.adoptSlots
                report.oldPackageSlotsNotAdopted = staged.oldPackage && state.wrappedVmkPassphrase != null
                newState = newState.copy(
                    maxSeenRev = maxOf(state.maxSeenRev, staged.header.rev.toInt()),
                    lamportCounter = counter,
                    pendingUpload = if (decisionChanges > 0) 1 else state.pendingUpload,
                    localChangeCounter = state.localChangeCounter + decisionChanges,
                )
                val webdavCommit = staged.webdavCommit
                if (webdavCommit != null) {
                    newState = newState.copy(
                        maxSeenRev = maxOf(newState.maxSeenRev, webdavCommit.headRev),
                        lastHeadHash = webdavCommit.headHash,
                        webdavHeadRev = if (webdavCommit.advanceWebdavHeadRev) {
                            maxOf(newState.webdavHeadRev, webdavCommit.headRev)
                        } else {
                            newState.webdavHeadRev
                        },
                        pausedHeadRev = if (webdavCommit.clearPaused) null else newState.pausedHeadRev,
                        pausedHeadHash = if (webdavCommit.clearPaused) null else newState.pausedHeadHash,
                        pausedReason = if (webdavCommit.clearPaused) null else newState.pausedReason,
                        pendingUpload = if (webdavCommit.forcePendingUpload) 1 else newState.pendingUpload,
                        inflightRev = if (webdavCommit.clearInflight) null else newState.inflightRev,
                        inflightObjectHash = if (webdavCommit.clearInflight) null else newState.inflightObjectHash,
                        inflightParentHash = if (webdavCommit.clearInflight) null else newState.inflightParentHash,
                        inflightChangeCounter = if (webdavCommit.clearInflight) null else newState.inflightChangeCounter,
                    )
                    // Self ack_rev is always the WebDAV head watermark; file imports
                    // never touch it (cross-channel law, task book G-5).
                    val selfNow = deviceDao.getSelf()
                    if (selfNow != null && selfNow.ackRev != newState.webdavHeadRev) {
                        deviceDao.upsert(selfNow.copy(ackRev = newState.webdavHeadRev))
                    }
                }
                fault?.invoke("import:before-commit")
                stateDao.upsert(newState)
                report
            }
        } catch (e: RetryImportException) {
            throw e
        }

        // Unlock/adopt VMK in memory only after the commit succeeded.
        if (staged.adoptSlots && staged.newVmk != null) {
            keyManager.unlockAfterAdoption(staged.newVmk, now)
        } else if (!staged.adoptSlots && staged.oldPackage) {
            // Local VMK stays as it was; never replace it with an old package's.
        }
        keyManager.markSyncOperation()
        for (keyUuid in affected.deletedKeys) {
            keyCipher.deleteKey(keyUuid)
        }

        // Live session effects after commit.
        val liveSessions = sessionDao.getAll().count { it.hostUuid in affected.liveHosts }
        resultReport.liveSessionsAffected = liveSessions
        if (affected.deletedHosts.isNotEmpty()) notifier.onHostsDeleted(affected.deletedHosts)
        if (affected.changedHosts.isNotEmpty() || affected.tmuxChanged.isNotEmpty()) {
            notifier.onHostsChanged(affected.changedHosts, affected.tmuxChanged)
        }
        if (affected.deletedKeys.isNotEmpty()) notifier.onKeysDeleted(affected.deletedKeys)
        if (affected.secretClearedHosts.isNotEmpty()) notifier.onSecretsCleared(affected.secretClearedHosts)
        if (affected.changedKnownHosts.isNotEmpty()) {
            notifier.onKnownHostsChanged(affected.changedKnownHosts)
        }
        return SyncImportOutcome.Completed(resultReport)
    }

    private suspend fun applyExternalValues(
        snapshot: LocalSnapshot,
        classification: Classification,
    ) {
        for (plan in classification.recordPlans) {
            if (plan.mode != RecordMode.UpsertIncoming) continue
            val incoming = plan.incoming ?: continue
            when (plan.entityType) {
                SshEntityTypes.PREF -> {
                    val valueJson = incoming.fields["value_json"] as? String ?: continue
                    val parsed = Json.parse(valueJson)
                    prefsStore.writeRaw(plan.uuid, parsed)
                }
                SshEntityTypes.SUBSCRIPTION -> {
                    val b64 = incoming.fields["blob_base64"] as? String ?: continue
                    val bytes = SshSyncPayloadCodec.decodeCanonicalBase64(b64)
                        ?: throw SshSyncRejectedException(SyncRejectCode.INVALID_FORMAT)
                    if (subscriptionContract.write(bytes).isFailure) {
                        throw SshSyncRejectedException(SyncRejectCode.INVALID_FORMAT, "subscription_blob_rejected")
                    }
                }
            }
        }
        for (plan in classification.tombstonePlans) {
            when (plan.entityType) {
                SshEntityTypes.PREF -> prefsStore.removeRaw(plan.uuid)
                SshEntityTypes.SUBSCRIPTION -> if (subscriptionContract.write(null).isFailure) {
                    throw SshSyncRejectedException(SyncRejectCode.IO_ERROR, "subscription_clear_failed")
                }
            }
        }
    }

    private class ApplyEffects {
        val deletedHosts = LinkedHashSet<String>()
        val changedHosts = LinkedHashSet<String>()
        val tmuxChanged = LinkedHashSet<String>()
        val deletedKeys = LinkedHashSet<String>()
        val secretClearedHosts = LinkedHashSet<String>()
        val changedKnownHosts = LinkedHashSet<String>()
        val liveHosts: Set<String>
            get() = buildSet {
                addAll(deletedHosts)
                addAll(changedHosts)
                addAll(secretClearedHosts)
            }
    }

    private fun trackDeleted(entityType: String, uuid: String, affected: ApplyEffects) {
        when (entityType) {
            SshEntityTypes.HOST -> affected.deletedHosts += uuid
            SshEntityTypes.KEY -> affected.deletedKeys += uuid
            SshEntityTypes.KNOWN_HOST -> affected.changedKnownHosts += uuid
        }
    }

    private suspend fun deleteLocalRecord(entityType: String, uuid: String) {
        when (entityType) {
            SshEntityTypes.GROUP -> groupDao.deleteByUuid(uuid)
            SshEntityTypes.HOST -> hostDao.deleteByUuid(uuid)
            SshEntityTypes.KEY -> keyDao.deleteByUuid(uuid)
            SshEntityTypes.KNOWN_HOST -> knownHostDao.deleteByUuid(uuid)
            SshEntityTypes.SNIPPET -> snippetDao.deleteByUuid(uuid)
            SshEntityTypes.FORWARD_RULE -> forwardDao.deleteByUuid(uuid)
        }
    }

    private suspend fun applyRecordPlan(
        plan: RecordPlan,
        sync: SyncColumns,
        snapshot: LocalSnapshot,
        self: SshDeviceEntity,
        report: SyncMergeReport,
        affected: ApplyEffects,
    ) {
        val type = plan.entityType
        val uuid = plan.uuid
        val incoming = plan.incoming
        when (plan.mode) {
            RecordMode.UpsertIncoming -> {
                val wire = incoming ?: return
                when (type) {
                    SshEntityTypes.PREF -> {
                        blobDao.upsert(
                            SshSyncBlobEntity(
                                kind = "pref:$uuid",
                                lamport = sync.lamport,
                                deviceId = sync.deviceId,
                                parentHash = sync.parentHash,
                                ancestorHashes = sync.ancestorHashes,
                                contentHash = sync.contentHash,
                                updatedAt = sync.updatedAt,
                            ),
                        )
                    }
                    SshEntityTypes.SUBSCRIPTION -> {
                        blobDao.upsert(
                            SshSyncBlobEntity(
                                kind = "subscription",
                                lamport = sync.lamport,
                                deviceId = sync.deviceId,
                                parentHash = sync.parentHash,
                                ancestorHashes = sync.ancestorHashes,
                                contentHash = sync.contentHash,
                                updatedAt = sync.updatedAt,
                            ),
                        )
                    }
                    SshEntityTypes.GROUP -> {
                        groupDao.upsert(SshSyncPayloadCodec.wireToGroup(wire).copy(sync = sync))
                    }
                    SshEntityTypes.HOST -> {
                        val localHost = snapshot.hosts[uuid]
                        var entity = SshSyncPayloadCodec.wireToHost(wire).copy(
                            sync = sync,
                            lastConnectedAt = localHost?.lastConnectedAt,
                        )
                        entity = applyHostLocalRules(
                            entity, wire, localHost, report,
                            secretPolicy = SecretPolicy.APPLY,
                        )
                        val existed = localHost != null
                        if (existed && hostFieldsChanged(localHost!!, entity)) {
                            affected.changedHosts += uuid
                            if (localHost.tmuxSession != entity.tmuxSession) affected.tmuxChanged += uuid
                        }
                        if (!existed && snapshot.tombstones.containsKey(type to uuid)) {
                            // Resurrection of a host with a preserved session row.
                            affected.changedHosts += uuid
                        }
                        if (existed && localHost.passwordCiphertext != null &&
                            (entity.passwordCiphertext == null || entity.secretRev != localHost.secretRev)
                        ) {
                            affected.secretClearedHosts += uuid
                        }
                        hostDao.upsert(entity)
                    }
                    SshEntityTypes.KEY -> {
                        val localKey = snapshot.keys[uuid]
                        var entity = SshSyncPayloadCodec.wireToKey(wire).copy(sync = sync)
                        entity = applyKeyLocalRules(entity, wire, localKey, report, secretPolicy = SecretPolicy.APPLY)
                        if (localKey != null) {
                            val keyCleared = localKey.privateCiphertext != null &&
                                (entity.privateCiphertext == null || entity.secretRev != localKey.secretRev)
                            if (keyCleared) {
                                // Hosts referencing this key must drop cached credentials.
                                val referencing = hostDao.getByKey(uuid).map { it.uuid }
                                affected.secretClearedHosts += referencing
                            }
                            if (localKey.fingerprint != entity.fingerprint ||
                                localKey.name != entity.name ||
                                localKey.requireAuthEachConnect != entity.requireAuthEachConnect
                            ) {
                                val referencing = hostDao.getByKey(uuid).map { it.uuid }
                                affected.changedHosts += referencing
                            }
                        }
                        keyDao.upsert(entity)
                    }
                    SshEntityTypes.KNOWN_HOST -> {
                        val localKnown = snapshot.knownHosts[uuid]
                        var entity = SshSyncPayloadCodec.wireToKnownHost(
                            wire,
                            plan.trustSource ?: "sync",
                        ).copy(sync = sync)
                        if (!plan.provenanceFromIncoming && localKnown != null) {
                            entity = entity.copy(
                                trustSource = localKnown.trustSource,
                                trustedAt = localKnown.trustedAt,
                                sourceDevice = localKnown.sourceDevice,
                            )
                        }
                        if (localKnown == null ||
                            localKnown.fingerprint != entity.fingerprint ||
                            localKnown.sync.contentHash != entity.sync.contentHash
                        ) {
                            affected.changedKnownHosts += uuid
                        }
                        knownHostDao.upsert(entity)
                    }
                    SshEntityTypes.SNIPPET -> {
                        snippetDao.upsert(SshSyncPayloadCodec.wireToSnippet(wire).copy(sync = sync))
                    }
                    SshEntityTypes.FORWARD_RULE -> {
                        val localRule = snapshot.forwardRules[uuid]
                        val base = SshSyncPayloadCodec.wireToForwardRule(wire).copy(sync = sync)
                        forwardDao.upsert(applyForwardLocalRules(base, localRule, report))
                    }
                }
            }
            RecordMode.LocalChainOnly, RecordMode.LocalSecretTouch, RecordMode.LocalDecisionKeep -> {
                when (type) {
                    SshEntityTypes.PREF -> {
                        blobDao.upsert(
                            SshSyncBlobEntity(
                                kind = "pref:$uuid",
                                lamport = sync.lamport,
                                deviceId = sync.deviceId,
                                parentHash = sync.parentHash,
                                ancestorHashes = sync.ancestorHashes,
                                contentHash = sync.contentHash,
                                updatedAt = sync.updatedAt,
                            ),
                        )
                    }
                    SshEntityTypes.SUBSCRIPTION -> {
                        blobDao.upsert(
                            SshSyncBlobEntity(
                                kind = "subscription",
                                lamport = sync.lamport,
                                deviceId = sync.deviceId,
                                parentHash = sync.parentHash,
                                ancestorHashes = sync.ancestorHashes,
                                contentHash = sync.contentHash,
                                updatedAt = sync.updatedAt,
                            ),
                        )
                    }
                    SshEntityTypes.GROUP -> {
                        val local = snapshot.groups[uuid] ?: return
                        groupDao.upsert(local.copy(sync = sync))
                    }
                    SshEntityTypes.HOST -> {
                        val local = snapshot.hosts[uuid] ?: return
                        var entity = local.copy(sync = sync)
                        entity = applyHostLocalRules(
                            entity,
                            incoming,
                            local,
                            report,
                            secretPolicy = when (plan.mode) {
                                RecordMode.LocalChainOnly -> SecretPolicy.FILL_ONLY
                                else -> SecretPolicy.DISCARD
                            },
                        )
                        if (local.passwordCiphertext != null &&
                            (entity.passwordCiphertext == null ||
                                entity.secretRev != local.secretRev ||
                                entity.secretRevLocal != local.secretRevLocal)
                        ) {
                            if (plan.decisionVersion || plan.mode == RecordMode.LocalSecretTouch) {
                                affected.secretClearedHosts += uuid
                            }
                        }
                        hostDao.upsert(entity)
                    }
                    SshEntityTypes.KEY -> {
                        val local = snapshot.keys[uuid] ?: return
                        var entity = local.copy(sync = sync)
                        entity = applyKeyLocalRules(
                            entity,
                            incoming,
                            local,
                            report,
                            secretPolicy = when (plan.mode) {
                                RecordMode.LocalChainOnly -> SecretPolicy.FILL_ONLY
                                else -> SecretPolicy.DISCARD
                            },
                        )
                        if (local.privateCiphertext != null &&
                            (entity.privateCiphertext == null ||
                                entity.secretRev != local.secretRev ||
                                entity.secretRevLocal != local.secretRevLocal)
                        ) {
                            if (plan.decisionVersion || plan.mode == RecordMode.LocalSecretTouch) {
                                affected.secretClearedHosts += hostDao.getByKey(uuid).map { it.uuid }
                            }
                        }
                        keyDao.upsert(entity)
                    }
                    SshEntityTypes.KNOWN_HOST -> {
                        val local = snapshot.knownHosts[uuid] ?: return
                        val updated = local.copy(
                            sync = sync,
                            trustSource = if (plan.provenanceFromIncoming) "sync" else local.trustSource,
                            trustedAt = if (plan.provenanceFromIncoming) {
                                (incoming?.fields?.get("trusted_at") as? Number)?.toLong() ?: local.trustedAt
                            } else {
                                local.trustedAt
                            },
                            sourceDevice = if (plan.provenanceFromIncoming) {
                                incoming?.fields?.get("source_device") as? String
                            } else {
                                local.sourceDevice
                            },
                        )
                        knownHostDao.upsert(updated)
                    }
                    SshEntityTypes.SNIPPET -> {
                        val local = snapshot.snippets[uuid] ?: return
                        snippetDao.upsert(local.copy(sync = sync))
                    }
                    SshEntityTypes.FORWARD_RULE -> {
                        val local = snapshot.forwardRules[uuid] ?: return
                        val base = local.copy(sync = sync)
                        forwardDao.upsert(applyForwardLocalRules(base, local, report))
                    }
                }
            }
            RecordMode.Skip -> Unit
        }
    }

    private fun hostFieldsChanged(old: SshHostEntity, new: SshHostEntity): Boolean {
        return old.address != new.address ||
            old.port != new.port ||
            old.route != new.route ||
            old.nodeName != new.nodeName ||
            old.nodeServer != new.nodeServer ||
            old.nodePort != new.nodePort ||
            old.authMethod != new.authMethod ||
            old.keyUuid != new.keyUuid ||
            old.tmuxSession != new.tmuxSession ||
            old.username != new.username
    }

    private enum class SecretPolicy { APPLY, FILL_ONLY, DISCARD }

    private fun applyHostLocalRules(
        base: SshHostEntity,
        incomingWire: WireRecord?,
        localBefore: SshHostEntity?,
        report: SyncMergeReport,
        secretPolicy: SecretPolicy,
    ): SshHostEntity {
        val localEffSync = localBefore?.passwordSyncEffective ?: 0
        val localEffOsc52 = localBefore?.osc52Effective ?: 0
        val effSync = if (base.passwordSync == 1) localEffSync else 0
        val effOsc52 = if (base.osc52Enabled == 1) localEffOsc52 else 0

        val incomingSecretRev = incomingWire?.fields?.get("secret_rev") as? String
        val incomingSecretPresent = incomingWire?.fields?.containsKey("password") == true
        val incomingSecret = incomingWire?.fields?.get("password") as? String
        val resultRev = base.secretRev
        var ciphertext: ByteArray? = localBefore?.passwordCiphertext ?: base.passwordCiphertext
        var secretRevLocal: String? = localBefore?.secretRevLocal ?: base.secretRevLocal

        if (incomingSecretPresent && incomingSecretRev == null) {
            // Secret carried with a null secret_rev is an inconsistent package.
            report.secretRejectedNullRev++
            if (resultRev == null) {
                ciphertext = null
                secretRevLocal = null
            }
        } else if (resultRev == null) {
            ciphertext = null
            secretRevLocal = null
            if (incomingSecretPresent) report.secretDiscarded++
        } else if (incomingSecretPresent) {
            when (secretPolicy) {
                SecretPolicy.DISCARD -> {
                    report.secretDiscarded++
                }
                SecretPolicy.APPLY, SecretPolicy.FILL_ONLY -> {
                    if (incomingSecretRev == resultRev) {
                        if (localBefore != null && localBefore.passwordCiphertext != null &&
                            localBefore.secretRevLocal == resultRev
                        ) {
                            ciphertext = localBefore.passwordCiphertext
                            secretRevLocal = resultRev
                        } else if (incomingSecret != null) {
                            ciphertext = cipher.wrap(incomingSecret.toByteArray(Charsets.UTF_8))
                            secretRevLocal = resultRev
                            if (secretPolicy == SecretPolicy.FILL_ONLY) {
                                report.secretFilled++
                            } else {
                                report.secretApplied++
                            }
                        }
                    } else {
                        report.secretDiscarded++
                    }
                }
            }
        } else {
            if (localBefore != null && localBefore.passwordCiphertext != null &&
                localBefore.secretRevLocal != resultRev
            ) {
                report.messageCodes += "secret_version_mismatch_kept"
            }
        }

        if (base.passwordSync == 1 && effSync == 0 &&
            (localBefore == null || localBefore.passwordSync != 1 || localBefore.passwordSyncEffective == 0)
        ) {
            if (report.securityPending.none { it.entityType == SshEntityTypes.HOST && it.uuid == base.uuid && it.field == "password_sync" }) {
                report.securityPending += SecurityPending(SshEntityTypes.HOST, base.uuid, "password_sync")
            }
        }
        if (base.osc52Enabled == 1 && effOsc52 == 0 &&
            (localBefore == null || localBefore.osc52Enabled != 1 || localBefore.osc52Effective == 0)
        ) {
            if (report.securityPending.none { it.entityType == SshEntityTypes.HOST && it.uuid == base.uuid && it.field == "osc52_enabled" }) {
                report.securityPending += SecurityPending(SshEntityTypes.HOST, base.uuid, "osc52_enabled")
            }
        }
        return base.copy(
            passwordCiphertext = ciphertext,
            secretRevLocal = secretRevLocal,
            passwordSyncEffective = effSync,
            osc52Effective = effOsc52,
        )
    }

    private fun applyKeyLocalRules(
        base: SshKeyEntity,
        incomingWire: WireRecord?,
        localBefore: SshKeyEntity?,
        report: SyncMergeReport,
        secretPolicy: SecretPolicy,
    ): SshKeyEntity {
        val localEff = localBefore?.syncOptInEffective ?: 0
        val eff = if (base.syncOptIn == 1) localEff else 0
        val incomingSecretRev = incomingWire?.fields?.get("secret_rev") as? String
        val incomingSecretPresent = incomingWire?.fields?.containsKey("private_key") == true
        val incomingSecret = incomingWire?.fields?.get("private_key") as? String
        val resultRev = base.secretRev
        var ciphertext: ByteArray? = localBefore?.privateCiphertext ?: base.privateCiphertext
        var secretRevLocal: String? = localBefore?.secretRevLocal ?: base.secretRevLocal

        if (incomingSecretPresent && incomingSecretRev == null) {
            report.secretRejectedNullRev++
            if (resultRev == null) {
                ciphertext = null
                secretRevLocal = null
            }
        } else if (resultRev == null) {
            ciphertext = null
            secretRevLocal = null
            if (incomingSecretPresent) report.secretDiscarded++
        } else if (incomingSecretPresent) {
            when (secretPolicy) {
                SecretPolicy.DISCARD -> {
                    report.secretDiscarded++
                }
                SecretPolicy.APPLY, SecretPolicy.FILL_ONLY -> {
                    if (incomingSecretRev == resultRev) {
                        if (localBefore != null && localBefore.privateCiphertext != null &&
                            localBefore.secretRevLocal == resultRev
                        ) {
                            ciphertext = localBefore.privateCiphertext
                            secretRevLocal = resultRev
                        } else if (incomingSecret != null) {
                            val plain = decodeIncomingPrivateKey(incomingSecret, base.privateEncrypted)
                            if (plain == null) {
                                report.secretRejectedNullRev++
                            } else {
                                ciphertext = keyCipher.wrap(base.uuid, plain, KeyAuthMode.NONE)
                                secretRevLocal = resultRev
                                if (secretPolicy == SecretPolicy.FILL_ONLY) {
                                    report.secretFilled++
                                } else {
                                    report.secretApplied++
                                }
                            }
                        }
                    } else {
                        report.secretDiscarded++
                    }
                }
            }
        } else {
            if (localBefore != null && localBefore.privateCiphertext != null &&
                localBefore.secretRevLocal != resultRev
            ) {
                report.messageCodes += "secret_version_mismatch_kept"
            }
        }
        if (base.syncOptIn == 1 && eff == 0 &&
            (localBefore == null || localBefore.syncOptIn != 1 || localBefore.syncOptInEffective == 0)
        ) {
            if (report.securityPending.none { it.entityType == SshEntityTypes.KEY && it.uuid == base.uuid && it.field == "sync_opt_in" }) {
                report.securityPending += SecurityPending(SshEntityTypes.KEY, base.uuid, "sync_opt_in")
            }
        }
        return base.copy(
            privateCiphertext = ciphertext,
            secretRevLocal = secretRevLocal,
            syncOptInEffective = eff,
        )
    }

    private fun applyForwardLocalRules(
        base: SshForwardRuleEntity,
        localBefore: SshForwardRuleEntity?,
        report: SyncMergeReport,
    ): SshForwardRuleEntity {
        val localEff = localBefore?.bindLanEffective ?: 0
        val eff = if (base.bindLan == 1) localEff else 0
        if (base.bindLan == 1 && eff == 0 &&
            (localBefore == null || localBefore.bindLan != 1 || localBefore.bindLanEffective == 0)
        ) {
            if (report.securityPending.none {
                    it.entityType == SshEntityTypes.FORWARD_RULE &&
                        it.uuid == base.uuid &&
                        it.field == "bind_lan"
                }
            ) {
                report.securityPending += SecurityPending(SshEntityTypes.FORWARD_RULE, base.uuid, "bind_lan")
            }
        }
        return base.copy(bindLanEffective = eff)
    }

    private fun decodeIncomingPrivateKey(text: String, privateEncrypted: Int): ByteArray? {
        return try {
            if (privateEncrypted == 1) {
                java.util.Base64.getDecoder().decode(text)
            } else if (text.contains("-----BEGIN ")) {
                text.toByteArray(Charsets.UTF_8)
            } else {
                java.util.Base64.getDecoder().decode(text)
            }
        } catch (e: Exception) {
            null
        }
    }

    private suspend fun mergeDevices(
        snapshot: LocalSnapshot,
        incomingDevices: List<WireDevice>,
        self: SshDeviceEntity,
        state: SshSyncStateEntity,
        now: Long,
    ) {
        val existingById = snapshot.devices.associateBy { it.deviceId }.toMutableMap()
        // Self always keeps is_self=1, name and ack_rev = webdav_head_rev.
        val currentSelf = existingById[self.deviceId] ?: self
        existingById[self.deviceId] = currentSelf.copy(
            isSelf = 1,
            lastSeenAt = maxOf(currentSelf.lastSeenAt, now),
            ackRev = state.webdavHeadRev,
        )
        for (inc in incomingDevices) {
            if (inc.deviceId.isEmpty()) continue
            val existing = existingById[inc.deviceId]
            if (inc.deviceId == self.deviceId) {
                val cur = existingById.getValue(self.deviceId)
                existingById[self.deviceId] = cur.copy(
                    firstSeenAt = minOf(cur.firstSeenAt, inc.firstSeenAt),
                    lastSeenAt = maxOf(cur.lastSeenAt, inc.lastSeenAt, now),
                    ackRev = state.webdavHeadRev,
                    revokedAt = cur.revokedAt ?: inc.revokedAt,
                )
            } else if (existing == null) {
                existingById[inc.deviceId] = SshDeviceEntity(
                    deviceId = inc.deviceId,
                    name = inc.name.ifBlank { "Android" },
                    firstSeenAt = inc.firstSeenAt,
                    lastSeenAt = inc.lastSeenAt,
                    isSelf = 0,
                    ackRev = inc.ackRev,
                    revokedAt = inc.revokedAt,
                )
            } else {
                existingById[inc.deviceId] = existing.copy(
                    name = inc.name.ifBlank { existing.name },
                    firstSeenAt = minOf(existing.firstSeenAt, inc.firstSeenAt),
                    lastSeenAt = maxOf(existing.lastSeenAt, inc.lastSeenAt),
                    ackRev = maxOf(existing.ackRev, inc.ackRev),
                    revokedAt = existing.revokedAt ?: inc.revokedAt,
                )
            }
        }
        for (device in existingById.values) deviceDao.upsert(device)
    }

    private suspend fun computeReferenceStats(report: SyncMergeReport) {
        val groups = groupDao.getAll().map { it.uuid }.toSet()
        val hosts = hostDao.getAll()
        val hostIds = hosts.map { it.uuid }.toSet()
        val keys = keyDao.getAll().map { it.uuid }.toSet()
        val snippets = snippetDao.getAll()
        report.danglingSnippets = snippets.count {
            it.scope == "host" && (it.hostUuid == null || it.hostUuid !in hostIds)
        }
        report.danglingHostsGroup = hosts.count {
            it.groupUuid != null && it.groupUuid !in groups
        }
        report.danglingHostsKey = hosts.count {
            it.keyUuid != null && it.keyUuid !in keys
        }
        val tripleGroups = hosts.groupBy {
            Triple(it.address.trim().lowercase(Locale.ROOT), it.port, it.username.trim())
        }.values.filter { it.size > 1 }
        report.duplicateHostTripleGroups.clear()
        for (group in tripleGroups) {
            report.duplicateHostTripleGroups += group.map { it.uuid }.sorted()
        }
        report.directHostCount = hosts.count { it.route == "direct" }
    }

    // ------------------------------------------------------------ revocation

    /**
     * Revokes a device: rotates VMK + forces a new sync passphrase + new
     * recovery key. WebDAV password change is a UI checklist item; when WebDAV
     * is configured and not acknowledged the operation is reported incomplete
     * without silently claiming success.
     */
    suspend fun revokeDevice(
        deviceId: String,
        newPassphrase: String,
        oldPassphrase: String? = null,
        webdavConfigured: Boolean = false,
        webdavAcknowledged: Boolean = false,
        biometricCipher: Cipher? = null,
        now: Long = clock(),
    ): RevokeOutcome {
        val state = stateDao.get() ?: error("ssh sync state seed missing")
        if (state.wrappedVmkPassphrase == null) {
            return RevokeOutcome(false, null, "not_configured", deviceId)
        }
        if (newPassphrase.length < SshSyncKeyManager.MIN_PASSPHRASE_LEN) {
            return RevokeOutcome(false, null, "passphrase_too_short", deviceId)
        }
        if (webdavConfigured && !webdavAcknowledged) {
            return RevokeOutcome(false, null, "webdav_password_not_confirmed", deviceId)
        }
        val rotation = keyManager.rotateVmk(
            newPassphrase = newPassphrase,
            oldPassphrase = oldPassphrase,
            biometricCipher = biometricCipher,
            now = now,
        )
        db.withTransaction {
            val latest = stateDao.get() ?: error("ssh sync state seed missing")
            stateDao.upsert(latest.copy(pendingUpload = 1))
            val target = deviceDao.getByDeviceId(deviceId)
            if (target != null) {
                deviceDao.upsert(target.copy(revokedAt = now))
            }
        }
        return RevokeOutcome(
            rotated = true,
            newRecoveryKeyText = rotation.recoveryKeyText,
            incompleteReason = null,
            revokedDeviceId = deviceId,
        )
    }

    // ------------------------------------------------------------ misc APIs

    suspend fun renameSelfDevice(newName: String) {
        val name = newName.trim()
        if (name.isEmpty()) return
        val self = deviceDao.getSelf() ?: return
        deviceDao.rename(self.deviceId, name)
    }

    suspend fun setSubscriptionSyncEnabled(enabled: Boolean, now: Long = clock()) {
        db.withTransaction {
            val state = stateDao.get() ?: error("ssh sync state seed missing")
            stateDao.upsert(state.copy(subscriptionSyncEnabled = if (enabled) 1 else 0))
        }
        if (enabled) {
            materializeLocal(now)
        }
    }

    suspend fun devices(): List<SshDeviceEntity> = deviceDao.getAll()
}
