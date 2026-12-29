package com.justnpcx.starveil.feature.ssh.sync

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.model.SubscriptionCredentialContract
import com.justnpcx.starveil.core.model.json.Json
import com.justnpcx.starveil.feature.ssh.crypto.EnvelopeKeyMaterialCipher
import com.justnpcx.starveil.feature.ssh.crypto.InMemoryKeystoreAesGcm
import com.justnpcx.starveil.feature.ssh.crypto.KeyMaterialCipher
import com.justnpcx.starveil.feature.ssh.crypto.SecretCipher
import com.justnpcx.starveil.feature.ssh.data.ForwardRuleSaveRequest
import com.justnpcx.starveil.feature.ssh.data.HostSaveRequest
import com.justnpcx.starveil.feature.ssh.data.SshContentHash
import com.justnpcx.starveil.feature.ssh.data.SshDatabase
import com.justnpcx.starveil.feature.ssh.data.SshEntityTypes
import com.justnpcx.starveil.feature.ssh.data.SshStore
import com.justnpcx.starveil.feature.ssh.forward.ForwardRules
import com.justnpcx.starveil.feature.ssh.prefs.TerminalPrefsStore
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private class ForwardSyncCipher : SecretCipher {
    override fun wrap(plain: ByteArray): ByteArray =
        byteArrayOf(0x42) + plain.map { (it.toInt() xor 0x5A).toByte() }.toByteArray()

    override fun unwrap(blob: ByteArray): ByteArray {
        require(blob.isNotEmpty() && blob[0] == 0x42.toByte()) { "bad blob" }
        return blob.drop(1).map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
    }
}

private class ForwardSubContract : SubscriptionCredentialContract {
    var blob: ByteArray? = null
    override fun read(): ByteArray? = blob?.copyOf()
    override fun write(blob: ByteArray?): Result<Unit> = runCatching { this.blob = blob?.copyOf() }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = android.app.Application::class)
class SshSyncForwardTest {

    private lateinit var context: Context
    private val devices = mutableListOf<Device>()
    private val fast = SshEnvelope.KdfParams(mKiB = 8 * 1024, t = 1, p = 1)

    private inner class Device(val name: String) {
        val db: SshDatabase = Room.inMemoryDatabaseBuilder(context, SshDatabase::class.java)
            .addCallback(SshDatabase.seedCallback(name, { 1_000L }))
            .allowMainThreadQueries()
            .build()
        val cipher = ForwardSyncCipher()
        val keystore = InMemoryKeystoreAesGcm()
        val keyCipher: KeyMaterialCipher = EnvelopeKeyMaterialCipher(keystore)
        val prefsFile = File(context.cacheDir, "prefs-${UUID.randomUUID()}.preferences_pb")
        val prefs = TerminalPrefsStore(prefsFile)
        val sub = ForwardSubContract()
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
            clock = { now },
            aead = SshEnvelope.BcChaCha20Poly1305,
        )

        init {
            devices += this
        }

        suspend fun setup() {
            keyManager.setupSync("passphrase123", fast, now)
        }

        suspend fun export(): PreparedFileExport {
            val prepared = service.prepareFileExport(now)
            service.completeFileExport(prepared, true)
            return prepared
        }

