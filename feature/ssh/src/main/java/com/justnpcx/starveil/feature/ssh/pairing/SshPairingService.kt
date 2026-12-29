package com.justnpcx.starveil.feature.ssh.pairing

import com.justnpcx.starveil.feature.ssh.data.SshDatabase
import com.justnpcx.starveil.feature.ssh.data.SshDeviceEntity
import com.justnpcx.starveil.feature.ssh.sync.SshEnvelope
import com.justnpcx.starveil.feature.ssh.sync.SshSyncKeyManager
import com.justnpcx.starveil.feature.ssh.sync.WebdavConnectionConfig
import com.justnpcx.starveil.feature.ssh.sync.WebdavErrorCode
import com.justnpcx.starveil.feature.ssh.sync.WebdavException
import com.justnpcx.starveil.feature.ssh.sync.WebdavRequest
import com.justnpcx.starveil.feature.ssh.sync.WebdavRoute
import com.justnpcx.starveil.feature.ssh.sync.WebdavSyncOutcome
import com.justnpcx.starveil.feature.ssh.sync.WebdavSyncService
import com.justnpcx.starveil.feature.ssh.sync.WebdavTestOutcome
import com.justnpcx.starveil.feature.ssh.sync.WebdavTransport
import com.justnpcx.starveil.feature.ssh.sync.WebdavUrls
import java.security.SecureRandom
import java.util.UUID

data class PairingCredentials(
    val url: String,
    val username: String,
    val password: String,
)

/**
 * Device pairing over the WebDAV encrypted channel (task book M segment).
 *
 * Pairing objects live under `starveil-pairing/v1/`, independent from the
 * `starveil-sync/v1/` envelope/head protocol, and never enter the sync
 * envelope or database schema. The old device generates an ephemeral X25519
 * key, a 5-minute one-time offer (QR or manual code) and polls the WebDAV
 * pairing object every 3 seconds; the joining device answers, both derive a
 * 6-digit SAS, the old device approves manually, and only then is the VMK
 * sealed to the joining device's ephemeral key.
 */
