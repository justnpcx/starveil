package com.justnpcx.starveil.feature.ssh.sync

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.model.SubscriptionCredentialContract
import com.justnpcx.starveil.feature.ssh.crypto.EnvelopeKeyMaterialCipher
import com.justnpcx.starveil.feature.ssh.crypto.InMemoryKeystoreAesGcm
import com.justnpcx.starveil.feature.ssh.crypto.KeyMaterialCipher
import com.justnpcx.starveil.feature.ssh.crypto.SecretCipher
import com.justnpcx.starveil.feature.ssh.data.HostSaveRequest
import com.justnpcx.starveil.feature.ssh.data.SshDatabase
import com.justnpcx.starveil.feature.ssh.data.SshEntityTypes
import com.justnpcx.starveil.feature.ssh.data.SshStore
import com.justnpcx.starveil.feature.ssh.prefs.TerminalPrefsStore
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private class TestSecretCipher : SecretCipher {
    override fun wrap(plain: ByteArray): ByteArray =
        byteArrayOf(0x42) + plain.map { (it.toInt() xor 0x5A).toByte() }.toByteArray()

    override fun unwrap(blob: ByteArray): ByteArray {
        require(blob.isNotEmpty() && blob[0] == 0x42.toByte()) { "bad blob" }
        return blob.drop(1).map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
    }
}

private class TestSubscriptionContract : SubscriptionCredentialContract {
    var blob: ByteArray? = null
    var writes = 0
    override fun read(): ByteArray? = blob?.copyOf()
    override fun write(blob: ByteArray?): Result<Unit> = runCatching {
        writes++
        this.blob = blob?.copyOf()
    }
}

private class RecordingNotifier : SshSyncSessionNotifier {
    val deletedHosts = mutableListOf<Set<String>>()
    val changedHosts = mutableListOf<Pair<Set<String>, Set<String>>>()
    val deletedKeys = mutableListOf<Set<String>>()
    val clearedSecrets = mutableListOf<Set<String>>()
    val changedKnown = mutableListOf<Set<String>>()

    override suspend fun onHostsDeleted(hostUuids: Set<String>) {
        deletedHosts += hostUuids
    }

    override suspend fun onHostsChanged(hostUuids: Set<String>, tmuxChanged: Set<String>) {
        changedHosts += hostUuids to tmuxChanged
    }

    override suspend fun onKeysDeleted(keyUuids: Set<String>) {
        deletedKeys += keyUuids
    }

    override suspend fun onSecretsCleared(hostUuids: Set<String>) {
        clearedSecrets += hostUuids
    }

    override suspend fun onKnownHostsChanged(uuids: Set<String>) {
        changedKnown += uuids
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = android.app.Application::class)
class SshSyncServiceTest {

    private lateinit var context: Context
    private val devices = mutableListOf<Device>()
    private val fast = SshEnvelope.KdfParams(mKiB = 8 * 1024, t = 1, p = 1)

