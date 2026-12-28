package com.justnpcx.starveil.feature.ssh.data

import android.content.Context
import android.database.Cursor
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.feature.ssh.crypto.EnvelopeKeyMaterialCipher
import com.justnpcx.starveil.feature.ssh.crypto.InMemoryKeystoreAesGcm
import com.justnpcx.starveil.feature.ssh.crypto.JcaKeyAuthCipher
import com.justnpcx.starveil.feature.ssh.crypto.KeyMaterialAuthRequiredException
import com.justnpcx.starveil.feature.ssh.crypto.SecretCipher
import com.justnpcx.starveil.feature.ssh.crypto.SshKeyAlgorithm
import com.justnpcx.starveil.feature.ssh.crypto.SshKeyImportError
import com.justnpcx.starveil.feature.ssh.crypto.SshKeyImportResult
import com.justnpcx.starveil.feature.ssh.crypto.SshKeyParser
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.SecureRandom
import kotlinx.coroutines.runBlocking
import org.connectbot.sshlib.SshKeys
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private class EStoreCipher : SecretCipher {
    override fun wrap(plain: ByteArray): ByteArray =
        byteArrayOf(0x42) + plain.map { (it.toInt() xor 0x5A).toByte() }.toByteArray()

    override fun unwrap(blob: ByteArray): ByteArray {
        require(blob.isNotEmpty() && blob[0] == 0x42.toByte()) { "bad blob" }
        return blob.drop(1).map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = android.app.Application::class)
class SshStoreETest {

    companion object {
        @BeforeClass
        @JvmStatic
        fun setUpClass() {
            SshKeys.ensureEd25519Support()
        }
    }

    private lateinit var db: SshDatabase
    private lateinit var cipher: EStoreCipher
    private lateinit var keystore: InMemoryKeystoreAesGcm
    private lateinit var keyCipher: EnvelopeKeyMaterialCipher
    private lateinit var store: SshStore
    private var now = 20_000L

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, SshDatabase::class.java)
            .addCallback(SshDatabase.seedCallback("TestPhone", { 1_000L }))
            .allowMainThreadQueries()
            .build()
        cipher = EStoreCipher()
        keystore = InMemoryKeystoreAesGcm()
        keyCipher = EnvelopeKeyMaterialCipher(keystore)
        store = SshStore(db, cipher, clock = { now }, keyCipher = keyCipher)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun state() = db.syncStateDao().get()!!

    private fun assertStateSame(expected: SshSyncStateEntity, actual: SshSyncStateEntity) {
        assertEquals(expected.toString(), actual.toString())
    }

    private suspend inline fun <reified T : Throwable> expectThrows(block: suspend () -> Unit): T {
        try {
            block()
        } catch (e: Throwable) {
            if (e is T) return e
            throw e
        }
        throw AssertionError("expected ${T::class.simpleName}")
    }

    private fun rawKeyCiphertext(uuid: String): ByteArray =
        db.query(
            "SELECT private_ciphertext FROM ssh_key WHERE uuid = ?",
            arrayOf<Any?>(uuid),
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            cursor.getBlob(0)
        }

    private fun assertNoStringInKeyTable(needle: String) {
        db.query("SELECT * FROM ssh_key", emptyArray()).use { c ->
            while (c.moveToNext()) {
                for (i in 0 until c.columnCount) {
                    when (c.getType(i)) {
                        Cursor.FIELD_TYPE_STRING ->
                            assertFalse("column $i leaked secret", c.getString(i).contains(needle))
                        Cursor.FIELD_TYPE_BLOB -> assertFalse(
                            "column $i leaked secret",
                            String(c.getBlob(i), Charsets.ISO_8859_1).contains(needle),
                        )
                    }
                }
            }
        }
    }

    private fun ed25519Pair(): KeyPair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()

    private fun rsaPair(bits: Int): KeyPair =
        KeyPairGenerator.getInstance("RSA").apply {
            initialize(bits, SecureRandom())
        }.generateKeyPair()

    private fun openSsh(pair: KeyPair, passphrase: String? = null): ByteArray =
        SshKeys.encodeOpenSshPrivateKey(pair, passphrase).toByteArray(Charsets.UTF_8)

    private fun payloadOf(blob: ByteArray): ByteArray {
        val wrappedLen = ((blob[9].toInt() and 0xFF) shl 8) or (blob[10].toInt() and 0xFF)
        return blob.copyOfRange(11 + wrappedLen, blob.size)
    }

    @Test
    fun `generated key uses per-key DEK envelope and decrypts to PKCS8 PEM`() = runBlocking {
        val firstId = store.createEd25519Key(" laptop ")
        val first = store.key(firstId)!!
        assertEquals("laptop", first.name)
        assertEquals("ed25519", first.algorithm)
        assertEquals("generated", first.source)
        assertEquals(0, first.syncOptIn)
        assertTrue(first.publicKey.startsWith("ssh-ed25519 "))
        assertTrue(first.fingerprint.startsWith("SHA256:"))
        assertNotNull(first.secretRev)
        assertEquals(first.secretRev, first.secretRevLocal)

        val raw = rawKeyCiphertext(firstId)
        assertTrue(raw.contentEquals(first.privateCiphertext))
        assertTrue(keyCipher.isEnvelope(raw))
        assertEquals("STVDEK01", String(raw, 0, 8, Charsets.US_ASCII))
        assertFalse(raw.toString(Charsets.UTF_8).contains("BEGIN PRIVATE KEY"))
        assertTrue(keystore.keys.containsKey("starveil.ssh.dek.$firstId"))

        val pem = store.decryptPrivateKeyPem(first)!!
        assertTrue(pem.contains("BEGIN PRIVATE KEY"))

        val secondId = store.createEd25519Key("desktop")
        val second = store.key(secondId)!!
        assertFalse(first.privateCiphertext!!.contentEquals(second.privateCiphertext!!))
        assertFalse(payloadOf(first.privateCiphertext!!).contentEquals(payloadOf(second.privateCiphertext!!)))
        assertTrue(keystore.keys.containsKey("starveil.ssh.dek.$secondId"))
    }

    @Test
    fun `createKey supports ecdsa p256 and refuses rsa generation`() = runBlocking {
        val ecId = store.createKey("ec", SshKeyAlgorithm.ECDSA_P256)
        val ec = store.key(ecId)!!
        assertEquals("ecdsa-p256", ec.algorithm)
        assertTrue(ec.publicKey.startsWith("ecdsa-sha2-nistp256 "))
        assertTrue(store.decryptPrivateKeyPem(ec)!!.contains("BEGIN PRIVATE KEY"))

        val error = expectThrows<SshValidationException> {
            store.createKey("rsa", SshKeyAlgorithm.RSA)
        }
        assertEquals("key_algorithm", error.field)
        assertEquals("unsupported", error.code)

        val emptyName = expectThrows<SshValidationException> {
            store.createKey("   ")
        }
        assertEquals("key_name", emptyName.field)
        assertEquals("required", emptyName.code)
    }

    @Test
    fun `import plain key stores envelope and duplicate fingerprint is not reinserted`() = runBlocking {
        val blob = openSsh(ed25519Pair())
        val outcome = store.importKey(" imported ", blob)
        assertTrue(outcome is KeyImportOutcome.Created)
        val uuid = (outcome as KeyImportOutcome.Created).uuid
        val key = store.key(uuid)!!
        assertEquals("imported", key.name)
        assertEquals("imported", key.source)
        assertEquals("ed25519", key.algorithm)
        assertEquals(0, key.privateEncrypted)
        assertEquals(0, key.syncOptIn)
        assertEquals(0, key.syncOptInEffective)
        assertTrue(keyCipher.isEnvelope(key.privateCiphertext!!))
        assertTrue(store.decryptPrivateKeyBlob(key)!!.contentEquals(blob))
        assertTrue(store.decryptPrivateKeyPem(key)!!.contains("BEGIN OPENSSH PRIVATE KEY"))

        val stateBefore = state()
        val duplicate = store.importKey("other name", blob)
        assertEquals(KeyImportOutcome.Duplicate(uuid), duplicate)
        assertEquals(1, store.keys().size)
        assertStateSame(stateBefore, state())
        assertEquals(listOf(uuid), store.keysByFingerprint(key.fingerprint).map { it.uuid })
    }

    @Test
    fun `import encrypted key keeps original encrypted blob and passphrase never hits disk`() = runBlocking {
        val blob = openSsh(ed25519Pair(), "open-pass")
        assertEquals(
            KeyImportOutcome.Rejected(SshKeyImportError.PassphraseRequired),
            store.importKey("enc", blob),
        )
        assertEquals(
            KeyImportOutcome.Rejected(SshKeyImportError.WrongPassphrase),
            store.importKey("enc", blob, "wrong-pass"),
        )
        val outcome = store.importKey("enc", blob, "open-pass")
        assertTrue(outcome is KeyImportOutcome.Created)
        val uuid = (outcome as KeyImportOutcome.Created).uuid
        val key = store.key(uuid)!!
        assertEquals(1, key.privateEncrypted)
        assertEquals("imported", key.source)
        assertTrue(keyCipher.isEnvelope(key.privateCiphertext!!))
        assertTrue(store.decryptPrivateKeyBlob(key)!!.contentEquals(blob))
        assertTrue(store.decryptPrivateKeyPem(key)!!.contains("BEGIN OPENSSH PRIVATE KEY"))
        assertNoStringInKeyTable("open-pass")
        assertNoStringInKeyTable("wrong-pass")
        assertFalse(String(key.privateCiphertext!!, Charsets.ISO_8859_1).contains("open-pass"))
    }

    @Test
    fun `imports rsa 2048 as rsa and rejects rsa 1024 explicitly`() = runBlocking {
        val blob = openSsh(rsaPair(2048))
        val outcome = store.importKey("rsa2048", blob)
        assertTrue(outcome is KeyImportOutcome.Created)
        val key = store.key((outcome as KeyImportOutcome.Created).uuid)!!
        assertEquals("rsa", key.algorithm)
        assertTrue(key.publicKey.startsWith("ssh-rsa "))
        assertTrue(key.fingerprint.startsWith("SHA256:"))

        val small = openSsh(rsaPair(1024))
        assertEquals(
            KeyImportOutcome.Rejected(SshKeyImportError.RsaTooSmall(1024)),
            store.importKey("rsa1024", small),
        )
        assertEquals(1, store.keys().size)
    }

    @Test
    fun `export decrypts in memory and re-encrypts with new passphrase without altering stored blob`() =
        runBlocking {
            val original = openSsh(ed25519Pair(), "old-pass")
            val uuid = (store.importKey("enc", original, "old-pass") as KeyImportOutcome.Created).uuid
            val key = store.key(uuid)!!

            val exported = store.exportPrivateKeyOpenSsh(key, "old-pass", "new-pass")
            assertTrue(exported.startsWith("-----BEGIN OPENSSH PRIVATE KEY-----"))
            val reparsed = SshKeyParser.parsePrivateKey(exported.toByteArray(), "new-pass")
            assertTrue(reparsed is SshKeyImportResult.Success)
            assertEquals(key.fingerprint, (reparsed as SshKeyImportResult.Success).fingerprint)
            assertEquals(
                SshKeyImportError.WrongPassphrase,
                (SshKeyParser.parsePrivateKey(exported.toByteArray(), "old-pass") as SshKeyImportResult.Failure).error,
            )
            assertEquals(
                SshKeyImportError.PassphraseRequired,
                (SshKeyParser.parsePrivateKey(exported.toByteArray()) as SshKeyImportResult.Failure).error,
            )
            val stored = store.key(uuid)!!
            assertEquals(1, stored.privateEncrypted)
            assertTrue(store.decryptPrivateKeyBlob(stored)!!.contentEquals(original))

            val genId = store.createEd25519Key("gen")
            val gen = store.key(genId)!!
            val exportedGen = store.exportPrivateKeyOpenSsh(gen, null, "gen-export")
            val genParsed = SshKeyParser.parsePrivateKey(exportedGen.toByteArray(), "gen-export")
            assertEquals(
                gen.fingerprint,
                (genParsed as SshKeyImportResult.Success).fingerprint,
            )
        }

    @Test
    fun `rename and sync opt-in follow version rules with local-only effective confirmation`() =
        runBlocking {
            val uuid = store.createEd25519Key("old")
            val initial = store.key(uuid)!!
            val same = store.renameKey(uuid, "old")
            assertFalse(same.versioned)
            assertEquals(initial.sync, store.key(uuid)!!.sync)

            val renamed = store.renameKey(uuid, "new")
            assertTrue(renamed.versioned)
            val afterRename = store.key(uuid)!!
            assertEquals("new", afterRename.name)
            assertEquals(initial.sync.contentHash, afterRename.sync.parentHash)
            assertEquals(SshContentHash.key(afterRename), afterRename.sync.contentHash)
            assertEquals(1, state().pendingUpload)

            val stateBefore = state()
            val noChange = store.setSyncOptIn(uuid, false)
            assertFalse(noChange.versioned)
            assertStateSame(stateBefore, state())

            val enabled = store.setSyncOptIn(uuid, true)
            assertTrue(enabled.versioned)
            val synced = store.key(uuid)!!
            assertEquals(1, synced.syncOptIn)
            assertEquals(1, synced.syncOptInEffective)
            assertEquals(SshContentHash.key(synced), synced.sync.contentHash)

            // Intent on + effective off (e.g. synced intent): confirming is local-only.
            val intentOnly = synced.copy(syncOptIn = 1, syncOptInEffective = 0)
            db.keyDao().upsert(
                intentOnly.copy(sync = intentOnly.sync.copy(contentHash = SshContentHash.key(intentOnly))),
            )
            val beforeConfirm = state()
            val confirm = store.setSyncOptIn(uuid, true)
            assertFalse(confirm.versioned)
            assertEquals(1, store.key(uuid)!!.syncOptInEffective)
            assertStateSame(beforeConfirm, state())
        }

    @Test
    fun `require auth each connect rewraps DEK and enforces authorized cipher`() = runBlocking {
        val uuid = store.createEd25519Key("authkey")
        val initial = store.key(uuid)!!
        val initialPayload = payloadOf(initial.privateCiphertext!!)
        assertFalse(keyCipher.isAuthBound(initial.privateCiphertext!!))

        // Enabling without an authorized cipher fails and leaves the row alone.
        expectThrows<KeyMaterialAuthRequiredException> {
            store.setRequireAuthEachConnect(uuid, true)
        }
        assertEquals(0, store.key(uuid)!!.requireAuthEachConnect)

        val encrypt = JcaKeyAuthCipher(keyCipher.newAuthCipher(uuid, encrypt = true), encrypt = true)
        val enabled = store.setRequireAuthEachConnect(uuid, true, encrypt)
        assertTrue(enabled.versioned)
        val bound = store.key(uuid)!!
        assertEquals(1, bound.requireAuthEachConnect)
        assertTrue(keyCipher.isAuthBound(bound.privateCiphertext!!))
        assertTrue(initialPayload.contentEquals(payloadOf(bound.privateCiphertext!!)))
        assertEquals(SshContentHash.key(bound), bound.sync.contentHash)
        assertEquals(initial.sync.contentHash, bound.sync.parentHash)
        assertFalse(keystore.keys.containsKey("starveil.ssh.dek.$uuid"))
        assertTrue(keystore.keys.containsKey("starveil.ssh.dek.auth.$uuid"))

        try {
            store.decryptPrivateKeyPem(bound)
            fail("auth-bound key must not unwrap without an authorized cipher")
        } catch (_: KeyMaterialAuthRequiredException) {
        }
        val decrypt = JcaKeyAuthCipher(
            keyCipher.newAuthCipher(uuid, encrypt = false, existingBlob = bound.privateCiphertext!!),
            encrypt = false,
        )
        assertTrue(store.decryptPrivateKeyPem(bound, decrypt)!!.contains("BEGIN PRIVATE KEY"))

        val disableCipher = JcaKeyAuthCipher(
            keyCipher.newAuthCipher(uuid, encrypt = false, existingBlob = bound.privateCiphertext!!),
            encrypt = false,
        )
        val disabled = store.setRequireAuthEachConnect(uuid, false, disableCipher)
        assertTrue(disabled.versioned)
        val back = store.key(uuid)!!
        assertEquals(0, back.requireAuthEachConnect)
        assertFalse(keyCipher.isAuthBound(back.privateCiphertext!!))
        assertTrue(initialPayload.contentEquals(payloadOf(back.privateCiphertext!!)))
        assertTrue(keystore.keys.containsKey("starveil.ssh.dek.$uuid"))
        assertFalse(keystore.keys.containsKey("starveil.ssh.dek.auth.$uuid"))
        assertTrue(store.decryptPrivateKeyPem(back)!!.contains("BEGIN PRIVATE KEY"))
    }

    @Test
    fun `legacy single-alias blob is migrated lazily without version bump`() = runBlocking {
        val plain = ByteArray(32) { (it + 3).toByte() }
        val legacyBlob = cipher.wrap(plain)
        val base = SshKeyEntity(
            uuid = "legacy-1",
            name = "old",
            algorithm = "ed25519",
            publicKey = "ssh-ed25519 AAAA",
            fingerprint = "SHA256:legacy",
            privateCiphertext = legacyBlob,
            privateEncrypted = 0,
            source = "generated",
            secretRev = "rev",
            secretRevLocal = "rev",
            createdAt = 100L,
        )
        val entity = base.copy(
            sync = SyncColumns(
                lamport = 1,
                deviceId = store.selfDevice().deviceId,
                contentHash = SshContentHash.key(base),
                updatedAt = 100L,
            ),
        )
        db.keyDao().upsert(entity)
        val stateBefore = state()

        val pem = store.decryptPrivateKeyPem(entity)!!
        assertTrue(pem.contains("BEGIN PRIVATE KEY"))
        val migrated = store.key("legacy-1")!!
        assertTrue(keyCipher.isEnvelope(migrated.privateCiphertext!!))
        assertEquals(entity.sync, migrated.sync)
        assertStateSame(stateBefore, state())
        assertTrue(store.decryptPrivateKeyBlob(migrated)!!.contentEquals(plain))
    }

    @Test
    fun `deleteKey cascades hosts tombstone and removes keystore aliases after commit`() =
        runBlocking {
            val keyId = store.createEd25519Key("cascade")
            val hostId = store.saveHost(
                HostSaveRequest(
                    name = "Box",
                    address = "10.1.0.1",
                    port = 22,
                    username = "root",
                    authMethod = "key",
                    keyUuid = keyId,
                ),
            ).uuid
            val encrypt = JcaKeyAuthCipher(keyCipher.newAuthCipher(keyId, encrypt = true), encrypt = true)
            store.setRequireAuthEachConnect(keyId, true, encrypt)
            val bound = store.key(keyId)!!
            val hostBefore = store.host(hostId)!!
            assertTrue(keystore.keys.containsKey("starveil.ssh.dek.auth.$keyId"))

            val beforeState = state()
            val outcome = store.deleteKey(keyId)
            assertEquals(1, outcome.affectedHosts)
            assertNull(store.key(keyId))
            val host = store.host(hostId)!!
            assertNull(host.keyUuid)
            assertEquals("key", host.authMethod)
            assertEquals(hostBefore.sync.contentHash, host.sync.parentHash)
            val tomb = store.tombstones().single { it.entityType == SshEntityTypes.KEY }
            assertEquals(bound.sync.contentHash, tomb.parentHash)
            assertEquals(
                bound.sync.contentHash,
                AncestorChain.decode(tomb.ancestorHashes).first(),
            )
            assertFalse(keystore.keys.containsKey("starveil.ssh.dek.$keyId"))
            assertFalse(keystore.keys.containsKey("starveil.ssh.dek.auth.$keyId"))
            assertEquals(beforeState.lamportCounter + 2, state().lamportCounter)

            // Rolled-back delete keeps the row and its Keystore alias.
            val failId = store.createEd25519Key("fail")
            val failing = SshStore(
                db,
                cipher,
                clock = { now },
                fault = { throw IllegalStateException("boom") },
                keyCipher = keyCipher,
            )
            try {
                failing.deleteKey(failId)
                fail("expected rollback")
            } catch (_: IllegalStateException) {
            }
            assertNotNull(store.key(failId))
            assertTrue(keystore.keys.containsKey("starveil.ssh.dek.$failId"))
        }
}
