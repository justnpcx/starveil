package com.justnpcx.starveil.feature.ssh.sync

import androidx.room.withTransaction
import com.justnpcx.starveil.core.model.SshDialContract
import com.justnpcx.starveil.core.model.SshProxyContract
import com.justnpcx.starveil.core.model.SshProxyState
import com.justnpcx.starveil.core.model.json.Json
import com.justnpcx.starveil.feature.ssh.crypto.SecretCipher
import com.justnpcx.starveil.feature.ssh.data.SshDatabase
import com.justnpcx.starveil.feature.ssh.data.SshDeviceEntity
import com.justnpcx.starveil.feature.ssh.data.SshStore
import com.justnpcx.starveil.feature.ssh.data.SshSyncStateEntity
import com.justnpcx.starveil.feature.ssh.data.SshWebdavConfigEntity
import java.util.UUID
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface WebdavTestOutcome {
    data class Success(val route: WebdavRoute) : WebdavTestOutcome
    data class Failure(
        val code: WebdavErrorCode,
        val route: WebdavRoute? = null,
        val blockReason: WebdavBlockReason? = null,
        val detail: String? = null,
    ) : WebdavTestOutcome
}

sealed interface WebdavSyncOutcome {
    data class Synced(
        val route: WebdavRoute,
        val uploadedRev: Int? = null,
        val mergedRev: Int? = null,
        val mergeReport: SyncMergeReport? = null,
        val exportReport: SyncExportReport? = null,
        val conflictMerged: Boolean = false,
    ) : WebdavSyncOutcome

    data class Paused(
        val headRev: Int,
        val headHash: String,
        val reason: String,
        val route: WebdavRoute,
    ) : WebdavSyncOutcome

    data class NeedsDecision(
        val token: String,
        val conflicts: List<SyncConflict>,
        val report: SyncMergeReport,
        val route: WebdavRoute,
    ) : WebdavSyncOutcome

    data class NeedsPassphrase(
        val reason: PassphraseReason,
        val route: WebdavRoute,
    ) : WebdavSyncOutcome

    data class Failed(
        val code: WebdavErrorCode,
        val route: WebdavRoute? = null,
        val blockReason: WebdavBlockReason? = null,
        val detail: String? = null,
    ) : WebdavSyncOutcome

    data class Cancelled(val route: WebdavRoute) : WebdavSyncOutcome
    data object NotConfigured : WebdavSyncOutcome
    data object NeedsSetup : WebdavSyncOutcome
    data object Locked : WebdavSyncOutcome
}

/**
 * WebDAV P1 sync engine (task book G segment).
 *
 * Immutable objects + head pointer under `starveil-sync/v1/`; strict-TLS
 * transport; KS-matrix routing; persisted paused state machine; ETag/If-Match
 * with re-read/post-write fallback; inflight reconciliation; 5-version
 * retention and manual clear-all; revocation linkage.
 */