        suspend fun import(bytes: ByteArray): SyncImportOutcome = service.importPackage(
            bytes = bytes,
            passphrase = "passphrase123",
            newPassphrase = null,
            forceOldRev = false,
            decisions = emptyMap(),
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

    private suspend fun host(device: Device): String = device.store.saveHost(
        HostSaveRequest(
            name = "box",
            address = "10.0.0.1",
            port = 22,
            username = "root",
            authMethod = "password",
        ),
    ).uuid

    @Test
    fun `forward rules sync with pinned hash fields and lan intent degrades locally`() = runBlocking {
        val a = Device("PhoneA")
        val b = Device("PhoneB")
        a.setup()
        b.setup()
        val hostId = host(a)
        val localLoop = a.store.saveForwardRule(
            ForwardRuleSaveRequest(
                hostUuid = hostId,
                type = ForwardRules.LOCAL,
                listenPort = 8080,
                targetAddress = "10.0.0.5",
                targetPort = 80,
            ),
        ).uuid
        val degraded = a.store.saveForwardRule(
            ForwardRuleSaveRequest(
                hostUuid = hostId,
                type = ForwardRules.LOCAL,
                listenAddress = "0.0.0.0",
                listenPort = 8081,
                targetAddress = "10.0.0.6",
                targetPort = 81,
                bindLanIntent = true,
                bindLanEffective = false,
            ),
        ).uuid
        val lanOn = a.store.saveForwardRule(
            ForwardRuleSaveRequest(
                hostUuid = hostId,
                type = ForwardRules.DYNAMIC,
                listenAddress = "0.0.0.0",
                listenPort = 1080,
                bindLanIntent = true,
                bindLanEffective = true,
            ),
        ).uuid

        val prepared = a.export()
        assertTrue(prepared.report.securityPending.any {
            it.entityType == SshEntityTypes.FORWARD_RULE && it.uuid == degraded && it.field == "bind_lan"
        })
        val json = String(SshEnvelope.openPayload(
            SshEnvelope.parse(prepared.bytes),
            SshEnvelope.openPassSlot(
                SshEnvelope.parse(prepared.bytes).header.passWrappedVmk,
                "passphrase123",
                SshEnvelope.parse(prepared.bytes).header.kdfSalt,
                SshEnvelope.parse(prepared.bytes).header.passWrapNonce,
                SshEnvelope.parse(prepared.bytes).header.kdfParams,
            )!!,
        ), Charsets.UTF_8)
        assertTrue(json.contains("\"schema_ver\":3"))
        assertFalse(json.contains("bind_lan_effective"))
        val root = Json.parse(json) as Map<*, *>
        val records = (root["records"] as List<*>).map { it as Map<*, *> }
        val ruleRecords = records.filter { it["entity_type"] == SshEntityTypes.FORWARD_RULE }
        assertEquals(3, ruleRecords.size)
        val wire = ruleRecords.first { it["uuid"] == lanOn }
        val expectedHash = SshContentHash.compute(
            SshEntityTypes.FORWARD_RULE,
            lanOn,
            SshContentHash.forwardRuleFields(
                hostUuid = hostId,
                type = ForwardRules.DYNAMIC,
                listenAddress = "0.0.0.0",
                listenPort = 1080,
                targetAddress = null,
                targetPort = null,
                enabled = 1,
                bindLan = 1,
            ),
        )
        assertEquals(expectedHash, wire["content_hash"])
        assertFalse(wire.containsKey("password"))
        assertFalse(wire.containsKey("bind_lan_effective"))

        // B imports: loopback rule stays loopback; LAN-intent rules degrade to
        // effective=0 (loopback only) and are reported as security pending.
        val outcome = b.import(prepared.bytes)
        assertTrue(outcome is SyncImportOutcome.Completed)
        val report = (outcome as SyncImportOutcome.Completed).report
        assertTrue(report.securityPending.any {
            it.entityType == SshEntityTypes.FORWARD_RULE && it.uuid == degraded && it.field == "bind_lan"
        })
        assertTrue(report.securityPending.any {
            it.entityType == SshEntityTypes.FORWARD_RULE && it.uuid == lanOn && it.field == "bind_lan"
        })
        val bLoop = b.store.forwardRule(localLoop)!!
        assertEquals(0, bLoop.bindLan)
        assertEquals(0, bLoop.bindLanEffective)
        assertEquals("127.0.0.1", ForwardRules.effectiveListenHost(bLoop))
        val bDegraded = b.store.forwardRule(degraded)!!
        assertEquals(1, bDegraded.bindLan)
        assertEquals(0, bDegraded.bindLanEffective)
        assertEquals("127.0.0.1", ForwardRules.effectiveListenHost(bDegraded))
        val bLan = b.store.forwardRule(lanOn)!!
        assertEquals(1, bLan.bindLan)
        assertEquals(0, bLan.bindLanEffective)
        assertEquals("127.0.0.1", ForwardRules.effectiveListenHost(bLan))

        // Local confirm on B flips effective only; version unchanged.
        val lamport = bLan.sync.lamport
        b.store.setForwardRuleBindLan(lanOn, true)
        val confirmed = b.store.forwardRule(lanOn)!!
        assertEquals(1, confirmed.bindLanEffective)
        assertEquals("0.0.0.0", ForwardRules.effectiveListenHost(confirmed))
        assertEquals(lamport, confirmed.sync.lamport)

        // B exports with intent still on; A imports without gaining effective.
        val pB = b.export()
        val back = a.import(pB.bytes)
        assertTrue(back is SyncImportOutcome.Completed)
        val aLan = a.store.forwardRule(lanOn)!!
        assertEquals(1, aLan.bindLanEffective)
    }

    @Test
    fun `forward rule tombstone deletes local rule and extra local field is rejected`() = runBlocking {
        val a = Device("PhoneA")
        val b = Device("PhoneB")
        a.setup()
        b.setup()
        val hostId = host(a)
        val ruleId = a.store.saveForwardRule(
            ForwardRuleSaveRequest(
                hostUuid = hostId,
                type = ForwardRules.REMOTE,
                listenPort = 9000,
                targetAddress = "127.0.0.1",
                targetPort = 3000,
            ),
        ).uuid
        val p1 = a.export()
        assertTrue(b.import(p1.bytes) is SyncImportOutcome.Completed)
        assertNotNull(b.store.forwardRule(ruleId))

        a.store.deleteForwardRule(ruleId)
        val p2 = a.export()
        val out = b.import(p2.bytes)
        assertTrue(out is SyncImportOutcome.Completed)
        assertNull(b.store.forwardRule(ruleId))

        // A record carrying the local-only field is rejected per-record.
        val bad = WireRecord(
            entityType = SshEntityTypes.FORWARD_RULE,
            uuid = "11111111-1111-1111-1111-111111111111",
            fields = linkedMapOf(
                "host_uuid" to hostId,
                "type" to ForwardRules.LOCAL,
                "listen_address" to "0.0.0.0",
                "listen_port" to 8080,
                "target_address" to "10.0.0.5",
                "target_port" to 80,
                "enabled" to 1,
                "bind_lan" to 1,
                "bind_lan_effective" to 1,
            ),
            sync = WireSync(
                lamport = 1,
                deviceId = UUID.randomUUID().toString(),
                parentHash = null,
                ancestorHashes = emptyList(),
                contentHash = SshContentHash.compute(
                    SshEntityTypes.FORWARD_RULE,
                    "11111111-1111-1111-1111-111111111111",
                    SshContentHash.forwardRuleFields(
                        hostUuid = hostId,
                        type = ForwardRules.LOCAL,
                        listenAddress = "0.0.0.0",
                        listenPort = 8080,
                        targetAddress = "10.0.0.5",
                        targetPort = 80,
                        enabled = 1,
                        bindLan = 1,
                    ),
                ),
                updatedAt = 1,
            ),
        )
        val validation = SshSyncPayloadCodec.validateRecords(listOf(bad))
        assertTrue(validation.valid.isEmpty())
        assertEquals("unexpected_local_field", validation.rejected.single().reason)

        // Old schema_ver=2 packages are rejected whole.
        val schema2 = String(p1.bytes, Charsets.ISO_8859_1)
        assertFalse(schema2.isEmpty())
        val e = runCatching {
            SshSyncPayloadCodec.decode(
                "{\"schema_ver\":2,\"rev\":1,\"device\":{\"id\":\"$hostId\",\"name\":\"x\"},\"records\":[],\"tombstones\":[],\"devices\":[]}"
                    .toByteArray(),
            )
        }.exceptionOrNull()
        assertTrue(e is SshSyncRejectedException)
        assertEquals(SyncRejectCode.INVALID_FORMAT, (e as SshSyncRejectedException).code)
    }
}