    private inner class Device(val name: String) {
        val db: SshDatabase = Room.inMemoryDatabaseBuilder(context, SshDatabase::class.java)
            .addCallback(SshDatabase.seedCallback(name, { 1_000L }))
            .allowMainThreadQueries()
            .build()
        val cipher = TestSecretCipher()
        val keystore = InMemoryKeystoreAesGcm()
        val keyCipher: KeyMaterialCipher = EnvelopeKeyMaterialCipher(keystore)
        val prefsFile = File(context.cacheDir, "prefs-${UUID.randomUUID()}.preferences_pb")
        val prefs = TerminalPrefsStore(prefsFile)
        val sub = TestSubscriptionContract()
        val notifier = RecordingNotifier()
        var now = 5_000L
        val store = SshStore(db, cipher, clock = { now }, keyCipher = keyCipher)
        val keyManager = SshSyncKeyManager(
            db = db,
            keystore = keystore,
            clock = { now },
            autoLockMillis = 30 * 60 * 1000L,
        )
        val service = SshSyncService(
            db = db,
            store = store,
            prefsStore = prefs,
            subscriptionContract = sub,
            keyManager = keyManager,
            cipher = cipher,
            keyCipher = keyCipher,
            notifier = notifier,
            clock = { now },
            aead = SshEnvelope.BcChaCha20Poly1305,
        )

        init {
            devices += this
        }

        suspend fun setup(passphrase: String = "passphrase123"): String =
            keyManager.setupSync(passphrase, fast, now).recoveryKeyText

        suspend fun export(): PreparedFileExport {
            val prepared = service.prepareFileExport(now)
            service.completeFileExport(prepared, true)
            return prepared
        }

        suspend fun import(
            bytes: ByteArray,
            passphrase: String? = null,
            newPassphrase: String? = null,
            forceOldRev: Boolean = false,
            decisions: Map<ConflictKey, ConflictChoice> = emptyMap(),
        ): SyncImportOutcome = service.importPackage(
            bytes = bytes,
            passphrase = passphrase,
            newPassphrase = newPassphrase,
            forceOldRev = forceOldRev,
            decisions = decisions,
            now = now,
        )

        fun close() {
            db.close()
            prefsFile.delete()
        }
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        devices.forEach { runCatching { it.close() } }
        devices.clear()
    }

    private fun hostReq(
        name: String,
        address: String = "10.0.0.1",
        port: Int = 22,
        username: String = "root",
        authMethod: String = "password",
        newPassword: String = "s3cret",
        saveIntent: Boolean = true,
        syncIntent: Boolean = false,
        syncEffective: Boolean = false,
    ) = HostSaveRequest(
        name = name,
        address = address,
        port = port,
        username = username,
        authMethod = authMethod,
        passwordSaveIntent = saveIntent,
        passwordSyncIntent = syncIntent,
        passwordSyncEffective = syncEffective,
        newPassword = newPassword,
        tmuxEnabled = true,
        tmuxSession = "starveil",
    )

    private suspend fun unpack(bytes: ByteArray, passphrase: String): String {
        val parsed = SshEnvelope.parse(bytes)
        val (nonce, wrapped) = parsed.header.passWrapNonce to parsed.header.passWrappedVmk
        val vmk = SshEnvelope.openPassSlot(
            wrapped, passphrase, parsed.header.kdfSalt, nonce, parsed.header.kdfParams,
        ) ?: error("wrong passphrase")
        return String(SshEnvelope.openPayload(parsed, vmk), Charsets.UTF_8)
    }

    @Test
    fun `new device import restores records prefs and adopts slots`() = runBlocking {
        val a = Device("PhoneA")
        val b = Device("PhoneB")
        val recoveryA = a.setup()
        val groupId = a.store.createGroup("Prod")
        val hostId = a.store.saveHost(hostReq("box")).uuid
        val keyId = a.store.createEd25519Key("gen")
        a.prefs.write(
            TerminalPrefsStore.TerminalPrefs(
                fontSizeDp = 14.0,
                colorScheme = "light",
                keybarPreset = "tmux",
                inputMode = "raw",
            ),
        )
        a.service.materializeLocal(a.now)
        val prepared = a.export()

        // Wrong passphrase rejected.
        val wrong = b.import(prepared.bytes, passphrase = "wrong-passphrase")
        assertTrue(wrong is SyncImportOutcome.Rejected)
        assertEquals(SyncRejectCode.WRONG_PASSPHRASE.wire, (wrong as SyncImportOutcome.Rejected).code)

        // No passphrase asks for it (new device).
        val need = b.import(prepared.bytes)
        assertTrue(need is SyncImportOutcome.NeedsPassphrase)
        assertEquals(PassphraseReason.NEW_DEVICE, (need as SyncImportOutcome.NeedsPassphrase).reason)

        val outcome = b.import(prepared.bytes, passphrase = "passphrase123")
        assertTrue(outcome is SyncImportOutcome.Completed)
        val report = (outcome as SyncImportOutcome.Completed).report
        assertTrue(report.slotAdopted)
        assertTrue(report.added >= 5)
        assertEquals(groupId, b.store.groups().single().uuid)
        assertEquals(hostId, b.store.observeHosts().first().single().uuid)
        assertEquals(keyId, b.store.keys().single().uuid)
        assertNull(b.store.key(keyId)!!.privateCiphertext) // T2 default off: no private key
        val prefs = b.prefs.read()
        assertEquals(14.0, prefs.fontSizeDp)
        assertEquals("light", prefs.colorScheme)
        assertEquals("tmux", prefs.keybarPreset)
        assertEquals("raw", prefs.inputMode)
        assertEquals(prepared.rev, b.db.syncStateDao().get()!!.maxSeenRev)
        assertTrue(b.keyManager.isUnlocked())
        // Envelope slots match adopted state.
        val stateB = b.db.syncStateDao().get()!!
        assertNotNull(SshEnvelope.RecoveryKeyCodec.decode(recoveryA))
        assertNotNull(stateB.wrappedVmkPassphrase)
        assertArrayEquals(parsedSlotOf(prepared.bytes), stateB.wrappedVmkPassphrase)
    }

