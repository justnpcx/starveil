package com.justnpcx.starveil.feature.ssh.pairing

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.feature.ssh.sync.WebdavSyncOutcome
import com.justnpcx.starveil.feature.ssh.sync.WebdavTestOutcome
import java.security.SecureRandom
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = android.app.Application::class)
class SshPairingServiceTest {

    private lateinit var context: Context
    private val devices = mutableListOf<PairingTestDevice>()
    private val random = SecureRandom()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        devices.forEach { it.close() }
        devices.clear()
    }

    private fun device(name: String, server: PairingTestServer): PairingTestDevice =
        PairingTestDevice(context, name, server).also { devices += it }

    private suspend fun PairingTestDevice.prepareHost() {
        setupSync()
        saveSampleHost("boxA")
        configureWebdav()
        val outcome = sync()
        assertTrue("host sync failed: $outcome", outcome is WebdavSyncOutcome.Synced)
    }

    private suspend fun expectPairingError(error: PairingError, block: suspend () -> Unit) {
        try {
            block()
            fail("expected PairingException($error)")
        } catch (e: PairingException) {
            assertEquals(error, e.error)
        }
    }

    @Test
    fun `M1 QR full flow approves registers device pulls sync and cleans objects`() = runBlocking {
        val server = PairingTestServer()
        val old = device("OldTV", server)
        old.prepareHost()
        val oldVmk = old.keyManager.currentVmk()!!
        val oldVmkB64 = PairingBase64.encode(oldVmk)
        oldVmk.fill(0)

        val hostSession = old.pairing.startQrSession(old.now)
        val qr = hostSession.qrPayload!!
        assertFalse(qr.contains("passphrase123"))
        assertFalse(qr.contains(PairingTestDevice.TEST_USER + ":"))
        assertFalse(qr.contains(":" + PairingTestDevice.TEST_PASS + "@"))
        assertFalse(qr.contains(oldVmkB64))
        val payload = PairingQrPayload.parse(qr)
        assertNotNull(payload)
        assertEquals(PairingTestDevice.TEST_URL, payload!!.webdavUrl)
        assertTrue(server.objects.containsKey(PairingPaths.qrOffer(payload.objectId)))

        val new = device("NewPhone", server)
        assertEquals(JoinerPrecondition.READY, new.pairing.joinerPrecondition())
        new.assertConnectionOk()
        val joinSession = new.pairing.startQrJoin(qr, PairingTestDevice.credentials, new.now)
        val joinSas = joinSession.sas
        assertTrue(joinSas.matches(Regex("^[0-9]{6}$")))

        // Not approved yet: joiner only waits, no VMK delivered.
        assertTrue(new.pairing.pollJoin(joinSession, new.now) is JoinPollResult.Waiting)
        val poll = old.pairing.pollHostSession(hostSession, old.now)
        assertTrue(poll is HostPollResult.AwaitingApproval)
        poll as HostPollResult.AwaitingApproval
        assertEquals("NewPhone", poll.deviceName)
        assertEquals(joinSas, poll.sas)

        val approval = old.pairing.approveHostSession(hostSession, old.now)
        assertEquals("NewPhone", approval.deviceName)
        assertEquals(joinSas, approval.sas)
        val newSelfId = new.db.deviceDao().getSelf()!!.deviceId
        val registered = old.db.deviceDao().getByDeviceId(newSelfId)
        assertNotNull(registered)
        assertEquals("NewPhone", registered!!.name)
        assertEquals(0, registered.isSelf)
        assertTrue(hostSession.isClosed())
        expectPairingError(PairingError.CLOSED) { old.pairing.approveHostSession(hostSession) }

        // Offer/response deleted on completion; sealed remains until joiner reads it.
        val qrObjectId = payload.objectId
        assertFalse(server.objects.containsKey(PairingPaths.qrOffer(qrObjectId)))
        assertFalse(server.objects.containsKey(PairingPaths.qrResponse(qrObjectId)))
        assertTrue(server.objects.containsKey(PairingPaths.qrSealed(qrObjectId)))

        val joined = new.pairing.pollJoin(joinSession, new.now)
        assertTrue("join failed: $joined", joined is JoinPollResult.Completed)
        joined as JoinPollResult.Completed
        assertTrue(joined.syncOutcome is WebdavSyncOutcome.Synced)
        assertEquals(listOf("boxA"), new.db.hostDao().getAll().map { it.name })
        assertEquals(1, new.db.syncStateDao().get()!!.webdavHeadRev)
        assertTrue(new.keyManager.isUnlocked())
        val oldSelfId = old.db.deviceDao().getSelf()!!.deviceId
        assertNotNull(new.db.deviceDao().getByDeviceId(oldSelfId))
        expectPairingError(PairingError.CLOSED) { new.pairing.pollJoin(joinSession, new.now) }
        assertEquals(emptyList<String>(), server.pairingPaths())

        // Reusing the QR after completion is rejected (offer gone).
        val third = device("Tablet", server)
        third.assertConnectionOk()
        expectPairingError(PairingError.EXPIRED) {
            third.pairing.startQrJoin(qr, PairingTestDevice.credentials, third.now)
        }
    }

    @Test
    fun `M1 manual code full flow SAS approval sync and one-time use`() = runBlocking {
        val server = PairingTestServer()
        val old = device("OldTV", server)
        old.prepareHost()
        val oldVmk = old.keyManager.currentVmk()!!
        val oldVmkB64 = PairingBase64.encode(oldVmk)
        oldVmk.fill(0)

        val hostSession = old.pairing.startManualSession(old.now)
        val code = hostSession.manualCode!!
        val compact = code.replace("-", "")
        assertEquals(27, compact.length)
        assertTrue(compact.matches(Regex("^[0-9A-HJKMNP-TV-Z]{27}$")))
        // Manual code carries no WebDAV address, credentials, passphrase or VMK.
        assertFalse(code.contains("https://"))
        assertFalse(code.contains("dav.example.com"))
        assertFalse(code.contains(PairingTestDevice.TEST_USER))
        assertFalse(code.contains(PairingTestDevice.TEST_PASS))
        assertFalse(code.contains("passphrase123"))
        assertFalse(code.contains(oldVmkB64))
        // Object names are HKDF-derived hex and never contain the code plaintext.
        val codeBytes = ManualCodeCodec.decode(code)!!
        val offerId = PairingCrypto.manualOfferObjectId(codeBytes)
        val offerPath = PairingPaths.manualOffer(offerId)
        assertTrue(server.objects.containsKey(offerPath))
        assertFalse(offerPath.contains(compact))
        assertFalse(offerPath.lowercase().contains(compact.lowercase()))
        val responseId = PairingCrypto.manualResponseObjectId(codeBytes)
        val sealedId = PairingCrypto.manualSealedObjectId(codeBytes)
        codeBytes.fill(0)

        val new = device("NewPhone", server)
        new.assertConnectionOk()
        val joinSession = new.pairing.startManualJoin(code, PairingTestDevice.credentials, new.now)
        val joinSas = joinSession.sas
        assertTrue(new.pairing.pollJoin(joinSession, new.now) is JoinPollResult.Waiting)

        val poll = old.pairing.pollHostSession(hostSession, old.now)
        assertTrue(poll is HostPollResult.AwaitingApproval)
        assertEquals(joinSas, (poll as HostPollResult.AwaitingApproval).sas)
        old.pairing.approveHostSession(hostSession, old.now)
        assertFalse(server.objects.containsKey(offerPath))
        assertFalse(server.objects.containsKey(PairingPaths.manualResponse(responseId)))
        assertTrue(server.objects.containsKey(PairingPaths.manualSealed(sealedId)))

        val joined = new.pairing.pollJoin(joinSession, new.now)
        assertTrue("join failed: $joined", joined is JoinPollResult.Completed)
        assertEquals(listOf("boxA"), new.db.hostDao().getAll().map { it.name })
        assertEquals(emptyList<String>(), server.pairingPaths())

        // Same code cannot be reused: offer is deleted and a fresh device sees decrypt failure.
        val third = device("Tablet", server)
        third.assertConnectionOk()
        expectPairingError(PairingError.DECRYPT_FAILED) {
            third.pairing.startManualJoin(code, PairingTestDevice.credentials, third.now)
        }
    }

    @Test
    fun `expired QR and manual code stop polling reject joiner and delete objects`() = runBlocking {
        val server = PairingTestServer()
        val old = device("OldTV", server)
        old.prepareHost()
        val qrSession = old.pairing.startQrSession(old.now)
        val qr = qrSession.qrPayload!!
        old.now += PairingLimits.OFFER_TTL_MS
        assertEquals(HostPollResult.Expired, old.pairing.pollHostSession(qrSession, old.now))
        assertTrue(qrSession.isClosed())
        assertEquals(emptyList<String>(), server.pairingPaths())
        val new = device("NewPhone", server)
        new.assertConnectionOk()
        expectPairingError(PairingError.EXPIRED) {
            new.pairing.startQrJoin(qr, PairingTestDevice.credentials, new.now)
        }

        val manualSession = old.pairing.startManualSession(old.now)
        val code = manualSession.manualCode!!
        new.now = old.now + PairingLimits.OFFER_TTL_MS
        expectPairingError(PairingError.EXPIRED) {
            new.pairing.startManualJoin(code, PairingTestDevice.credentials, new.now)
        }
        assertEquals(emptyList<String>(), server.pairingPaths())
        old.now = new.now
        assertEquals(HostPollResult.Expired, old.pairing.pollHostSession(manualSession, old.now))
    }

    @Test
    fun `server replacing offer public key is rejected by AEAD and QR match`() = runBlocking {
        val server = PairingTestServer()
        val old = device("OldTV", server)
        old.prepareHost()

        // QR: replace the offer object's pubkey -> joiner compares it with the QR and rejects.
        val qrSession = old.pairing.startQrSession(old.now)
        val qrPayload = PairingQrPayload.parse(qrSession.qrPayload!!)!!
        val attacker = PairingCrypto.generateKeyPair(random)
        val fakeOffer = PairingOffer(
            attacker.publicKey,
            qrPayload.deviceName,
            qrPayload.nonce,
            qrPayload.expiresAt,
        ).encode()
        server.objects[PairingPaths.qrOffer(qrPayload.objectId)] = fakeOffer
        val new = device("NewPhone", server)
        new.assertConnectionOk()
        expectPairingError(PairingError.OFFER_MISMATCH) {
            new.pairing.startQrJoin(qrSession.qrPayload!!, PairingTestDevice.credentials, new.now)
        }

        // Manual: replace the AEAD-sealed offer with an attacker-encrypted offer -> decrypt fails.
        val manualSession = old.pairing.startManualSession(old.now)
        val code = manualSession.manualCode!!
        val codeBytes = ManualCodeCodec.decode(code)!!
        val offerId = PairingCrypto.manualOfferObjectId(codeBytes)
        val offerPath = PairingPaths.manualOffer(offerId)
        val attackerCode = ByteArray(16).also { random.nextBytes(it) }
        val attackerKey = PairingCrypto.manualOfferKey(attackerCode)
        val attackerOffer = PairingCrypto.sealWithKey(
            attackerKey,
            PairingOffer(attacker.publicKey, "OldTV", ByteArray(16), old.now + 60_000).encode(),
            PairingCrypto.manualOfferAd(offerId),
            random,
        )
        attackerKey.fill(0)
        attackerCode.fill(0)
        server.objects[offerPath] = attackerOffer
        val new2 = device("NewPhone2", server)
        new2.assertConnectionOk()
        expectPairingError(PairingError.DECRYPT_FAILED) {
            new2.pairing.startManualJoin(code, PairingTestDevice.credentials, new2.now)
        }
        // Tampered ciphertext byte also fails AEAD.
        val validOffer = server.objects[offerPath]!!
        val flipped = validOffer.copyOf().also { it[it.size - 1] = (it[it.size - 1].toInt() xor 1).toByte() }
        server.objects[offerPath] = flipped
        expectPairingError(PairingError.DECRYPT_FAILED) {
            new2.pairing.startManualJoin(code, PairingTestDevice.credentials, new2.now)
        }
        codeBytes.fill(0)
    }

    @Test
    fun `tampered or wrong-nonce response is rejected and cannot be approved`() = runBlocking {
        val server = PairingTestServer()
        val old = device("OldTV", server)
        old.prepareHost()
        val hostSession = old.pairing.startQrSession(old.now)
        val qr = hostSession.qrPayload!!
        val objectId = PairingQrPayload.parse(qr)!!.objectId
        val responsePath = PairingPaths.qrResponse(objectId)
        val new = device("NewPhone", server)
        new.assertConnectionOk()
        new.pairing.startQrJoin(qr, PairingTestDevice.credentials, new.now)

        // Tamper response bytes -> verification fails, response discarded, approval refused.
        val valid = server.objects[responsePath]!!
        server.objects[responsePath] = valid.copyOf().also {
            it[it.size - 1] = (it[it.size - 1].toInt() xor 1).toByte()
        }
        assertEquals(HostPollResult.InvalidResponse, old.pairing.pollHostSession(hostSession, old.now))
        assertFalse(server.objects.containsKey(responsePath))
        expectPairingError(PairingError.NOT_READY) { old.pairing.approveHostSession(hostSession, old.now) }

        // Wrong nonce with untouched proof is also rejected.
        server.objects[responsePath] = valid
        val parsed = PairingResponse.parse(valid)!!
        val otherNonce = parsed.nonce.copyOf().also { it[0] = (it[0].toInt() xor 1).toByte() }
        val wrongNonce = parsed.copy(nonce = otherNonce).encode()
        server.objects[responsePath] = wrongNonce
        assertEquals(HostPollResult.InvalidResponse, old.pairing.pollHostSession(hostSession, old.now))
    }

    @Test
    fun `manual tampered response is rejected by AEAD`() = runBlocking {
        val server = PairingTestServer()
        val old = device("OldTV", server)
        old.prepareHost()
        val hostSession = old.pairing.startManualSession(old.now)
        val code = hostSession.manualCode!!
        val new = device("NewPhone", server)
        new.assertConnectionOk()
        new.pairing.startManualJoin(code, PairingTestDevice.credentials, new.now)
        val responsePath = PairingPaths.manualResponse(
            PairingCrypto.manualResponseObjectId(ManualCodeCodec.decode(code)!!),
        )
        val bytes = server.objects[responsePath]!!
        server.objects[responsePath] = bytes.copyOf().also { it[it.size - 1] = (it[it.size - 1].toInt() xor 1).toByte() }
        assertEquals(HostPollResult.InvalidResponse, old.pairing.pollHostSession(hostSession, old.now))
        expectPairingError(PairingError.NOT_READY) { old.pairing.approveHostSession(hostSession, old.now) }
    }

    @Test
    fun `pre-existing response blocks racing joiner and reject deletes objects`() = runBlocking {
        val server = PairingTestServer()
        val old = device("OldTV", server)
        old.prepareHost()

        // Race: someone already answered before the legitimate joiner.
        val qrSession = old.pairing.startQrSession(old.now)
        val objectId = PairingQrPayload.parse(qrSession.qrPayload!!)!!.objectId
        server.objects[PairingPaths.qrResponse(objectId)] = "attacker".toByteArray()
        val new = device("NewPhone", server)
        new.assertConnectionOk()
        expectPairingError(PairingError.ALREADY_RESPONDED) {
            new.pairing.startQrJoin(qrSession.qrPayload!!, PairingTestDevice.credentials, new.now)
        }
        // Host sees an invalid response and cannot approve it.
        assertEquals(HostPollResult.InvalidResponse, old.pairing.pollHostSession(qrSession, old.now))
        expectPairingError(PairingError.NOT_READY) { old.pairing.approveHostSession(qrSession, old.now) }
        old.pairing.rejectHostSession(qrSession)
        assertEquals(emptyList<String>(), server.pairingPaths())

        // Legit joiner + host rejects: objects removed, joiner sees Rejected, host closed.
        val session2 = old.pairing.startQrSession(old.now)
        val join2 = new.pairing.startQrJoin(session2.qrPayload!!, PairingTestDevice.credentials, new.now)
        val poll = old.pairing.pollHostSession(session2, old.now)
        assertTrue(poll is HostPollResult.AwaitingApproval)
        old.pairing.rejectHostSession(session2)
        assertTrue(session2.isClosed())
        assertEquals(emptyList<String>(), server.pairingPaths())
        assertEquals(JoinPollResult.Rejected, new.pairing.pollJoin(join2, new.now))
        expectPairingError(PairingError.CLOSED) { old.pairing.approveHostSession(session2, old.now) }

        // Manual race: pre-existing response -> ALREADY_RESPONDED.
        val manual = old.pairing.startManualSession(old.now)
        val code = manual.manualCode!!
        val responseId = PairingCrypto.manualResponseObjectId(ManualCodeCodec.decode(code)!!)
        server.objects[PairingPaths.manualResponse(responseId)] = "attacker".toByteArray()
        val new2 = device("NewPhone2", server)
        new2.assertConnectionOk()
        expectPairingError(PairingError.ALREADY_RESPONDED) {
            new2.pairing.startManualJoin(code, PairingTestDevice.credentials, new2.now)
        }
    }

    @Test
    fun `manual code failures are indistinguishable and rate limited`() = runBlocking {
        val server = PairingTestServer()
        val old = device("OldTV", server)
        old.prepareHost()
        val new = device("NewPhone", server)
        new.assertConnectionOk()

        val missingCode = ManualCodeCodec.encode(ByteArray(16) { (it + 1).toByte() })
        // Wrong valid code (object missing) -> generic decrypt failure.
        expectPairingError(PairingError.DECRYPT_FAILED) {
            new.pairing.startManualJoin(missingCode, PairingTestDevice.credentials, new.now)
        }
        // Malformed code -> the same error, never reveals whether an object exists.
        expectPairingError(PairingError.DECRYPT_FAILED) {
            new.pairing.startManualJoin("not-a-code", PairingTestDevice.credentials, new.now)
        }
        repeat(3) {
            expectPairingError(PairingError.DECRYPT_FAILED) {
                new.pairing.startManualJoin(missingCode, PairingTestDevice.credentials, new.now)
            }
        }
        assertEquals(0, new.pairing.manualAttemptsLeft(new.now))
        // Even a valid code is refused while locked out.
        val validSession = old.pairing.startManualSession(old.now)
        expectPairingError(PairingError.TOO_MANY_ATTEMPTS) {
            new.pairing.startManualJoin(validSession.manualCode!!, PairingTestDevice.credentials, new.now)
        }
        // After the cooldown a correct code succeeds and resets the counter.
        new.now += PairingLimits.MANUAL_LOCKOUT_MS
        val join = new.pairing.startManualJoin(
            validSession.manualCode!!,
            PairingTestDevice.credentials,
            new.now,
        )
        assertEquals(5, new.pairing.manualAttemptsLeft(new.now))
        assertNotNull(join)
    }

    @Test
    fun `preconditions block host without WebDAV and joiner already configured`() = runBlocking {
        val server = PairingTestServer()
        val fresh = device("Fresh", server)
        assertEquals(HostPrecondition.NO_WEBDAV, fresh.pairing.hostPrecondition())
        expectPairingError(PairingError.NOT_CONFIGURED) { fresh.pairing.startQrSession(fresh.now) }

        fresh.setupSync()
        assertEquals(HostPrecondition.NO_WEBDAV, fresh.pairing.hostPrecondition())
        fresh.configureWebdav()
        assertEquals(HostPrecondition.READY, fresh.pairing.hostPrecondition())
        fresh.keyManager.lock()
        assertEquals(HostPrecondition.LOCKED, fresh.pairing.hostPrecondition())
        expectPairingError(PairingError.LOCKED) { fresh.pairing.startManualSession(fresh.now) }
        assertTrue(fresh.keyManager.unlockWithPassphrase("passphrase123", fresh.now))
        assertEquals(HostPrecondition.READY, fresh.pairing.hostPrecondition())

        // Joiner already configured cannot pair as a new device.
        assertEquals(JoinerPrecondition.ALREADY_CONFIGURED, fresh.pairing.joinerPrecondition())
        val qrSession = fresh.pairing.startQrSession(fresh.now)
        expectPairingError(PairingError.ALREADY_CONFIGURED) {
            fresh.pairing.startQrJoin(qrSession.qrPayload!!, PairingTestDevice.credentials, fresh.now)
        }
        expectPairingError(PairingError.ALREADY_CONFIGURED) {
            fresh.pairing.startManualJoin("AAAAAA-AAAAAA-AAAAAA-AAAAAA-AAA", PairingTestDevice.credentials, fresh.now)
        }
    }

    @Test
    fun `webdav credential test fails on bad auth or http before pairing continues`() = runBlocking {
        val server = PairingTestServer()
        val new = device("NewPhone", server)
        val insecure = new.pairing.testCredentials("http://dav.example.com/dav", "user", "pass")
        assertTrue(insecure is WebdavTestOutcome.Failure)
        server.optionsStatus = 401
        val authFail = new.pairing.testCredentials(
            PairingTestDevice.TEST_URL,
            PairingTestDevice.TEST_USER,
            "wrong",
        )
        // 401 surfaces as AUTH through the transport; FakePairingServer returns 401 raw
        // -> HTTP_ERROR, either way it is a failure.
        assertTrue(authFail is WebdavTestOutcome.Failure)
        server.optionsStatus = 200
        val ok = new.pairing.testCredentials(
            PairingTestDevice.TEST_URL,
            PairingTestDevice.TEST_USER,
            PairingTestDevice.TEST_PASS,
        )
        assertTrue(ok is WebdavTestOutcome.Success)
    }

    @Test
    fun `attacker response yields different SAS and can be rejected before approval`() = runBlocking {
        val server = PairingTestServer()
        val old = device("OldTV", server)
        old.prepareHost()
        val hostSession = old.pairing.startQrSession(old.now)
        val qr = hostSession.qrPayload!!
        val payload = PairingQrPayload.parse(qr)!!
        val attacker = PairingCrypto.generateKeyPair(random)
        val attackerId = java.util.UUID.randomUUID().toString()
        val base = PairingResponse(
            publicKey = attacker.publicKey,
            deviceId = attackerId,
            deviceName = "Attacker",
            nonce = payload.nonce,
            expiresAt = payload.expiresAt,
        )
        val shared = PairingCrypto.agree(attacker.privateKey, payload.hostPublicKey)
        val proofKey = PairingCrypto.responseDhKey(shared, payload.nonce)
        val proof = PairingCrypto.sealWithKey(
            proofKey,
            PairingCrypto.qrResponseProofPlaintext(payload.objectId, base),
            PairingCrypto.qrResponseProofAd(payload.hostPublicKey, attacker.publicKey, payload.objectId),
            random,
        )
        proofKey.fill(0)
        server.objects[PairingPaths.qrResponse(payload.objectId)] = base.copy(proof = proof).encode()
        val poll = old.pairing.pollHostSession(hostSession, old.now)
        assertTrue(poll is HostPollResult.AwaitingApproval)
        val attackerSas = (poll as HostPollResult.AwaitingApproval).sas
        // A legitimate joiner's SAS for the same session differs from the attacker's.
        val legit = PairingCrypto.generateKeyPair(random)
        val legitShared = PairingCrypto.agree(legit.privateKey, payload.hostPublicKey)
        val legitSas = PairingCrypto.sas(legitShared, payload.hostPublicKey, legit.publicKey, payload.nonce)
        assertFalse(attackerSas == legitSas)
        // User sees the mismatch and rejects; nothing is approved or delivered.
        old.pairing.rejectHostSession(hostSession)
        assertFalse(hostSession.approved)
        assertNull(hostSession.responsePublicKey?.let { server.objects[PairingPaths.qrSealed(payload.objectId)] })
        assertEquals(emptyList<String>(), server.pairingPaths())
    }
}
