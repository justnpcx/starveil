package com.justnpcx.starveil.feature.ssh.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.feature.ssh.crypto.SecretCipher
import kotlinx.coroutines.runBlocking
import org.junit.After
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

private class FakeCipher : SecretCipher {
    override fun wrap(plain: ByteArray): ByteArray =
        byteArrayOf(0x42) + plain.map { (it.toInt() xor 0x5A).toByte() }.toByteArray()

    override fun unwrap(blob: ByteArray): ByteArray {
        require(blob.isNotEmpty() && blob[0] == 0x42.toByte()) { "bad blob" }
        return blob.drop(1).map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = android.app.Application::class)
class SshStoreTest {

    private lateinit var db: SshDatabase
    private lateinit var store: SshStore
    private var now = 10_000L

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, SshDatabase::class.java)
            .addCallback(SshDatabase.seedCallback("TestPhone", { 1_000L }))
            .allowMainThreadQueries()
            .build()
        store = SshStore(db, FakeCipher(), clock = { now })
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun baseRequest(
        name: String = "Box",
        address: String = "10.0.0.1",
        port: Int = 22,
        username: String = "root",
        authMethod: String = "password",
    ) = HostSaveRequest(
        name = name,
        address = address,
        port = port,
        username = username,
        authMethod = authMethod,
    )

    private suspend fun state() = db.syncStateDao().get()!!

    private suspend fun saveKey(name: String = "k1"): String = store.createEd25519Key(name)

    private suspend fun insertHostScopedSnippet(hostUuid: String, uuid: String = "s1") {
        db.snippetDao().upsert(
            SshSnippetEntity(
                uuid = uuid,
                name = "ls",
                command = "ls",
                scope = "host",
                hostUuid = hostUuid,
                sync = SyncColumns(contentHash = "snip-$uuid"),
            ),
        )
    }

    @Test
    fun `database creation seeds self device and sync state`() = runBlocking {
        val self = store.selfDevice()
        assertEquals("TestPhone", self.name)
        assertEquals(1, self.isSelf)
        assertEquals(1_000L, self.firstSeenAt)
        val s = state()
        assertEquals(1, s.id)
        assertEquals(0, s.pendingUpload)
        assertEquals(0L, s.lamportCounter)
        assertEquals(0L, s.localChangeCounter)
    }

    @Test
    fun `group name validation and rename no-change rule`() = runBlocking {
        expect<SshValidationException>("group_name", "required") { store.createGroup("   ") }
        val gid = store.createGroup("  Work  ")
        assertEquals("Work", store.groups().single().name)
        expect<SshValidationException>("group_name", "duplicate") { store.createGroup("work") }

        val beforeState = state()
        val beforeGroup = store.groups().single()
        val same = store.renameGroup(gid, "Work")
        assertFalse(same.versioned)
        assertStateSame(beforeState, state())
        assertEquals(beforeGroup.sync, store.groups().single().sync)

        val renamed = store.renameGroup(gid, "Home")
        assertTrue(renamed.versioned)
        val after = store.groups().single()
        assertEquals("Home", after.name)
        assertEquals(beforeGroup.sync.contentHash, after.sync.parentHash)
        assertEquals(beforeGroup.sync.contentHash, AncestorChain.decode(after.sync.ancestorHashes).first())
        assertEquals(1, state().pendingUpload)
    }

    @Test
    fun `saveHost validates fields and duplicate triple`() = runBlocking {
        expect<SshValidationException>("name", "required") {
            store.saveHost(baseRequest(name = " "))
        }
        expect<SshValidationException>("address", "required") {
            store.saveHost(baseRequest(address = ""))
        }
        expect<SshValidationException>("port", "range") {
            store.saveHost(baseRequest(port = 0))
        }
        expect<SshValidationException>("port", "range") {
            store.saveHost(baseRequest(port = 65536))
        }
        expect<SshValidationException>("username", "required") {
            store.saveHost(baseRequest(username = ""))
        }
        expect<SshValidationException>("tmux_session", "format") {
            store.saveHost(baseRequest().copy(tmuxSession = "bad session"))
        }
        expect<SshValidationException>("route", "invalid") {
            store.saveHost(baseRequest().copy(route = "warp"))
        }
        expect<SshValidationException>("auth_method", "invalid") {
            store.saveHost(baseRequest().copy(authMethod = "magic"))
        }
        expect<SshValidationException>("group", "missing") {
            store.saveHost(baseRequest().copy(groupUuid = "no-such-group"))
        }
        expect<SshValidationException>("key", "key_missing") {
            store.saveHost(baseRequest(authMethod = "key").copy(keyUuid = null))
        }

        val first = store.saveHost(baseRequest(name = "One"))
        // Same triple, address case-insensitive → duplicate.
        expect<SshValidationException>("address", "duplicate") {
            store.saveHost(baseRequest(name = "Two", address = "10.0.0.1", username = "root"))
        }
        // Different username is a different triple.
        val second = store.saveHost(baseRequest(name = "Two", username = "admin"))
        assertNotEquals(first.uuid, second.uuid)
    }