class SshPairingService(
    private val db: SshDatabase,
    private val webdav: WebdavSyncService,
    private val keyManager: SshSyncKeyManager,
    private val transport: WebdavTransport,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val random: SecureRandom = SecureRandom(),
) {
    private val deviceDao = db.deviceDao()
    private val stateDao = db.syncStateDao()
    private val limiterLock = Any()
    private var manualFailures = 0
    private var manualLockedUntil = 0L

    // ------------------------------------------------------------ preconditions

    suspend fun hostPrecondition(): HostPrecondition {
        if (webdav.config() == null) return HostPrecondition.NO_WEBDAV
        val state = stateDao.get()
        if (state?.wrappedVmkPassphrase == null) return HostPrecondition.NO_SYNC
        if (!keyManager.isUnlocked()) return HostPrecondition.LOCKED
        return HostPrecondition.READY
    }

    suspend fun joinerPrecondition(): JoinerPrecondition {
        val state = stateDao.get()
        return if (state?.wrappedVmkPassphrase != null) {
            JoinerPrecondition.ALREADY_CONFIGURED
        } else {
            JoinerPrecondition.READY
        }
    }

    suspend fun testCredentials(url: String, username: String, password: String): WebdavTestOutcome =
        webdav.testConnectionWith(url, username, password)

    fun manualAttemptsLeft(now: Long = clock()): Int = synchronized(limiterLock) {
        if (manualLockedUntil != 0L && now >= manualLockedUntil) {
            manualFailures = 0
            manualLockedUntil = 0L
        }
        (PairingLimits.MAX_MANUAL_FAILURES - manualFailures).coerceAtLeast(0)
    }

    private fun checkManualAllowed(now: Long) {
        synchronized(limiterLock) {
            if (manualLockedUntil != 0L && now >= manualLockedUntil) {
                manualFailures = 0
                manualLockedUntil = 0L
            }
            if (manualLockedUntil != 0L && now < manualLockedUntil) {
                throw PairingException(PairingError.TOO_MANY_ATTEMPTS)
            }
        }
    }

    private fun recordManualFailure(now: Long) {
        synchronized(limiterLock) {
            manualFailures++
            if (manualFailures >= PairingLimits.MAX_MANUAL_FAILURES) {
                manualLockedUntil = now + PairingLimits.MANUAL_LOCKOUT_MS
            }
        }
    }

    private fun resetManualFailures() {
        synchronized(limiterLock) {
            manualFailures = 0
            manualLockedUntil = 0L
        }
    }

    // ------------------------------------------------------------ host (old)

    private suspend fun hostContext(): Pair<WebdavConnectionConfig, WebdavRoute> {
        val config = try {
            webdav.connectionConfig()
        } catch (e: WebdavException) {
            throw PairingException(
                if (e.code == WebdavErrorCode.NOT_CONFIGURED) PairingError.NOT_CONFIGURED
                else PairingError.WEBDAV,
                e.code.wire,
            )
        }
        val route = webdav.decideRoute()
        if (route is WebdavRoute.Blocked) throw PairingException(PairingError.BLOCKED, route.reason.wire)
        return config to route
    }

    private suspend fun requireHostReady() {
        when (hostPrecondition()) {
            HostPrecondition.READY -> Unit
            HostPrecondition.NO_WEBDAV -> throw PairingException(PairingError.NOT_CONFIGURED)
            HostPrecondition.NO_SYNC -> throw PairingException(PairingError.SYNC_NOT_CONFIGURED)
            HostPrecondition.LOCKED -> throw PairingException(PairingError.LOCKED)
        }
    }

    private suspend fun selfDeviceName(): String {
        val self = deviceDao.getSelf()
        return self?.name?.takeIf { it.isNotBlank() } ?: "Android"
    }

    private suspend fun selfDeviceId(): String =
        deviceDao.getSelf()?.deviceId ?: UUID.randomUUID().toString()

    suspend fun startQrSession(now: Long = clock()): HostPairingSession {
        requireHostReady()
        val (config, route) = hostContext()
        val objectId = pairingHex(SshEnvelope.randomBytes(PairingLimits.OBJECT_ID_LEN, random))
        val keys = PairingCrypto.generateKeyPair(random)
        val nonce = SshEnvelope.randomBytes(PairingLimits.NONCE_LEN, random)
        val name = selfDeviceName()
        val expiresAt = now + PairingLimits.OFFER_TTL_MS
        val offerPath = PairingPaths.qrOffer(objectId)
        val responsePath = PairingPaths.qrResponse(objectId)
        val sealedPath = PairingPaths.qrSealed(objectId)
        val offer = PairingOffer(keys.publicKey, name, nonce, expiresAt).encode()
        if (!putObject(config, route, offerPath, offer, createOnly = true)) {
            keys.privateKey.fill(0)
            throw PairingException(PairingError.WEBDAV, "offer_exists")
        }
        val qr = PairingQrPayload(
            webdavUrl = config.baseUrl.baseUrl(),
            objectId = objectId,
            hostPublicKey = keys.publicKey,
            nonce = nonce,
            deviceName = name,
            expiresAt = expiresAt,
        ).encode()
        return HostPairingSession(
            mode = PairingMode.QR,
            deviceName = name,
            nonce = nonce,
            expiresAt = expiresAt,
            hostPublicKey = keys.publicKey,
            hostPrivateKey = keys.privateKey,
            qrPayload = qr,
            manualCode = null,
            codeBytes = null,
            offerPath = offerPath,
            responsePath = responsePath,
            sealedPath = sealedPath,
            qrObjectId = objectId,
        )
    }

    suspend fun startManualSession(now: Long = clock()): HostPairingSession {
        requireHostReady()
        val (config, route) = hostContext()
        val code = SshEnvelope.randomBytes(PairingLimits.MANUAL_CODE_BYTES, random)
        val codeText = ManualCodeCodec.encode(code)
        val keys = PairingCrypto.generateKeyPair(random)
        val nonce = SshEnvelope.randomBytes(PairingLimits.NONCE_LEN, random)
        val name = selfDeviceName()
        val expiresAt = now + PairingLimits.OFFER_TTL_MS
        val offerId = PairingCrypto.manualOfferObjectId(code)
        val offerPath = PairingPaths.manualOffer(offerId)
        val responsePath = PairingPaths.manualResponse(PairingCrypto.manualResponseObjectId(code))
        val sealedPath = PairingPaths.manualSealed(PairingCrypto.manualSealedObjectId(code))
        val offerPlain = PairingOffer(keys.publicKey, name, nonce, expiresAt).encode()
        val offerKey = PairingCrypto.manualOfferKey(code)
        val offerSealed = PairingCrypto.sealWithKey(
            offerKey,
            offerPlain,
            PairingCrypto.manualOfferAd(offerId),
            random,
        )
        offerKey.fill(0)
        if (!putObject(config, route, offerPath, offerSealed, createOnly = true)) {
            keys.privateKey.fill(0)
            code.fill(0)
            throw PairingException(PairingError.WEBDAV, "offer_exists")
        }
        return HostPairingSession(
            mode = PairingMode.MANUAL,
            deviceName = name,
            nonce = nonce,
            expiresAt = expiresAt,
            hostPublicKey = keys.publicKey,
            hostPrivateKey = keys.privateKey,
            qrPayload = null,
            manualCode = codeText,
            codeBytes = code,
            offerPath = offerPath,
            responsePath = responsePath,
            sealedPath = sealedPath,
        )
    }

    suspend fun pollHostSession(
        session: HostPairingSession,
        now: Long = clock(),
    ): HostPollResult {
        if (session.closed) throw PairingException(PairingError.CLOSED)
        if (now >= session.expiresAt) {
            cleanupHostObjects(session)
            session.closed = true
            session.wipe()
            return HostPollResult.Expired
        }
        session.response?.let { response ->
            return HostPollResult.AwaitingApproval(
                deviceId = response.deviceId,
                deviceName = response.deviceName,
                sas = session.sas ?: "",
            )
        }
        val (config, route) = hostContext()
        val bytes = getObject(config, route, session.responsePath) ?: return HostPollResult.Waiting
        val response = when (session.mode) {
            PairingMode.QR -> verifyQrResponse(session, bytes)
            PairingMode.MANUAL -> verifyManualResponse(session, bytes)
        }
        if (response == null) {
            deleteObject(config, route, session.responsePath)
            return HostPollResult.InvalidResponse
        }
        val selfId = selfDeviceId()
        if (response.deviceId == selfId) {
            deleteObject(config, route, session.responsePath)
            return HostPollResult.InvalidResponse
        }
        val shared = try {
            PairingCrypto.agree(session.hostPrivateKey, response.publicKey)
        } catch (e: PairingException) {
            deleteObject(config, route, session.responsePath)
            return HostPollResult.InvalidResponse
        }
        val sas = PairingCrypto.sas(shared, session.hostPublicKey, response.publicKey, session.nonce)
        shared.fill(0)
        session.response = response
        session.responsePublicKey = response.publicKey
        session.sas = sas
        return HostPollResult.AwaitingApproval(
            deviceId = response.deviceId,
            deviceName = response.deviceName,
            sas = sas,
        )
    }

    private fun verifyQrResponse(session: HostPairingSession, bytes: ByteArray): PairingResponse? {
        val response = PairingResponse.parse(bytes) ?: return null
        val proof = response.proof ?: return null
        val objectId = session.qrObjectId ?: return null
        if (!response.nonce.contentEquals(session.nonce)) return null
        if (response.expiresAt != session.expiresAt) return null
        val shared = try {
            PairingCrypto.agree(session.hostPrivateKey, response.publicKey)
        } catch (e: PairingException) {
            return null
        }
        val key = PairingCrypto.responseDhKey(shared, session.nonce)
        shared.fill(0)
        val ad = PairingCrypto.qrResponseProofAd(session.hostPublicKey, response.publicKey, objectId)
        val plain = PairingCrypto.openWithKey(key, proof, ad)
        key.fill(0)
        if (plain == null) return null
        val expected = PairingCrypto.qrResponseProofPlaintext(objectId, response)
        return if (plain.contentEquals(expected)) response else null
    }

    private fun verifyManualResponse(session: HostPairingSession, bytes: ByteArray): PairingResponse? {
        val code = session.codeBytes ?: return null
        val key = PairingCrypto.manualResponseKey(code)
        val responseId = PairingCrypto.manualResponseObjectId(code)
        val ad = PairingCrypto.manualResponseAd(responseId)
        val plain = PairingCrypto.openWithKey(key, bytes, ad)
        key.fill(0)
        if (plain == null) return null
        val response = PairingResponse.parse(plain) ?: return null
        if (response.proof != null) return null
        if (!response.nonce.contentEquals(session.nonce)) return null
        if (response.expiresAt != session.expiresAt) return null
        return response
    }

    suspend fun approveHostSession(
        session: HostPairingSession,
        now: Long = clock(),
    ): HostApproval {
        if (session.closed) throw PairingException(PairingError.CLOSED)
        if (now >= session.expiresAt) {
            cleanupHostObjects(session)
            session.closed = true
            session.wipe()
            throw PairingException(PairingError.EXPIRED)
        }
        val response = session.response ?: throw PairingException(PairingError.NOT_READY)
        val sas = session.sas ?: throw PairingException(PairingError.NOT_READY)
        val vmk = keyManager.currentVmk() ?: throw PairingException(PairingError.LOCKED)
        val (config, route) = hostContext()
        val box = try {
            val shared = PairingCrypto.agree(session.hostPrivateKey, response.publicKey)
            try {
                PairingCrypto.sealedBoxSeal(
                    shared = shared,
                    hostPub = session.hostPublicKey,
                    joinerPub = response.publicKey,
                    nonce = session.nonce,
                    vmk = vmk,
                    random = random,
                )
            } finally {
                shared.fill(0)
            }
        } finally {
            vmk.fill(0)
        }
        val uploaded = putObject(config, route, session.sealedPath, box.encode(), createOnly = true)
        if (!uploaded) throw PairingException(PairingError.WEBDAV, "sealed_exists")
        deleteObject(config, route, session.offerPath)
        deleteObject(config, route, session.responsePath)
        registerDevice(response, now)
        session.approved = true
        session.sealedUploaded = true
        session.closed = true
        session.wipe()
        return HostApproval(response.deviceId, response.deviceName, sas)
    }

    private suspend fun registerDevice(response: PairingResponse, now: Long) {
        val existing = deviceDao.getByDeviceId(response.deviceId)
        val entity = if (existing == null) {
            SshDeviceEntity(
                deviceId = response.deviceId,
                name = response.deviceName,
                firstSeenAt = now,
                lastSeenAt = now,
                isSelf = 0,
                ackRev = 0,
                revokedAt = null,
            )
        } else {
            existing.copy(
                name = response.deviceName,
                lastSeenAt = maxOf(existing.lastSeenAt, now),
            )
        }
        deviceDao.upsert(entity)
    }

    suspend fun rejectHostSession(session: HostPairingSession) {
        if (session.closed) return
        cleanupHostObjects(session)
        session.closed = true
        session.wipe()
    }

    suspend fun cancelHostSession(session: HostPairingSession) {
        rejectHostSession(session)
    }

    private suspend fun cleanupHostObjects(session: HostPairingSession) {
        val context = runCatching { hostContext() }.getOrNull() ?: return
        val (config, route) = context
        deleteObject(config, route, session.offerPath)
        deleteObject(config, route, session.responsePath)
        deleteObject(config, route, session.sealedPath)
    }

    // ---------------------------------------------------------- joiner (new)

    private fun joinerConfig(creds: PairingCredentials): WebdavConnectionConfig {
        val parsed = try {
            WebdavUrls.validate(creds.url)
        } catch (e: WebdavException) {
            throw PairingException(PairingError.WEBDAV, e.code.wire)
        }
        val user = creds.username.trim()
        if (user.isEmpty()) throw PairingException(PairingError.WEBDAV, "username")
        return WebdavConnectionConfig(parsed, user, creds.password)
    }

    private suspend fun joinerRoute(): WebdavRoute {
        val route = webdav.decideRoute()
        if (route is WebdavRoute.Blocked) throw PairingException(PairingError.BLOCKED, route.reason.wire)
        return route
    }

    private suspend fun requireJoinerReady() {
        if (joinerPrecondition() != JoinerPrecondition.READY) {
            throw PairingException(PairingError.ALREADY_CONFIGURED)
        }
    }

    private suspend fun saveJoinerConfig(creds: PairingCredentials) {
        val result = webdav.saveConfig(creds.url, creds.username, creds.password)
        if (result.isFailure) {
            throw PairingException(PairingError.WEBDAV, "save_config")
        }
    }

    suspend fun startQrJoin(
        qrText: String,
        creds: PairingCredentials,
        now: Long = clock(),
    ): JoinSession {
        requireJoinerReady()
        val payload = PairingQrPayload.parse(qrText)
            ?: throw PairingException(PairingError.OFFER_INVALID, "qr")
        if (now >= payload.expiresAt) throw PairingException(PairingError.EXPIRED)
        val config = joinerConfig(creds)
        if (config.baseUrl.baseUrl() != payload.webdavUrl) {
            throw PairingException(PairingError.WEBDAV, "url_mismatch")
        }
        val route = joinerRoute()
        val offerPath = PairingPaths.qrOffer(payload.objectId)
        val responsePath = PairingPaths.qrResponse(payload.objectId)
        val sealedPath = PairingPaths.qrSealed(payload.objectId)
        val offerBytes = getObject(config, route, offerPath)
            ?: throw PairingException(PairingError.EXPIRED, "offer_missing")
        val offer = PairingOffer.parse(offerBytes)
            ?: throw PairingException(PairingError.OFFER_MISMATCH)
        if (!offer.publicKey.contentEquals(payload.hostPublicKey) ||
            offer.deviceName != payload.deviceName ||
            !offer.nonce.contentEquals(payload.nonce) ||
            offer.expiresAt != payload.expiresAt
        ) {
            throw PairingException(PairingError.OFFER_MISMATCH)
        }
        if (now >= offer.expiresAt) {
            deleteObject(config, route, offerPath)
            throw PairingException(PairingError.EXPIRED)
        }
        val keys = PairingCrypto.generateKeyPair(random)
        val selfId = selfDeviceId()
        val name = selfDeviceName()
        val responseBase = PairingResponse(
            publicKey = keys.publicKey,
            deviceId = selfId,
            deviceName = name,
            nonce = payload.nonce,
            expiresAt = offer.expiresAt,
        )
        val shared = PairingCrypto.agree(keys.privateKey, offer.publicKey)
        val proofKey = PairingCrypto.responseDhKey(shared, payload.nonce)
        val ad = PairingCrypto.qrResponseProofAd(offer.publicKey, keys.publicKey, payload.objectId)
        val plain = PairingCrypto.qrResponseProofPlaintext(payload.objectId, responseBase)
        val proof = PairingCrypto.sealWithKey(proofKey, plain, ad, random)
        proofKey.fill(0)
        val response = responseBase.copy(proof = proof)
        if (getObject(config, route, responsePath) != null) {
            keys.privateKey.fill(0)
            shared.fill(0)
            throw PairingException(PairingError.ALREADY_RESPONDED)
        }
        if (!putObject(config, route, responsePath, response.encode(), createOnly = true)) {
            keys.privateKey.fill(0)
            shared.fill(0)
            throw PairingException(PairingError.ALREADY_RESPONDED)
        }
        val sas = PairingCrypto.sas(shared, offer.publicKey, keys.publicKey, payload.nonce)
        shared.fill(0)
        saveJoinerConfig(creds)
        return JoinSession(
            mode = PairingMode.QR,
            expiresAt = offer.expiresAt,
            sas = sas,
            hostDeviceName = offer.deviceName,
            hostPublicKey = offer.publicKey,
            joinerPublicKey = keys.publicKey,
            joinerPrivateKey = keys.privateKey,
            nonce = payload.nonce,
            codeBytes = null,
            offerPath = offerPath,
            responsePath = responsePath,
            sealedPath = sealedPath,
        )
    }

    suspend fun startManualJoin(
        manualCodeText: String,
        creds: PairingCredentials,
        now: Long = clock(),
    ): JoinSession {
        requireJoinerReady()
        checkManualAllowed(now)
        val code = ManualCodeCodec.decode(manualCodeText)
        if (code == null) {
            recordManualFailure(now)
            throw PairingException(PairingError.DECRYPT_FAILED)
        }
        val config = joinerConfig(creds)
        val route = joinerRoute()
        val offerId = PairingCrypto.manualOfferObjectId(code)
        val responseId = PairingCrypto.manualResponseObjectId(code)
        val sealedId = PairingCrypto.manualSealedObjectId(code)
        val offerPath = PairingPaths.manualOffer(offerId)
        val responsePath = PairingPaths.manualResponse(responseId)
        val sealedPath = PairingPaths.manualSealed(sealedId)
        val offerBytes = getObject(config, route, offerPath)
        if (offerBytes == null) {
            code.fill(0)
            recordManualFailure(now)
            // Wrong code and missing object look identical: never leak existence.
            throw PairingException(PairingError.DECRYPT_FAILED)
        }
        val offerKey = PairingCrypto.manualOfferKey(code)
        val offerPlain = PairingCrypto.openWithKey(offerKey, offerBytes, PairingCrypto.manualOfferAd(offerId))
        offerKey.fill(0)
        val offer = offerPlain?.let(PairingOffer::parse)
        if (offerPlain == null || offer == null) {
            offerPlain?.fill(0)
            code.fill(0)
            recordManualFailure(now)
            throw PairingException(PairingError.DECRYPT_FAILED)
        }
        offerPlain.fill(0)
        resetManualFailures()
        if (now >= offer.expiresAt) {
            deleteObject(config, route, offerPath)
            deleteObject(config, route, responsePath)
            deleteObject(config, route, sealedPath)
            code.fill(0)
            throw PairingException(PairingError.EXPIRED)
        }
        val keys = PairingCrypto.generateKeyPair(random)
        val responseBase = PairingResponse(
            publicKey = keys.publicKey,
            deviceId = selfDeviceId(),
            deviceName = selfDeviceName(),
            nonce = offer.nonce,
            expiresAt = offer.expiresAt,
        )
        val responseKey = PairingCrypto.manualResponseKey(code)
        val sealedResponse = PairingCrypto.sealWithKey(
            responseKey,
            responseBase.encode(),
            PairingCrypto.manualResponseAd(responseId),
            random,
        )
        responseKey.fill(0)
        if (getObject(config, route, responsePath) != null) {
            keys.privateKey.fill(0)
            code.fill(0)
            throw PairingException(PairingError.ALREADY_RESPONDED)
        }
        if (!putObject(config, route, responsePath, sealedResponse, createOnly = true)) {
            keys.privateKey.fill(0)
            code.fill(0)
            throw PairingException(PairingError.ALREADY_RESPONDED)
        }
        val shared = PairingCrypto.agree(keys.privateKey, offer.publicKey)
        val sas = PairingCrypto.sas(shared, offer.publicKey, keys.publicKey, offer.nonce)
        shared.fill(0)
        saveJoinerConfig(creds)
        return JoinSession(
            mode = PairingMode.MANUAL,
            expiresAt = offer.expiresAt,
            sas = sas,
            hostDeviceName = offer.deviceName,
            hostPublicKey = offer.publicKey,
            joinerPublicKey = keys.publicKey,
            joinerPrivateKey = keys.privateKey,
            nonce = offer.nonce,
            codeBytes = code,
            offerPath = offerPath,
            responsePath = responsePath,
            sealedPath = sealedPath,
        )
    }

    suspend fun pollJoin(session: JoinSession, now: Long = clock()): JoinPollResult {
        if (session.closed) throw PairingException(PairingError.CLOSED)
        if (now >= session.expiresAt) {
            cleanupJoinObjects(session)
            session.closed = true
            session.wipe()
            return JoinPollResult.Expired
        }
        val config = try {
            webdav.connectionConfig()
        } catch (e: WebdavException) {
            return JoinPollResult.Failed(PairingError.WEBDAV, e.code.wire)
        }
        val route = try {
            joinerRoute()
        } catch (e: PairingException) {
            return JoinPollResult.Failed(e.error, e.detail)
        }
        val sealedBytes = getObject(config, route, session.sealedPath)
        if (sealedBytes != null) {
            return completeJoin(session, config, route, sealedBytes, now)
        }
        val response = getObject(config, route, session.responsePath)
        if (response != null) return JoinPollResult.Waiting
        // Host deletes response right after writing sealed; re-check sealed once
        // to avoid reporting a rejection during that tiny race window.
        val sealedRetry = getObject(config, route, session.sealedPath)
        if (sealedRetry != null) {
            return completeJoin(session, config, route, sealedRetry, now)
        }
        cleanupJoinObjects(session)
        session.closed = true
        session.wipe()
        return JoinPollResult.Rejected
    }

    private suspend fun completeJoin(
        session: JoinSession,
        config: WebdavConnectionConfig,
        route: WebdavRoute,
        sealedBytes: ByteArray,
        now: Long,
    ): JoinPollResult {
        val box = PairingSealedBox.parse(sealedBytes)
        if (box == null) {
            cleanupJoinObjects(session)
            session.closed = true
            session.wipe()
            return JoinPollResult.Failed(PairingError.SEALED_INVALID)
        }
        val shared = try {
            PairingCrypto.agree(session.joinerPrivateKey, session.hostPublicKey)
        } catch (e: PairingException) {
            cleanupJoinObjects(session)
            session.closed = true
            session.wipe()
            return JoinPollResult.Failed(PairingError.SEALED_INVALID)
        }
        val vmk = PairingCrypto.sealedBoxOpen(
            shared = shared,
            hostPub = session.hostPublicKey,
            joinerPub = session.joinerPublicKey,
            nonce = session.nonce,
            box = box,
        )
        shared.fill(0)
        if (vmk == null || vmk.size != SshEnvelope.VMK_LEN) {
            vmk?.fill(0)
            cleanupJoinObjects(session)
            session.closed = true
            session.wipe()
            return JoinPollResult.Failed(PairingError.SEALED_INVALID)
        }
        val outcome = try {
            webdav.completePairing(vmk, now)
        } catch (e: Exception) {
            vmk.fill(0)
            WebdavSyncOutcome.Failed(WebdavErrorCode.STORAGE, detail = "exception")
        } finally {
            vmk.fill(0)
        }
        deleteObject(config, route, session.sealedPath)
        deleteObject(config, route, session.offerPath)
        deleteObject(config, route, session.responsePath)
        session.closed = true
        session.wipe()
        return when (outcome) {
            is WebdavSyncOutcome.Synced -> JoinPollResult.Completed(outcome)
            is WebdavSyncOutcome.Failed -> JoinPollResult.Failed(
                PairingError.SYNC_FAILED,
                outcome.detail ?: outcome.code.wire,
            )
            else -> JoinPollResult.Failed(PairingError.SYNC_FAILED, outcome.toString())
        }
    }

    suspend fun cancelJoin(session: JoinSession) {
        if (session.closed) return
        val context = runCatching {
            webdav.connectionConfig() to webdav.decideRoute()
        }.getOrNull()
        if (context != null && context.second !is WebdavRoute.Blocked) {
            deleteObject(context.first, context.second, session.responsePath)
            deleteObject(context.first, context.second, session.sealedPath)
        }
        session.closed = true
        session.wipe()
    }

    private suspend fun cleanupJoinObjects(session: JoinSession) {
        val context = runCatching {
            webdav.connectionConfig() to webdav.decideRoute()
        }.getOrNull() ?: return
        val (config, route) = context
        if (route is WebdavRoute.Blocked) return
        deleteObject(config, route, session.sealedPath)
        deleteObject(config, route, session.offerPath)
        deleteObject(config, route, session.responsePath)
    }

    // -------------------------------------------------------------- WebDAV ops

    private suspend fun getObject(
        config: WebdavConnectionConfig,
        route: WebdavRoute,
        path: String,
    ): ByteArray? {
        val resp = try {
            transport.execute(config, route, WebdavRequest("GET", path))
        } catch (e: WebdavException) {
            throw PairingException(PairingError.WEBDAV, e.code.wire)
        }
        return when {
            resp.status == 404 -> null
            resp.status in 200..299 -> resp.body
            else -> throw PairingException(PairingError.WEBDAV, "get_${resp.status}")
        }
    }

    private suspend fun putObject(
        config: WebdavConnectionConfig,
        route: WebdavRoute,
        path: String,
        bytes: ByteArray,
        createOnly: Boolean,
    ): Boolean {
        val headers = if (createOnly) {
            mapOf("Content-Type" to "application/octet-stream", "If-None-Match" to "*")
        } else {
            mapOf("Content-Type" to "application/octet-stream")
        }
        val resp = try {
            transport.execute(config, route, WebdavRequest("PUT", path, headers, bytes))
        } catch (e: WebdavException) {
            throw PairingException(PairingError.WEBDAV, e.code.wire)
        }
        return when {
            resp.status == 412 -> false
            resp.status in 200..299 -> true
            else -> throw PairingException(PairingError.WEBDAV, "put_${resp.status}")
        }
    }

    private suspend fun deleteObject(
        config: WebdavConnectionConfig,
        route: WebdavRoute,
        path: String,
    ) {
        runCatching { transport.execute(config, route, WebdavRequest("DELETE", path)) }
    }
}