    private fun parsedSlotOf(bytes: ByteArray): ByteArray = SshEnvelope.parse(bytes).header.passSlotBlob

    @Test
    fun `T2 defaults omit secrets and per-item opt-in exports only enabled items`() = runBlocking {
        val a = Device("PhoneA")
        a.setup()
        val hostId = a.store.saveHost(hostReq("box", saveIntent = true)).uuid
        val keyGen = Device("KeyGen")
        val srcKeyId = keyGen.store.createEd25519Key("src")
        val pem = keyGen.store.exportPrivateKeyOpenSsh(keyGen.store.key(srcKeyId)!!, null, "export-pass")
        val keyId = (a.store.importKey(
            "imported",
            pem.toByteArray(),
            "export-pass",
        ) as com.justnpcx.starveil.feature.ssh.data.KeyImportOutcome.Created).uuid
        a.sub.blob = "{\"v\":1,\"subscriptions\":[{\"name\":\"S\",\"url\":\"http://127.0.0.1:1/sub\"}]}".toByteArray()
        a.service.materializeLocal(a.now)

        // Default: subscription switch off, key opt-in off, host sync off.
        val defaultPkg = a.export()
        val defaultJson = unpack(defaultPkg.bytes, "passphrase123")
        assertFalse(defaultJson.contains("s3cret"))
        assertFalse(defaultJson.contains("BEGIN PRIVATE KEY"))
        assertFalse(defaultJson.contains("blob_base64"))
        assertFalse(defaultJson.contains("subscription"))

        // Enable host password sync, key sync opt-in, subscription switch.
        a.store.saveHost(
            hostReq("box", saveIntent = true, syncIntent = true, syncEffective = true).copy(uuid = hostId, newPassword = ""),
        )
        a.store.setSyncOptIn(keyId, true)
        a.service.setSubscriptionSyncEnabled(true, a.now)
        val onPkg = a.export()
        val onJson = unpack(onPkg.bytes, "passphrase123")
        assertTrue(onJson.contains("s3cret"))
        assertTrue(onJson.contains("BEGIN PRIVATE KEY") || onJson.contains("private_key"))
        assertTrue(onJson.contains("blob_base64"))
        assertTrue(onPkg.report.recordCount > defaultPkg.report.recordCount)
        assertEquals(0, onPkg.report.secretSkippedEffectiveOff)
    }

