package com.justnpcx.starveil.feature.ssh.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.feature.ssh.connect.KnownHostId
import com.justnpcx.starveil.feature.ssh.connect.RouteSnapshot
import com.justnpcx.starveil.feature.ssh.connect.SshRoute
import com.justnpcx.starveil.feature.ssh.crypto.SecretCipher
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

private class FakeCipherB : SecretCipher {
    override fun wrap(plain: ByteArray): ByteArray = plain
    override fun unwrap(blob: ByteArray): ByteArray = blob
}

/** [B-4][B-7][B-8] local known-host pins/history and ssh_session row storage rules. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = android.app.Application::class)
class SshStoreBTest {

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
        store = SshStore(db, FakeCipherB(), clock = { now })
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun saveHost(name: String = "Box", address: String = "10.0.0.1", username: String = "root"): String =
        store.saveHost(
            HostSaveRequest(
                name = name,
                address = address,
                port = 22,
                username = username,
                authMethod = "password",
            ),
        ).uuid

    @Test
    fun `known host pin uses deterministic uuid and trust source only changes are local`() = runBlocking {
        val pin = store.upsertKnownHostPin(
            address = "example.com",
            port = 22,
            algorithm = "ssh-ed25519",
            fingerprint = "SHA256:one",
            trustSource = "local",
            trustedAt = 100L,
        )
        assertEquals(KnownHostId.uuidFor("example.com", 22, "ssh-ed25519"), pin.uuid)
        assertEquals("local", pin.trustSource)
        val stateBefore = db.syncStateDao().get()!!
        val hashBefore = pin.sync.contentHash

        val synced = store.upsertKnownHostPin(
            address = "example.com",
            port = 22,
            algorithm = "ssh-ed25519",
            fingerprint = "SHA256:one",
            trustSource = "sync",
            trustedAt = 200L,
            sourceDevice = "Tablet",
        )
        assertEquals("sync", synced.trustSource)
        assertEquals("Tablet", synced.sourceDevice)
        assertEquals(hashBefore, synced.sync.contentHash)
        assertEquals(stateBefore.localChangeCounter, db.syncStateDao().get()!!.localChangeCounter)

        val confirmed = store.confirmKnownHostSync(pin.uuid, 300L)!!
        assertEquals("sync_confirmed", confirmed.trustSource)
        assertEquals(300L, confirmed.trustedAt)
        assertNull(store.knownHost("example.com", 22, "rsa-sha2-512"))
    }

    @Test
    fun `fingerprint change writes history row and bumps version`() = runBlocking {
        val first = store.upsertKnownHostPin(
            address = "example.com", port = 22, algorithm = "ssh-ed25519",
            fingerprint = "SHA256:old", trustSource = "local", trustedAt = 100L,
        )
        now = 20_000L
        val second = store.upsertKnownHostPin(
            address = "example.com", port = 22, algorithm = "ssh-ed25519",
            fingerprint = "SHA256:new", trustSource = "local", trustedAt = 200L,
            historyReason = "rollback",
        )
        assertEquals("SHA256:new", second.fingerprint)
        assertEquals(first.uuid, second.uuid)
        assertEquals(first.sync.contentHash, second.sync.parentHash)
        val history = store.knownHostHistory(first.uuid)
        assertEquals(1, history.size)
        assertEquals("SHA256:old", history.single().oldFingerprint)
        assertEquals("rollback", history.single().reason)
    }

    @Test
    fun `multiple algorithms for one host each keep their own pin`() = runBlocking {
        val ed = store.upsertKnownHostPin("example.com", 22, "ssh-ed25519", "SHA256:ed", "local", 100L)
        val rsa = store.upsertKnownHostPin("example.com", 22, "rsa-sha2-512", "SHA256:rsa", "local", 100L)
        val rsa256 = store.upsertKnownHostPin("example.com", 22, "rsa-sha2-256", "SHA256:rsa256", "local", 100L)
        assertFalse(ed.uuid == rsa.uuid)
        assertFalse(rsa.uuid == rsa256.uuid)
        assertEquals(3, store.knownHosts("example.com").size)
    }

    @Test
    fun `session row is created before dial with snapshots state and single current`() = runBlocking {
        val hostUuid = saveHost()
        val host = store.host(hostUuid)!!
        val s1 = store.createSession(host, at = 100L)
        assertEquals("reconnecting", s1.state)
        assertEquals(1, s1.isCurrent)
        assertEquals("starveil", s1.tmuxName)
        assertEquals(0, s1.ordinal)
        assertEquals("Box", s1.hostNameSnapshot)
        assertEquals("10.0.0.1", s1.hostAddressSnapshot)
        assertEquals(RouteSnapshot.of(host).canonicalJson(), s1.routeSnapshot)
        assertEquals(100L, s1.createdAt)

        val s2 = store.createSession(host, at = 200L)
        assertEquals(1, s2.ordinal)
        assertEquals("starveil-2", s2.tmuxName)
        val rows = store.sessions()
        assertEquals(2, rows.size)
        assertEquals(1, rows.count { it.isCurrent == 1 })
        assertEquals(s2.uuid, rows.first { it.isCurrent == 1 }.uuid)

        store.setCurrentSession(s1.uuid)
        val afterSwitch = store.sessions()
        assertEquals(1, afterSwitch.count { it.isCurrent == 1 })
        assertEquals(s1.uuid, afterSwitch.first { it.isCurrent == 1 }.uuid)
    }

    @Test
    fun `session limits enforce four per host and eight total`() = runBlocking {
        val hostA = store.host(saveHost(name = "A", username = "a"))!!
        val hostB = store.host(saveHost(name = "B", username = "b"))!!
        repeat(4) { store.createSession(hostA) }
        try {
            store.createSession(hostA)
            throw AssertionError("expected limit_host")
        } catch (e: SshValidationException) {
            assertEquals("limit_host", e.code)
        }
        repeat(4) { store.createSession(hostB) }
        val hostC = store.host(saveHost(name = "C", username = "c"))!!
        try {
            store.createSession(hostC)
            throw AssertionError("expected limit_total")
        } catch (e: SshValidationException) {
            assertEquals("limit_total", e.code)
        }
        assertEquals(8, store.sessions().size)
    }

    @Test
    fun `session state transitions clear fields that do not apply`() = runBlocking {
        val host = store.host(saveHost())!!
        val s = store.createSession(host, at = 100L)
        val suspended = store.updateSessionState(s.uuid, "suspended", suspendReason = "auth", reconnectAttempt = 2, nextRetryAt = 999L, lastActiveAt = 500L)!!
        assertEquals("suspended", suspended.state)
        assertEquals("auth", suspended.suspendReason)
        assertNull("suspended has no next retry", suspended.nextRetryAt)
        assertEquals(500L, suspended.lastActiveAt)

        val reconnecting = store.updateSessionState(s.uuid, "reconnecting", reconnectAttempt = 3, nextRetryAt = 700L)!!
        assertEquals("reconnecting", reconnecting.state)
        assertNull(reconnecting.suspendReason)
        assertEquals(700L, reconnecting.nextRetryAt)
        assertEquals(3, reconnecting.reconnectAttempt)

        val connected = store.updateSessionState(s.uuid, "connected")!!
        assertNull(connected.suspendReason)
        assertNull(connected.nextRetryAt)

        val snap = RouteSnapshot(SshRoute.SPLIT, null, null, null)
        store.updateSessionRouteSnapshot(s.uuid, snap)
        assertEquals(snap.canonicalJson(), store.session(s.uuid)!!.routeSnapshot)

        store.touchSessionLastActive(s.uuid, 9_000L)
        assertEquals(9_000L, store.session(s.uuid)!!.lastActiveAt)

        store.deleteSession(s.uuid)
        assertNull(store.session(s.uuid))
    }

    @Test
    fun `suspended state requires a known suspend reason`() = runBlocking {
        val host = store.host(saveHost())!!
        val s = store.createSession(host)
        try {
            store.updateSessionState(s.uuid, "suspended", suspendReason = null)
            throw AssertionError("expected failure")
        } catch (e: IllegalArgumentException) {
            // expected
        }
        try {
            store.updateSessionState(s.uuid, "suspended", suspendReason = "bogus")
            throw AssertionError("expected failure")
        } catch (e: IllegalArgumentException) {
            // expected
        }
        assertNotNull(store.session(s.uuid))
    }
}