class WebdavSyncService(
    private val db: SshDatabase,
    private val store: SshStore,
    private val syncService: SshSyncService,
    private val keyManager: SshSyncKeyManager,
    private val cipher: SecretCipher,
    private val proxy: SshProxyContract,
    private val dial: SshDialContract,
    private val transport: WebdavTransport,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val fault: ((String) -> Unit)? = null,
) {
    private val stateDao = db.syncStateDao()
    private val deviceDao = db.deviceDao()
    private val webdavDao = db.webdavDao()
    private val mutex = Mutex()

    @Volatile
    private var lastRoute: WebdavRoute? = null

    // -------------------------------------------------------------- config

    suspend fun config(): SshWebdavConfigEntity? = webdavDao.get()

    suspend fun saveConfig(
        url: String,
        username: String,
        password: String?,
        autoSync: Boolean? = null,
    ): Result<Unit> = runCatching {
        val parsed = WebdavUrls.validate(url)
        val name = username.trim()
        if (name.isEmpty()) throw WebdavException(WebdavErrorCode.INVALID_URL, "username")
        val existing = webdavDao.get()
        val passwordProvided = !password.isNullOrEmpty()
        val wrapped: ByteArray? = if (passwordProvided) {
            val bytes = password!!.toByteArray(Charsets.UTF_8)
            try {
                cipher.wrap(bytes)
            } finally {
                bytes.fill(0)
            }
        } else {
            existing?.passwordCiphertext
                ?: throw WebdavException(WebdavErrorCode.INVALID_URL, "password")
        }
        val normalizedUrl = parsed.baseUrl()
        val configChanged = existing?.url != normalizedUrl ||
            existing?.username != name ||
            passwordProvided
        val row = SshWebdavConfigEntity(
            id = 1,
            url = normalizedUrl,
            username = name,
            passwordCiphertext = wrapped,
            autoSync = autoSync?.let { if (it) 1 else 0 } ?: existing?.autoSync ?: 0,
            lastSyncAt = existing?.lastSyncAt,
            lastResult = if (configChanged) null else existing?.lastResult,
        )
        db.withTransaction { webdavDao.upsert(row) }
    }

    suspend fun setAutoSync(enabled: Boolean): Result<Unit> = runCatching {
        db.withTransaction {
            val existing = webdavDao.get()
                ?: throw WebdavException(WebdavErrorCode.NOT_CONFIGURED)
            webdavDao.upsert(existing.copy(autoSync = if (enabled) 1 else 0))
        }
    }

    internal suspend fun connectionConfig(): WebdavConnectionConfig {
        val row = webdavDao.get() ?: throw WebdavException(WebdavErrorCode.NOT_CONFIGURED)
        val rawUrl = row.url ?: throw WebdavException(WebdavErrorCode.NOT_CONFIGURED)
        val username = row.username?.trim().orEmpty()
        if (username.isEmpty()) throw WebdavException(WebdavErrorCode.NOT_CONFIGURED)
        val ciphertext = row.passwordCiphertext
            ?: throw WebdavException(WebdavErrorCode.NOT_CONFIGURED)
        val parsed = WebdavUrls.validate(rawUrl)
        val plain = try {
            cipher.unwrap(ciphertext)
        } catch (e: Exception) {
            throw WebdavException(WebdavErrorCode.STORAGE, "password_unwrap", e)
        }
        val password = String(plain, Charsets.UTF_8)
        plain.fill(0)
        return WebdavConnectionConfig(parsed, username, password)
    }

    internal fun decideRoute(): WebdavRoute {
        val ks = proxy.ksMode.value
        val running = proxy.proxyState.value == SshProxyState.Running
        val endpoint = if (running) dial.sshInEndpoint() else null
        return WebdavRouter.decide(ks, running, endpoint)
    }

    /** Current KS-matrix route preview for the Sync page status row. */
    fun previewRoute(): WebdavRoute = decideRoute()

    private suspend fun recordResult(result: String?, now: Long) {
        db.withTransaction {
            val existing = webdavDao.get() ?: return@withTransaction
            webdavDao.upsert(existing.copy(lastSyncAt = now, lastResult = result))
        }
    }

    private fun blockedFailure(route: WebdavRoute.Blocked, routeForOutcome: WebdavRoute? = route): WebdavSyncOutcome.Failed =
        WebdavSyncOutcome.Failed(
            code = WebdavErrorCode.BLOCKED,
            route = routeForOutcome,
            blockReason = route.reason,
            detail = route.reason.wire,
        )

    // ------------------------------------------------------- test connection

    suspend fun testConnection(now: Long = clock()): WebdavTestOutcome = mutex.withLock {
        val config = try {
            connectionConfig()
        } catch (e: WebdavException) {
            return@withLock WebdavTestOutcome.Failure(e.code, detail = e.detail)
        }
        testConnectionInternal(config)
    }

    /**
     * Tests a WebDAV URL/username/password without saving it (used by the
     * new-device pairing guide: credentials must pass before pairing continues).
     */
    suspend fun testConnectionWith(
        url: String,
        username: String,
        password: String,
    ): WebdavTestOutcome = mutex.withLock {
        val parsed = try {
            WebdavUrls.validate(url)
        } catch (e: WebdavException) {
            return@withLock WebdavTestOutcome.Failure(e.code, detail = e.detail)
        }
        val name = username.trim()
        if (name.isEmpty()) {
            return@withLock WebdavTestOutcome.Failure(WebdavErrorCode.INVALID_URL, detail = "username")
        }
        testConnectionInternal(WebdavConnectionConfig(parsed, name, password))
    }

    private suspend fun testConnectionInternal(config: WebdavConnectionConfig): WebdavTestOutcome {
        val route = decideRoute()
        if (route is WebdavRoute.Blocked) {
            return WebdavTestOutcome.Failure(
                WebdavErrorCode.BLOCKED,
                route = route,
                blockReason = route.reason,
                detail = route.reason.wire,
            )
        }
        try {
            val options = transport.execute(
                config,
                route,
                WebdavRequest("OPTIONS", "", mapOf("Depth" to "0")),
            )
            if (options.status in 200..299 || options.status == 207) {
                return WebdavTestOutcome.Success(route)
            }
            if (options.status == 405 || options.status == 501 || options.status == 404) {
                // Some servers do not answer OPTIONS on the base path; a GET of
                // head.json (200 or 404) proves reachability + auth + TLS.
                val head = transport.execute(
                    config,
                    route,
                    WebdavRequest("GET", WebdavHead.HEAD_FILE),
                )
                if (head.status in 200..299 || head.status == 404) {
                    return WebdavTestOutcome.Success(route)
                }
                return WebdavTestOutcome.Failure(
                    WebdavErrorCode.HTTP_ERROR,
                    route = route,
                    detail = head.status.toString(),
                )
            }
            return WebdavTestOutcome.Failure(
                WebdavErrorCode.HTTP_ERROR,
                route = route,
                detail = options.status.toString(),
            )
        } catch (e: WebdavException) {
            return WebdavTestOutcome.Failure(e.code, route = route, detail = e.detail)
        }
    }

    /**
     * New-device pairing completion: adopts the VMK delivered by the sealed
     * box together with the head envelope's slots, then pulls the current
     * head (records + devices) through the normal sync path.
     */
    suspend fun completePairing(
        vmk: ByteArray,
        now: Long = clock(),
    ): WebdavSyncOutcome = mutex.withLock {
        if (vmk.size != SshEnvelope.VMK_LEN) {
            return@withLock WebdavSyncOutcome.Failed(WebdavErrorCode.STORAGE, detail = "invalid_vmk")
        }
        val config = try {
            connectionConfig()
        } catch (e: WebdavException) {
            return@withLock WebdavSyncOutcome.Failed(e.code, detail = e.detail)
        }
        val state = stateDao.get() ?: error("ssh sync state seed missing")
        if (state.wrappedVmkPassphrase != null) {
            return@withLock WebdavSyncOutcome.Failed(WebdavErrorCode.STORAGE, detail = "already_configured")
        }
        val route = decideRoute()
        if (route is WebdavRoute.Blocked) {
            return@withLock blockedFailure(route)
        }
        try {
            val headRead = readHeadDetailed(config, route)
            val head = headRead.head
                ?: return@withLock WebdavSyncOutcome.Failed(
                    WebdavErrorCode.INVALID_HEAD,
                    route = route,
                    detail = "head_mismatch",
                )
            val bytes = try {
                downloadValidatedObject(config, route, head)
            } catch (e: ObjectMissingException) {
                return@withLock WebdavSyncOutcome.Failed(WebdavErrorCode.OBJECT_MISSING, route = route)
            } catch (e: HeadValidationException) {
                return@withLock WebdavSyncOutcome.Failed(
                    WebdavErrorCode.INVALID_HEAD,
                    route = route,
                    detail = e.reason,
                )
            }
            val parsed = try {
                SshEnvelope.parse(bytes)
            } catch (e: Exception) {
                return@withLock WebdavSyncOutcome.Failed(
                    WebdavErrorCode.INVALID_HEAD,
                    route = route,
                    detail = "envelope",
                )
            }
            val plain = try {
                SshEnvelope.openPayload(parsed, vmk, SshEnvelope.BcChaCha20Poly1305)
            } catch (e: Exception) {
                return@withLock WebdavSyncOutcome.Failed(
                    WebdavErrorCode.INVALID_HEAD,
                    route = route,
                    detail = "vmk_mismatch",
                )
            }
            plain.fill(0)
            keyManager.adoptPairedVmk(vmk, parsed.header, now)
            syncInternal(now, forcePullCurrentHead = false)
        } catch (e: WebdavException) {
            WebdavSyncOutcome.Failed(e.code, route = route, detail = e.detail)
        }
    }

    // --------------------------------------------------------------- sync

    suspend fun syncNow(
        now: Long = clock(),
        forcePullCurrentHead: Boolean = false,
    ): WebdavSyncOutcome = mutex.withLock {
        syncInternal(now, forcePullCurrentHead)
    }

    private suspend fun syncInternal(now: Long, forcePullCurrentHead: Boolean): WebdavSyncOutcome {
        val state = stateDao.get() ?: error("ssh sync state seed missing")
        val config = try {
            connectionConfig()
        } catch (e: WebdavException) {
            return WebdavSyncOutcome.Failed(e.code, detail = e.detail)
        }
        if (state.wrappedVmkPassphrase == null) return WebdavSyncOutcome.NeedsSetup
        if (!keyManager.isUnlocked()) return WebdavSyncOutcome.Locked
        val route = decideRoute()
        if (route is WebdavRoute.Blocked) {
            recordResult(WebdavResultStrings.failed(WebdavErrorCode.BLOCKED, route, route.reason.wire), now)
            return blockedFailure(route)
        }
        lastRoute = route
        return try {
            runEngine(config, route, now, forcePullCurrentHead)
        } catch (e: WebdavException) {
            recordResult(WebdavResultStrings.failed(e.code, route, e.detail), now)
            WebdavSyncOutcome.Failed(e.code, route = route, detail = e.detail)
        } catch (e: SshSyncRejectedException) {
            recordResult(WebdavResultStrings.failed(WebdavErrorCode.STORAGE, route, e.code.wire), now)
            WebdavSyncOutcome.Failed(WebdavErrorCode.STORAGE, route = route, detail = e.code.wire)
        }
    }

    private data class HeadDetailed(
        val raw: ByteArray?,
        val head: WebdavHead?,
        val etag: String?,
    ) {
        val absent: Boolean get() = raw == null
    }

    private suspend fun readHeadDetailed(
        config: WebdavConnectionConfig,
        route: WebdavRoute,
    ): HeadDetailed {
        val resp = transport.execute(config, route, WebdavRequest("GET", WebdavHead.HEAD_FILE))
        return when {
            resp.status == 404 -> HeadDetailed(null, null, null)
            resp.status in 200..299 -> HeadDetailed(resp.body, WebdavHead.parse(resp.body), resp.etag)
            else -> throw WebdavException(WebdavErrorCode.HTTP_ERROR, "head_${resp.status}")
        }
    }

    private fun lenientSnapshot(raw: ByteArray): Pair<Int, String> {
        val text = runCatching { String(raw, Charsets.UTF_8) }.getOrDefault("")
        val map = runCatching { Json.parseObject(text) }.getOrNull()
        val rev = when (val value = map?.get("rev")) {
            is Int -> value
            is Long -> value.toInt()
            is Double -> value.toInt()
            else -> 0
        }.coerceAtLeast(0)
        val hash = (map?.get("object_hash") as? String)
            ?.takeIf { WebdavHead.HEX64.matches(it) }
            ?: webdavSha256Hex(raw)
        return rev to hash
    }

    private fun snapshotOf(read: HeadDetailed): Pair<Int, String>? {
        val head = read.head
        if (head != null) return head.rev to head.objectHash
        val raw = read.raw ?: return null
        return lenientSnapshot(raw)
    }

    private class ObjectMissingException : Exception()
    private class HeadValidationException(val reason: String) : Exception(reason)

    private suspend fun downloadValidatedObject(
        config: WebdavConnectionConfig,
        route: WebdavRoute,
        head: WebdavHead,
    ): ByteArray {
        val resp = transport.execute(
            config,
            route,
            WebdavRequest("GET", WebdavHead.objectPath(head.rev, head.objectHash)),
        )
        if (resp.status == 404) throw ObjectMissingException()
        if (resp.status !in 200..299) {
            throw WebdavException(WebdavErrorCode.HTTP_ERROR, "object_${resp.status}")
        }
        val bytes = resp.body
        if (webdavSha256Hex(bytes) != head.objectHash) {
            throw HeadValidationException("object_hash")
        }
        val parsed = try {
            SshEnvelope.parse(bytes)
        } catch (e: Exception) {
            throw HeadValidationException("envelope")
        }
        val headerDevice = try {
            UUID.fromString(head.deviceId)
        } catch (e: Exception) {
            throw HeadValidationException("head_device")
        }
        if (parsed.header.rev != head.rev.toLong() || parsed.header.deviceId != headerDevice) {
            throw HeadValidationException("envelope_head_mismatch")
        }
        return bytes
    }

    private suspend fun objectExists(
        config: WebdavConnectionConfig,
        route: WebdavRoute,
        head: WebdavHead,
    ): Boolean {
        val resp = transport.execute(
            config,
            route,
            WebdavRequest("HEAD", WebdavHead.objectPath(head.rev, head.objectHash)),
        )
        return when {
            resp.status in 200..299 -> true
            resp.status == 404 -> false
            resp.status == 405 || resp.status == 501 -> true
            else -> throw WebdavException(WebdavErrorCode.HTTP_ERROR, "object_head_${resp.status}")
        }
    }

    private suspend fun runEngine(
        config: WebdavConnectionConfig,
        route: WebdavRoute,
        now: Long,
        forcePullCurrentHead: Boolean,
    ): WebdavSyncOutcome {
        var state = stateDao.get() ?: error("ssh sync state seed missing")
        val headRead = readHeadDetailed(config, route)
        val inflightHash = state.inflightObjectHash
        if (state.inflightRev != null || inflightHash != null) {
            val head = headRead.head
            when {
                headRead.absent -> {
                    syncService.clearInflight()
                    state = stateDao.get()!!
                }
                head != null && inflightHash != null && head.objectHash == inflightHash -> {
                    syncService.confirmInflightPublish(now)
                    state = stateDao.get()!!
                }
                head == null -> {
                    // Invalid head: classification will enter paused; clear inflight.
                    syncService.clearInflight()
                    state = stateDao.get()!!
                }
                else -> {
                    // Head is another value: keep inflight until classification
                    // decides; merge commits clear it, pause paths clear it.
                }
            }
        }
        return classifyAndAct(config, route, state, headRead, now, forcePullCurrentHead)
    }

    private suspend fun classifyAndAct(
        config: WebdavConnectionConfig,
        route: WebdavRoute,
        state: SshSyncStateEntity,
        headRead: HeadDetailed,
        now: Long,
        forcePullCurrentHead: Boolean,
    ): WebdavSyncOutcome {
        if (state.pausedHeadRev != null || state.pausedHeadHash != null) {
            return classifyPaused(config, route, state, headRead, now, forcePullCurrentHead)
        }
        if (headRead.absent) {
            return uploadAndReport(
                config = config,
                route = route,
                state = state,
                parentHash = null,
                readHeadRev = 0,
                now = now,
                forced = false,
            )
        }
        val head = headRead.head
        if (head == null) {
            val snap = lenientSnapshot(headRead.raw!!)
            return enterPaused(route, state, snap.first, snap.second, "head_mismatch", headRead, now)
        }
        val lastHash = state.lastHeadHash
        val webdavRev = state.webdavHeadRev
        return when {
            head.rev > webdavRev -> pullMergeAndContinue(
                config, route, state, head, now, forcePullCurrentHead,
            )

            head.rev == webdavRev && head.objectHash == lastHash -> {
                when {
                    forcePullCurrentHead -> forceRepullAndContinue(config, route, state, head, now)
                    state.pendingUpload == 1 -> uploadAndReport(
                        config = config,
                        route = route,
                        state = state,
                        parentHash = head.objectHash,
                        readHeadRev = head.rev,
                        now = now,
                        forced = false,
                    )
                    else -> {
                        clearStaleInflight(state, head)
                        recordResult(WebdavResultStrings.ok(route), now)
                        WebdavSyncOutcome.Synced(route)
                    }
                }
            }

            head.objectHash == lastHash && head.rev <= webdavRev && state.pendingUpload == 1 -> uploadAndReport(
                config = config,
                route = route,
                state = state,
                parentHash = head.objectHash,
                readHeadRev = head.rev,
                now = now,
                forced = false,
            )

            else -> {
                val reason = pausedReasonFor(config, route, head, state)
                enterPaused(route, state, head.rev, head.objectHash, reason, headRead, now)
            }
        }
    }

    private suspend fun classifyPaused(
        config: WebdavConnectionConfig,
        route: WebdavRoute,
        state: SshSyncStateEntity,
        headRead: HeadDetailed,
        now: Long,
        forcePullCurrentHead: Boolean,
    ): WebdavSyncOutcome {
        val pausedRev = state.pausedHeadRev ?: 0
        val pausedHash = state.pausedHeadHash ?: ""
        val pausedReason = state.pausedReason ?: "head_mismatch"
        if (headRead.absent) {
            recordResult(WebdavResultStrings.paused(pausedReason, route), now)
            return WebdavSyncOutcome.Paused(pausedRev, pausedHash, pausedReason, route)
        }
        val head = headRead.head
        if (head == null) {
            val snap = lenientSnapshot(headRead.raw!!)
            if (snap.first == pausedRev && snap.second == pausedHash) {
                clearStaleInflightRaw(state, snap.second)
                recordResult(WebdavResultStrings.paused(pausedReason, route), now)
                return WebdavSyncOutcome.Paused(pausedRev, pausedHash, pausedReason, route)
            }
            return enterPaused(route, state, snap.first, snap.second, "head_mismatch", headRead, now)
        }
        if (head.rev > state.webdavHeadRev) {
            return pullMergeAndContinue(config, route, state, head, now, forcePullCurrentHead)
        }
        if (head.rev == state.webdavHeadRev && head.objectHash == state.lastHeadHash) {
            syncService.clearPaused()
            val updated = stateDao.get()!!
            return when {
                forcePullCurrentHead -> forceRepullAndContinue(config, route, updated, head, now)
                updated.pendingUpload == 1 -> uploadAndReport(
                    config = config,
                    route = route,
                    state = updated,
                    parentHash = head.objectHash,
                    readHeadRev = head.rev,
                    now = now,
                    forced = false,
                )
                else -> {
                    clearStaleInflight(updated, head)
                    recordResult(WebdavResultStrings.ok(route), now)
                    WebdavSyncOutcome.Synced(route)
                }
            }
        }
        if (pausedRev == head.rev && pausedHash == head.objectHash) {
            clearStaleInflight(state, head)
            recordResult(WebdavResultStrings.paused(pausedReason, route), now)
            return WebdavSyncOutcome.Paused(head.rev, head.objectHash, pausedReason, route)
        }
        val reason = pausedReasonFor(config, route, head, state)
        return enterPaused(route, state, head.rev, head.objectHash, reason, headRead, now)
    }

    private suspend fun clearStaleInflight(state: SshSyncStateEntity, head: WebdavHead) {
        if (state.inflightObjectHash != null && state.inflightObjectHash != head.objectHash) {
            syncService.clearInflight()
        }
    }

    private suspend fun clearStaleInflightRaw(state: SshSyncStateEntity, headHash: String) {
        if (state.inflightObjectHash != null && state.inflightObjectHash != headHash) {
            syncService.clearInflight()
        }
    }

    private suspend fun pausedReasonFor(
        config: WebdavConnectionConfig,
        route: WebdavRoute,
        head: WebdavHead,
        state: SshSyncStateEntity,
    ): String {
        val exists = objectExists(config, route, head)
        return when {
            !exists -> "object_missing"
            head.rev < state.webdavHeadRev -> "rollback"
            else -> "fork"
        }
    }

    private suspend fun enterPaused(
        route: WebdavRoute,
        state: SshSyncStateEntity,
        rev: Int,
        hash: String,
        reason: String,
        headRead: HeadDetailed,
        now: Long,
    ): WebdavSyncOutcome.Paused {
        val same = state.pausedHeadRev == rev && state.pausedHeadHash == hash && state.pausedReason == reason
        if (!same) {
            syncService.markPaused(rev, hash, reason)
        }
        val currentHeadHash = headRead.head?.objectHash ?: hash
        if (state.inflightObjectHash != null && state.inflightObjectHash != currentHeadHash) {
            syncService.clearInflight()
        }
        recordResult(WebdavResultStrings.paused(reason, route), now)
        return WebdavSyncOutcome.Paused(rev, hash, reason, route)
    }

    // ------------------------------------------------------------- merge paths

    private sealed interface MergeResult {
        data class Completed(val report: SyncMergeReport, val conflictMerged: Boolean) : MergeResult
        data class NeedsDecision(
            val token: String,
            val conflicts: List<SyncConflict>,
            val report: SyncMergeReport,
        ) : MergeResult
        data class NeedsPassphrase(val reason: PassphraseReason) : MergeResult
        data class Cancelled(val report: SyncMergeReport) : MergeResult
        data class Paused(val reason: String, val headRev: Int, val headHash: String) : MergeResult
        data class Failed(val code: WebdavErrorCode, val detail: String? = null) : MergeResult
    }

    private suspend fun mergeHead(
        config: WebdavConnectionConfig,
        route: WebdavRoute,
        head: WebdavHead,
        commit: WebdavImportCommit,
        forceOldRev: Boolean,
        skipOldRevConfirm: Boolean,
        noSlotAdoption: Boolean,
        now: Long,
    ): MergeResult {
        val bytes = try {
            downloadValidatedObject(config, route, head)
        } catch (e: ObjectMissingException) {
            return MergeResult.Paused("object_missing", head.rev, head.objectHash)
        } catch (e: HeadValidationException) {
            return MergeResult.Paused("head_mismatch", head.rev, head.objectHash)
        }
        val outcome = syncService.importPackage(
            bytes = bytes,
            passphrase = null,
            newPassphrase = null,
            forceOldRev = forceOldRev,
            decisions = emptyMap(),
            biometricCipher = null,
            now = now,
            webdavCommit = commit,
            noSlotAdoption = noSlotAdoption,
            skipOldRevConfirm = skipOldRevConfirm,
        )
        return when (outcome) {
            is SyncImportOutcome.Completed -> MergeResult.Completed(
                outcome.report,
                outcome.report.conflictsResolved > 0,
            )
            is SyncImportOutcome.NeedsDecision -> MergeResult.NeedsDecision(
                outcome.token,
                outcome.conflicts,
                outcome.report,
            )
            is SyncImportOutcome.NeedsPassphrase -> MergeResult.NeedsPassphrase(outcome.reason)
            is SyncImportOutcome.Cancelled -> MergeResult.Cancelled(outcome.report)
            is SyncImportOutcome.NeedsOldRevConfirm -> MergeResult.Failed(
                WebdavErrorCode.STORAGE,
                "old_rev_confirm",
            )
            is SyncImportOutcome.Rejected -> when (outcome.code) {
                SyncRejectCode.INVALID_FORMAT.wire,
                SyncRejectCode.HEADER_PAYLOAD_MISMATCH.wire,
                SyncRejectCode.PACKAGE_TAMPERED.wire,
                SyncRejectCode.UPGRADE_REQUIRED.wire,
                SyncRejectCode.TOO_MANY_RECORDS.wire,
                -> MergeResult.Paused("head_mismatch", head.rev, head.objectHash)
                else -> MergeResult.Failed(WebdavErrorCode.STORAGE, outcome.code)
            }
        }
    }

    private suspend fun pullMergeAndContinue(
        config: WebdavConnectionConfig,
        route: WebdavRoute,
        state: SshSyncStateEntity,
        head: WebdavHead,
        now: Long,
        forcePullCurrentHead: Boolean,
    ): WebdavSyncOutcome {
        val merge = mergeHead(
            config = config,
            route = route,
            head = head,
            commit = WebdavImportCommit(
                headHash = head.objectHash,
                headRev = head.rev,
                advanceWebdavHeadRev = true,
                clearPaused = true,
                forcePendingUpload = false,
                clearInflight = true,
            ),
            forceOldRev = false,
            skipOldRevConfirm = true,
            noSlotAdoption = false,
            now = now,
        )
        return handleMergeResult(config, route, head, merge, now, forcedOldHead = false)
    }

    private suspend fun forceRepullAndContinue(
        config: WebdavConnectionConfig,
        route: WebdavRoute,
        state: SshSyncStateEntity,
        head: WebdavHead,
        now: Long,
    ): WebdavSyncOutcome {
        val merge = mergeHead(
            config = config,
            route = route,
            head = head,
            commit = WebdavImportCommit(
                headHash = head.objectHash,
                headRev = head.rev,
                advanceWebdavHeadRev = false,
                clearPaused = true,
                forcePendingUpload = false,
                clearInflight = true,
            ),
            forceOldRev = true,
            skipOldRevConfirm = true,
            noSlotAdoption = true,
            now = now,
        )
        return handleMergeResult(config, route, head, merge, now, forcedOldHead = false)
    }

    private suspend fun handleMergeResult(
        config: WebdavConnectionConfig,
        route: WebdavRoute,
        head: WebdavHead,
        merge: MergeResult,
        now: Long,
        forcedOldHead: Boolean,
    ): WebdavSyncOutcome {
        return when (merge) {
            is MergeResult.Completed -> {
                val updated = stateDao.get()!!
                val conflictMerged = merge.conflictMerged
                bestEffortRetention(config, route, now)
                if (forcedOldHead) {
                    recordResult(
                        WebdavResultStrings.ok(route, conflictMerged),
                        now,
                    )
                    WebdavSyncOutcome.Synced(
                        route = route,
                        mergedRev = head.rev,
                        mergeReport = merge.report,
                        conflictMerged = conflictMerged,
                    )
                } else if (updated.pendingUpload == 1) {
                    uploadAndReport(
                        config = config,
                        route = route,
                        state = updated,
                        parentHash = head.objectHash,
                        readHeadRev = head.rev,
                        now = now,
                        forced = false,
                        baseMergedRev = head.rev,
                        baseMergeReport = merge.report,
                        baseConflictMerged = conflictMerged,
                    )
                } else {
                    recordResult(WebdavResultStrings.ok(route, conflictMerged), now)
                    WebdavSyncOutcome.Synced(
                        route = route,
                        mergedRev = head.rev,
                        mergeReport = merge.report,
                        conflictMerged = conflictMerged,
                    )
                }
            }
            is MergeResult.NeedsDecision -> {
                recordResult(WebdavResultStrings.failed(WebdavErrorCode.CONFLICT, route), now)
                WebdavSyncOutcome.NeedsDecision(
                    merge.token,
                    merge.conflicts,
                    merge.report,
                    route,
                )
            }
            is MergeResult.NeedsPassphrase -> WebdavSyncOutcome.NeedsPassphrase(merge.reason, route)
            is MergeResult.Cancelled -> WebdavSyncOutcome.Cancelled(route)
            is MergeResult.Paused -> {
                val state = stateDao.get()!!
                enterPaused(
                    route = route,
                    state = state,
                    rev = merge.headRev,
                    hash = merge.headHash,
                    reason = merge.reason,
                    headRead = HeadDetailed(null, head, null),
                    now = now,
                )
            }
            is MergeResult.Failed -> {
                recordResult(WebdavResultStrings.failed(merge.code, route, merge.detail), now)
                WebdavSyncOutcome.Failed(merge.code, route = route, detail = merge.detail)
            }
        }
    }

    // -------------------------------------------------------------- publish

    private sealed interface PublishResult {
        data class Published(
            val rev: Int,
            val objectHash: String,
            val report: SyncExportReport,
            val conflictMerged: Boolean,
        ) : PublishResult

        data class Paused(val headRev: Int, val headHash: String, val reason: String) : PublishResult
        data class NeedsDecision(
            val token: String,
            val conflicts: List<SyncConflict>,
            val report: SyncMergeReport,
        ) : PublishResult
        data class NeedsPassphrase(val reason: PassphraseReason) : PublishResult
        data object Cancelled : PublishResult
        data class Failed(
            val code: WebdavErrorCode,
            val detail: String? = null,
            val keepInflight: Boolean = false,
        ) : PublishResult
    }

    private suspend fun uploadAndReport(
        config: WebdavConnectionConfig,
        route: WebdavRoute,
        state: SshSyncStateEntity,
        parentHash: String?,
        readHeadRev: Int,
        now: Long,
        forced: Boolean,
        baseMergedRev: Int? = null,
        baseMergeReport: SyncMergeReport? = null,
        baseConflictMerged: Boolean = false,
    ): WebdavSyncOutcome {
        val result = if (forced) {
            publishForced(config, route, readHeadRev, parentHash ?: "", now)
        } else {
            publishNormal(config, route, parentHash, readHeadRev, now)
        }
        return when (result) {
            is PublishResult.Published -> {
                val conflictMerged = baseConflictMerged || result.conflictMerged
                recordResult(WebdavResultStrings.ok(route, conflictMerged), now)
                bestEffortRetention(config, route, now)
                WebdavSyncOutcome.Synced(
                    route = route,
                    uploadedRev = result.rev,
                    mergedRev = baseMergedRev,
                    mergeReport = baseMergeReport,
                    exportReport = result.report,
                    conflictMerged = conflictMerged,
                )
            }
            is PublishResult.Paused -> {
                val latest = stateDao.get()!!
                enterPaused(
                    route = route,
                    state = latest,
                    rev = result.headRev,
                    hash = result.headHash,
                    reason = result.reason,
                    headRead = HeadDetailed(null, null, null),
                    now = now,
                )
            }
            is PublishResult.NeedsDecision -> {
                recordResult(WebdavResultStrings.failed(WebdavErrorCode.CONFLICT, route), now)
                WebdavSyncOutcome.NeedsDecision(
                    result.token,
                    result.conflicts,
                    result.report,
                    route,
                )
            }
            is PublishResult.NeedsPassphrase -> WebdavSyncOutcome.NeedsPassphrase(result.reason, route)
            is PublishResult.Cancelled -> WebdavSyncOutcome.Cancelled(route)
            is PublishResult.Failed -> {
                recordResult(WebdavResultStrings.failed(result.code, route, result.detail), now)
                WebdavSyncOutcome.Failed(result.code, route = route, detail = result.detail)
            }
        }
    }

    private suspend fun publishNormal(
        config: WebdavConnectionConfig,
        route: WebdavRoute,
        parentHashInitial: String?,
        readHeadRevInitial: Int,
        now: Long,
    ): PublishResult {
        var parentHash = parentHashInitial
        var readHeadRev = readHeadRevInitial
        var retries = 0
        var mergedConflict = false
        while (true) {
            val read = try {
                readHeadDetailed(config, route)
            } catch (e: WebdavException) {
                return PublishResult.Failed(e.code, e.detail)
            }
            val head = read.head
            if (read.absent) {
                if (parentHash != null || readHeadRev != 0) {
                    if (retries >= MAX_PUBLISH_RETRIES) {
                        return PublishResult.Failed(WebdavErrorCode.CONFLICT, "retry_limit")
                    }
                    retries++
                    parentHash = null
                    readHeadRev = 0
                    continue
                }
            } else if (head == null) {
                val snap = lenientSnapshot(read.raw!!)
                return PublishResult.Paused(snap.first, snap.second, "head_mismatch")
            } else if (head.objectHash != parentHash || head.rev != readHeadRev) {
                val state = stateDao.get()!!
                if (head.rev > state.webdavHeadRev) {
                    if (retries >= MAX_PUBLISH_RETRIES) {
                        return PublishResult.Failed(WebdavErrorCode.CONFLICT, "retry_limit")
                    }
                    retries++
                    val merge = try {
                        mergeHead(
                            config = config,
                            route = route,
                            head = head,
                            commit = WebdavImportCommit(
                                headHash = head.objectHash,
                                headRev = head.rev,
                                advanceWebdavHeadRev = true,
                                clearPaused = true,
                                clearInflight = true,
                            ),
                            forceOldRev = false,
                            skipOldRevConfirm = true,
                            noSlotAdoption = false,
                            now = now,
                        )
                    } catch (e: WebdavException) {
                        return PublishResult.Failed(e.code, e.detail)
                    }
                    when (merge) {
                        is MergeResult.Completed -> {
                            mergedConflict = mergedConflict || merge.conflictMerged
                            parentHash = head.objectHash
                            readHeadRev = head.rev
                            continue
                        }
                        is MergeResult.NeedsDecision ->
                            return PublishResult.NeedsDecision(merge.token, merge.conflicts, merge.report)
                        is MergeResult.NeedsPassphrase -> return PublishResult.NeedsPassphrase(merge.reason)
                        is MergeResult.Cancelled -> return PublishResult.Cancelled
                        is MergeResult.Paused -> return PublishResult.Paused(merge.headRev, merge.headHash, merge.reason)
                        is MergeResult.Failed -> return PublishResult.Failed(merge.code, merge.detail)
                    }
                } else {
                    val reason = pausedReasonFor(config, route, head, state)
                    return PublishResult.Paused(head.rev, head.objectHash, reason)
                }
            }
            val headEtag = read.etag
            val prepared = try {
                syncService.prepareWebdavPublish(
                    parentHash = parentHash,
                    readHeadRev = readHeadRev,
                    now = now,
                )
            } catch (e: SshSyncRejectedException) {
                return PublishResult.Failed(
                    when (e.code) {
                        SyncRejectCode.LOCKED -> WebdavErrorCode.LOCKED
                        SyncRejectCode.NOT_CONFIGURED -> WebdavErrorCode.NOT_CONFIGURED
                        else -> WebdavErrorCode.STORAGE
                    },
                    e.code.wire,
                )
            }
            syncService.registerInflight(prepared)
            fault?.invoke("webdav:after-inflight")

            val objectPath = WebdavHead.objectPath(prepared.rev, prepared.objectHash)
            val objResp = try {
                transport.execute(
                    config,
                    route,
                    WebdavRequest(
                        method = "PUT",
                        relativePath = objectPath,
                        headers = mapOf("Content-Type" to "application/octet-stream"),
                        body = prepared.bytes,
                    ),
                )
            } catch (e: WebdavException) {
                return PublishResult.Failed(e.code, e.detail, keepInflight = true)
            }
            if (objResp.status !in 200..299) {
                if (objResp.status == 409 || objResp.status == 412) {
                    val existing = try {
                        transport.execute(config, route, WebdavRequest("GET", objectPath))
                    } catch (e: WebdavException) {
                        syncService.clearInflight()
                        return PublishResult.Failed(e.code, e.detail)
                    }
                    val same = existing.status in 200..299 &&
                        webdavSha256Hex(existing.body) == prepared.objectHash
                    if (!same) {
                        syncService.clearInflight()
                        return PublishResult.Paused(
                            readHeadRev,
                            parentHash ?: prepared.objectHash,
                            "head_mismatch",
                        )
                    }
                } else {
                    syncService.clearInflight()
                    return PublishResult.Failed(
                        WebdavErrorCode.HTTP_ERROR,
                        "object_${objResp.status}",
                    )
                }
            }
            fault?.invoke("webdav:after-object")

            val self = deviceDao.getSelf() ?: error("ssh self device seed missing")
            val headObj = WebdavHead.build(
                rev = prepared.rev,
                deviceId = self.deviceId,
                objectHash = prepared.objectHash,
                parentHash = parentHash,
                updatedAt = (now / 1000L).coerceAtLeast(0L),
            )
            val headHeaders = LinkedHashMap<String, String>()
            headHeaders["Content-Type"] = "application/json"
            if (headEtag != null) headHeaders["If-Match"] = headEtag
            val headResp = try {
                transport.execute(
                    config,
                    route,
                    WebdavRequest("PUT", WebdavHead.HEAD_FILE, headHeaders, headObj.bytes()),
                )
            } catch (e: WebdavException) {
                return PublishResult.Failed(e.code, e.detail, keepInflight = true)
            }
            if (headResp.status == 412) {
                syncService.clearInflight()
                if (retries >= MAX_PUBLISH_RETRIES) {
                    return PublishResult.Failed(WebdavErrorCode.CONFLICT, "retry_limit")
                }
                retries++
                val reread = try {
                    readHeadDetailed(config, route)
                } catch (e: WebdavException) {
                    return PublishResult.Failed(e.code, e.detail)
                }
                val newHead = reread.head
                if (newHead == null) {
                    if (reread.absent) {
                        parentHash = null
                        readHeadRev = 0
                        continue
                    }
                    val snap = lenientSnapshot(reread.raw!!)
                    return PublishResult.Paused(snap.first, snap.second, "head_mismatch")
                }
                val state = stateDao.get()!!
                if (newHead.rev > state.webdavHeadRev) {
                    val merge = try {
                        mergeHead(
                            config = config,
                            route = route,
                            head = newHead,
                            commit = WebdavImportCommit(
                                headHash = newHead.objectHash,
                                headRev = newHead.rev,
                                advanceWebdavHeadRev = true,
                                clearPaused = true,
                                clearInflight = true,
                            ),
                            forceOldRev = false,
                            skipOldRevConfirm = true,
                            noSlotAdoption = false,
                            now = now,
                        )
                    } catch (e: WebdavException) {
                        return PublishResult.Failed(e.code, e.detail)
                    }
                    when (merge) {
                        is MergeResult.Completed -> {
                            mergedConflict = mergedConflict || merge.conflictMerged
                            parentHash = newHead.objectHash
                            readHeadRev = newHead.rev
                            continue
                        }
                        is MergeResult.NeedsDecision ->
                            return PublishResult.NeedsDecision(merge.token, merge.conflicts, merge.report)
                        is MergeResult.NeedsPassphrase -> return PublishResult.NeedsPassphrase(merge.reason)
                        is MergeResult.Cancelled -> return PublishResult.Cancelled
                        is MergeResult.Paused -> return PublishResult.Paused(merge.headRev, merge.headHash, merge.reason)
                        is MergeResult.Failed -> return PublishResult.Failed(merge.code, merge.detail)
                    }
                } else {
                    val reason = pausedReasonFor(config, route, newHead, state)
                    return PublishResult.Paused(newHead.rev, newHead.objectHash, reason)
                }
            }
            if (headResp.status !in 200..299) {
                syncService.clearInflight()
                return PublishResult.Failed(WebdavErrorCode.HTTP_ERROR, "head_${headResp.status}")
            }
            fault?.invoke("webdav:after-head-put")

            val verify = try {
                readHeadDetailed(config, route)
            } catch (e: WebdavException) {
                return PublishResult.Failed(e.code, e.detail, keepInflight = true)
            }
            val verifyHead = verify.head
            if (verifyHead != null && verifyHead.objectHash == prepared.objectHash && verifyHead.rev == prepared.rev) {
                syncService.completeWebdavPublish(prepared, now)
                return PublishResult.Published(
                    prepared.rev,
                    prepared.objectHash,
                    prepared.report,
                    mergedConflict,
                )
            }
            syncService.clearInflight()
            if (retries >= MAX_PUBLISH_RETRIES) {
                return PublishResult.Failed(WebdavErrorCode.CONFLICT, "retry_limit")
            }
            retries++
            if (verifyHead == null) {
                if (verify.absent) {
                    parentHash = null
                    readHeadRev = 0
                    continue
                }
                val snap = lenientSnapshot(verify.raw!!)
                return PublishResult.Paused(snap.first, snap.second, "head_mismatch")
            }
            val state = stateDao.get()!!
            if (verifyHead.rev > state.webdavHeadRev) {
                val merge = try {
                    mergeHead(
                        config = config,
                        route = route,
                        head = verifyHead,
                        commit = WebdavImportCommit(
                            headHash = verifyHead.objectHash,
                            headRev = verifyHead.rev,
                            advanceWebdavHeadRev = true,
                            clearPaused = true,
                            clearInflight = true,
                        ),
                        forceOldRev = false,
                        skipOldRevConfirm = true,
                        noSlotAdoption = false,
                        now = now,
                    )
                } catch (e: WebdavException) {
                    return PublishResult.Failed(e.code, e.detail)
                }
                when (merge) {
                    is MergeResult.Completed -> {
                        mergedConflict = mergedConflict || merge.conflictMerged
                        parentHash = verifyHead.objectHash
                        readHeadRev = verifyHead.rev
                        continue
                    }
                    is MergeResult.NeedsDecision ->
                        return PublishResult.NeedsDecision(merge.token, merge.conflicts, merge.report)
                    is MergeResult.NeedsPassphrase -> return PublishResult.NeedsPassphrase(merge.reason)
                    is MergeResult.Cancelled -> return PublishResult.Cancelled
                    is MergeResult.Paused -> return PublishResult.Paused(merge.headRev, merge.headHash, merge.reason)
                    is MergeResult.Failed -> return PublishResult.Failed(merge.code, merge.detail)
                }
            }
            val reason = pausedReasonFor(config, route, verifyHead, state)
            return PublishResult.Paused(verifyHead.rev, verifyHead.objectHash, reason)
        }
    }

    private suspend fun publishForced(
        config: WebdavConnectionConfig,
        route: WebdavRoute,
        expectedRev: Int,
        expectedHash: String,
        now: Long,
    ): PublishResult {
        val read = try {
            readHeadDetailed(config, route)
        } catch (e: WebdavException) {
            return PublishResult.Failed(e.code, e.detail)
        }
        val snap = snapshotOf(read) ?: return PublishResult.Failed(
            WebdavErrorCode.CONFLICT,
            "head_changed",
        )
        if (snap.first != expectedRev || snap.second != expectedHash) {
            return PublishResult.Failed(WebdavErrorCode.CONFLICT, "head_changed")
        }
        val prepared = try {
            syncService.prepareWebdavPublish(
                parentHash = expectedHash,
                readHeadRev = expectedRev,
                now = now,
            )
        } catch (e: SshSyncRejectedException) {
            return PublishResult.Failed(
                when (e.code) {
                    SyncRejectCode.LOCKED -> WebdavErrorCode.LOCKED
                    SyncRejectCode.NOT_CONFIGURED -> WebdavErrorCode.NOT_CONFIGURED
                    else -> WebdavErrorCode.STORAGE
                },
                e.code.wire,
            )
        }
        syncService.registerInflight(prepared)
        fault?.invoke("webdav:after-inflight")
        val objectPath = WebdavHead.objectPath(prepared.rev, prepared.objectHash)
        val objResp = try {
            transport.execute(
                config,
                route,
                WebdavRequest(
                    method = "PUT",
                    relativePath = objectPath,
                    headers = mapOf("Content-Type" to "application/octet-stream"),
                    body = prepared.bytes,
                ),
            )
        } catch (e: WebdavException) {
            return PublishResult.Failed(e.code, e.detail, keepInflight = true)
        }
        if (objResp.status !in 200..299) {
            syncService.clearInflight()
            return if (objResp.status == 409 || objResp.status == 412) {
                PublishResult.Failed(WebdavErrorCode.INVALID_HEAD, "object_conflict")
            } else {
                PublishResult.Failed(WebdavErrorCode.HTTP_ERROR, "object_${objResp.status}")
            }
        }
        fault?.invoke("webdav:after-object")
        val self = deviceDao.getSelf() ?: error("ssh self device seed missing")
        val headObj = WebdavHead.build(
            rev = prepared.rev,
            deviceId = self.deviceId,
            objectHash = prepared.objectHash,
            parentHash = expectedHash,
            updatedAt = (now / 1000L).coerceAtLeast(0L),
        )
        val headHeaders = LinkedHashMap<String, String>()
        headHeaders["Content-Type"] = "application/json"
        if (read.etag != null) headHeaders["If-Match"] = read.etag
        val headResp = try {
            transport.execute(
                config,
                route,
                WebdavRequest("PUT", WebdavHead.HEAD_FILE, headHeaders, headObj.bytes()),
            )
        } catch (e: WebdavException) {
            return PublishResult.Failed(e.code, e.detail, keepInflight = true)
        }
        if (headResp.status == 412) {
            syncService.clearInflight()
            return PublishResult.Failed(WebdavErrorCode.CONFLICT, "head_changed")
        }
        if (headResp.status !in 200..299) {
            syncService.clearInflight()
            return PublishResult.Failed(WebdavErrorCode.HTTP_ERROR, "head_${headResp.status}")
        }
        fault?.invoke("webdav:after-head-put")
        val verify = try {
            readHeadDetailed(config, route)
        } catch (e: WebdavException) {
            return PublishResult.Failed(e.code, e.detail, keepInflight = true)
        }
        val verifyHead = verify.head
        if (verifyHead != null && verifyHead.objectHash == prepared.objectHash && verifyHead.rev == prepared.rev) {
            syncService.completeWebdavPublish(prepared, now)
            return PublishResult.Published(prepared.rev, prepared.objectHash, prepared.report, false)
        }
        syncService.clearInflight()
        return PublishResult.Failed(WebdavErrorCode.CONFLICT, "head_changed")
    }

    // ----------------------------------------------------- paused manual actions

    suspend fun forcePullPaused(now: Long = clock()): WebdavSyncOutcome = mutex.withLock {
        val state = stateDao.get() ?: error("ssh sync state seed missing")
        val config = try {
            connectionConfig()
        } catch (e: WebdavException) {
            return@withLock WebdavSyncOutcome.Failed(e.code, detail = e.detail)
        }
        if (state.wrappedVmkPassphrase == null) return@withLock WebdavSyncOutcome.NeedsSetup
        if (!keyManager.isUnlocked()) return@withLock WebdavSyncOutcome.Locked
        val route = decideRoute()
        if (route is WebdavRoute.Blocked) {
            recordResult(WebdavResultStrings.failed(WebdavErrorCode.BLOCKED, route, route.reason.wire), now)
            return@withLock blockedFailure(route)
        }
        lastRoute = route
        try {
            forcedPullInternal(config, route, state, now)
        } catch (e: WebdavException) {
            recordResult(WebdavResultStrings.failed(e.code, route, e.detail), now)
            WebdavSyncOutcome.Failed(e.code, route = route, detail = e.detail)
        } catch (e: SshSyncRejectedException) {
            recordResult(WebdavResultStrings.failed(WebdavErrorCode.STORAGE, route, e.code.wire), now)
            WebdavSyncOutcome.Failed(WebdavErrorCode.STORAGE, route = route, detail = e.code.wire)
        }
    }

    private suspend fun forcedPullInternal(
        config: WebdavConnectionConfig,
        route: WebdavRoute,
        state: SshSyncStateEntity,
        now: Long,
    ): WebdavSyncOutcome {
        val pausedRev = state.pausedHeadRev
        val pausedHash = state.pausedHeadHash
        if (pausedRev == null && pausedHash == null) {
            return WebdavSyncOutcome.Failed(WebdavErrorCode.PAUSED, route, detail = "not_paused")
        }
        val read = readHeadDetailed(config, route)
        val currentSnap = snapshotOf(read)
        if (currentSnap == null || currentSnap.first != pausedRev || currentSnap.second != pausedHash) {
            // Head changed before handling: abort, reclassify, allocate nothing.
            return classifyAndAct(config, route, state, read, now, forcePullCurrentHead = false)
        }
        val head = read.head
        if (head == null) {
            val reason = "head_mismatch"
            if (state.pausedReason != reason) {
                syncService.markPaused(pausedRev ?: 0, pausedHash ?: "", reason)
            }
            recordResult(WebdavResultStrings.paused(reason, route), now)
            return WebdavSyncOutcome.Paused(pausedRev ?: 0, pausedHash ?: "", reason, route)
        }
        val merge = mergeHead(
            config = config,
            route = route,
            head = head,
            commit = WebdavImportCommit(
                headHash = head.objectHash,
                headRev = head.rev,
                advanceWebdavHeadRev = false,
                clearPaused = true,
                forcePendingUpload = true,
                clearInflight = true,
            ),
            forceOldRev = true,
            skipOldRevConfirm = true,
            noSlotAdoption = true,
            now = now,
        )
        return when (merge) {
            is MergeResult.Completed -> {
                recordResult(WebdavResultStrings.ok(route, merge.conflictMerged), now)
                WebdavSyncOutcome.Synced(
                    route = route,
                    mergedRev = head.rev,
                    mergeReport = merge.report,
                    conflictMerged = merge.conflictMerged,
                )
            }
            is MergeResult.NeedsDecision -> {
                recordResult(WebdavResultStrings.failed(WebdavErrorCode.CONFLICT, route), now)
                WebdavSyncOutcome.NeedsDecision(
                    merge.token,
                    merge.conflicts,
                    merge.report,
                    route,
                )
            }
            is MergeResult.NeedsPassphrase -> WebdavSyncOutcome.NeedsPassphrase(merge.reason, route)
            is MergeResult.Cancelled -> WebdavSyncOutcome.Cancelled(route)
            is MergeResult.Paused -> {
                val latest = stateDao.get()!!
                if (latest.pausedReason != merge.reason || latest.pausedHeadRev != head.rev ||
                    latest.pausedHeadHash != head.objectHash
                ) {
                    syncService.markPaused(head.rev, head.objectHash, merge.reason)
                }
                if (latest.inflightObjectHash != null && latest.inflightObjectHash != head.objectHash) {
                    syncService.clearInflight()
                }
                recordResult(WebdavResultStrings.paused(merge.reason, route), now)
                WebdavSyncOutcome.Paused(head.rev, head.objectHash, merge.reason, route)
            }
            is MergeResult.Failed -> {
                recordResult(WebdavResultStrings.failed(merge.code, route, merge.detail), now)
                WebdavSyncOutcome.Failed(merge.code, route = route, detail = merge.detail)
            }
        }
    }

    suspend fun forceUploadPaused(now: Long = clock()): WebdavSyncOutcome = mutex.withLock {
        val state = stateDao.get() ?: error("ssh sync state seed missing")
        val config = try {
            connectionConfig()
        } catch (e: WebdavException) {
            return@withLock WebdavSyncOutcome.Failed(e.code, detail = e.detail)
        }
        if (state.wrappedVmkPassphrase == null) return@withLock WebdavSyncOutcome.NeedsSetup
        if (!keyManager.isUnlocked()) return@withLock WebdavSyncOutcome.Locked
        val route = decideRoute()
        if (route is WebdavRoute.Blocked) {
            recordResult(WebdavResultStrings.failed(WebdavErrorCode.BLOCKED, route, route.reason.wire), now)
            return@withLock blockedFailure(route)
        }
        lastRoute = route
        try {
            forcedUploadInternal(config, route, state, now)
        } catch (e: WebdavException) {
            recordResult(WebdavResultStrings.failed(e.code, route, e.detail), now)
            WebdavSyncOutcome.Failed(e.code, route = route, detail = e.detail)
        } catch (e: SshSyncRejectedException) {
            recordResult(WebdavResultStrings.failed(WebdavErrorCode.STORAGE, route, e.code.wire), now)
            WebdavSyncOutcome.Failed(WebdavErrorCode.STORAGE, route = route, detail = e.code.wire)
        }
    }

    private suspend fun forcedUploadInternal(
        config: WebdavConnectionConfig,
        route: WebdavRoute,
        state: SshSyncStateEntity,
        now: Long,
    ): WebdavSyncOutcome {
        val pausedRev = state.pausedHeadRev
        val pausedHash = state.pausedHeadHash
        if (pausedRev == null && pausedHash == null) {
            return WebdavSyncOutcome.Failed(WebdavErrorCode.PAUSED, route, detail = "not_paused")
        }
        val read = readHeadDetailed(config, route)
        val currentSnap = snapshotOf(read)
        if (currentSnap == null || currentSnap.first != pausedRev || currentSnap.second != pausedHash) {
            return classifyAndAct(config, route, state, read, now, forcePullCurrentHead = false)
        }
        return uploadAndReport(
            config = config,
            route = route,
            state = state,
            parentHash = pausedHash,
            readHeadRev = pausedRev ?: 0,
            now = now,
            forced = true,
        )
    }

    // ------------------------------------------------------- retention/cleanup

    private data class RemoteObject(
        val rev: Int,
        val hash: String,
        val name: String,
    )

    private suspend fun listObjects(
        config: WebdavConnectionConfig,
        route: WebdavRoute,
    ): List<RemoteObject> {
        val body = """<?xml version="1.0" encoding="utf-8"?><d:propfind xmlns:d="DAV:"><d:prop><d:getcontentlength/></d:prop></d:propfind>"""
            .toByteArray(Charsets.UTF_8)
        val resp = transport.execute(
            config,
            route,
            WebdavRequest(
                method = "PROPFIND",
                relativePath = WebdavHead.OBJECTS_PREFIX,
                headers = mapOf(
                    "Depth" to "1",
                    "Content-Type" to "application/xml; charset=utf-8",
                ),
                body = body,
            ),
        )
        if (resp.status == 404) return emptyList()
        if (resp.status != 207 && resp.status !in 200..299) {
            throw WebdavException(WebdavErrorCode.HTTP_ERROR, "propfind_${resp.status}")
        }
        val xml = String(resp.body, Charsets.UTF_8)
        val hrefRegex = Regex("<(?:[A-Za-z0-9_-]+:)?href[^>]*>([^<]+)</(?:[A-Za-z0-9_-]+:)?href>", RegexOption.IGNORE_CASE)
        val nameRegex = Regex("([0-9]+)-([0-9a-f]{64})\\.bin$")
        val seen = LinkedHashMap<String, RemoteObject>()
        for (match in hrefRegex.findAll(xml)) {
            val href = match.groupValues[1].trim()
            val decoded = runCatching { java.net.URLDecoder.decode(href, "UTF-8") }.getOrDefault(href)
            val fileName = decoded.substringAfterLast('/')
            val m = nameRegex.matchEntire(fileName) ?: continue
            val rev = m.groupValues[1].toIntOrNull() ?: continue
            val hash = m.groupValues[2]
            val name = "$rev-$hash.bin"
            seen[name] = RemoteObject(rev, hash, name)
        }
        return seen.values.toList()
    }

    private suspend fun deleteObject(
        config: WebdavConnectionConfig,
        route: WebdavRoute,
        name: String,
    ) {
        val resp = transport.execute(
            config,
            route,
            WebdavRequest("DELETE", "${WebdavHead.OBJECTS_PREFIX}/$name"),
        )
        if (resp.status !in 200..299 && resp.status != 404) {
            throw WebdavException(WebdavErrorCode.HTTP_ERROR, "delete_${resp.status}")
        }
    }

    suspend fun cleanupOldVersions(now: Long = clock()): Result<Int> = runCatching {
        mutex.withLock { cleanupOldVersionsInternal(now) }
    }

    private suspend fun cleanupOldVersionsInternal(now: Long): Int {
        val config = connectionConfig()
        val route = requireUsableRoute(now)
        return deleteOldVersions(config, route, RETENTION_VERSIONS, protectPaused = true)
    }

    suspend fun clearAllOldVersions(now: Long = clock()): Result<Int> = runCatching {
        mutex.withLock { clearAllOldVersionsInternal(now) }
    }

    private suspend fun clearAllOldVersionsInternal(now: Long): Int {
        val config = connectionConfig()
        val route = requireUsableRoute(now)
        return deleteOldVersions(config, route, keepLatest = null, protectPaused = false)
    }

    private suspend fun deleteOldVersions(
        config: WebdavConnectionConfig,
        route: WebdavRoute,
        keepLatest: Int?,
        protectPaused: Boolean,
    ): Int {
        val read = readHeadDetailed(config, route)
        val state = stateDao.get() ?: error("ssh sync state seed missing")
        val objects = listObjects(config, route)
        val protectedHashes = buildSet {
            read.head?.objectHash?.let { add(it) }
            state.inflightObjectHash?.let { add(it) }
            if (protectPaused) {
                state.lastHeadHash?.let { add(it) }
                state.pausedHeadHash?.let { add(it) }
                read.head?.parentHash?.let { add(it) }
            }
        }
        val sorted = objects.sortedByDescending { it.rev }
        val keep = if (keepLatest != null) {
            sorted.take(keepLatest).map { it.name }.toMutableSet()
        } else {
            mutableSetOf()
        }
        for (obj in objects) {
            if (obj.hash in protectedHashes) keep += obj.name
        }
        val toDelete = sorted.filter { it.name !in keep }
        for (obj in toDelete) {
            deleteObject(config, route, obj.name)
        }
        return toDelete.size
    }

    private suspend fun bestEffortRetention(
        config: WebdavConnectionConfig,
        route: WebdavRoute,
        now: Long,
    ) {
        try {
            deleteOldVersions(config, route, RETENTION_VERSIONS, protectPaused = true)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            // Retention cleanup is best-effort; servers without PROPFIND keep
            // old objects until the user runs "clear all old versions".
        }
    }

    private suspend fun requireUsableRoute(now: Long): WebdavRoute {
        val route = decideRoute()
        if (route is WebdavRoute.Blocked) {
            recordResult(WebdavResultStrings.failed(WebdavErrorCode.BLOCKED, route, route.reason.wire), now)
            throw WebdavException(WebdavErrorCode.BLOCKED, route.reason.wire)
        }
        lastRoute = route
        return route
    }

    // ------------------------------------------------------- revocation/subscription

    suspend fun revokeDevice(
        deviceId: String,
        newPassphrase: String,
        oldPassphrase: String?,
        webdavAck: Boolean,
    ): Result<RevokeOutcome> = runCatching {
        val row = webdavDao.get()
        val configured = !row?.url.isNullOrBlank()
        val outcome = syncService.revokeDevice(
            deviceId = deviceId,
            newPassphrase = newPassphrase,
            oldPassphrase = oldPassphrase,
            webdavConfigured = configured,
            webdavAcknowledged = webdavAck,
        )
        if (outcome.rotated && configured) {
            runCatching { cleanupOldVersionsInternal(clock()) }
        }
        outcome
    }

    suspend fun setSubscriptionSyncEnabled(
        enabled: Boolean,
        now: Long = clock(),
    ): WebdavSyncOutcome? {
        syncService.setSubscriptionSyncEnabled(enabled, now)
        if (!enabled) return null
        val row = webdavDao.get()
        if (row?.url.isNullOrBlank()) return null
        val state = stateDao.get()
        if (state?.wrappedVmkPassphrase == null) return null
        return syncNow(now = now, forcePullCurrentHead = true)
    }

    /** Called after a staged conflict decision resolves successfully. */
    suspend fun onImportResolved(outcome: SyncImportOutcome, now: Long = clock()) {
        if (outcome is SyncImportOutcome.Completed) {
            val route = lastRoute ?: decideRoute().takeIf { it !is WebdavRoute.Blocked }
            if (route != null) {
                recordResult(
                    WebdavResultStrings.ok(route, outcome.report.conflictsResolved > 0),
                    now,
                )
            }
        }
    }

    private companion object {
        const val MAX_PUBLISH_RETRIES = 3
        const val RETENTION_VERSIONS = 5
    }
}