    @Test
    fun `fork conflict requires decision and both devices converge`() = runBlocking {
        val a = Device("PhoneA")
        val b = Device("PhoneB")
        a.setup()
        b.setup()
        val hostId = a.store.saveHost(
            hostReq("original", saveIntent = false, newPassword = "", syncIntent = false, syncEffective = false),
        ).uuid
        val p1 = a.export()
        assertTrue(b.import(p1.bytes, passphrase = "passphrase123") is SyncImportOutcome.Completed)

        // Both edit offline.
        a.store.saveHost(
            hostReq("fromA", saveIntent = false, newPassword = "", syncIntent = false, syncEffective = false)
                .copy(uuid = hostId),
        )
        b.store.saveHost(
            hostReq("fromB", saveIntent = false, newPassword = "", syncIntent = false, syncEffective = false)
                .copy(uuid = hostId),
        )
        val pkgA = a.export()
        val pkgB = b.export()

        val conflict = a.import(pkgB.bytes)
        assertTrue(conflict is SyncImportOutcome.NeedsDecision)
        conflict as SyncImportOutcome.NeedsDecision
        val item = conflict.conflicts.single()
        assertEquals(ConflictKind.RECORD_FORK, item.kind)
        assertEquals(ConflictKey(SshEntityTypes.HOST, hostId), item.key)
        // Cancel leaves local untouched.
        assertTrue(a.service.cancelImport(conflict.token) is SyncImportOutcome.Cancelled)
        assertEquals("fromA", a.store.host(hostId)!!.name)

        // Resolve: use incoming.
        val retry = a.import(pkgB.bytes)
        assertTrue(retry is SyncImportOutcome.NeedsDecision)
        val resolved = a.service.resolveImport(
            (retry as SyncImportOutcome.NeedsDecision).token,
            mapOf(ConflictKey(SshEntityTypes.HOST, hostId) to ConflictChoice.USE_INCOMING),
            null,
            a.now,
        )
        assertTrue(resolved is SyncImportOutcome.Completed)
        assertEquals("fromB", a.store.host(hostId)!!.name)
        assertEquals(1, (resolved as SyncImportOutcome.Completed).report.conflictsResolved)

        // Peer sees its own hash in the decision version chain → fast-forward/skip, no conflict.
        val pkgA2 = a.export()
        val peer = b.import(pkgA2.bytes)
        assertTrue(peer is SyncImportOutcome.Completed)
        assertEquals("fromB", b.store.host(hostId)!!.name)
    }

    @Test
    fun `tombstone propagates and old package cannot resurrect`() = runBlocking {
        val a = Device("PhoneA")
        val b = Device("PhoneB")
        a.setup()
        b.setup()
        val hostId = a.store.saveHost(hostReq("gone", saveIntent = false)).uuid
        val p1 = a.export()
        assertTrue(b.import(p1.bytes, passphrase = "passphrase123") is SyncImportOutcome.Completed)

        a.store.deleteHost(hostId)
        val p2 = a.export()
        val out = b.import(p2.bytes)
        assertTrue(out is SyncImportOutcome.Completed)
        assertEquals(1, (out as SyncImportOutcome.Completed).report.deleted)
        assertNull(b.store.host(hostId))
        assertTrue(b.store.tombstones().any { it.entityType == SshEntityTypes.HOST && it.uuid == hostId })
        assertTrue(b.notifier.deletedHosts.isNotEmpty())

        // Old package (rev < max_seen_rev) without force asks for confirmation.
        val old = b.import(p1.bytes)
        assertTrue(old is SyncImportOutcome.NeedsOldRevConfirm)
        val forced = b.import(p1.bytes, forceOldRev = true)
        assertTrue(forced is SyncImportOutcome.Completed)
        val forcedReport = (forced as SyncImportOutcome.Completed).report
        assertTrue(forcedReport.oldPackageSlotsNotAdopted)
        // Old package cannot resurrect the deleted record.
        assertNull(b.store.host(hostId))
    }

