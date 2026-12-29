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
import com.justnpcx.starveil.feature.ssh.data.AncestorChain
import com.justnpcx.starveil.feature.ssh.data.HostSaveRequest
import com.justnpcx.starveil.feature.ssh.data.SshContentHash
import com.justnpcx.starveil.feature.ssh.data.SshDatabase
import com.justnpcx.starveil.feature.ssh.data.SshEntityTypes
import com.justnpcx.starveil.feature.ssh.data.SshStore
import com.justnpcx.starveil.feature.ssh.data.SshValidationException
import com.justnpcx.starveil.feature.ssh.prefs.TerminalPrefsStore
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private class MergeSecretCipher : SecretCipher {
    override fun wrap(plain: ByteArray): ByteArray =
        byteArrayOf(0x42) + plain.map { (it.toInt() xor 0x5A).toByte() }.toByteArray()

    override fun unwrap(blob: ByteArray): ByteArray {
        require(blob.isNotEmpty() && blob[0] == 0x42.toByte()) { "bad blob" }
        return blob.drop(1).map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
    }
}

private class MergeSubscriptionContract : SubscriptionCredentialContract {
    var blob: ByteArray? = null
    var writes = 0
    var failNext = false
    override fun read(): ByteArray? = blob?.copyOf()
    override fun write(blob: ByteArray?): Result<Unit> = runCatching {
        if (failNext) {
            failNext = false
            error("write rejected")
        }
        writes++
        this.blob = blob?.copyOf()
    }
}

private class MergeNotifier : SshSyncSessionNotifier {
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
class SshSyncMergeTest {

    private lateinit var context: Context
    private val devices = mutableListOf<Device>()
    private val fast = SshEnvelope.KdfParams(mKiB = 8 * 1024, t = 1, p = 1)
    private val deviceUuid = "11111111-2222-3333-4444-555555555555"