    @Test
    fun `unchanged save and local-only changes never bump version`() = runBlocking {
        val uuid = store.saveHost(baseRequest()).uuid
        val host = store.host(uuid)!!
        val stateAfterCreate = state()
        now += 5_000

        val same = store.saveHost(baseRequest().copy(uuid = uuid))
        assertFalse(same.versioned)
        assertFalse(same.secretChanged)
        val hostAfterSame = store.host(uuid)!!
        assertEquals(host.sync, hostAfterSame.sync)
        assertEquals(host.sync.updatedAt, hostAfterSame.sync.updatedAt)
        assertStateSame(stateAfterCreate, state())

        // osc52Effective is local-only: toggling it keeps the version and counters.
        val localOnly = store.saveHost(
            baseRequest().copy(uuid = uuid, osc52Intent = false, osc52Effective = true),
        )
        assertFalse(localOnly.versioned)
        assertEquals(1, store.host(uuid)!!.osc52Effective)
        assertEquals(host.sync, store.host(uuid)!!.sync)
        assertStateSame(stateAfterCreate, state())

        // touchLastConnected writes only the local column.
        store.touchLastConnected(uuid, 77_777L)
        val touched = store.host(uuid)!!
        assertEquals(77_777L, touched.lastConnectedAt)
        assertEquals(host.sync, touched.sync)
        assertStateSame(stateAfterCreate, state())
    }

    @Test
    fun `password switches linkage and secret rev lifecycle`() = runBlocking {
        // Save on with no stored password and none typed → required.
        expect<SshValidationException>("password", "required") {
            store.saveHost(baseRequest().copy(passwordSaveIntent = true))
        }
        // Sync on implies save on.
        val uuid = store.saveHost(
            baseRequest().copy(
                passwordSaveIntent = false,
                passwordSyncIntent = true,
                passwordSyncEffective = true,
                newPassword = "s3cret",
            ),
        ).uuid
        val created = store.host(uuid)!!
        assertEquals(1, created.passwordSaveIntent)
        assertEquals(1, created.passwordSync)
        assertEquals(1, created.passwordSyncEffective)
        assertNotNull(created.passwordCiphertext)
        assertEquals(created.secretRev, created.secretRevLocal)
        assertEquals("s3cret", store.decryptPassword(created))
        val firstRev = created.secretRev
        val firstVersion = created.sync

        // Re-entering the same password is not a change: no version, no new secret rev.
        val samePassword = store.saveHost(
            baseRequest().copy(
                uuid = uuid,
                passwordSaveIntent = true,
                passwordSyncIntent = true,
                passwordSyncEffective = true,
                newPassword = "s3cret",
            ),
        )
        assertFalse(samePassword.versioned)
        assertFalse(samePassword.secretChanged)
        assertEquals(firstVersion, store.host(uuid)!!.sync)
        assertEquals(firstRev, store.host(uuid)!!.secretRev)

        // Saving without typing a password keeps the old one and rev.
        val keep = store.saveHost(
            baseRequest().copy(
                uuid = uuid,
                passwordSaveIntent = true,
                passwordSyncIntent = true,
                passwordSyncEffective = true,
                newPassword = "",
            ),
        )
        assertFalse(keep.versioned)
        assertEquals(firstRev, store.host(uuid)!!.secretRev)
        assertEquals("s3cret", store.decryptPassword(store.host(uuid)!!))

        // A new password gets a new secret_rev and a new version.
        val changed = store.saveHost(
            baseRequest().copy(
                uuid = uuid,
                passwordSaveIntent = true,
                passwordSyncIntent = true,
                passwordSyncEffective = true,
                newPassword = "n3w",
            ),
        )
        assertTrue(changed.versioned)
        assertTrue(changed.secretChanged)
        val updated = store.host(uuid)!!
        assertNotEquals(firstRev, updated.secretRev)
        assertEquals(updated.secretRev, updated.secretRevLocal)
        assertEquals("n3w", store.decryptPassword(updated))

        // Turning save off clears sync intent and effective.
        val saveOff = store.saveHost(
            baseRequest().copy(uuid = uuid, passwordSaveIntent = false, passwordSyncIntent = false),
        )
        assertTrue(saveOff.versioned)
        val offHost = store.host(uuid)!!
        assertEquals(0, offHost.passwordSaveIntent)
        assertEquals(0, offHost.passwordSync)
        assertEquals(0, offHost.passwordSyncEffective)
        // Ciphertext survives when save is merely turned off (no clear action).
        assertNotNull(offHost.passwordCiphertext)

        // Explicit clear removes ciphertext and secret revs and bumps version.
        val cleared = store.saveHost(
            baseRequest().copy(uuid = uuid, clearStoredPassword = true),
        )
        assertTrue(cleared.versioned)
        assertTrue(cleared.secretChanged)
        val clearHost = store.host(uuid)!!
        assertNull(clearHost.passwordCiphertext)
        assertNull(clearHost.secretRev)
        assertNull(clearHost.secretRevLocal)
        assertEquals(0, clearHost.passwordSaveIntent)
        assertEquals(0, clearHost.passwordSync)
        assertEquals(0, clearHost.passwordSyncEffective)
    }