    @Test
    fun `pref materialization versions per key and applies tombstones`() = runBlocking {
        val a = Device("PhoneA")
        val b = Device("PhoneB")
        a.setup()
        b.setup()
        a.prefs.writeRaw("term_font_family", "fira-code")
        a.service.materializeLocal(a.now)
        val p1 = a.export()
        assertTrue(b.import(p1.bytes, passphrase = "passphrase123") is SyncImportOutcome.Completed)
        assertEquals("fira-code", b.prefs.read().fontFamily)

        // Change back and forth between snapshots produces no extra version.
        val before = a.db.syncStateDao().get()!!.lamportCounter
        a.prefs.writeRaw("term_font_family", "jetbrains-mono")
        a.prefs.writeRaw("term_font_family", "fira-code")
        a.service.materializeLocal(a.now)
        assertEquals(before, a.db.syncStateDao().get()!!.lamportCounter)

        // Clear pref → tombstone materialized; peer clears value.
        a.prefs.removeRaw("term_font_family")
        a.service.materializeLocal(a.now)
        val p2 = a.export()
        assertTrue(unpack(p2.bytes, "passphrase123").contains("tombstones"))
        val out = b.import(p2.bytes)
        assertTrue(out is SyncImportOutcome.Completed)
        // b has no explicit value now → defaults.
        assertEquals("jetbrains-mono", b.prefs.read().fontFamily)
        assertNull(b.prefs.explicitSnapshot()["term_font_family"])
    }

    @Test
    fun `subscription materialization respects local T2 switch and does not propagate switch`() = runBlocking {
        val a = Device("PhoneA")
        val b = Device("PhoneB")
        a.setup()
        b.setup()
        a.sub.blob = "{\"v\":1,\"subscriptions\":[{\"name\":\"S\",\"url\":\"http://127.0.0.1:1/sub\"}]}".toByteArray()
        a.service.setSubscriptionSyncEnabled(true, a.now)
        val p1 = a.export()
        assertTrue(unpack(p1.bytes, "passphrase123").contains("blob_base64"))

        // b switch default off: incoming subscription record skipped, not applied.
        val out = b.import(p1.bytes, passphrase = "passphrase123")
        assertTrue(out is SyncImportOutcome.Completed)
        assertTrue((out as SyncImportOutcome.Completed).report.skippedSubscription)
        assertNull(b.sub.blob)
        assertEquals(0, b.db.syncStateDao().get()!!.subscriptionSyncEnabled)
        // Envelope contains no switch field.
        assertFalse(unpack(p1.bytes, "passphrase123").contains("subscription_sync_enabled"))

        // Turn b switch on and re-import: record applied.
        b.service.setSubscriptionSyncEnabled(true, b.now)
        val out2 = b.import(p1.bytes, forceOldRev = true)
        assertTrue(out2 is SyncImportOutcome.Completed)
        assertNotNull(b.sub.blob)
        assertEquals(
            "{\"v\":1,\"subscriptions\":[{\"name\":\"S\",\"url\":\"http://127.0.0.1:1/sub\"}]}",
            String(b.sub.blob!!),
        )
    }

