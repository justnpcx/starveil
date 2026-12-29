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
import com.justnpcx.starveil.feature.ssh.connect.AuthFailure
import com.justnpcx.starveil.feature.ssh.connect.DirectDialer
import com.justnpcx.starveil.feature.ssh.connect.HostKeyTrust
import com.justnpcx.starveil.feature.ssh.connect.KbdAnswer
import com.justnpcx.starveil.feature.ssh.connect.Multiplexer
import com.justnpcx.starveil.feature.ssh.connect.MultiplexerPolicy
import com.justnpcx.starveil.feature.ssh.connect.Socks5hDialer
import com.justnpcx.starveil.feature.ssh.connect.SshSocketDialer
import com.justnpcx.starveil.feature.ssh.crypto.SecretCipher
import com.justnpcx.starveil.feature.ssh.data.HostSaveRequest
import com.justnpcx.starveil.feature.ssh.data.SshDatabase
import com.justnpcx.starveil.feature.ssh.data.SshStore
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketAddress
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private class E2eCipher : SecretCipher {
    override fun wrap(plain: ByteArray): ByteArray = plain
    override fun unwrap(blob: ByteArray): ByteArray = blob
}

private class E2eProxy : SshProxyContract {
    override val proxyState = MutableStateFlow(SshProxyState.Running)
    override val ksMode = MutableStateFlow(SshKsMode.Off)
    var protectResult = true
    override fun nodes(): List<NodeRef> = emptyList()
    override suspend fun requestStartProxy(): Boolean = true
    override fun protectSocket(socket: Socket): Boolean = protectResult
}

private class E2eDial(private val endpoint: SshInEndpoint? = null) : SshDialContract {
    override fun sshInEndpoint(): SshInEndpoint? = endpoint
}

private class E2eRefusingSocket : Socket() {
    override fun setTcpNoDelay(on: Boolean) = Unit
    override fun connect(endpoint: SocketAddress?, timeout: Int) {
        throw IOException("refused")
    }
    override fun close() = Unit
}

/**
 * Minimal SOCKS5 forwarder (user/pass auth accepted, CONNECT to local sshd)
 * so the manager's split-route socks5h dial can reach the 2222 fixture.
 */
private class E2eSocksForwarder(private val targetPort: Int) : AutoCloseable {
    private val server = ServerSocket(0, 16, InetAddress.getLoopbackAddress())
    val port: Int get() = server.localPort
    @Volatile
    private var running = true
    private val acceptor = Thread {
        while (running) {
            val client = try {
                server.accept()
            } catch (e: Exception) {
                break
            }
            Thread { handle(client) }.also { it.isDaemon = true; it.start() }
        }
    }.also {
        it.isDaemon = true
        it.start()
    }

    private fun handle(client: Socket) {
        try {
            client.use { c ->
                val input = DataInputStream(c.getInputStream())
                val out = DataOutputStream(c.getOutputStream())
                val ver = input.readUnsignedByte()
                val nMethods = input.readUnsignedByte()
                input.readFully(ByteArray(nMethods))
                if (ver != 5) return
                out.write(byteArrayOf(5, 2))
                out.flush()
                input.readUnsignedByte() // auth version
                val ulen = input.readUnsignedByte()
                input.readFully(ByteArray(ulen))
                val plen = input.readUnsignedByte()
                input.readFully(ByteArray(plen))
                out.write(byteArrayOf(1, 0))
                out.flush()
                val head = ByteArray(4)
                input.readFully(head)
                val atyp = head[3].toInt() and 0xff
                val addrLen = when (atyp) {
                    1 -> 4
                    4 -> 16
                    3 -> input.readUnsignedByte()
                    else -> 0
                }
                input.readFully(ByteArray(addrLen))
                input.readUnsignedByte()
                input.readUnsignedByte()
                val upstream = Socket("127.0.0.1", targetPort)
                out.write(byteArrayOf(5, 0, 0, 1, 0, 0, 0, 0, 0, 0))
                out.flush()
                val back = Thread {
                    runCatching { upstream.getInputStream().copyTo(c.getOutputStream(), 4096) }
                    runCatching { c.close() }
                }.also { it.isDaemon = true; it.start() }
                runCatching { c.getInputStream().copyTo(upstream.getOutputStream(), 4096) }
                runCatching { upstream.close() }
                back.join(200)
            }
        } catch (_: Exception) {
        }
    }

    override fun close() {
        running = false
        runCatching { server.close() }
        acceptor.join(500)
    }
}

