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
import com.justnpcx.starveil.feature.ssh.connect.BlockAction
import com.justnpcx.starveil.feature.ssh.connect.BlockReason
import com.justnpcx.starveil.feature.ssh.connect.DirectDialer
import com.justnpcx.starveil.feature.ssh.connect.Multiplexer
import com.justnpcx.starveil.feature.ssh.connect.PassphraseCacheTier
import com.justnpcx.starveil.feature.ssh.connect.ProbeResult
import com.justnpcx.starveil.feature.ssh.connect.Socks5hDialer
import com.justnpcx.starveil.feature.ssh.connect.SshEd25519
import com.justnpcx.starveil.feature.ssh.connect.SshSocketDialer
import com.justnpcx.starveil.feature.ssh.crypto.SecretCipher
import com.justnpcx.starveil.feature.ssh.data.HostSaveRequest
import com.justnpcx.starveil.feature.ssh.data.SshDatabase
import com.justnpcx.starveil.feature.ssh.data.SshStore
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketAddress
import java.net.UnknownHostException
import java.security.KeyPairGenerator
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.connectbot.sshlib.SshKeys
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

private class FollowCipher : SecretCipher {
    override fun wrap(plain: ByteArray): ByteArray = plain
    override fun unwrap(blob: ByteArray): ByteArray = blob
}

private class FollowProxy : SshProxyContract {
    override val proxyState = MutableStateFlow(SshProxyState.Stopped)
    override val ksMode = MutableStateFlow(SshKsMode.Off)
    var protectResult = true
    var protectCalls = 0
    override fun nodes(): List<NodeRef> = emptyList()
    override suspend fun requestStartProxy(): Boolean = false
    override fun protectSocket(socket: Socket): Boolean {
        protectCalls++
        return protectResult
    }
}

private class FollowDial(private val endpoint: SshInEndpoint? = null) : SshDialContract {
    override fun sshInEndpoint(): SshInEndpoint? = endpoint
}

private class FollowPlatform : SshSessionPlatform {
    var starts = 0
    override fun startForegroundService() {
        starts++
    }
    override suspend fun awaitNetworkAvailable() = Unit
}

private class FollowRefusingSocket : Socket() {
    override fun setTcpNoDelay(on: Boolean) = Unit
    override fun connect(endpoint: SocketAddress?, timeout: Int) {
        throw IOException("refused")
    }
    override fun close() = Unit
}