    @Test
    fun `mismatch states keep local ciphertext and require a new password`() = runBlocking {
        val uuid = store.saveHost(baseRequest().copy(passwordSaveIntent = true, newPassword = "old")).uuid
        val created = store.host(uuid)!!
        val rev = created.secretRev
        val cipher = created.passwordCiphertext!!

        // Simulate sync-imported intent-on-without-ciphertext row.
        db.hostDao().upsert(
            created.copy(
                passwordCiphertext = null,
                secretRev = null,
                secretRevLocal = null,
                passwordSync = 0,
                passwordSyncEffective = 0,
                passwordSaveIntent = 1,
            ),
        )
        expect<SshValidationException>("password", "required") {
            store.saveHost(
                baseRequest().copy(
                    uuid = uuid,
                    passwordSaveIntent = true,
                    passwordSyncIntent = true,
                    passwordSyncEffective = true,
                ),
            )
        }

        // Simulate intent-off-with-ciphertext row (other device turned intent off).
        val intentOff = created.copy(
            passwordSaveIntent = 0,
            passwordSync = 0,
            passwordSyncEffective = 0,
        )
        db.hostDao().upsert(
            intentOff.copy(
                sync = intentOff.sync.copy(contentHash = SshContentHash.host(intentOff)),
            ),
        )
        val noChange = store.saveHost(baseRequest().copy(uuid = uuid))
        assertFalse(noChange.versioned)
        val kept = store.host(uuid)!!
        assertEquals(0, kept.passwordSaveIntent)
        assertTrue(kept.passwordCiphertext!!.contentEquals(cipher))
        assertEquals(rev, kept.secretRev)

        // Turning save on locally re-enables the retained ciphertext without a new rev.
        val enable = store.saveHost(baseRequest().copy(uuid = uuid, passwordSaveIntent = true))
        assertTrue(enable.versioned)
        assertFalse(enable.secretChanged)
        val enabled = store.host(uuid)!!
        assertEquals(1, enabled.passwordSaveIntent)
        assertEquals(rev, enabled.secretRev)
        assertTrue(enabled.passwordCiphertext!!.contentEquals(cipher))
        assertEquals("old", store.decryptPassword(enabled))
    }