    private inner class Device(val name: String, private val fault: ((String) -> Unit)? = null) {
        val db: SshDatabase = Room.inMemoryDatabaseBuilder(context, SshDatabase::class.java)
            .addCallback(SshDatabase.seedCallback(name, { 1_000L }))
            .allowMainThreadQueries()
            .build()
        val cipher = MergeSecretCipher()
        val keystore = InMemoryKeystoreAesGcm()
        val keyCipher: KeyMaterialCipher = EnvelopeKeyMaterialCipher(keystore)
        val prefsFile = File(context.cacheDir, "prefs-${UUID.randomUUID()}.preferences_pb")
        val prefs = TerminalPrefsStore(prefsFile)
        val sub = MergeSubscriptionContract()
        val notifier = MergeNotifier()
        var now = 5_000L
        val store = SshStore(db, cipher, clock = { now }, keyCipher = keyCipher)
        val keyManager = SshSyncKeyManager(
            db = db,
            keystore = keystore,
            clock = { now },
            autoLockMillis = 30 * 60 * 1000L,
        )
        val service = newService(fault)

        fun newService(faultHook: ((String) -> Unit)?): SshSyncService = SshSyncService(
            db = db,
            store = store,
            prefsStore = prefs,
            subscriptionContract = sub,
            keyManager = keyManager,
            cipher = cipher,
            keyCipher = keyCipher,
            notifier = notifier,
            clock = { now },
            fault = faultHook,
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

        fun sealPayload(
            payload: WirePayload,
            headerRev: Long = payload.rev,
            headerDeviceId: UUID? = null,
            aead: SshEnvelope.AeadCipher = SshEnvelope.BcChaCha20Poly1305,
        ): ByteArray {
            val headerDevice = headerDeviceId
                ?: UUID.fromString(runBlocking { store.selfDevice().deviceId })
            val effective = if (payload.deviceId.isEmpty()) {
                payload.copy(deviceId = headerDevice.toString())
            } else {
                payload
            }
            val json = String(SshSyncPayloadCodec.encode(effective), Charsets.UTF_8)
            return sealJson(json, headerRev, headerDevice, aead)
        }

        fun sealJson(
            json: String,
            headerRev: Long,
            headerDeviceId: UUID? = null,
            aead: SshEnvelope.AeadCipher = SshEnvelope.BcChaCha20Poly1305,
        ): ByteArray {
            val headerDevice = headerDeviceId
                ?: UUID.fromString(runBlocking { store.selfDevice().deviceId })
            val state = runBlocking { db.syncStateDao().get()!! }
            val vmk = keyManager.currentVmk() ?: error("locked")
            try {
                return SshEnvelope.seal(
                    rev = headerRev,
                    deviceId = headerDevice,
                    createdAt = now,
                    payloadPlaintext = json.toByteArray(Charsets.UTF_8),
                    vmk = vmk,
                    passSlotBlob = state.wrappedVmkPassphrase!!,
                    recoverySlotBlob = state.wrappedVmkRecovery ?: ByteArray(SshEnvelope.SLOT_LEN),
                    kdfSalt = state.kdfSalt!!,
                    recoverySalt = state.recoverySalt ?: ByteArray(SshEnvelope.SALT_LEN),
                    kdfParams = SshEnvelope.KdfParams.parseJson(state.kdfParams),
                    aead = aead,
                )
            } finally {
                vmk.fill(0)
            }
        }

        suspend fun unpack(bytes: ByteArray, passphrase: String = "passphrase123"): String {
            val parsed = SshEnvelope.parse(bytes)
            val vmk = SshEnvelope.openPassSlot(
                parsed.header.passWrappedVmk,
                passphrase,
                parsed.header.kdfSalt,
                parsed.header.passWrapNonce,
                parsed.header.kdfParams,
            ) ?: error("wrong passphrase")
            return String(SshEnvelope.openPayload(parsed, vmk), Charsets.UTF_8)
        }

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

    // ---------------------------------------------------------- payload craft

    private fun sync(
        hash: String,
        lamport: Long = 1,
        parent: String? = null,
        ancestors: List<String> = emptyList(),
        updatedAt: Long = 1_000L,
    ) = WireSync(
        lamport = lamport,
        deviceId = deviceUuid,
        parentHash = parent,
        ancestorHashes = ancestors,
        contentHash = hash,
        updatedAt = updatedAt,
    )

    private fun sign(
        type: String,
        uuid: String,
        fields: Map<String, Any?>,
        lamport: Long = 1,
        parent: String? = null,
        ancestors: List<String> = emptyList(),
        updatedAt: Long = 1_000L,
    ): WireRecord {
        val placeholder = WireRecord(type, uuid, fields, sync("0".repeat(64), lamport, parent, ancestors, updatedAt))
        val hash = SshContentHash.compute(type, uuid, SshSyncPayloadCodec.hashFieldsFor(placeholder))
        return placeholder.copy(sync = sync(hash, lamport, parent, ancestors, updatedAt))
    }

    private fun hostFields(
        name: String = "box",
        address: String = "10.0.0.1",
        username: String = "root",
        route: String = "direct",
        authMethod: String = "password",
        passwordSaveIntent: Int = 1,
        passwordSync: Int = 0,
        secretRev: String? = null,
        session: String = "starveil",
        groupUuid: String? = null,
        keyUuid: String? = null,
    ) = mapOf(
        "group_uuid" to groupUuid,
        "name" to name,
        "address" to address,
        "port" to 22,
        "username" to username,
        "route" to route,
        "node_name" to null,
        "node_server" to null,
        "node_port" to null,
        "auth_method" to authMethod,
        "key_uuid" to keyUuid,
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

    private fun prefFields(key: String, valueJson: String) = mapOf(
        "key" to key,
        "value_json" to valueJson,
    )

    private fun payload(
        rev: Long,
        records: List<WireRecord> = emptyList(),
        tombstones: List<WireTombstone> = emptyList(),
        schemaVer: Int = 3,
        deviceId: String = "",
        devices: List<WireDevice> = emptyList(),
    ) = WirePayload(
        schemaVer = schemaVer,
        rev = rev,
        deviceId = deviceId,
        deviceName = "PhoneA",
        records = records,
        tombstones = tombstones,
        devices = devices,
    )

    // ------------------------------------------------------------- F-1 tests

    @Test
    fun `new device restores all prefs item by item and recovery key unlocks`() = runBlocking {
        val a = Device("PhoneA")
        val b = Device("PhoneB")
        val recoveryA = a.setup()
        a.prefs.write(
            TerminalPrefsStore.TerminalPrefs(
                fontSizeDp = 15.0,
                fontFamily = "fira-code",
                colorScheme = "light",
                keybarPreset = "minimal",
                keybarCtrlB = false,
                keybarAlt = false,
                inputMode = "raw",
            ),
        )
        val pkg = a.export()
        assertTrue(b.import(pkg.bytes, passphrase = "passphrase123") is SyncImportOutcome.Completed)
        val prefs = b.prefs.read()
        assertEquals(15.0, prefs.fontSizeDp)
        assertEquals("fira-code", prefs.fontFamily)
        assertEquals("light", prefs.colorScheme)
        assertEquals("minimal", prefs.keybarPreset)
        assertEquals(false, prefs.keybarCtrlB)
        assertEquals(false, prefs.keybarAlt)
        assertEquals("raw", prefs.inputMode)

        // Clear-data style fresh install with a brand new Keystore: only the
        // passphrase or recovery key can open the package.
        val c = Device("PhoneC")
        val out = c.import(pkg.bytes, passphrase = "passphrase123")
        assertTrue(out is SyncImportOutcome.Completed)
        assertTrue((out as SyncImportOutcome.Completed).report.slotAdopted)
        c.keyManager.lock()
        assertTrue(c.keyManager.unlockWithRecoveryKey(recoveryA, c.now))
        assertTrue(c.keyManager.isUnlocked())
    }

    @Test
    fun `header payload rev and device mismatch rejected with state untouched`() = runBlocking {
        val a = Device("PhoneA")
        val b = Device("PhoneB")
        a.setup()
        b.setup()
        a.store.saveHost(hostReq("box", saveIntent = false, newPassword = ""))
        val valid = a.export()
        val json = a.unpack(valid.bytes)
        val decoded = SshSyncPayloadCodec.decode(json.toByteArray())

        val revMismatch = a.sealPayload(decoded.copy(rev = decoded.rev + 1), headerRev = decoded.rev)
        val r1 = b.import(revMismatch, passphrase = "passphrase123")
        assertTrue(r1 is SyncImportOutcome.Rejected)
        assertEquals(SyncRejectCode.HEADER_PAYLOAD_MISMATCH.wire, (r1 as SyncImportOutcome.Rejected).code)

        val devMismatch = a.sealPayload(
            decoded.copy(deviceId = UUID.randomUUID().toString()),
            headerRev = decoded.rev,
            headerDeviceId = UUID.fromString(decoded.deviceId),
        )
        val r2 = b.import(devMismatch, passphrase = "passphrase123")
        assertTrue(r2 is SyncImportOutcome.Rejected)
        assertEquals(SyncRejectCode.HEADER_PAYLOAD_MISMATCH.wire, (r2 as SyncImportOutcome.Rejected).code)

        val stateB = b.db.syncStateDao().get()!!
        assertEquals(0, stateB.maxSeenRev)
        assertEquals(0, stateB.webdavHeadRev)
        assertNull(stateB.lastHeadHash)
        assertTrue(b.db.hostDao().getAll().isEmpty())
    }

    @Test
    fun `forward compatibility rejects newer schema unknown entity enum pref key with state untouched`() = runBlocking {
        val a = Device("PhoneA")
        val b = Device("PhoneB")
        a.setup()
        b.setup()
        val stateBefore = b.db.syncStateDao().get()!!
        val passBefore = stateBefore.wrappedVmkPassphrase!!.copyOf()
        val recBefore = stateBefore.wrappedVmkRecovery!!.copyOf()
        val saltBefore = stateBefore.kdfSalt!!.copyOf()

        val schemaNewer = a.sealPayload(payload(rev = 2, schemaVer = 4))
        val unknownEntity = a.sealPayload(
            payload(rev = 2, records = listOf(WireRecord("future_entity", "u1", mapOf("x" to 1), sync("0".repeat(64))))),
        )
        val unknownEnum = a.sealPayload(
            payload(rev = 2, records = listOf(sign(SshEntityTypes.HOST, "host-1", hostFields(route = "quantum")))),
        )
        val unknownPref = a.sealPayload(
            payload(rev = 2, records = listOf(sign(SshEntityTypes.PREF, "future_pref", prefFields("future_pref", "1")))),
        )

        for (bytes in listOf(schemaNewer, unknownEntity, unknownEnum, unknownPref)) {
            val out = b.import(bytes, passphrase = "passphrase123")
            assertTrue(out is SyncImportOutcome.Rejected)
            assertEquals(SyncRejectCode.UPGRADE_REQUIRED.wire, (out as SyncImportOutcome.Rejected).code)
        }
        val stateAfter = b.db.syncStateDao().get()!!
        assertEquals(0, stateAfter.maxSeenRev)
        assertEquals(0, stateAfter.webdavHeadRev)
        assertNull(stateAfter.lastHeadHash)
        assertArrayEquals(passBefore, stateAfter.wrappedVmkPassphrase)
        assertArrayEquals(recBefore, stateAfter.wrappedVmkRecovery)
        assertArrayEquals(saltBefore, stateAfter.kdfSalt)
    }

    // ------------------------------------------------------------- F-2 tests

    @Test
    fun `T2 off retains metadata without tombstone and re enable materializes changes`() = runBlocking {
        val a = Device("PhoneA")
        a.setup()
        a.sub.blob = "{\"v\":1,\"subscriptions\":[{\"name\":\"S\",\"url\":\"http://127.0.0.1:1/v1\"}]}".toByteArray()
        a.service.setSubscriptionSyncEnabled(true, a.now)
        val meta1 = a.db.syncBlobDao().get("subscription")!!
        val p1 = a.export()
        assertTrue(a.unpack(p1.bytes).contains("blob_base64"))

        // Turn T2 off: metadata retained, no tombstone, not exported.
        a.service.setSubscriptionSyncEnabled(false, a.now)
        a.service.materializeLocal(a.now)
        assertNotNull(a.db.syncBlobDao().get("subscription"))
        assertTrue(a.store.tombstones().none { it.entityType == SshEntityTypes.SUBSCRIPTION })
        val offPkg = a.export()
        assertFalse(a.unpack(offPkg.bytes).contains("blob_base64"))

        // Change blob while T2 is off, then re-enable: new version links chain.
        a.sub.blob = "{\"v\":1,\"subscriptions\":[{\"name\":\"S\",\"url\":\"http://127.0.0.1:1/v2\"}]}".toByteArray()
        a.service.materializeLocal(a.now)
        assertEquals(meta1.contentHash, a.db.syncBlobDao().get("subscription")!!.contentHash)
        a.service.setSubscriptionSyncEnabled(true, a.now)
        val meta2 = a.db.syncBlobDao().get("subscription")!!
        assertNotEquals(meta1.contentHash, meta2.contentHash)
        assertEquals(meta1.contentHash, meta2.parentHash)
        assertTrue(AncestorChain.decode(meta2.ancestorHashes).contains(meta1.contentHash))
        val onPkg = a.export()
        assertTrue(a.unpack(onPkg.bytes).contains("blob_base64"))
    }

    @Test
    fun `security switch downgrade reported on import and not propagated back`() = runBlocking {
        val a = Device("PhoneA")
        val b = Device("PhoneB")
        a.setup()
        b.setup()
        val hostId = a.store.saveHost(
            hostReq("box", syncIntent = true, syncEffective = true, newPassword = "pw"),
        ).uuid
        val p1 = a.export()
        val out = b.import(p1.bytes, passphrase = "passphrase123")
        assertTrue(out is SyncImportOutcome.Completed)
        val report = (out as SyncImportOutcome.Completed).report
        assertEquals(1, report.securityPending.count { it.entityType == SshEntityTypes.HOST && it.field == "password_sync" })
        val hostB = b.store.host(hostId)!!
        assertEquals(1, hostB.passwordSync)
        assertEquals(0, hostB.passwordSyncEffective)

        // B exports: intent stays in payload, effective is local-only.
        val pB = b.export()
        val jsonB = b.unpack(pB.bytes)
        assertFalse(jsonB.contains("password_sync_effective"))
        // A imports B's package: hash equal skip, A's effective stays on.
        val outA = a.import(pB.bytes)
        assertTrue(outA is SyncImportOutcome.Completed)
        assertTrue((outA as SyncImportOutcome.Completed).report.securityPending.isEmpty())
        assertEquals(1, a.store.host(hostId)!!.passwordSyncEffective)

        // Local tap on (effective-only confirmation) produces no new version.
        val before = b.store.host(hostId)!!.sync
        val outcome = b.store.saveHost(
            hostReq("box", syncIntent = true, syncEffective = true, newPassword = "").copy(uuid = hostId),
        )
        assertFalse(outcome.versioned)
        assertEquals(before.contentHash, b.store.host(hostId)!!.sync.contentHash)
        assertEquals(1, b.store.host(hostId)!!.passwordSyncEffective)
    }

    // ------------------------------------------------------------- F-3 tests

    @Test
    fun `offline two step edits fast forward and local descendant skip keeps local edit`() = runBlocking {
        val a = Device("PhoneA")
        val b = Device("PhoneB")
        a.setup()
        b.setup()
        val hostId = a.store.saveHost(hostReq("base", saveIntent = false, newPassword = "")).uuid
        val p1 = a.export()
        assertTrue(b.import(p1.bytes, passphrase = "passphrase123") is SyncImportOutcome.Completed)

        a.store.saveHost(hostReq("step1", saveIntent = false, newPassword = "").copy(uuid = hostId))
        a.store.saveHost(hostReq("step2", saveIntent = false, newPassword = "").copy(uuid = hostId))
        val p2 = a.export()
        val ff = b.import(p2.bytes)
        assertTrue(ff is SyncImportOutcome.Completed)
        val report = (ff as SyncImportOutcome.Completed).report
        assertEquals(0, report.conflictsResolved)
        assertEquals(0, report.conflictsPending)
        assertEquals("step2", b.store.host(hostId)!!.name)

        // B edits further; importing the older p2 again is a local-descendant skip.
        b.store.saveHost(hostReq("b-local", saveIntent = false, newPassword = "").copy(uuid = hostId))
        val skip = b.import(p2.bytes)
        assertTrue(skip is SyncImportOutcome.Completed)
        assertTrue((skip as SyncImportOutcome.Completed).report.skipped >= 1)
        assertEquals("b-local", b.store.host(hostId)!!.name)
    }

    @Test
    fun `known host clear tombstone propagates and re tofu resurrection converges`() = runBlocking {
        val a = Device("PhoneA")
        val b = Device("PhoneB")
        a.setup()
        b.setup()
        val fp1 = "SHA256:aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
        val fp2 = "SHA256:bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"
        a.store.upsertKnownHostPin("example.com", 22, "ssh-ed25519", fp1, "local", 100L)
        val p1 = a.export()
        assertTrue(b.import(p1.bytes, passphrase = "passphrase123") is SyncImportOutcome.Completed)
        assertEquals(fp1, b.store.knownHosts("example.com").single().fingerprint)

        assertEquals(1, a.store.clearKnownHosts("example.com"))
        val p2 = a.export()
        val del = b.import(p2.bytes)
        assertTrue(del is SyncImportOutcome.Completed)
        assertEquals(1, (del as SyncImportOutcome.Completed).report.deleted)
        assertTrue(b.store.knownHosts("example.com").isEmpty())
        assertTrue(b.store.tombstones().any { it.entityType == SshEntityTypes.KNOWN_HOST })

        // Re-TOFU on B after clearing: natural-key resurrection merges the
        // tombstone chain and removes the tombstone in the same transaction.
        val newPin = b.store.upsertKnownHostPin("example.com", 22, "ssh-ed25519", fp2, "local", 200L)
        assertTrue(newPin.sync.parentHash != null)
        assertTrue(AncestorChain.decode(newPin.sync.ancestorHashes).contains(newPin.sync.parentHash))
        assertTrue(b.store.tombstones().none { it.entityType == SshEntityTypes.KNOWN_HOST })
        val pB = b.export()
        val accepted = a.import(pB.bytes)
        assertTrue(accepted is SyncImportOutcome.Completed)
        val hostsA = a.store.knownHosts("example.com")
        assertEquals(1, hostsA.size)
        assertEquals(fp2, hostsA.single().fingerprint)
        assertTrue(a.store.tombstones().none { it.entityType == SshEntityTypes.KNOWN_HOST })
        assertTrue((accepted as SyncImportOutcome.Completed).report.conflictsResolved == 0)
    }

    @Test
    fun `tombstone versus local edit conflict delete path converges`() = runBlocking {
        val a = Device("PhoneA")
        val b = Device("PhoneB")
        a.setup()
        b.setup()
        val hostId = a.store.saveHost(hostReq("base", saveIntent = false, newPassword = "")).uuid
        val p1 = a.export()
        assertTrue(b.import(p1.bytes, passphrase = "passphrase123") is SyncImportOutcome.Completed)

        a.store.deleteHost(hostId)
        val pDel = a.export()
        // B edited after the deleted version -> conflict, not auto-delete.
        b.store.saveHost(hostReq("edited", saveIntent = false, newPassword = "").copy(uuid = hostId))
        val conflict = b.import(pDel.bytes)
        assertTrue(conflict is SyncImportOutcome.NeedsDecision)
        val item = (conflict as SyncImportOutcome.NeedsDecision).conflicts.single()
        assertEquals(ConflictKind.TOMBSTONE_VS_RECORD, item.kind)
        assertEquals(hostId, item.key.uuid)

        // Cancel keeps B's record and leaves nothing persisted.
        assertTrue(b.service.cancelImport(conflict.token) is SyncImportOutcome.Cancelled)
        assertNotNull(b.store.host(hostId))

        // Resolve DELETE: decision tombstone with new version; A converges.
        val retry = b.import(pDel.bytes)
        val resolved = b.service.resolveImport(
            (retry as SyncImportOutcome.NeedsDecision).token,
            mapOf(ConflictKey(SshEntityTypes.HOST, hostId) to ConflictChoice.DELETE),
            null,
            b.now,
        )
        assertTrue(resolved is SyncImportOutcome.Completed)
        assertNull(b.store.host(hostId))
        val tombB = b.store.tombstones().single { it.entityType == SshEntityTypes.HOST && it.uuid == hostId }
        assertEquals(1, (resolved as SyncImportOutcome.Completed).report.conflictsResolved)
        val pB = b.export()
        val back = a.import(pB.bytes)
        assertTrue(back is SyncImportOutcome.Completed)
        assertNull(a.store.host(hostId))
        assertEquals(0, (back as SyncImportOutcome.Completed).report.conflictsResolved)
        assertEquals(tombB.lamport, a.store.tombstones().single { it.entityType == SshEntityTypes.HOST && it.uuid == hostId }.lamport)
    }

    @Test
    fun `tombstone versus local edit conflict keep resurrects and converges`() = runBlocking {
        val a = Device("PhoneA")
        val b = Device("PhoneB")
        a.setup()
        b.setup()
        val hostId = a.store.saveHost(hostReq("base", saveIntent = false, newPassword = "")).uuid
        val p1 = a.export()
        assertTrue(b.import(p1.bytes, passphrase = "passphrase123") is SyncImportOutcome.Completed)

        a.store.deleteHost(hostId)
        val pDel = a.export()
        b.store.saveHost(hostReq("keep-me", saveIntent = false, newPassword = "").copy(uuid = hostId))
        val conflict = b.import(pDel.bytes) as SyncImportOutcome.NeedsDecision
        val resolved = b.service.resolveImport(
            conflict.token,
            mapOf(ConflictKey(SshEntityTypes.HOST, hostId) to ConflictChoice.KEEP),
            null,
            b.now,
        )
        assertTrue(resolved is SyncImportOutcome.Completed)
        assertEquals("keep-me", b.store.host(hostId)!!.name)
        assertTrue(b.store.tombstones().none { it.entityType == SshEntityTypes.HOST && it.uuid == hostId })
        val pB = b.export()
        val back = a.import(pB.bytes)
        assertTrue(back is SyncImportOutcome.Completed)
        assertEquals("keep-me", a.store.host(hostId)!!.name)
        assertTrue(a.store.tombstones().none { it.entityType == SshEntityTypes.HOST && it.uuid == hostId })
        assertEquals(0, (back as SyncImportOutcome.Completed).report.conflictsResolved)
    }

    @Test
    fun `incoming record descending from deleted version resurrects automatically`() = runBlocking {
        val a = Device("PhoneA")
        val b = Device("PhoneB")
        val c = Device("PhoneC")
        a.setup()
        b.setup()
        c.setup()
        val hostId = a.store.saveHost(hostReq("base", saveIntent = false, newPassword = "")).uuid
        val p1 = a.export()
        assertTrue(b.import(p1.bytes, passphrase = "passphrase123") is SyncImportOutcome.Completed)
        assertTrue(c.import(p1.bytes, passphrase = "passphrase123") is SyncImportOutcome.Completed)

        a.store.deleteHost(hostId)
        val p2 = a.export()
        assertTrue(b.import(p2.bytes) is SyncImportOutcome.Completed)
        assertNull(b.store.host(hostId))

        // C edited after the deleted version -> its record ancestor contains
        // the tombstone parent hash, so B accepts and drops the tombstone.
        c.store.saveHost(hostReq("edited-after", saveIntent = false, newPassword = "").copy(uuid = hostId))
        val pC = c.export()
        val out = b.import(pC.bytes)
        assertTrue(out is SyncImportOutcome.Completed)
        assertEquals("edited-after", b.store.host(hostId)!!.name)
        assertTrue(b.store.tombstones().none { it.entityType == SshEntityTypes.HOST && it.uuid == hostId })
        assertEquals(0, (out as SyncImportOutcome.Completed).report.conflictsResolved)
    }

    @Test
    fun `tombstone tombstone merge and orphan tombstone store without conflict`() = runBlocking {
        val a = Device("PhoneA")
        val b = Device("PhoneB")
        a.setup()
        b.setup()
        val hostId = a.store.saveHost(hostReq("base", saveIntent = false, newPassword = "")).uuid
        val p1 = a.export()
        assertTrue(b.import(p1.bytes, passphrase = "passphrase123") is SyncImportOutcome.Completed)

        // Both devices delete independently.
        a.store.deleteHost(hostId)
        b.store.deleteHost(hostId)
        val pA = a.export()
        val pB = b.export()
        val outA = a.import(pB.bytes)
        assertTrue(outA is SyncImportOutcome.Completed)
        assertEquals(0, (outA as SyncImportOutcome.Completed).report.conflictsResolved)
        val outB = b.import(pA.bytes)
        assertTrue(outB is SyncImportOutcome.Completed)
        val tombA = a.store.tombstones().single { it.entityType == SshEntityTypes.HOST && it.uuid == hostId }
        val tombB = b.store.tombstones().single { it.entityType == SshEntityTypes.HOST && it.uuid == hostId }
        assertEquals(tombA.lamport, tombB.lamport)
        assertEquals(tombA.parentHash, tombB.parentHash)
        assertEquals(tombA.ancestorHashes, tombB.ancestorHashes)

        // Orphan tombstone for an unknown uuid is stored directly.
        val orphanId = UUID.randomUUID().toString()
        val orphan = a.sealPayload(
            payload(
                rev = 9,
                tombstones = listOf(
                    WireTombstone(
                        entityType = SshEntityTypes.HOST,
                        uuid = orphanId,
                        lamport = 7,
                        deviceId = deviceUuid,
                        parentHash = "a".repeat(64),
                        ancestorHashes = listOf("a".repeat(64)),
                        deletedAt = 1_500L,
                        rev = null,
                    ),
                ),
            ),
        )
        val outOrphan = b.import(orphan, forceOldRev = true)
        assertTrue(outOrphan is SyncImportOutcome.Completed)
        assertTrue(b.store.tombstones().any { it.entityType == SshEntityTypes.HOST && it.uuid == orphanId })
        assertEquals(0, (outOrphan as SyncImportOutcome.Completed).report.conflictsResolved)
    }

    @Test
    fun `tombstones retained after all acks elapsed time and revocation`() = runBlocking {
        val a = Device("PhoneA")
        val b = Device("PhoneB")
        a.setup()
        b.setup()
        val hostId = a.store.saveHost(hostReq("gone", saveIntent = false, newPassword = "")).uuid
        val p1 = a.export()
        assertTrue(b.import(p1.bytes, passphrase = "passphrase123") is SyncImportOutcome.Completed)
        a.store.deleteHost(hostId)
        val p2 = a.export()
        assertTrue(b.import(p2.bytes) is SyncImportOutcome.Completed)
        // Simulate acknowledgements (webdav_head_rev watermark) and 180+ days.
        b.now += 200L * 24 * 3600 * 1000
        a.now = b.now
        a.service.revokeDevice(
            deviceId = a.store.selfDevice().deviceId,
            newPassphrase = "new-passphrase-123",
            oldPassphrase = "passphrase123",
            now = a.now,
        )
        val p3 = a.export()
        assertTrue(b.import(p3.bytes, newPassphrase = "new-passphrase-123") is SyncImportOutcome.Completed)
        assertTrue(a.store.tombstones().any { it.entityType == SshEntityTypes.HOST && it.uuid == hostId })
        assertTrue(b.store.tombstones().any { it.entityType == SshEntityTypes.HOST && it.uuid == hostId })
        // Old package still cannot resurrect the deleted record.
        val forced = b.import(p1.bytes, passphrase = "passphrase123", forceOldRev = true)
        assertTrue(forced is SyncImportOutcome.Completed)
        assertNull(b.store.host(hostId))
    }

    @Test
    fun `pref per key merges without overwrite and subscription conflicts per record`() = runBlocking {
        val a = Device("PhoneA")
        val b = Device("PhoneB")
        a.setup()
        b.setup()
        // Pref per-key merge.
        a.prefs.writeRaw("term_font_family", "fira-code")
        b.prefs.writeRaw("term_color_scheme", "light")
        val pA = a.export()
        val pB = b.export()
        assertTrue(a.import(pB.bytes, passphrase = "passphrase123") is SyncImportOutcome.Completed)
        assertTrue(b.import(pA.bytes, passphrase = "passphrase123") is SyncImportOutcome.Completed)
        assertEquals("fira-code", a.prefs.read().fontFamily)
        assertEquals("light", a.prefs.read().colorScheme)
        assertEquals("fira-code", b.prefs.read().fontFamily)
        assertEquals("light", b.prefs.read().colorScheme)

        // Subscription single record fork requires decision.
        val c = Device("PhoneC")
        val d = Device("PhoneD")
        c.setup()
        d.setup()
        c.sub.blob = "{\"v\":1,\"subscriptions\":[{\"name\":\"S\",\"url\":\"http://127.0.0.1:1/base\"}]}".toByteArray()
        c.service.setSubscriptionSyncEnabled(true, c.now)
        val base = c.export()
        d.service.setSubscriptionSyncEnabled(true, d.now)
        assertTrue(d.import(base.bytes, passphrase = "passphrase123") is SyncImportOutcome.Completed)
        c.sub.blob = "{\"v\":1,\"subscriptions\":[{\"name\":\"S\",\"url\":\"http://127.0.0.1:1/fromC\"}]}".toByteArray()
        d.sub.blob = "{\"v\":1,\"subscriptions\":[{\"name\":\"S\",\"url\":\"http://127.0.0.1:1/fromD\"}]}".toByteArray()
        val pC = c.export()
        val pD = d.export()
        val conflict = c.import(pD.bytes)
        assertTrue(conflict is SyncImportOutcome.NeedsDecision)
        val item = (conflict as SyncImportOutcome.NeedsDecision).conflicts.single()
        assertEquals(ConflictKind.RECORD_FORK, item.kind)
        assertEquals(ConflictKey(SshEntityTypes.SUBSCRIPTION, "subscription"), item.key)
        val resolved = c.service.resolveImport(
            conflict.token,
            mapOf(ConflictKey(SshEntityTypes.SUBSCRIPTION, "subscription") to ConflictChoice.USE_INCOMING),
            null,
            c.now,
        )
        assertTrue(resolved is SyncImportOutcome.Completed)
        assertTrue(String(c.sub.blob!!).contains("fromD"))
    }

    @Test
    fun `hash equal import fills missing secret without new version`() = runBlocking {
        val a = Device("PhoneA")
        val b = Device("PhoneB")
        a.setup()
        b.setup()
        val hostId = a.store.saveHost(
            hostReq("box", syncIntent = true, syncEffective = false, newPassword = "fill-pass"),
        ).uuid
        val p1 = a.export()
        assertEquals(1, p1.report.secretSkippedEffectiveOff)
        assertFalse(a.unpack(p1.bytes).contains("fill-pass"))
        val out = b.import(p1.bytes, passphrase = "passphrase123")
        assertTrue(out is SyncImportOutcome.Completed)
        assertNull(b.store.host(hostId)!!.passwordCiphertext)
        val hashBefore = b.store.host(hostId)!!.sync.contentHash
        val lamportBefore = b.store.host(hostId)!!.sync.lamport

        // Confirm effective on A (local-only, no new version) then export the
        // same content hash carrying the secret.
        val save = a.store.saveHost(
            hostReq("box", syncIntent = true, syncEffective = true, newPassword = "").copy(uuid = hostId),
        )
        assertFalse(save.versioned)
        val p2 = a.export()
        val fill = b.import(p2.bytes)
        assertTrue(fill is SyncImportOutcome.Completed)
        val report = (fill as SyncImportOutcome.Completed).report
        assertEquals(1, report.secretFilled)
        assertTrue(report.skipped >= 1)
        val hostB = b.store.host(hostId)!!
        assertEquals(hashBefore, hostB.sync.contentHash)
        assertEquals(lamportBefore, hostB.sync.lamport)
        assertEquals("fill-pass", b.store.decryptPassword(hostB))
        assertEquals(hostB.secretRev, hostB.secretRevLocal)
    }

    @Test
    fun `incoming without secret keeps local ciphertext and mismatch is not exported`() = runBlocking {
        val a = Device("PhoneA")
        val b = Device("PhoneB")
        a.setup()
        b.setup()
        val hostId = a.store.saveHost(
            hostReq("box", syncIntent = true, syncEffective = true, newPassword = "first-pass"),
        ).uuid
        val p1 = a.export()
        assertTrue(b.import(p1.bytes, passphrase = "passphrase123") is SyncImportOutcome.Completed)
        b.store.saveHost(
            hostReq("box", syncIntent = true, syncEffective = true, newPassword = "").copy(uuid = hostId),
        )
        assertEquals("first-pass", b.store.decryptPassword(b.store.host(hostId)!!))
        val rev1 = b.store.host(hostId)!!.secretRev

        // A changes password while effective is off: package carries new
        // secret_rev but no password field.
        a.store.saveHost(
            hostReq("box", syncIntent = true, syncEffective = false, newPassword = "second-pass").copy(uuid = hostId),
        )
        val p2 = a.export()
        assertFalse(a.unpack(p2.bytes).contains("second-pass"))
        val out = b.import(p2.bytes)
        assertTrue(out is SyncImportOutcome.Completed)
        assertTrue((out as SyncImportOutcome.Completed).report.messageCodes.contains("secret_version_mismatch_kept"))
        val hostB = b.store.host(hostId)!!
        assertNotEquals(rev1, hostB.secretRev)
        assertEquals(rev1, hostB.secretRevLocal)
        assertEquals("first-pass", b.store.decryptPassword(hostB))

        // B must not masquerade its old secret as the new version.
        val pB = b.export()
        assertEquals(1, pB.report.secretVersionMismatch)
        assertFalse(b.unpack(pB.bytes).contains("first-pass"))
    }

    @Test
    fun `result secret rev null clears local ciphertext`() = runBlocking {
        val a = Device("PhoneA")
        val b = Device("PhoneB")
        a.setup()
        b.setup()
        val hostId = a.store.saveHost(
            hostReq("box", syncIntent = true, syncEffective = true, newPassword = "secret"),
        ).uuid
        val p1 = a.export()
        assertTrue(b.import(p1.bytes, passphrase = "passphrase123") is SyncImportOutcome.Completed)
        assertNotNull(b.store.host(hostId)!!.passwordCiphertext)

        a.store.saveHost(
            hostReq("box", saveIntent = false, syncIntent = false, syncEffective = false, newPassword = "")
                .copy(uuid = hostId, clearStoredPassword = true),
        )
        val p2 = a.export()
        val out = b.import(p2.bytes)
        assertTrue(out is SyncImportOutcome.Completed)
        val hostB = b.store.host(hostId)!!
        assertNull(hostB.secretRev)
        assertNull(hostB.secretRevLocal)
        assertNull(hostB.passwordCiphertext)
        assertTrue(b.notifier.clearedSecrets.any { hostId in it })
    }

    @Test
    fun `conflict undecided and keep local discard incoming secret decision incoming applies`() = runBlocking {
        val a = Device("PhoneA")
        val b = Device("PhoneB")
        val c = Device("PhoneC")
        a.setup()
        b.setup()
        c.setup()
        val hostId = a.store.saveHost(
            hostReq("base", syncIntent = true, syncEffective = true, newPassword = "p1"),
        ).uuid
        val base = a.export()
        assertTrue(b.import(base.bytes, passphrase = "passphrase123") is SyncImportOutcome.Completed)
        assertTrue(c.import(base.bytes, passphrase = "passphrase123") is SyncImportOutcome.Completed)
        b.store.saveHost(hostReq("base", syncIntent = true, syncEffective = true, newPassword = "").copy(uuid = hostId))
        c.store.saveHost(hostReq("base", syncIntent = true, syncEffective = true, newPassword = "").copy(uuid = hostId))

        // A changes password (and therefore secret_rev); B/C edit name.
        a.store.saveHost(
            hostReq("base", syncIntent = true, syncEffective = true, newPassword = "p2").copy(uuid = hostId),
        )
        b.store.saveHost(hostReq("b-name", syncIntent = true, syncEffective = true, newPassword = "").copy(uuid = hostId))
        c.store.saveHost(hostReq("c-name", syncIntent = true, syncEffective = true, newPassword = "").copy(uuid = hostId))
        val pA = a.export()

        // B: undecided import must not persist incoming secret.
        val conflict = b.import(pA.bytes)
        assertTrue(conflict is SyncImportOutcome.NeedsDecision)
        assertEquals("p1", b.store.decryptPassword(b.store.host(hostId)!!))
        val keep = b.service.resolveImport(
            (conflict as SyncImportOutcome.NeedsDecision).token,
            mapOf(ConflictKey(SshEntityTypes.HOST, hostId) to ConflictChoice.KEEP_LOCAL),
            null,
            b.now,
        )
        assertTrue(keep is SyncImportOutcome.Completed)
        assertTrue((keep as SyncImportOutcome.Completed).report.secretDiscarded >= 1)
        assertEquals("p1", b.store.decryptPassword(b.store.host(hostId)!!))

        // C: choose incoming applies the new secret.
        val conflictC = c.import(pA.bytes)
        assertTrue(conflictC is SyncImportOutcome.NeedsDecision)
        assertEquals("p1", c.store.decryptPassword(c.store.host(hostId)!!))
        val use = c.service.resolveImport(
            (conflictC as SyncImportOutcome.NeedsDecision).token,
            mapOf(ConflictKey(SshEntityTypes.HOST, hostId) to ConflictChoice.USE_INCOMING),
            null,
            c.now,
        )
        assertTrue(use is SyncImportOutcome.Completed)
        assertTrue((use as SyncImportOutcome.Completed).report.secretApplied >= 1)
        assertEquals("p2", c.store.decryptPassword(c.store.host(hostId)!!))
        assertEquals(c.store.host(hostId)!!.secretRev, c.store.host(hostId)!!.secretRevLocal)
    }

    @Test
    fun `secret with null rev rejected and save intent without secret imports with validation`() = runBlocking {
        val b = Device("PhoneB")
        b.setup()
        val hostId = UUID.randomUUID().toString()
        val leakFields = hostFields(name = "intent-only", passwordSaveIntent = 1, secretRev = null) +
            ("password" to "leak")
        val record = sign(SshEntityTypes.HOST, hostId, leakFields)
        val pkg = b.sealPayload(payload(rev = 2, records = listOf(record)))
        val out = b.import(pkg)
        assertTrue(out is SyncImportOutcome.Completed)
        assertEquals(1, (out as SyncImportOutcome.Completed).report.secretRejectedNullRev)
        val host = b.store.host(hostId)!!
        assertNull(host.passwordCiphertext)
        assertEquals(1, host.passwordSaveIntent)
        assertNull(host.secretRev)
        // Saving this inconsistent record (intent on, no ciphertext) must
        // locate the password field and refuse.
        val err = runCatching {
            b.store.saveHost(
                hostReq("intent-only", saveIntent = true, syncIntent = false, newPassword = "").copy(uuid = hostId),
            )
        }.exceptionOrNull()
        assertTrue(err is SshValidationException)
        assertEquals("password:required", err!!.message)
    }

    @Test
    fun `decision role swap yields identical chain and content changed back excludes self`() = runBlocking {
        val a = Device("PhoneA")
        val b = Device("PhoneB")
        a.setup()
        b.setup()
        val hostId = a.store.saveHost(hostReq("base", saveIntent = false, newPassword = "")).uuid
        val base = a.export()
        assertTrue(b.import(base.bytes, passphrase = "passphrase123") is SyncImportOutcome.Completed)
        a.store.saveHost(hostReq("fromA", saveIntent = false, newPassword = "").copy(uuid = hostId))
        b.store.saveHost(hostReq("fromB", saveIntent = false, newPassword = "").copy(uuid = hostId))
        val pA = a.export()
        val pB = b.export()

        // A keeps local while B chooses incoming: both converge on A's value
        // with the same deterministic ancestor chain.
        val cA = a.import(pB.bytes) as SyncImportOutcome.NeedsDecision
        assertTrue(
            a.service.resolveImport(
                cA.token,
                mapOf(ConflictKey(SshEntityTypes.HOST, hostId) to ConflictChoice.KEEP_LOCAL),
                null,
                a.now,
            ) is SyncImportOutcome.Completed,
        )
        val cB = b.import(pA.bytes) as SyncImportOutcome.NeedsDecision
        assertTrue(
            b.service.resolveImport(
                cB.token,
                mapOf(ConflictKey(SshEntityTypes.HOST, hostId) to ConflictChoice.USE_INCOMING),
                null,
                b.now,
            ) is SyncImportOutcome.Completed,
        )
        val hostA = a.store.host(hostId)!!
        val hostB = b.store.host(hostId)!!
        assertEquals("fromA", hostA.name)
        assertEquals("fromA", hostB.name)
        assertEquals(hostA.sync.parentHash, hostB.sync.parentHash)
        assertEquals(hostA.sync.ancestorHashes, hostB.sync.ancestorHashes)

        // Changing a value back to an old value excludes the current self hash.
        val g = Device("PhoneG")
        g.setup()
        val gid = g.store.saveHost(hostReq("v1", saveIntent = false, newPassword = "")).uuid
        g.store.saveHost(hostReq("v2", saveIntent = false, newPassword = "").copy(uuid = gid))
        g.store.saveHost(hostReq("v1", saveIntent = false, newPassword = "").copy(uuid = gid))
        val h = g.store.host(gid)!!
        val ancestors = AncestorChain.decode(h.sync.ancestorHashes)
        assertFalse(ancestors.contains(h.sync.contentHash))
        assertTrue(AncestorChain.validate(h.sync.contentHash, h.sync.parentHash, ancestors).ok)
    }

    @Test
    fun `package inconsistency and dangling refs reported without placeholder records`() = runBlocking {
        val b = Device("PhoneB")
        b.setup()
        val dupId = UUID.randomUUID().toString()
        val dupRecord = sign(SshEntityTypes.HOST, dupId, hostFields(name = "dup"))
        val dupTombstone = WireTombstone(
            entityType = SshEntityTypes.HOST,
            uuid = dupId,
            lamport = 3,
            deviceId = deviceUuid,
            parentHash = "b".repeat(64),
            ancestorHashes = listOf("b".repeat(64)),
            deletedAt = 2_000L,
            rev = null,
        )
        val groupId = UUID.randomUUID().toString()
        val group = sign(SshEntityTypes.GROUP, groupId, mapOf("name" to "Prod", "sort_order" to 0))
        val danglingGroup = UUID.randomUUID().toString()
        val danglingKey = UUID.randomUUID().toString()
        val danglingHostId = UUID.randomUUID().toString()
        val danglingHost = sign(
            SshEntityTypes.HOST,
            danglingHostId,
            hostFields(name = "dangling", groupUuid = danglingGroup, authMethod = "key", keyUuid = danglingKey),
        )
        val danglingSnippetId = UUID.randomUUID().toString()
        val danglingSnippet = sign(
            SshEntityTypes.SNIPPET,
            danglingSnippetId,
            mapOf(
                "name" to "ls",
                "command" to "ls -la",
                "scope" to "host",
                "host_uuid" to UUID.randomUUID().toString(),
                "enabled" to 1,
                "origin" to "user",
                "builtin_key" to null,
            ),
        )
        val pkg = b.sealPayload(
            payload(rev = 2, records = listOf(dupRecord, group, danglingHost, danglingSnippet), tombstones = listOf(dupTombstone)),
        )
        val out = b.import(pkg)
        assertTrue(out is SyncImportOutcome.Completed)
        val report = (out as SyncImportOutcome.Completed).report
        assertTrue(report.rejectedRecords.any { it.uuid == dupId && it.reason == "package_inconsistent" })
        assertNull(b.store.host(dupId))
        assertTrue(b.store.tombstones().none { it.uuid == dupId })
        assertNotNull(b.store.groups().singleOrNull { it.uuid == groupId })
        assertEquals(danglingGroup, b.store.host(danglingHostId)!!.groupUuid)
        assertEquals(1, report.danglingHostsGroup)
        assertEquals(1, report.danglingHostsKey)
        assertEquals(1, report.danglingSnippets)
        assertTrue(b.store.groups().none { it.uuid == danglingGroup })
        assertTrue(b.store.keys().none { it.uuid == danglingKey })
    }

    @Test
    fun `subscription clear materializes tombstone and peer clears`() = runBlocking {
        val a = Device("PhoneA")
        val b = Device("PhoneB")
        a.setup()
        b.setup()
        a.sub.blob = "{\"v\":1,\"subscriptions\":[{\"name\":\"S\",\"url\":\"http://127.0.0.1:1/sub\"}]}".toByteArray()
        a.service.setSubscriptionSyncEnabled(true, a.now)
        val p1 = a.export()
        b.service.setSubscriptionSyncEnabled(true, b.now)
        assertTrue(b.import(p1.bytes, passphrase = "passphrase123") is SyncImportOutcome.Completed)
        assertNotNull(b.sub.blob)

        a.sub.blob = null
        a.service.materializeLocal(a.now)
        assertTrue(a.store.tombstones().any { it.entityType == SshEntityTypes.SUBSCRIPTION })
        assertNull(a.db.syncBlobDao().get("subscription"))
        val p2 = a.export()
        val out = b.import(p2.bytes)
        assertTrue(out is SyncImportOutcome.Completed)
        assertNull(b.sub.blob)
        assertTrue(b.store.tombstones().any { it.entityType == SshEntityTypes.SUBSCRIPTION })
        assertNull(b.db.syncBlobDao().get("subscription"))
    }

    @Test
    fun `external pref written before room commit reimports idempotently`() = runBlocking {
        val a = Device("PhoneA")
        a.setup()
        a.prefs.writeRaw("term_font_family", "fira-code")
        val pkg = a.export()

        var crash = true
        val b = Device("PhoneB")
        val crashing = b.newService { point ->
            if (point == "import:before-room" && crash) {
                crash = false
                error("simulated process death before room commit")
            }
        }
        val err = runCatching {
            crashing.importPackage(pkg.bytes, passphrase = "passphrase123", now = b.now)
        }.exceptionOrNull()
        assertNotNull(err)
        // External value was applied, Room state was not committed.
        assertEquals("fira-code", b.prefs.read().fontFamily)
        assertNull(b.db.syncStateDao().get()!!.wrappedVmkPassphrase)
        assertEquals(0, b.db.syncStateDao().get()!!.maxSeenRev)
        assertNull(b.db.syncBlobDao().get("pref:term_font_family"))

        // Re-import with a healthy service: idempotent, no duplicate version.
        val out = b.import(pkg.bytes, passphrase = "passphrase123")
        assertTrue(out is SyncImportOutcome.Completed)
        assertEquals("fira-code", b.prefs.read().fontFamily)
        val meta = b.db.syncBlobDao().get("pref:term_font_family")!!
        val incoming = SshSyncPayloadCodec.decode(a.unpack(pkg.bytes).toByteArray())
            .records.single { it.entityType == SshEntityTypes.PREF && it.uuid == "term_font_family" }
        assertEquals(incoming.sync.contentHash, meta.contentHash)
        val counter = b.db.syncStateDao().get()!!.lamportCounter
        val again = b.import(pkg.bytes)
        assertTrue(again is SyncImportOutcome.Completed)
        assertEquals(counter, b.db.syncStateDao().get()!!.lamportCounter)
    }

    @Test
    fun `export abandons and rebuilds when pref changes after snapshot`() = runBlocking {
        val a = Device("PhoneA")
        a.setup()
        a.prefs.writeRaw("term_font_family", "fira-code")
        var mutated = false
        val svc = a.newService { point ->
            if (point == "export:after-snapshot" && !mutated) {
                mutated = true
                runBlocking { a.prefs.writeRaw("term_font_family", "jetbrains-mono") }
            }
        }
        val prepared = svc.prepareFileExport(a.now)
        svc.completeFileExport(prepared, true)
        assertTrue(prepared.report.retriedForLocalChange)
        assertTrue(String(prepared.bytes, Charsets.ISO_8859_1).isNotEmpty())
        val json = String(
            run {
                val parsed = SshEnvelope.parse(prepared.bytes)
                val vmk = SshEnvelope.openPassSlot(
                    parsed.header.passWrappedVmk,
                    "passphrase123",
                    parsed.header.kdfSalt,
                    parsed.header.passWrapNonce,
                    parsed.header.kdfParams,
                )!!
                SshEnvelope.openPayload(parsed, vmk)
            },
            Charsets.UTF_8,
        )
        assertTrue(json.contains("jetbrains-mono"))
        assertFalse(json.contains("fira-code"))
    }

    @Test
    fun `rev consumed even when file write fails and adoption rolls back on commit fault`() = runBlocking {
        val a = Device("PhoneA")
        a.setup()
        a.store.saveHost(hostReq("box", saveIntent = false, newPassword = ""))
        val first = a.service.prepareFileExport(a.now)
        a.service.completeFileExport(first, false)
        val stateAfterFail = a.db.syncStateDao().get()!!
        assertEquals(first.rev, stateAfterFail.rev)
        assertEquals(0, stateAfterFail.maxSeenRev)
        val second = a.service.prepareFileExport(a.now)
        assertTrue(second.rev > first.rev)
        a.service.completeFileExport(second, true)
        assertEquals(second.rev, a.db.syncStateDao().get()!!.maxSeenRev)

        // Adoption + merge transaction rolls back completely on fault.
        val b = Device("PhoneB")
        b.setup()
        val before = b.db.syncStateDao().get()!!
        val passBefore = before.wrappedVmkPassphrase!!.copyOf()
        val recBefore = before.wrappedVmkRecovery!!.copyOf()
        val faultService = b.newService { point ->
            if (point == "import:before-commit") error("fault before commit")
        }
        val err = runCatching {
            faultService.importPackage(second.bytes, passphrase = "passphrase123", now = b.now)
        }.exceptionOrNull()
        assertNotNull(err)
        val after = b.db.syncStateDao().get()!!
        assertArrayEquals(passBefore, after.wrappedVmkPassphrase)
        assertArrayEquals(recBefore, after.wrappedVmkRecovery)
        assertEquals(0, after.maxSeenRev)
        assertTrue(b.db.hostDao().getAll().isEmpty())
        assertTrue(b.store.tombstones().isEmpty())
    }

    @Test
    fun `known host fingerprint conflict uses red frame and keep local converges peer`() = runBlocking {
        val a = Device("PhoneA")
        val b = Device("PhoneB")
        a.setup()
        b.setup()
        val fp1 = "SHA256:1111111111111111111111111111111111111111111"
        val fp2 = "SHA256:2222222222222222222222222222222222222222222"
        val pinA = a.store.upsertKnownHostPin("example.com", 22, "ssh-ed25519", fp1, "local", 100L)

        // New record import sets trust_source = sync; local confirm is
        // local-only and not downgraded by a hash-equal import.
        val pA = a.export()
        assertTrue(b.import(pA.bytes, passphrase = "passphrase123") is SyncImportOutcome.Completed)
        val pinB = b.store.knownHosts("example.com").single()
        assertEquals(pinA.uuid, pinB.uuid)
        assertEquals("sync", pinB.trustSource)
        val confirmed = b.store.confirmKnownHostSync(pinB.uuid, 200L)!!
        assertEquals("sync_confirmed", confirmed.trustSource)
        val pB0 = b.export()
        assertTrue(a.import(pB0.bytes) is SyncImportOutcome.Completed)
        assertEquals("local", a.db.knownHostDao().getByUuid(pinA.uuid)!!.trustSource)
        assertEquals("sync_confirmed", b.db.knownHostDao().getByUuid(pinB.uuid)!!.trustSource)

        // Independent TOFU with different fingerprints: red frame conflict.
        val c = Device("PhoneC")
        val d = Device("PhoneD")
        c.setup()
        d.setup()
        val pinC = c.store.upsertKnownHostPin("example.org", 22, "ssh-ed25519", fp1, "local", 100L)
        val pinD = d.store.upsertKnownHostPin("example.org", 22, "ssh-ed25519", fp2, "local", 100L)
        assertEquals(pinC.uuid, pinD.uuid)
        val groupId = UUID.randomUUID().toString()
        val extraGroup = sign(SshEntityTypes.GROUP, groupId, mapOf("name" to "Extra", "sort_order" to 0))
        val pkgC = c.sealPayload(
            payload(
                rev = 2,
                records = listOf(
                    SshSyncPayloadCodec.knownHostWire(c.db.knownHostDao().getByUuid(pinC.uuid)!!),
                    extraGroup,
                ),
            ),
        )
        val conflict = d.import(pkgC, passphrase = "passphrase123")
        assertTrue(conflict is SyncImportOutcome.NeedsDecision)
        val item = (conflict as SyncImportOutcome.NeedsDecision).conflicts.single()
        assertEquals(ConflictKind.KNOWN_HOST_FINGERPRINT, item.kind)
        assertTrue(item.redFrame)
        // Cancel: whole package not persisted, not even the non-conflicting group.
        assertTrue(d.service.cancelImport(conflict.token) is SyncImportOutcome.Cancelled)
        assertNull(d.store.groups().singleOrNull { it.uuid == groupId })
        assertEquals(fp2, d.db.knownHostDao().getByUuid(pinD.uuid)!!.fingerprint)
        assertEquals("local", d.db.knownHostDao().getByUuid(pinD.uuid)!!.trustSource)

        // Retry and keep local: decision version pinned to incoming hash,
        // content hash unchanged, trust_source stays local.
        val retry = d.import(pkgC, passphrase = "passphrase123") as SyncImportOutcome.NeedsDecision
        val resolved = d.service.resolveImport(
            retry.token,
            mapOf(ConflictKey(SshEntityTypes.KNOWN_HOST, pinD.uuid) to ConflictChoice.KEEP_LOCAL),
            null,
            d.now,
        )
        assertTrue(resolved is SyncImportOutcome.Completed)
        assertNotNull(d.store.groups().singleOrNull { it.uuid == groupId })
        val keptD = d.db.knownHostDao().getByUuid(pinD.uuid)!!
        assertEquals(fp2, keptD.fingerprint)
        assertEquals("local", keptD.trustSource)
        assertEquals(SshContentHash.knownHost(keptD), keptD.sync.contentHash)
        assertTrue(AncestorChain.decode(keptD.sync.ancestorHashes).contains(pinC.sync.contentHash))

        // Peer converges via fast-forward, sets sync trust_source, no popup.
        val pkgD = d.export()
        val back = c.import(pkgD.bytes)
        assertTrue(back is SyncImportOutcome.Completed)
        val converged = c.db.knownHostDao().getByUuid(pinC.uuid)!!
        assertEquals(fp2, converged.fingerprint)
        assertEquals("sync", converged.trustSource)
        assertEquals(0, (back as SyncImportOutcome.Completed).report.conflictsResolved)
    }

    @Test
    fun `record versus local tombstone conflict keep accepts and delete keeps tombstone`() = runBlocking {
        val b = Device("PhoneB")
        b.setup()
        val hostId = b.store.saveHost(hostReq("base", saveIntent = false, newPassword = "")).uuid
        val host = b.store.host(hostId)!!
        b.store.deleteHost(hostId)
        val tomb = b.store.tombstones().single { it.entityType == SshEntityTypes.HOST && it.uuid == hostId }
        val unrelated = sign(
            SshEntityTypes.HOST,
            hostId,
            hostFields(name = "unrelated", secretRev = null),
            lamport = 99,
            parent = null,
            ancestors = emptyList(),
            updatedAt = 9_999L,
        )
        val pkg = b.sealPayload(payload(rev = 5, records = listOf(unrelated)))
        val conflict = b.import(pkg)
        assertTrue(conflict is SyncImportOutcome.NeedsDecision)
        val item = (conflict as SyncImportOutcome.NeedsDecision).conflicts.single()
        assertEquals(ConflictKind.RECORD_VS_TOMBSTONE, item.kind)

        // Cancel leaves tombstone.
        assertTrue(b.service.cancelImport(conflict.token) is SyncImportOutcome.Cancelled)
        assertNull(b.store.host(hostId))

        // Delete: tombstone kept (decision version), record rejected.
        val retry1 = b.import(pkg) as SyncImportOutcome.NeedsDecision
        assertTrue(
            b.service.resolveImport(
                retry1.token,
                mapOf(ConflictKey(SshEntityTypes.HOST, hostId) to ConflictChoice.DELETE),
                null,
                b.now,
            ) is SyncImportOutcome.Completed,
        )
        assertNull(b.store.host(hostId))
        val tombAfterDelete = b.store.tombstones().single { it.entityType == SshEntityTypes.HOST && it.uuid == hostId }
        assertEquals(unrelated.sync.contentHash, tombAfterDelete.parentHash)
        assertTrue(AncestorChain.decode(tombAfterDelete.ancestorHashes).contains(tomb.parentHash))

        // Keep path on a fresh device: accept record, delete tombstone,
        // decision version chain pinned to the tombstone parent.
        val b2 = Device("PhoneB2")
        b2.setup()
        val hostId2 = b2.store.saveHost(hostReq("base", saveIntent = false, newPassword = "")).uuid
        b2.store.deleteHost(hostId2)
        val tomb2 = b2.store.tombstones().single { it.entityType == SshEntityTypes.HOST && it.uuid == hostId2 }
        val unrelated2 = sign(
            SshEntityTypes.HOST,
            hostId2,
            hostFields(name = "unrelated", secretRev = null),
            lamport = 99,
            parent = null,
            ancestors = emptyList(),
            updatedAt = 9_999L,
        )
        val pkg2 = b2.sealPayload(payload(rev = 5, records = listOf(unrelated2)))
        val retry2 = b2.import(pkg2) as SyncImportOutcome.NeedsDecision
        val keep = b2.service.resolveImport(
            retry2.token,
            mapOf(ConflictKey(SshEntityTypes.HOST, hostId2) to ConflictChoice.KEEP),
            null,
            b2.now,
        )
        assertTrue(keep is SyncImportOutcome.Completed)
        val accepted = b2.store.host(hostId2)!!
        assertEquals("unrelated", accepted.name)
        assertTrue(b2.store.tombstones().none { it.entityType == SshEntityTypes.HOST && it.uuid == hostId2 })
        assertEquals(tomb2.parentHash, accepted.sync.parentHash)
        assertTrue(AncestorChain.decode(accepted.sync.ancestorHashes).contains(tomb2.parentHash))
        assertTrue(AncestorChain.validate(accepted.sync.contentHash, accepted.sync.parentHash, AncestorChain.decode(accepted.sync.ancestorHashes)).ok)
    }

    @Test
    fun `revocation checklist incomplete refuses and revoked device marker is sticky`() = runBlocking {
        val a = Device("PhoneA")
        val b = Device("PhoneB")
        a.setup()
        b.setup()
        val bId = b.store.selfDevice().deviceId
        val hostId = a.store.saveHost(hostReq("box", saveIntent = false, newPassword = "")).uuid
        val oldPkg = a.export()
        assertTrue(b.import(oldPkg.bytes, passphrase = "passphrase123") is SyncImportOutcome.Completed)
        val pB = b.export()
        assertTrue(a.import(pB.bytes) is SyncImportOutcome.Completed)
        val vmkBefore = a.keyManager.currentVmk()!!

        // WebDAV configured but checklist not acknowledged -> incomplete, no rotation.
        val incomplete = a.service.revokeDevice(
            deviceId = bId,
            newPassphrase = "rotated-pass-123",
            oldPassphrase = "passphrase123",
            webdavConfigured = true,
            webdavAcknowledged = false,
            now = a.now,
        )
        assertFalse(incomplete.rotated)
        assertEquals("webdav_password_not_confirmed", incomplete.incompleteReason)
        assertArrayEquals(vmkBefore, a.keyManager.currentVmk())

        val done = a.service.revokeDevice(
            deviceId = bId,
            newPassphrase = "rotated-pass-123",
            oldPassphrase = "passphrase123",
            webdavConfigured = true,
            webdavAcknowledged = true,
            now = a.now,
        )
        assertTrue(done.rotated)
        val newPkg = a.export()
        assertTrue(b.import(newPkg.bytes, newPassphrase = "rotated-pass-123") is SyncImportOutcome.Completed)
        val revokedAt = b.service.devices().single { it.deviceId == bId }.revokedAt
        assertNotNull(revokedAt)
        // Old package forced back cannot clear the revocation marker.
        val forced = b.import(oldPkg.bytes, passphrase = "passphrase123", forceOldRev = true)
        assertTrue(forced is SyncImportOutcome.Completed)
        assertEquals(revokedAt, b.service.devices().single { it.deviceId == bId }.revokedAt)
        assertNotNull(b.store.host(hostId))
    }

    @Test
    fun `passphrase only change blocks old device until new passphrase adopts slot and params`() = runBlocking {
        val a = Device("PhoneA")
        val b = Device("PhoneB")
        a.setup()
        val hostId = a.store.saveHost(hostReq("box", saveIntent = false, newPassword = "")).uuid
        val p1 = a.export()
        assertTrue(b.import(p1.bytes, passphrase = "passphrase123") is SyncImportOutcome.Completed)
        // Local change keeps pending_upload set so the blocked import must not clear it.
        b.store.saveHost(hostReq("box-b", address = "10.0.0.2", saveIntent = false, newPassword = ""))
        val before = b.db.syncStateDao().get()!!
        assertEquals(1, before.maxSeenRev)
        assertEquals(1, before.pendingUpload)

        val fast2 = SshEnvelope.KdfParams(mKiB = 9 * 1024, t = 2, p = 1)
        a.keyManager.changePassphrase("newpassphrase456", params = fast2, now = a.now)
        val p2 = a.export()
        assertEquals(2, p2.rev)

        val blocked = b.import(p2.bytes)
        assertTrue(blocked is SyncImportOutcome.NeedsPassphrase)
        assertEquals(PassphraseReason.PASS_SLOT_CHANGED, (blocked as SyncImportOutcome.NeedsPassphrase).reason)
        val untouched = b.db.syncStateDao().get()!!
        assertEquals(before.maxSeenRev, untouched.maxSeenRev)
        assertEquals(before.pendingUpload, untouched.pendingUpload)
        assertArrayEquals(before.wrappedVmkPassphrase, untouched.wrappedVmkPassphrase)
        assertArrayEquals(before.kdfSalt, untouched.kdfSalt)
        assertEquals(before.kdfParams, untouched.kdfParams)
        assertEquals("box", b.store.host(hostId)!!.name)

        val accepted = b.import(p2.bytes, newPassphrase = "newpassphrase456")
        assertTrue(accepted is SyncImportOutcome.Completed)
        assertTrue((accepted as SyncImportOutcome.Completed).report.slotAdopted)
        val after = b.db.syncStateDao().get()!!
        val header = SshEnvelope.parse(p2.bytes).header
        assertArrayEquals(header.passSlotBlob, after.wrappedVmkPassphrase)
        assertArrayEquals(header.kdfSalt, after.kdfSalt)
        assertEquals(header.kdfParams, SshEnvelope.KdfParams.parseJson(after.kdfParams))
        assertEquals(2, after.maxSeenRev)
        assertEquals("box", b.store.host(hostId)!!.name)
        val bExport = b.export()
        val bHeader = SshEnvelope.parse(bExport.bytes).header
        assertEquals(header.kdfParams, bHeader.kdfParams)
        assertArrayEquals(header.passSlotBlob, bHeader.passSlotBlob)
        assertNull(
            SshEnvelope.openPassSlot(
                bHeader.passWrappedVmk,
                "passphrase123",
                bHeader.kdfSalt,
                bHeader.passWrapNonce,
                bHeader.kdfParams,
            ),
        )
        assertNotNull(
            SshEnvelope.openPassSlot(
                bHeader.passWrappedVmk,
                "newpassphrase456",
                bHeader.kdfSalt,
                bHeader.passWrapNonce,
                bHeader.kdfParams,
            ),
        )
    }

    @Test
    fun `vmk changed requires new passphrase and adopts both slots on reentry`() = runBlocking {
        val a = Device("PhoneA")
        val b = Device("PhoneB")
        val oldRecovery = a.setup()
        val hostId = a.store.saveHost(hostReq("box", saveIntent = false, newPassword = "")).uuid
        val p1 = a.export()
        assertTrue(b.import(p1.bytes, passphrase = "passphrase123") is SyncImportOutcome.Completed)

        val rotated = a.keyManager.rotateVmk("rotated-pass-123", oldPassphrase = null, params = fast, now = a.now)
        val p2 = a.export()
        val rejected = b.import(p2.bytes, passphrase = "passphrase123")
        assertTrue(rejected is SyncImportOutcome.Rejected)
        assertEquals(SyncRejectCode.WRONG_PASSPHRASE.wire, (rejected as SyncImportOutcome.Rejected).code)
        val before = b.db.syncStateDao().get()!!
        assertArrayEquals(before.wrappedVmkPassphrase, b.db.syncStateDao().get()!!.wrappedVmkPassphrase)

        val accepted = b.import(p2.bytes, newPassphrase = "rotated-pass-123")
        assertTrue(accepted is SyncImportOutcome.Completed)
        assertTrue((accepted as SyncImportOutcome.Completed).report.slotAdopted)
        val newVmk = a.keyManager.currentVmk()!!
        assertArrayEquals(newVmk, b.keyManager.currentVmk())
        val bHeader = SshEnvelope.parse(b.export().bytes).header
        val oldRecoveryBytes = SshEnvelope.RecoveryKeyCodec.decode(oldRecovery)!!
        assertNull(
            SshEnvelope.openRecoverySlot(
                bHeader.recoveryWrappedVmk,
                oldRecoveryBytes,
                bHeader.recoverySalt,
                bHeader.recoveryWrapNonce,
            ),
        )
        assertNotNull(
            SshEnvelope.openRecoverySlot(
                bHeader.recoveryWrappedVmk,
                SshEnvelope.RecoveryKeyCodec.decode(rotated.recoveryKeyText)!!,
                bHeader.recoverySalt,
                bHeader.recoveryWrapNonce,
            ),
        )
        assertNotNull(b.store.host(hostId))
    }

    @Test
    fun `forced old package after passphrase change does not roll back local new slot`() = runBlocking {
        val a = Device("PhoneA")
        val b = Device("PhoneB")
        a.setup()
        val hostId = a.store.saveHost(hostReq("box", saveIntent = false, newPassword = "")).uuid
        val p1 = a.export()
        assertTrue(b.import(p1.bytes, passphrase = "passphrase123") is SyncImportOutcome.Completed)
        a.keyManager.changePassphrase("newpassphrase456", params = fast, now = a.now)
        val p2 = a.export()
        val accepted = b.import(p2.bytes, newPassphrase = "newpassphrase456")
        assertTrue(accepted is SyncImportOutcome.Completed)
        val afterNew = b.db.syncStateDao().get()!!
        assertArrayEquals(SshEnvelope.parse(p2.bytes).header.passSlotBlob, afterNew.wrappedVmkPassphrase)
        assertArrayEquals(SshEnvelope.parse(p2.bytes).header.kdfSalt, afterNew.kdfSalt)
        assertEquals(2, afterNew.maxSeenRev)

        val forced = b.import(p1.bytes, passphrase = "passphrase123", forceOldRev = true)
        assertTrue(forced is SyncImportOutcome.Completed)
        val report = (forced as SyncImportOutcome.Completed).report
        assertTrue(report.oldPackageSlotsNotAdopted)
        assertFalse(report.slotAdopted)
        val afterOld = b.db.syncStateDao().get()!!
        assertArrayEquals(afterNew.wrappedVmkPassphrase, afterOld.wrappedVmkPassphrase)
        assertArrayEquals(afterNew.kdfSalt, afterOld.kdfSalt)
        assertEquals(afterNew.kdfParams, afterOld.kdfParams)
        assertEquals(2, afterOld.maxSeenRev)
        assertNotNull(b.store.host(hostId))
        val bHeader = SshEnvelope.parse(b.export().bytes).header
        assertArrayEquals(afterNew.wrappedVmkPassphrase, bHeader.passSlotBlob)
    }

    @Test
    fun `recovery slot change adopts new slot clears local recovery copy and reports invalidation`() = runBlocking {
        val a = Device("PhoneA")
        val b = Device("PhoneB")
        a.setup()
        val hostId = a.store.saveHost(hostReq("box", saveIntent = false, newPassword = "")).uuid
        val p1 = a.export()
        assertTrue(b.import(p1.bytes, passphrase = "passphrase123") is SyncImportOutcome.Completed)
        // Give B a local recovery-key copy matching its current slot first.
        b.keyManager.regenerateRecoveryKey(now = b.now)
        assertNotNull(b.db.syncStateDao().get()!!.wrappedRecoveryKey)

        val regenerated = a.keyManager.regenerateRecoveryKey(now = a.now)
        val p2 = a.export()
        val header = SshEnvelope.parse(p2.bytes).header
        val accepted = b.import(p2.bytes)
        assertTrue(accepted is SyncImportOutcome.Completed)
        val report = (accepted as SyncImportOutcome.Completed).report
        assertTrue(report.slotAdopted)
        assertTrue(report.recoveryKeyInvalidated)
        val after = b.db.syncStateDao().get()!!
        assertNull(after.wrappedRecoveryKey)
        assertNull(b.keyManager.viewRecoveryKey())
        assertArrayEquals(header.recoverySlotBlob, after.wrappedVmkRecovery)
        assertArrayEquals(header.recoverySalt, after.recoverySalt)
        assertNotNull(b.store.host(hostId))
        val bHeader = SshEnvelope.parse(b.export().bytes).header
        assertArrayEquals(header.recoverySlotBlob, bHeader.recoverySlotBlob)
        assertArrayEquals(header.recoverySalt, bHeader.recoverySalt)
        assertNotNull(
            SshEnvelope.openRecoverySlot(
                bHeader.recoveryWrappedVmk,
                SshEnvelope.RecoveryKeyCodec.decode(regenerated)!!,
                bHeader.recoverySalt,
                bHeader.recoveryWrapNonce,
            ),
        )
    }

    @Test
    fun `rev is consumed before bytes are written and survives service restart`() = runBlocking {
        val a = Device("PhoneA")
        a.setup()
        a.store.saveHost(hostReq("box", saveIntent = false, newPassword = ""))
        val first = a.service.prepareFileExport(a.now)
        assertEquals(1, first.rev)
        assertEquals(0, a.db.syncStateDao().get()!!.maxSeenRev)
        // Process dies before writing/confirming: rev stays consumed.
        val second = a.newService(null).prepareFileExport(a.now)
        assertEquals(2, second.rev)
        assertEquals(0, a.db.syncStateDao().get()!!.maxSeenRev)
        val thirdService = a.newService(null)
        val third = thirdService.prepareFileExport(a.now)
        assertEquals(3, third.rev)
        thirdService.completeFileExport(third, true)
        assertEquals(3, a.db.syncStateDao().get()!!.maxSeenRev)
    }
}
