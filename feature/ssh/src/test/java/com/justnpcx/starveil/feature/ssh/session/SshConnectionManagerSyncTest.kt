package com.justnpcx.starveil.feature.ssh.session

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.model.NodeRef
import com.justnpcx.starveil.core.model.SshDialContract
import com.justnpcx.starveil.core.model.SshInEndpoint
import com.justnpcx.starveil.core.model.SshKsMode
import com.justnpcx.starveil.core.model.SshProxyContract
import com.justnpcx.starveil.core.model.SshProxyState
import com.justnpcx.starveil.feature.ssh.connect.MultiplexerPolicy
import com.justnpcx.starveil.feature.ssh.connect.PassphraseCacheTier
import com.justnpcx.starveil.feature.ssh.crypto.SecretCipher
import com.justnpcx.starveil.feature.ssh.data.HostSaveRequest
import com.justnpcx.starveil.feature.ssh.data.SshDatabase
import com.justnpcx.starveil.feature.ssh.data.SshStore
import java.net.Socket
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private class SyncSessionCipher : SecretCipher {
    override fun wrap(plain: ByteArray): ByteArray = plain
    override fun unwrap(blob: ByteArray): ByteArray = blob
}

private class SyncSessionProxy : SshProxyContract {
    override val proxyState = MutableStateFlow(SshProxyState.Stopped)
    override val ksMode = MutableStateFlow(SshKsMode.Off)
    override fun nodes(): List<NodeRef> = emptyList()
    override suspend fun requestStartProxy(): Boolean = false
    override fun protectSocket(socket: Socket): Boolean = true
}

private class SyncSessionDial : SshDialContract {
    override fun sshInEndpoint(): SshInEndpoint? = null
}

private class SyncSessionPlatform : SshSessionPlatform {
    override fun startForegroundService() = Unit
    override suspend fun awaitNetworkAvailable() = Unit
}

/** Merge/notifier interaction with sessions restored from the local session table. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = android.app.Application::class)
class SshConnectionManagerSyncTest {

    private lateinit var db: SshDatabase
    private lateinit var store: SshStore
    private var now = 10_000L
    private val managers = mutableListOf<SshConnectionManager>()

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, SshDatabase::class.java)
            .addCallback(SshDatabase.seedCallback("TestPhone", { 1_000L }))
            .allowMainThreadQueries()
            .build()
        store = SshStore(db, SyncSessionCipher(), clock = { now })
    }

    @After
    fun tearDown() {
        managers.forEach { runCatching { it.shutdownForTest() } }
        managers.clear()
        if (::db.isInitialized) db.close()
    }

    private fun manager(): SshConnectionManager {
        val m = SshConnectionManager(store, SyncSessionProxy(), SyncSessionDial(), SyncSessionPlatform())
        managers += m
        m.clock = { now }
        return m
    }

    private fun hostReq(name: String = "box", tmuxSession: String = "starveil") = HostSaveRequest(
        name = name,
        address = "10.0.0.1",
        port = 22,
        username = "root",
        authMethod = "password",
        passwordSaveIntent = true,
        newPassword = "pw",
        tmuxEnabled = true,
        tmuxSession = tmuxSession,
    )

    private suspend fun awaitSession(m: SshConnectionManager, uuid: String): SessionUi =
        withTimeout(5_000) {
            m.sessions.first { list -> list.any { it.uuid == uuid } }
                .first { it.uuid == uuid }
        }

    @Test
    fun `merge host delete retains restored session row and resurrection clears banner`() = runBlocking {
        val hostId = store.saveHost(hostReq()).uuid
        val host = store.host(hostId)!!
        val row = store.createSession(host, now)
        store.updateSessionState(row.uuid, "connected", lastActiveAt = now)
        val m = manager()
        awaitSession(m, row.uuid)

        m.onHostsDeleted(setOf(hostId))
        val retained = awaitSession(m, row.uuid)
        assertEquals(SessionPhase.RETAINED, retained.phase)
        assertEquals(SessionBanner.Retained(RetainReason.HOST_DELETED_BY_SYNC), retained.banner)
        val persisted = store.session(row.uuid)
        assertNotNull("session row is preserved by merge delete", persisted)
        assertEquals("retained_disconnected", persisted!!.state)
        assertEquals("box", persisted.hostNameSnapshot)

        // Host resurrected on the same uuid clears the deletion marker/banner.
        m.onHostsChanged(setOf(hostId), emptySet())
        val rebound = awaitSession(m, row.uuid)
        assertNull(rebound.banner)
        assertEquals(SessionPhase.RETAINED, rebound.phase)
        assertNotNull(store.session(row.uuid))
    }

    @Test
    fun `tmux change updates session row and shows banner without deleting session`() = runBlocking {
        val hostId = store.saveHost(hostReq(tmuxSession = "starveil")).uuid
        val host = store.host(hostId)!!
        val row = store.createSession(host, now)
        store.updateSessionState(row.uuid, "connected", lastActiveAt = now)
        val m = manager()
        awaitSession(m, row.uuid)

        store.saveHost(hostReq(tmuxSession = "newtmux").copy(uuid = hostId))
        m.onHostsChanged(setOf(hostId), setOf(hostId))
        val newName = MultiplexerPolicy.sessionNameFor("newtmux", row.ordinal)
        val ui = awaitSession(m, row.uuid)
        assertEquals(SessionBanner.TmuxNameChanged(newName), ui.banner)
        assertEquals(newName, store.session(row.uuid)!!.tmuxName)
    }

    @Test
    fun `keys deleted clears passphrase cache and secret changes keep session row`() = runBlocking {
        val hostId = store.saveHost(hostReq()).uuid
        val host = store.host(hostId)!!
        val row = store.createSession(host, now)
        store.updateSessionState(row.uuid, "connected", lastActiveAt = now)
        val m = manager()
        awaitSession(m, row.uuid)

        m.passphraseCache.put("key-1", "secret-pass", PassphraseCacheTier.UNTIL_APP_CLOSE)
        assertEquals("secret-pass", m.passphraseCache.get("key-1"))
        m.onKeysDeleted(setOf("key-1"))
        assertNull(m.passphraseCache.get("key-1"))
        m.onSecretsCleared(setOf(hostId))
        m.onKnownHostsChanged(setOf("kh-1"))
        assertEquals(1, m.sessions.value.size)
        assertNotNull(store.session(row.uuid))
    }
}