    @Test
    fun `deleteGroup versions every host in uuid order and writes tombstone`() = runBlocking {
        val gid = store.createGroup("Work")
        val ids = (1..3).map { i ->
            store.saveHost(
                baseRequest(name = "H$i", address = "10.0.0.$i").copy(
                    groupUuid = gid,
                    passwordSaveIntent = true,
                    newPassword = "pw$i",
                ),
            ).uuid
        }
        val before = ids.associateWith { store.host(it)!! }
        val stateBefore = state()
        val groupBefore = store.groups().single()

        val outcome = store.deleteGroup(gid)
        assertEquals(3, outcome.affectedHosts)
        assertTrue(store.groups().isEmpty())

        val sortedIds = ids.sorted()
        val after = sortedIds.map { store.host(it)!! }
        var prevLamport = 0L
        for (host in after) {
            val old = before[host.uuid]!!
            assertNull(host.groupUuid)
            assertEquals(old.name, host.name)
            assertEquals(old.secretRev, host.secretRev)
            assertEquals(old.passwordSaveIntent, host.passwordSaveIntent)
            assertEquals(old.passwordCiphertext!!.toList(), host.passwordCiphertext!!.toList())
            assertEquals(old.sync.contentHash, host.sync.parentHash)
            assertEquals(
                old.sync.contentHash,
                AncestorChain.decode(host.sync.ancestorHashes).first(),
            )
            assertEquals(SshContentHash.host(host), host.sync.contentHash)
            assertEquals(store.selfDevice().deviceId, host.sync.deviceId)
            assertTrue(host.sync.lamport > prevLamport)
            prevLamport = host.sync.lamport
        }

        val tomb = store.tombstones().single()
        assertEquals(SshEntityTypes.GROUP, tomb.entityType)
        assertEquals(gid, tomb.uuid)
        assertEquals(groupBefore.sync.contentHash, tomb.parentHash)
        assertEquals(groupBefore.sync.contentHash, AncestorChain.decode(tomb.ancestorHashes).first())
        assertTrue(tomb.lamport > prevLamport)
        assertEquals(1, tomb.lamport - after.last().sync.lamport)

        val stateAfter = state()
        assertEquals(stateBefore.lamportCounter + 4, stateAfter.lamportCounter)
        assertEquals(stateBefore.localChangeCounter + 4, stateAfter.localChangeCounter)
        assertEquals(1, stateAfter.pendingUpload)
    }

    @Test
    fun `deleteGroup with zero hosts still persists tombstone and counters`() = runBlocking {
        val gid = store.createGroup("Empty")
        val before = state()
        val outcome = store.deleteGroup(gid)
        assertEquals(0, outcome.affectedHosts)
        assertEquals(1, store.tombstones().size)
        val after = state()
        assertEquals(before.lamportCounter + 1, after.lamportCounter)
        assertEquals(before.localChangeCounter + 1, after.localChangeCounter)
        assertEquals(1, after.pendingUpload)
    }

    @Test
    fun `deleteGroup failure rolls back hosts group tombstone and state`() = runBlocking {
        val gid = store.createGroup("Work")
        val uuid = store.saveHost(baseRequest().copy(groupUuid = gid)).uuid
        val stateBefore = state()
        val hostBefore = store.host(uuid)!!
        val failing = SshStore(db, FakeCipher(), clock = { now }, fault = { throw IllegalStateException("boom") })
        expectFailure { failing.deleteGroup(gid) }
        assertEquals(gid, store.host(uuid)!!.groupUuid)
        assertEquals(hostBefore.sync, store.host(uuid)!!.sync)
        assertNotNull(store.groups().firstOrNull { it.uuid == gid })
        assertTrue(store.tombstones().isEmpty())
        assertStateSame(stateBefore, state())
    }

    @Test
    fun `deleteKey versions referencing hosts keeps auth_method and blocks saving`() = runBlocking {
        val keyId = saveKey("laptop")
        val hosts = listOf("10.0.1.1", "10.0.1.2").map { addr ->
            store.saveHost(baseRequest(address = addr, authMethod = "key").copy(keyUuid = keyId)).uuid
        }
        val before = hosts.associateWith { store.host(it)!! }
        val stateBefore = state()
        val keyBefore = store.key(keyId)!!

        val outcome = store.deleteKey(keyId)
        assertEquals(2, outcome.affectedHosts)
        assertNull(store.key(keyId))
        for (id in hosts) {
            val old = before[id]!!
            val nowHost = store.host(id)!!
            assertNull(nowHost.keyUuid)
            assertEquals("key", nowHost.authMethod)
            assertEquals(old.sync.contentHash, nowHost.sync.parentHash)
            assertEquals(SshContentHash.host(nowHost), nowHost.sync.contentHash)
        }
        val tomb = store.tombstones().single()
        assertEquals(SshEntityTypes.KEY, tomb.entityType)
        assertEquals(keyBefore.sync.contentHash, tomb.parentHash)
        val stateAfter = state()
        assertEquals(stateBefore.lamportCounter + 3, stateAfter.lamportCounter)
        assertEquals(stateBefore.localChangeCounter + 3, stateAfter.localChangeCounter)

        // Saving the host with key auth but no key is blocked.
        val target = store.host(hosts.first())!!
        expect<SshValidationException>("key", "key_missing") {
            store.saveHost(
                baseRequest(address = target.address, authMethod = "key").copy(uuid = target.uuid),
            )
        }
    }

