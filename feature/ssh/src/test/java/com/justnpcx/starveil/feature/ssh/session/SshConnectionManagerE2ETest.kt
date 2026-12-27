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
import com.justnpcx.starveil.feature.ssh.connect.DirectDialer
import com.justnpcx.starveil.feature.ssh.connect.Multiplexer
import com.justnpcx.starveil.feature.ssh.connect.Socks5hDialer
import com.justnpcx.starveil.feature.ssh.connect.SshSocketDialer
import com.justnpcx.starveil.feature.ssh.crypto.SecretCipher
import com.justnpcx.starveil.feature.ssh.data.HostSaveRequest
import com.justnpcx.starveil.feature.ssh.data.SshDatabase
import com.justnpcx.starveil.feature.ssh.data.SshStore
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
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

private class E2eDial : SshDialContract {
    override fun sshInEndpoint(): SshInEndpoint? = null
}

private class E2ePlatform : SshSessionPlatform {
    var starts = 0
    var stops = 0
    override fun startForegroundService() {
        starts++
    }
    override fun stopForegroundService() {
        stops++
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

    private fun manager(): SshConnectionManager {
        val m = SshConnectionManager(store, proxy, E2eDial(), platform)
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
    ): String = store.saveHost(
        HostSaveRequest(
            name = "Fixture",
            address = "127.0.0.1",
            port = 2222,
            username = "svtest",
            route = route,
            authMethod = "password",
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
        assertTrue(platform.stops >= 1)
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
}