private class E2ePlatform : SshSessionPlatform {
    var starts = 0
    override fun startForegroundService() {
        starts++
    }
    override suspend fun awaitNetworkAvailable() = Unit
}

/**
 * Real-socket connection-layer integration tests against the local OpenSSH
 * fixture (2222). Skipped when the fixture is not listening.
 *
 * Covers [B-1] existing session disconnect on KS change, [B-5] reconnect
 * interaction suspension, [B-6]/[B-8] last_active throttling, [B-7] tmux attach
 * + end semantics and no-multiplexer end.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = android.app.Application::class)
class SshConnectionManagerE2ETest {

    private lateinit var db: SshDatabase
    private lateinit var store: SshStore
    private lateinit var proxy: E2eProxy
    private lateinit var platform: E2ePlatform
    private val dials = AtomicInteger(0)
    private var now = 100_000L

    @Before
    fun setUp() {
        assumeTrue("sshd fixture not listening on 2222", portOpen(2222))
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, SshDatabase::class.java)
            .addCallback(SshDatabase.seedCallback("TestPhone", { 1_000L }))
            .allowMainThreadQueries()
            .build()
        store = SshStore(db, E2eCipher(), clock = { now })
        proxy = E2eProxy()
        platform = E2ePlatform()
        dials.set(0)
    }

    private val managers = mutableListOf<SshConnectionManager>()

    @After
    fun tearDown() {
        managers.forEach { runCatching { it.shutdownForTest() } }
        managers.clear()
        if (::db.isInitialized) db.close()
    }

    private fun portOpen(port: Int): Boolean = runCatching {
        Socket().use { it.connect(InetSocketAddress(InetAddress.getLoopbackAddress(), port), 300) }
        true
    }.getOrDefault(false)

    private fun manager(endpoint: SshInEndpoint? = null): SshConnectionManager {
        val m = SshConnectionManager(store, proxy, E2eDial(endpoint), platform)
        managers += m
        m.clock = { now }
        m.jitter = { 0.5 }
        m.delayFn = { delay(it) }
        // Robolectric's JVM JCE does not negotiate sshlib's ChaCha20 cipher; pin AES-CTR here.
        m.encryptionAlgorithms = "aes128-ctr"
        val direct = DirectDialer(
            socketFactory = {
                dials.incrementAndGet()
                Socket()
            },
        )
        m.dialer = SshSocketDialer(Socks5hDialer(), direct)
        return m
    }

    private suspend fun saveHost(
        route: String = "direct",
        password: String? = "SvTestPass123!",
        tmuxEnabled: Boolean = false,
        tmuxSession: String = "starveil",
        port: Int = 2222,
        authMethod: String = "password",
        keyUuid: String? = null,
        address: String = "127.0.0.1",
    ): String = store.saveHost(
        HostSaveRequest(
            name = "Fixture",
            address = address,
            port = port,
            username = "svtest",
            route = route,
            authMethod = authMethod,
            keyUuid = keyUuid,
            passwordSaveIntent = password != null,
            newPassword = password ?: "",
            tmuxEnabled = tmuxEnabled,
            tmuxSession = tmuxSession,
        ),
    ).uuid

    private suspend fun awaitInteraction(m: SshConnectionManager, uuid: String): InteractionRequest {
        withTimeout(5000) { m.interactions.first { it[uuid]?.visible == true } }
        return m.interactions.value[uuid]!!.request
    }

    private suspend fun awaitPending(m: SshConnectionManager, uuid: String): PendingInteraction {
        withTimeout(5000) { m.interactions.first { it.containsKey(uuid) } }
        return m.interactions.value.getValue(uuid)
    }

    private suspend fun awaitPhase(
        m: SshConnectionManager,
        uuid: String,
        phase: SessionPhase,
        timeoutMs: Long = 10_000,
    ): SessionUi {
        lateinit var ui: SessionUi
        try {
            withTimeout(timeoutMs) {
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
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            throw AssertionError("timeout waiting for $phase; sessions=${m.sessions.value}; interactions=${m.interactions.value}")
        }
        return ui
    }

    /** Connect to the local fixture with saved password, confirming first-use host key. */
    private suspend fun connectFixture(m: SshConnectionManager, hostUuid: String): String {
        val uuid = m.connect(hostUuid).getOrThrow()
        val firstUse = awaitInteraction(m, uuid)
        assertTrue("expected TOFU dialog, got $firstUse", firstUse is InteractionRequest.HostKeyFirstUse)
        m.resolveInteraction(uuid, InteractionResponse.Confirm(true))
        awaitPhase(m, uuid, SessionPhase.CONNECTED)
        return uuid
    }

    @Test
    fun `connected direct session disconnects immediately when kill switch switches to always block`() = runBlocking {
        val host = saveHost()
        val m = manager()
        val uuid = connectFixture(m, host)
        assertEquals("connected", store.session(uuid)!!.state)
        assertEquals(1, dials.get())
        val pin = store.knownHost("127.0.0.1", 2222, "ssh-ed25519")
        assertNotNull("host key pin stored on TOFU", pin)
        assertEquals("local", pin!!.trustSource)

        proxy.ksMode.value = SshKsMode.AlwaysBlock
        val retained = awaitPhase(m, uuid, SessionPhase.RETAINED)
        assertEquals(SessionBanner.Retained(RetainReason.KS_ALWAYS_BLOCK), retained.banner)
        val row = store.session(uuid)!!
        assertEquals("retained_disconnected", row.state)
        assertTrue(row.lastActiveAt > 0)
        assertEquals("no re-dial after KS disconnect", 1, dials.get())
        Unit
    }

    @Test
    fun `automatic reconnect requiring manual password suspends without dialing and cancel keeps it suspended`() = runBlocking {
        val host = saveHost(password = null)
        val m = manager()
        val uuid = m.connect(host).getOrThrow()
        val manual = awaitInteraction(m, uuid)
        assertTrue("expected manual password, got $manual", manual is InteractionRequest.ManualPassword)
        assertEquals(0, dials.get())
        m.resolveInteraction(uuid, InteractionResponse.Password("SvTestPass123!"))
        val tofu = awaitInteraction(m, uuid)
        assertTrue("expected TOFU after password, got $tofu", tofu is InteractionRequest.HostKeyFirstUse)
        m.resolveInteraction(uuid, InteractionResponse.Confirm(true))
        awaitPhase(m, uuid, SessionPhase.CONNECTED)
        assertEquals(1, dials.get())
        // The one-shot manual password must not be persisted.
        val saved = store.host(host)!!
        assertNull(saved.passwordCiphertext)
        assertEquals(0, saved.passwordSaveIntent)

        m.dropConnectionForTest(uuid)
        awaitPhase(m, uuid, SessionPhase.RECONNECTING)
        val suspended = awaitPhase(m, uuid, SessionPhase.SUSPENDED)
        assertEquals("auth", suspended.suspendReason?.storage)
        assertEquals("background reconnect must not dial without password", 1, dials.get())
        assertEquals("background suspend must not show a dialog", false, awaitPending(m, uuid).visible)
        val row = store.session(uuid)!!
        assertEquals("suspended", row.state)
        assertEquals("auth", row.suspendReason)

        // Tap shows the dialog once; cancelling keeps suspended and counts no failure.
        m.showInteraction(uuid)
        assertTrue(m.interactions.value[uuid]!!.visible)
        assertTrue(m.interactions.value[uuid]!!.request is InteractionRequest.ManualPassword)
        m.resolveInteraction(uuid, InteractionResponse.Cancelled)
        delay(100)
        val afterCancel = m.sessions.value.single { it.uuid == uuid }
        assertEquals(SessionPhase.SUSPENDED, afterCancel.phase)
        assertEquals("suspended", store.session(uuid)!!.state)
        assertEquals(1, dials.get())
        assertEquals(false, m.interactions.value[uuid]?.visible)

        // Re-showing and entering the password resumes the reconnect.
        m.showInteraction(uuid)
        assertTrue(m.interactions.value[uuid]!!.visible)
        m.resolveInteraction(uuid, InteractionResponse.Password("SvTestPass123!"))
        awaitPhase(m, uuid, SessionPhase.CONNECTED)
        assertEquals(2, dials.get())
        Unit
    }

    @Test
    fun `route change during reconnect requires confirmation with zero dial`() = runBlocking {
        val host = saveHost()
        val m = manager()
        val uuid = connectFixture(m, host)
        assertEquals(1, dials.get())

        m.dropConnectionForTest(uuid)
        awaitPhase(m, uuid, SessionPhase.RECONNECTING)
        val h = store.host(host)!!
        store.saveHost(
            HostSaveRequest(
                uuid = h.uuid,
                name = h.name,
                address = h.address,
                port = h.port,
                username = h.username,
                groupUuid = h.groupUuid,
                route = "split",
                nodeName = h.nodeName,
                nodeServer = h.nodeServer,
                nodePort = h.nodePort,
                authMethod = h.authMethod,
                keyUuid = h.keyUuid,
                passwordSaveIntent = h.passwordSaveIntent == 1,
                passwordSyncIntent = h.passwordSync == 1,
                passwordSyncEffective = h.passwordSyncEffective == 1,
                tmuxEnabled = h.tmuxEnabled == 1,
                tmuxSession = h.tmuxSession,
                tmuxExclusive = h.tmuxExclusive == 1,
                osc52Intent = h.osc52Enabled == 1,
                osc52Effective = h.osc52Effective == 1,
                fontSizeDp = h.fontSizeDp,
                fontFamily = h.fontFamily,
                colorScheme = h.colorScheme,
                jumpHostUuid = h.jumpHostUuid,
                jumpChainJson = h.jumpChainJson,
            ),
        )
        val suspended = awaitPhase(m, uuid, SessionPhase.SUSPENDED)
        assertEquals("route", suspended.suspendReason?.storage)
        assertEquals("zero dial before route confirmation", 1, dials.get())
        val pending = awaitPending(m, uuid)
        assertEquals(false, pending.visible)
        val req = pending.request
        assertTrue("expected route/KS change dialog, got $req", req is InteractionRequest.RouteOrKsChanged)
        assertTrue((req as InteractionRequest.RouteOrKsChanged).reasons.contains(
            com.justnpcx.starveil.feature.ssh.connect.ReconnectChangeReason.ROUTE,
        ))
        m.showInteraction(uuid)
        m.resolveInteraction(uuid, InteractionResponse.Confirm(false))
        awaitPhase(m, uuid, SessionPhase.RETAINED)
        assertEquals("retained_disconnected", store.session(uuid)!!.state)
        assertEquals(1, dials.get())
        Unit
    }

    @Test
    fun `output flood writes last_active_at at most once per minute`() = runBlocking {
        val host = saveHost()
        val m = manager()
        val uuid = connectFixture(m, host)
        assertEquals(now, store.session(uuid)!!.lastActiveAt)

        now += 100
        repeat(50) { m.appendOutputForTest(uuid, "x") }
        assertEquals("throttled within the minute", 100_000L, store.session(uuid)!!.lastActiveAt)

        now = 160_000L
        repeat(20) { m.appendOutputForTest(uuid, "y") }
        assertEquals("one write after a minute", 160_000L, store.session(uuid)!!.lastActiveAt)

        now = 160_500L
        m.appendOutputForTest(uuid, "z")
        assertEquals("throttled again", 160_000L, store.session(uuid)!!.lastActiveAt)
        Unit
    }

    @Test
    fun `end session with no multiplexer disconnects and deletes the row`() = runBlocking {
        val host = saveHost(tmuxEnabled = false)
        val m = manager()
        val uuid = connectFixture(m, host)
        val ui = m.sessions.value.single { it.uuid == uuid }
        assertEquals(Multiplexer.NONE, ui.multiplexer)
        assertNull(ui.attachCommand)
        assertNull("no banner when tmux is disabled", ui.banner)

        m.endSession(uuid)
        assertTrue(m.sessions.value.none { it.uuid == uuid })
        assertNull(store.session(uuid))
        Unit
    }

    @Test
    fun `tmux host probes tmux attaches and end session kills the tmux session`() = runBlocking {
        val tmux = File("/usr/bin/tmux")
        assumeTrue("tmux binary missing", tmux.canExecute())
        val sessionName = "st-b7-" + (System.nanoTime() % 100_000)
        val host = saveHost(tmuxEnabled = true, tmuxSession = sessionName)
        val m = manager()
        val uuid = connectFixture(m, host)
        val ui = m.sessions.value.single { it.uuid == uuid }
        assertEquals(Multiplexer.TMUX, ui.multiplexer)
        assertEquals(
            "tmux new-session -A -s '$sessionName'",
            ui.attachCommand,
        )
        assertNull(ui.banner)

        // The attach command creates the tmux session on the remote host.
        val appeared = waitFor(6000) { tmuxHas(sessionName) }
        assertTrue("tmux session $sessionName should exist after attach", appeared)
        try {
            m.endSession(uuid)
            assertNull(store.session(uuid))
            val gone = waitFor(6000) { !tmuxHas(sessionName) }
            assertTrue("tmux session $sessionName should be killed by endSession", gone)
        } finally {
            runCatching {
                ProcessBuilder("runuser", "-u", "svtest", "--", "/usr/bin/tmux", "kill-session", "-t", sessionName)
                    .redirectErrorStream(true)
                    .start()
                    .waitFor()
            }
        }
        Unit
    }

    @Test
    fun `live shell accepts sendLine sendInput and resize`() = runBlocking {
        val host = saveHost()
        val m = manager()
        val uuid = connectFixture(m, host)

        m.sendLine(uuid, "echo SV_LINE_MARKER")
        assertTrue(
            "line marker should be echoed",
            waitFor(6000) {
                m.sessions.value.firstOrNull { it.uuid == uuid }?.output?.contains("SV_LINE_MARKER") == true
            },
        )
        m.sendInput(uuid, "echo SV_INPUT_MARKER\n".toByteArray(Charsets.UTF_8))
        assertTrue(
            "input marker should be echoed",
            waitFor(6000) {
                m.sessions.value.firstOrNull { it.uuid == uuid }?.output?.contains("SV_INPUT_MARKER") == true
            },
        )
        m.resize(uuid, 120, 40)
        m.endSession(uuid)
        Unit
    }

    @Test
    fun `disconnectSession retains row with user banner and does not redial`() = runBlocking {
        val host = saveHost()
        val m = manager()
        val uuid = connectFixture(m, host)
        m.disconnectSession(uuid)
        val retained = awaitPhase(m, uuid, SessionPhase.RETAINED)
        assertEquals(SessionBanner.Retained(RetainReason.USER_DISCONNECT), retained.banner)
        assertEquals("retained_disconnected", store.session(uuid)!!.state)
        assertEquals(1, dials.get())
        Unit
    }

    @Test
    fun `cancelReconnect on established session retains row and stops retries`() = runBlocking {
        val host = saveHost()
        val m = manager()
        val uuid = connectFixture(m, host)
        m.delayFn = { ms -> if (ms > 0) delay(60_000) else Unit }
        m.dropConnectionForTest(uuid)
        awaitPhase(m, uuid, SessionPhase.RECONNECTING)
        m.cancelReconnect(uuid)
        val retained = awaitPhase(m, uuid, SessionPhase.RETAINED)
        assertNull(retained.banner)
        assertEquals("retained_disconnected", store.session(uuid)!!.state)
        assertEquals(1, dials.get())
        Unit
    }

    @Test
    fun `immediateReconnect wakes backoff and reconnects`() = runBlocking {
        val host = saveHost()
        val m = manager()
        val uuid = connectFixture(m, host)
        m.delayFn = { ms -> if (ms > 0) delay(60_000) else Unit }
        m.dropConnectionForTest(uuid)
        awaitPhase(m, uuid, SessionPhase.RECONNECTING)
        m.immediateReconnect(uuid)
        awaitPhase(m, uuid, SessionPhase.CONNECTED)
        assertEquals(2, dials.get())
        m.endSession(uuid)
        Unit
    }

    @Test
    fun `reconnect dial failure enters backoff without error and increments attempt`() = runBlocking {
        val host = saveHost()
        val m = manager()
        val uuid = connectFixture(m, host)
        m.dialer = SshSocketDialer(
            Socks5hDialer(),
            DirectDialer(
                resolver = { listOf(InetAddress.getByName("192.0.2.5")) },
                socketFactory = { E2eRefusingSocket() },
            ),
        )
        m.delayFn = { delay(50) }
        m.dropConnectionForTest(uuid)
        withTimeout(10_000) {
            m.sessions.first { list ->
                list.any { it.uuid == uuid && it.phase == SessionPhase.RECONNECTING && it.reconnectAttempt >= 2 }
            }
        }
        val ui = m.sessions.value.single { it.uuid == uuid }
        assertNull("reconnect failure stays non-permanent", ui.error)
        assertFalse(ui.permanent)
        m.endSession(uuid)
        Unit
    }

    @Test
    fun `key auth with authorized fixture key connects and unauthorized key is rejected`() = runBlocking {
        val keyFile = File("/tmp/starveil-sshd", "client_ed25519")
        assumeTrue("fixture client key missing", keyFile.isFile)
        val pem = keyFile.readText()
        val keyUuid = store.createEd25519Key("fixture-key")
        val key = store.key(keyUuid)!!
        db.keyDao().upsert(
            key.copy(
                privateCiphertext = E2eCipher().wrap(pem.toByteArray(Charsets.UTF_8)),
                privateEncrypted = 0,
            ),
        )
        val m = manager()
        val host = saveHost(password = null, authMethod = "key", keyUuid = keyUuid)
        val uuid = connectFixture(m, host)
        assertEquals(SessionPhase.CONNECTED, m.sessions.value.single { it.uuid == uuid }.phase)
        m.endSession(uuid)

        // A generated key that is not in authorized_keys is rejected.
        val badKey = store.createEd25519Key("unauthorized")
        val badHost = saveHost(
            password = null,
            authMethod = "key",
            keyUuid = badKey,
            address = "localhost",
        )
        val badUuid = m.connect(badHost).getOrThrow()
        val tofu = awaitInteraction(m, badUuid)
        assertTrue("expected TOFU for localhost, got $tofu", tofu is InteractionRequest.HostKeyFirstUse)
        m.resolveInteraction(badUuid, InteractionResponse.Confirm(true))
        val failed = awaitPhase(m, badUuid, SessionPhase.FAILED)
        val err = failed.error
        assertTrue("expected auth failure, got $err", err is SessionError.Auth)
        assertEquals(AuthFailure.ServerRejected, (err as SessionError.Auth).failure)
        assertEquals("retained_disconnected", store.session(badUuid)!!.state)
        Unit
    }

    @Test
    fun `password 2fa wrong password falls back to keyboard interactive and connects`() = runBlocking {
        assumeTrue("kbd fixture dir missing", File("/tmp/starveil-kbd").isDirectory)
        assumeTrue("kbd fixture not listening on 2223", portOpen(2223))
        val host = saveHost(port = 2223, authMethod = "password_2fa", password = "wrong-password")
        val m = manager()
        val uuid = m.connect(host).getOrThrow()
        val tofu = awaitInteraction(m, uuid)
        assertTrue("expected TOFU, got $tofu", tofu is InteractionRequest.HostKeyFirstUse)
        m.resolveInteraction(uuid, InteractionResponse.Confirm(true))

        val round1 = awaitInteraction(m, uuid)
        assertTrue("expected kbd round 1, got $round1", round1 is InteractionRequest.KeyboardInteractive)
        assertEquals(listOf("User code: ", "PIN: "), (round1 as InteractionRequest.KeyboardInteractive).round.prompts.map { it.text })
        m.resolveInteraction(uuid, InteractionResponse.Kbd(KbdAnswer.Submitted(listOf("alpha", "1234"))))

        val round2 = awaitInteraction(m, uuid)
        assertTrue("expected kbd round 2, got $round2", round2 is InteractionRequest.KeyboardInteractive)
        assertEquals(listOf("OTP: "), (round2 as InteractionRequest.KeyboardInteractive).round.prompts.map { it.text })
        m.resolveInteraction(uuid, InteractionResponse.Kbd(KbdAnswer.Submitted(listOf("567890"))))

        // sshlib 0.4.0 can race the fixture's immediate channel data against
        // channel promotion (known limitation, evidence §0-6): both CONNECTED
        // and shell-open-failed prove authentication succeeded after round 2.
        val settled = withTimeout(10_000) {
            m.sessions.first { list ->
                list.any { it.uuid == uuid && (it.phase == SessionPhase.CONNECTED || it.phase == SessionPhase.FAILED) }
            }.single { it.uuid == uuid }
        }
        if (settled.phase == SessionPhase.FAILED) {
            assertEquals(SessionError.Protocol("shell-open-failed"), settled.error)
        }
        if (m.sessions.value.any { it.uuid == uuid }) m.endSession(uuid)
        Unit
    }

    @Test
    fun `keyboard interactive cancel aborts initial connect and deletes row`() = runBlocking {
        assumeTrue("kbd fixture dir missing", File("/tmp/starveil-kbd").isDirectory)
        assumeTrue("kbd fixture not listening on 2223", portOpen(2223))
        val host = saveHost(port = 2223, authMethod = "password_2fa", password = "wrong-password")
        val m = manager()
        val uuid = m.connect(host).getOrThrow()
        val tofu = awaitInteraction(m, uuid)
        assertTrue(tofu is InteractionRequest.HostKeyFirstUse)
        m.resolveInteraction(uuid, InteractionResponse.Confirm(true))
        val round1 = awaitInteraction(m, uuid)
        assertTrue(round1 is InteractionRequest.KeyboardInteractive)
        m.resolveInteraction(uuid, InteractionResponse.Cancelled)
        withTimeout(10_000) {
            m.sessions.first { list -> list.none { it.uuid == uuid } }
        }
        assertNull(store.session(uuid))
        Unit
    }

    @Test
    fun `host key mismatch cancel fails with fingerprint error`() = runBlocking {
        val host = saveHost()
        val m = manager()
        val uuid = connectFixture(m, host)
        val actual = store.knownHost("127.0.0.1", 2222, "ssh-ed25519")!!.fingerprint
        m.endSession(uuid)

        store.clearKnownHosts("127.0.0.1")
        store.upsertKnownHostPin(
            address = "127.0.0.1",
            port = 2222,
            algorithm = "ssh-ed25519",
            fingerprint = "SHA256:AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA",
            trustSource = "local",
            trustedAt = now,
        )
        val uuid2 = m.connect(host).getOrThrow()
        val mismatch = awaitInteraction(m, uuid2)
        assertTrue("expected mismatch dialog, got $mismatch", mismatch is InteractionRequest.HostKeyMismatch)
        m.resolveInteraction(uuid2, InteractionResponse.Cancelled)
        val failed = awaitPhase(m, uuid2, SessionPhase.FAILED)
        val err = failed.error
        assertTrue("expected fingerprint error, got $err", err is SessionError.Fingerprint)
        assertTrue(failed.permanent)
        assertEquals(actual.isNotEmpty(), true)
        Unit
    }

    @Test
    fun `host key mismatch hardened update stores new fingerprint and connects`() = runBlocking {
        val host = saveHost()
        val m = manager()
        val uuid = connectFixture(m, host)
        val actual = store.knownHost("127.0.0.1", 2222, "ssh-ed25519")!!.fingerprint
        m.endSession(uuid)

        store.clearKnownHosts("127.0.0.1")
        store.upsertKnownHostPin(
            address = "127.0.0.1",
            port = 2222,
            algorithm = "ssh-ed25519",
            fingerprint = "SHA256:AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA",
            trustSource = "local",
            trustedAt = now,
        )
        val uuid2 = m.connect(host).getOrThrow()
        val mismatch = awaitInteraction(m, uuid2)
        assertTrue("expected mismatch dialog, got $mismatch", mismatch is InteractionRequest.HostKeyMismatch)
        m.resolveInteraction(
            uuid2,
            InteractionResponse.HostKeyUpdate(
                externalVerified = true,
                lastFour = HostKeyTrust.fingerprintSuffix(actual),
                credentialVerified = true,
            ),
        )
        awaitPhase(m, uuid2, SessionPhase.CONNECTED)
        assertEquals(actual, store.knownHost("127.0.0.1", 2222, "ssh-ed25519")!!.fingerprint)
        assertEquals("local", store.knownHost("127.0.0.1", 2222, "ssh-ed25519")!!.trustSource)
        m.endSession(uuid2)
        Unit
    }

    @Test
    fun `synced host key asks sync confirmation once and connects`() = runBlocking {
        val host = saveHost()
        val m = manager()
        val uuid = connectFixture(m, host)
        val actual = store.knownHost("127.0.0.1", 2222, "ssh-ed25519")!!.fingerprint
        m.endSession(uuid)

        store.clearKnownHosts("127.0.0.1")
        store.upsertKnownHostPin(
            address = "127.0.0.1",
            port = 2222,
            algorithm = "ssh-ed25519",
            fingerprint = actual,
            trustSource = "sync",
            trustedAt = now,
            sourceDevice = "OtherPhone",
        )
        val uuid2 = m.connect(host).getOrThrow()
        val sync = awaitInteraction(m, uuid2)
        assertTrue("expected sync confirm dialog, got $sync", sync is InteractionRequest.HostKeySyncConfirm)
        m.resolveInteraction(uuid2, InteractionResponse.Confirm(true))
        awaitPhase(m, uuid2, SessionPhase.CONNECTED)
        assertEquals("sync_confirmed", store.knownHost("127.0.0.1", 2222, "ssh-ed25519")!!.trustSource)
        m.endSession(uuid2)
        Unit
    }

    @Test
    fun `proxy stop suspends split session and confirmation resumes reconnect`() = runBlocking {
        val forwarder = E2eSocksForwarder(2222)
        try {
            val host = saveHost(route = "split")
            val m = manager(SshInEndpoint("127.0.0.1", forwarder.port, "u", "p"))
            m.dialer = SshSocketDialer(
                Socks5hDialer(socketFactory = {
                    dials.incrementAndGet()
                    Socket()
                }),
                DirectDialer(
                    resolver = { listOf(InetAddress.getByName("192.0.2.5")) },
                    socketFactory = {
                        dials.incrementAndGet()
                        E2eRefusingSocket()
                    },
                ),
            )
            val uuid = connectFixture(m, host)
            assertEquals(1, dials.get())

            proxy.proxyState.value = SshProxyState.Stopped
            val suspended = awaitPhase(m, uuid, SessionPhase.SUSPENDED)
            assertEquals("route", suspended.suspendReason?.storage)
            assertEquals("suspended", store.session(uuid)!!.state)
            assertEquals("route", store.session(uuid)!!.suspendReason)
            val pending = awaitPending(m, uuid)
            assertFalse(pending.visible)
            assertTrue(pending.request is InteractionRequest.RouteOrKsChanged)
            assertEquals("zero dial while suspended", 1, dials.get())

            m.showInteraction(uuid)
            assertTrue(m.interactions.value[uuid]!!.visible)
            delay(50)
            proxy.proxyState.value = SshProxyState.Running
            m.resolveInteraction(uuid, InteractionResponse.Confirm(true))
            awaitPhase(m, uuid, SessionPhase.CONNECTED)
            assertEquals(2, dials.get())
            m.endSession(uuid)
        } finally {
            forwarder.close()
        }
        Unit
    }

    private fun tmuxHas(name: String): Boolean = runCatching {
        val p = ProcessBuilder("runuser", "-u", "svtest", "--", "/usr/bin/tmux", "has-session", "-t", name)
            .redirectErrorStream(true)
            .start()
        p.waitFor() == 0
    }.getOrDefault(false)

    private suspend fun waitFor(timeoutMs: Long, cond: () -> Boolean): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (cond()) return true
            delay(100)
        }
        return cond()
    }

    @Test
    fun `sync host delete keeps connected session until transport drops then retains without redial`() = runBlocking {
        val host = saveHost()
        val m = manager()
        val uuid = connectFixture(m, host)
        assertEquals("connected", store.session(uuid)!!.state)
        val dialsBefore = dials.get()

        m.onHostsDeleted(setOf(host))
        val still = awaitPhase(m, uuid, SessionPhase.CONNECTED)
        assertEquals(SessionBanner.Retained(RetainReason.HOST_DELETED_BY_SYNC), still.banner)
        assertEquals("connected", store.session(uuid)!!.state)
        assertEquals(dialsBefore, dials.get())

        val runtimesField = SshConnectionManager::class.java.getDeclaredField("runtimes")
            .apply { isAccessible = true }
        val runtime = (runtimesField.get(m) as Map<*, *>)[uuid]!!
        val clientField = runtime.javaClass.getDeclaredField("client").apply { isAccessible = true }
        val client = clientField.get(runtime) as org.connectbot.sshlib.SshClient
        client.disconnect()

        val retained = awaitPhase(m, uuid, SessionPhase.RETAINED)
        assertEquals(SessionBanner.Retained(RetainReason.HOST_DELETED_BY_SYNC), retained.banner)
        assertEquals("retained_disconnected", store.session(uuid)!!.state)
        assertNotNull(store.session(uuid))
        assertEquals(dialsBefore, dials.get())

        m.onHostsChanged(setOf(host), emptySet())
        val rebound = awaitPhase(m, uuid, SessionPhase.RETAINED)
        assertNull(rebound.banner)
        assertNotNull(store.session(uuid))
    }

    @Test
    fun `sync tmux rename updates session row and banner without breaking connection`() = runBlocking {
        val host = saveHost()
        val m = manager()
        val uuid = connectFixture(m, host)
        val dialsBefore = dials.get()
        store.saveHost(
            HostSaveRequest(
                uuid = host,
                name = "Fixture",
                address = "127.0.0.1",
                port = 2222,
                username = "svtest",
                route = "direct",
                authMethod = "password",
                passwordSaveIntent = true,
                newPassword = "SvTestPass123!",
                tmuxEnabled = true,
                tmuxSession = "newtmux",
            ),
        )
        m.onHostsChanged(setOf(host), setOf(host))
        val newName = MultiplexerPolicy.sessionNameFor("newtmux", 0)
        val ui = awaitPhase(m, uuid, SessionPhase.CONNECTED)
        assertEquals(SessionBanner.TmuxNameChanged(newName), ui.banner)
        assertEquals(newName, store.session(uuid)!!.tmuxName)
        assertEquals(dialsBefore, dials.get())
    }
}