    @Test
    fun `deleteKey with zero hosts still bumps state and deleteKey failure rolls back`() = runBlocking {
        val keyId = saveKey()
        val stateBefore = state()
        val failing = SshStore(db, FakeCipher(), clock = { now }, fault = { throw IllegalStateException("boom") })
        expectFailure { failing.deleteKey(keyId) }
        assertNotNull(store.key(keyId))
        assertTrue(store.tombstones().isEmpty())
        assertStateSame(stateBefore, state())

        val outcome = store.deleteKey(keyId)
        assertEquals(0, outcome.affectedHosts)
        assertEquals(1, store.tombstones().size)
        val after = state()
        assertEquals(stateBefore.lamportCounter + 1, after.lamportCounter)
        assertEquals(stateBefore.localChangeCounter + 1, after.localChangeCounter)
    }

    @Test
    fun `deleteHost tombstones host snippets deletes sessions keeps fingerprints`() = runBlocking {
        val uuid = store.saveHost(baseRequest(address = "host.example")).uuid
        insertHostScopedSnippet(uuid, "s1")
        insertHostScopedSnippet(uuid, "s2")
        db.snippetDao().upsert(
            SshSnippetEntity(
                uuid = "global1",
                name = "uptime",
                command = "uptime",
                scope = "global",
                sync = SyncColumns(contentHash = "global"),
            ),
        )
        db.sessionDao().upsert(
            SshSessionEntity(
                uuid = "sess1",
                hostUuid = uuid,
                tmuxName = "starveil",
                ordinal = 0,
                state = "connected",
                hostNameSnapshot = "Box",
                hostAddressSnapshot = "host.example",
                routeSnapshot = "direct",
                createdAt = 1,
                lastActiveAt = 1,
            ),
        )
        db.knownHostDao().upsert(
            SshKnownHostEntity(
                uuid = "kh1",
                address = "host.example",
                port = 22,
                algorithm = "ssh-ed25519",
                fingerprint = "SHA256:fp",
                trustSource = "local",
                trustedAt = 5,
                sync = SyncColumns(contentHash = "kh"),
            ),
        )
        val stateBefore = state()
        val hostBefore = store.host(uuid)!!

        val outcome = store.deleteHost(uuid)
        assertEquals(2, outcome.tombstonedSnippets)
        assertEquals(1, outcome.deletedSessions)
        assertNull(store.host(uuid))
        assertNull(db.snippetDao().getByUuid("s1"))
        assertNull(db.snippetDao().getByUuid("s2"))
        assertNotNull(db.snippetDao().getByUuid("global1"))
        assertTrue(db.sessionDao().getByHost(uuid).isEmpty())
        assertEquals(1, store.knownHosts("host.example").size)
        val tomb = store.tombstones()
        assertEquals(3, tomb.size)
        assertEquals(setOf(SshEntityTypes.HOST, SshEntityTypes.SNIPPET), tomb.map { it.entityType }.toSet())
        assertTrue(tomb.first { it.entityType == SshEntityTypes.HOST }.parentHash == hostBefore.sync.contentHash)
        val stateAfter = state()
        assertEquals(stateBefore.lamportCounter + 3, stateAfter.lamportCounter)
        assertEquals(stateBefore.localChangeCounter + 3, stateAfter.localChangeCounter)
    }

    @Test
    fun `deleteHost failure rolls back the whole transaction`() = runBlocking {
        val uuid = store.saveHost(baseRequest()).uuid
        insertHostScopedSnippet(uuid, "s1")
        val stateBefore = state()
        val hostBefore = store.host(uuid)!!
        val failing = SshStore(db, FakeCipher(), clock = { now }, fault = { throw IllegalStateException("boom") })
        expectFailure { failing.deleteHost(uuid) }
        assertNotNull(store.host(uuid))
        assertEquals(hostBefore.sync, store.host(uuid)!!.sync)
        assertNotNull(db.snippetDao().getByUuid("s1"))
        assertTrue(store.tombstones().isEmpty())
        assertStateSame(stateBefore, state())
    }