    @Test
    fun `password change propagates via secret_rev and is applied only at matching rev`() = runBlocking {
        val a = Device("PhoneA")
        val b = Device("PhoneB")
        a.setup()
        b.setup()
        val hostId = a.store.saveHost(
            hostReq("box", syncIntent = true, syncEffective = true, newPassword = "first-pass"),
        ).uuid
        val p1 = a.export()
        assertTrue(unpack(p1.bytes, "passphrase123").contains("first-pass"))
        val out = b.import(p1.bytes, passphrase = "passphrase123")
        assertTrue(out is SyncImportOutcome.Completed)
        val report = (out as SyncImportOutcome.Completed).report
        assertEquals(1, report.secretApplied)
        assertEquals("first-pass", b.store.decryptPassword(b.store.host(hostId)!!))
        // Imported new record: intent follows (sync=1), effective stays off (new record).
        val hostB = b.store.host(hostId)!!
        assertEquals(1, hostB.passwordSync)
        assertEquals(0, hostB.passwordSyncEffective)
        assertTrue(report.securityPending.any { it.field == "password_sync" })

        // Change only the password on A (no other field); new secret_rev propagates.
        val revBefore = a.store.host(hostId)!!.secretRev
        a.store.saveHost(
            hostReq("box", syncIntent = true, syncEffective = true, newPassword = "second-pass").copy(uuid = hostId),
        )
        val revAfter = a.store.host(hostId)!!.secretRev
        assertFalse(revBefore == revAfter)
        val p2 = a.export()
        val json2 = unpack(p2.bytes, "passphrase123")
        assertTrue(json2.contains("second-pass"))
        // Hash input does not contain the secret plaintext or fingerprint.
        assertFalse(json2.contains("first-pass"))

        // B (intent on, effective off) does not export its secret; report counts mismatch.
        val pB = b.export()
        assertFalse(unpack(pB.bytes, "passphrase123").contains("first-pass"))
        assertEquals(1, pB.report.secretSkippedEffectiveOff)

        // Confirm effective on B then import A's new package → password updated.
        b.store.saveHost(
            hostReq("box", syncIntent = true, syncEffective = true, newPassword = "").copy(uuid = hostId),
        )
        val out2 = b.import(p2.bytes)
        assertTrue(out2 is SyncImportOutcome.Completed)
        assertEquals("second-pass", b.store.decryptPassword(b.store.host(hostId)!!))
        assertEquals(revAfter, b.store.host(hostId)!!.secretRevLocal)
    }

    @Test
    fun `revocation rotates vmk passphrase and recovery key so old credentials fail`() = runBlocking {
        val a = Device("PhoneA")
        a.setup()
        val oldRecovery = a.keyManager.viewRecoveryKey()!!
        val hostId = a.store.saveHost(hostReq("box", saveIntent = false)).uuid
        val oldPkg = a.export()
        val oldVmk = a.keyManager.currentVmk()!!
        val newRecovery = a.service.revokeDevice(
            deviceId = a.store.selfDevice().deviceId,
            newPassphrase = "brand-new-passphrase",
            oldPassphrase = "passphrase123",
            now = a.now,
        )
        assertTrue(newRecovery.rotated)
        assertNotNull(newRecovery.newRecoveryKeyText)
        assertTrue(newRecovery.newRecoveryKeyText != oldRecovery)
        val newVmk = a.keyManager.currentVmk()!!
        assertFalse(oldVmk.contentEquals(newVmk))
        val newPkg = a.export()
        // Old passphrase cannot open new envelope's pass slot.
        assertNull(
            SshEnvelope.openPassSlot(
                SshEnvelope.parse(newPkg.bytes).header.passWrappedVmk,
                "passphrase123",
                SshEnvelope.parse(newPkg.bytes).header.kdfSalt,
                SshEnvelope.parse(newPkg.bytes).header.passWrapNonce,
                fast,
            ),
        )
        // Old recovery key cannot open new envelope's recovery slot.
        val oldKeyBytes = SshEnvelope.RecoveryKeyCodec.decode(oldRecovery)!!
        val parsedNew = SshEnvelope.parse(newPkg.bytes)
        assertNull(
            SshEnvelope.openRecoverySlot(
                parsedNew.header.recoveryWrappedVmk,
                oldKeyBytes,
                parsedNew.header.recoverySalt,
                parsedNew.header.recoveryWrapNonce,
            ),
        )
        // New passphrase and new recovery key open it.
        val opened = SshEnvelope.openPassSlot(
            parsedNew.header.passWrappedVmk,
            "brand-new-passphrase",
            parsedNew.header.kdfSalt,
            parsedNew.header.passWrapNonce,
            parsedNew.header.kdfParams,
        )
        assertNotNull(opened)
        val openedRecovery = SshEnvelope.openRecoverySlot(
            parsedNew.header.recoveryWrappedVmk,
            SshEnvelope.RecoveryKeyCodec.decode(newRecovery.newRecoveryKeyText!!)!!,
            parsedNew.header.recoverySalt,
            parsedNew.header.recoveryWrapNonce,
        )
        assertArrayEquals(opened, openedRecovery)

        // Second device with old VMK imports old package forced: records merge,
        // slots not adopted; importing new package requires new passphrase.
        val b = Device("PhoneB")
        assertTrue(b.import(oldPkg.bytes, passphrase = "passphrase123") is SyncImportOutcome.Completed)
        val oldStateB = b.db.syncStateDao().get()!!
        // Advance B's rev watermark so oldPkg is an old package.
        b.export()
        val forcedOld = b.import(oldPkg.bytes, passphrase = "passphrase123", forceOldRev = true)
        assertTrue(forcedOld is SyncImportOutcome.Completed)
        assertTrue((forcedOld as SyncImportOutcome.Completed).report.oldPackageSlotsNotAdopted)
        assertEquals(oldStateB.wrappedVmkPassphrase!!.toList(), b.db.syncStateDao().get()!!.wrappedVmkPassphrase!!.toList())
        val rejectedOldPass = b.import(newPkg.bytes, passphrase = "passphrase123")
        assertTrue(rejectedOldPass is SyncImportOutcome.Rejected)
        val acceptedNew = b.import(newPkg.bytes, newPassphrase = "brand-new-passphrase")
        assertTrue(acceptedNew is SyncImportOutcome.Completed)
        assertNotNull(b.store.host(hostId))
    }