/**
 * Follow-up coverage for connection-manager state-machine and failure paths
 * that do not need a live SSH server. Fixture-backed auth / reconnect / host
 * key flows live in [SshConnectionManagerE2ETest].
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = android.app.Application::class)
class SshConnectionManagerFollowupTest {

    private lateinit var db: SshDatabase
    private lateinit var store: SshStore
    private lateinit var proxy: FollowProxy
    private lateinit var platform: FollowPlatform
    private val dialAttempts = AtomicInteger(0)
    private var now = 100_000L

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, SshDatabase::class.java)
            .addCallback(SshDatabase.seedCallback("TestPhone", { 1_000L }))
            .allowMainThreadQueries()
            .build()
        store = SshStore(db, FollowCipher(), clock = { now })
        proxy = FollowProxy()
        platform = FollowPlatform()
        dialAttempts.set(0)
    }

    private val managers = mutableListOf<SshConnectionManager>()

    @After
    fun tearDown() {
        managers.forEach { runCatching { it.shutdownForTest() } }
        managers.clear()
        db.close()
    }

    private fun manager(): SshConnectionManager {
        val m = SshConnectionManager(store, proxy, FollowDial(), platform)
        managers += m
        m.clock = { now }
        m.jitter = { 0.5 }
        m.delayFn = { delay(it) }
        val direct = DirectDialer(
            resolver = { listOf(InetAddress.getByName("192.0.2.5")) },
            socketFactory = {
                dialAttempts.incrementAndGet()
                FollowRefusingSocket()
            },
        )
        m.dialer = SshSocketDialer(Socks5hDialer(), direct)
        return m
    }

    private suspend fun saveHost(
        route: String = "direct",
        authMethod: String = "password",
        intent: Boolean = false,
        newPassword: String = "",
        address: String = "example.com",
        port: Int = 22,
        keyUuid: String? = null,
    ): String = store.saveHost(
        HostSaveRequest(
            name = "Box",
            address = address,
            port = port,
            username = "u",
            route = route,
            authMethod = authMethod,
            keyUuid = keyUuid,
            passwordSaveIntent = intent,
            newPassword = newPassword,
        ),
    ).uuid

    private suspend fun awaitVisible(m: SshConnectionManager, uuid: String): InteractionRequest {
        withTimeout(10_000) { m.interactions.first { it[uuid]?.visible == true } }
        return m.interactions.value.getValue(uuid).request
    }

    private suspend fun awaitPhase(m: SshConnectionManager, uuid: String, phase: SessionPhase): SessionUi {
        lateinit var ui: SessionUi
        withTimeout(10_000) {
            m.sessions.first { list ->
                val found = list.firstOrNull { it.uuid == uuid }
                if (found != null && found.phase == phase) {
                    ui = found
                    true
                } else {
                    false
                }
            }
        }
        return ui
    }

    private suspend fun awaitRemoved(m: SshConnectionManager, uuid: String) {
        withTimeout(10_000) { m.sessions.first { list -> list.none { it.uuid == uuid } } }
    }

    private suspend fun awaitDialCount(expected: Int) {
        withTimeout(10_000) {
            while (dialAttempts.get() < expected) delay(10)
        }
    }

    private suspend fun seedEncryptedKey(passphrase: String): String {
        SshKeys.ensureEd25519Support()
        SshEd25519.ensureProvider()
        val keyPair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
        val pem = SshKeys.encodeOpenSshPrivateKey(keyPair, passphrase)
        val uuid = store.createEd25519Key("enc")
        val key = store.key(uuid)!!
        db.keyDao().upsert(
            key.copy(
                privateCiphertext = FollowCipher().wrap(pem.toByteArray(Charsets.UTF_8)),
                privateEncrypted = 1,
            ),
        )
        return uuid
    }

    @Test
    fun `dismissing initial interaction aborts row with zero dial`() = runBlocking {
        val host = saveHost(intent = false)
        val m = manager()
        val uuid = m.connect(host).getOrThrow()
        val req = awaitVisible(m, uuid)
        assertTrue("expected manual password, got $req", req is InteractionRequest.ManualPassword)
        m.dismissInteraction(uuid)
        awaitRemoved(m, uuid)
        assertNull(store.session(uuid))
        assertEquals(0, dialAttempts.get())
        // Unknown uuid is a harmless no-op.
        m.dismissInteraction("missing")
        Unit
    }

    @Test
    fun `cancelReconnect during initial connect aborts without dial`() = runBlocking {
        val host = saveHost(intent = false)
        val m = manager()
        val uuid = m.connect(host).getOrThrow()
        awaitVisible(m, uuid)
        m.cancelReconnect(uuid)
        awaitRemoved(m, uuid)
        assertNull(store.session(uuid))
        assertEquals(0, dialAttempts.get())
        Unit
    }

    @Test
    fun `disconnectSession while connecting aborts without dial`() = runBlocking {
        val host = saveHost(intent = false)
        val m = manager()
        val uuid = m.connect(host).getOrThrow()
        awaitVisible(m, uuid)
        m.disconnectSession(uuid)
        awaitRemoved(m, uuid)
        assertNull(store.session(uuid))
        assertEquals(0, dialAttempts.get())
        Unit
    }

    @Test
    fun `disconnectAll retains restored suspended session with user banner`() = runBlocking {
        val hostUuid = saveHost(intent = true, newPassword = "pw")
        val host = store.host(hostUuid)!!
        val row = store.createSession(host, at = 100L)
        store.updateSessionState(row.uuid, "suspended", suspendReason = "auth")
        val m = manager()
        m.awaitRestoredForTest()
        assertEquals(SessionPhase.SUSPENDED, m.sessions.value.single { it.uuid == row.uuid }.phase)
        m.disconnectAll()
        val retained = awaitPhase(m, row.uuid, SessionPhase.RETAINED)
        assertEquals(SessionBanner.Retained(RetainReason.USER_DISCONNECT), retained.banner)
        assertEquals("retained_disconnected", store.session(row.uuid)!!.state)
        assertEquals(0, dialAttempts.get())
        Unit
    }

    @Test
    fun `retrySession redials failed connect and manualRetry clears session password first`() = runBlocking {
        val host = saveHost(intent = false)
        val m = manager()
        val uuid = m.connect(host).getOrThrow()
        awaitVisible(m, uuid)
        m.resolveInteraction(uuid, InteractionResponse.Password("typed-once"))
        val first = awaitPhase(m, uuid, SessionPhase.FAILED)
        assertEquals(SessionError.TimeoutOrPort, first.error)
        assertEquals(1, dialAttempts.get())

        // The session-only password is still in memory, so retry dials directly.
        m.retrySession(uuid)
        awaitDialCount(2)
        awaitPhase(m, uuid, SessionPhase.FAILED)
        assertEquals(2, dialAttempts.get())

        // Manual retry forgets the session password and asks again before dialling.
        m.manualRetry(uuid)
        val req = awaitVisible(m, uuid)
        assertTrue("expected manual password after manualRetry, got $req", req is InteractionRequest.ManualPassword)
        assertEquals(2, dialAttempts.get())
        m.resolveInteraction(uuid, InteractionResponse.Cancelled)
        awaitRemoved(m, uuid)
        assertEquals(2, dialAttempts.get())
        Unit
    }

    @Test
    fun `connect reuses a host row while newSession opens a second row and switchSession moves current`() = runBlocking {
        val host = saveHost(intent = true, newPassword = "pw")
        val m = manager()
        val first = m.connect(host).getOrThrow()
        awaitPhase(m, first, SessionPhase.FAILED)
        assertEquals(1, dialAttempts.get())

        // Plain tap reuses the existing row (restarting its loop).
        val reused = m.connect(host).getOrThrow()
        assertEquals(first, reused)
        awaitDialCount(2)

        val second = m.newSession(host).getOrThrow()
        assertTrue(second != first)
        awaitDialCount(3)
        withTimeout(10_000) {
            m.sessions.first { list ->
                list.size == 2 && list.all { it.phase == SessionPhase.FAILED }
            }
        }
        // Creating a new session must move Current off the previous runtime.
        var rows = m.sessions.value.associateBy { it.uuid }
        assertTrue(rows.getValue(second).isCurrent)
        assertFalse(rows.getValue(first).isCurrent)
        assertEquals(0, store.session(first)!!.isCurrent)
        assertEquals(1, store.session(second)!!.isCurrent)

        m.switchSession(first)
        rows = m.sessions.value.associateBy { it.uuid }
        assertTrue(rows.getValue(first).isCurrent)
        assertFalse(rows.getValue(second).isCurrent)
        assertEquals(1, store.session(first)!!.isCurrent)
        assertEquals(0, store.session(second)!!.isCurrent)

        m.switchSession(second)
        rows = m.sessions.value.associateBy { it.uuid }
        assertTrue(rows.getValue(second).isCurrent)
        assertFalse(rows.getValue(first).isCurrent)
        // Unknown uuid is ignored.
        m.switchSession("missing")
        Unit
    }

    @Test
    fun `retry and manual retry start the foreground service again`() = runBlocking {
        val host = saveHost(intent = true, newPassword = "pw")
        val m = manager()
        val uuid = m.connect(host).getOrThrow()
        awaitPhase(m, uuid, SessionPhase.FAILED)
        assertEquals(1, platform.starts)

        m.retrySession(uuid)
        awaitDialCount(2)
        awaitPhase(m, uuid, SessionPhase.FAILED)
        assertEquals(2, platform.starts)

        m.manualRetry(uuid)
        awaitDialCount(3)
        awaitPhase(m, uuid, SessionPhase.FAILED)
        assertEquals(3, platform.starts)
        Unit
    }

    @Test
    fun `terminal input resize and probe clear handle missing channel and cache`() = runBlocking {
        val host = saveHost(intent = false)
        val m = manager()
        val uuid = m.connect(host).getOrThrow()
        awaitVisible(m, uuid)
        // No channel yet: these must be silent no-ops.
        m.sendInput(uuid, "x".toByteArray())
        m.sendLine(uuid, "echo hi")
        m.resize(uuid, 80, 24)
        m.sendInput("missing", "x".toByteArray())
        m.sendLine("missing", "echo hi")
        m.resize("missing", 80, 24)
        m.resolveInteraction(uuid, InteractionResponse.Cancelled)
        awaitRemoved(m, uuid)

        m.probeCache.put(host, ProbeResult.Detected(Multiplexer.TMUX, now))
        assertNotNull(m.probeCache.get(host))
        m.clearMultiplexerProbe(host)
        assertNull(m.probeCache.get(host))
        Unit
    }

    @Test
    fun `encrypted key passphrase rejects wrong value retries and caches the correct one`() = runBlocking {
        val keyUuid = seedEncryptedKey("secret-pass")
        val host = saveHost(authMethod = "key", keyUuid = keyUuid)
        val m = manager()
        val uuid = m.connect(host).getOrThrow()

        val first = awaitVisible(m, uuid)
        assertTrue("expected passphrase prompt, got $first", first is InteractionRequest.PassphraseUnlock)
        assertFalse((first as InteractionRequest.PassphraseUnlock).wrongPassphrase)
        assertEquals(0, dialAttempts.get())

        m.resolveInteraction(uuid, InteractionResponse.Passphrase("wrong", PassphraseCacheTier.FIFTEEN_MINUTES))
        withTimeout(10_000) {
            m.interactions.first { map ->
                val r = map[uuid]?.request
                r is InteractionRequest.PassphraseUnlock && r.wrongPassphrase
            }
        }
        assertEquals("wrong passphrase never dials", 0, dialAttempts.get())

        m.resolveInteraction(uuid, InteractionResponse.Passphrase("secret-pass", PassphraseCacheTier.FIFTEEN_MINUTES))
        val failed = awaitPhase(m, uuid, SessionPhase.FAILED)
        assertEquals(SessionError.TimeoutOrPort, failed.error)
        assertEquals(1, dialAttempts.get())
        assertEquals("secret-pass", m.passphraseCache.get(keyUuid))

        // Cached passphrase is reused without another prompt on retry.
        m.retrySession(uuid)
        awaitDialCount(2)
        assertEquals(2, dialAttempts.get())
        assertTrue(m.interactions.value[uuid]?.visible != true)
        Unit
    }

    @Test
    fun `cancelling encrypted key passphrase aborts before dial`() = runBlocking {
        val keyUuid = seedEncryptedKey("secret-pass")
        val host = saveHost(authMethod = "key", keyUuid = keyUuid)
        val m = manager()
        val uuid = m.connect(host).getOrThrow()
        val req = awaitVisible(m, uuid)
        assertTrue(req is InteractionRequest.PassphraseUnlock)
        m.resolveInteraction(uuid, InteractionResponse.Cancelled)
        awaitRemoved(m, uuid)
        assertNull(store.session(uuid))
        assertEquals(0, dialAttempts.get())
        Unit
    }

    @Test
    fun `non-ssh listener maps connect failure to timeout error`() = runBlocking {
        val server = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
        val acceptor = Thread {
            runCatching { server.accept().use { } }
        }.also { it.start() }
        try {
            val host = saveHost(intent = true, newPassword = "pw", address = "127.0.0.1", port = server.localPort)
            val m = manager()
            val direct = DirectDialer(
                resolver = { listOf(InetAddress.getByName("127.0.0.1")) },
                socketFactory = { Socket() },
            )
            m.dialer = SshSocketDialer(Socks5hDialer(), direct)
            val uuid = m.connect(host).getOrThrow()
            val failed = awaitPhase(m, uuid, SessionPhase.FAILED)
            val err = failed.error
            assertTrue("expected Protocol error, got $err", err is SessionError.Protocol)
            assertTrue((err as SessionError.Protocol).message.isNotEmpty())
            assertFalse(failed.permanent)
            assertEquals("retained_disconnected", store.session(uuid)!!.state)
        } finally {
            runCatching { server.close() }
            acceptor.join(2000)
        }
        Unit
    }

    @Test
    fun `dial failures map dns protect and missing proxy errors`() = runBlocking {
        // DNS resolution failure.
        val host = saveHost(intent = true, newPassword = "pw")
        val dnsManager = manager()
        dnsManager.dialer = SshSocketDialer(
            Socks5hDialer(),
            DirectDialer(
                resolver = { throw UnknownHostException("no such host") },
                socketFactory = {
                    dialAttempts.incrementAndGet()
                    FollowRefusingSocket()
                },
            ),
        )
        val dnsUuid = dnsManager.connect(host).getOrThrow()
        val dnsFailed = awaitPhase(dnsManager, dnsUuid, SessionPhase.FAILED)
        assertEquals(SessionError.Dns, dnsFailed.error)
        assertEquals(0, dialAttempts.get())

        // Protect failure is permanent and never connects.
        val protectHost = saveHost(intent = true, newPassword = "pw", address = "protect.example")
        proxy.proxyState.value = SshProxyState.Running
        proxy.ksMode.value = SshKsMode.Off
        proxy.protectResult = false
        val protectManager = manager()
        val protectUuid = protectManager.connect(protectHost).getOrThrow()
        val protectFailed = awaitPhase(protectManager, protectUuid, SessionPhase.FAILED)
        assertEquals(SessionError.ProtectFailed, protectFailed.error)
        assertTrue(protectFailed.permanent)
        assertEquals(1, proxy.protectCalls)
        assertEquals("socket created for protect check, never connected", 1, dialAttempts.get())

        // Split route with the proxy reporting running but no ssh-in endpoint.
        proxy.proxyState.value = SshProxyState.Running
        val splitHost = saveHost(route = "split", intent = true, newPassword = "pw", address = "split.example")
        val splitManager = manager()
        val splitUuid = splitManager.connect(splitHost).getOrThrow()
        val splitFailed = awaitPhase(splitManager, splitUuid, SessionPhase.FAILED)
        val blocked = splitFailed.error as SessionError.RouteBlocked
        assertEquals(BlockReason.PROXY_NOT_RUNNING, blocked.decision.reason)
        assertEquals(1, dialAttempts.get())
        Unit
    }

    @Test
    fun `route blocked switch to split updates host route then blocks without dial`() = runBlocking {
        proxy.ksMode.value = SshKsMode.BlockWhenDisconnected
        proxy.proxyState.value = SshProxyState.Stopped
        val host = saveHost(intent = true, newPassword = "pw")
        val m = manager()
        val uuid = m.connect(host).getOrThrow()
        val blocked = awaitVisible(m, uuid)
        assertTrue(blocked is InteractionRequest.RouteBlocked)
        assertEquals(BlockReason.BLOCKED_NO_DIRECT, (blocked as InteractionRequest.RouteBlocked).decision.reason)
        m.resolveInteraction(uuid, InteractionResponse.Block(BlockAction.SWITCH_TO_SPLIT))
        withTimeout(10_000) { store.host(host)!!.route == "split" }
        withTimeout(10_000) {
            m.interactions.first { map ->
                val r = map[uuid]?.request
                r is InteractionRequest.RouteBlocked && r.decision.reason == BlockReason.PROXY_NOT_RUNNING
            }
        }
        assertEquals("no dial while proxy stopped", 0, dialAttempts.get())
        m.resolveInteraction(uuid, InteractionResponse.Block(BlockAction.CANCEL))
        awaitRemoved(m, uuid)
        assertEquals(0, dialAttempts.get())
        Unit
    }
}