    @Test
    fun `clearKnownHosts tombstones rows but keeps history`() = runBlocking {
        db.knownHostDao().upsert(
            SshKnownHostEntity(
                uuid = "kh1",
                address = "a.example",
                port = 22,
                algorithm = "ssh-ed25519",
                fingerprint = "SHA256:1",
                trustSource = "local",
                trustedAt = 1,
                sync = SyncColumns(contentHash = "c1"),
            ),
        )
        db.knownHostDao().upsert(
            SshKnownHostEntity(
                uuid = "kh2",
                address = "a.example",
                port = 2222,
                algorithm = "ssh-ed25519",
                fingerprint = "SHA256:2",
                trustSource = "local",
                trustedAt = 2,
                sync = SyncColumns(contentHash = "c2"),
            ),
        )
        db.knownHostDao().insertHistory(
            SshKnownHostHistoryEntity(
                knownHostUuid = "kh1",
                oldFingerprint = "SHA256:old",
                replacedAt = 1,
                reason = "user_update",
            ),
        )
        val stateBefore = state()
        val cleared = store.clearKnownHosts("a.example")
        assertEquals(2, cleared)
        assertTrue(store.knownHosts("a.example").isEmpty())
        assertEquals(1, store.knownHostHistory("kh1").size)
        assertEquals(2, store.tombstones().size)
        assertEquals(0, store.clearKnownHosts("a.example"))
        val stateAfter = state()
        assertEquals(stateBefore.lamportCounter + 2, stateAfter.lamportCounter)
        assertEquals(stateBefore.localChangeCounter + 2, stateAfter.localChangeCounter)
    }

    @Test
    fun `createEd25519Key stores wrapped private key and deleteKey removes it`() = runBlocking {
        expect<SshValidationException>("key_name", "required") { store.createEd25519Key("  ") }
        val uuid = store.createEd25519Key(" laptop ")
        val key = store.key(uuid)!!
        assertEquals("laptop", key.name)
        assertEquals("ed25519", key.algorithm)
        assertEquals("generated", key.source)
        assertEquals(0, key.syncOptIn)
        assertTrue(key.publicKey.startsWith("ssh-ed25519 "))
        assertTrue(key.fingerprint.startsWith("SHA256:"))
        assertNotNull(key.privateCiphertext)
        assertNotNull(key.secretRev)
        assertEquals(key.secretRev, key.secretRevLocal)
        assertTrue(store.decryptPrivateKeyPem(key)!!.contains("BEGIN PRIVATE KEY"))

        val raw = db.query(
            "SELECT private_ciphertext FROM ssh_key WHERE uuid = ?",
            arrayOf<Any?>(uuid),
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            cursor.getBlob(0)
        }
        assertTrue(raw.contentEquals(key.privateCiphertext))
        assertFalse(raw.toString(Charsets.UTF_8).contains("BEGIN PRIVATE KEY"))
        val plain = FakeCipher().unwrap(raw)
        assertTrue(plain.isNotEmpty())
        assertFalse(plain.contentEquals(raw))

        val stateBefore = state()
        store.deleteKey(uuid)
        assertNull(store.key(uuid))
        val tomb = store.tombstones().single()
        assertEquals(SshEntityTypes.KEY, tomb.entityType)
        assertEquals(stateBefore.lamportCounter + 1, state().lamportCounter)
    }

    private fun assertStateSame(expected: SshSyncStateEntity, actual: SshSyncStateEntity) {
        assertEquals(expected.toString(), actual.toString())
    }

    private suspend inline fun <reified T : Throwable> expect(
        field: String,
        code: String,
        block: suspend () -> Unit,
    ) {
        try {
            block()
            throw AssertionError("expected ${T::class.simpleName}($field:$code)")
        } catch (e: Throwable) {
            if (e is SshValidationException) {
                assertEquals(field, e.field)
                assertEquals(code, e.code)
                assertTrue(e is T)
            } else {
                throw e
            }
        }
    }

    private suspend fun expectFailure(block: suspend () -> Unit) {
        try {
            block()
            throw AssertionError("expected failure")
        } catch (_: IllegalStateException) {
        }
    }
}