    @Test
    fun `known_host deterministic uuid merges independent tofu on two devices`() = runBlocking {
        val a = Device("PhoneA")
        val b = Device("PhoneB")
        a.setup()
        b.setup()
        val fp = "SHA256:abcdefghijklmnopqrstuvwxyz0123456789ABCDEFG"
        val pinA = a.store.upsertKnownHostPin("Example.COM.", 22, "SSH-ED25519", fp, "local", 100L)
        val pinB = b.store.upsertKnownHostPin("example.com", 22, "ssh-ed25519", fp, "local", 100L)
        assertEquals(pinA.uuid, pinB.uuid)
        val pA = a.export()
        val out = b.import(pA.bytes, passphrase = "passphrase123")
        assertTrue(out is SyncImportOutcome.Completed)
        val hostsB = b.store.knownHosts("example.com")
        assertEquals(1, hostsB.size)
        assertEquals(fp, hostsB.single().fingerprint)
        // Same content hash → skip, trust_source local kept.
        assertEquals("local", hostsB.single().trustSource)
    }

    @Test
    fun `locked sync rejects export without consuming rev and keeps pending until unlock`() = runBlocking {
        val a = Device("PhoneA")
        a.setup()
        a.store.saveHost(hostReq("box", saveIntent = false))
        val before = a.db.syncStateDao().get()!!
        assertEquals(0, before.rev)
        assertEquals(1, before.pendingUpload)

        a.keyManager.lock()
        assertEquals(SyncLockState.LOCKED, a.keyManager.lockState.value)
        var code: String? = null
        try {
            a.service.prepareFileExport(a.now)
        } catch (e: SshSyncRejectedException) {
            code = e.code.wire
        }
        assertEquals("locked", code)
        val lockedState = a.db.syncStateDao().get()!!
        assertEquals(0, lockedState.rev)
        assertEquals(1, lockedState.pendingUpload)

        // Unlock resumes export; file export never clears pending_upload.
        assertTrue(a.keyManager.unlockWithPassphrase("passphrase123"))
        val prepared = a.service.prepareFileExport(a.now)
        assertEquals(1, prepared.rev)
        a.service.completeFileExport(prepared, true)
        val after = a.db.syncStateDao().get()!!
        assertEquals(1, after.rev)
        assertEquals(1, after.maxSeenRev)
        assertEquals(1, after.pendingUpload)
    }
}
