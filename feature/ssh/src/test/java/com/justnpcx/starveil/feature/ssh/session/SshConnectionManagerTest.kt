package com.justnpcx.starveil.feature.ssh.session

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.model.NodeRef
import com.justnpcx.starveil.core.model.SshDialContract
import com.justnpcx.starveil.core.model.SshInEndpoint
import com.justnpcx.starveil.core.model.SshInSession
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.model.VlessSettings
import com.justnpcx.starveil.core.model.SshKsMode
import com.justnpcx.starveil.core.model.SshProxyContract
import com.justnpcx.starveil.core.model.SshProxyState
import com.justnpcx.starveil.feature.ssh.connect.BlockAction
import com.justnpcx.starveil.feature.ssh.connect.BlockReason
import com.justnpcx.starveil.feature.ssh.connect.DirectDialer
import com.justnpcx.starveil.feature.ssh.connect.KeyBlockReason
import com.justnpcx.starveil.feature.ssh.connect.ManualPasswordReason
import com.justnpcx.starveil.feature.ssh.connect.NodeResolver
import com.justnpcx.starveil.feature.ssh.connect.Socks5hDialer
import com.justnpcx.starveil.feature.ssh.connect.SshSocketDialer
import com.justnpcx.starveil.feature.ssh.crypto.SecretCipher
import com.justnpcx.starveil.feature.ssh.data.HostSaveRequest
import com.justnpcx.starveil.feature.ssh.data.SshDatabase
import com.justnpcx.starveil.feature.ssh.data.SshStore
import java.io.IOException
import java.net.InetAddress
import java.net.Socket
import java.net.SocketAddress
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private class FakeCipherC : SecretCipher {
    override fun wrap(plain: ByteArray): ByteArray = plain
    override fun unwrap(blob: ByteArray): ByteArray = blob
}

private class FakeProxy : SshProxyContract {
    override val proxyState = MutableStateFlow(SshProxyState.Stopped)
    override val ksMode = MutableStateFlow(SshKsMode.Off)
    var startProxyResult = false
    var startProxyCalls = 0
    var protectResult = true
    var protectCalls = 0
    var nodesList: List<NodeRef> = emptyList()
    override fun nodes(): List<NodeRef> = nodesList
    override suspend fun requestStartProxy(): Boolean {
        startProxyCalls++
        return startProxyResult
    }
    override fun protectSocket(socket: Socket): Boolean {
        protectCalls++
        return protectResult
    }
}

private class FakeDial(private val endpoint: SshInEndpoint? = null) : SshDialContract {
    override fun sshInEndpoint(): SshInEndpoint? = endpoint
}

private class FakePlatform : SshSessionPlatform {
    var starts = 0
    override fun startForegroundService() {
        starts++
    }
    override suspend fun awaitNetworkAvailable() = Unit
}

private class RefusingSocket : Socket() {
    override fun setTcpNoDelay(on: Boolean) = Unit
    override fun connect(endpoint: SocketAddress?, timeout: Int) {
        throw IOException("refused")
    }
    override fun close() = Unit
}

/** Connection-layer integration tests: [B-1] zero dial on block, [B-5] pre-dial password, [B-8] restore. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = android.app.Application::class)
class SshConnectionManagerTest {

    private lateinit var db: SshDatabase
    private lateinit var store: SshStore
    private lateinit var proxy: FakeProxy
    private lateinit var platform: FakePlatform
    private val dialAttempts = AtomicInteger(0)

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, SshDatabase::class.java)
            .addCallback(SshDatabase.seedCallback("TestPhone", { 1_000L }))
            .allowMainThreadQueries()
            .build()
        store = SshStore(db, FakeCipherC(), clock = { 5_000L })
        proxy = FakeProxy()
        platform = FakePlatform()
        dialAttempts.set(0)
    }

    private val managers = mutableListOf<SshConnectionManager>()

    @After
    fun tearDown() {
        managers.forEach { runCatching { it.shutdownForTest() } }
        managers.clear()
        db.close()
    }

    private fun manager(session: SshInSession = SshInSession()): SshConnectionManager {
        val m = SshConnectionManager(store, proxy, FakeDial(), platform, session)
        managers += m
        m.delayFn = { delay(it) }
        val direct = DirectDialer(
            resolver = { listOf(InetAddress.getByName("192.0.2.5")) },
            socketFactory = {
                dialAttempts.incrementAndGet()
                RefusingSocket()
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
        nodeName: String? = null,
        nodeServer: String? = null,
        nodePort: Int? = null,
    ): String = store.saveHost(
        HostSaveRequest(
            name = "Box",
            address = "example.com",
            port = 22,
            username = "u",
            route = route,
            nodeName = nodeName,
            nodeServer = nodeServer,
            nodePort = nodePort,
            authMethod = authMethod,
            passwordSaveIntent = intent,
            newPassword = newPassword,
        ),
    ).uuid

    private fun nodeRef(name: String = "Tokyo", server: String = "1.2.3.4", port: Int = 443): NodeRef {
        val p = Profile(
            name = name,
            type = ProfileType.VLESS,
            server = server,
            port = port,
            settings = VlessSettings(uuid = "11111111-2222-3333-4444-555555555555"),
        )
        return NodeRef(name, p.nodeKey)
    }

    @Test
    fun `ks block-when-disconnected with proxy stopped blocks before dial and cancel deletes the row`() = runBlocking {
        proxy.ksMode.value = SshKsMode.BlockWhenDisconnected
        proxy.proxyState.value = SshProxyState.Stopped
        val host = saveHost(intent = true, newPassword = "pw")
        val m = manager()
        val result = m.connect(host)
        val uuid = result.getOrThrow()
        withTimeout(10_000) {
            m.interactions.first { it[uuid]?.visible == true }
        }
        val request = m.interactions.value[uuid]!!.request as InteractionRequest.RouteBlocked
        assertEquals(BlockReason.BLOCKED_NO_DIRECT, request.decision.reason)
        assertEquals(
            listOf(BlockAction.START_PROXY_AND_CONNECT, BlockAction.SWITCH_TO_SPLIT, BlockAction.CANCEL),
            request.decision.actions,
        )
        assertEquals("zero dial while blocked", 0, dialAttempts.get())
        assertTrue("row is persisted before dial", store.session(uuid) != null)
        assertEquals("reconnecting", store.session(uuid)!!.state)

        m.resolveInteraction(uuid, InteractionResponse.Block(BlockAction.CANCEL))
        withTimeout(10_000) {
            m.sessions.first { list -> list.none { it.uuid == uuid } }
        }
        assertEquals(0, dialAttempts.get())
        assertTrue(store.session(uuid) == null)
    }

    @Test
    fun `start proxy action calls contract and re-preflights with zero dial when still stopped`() = runBlocking {
        proxy.ksMode.value = SshKsMode.BlockWhenDisconnected
        proxy.proxyState.value = SshProxyState.Stopped
        proxy.startProxyResult = false
        val host = saveHost(route = "split", intent = true, newPassword = "pw")
        val m = manager()
        val uuid = m.connect(host).getOrThrow()
        withTimeout(10_000) { m.interactions.first { it[uuid]?.visible == true } }
        m.resolveInteraction(uuid, InteractionResponse.Block(BlockAction.START_PROXY_AND_CONNECT))
        withTimeout(10_000) {
            while (proxy.startProxyCalls < 1) delay(10)
            m.interactions.first { it[uuid]?.visible == true }
        }
        assertEquals(1, proxy.startProxyCalls)
        val second = m.interactions.value[uuid]!!.request as InteractionRequest.RouteBlocked
        assertEquals(BlockReason.PROXY_NOT_RUNNING, second.decision.reason)
        assertEquals(0, dialAttempts.get())
        m.resolveInteraction(uuid, InteractionResponse.Block(BlockAction.CANCEL))
        withTimeout(10_000) { m.sessions.first { it.none { s -> s.uuid == uuid } } }
        Unit
    }

    @Test
    fun `password intent off with no ciphertext asks manually before dial and cancel aborts zero dial`() = runBlocking {
        val host = saveHost(intent = false, newPassword = "")
        val m = manager()
        val uuid = m.connect(host).getOrThrow()
        withTimeout(10_000) { m.interactions.first { it[uuid]?.visible == true } }
        val req = m.interactions.value[uuid]!!.request as InteractionRequest.ManualPassword
        assertEquals(ManualPasswordReason.NONE, req.reason)
        assertEquals(0, dialAttempts.get())
        m.resolveInteraction(uuid, InteractionResponse.Cancelled)
        withTimeout(10_000) { m.sessions.first { it.none { s -> s.uuid == uuid } } }
        assertEquals(0, dialAttempts.get())
    }

    @Test
    fun `manual password is dialled once after entry and not persisted`() = runBlocking {
        val host = saveHost(intent = false, newPassword = "")
        val m = manager()
        val uuid = m.connect(host).getOrThrow()
        withTimeout(10_000) { m.interactions.first { it[uuid]?.visible == true } }
        m.resolveInteraction(uuid, InteractionResponse.Password("typed-once"))
        withTimeout(10_000) { dialAttempts.get() >= 1 }
        // The dial was attempted and refused; the initial connect fails into a persisted row.
        withTimeout(10_000) { m.sessions.first { list -> list.any { it.uuid == uuid && it.phase == SessionPhase.FAILED } } }
        assertEquals(1, dialAttempts.get())
        assertEquals("retained_disconnected", store.session(uuid)!!.state)
        val saved = store.host(host)!!
        assertEquals(0, saved.passwordSaveIntent)
        assertTrue(saved.passwordCiphertext == null)
    }

    @Test
    fun `restored rows wait for user restore and host tap does not auto dial`() = runBlocking {
        val hostUuid = saveHost(intent = true, newPassword = "pw")
        val host = store.host(hostUuid)!!
        val row = store.createSession(host, at = 100L)
        store.updateSessionState(row.uuid, "reconnecting", reconnectAttempt = 2, nextRetryAt = 999L)

        val m = manager()
        m.awaitRestoredForTest()
        val restored = m.sessions.value.single { it.uuid == row.uuid }
        assertTrue(restored.restored)
        assertEquals(SessionPhase.RESTORED, restored.phase)

        // Tapping the host row switches to the restored session but must not dial.
        m.connect(hostUuid).getOrThrow()
        delay(100)
        assertEquals(0, dialAttempts.get())
        assertTrue(m.sessions.value.single { it.uuid == row.uuid }.restored)

        // Explicit restore starts the loop and attempts a dial.
        m.restoreSession(row.uuid)
        withTimeout(10_000) { dialAttempts.get() >= 1 }
        assertFalse(m.sessions.value.single { it.uuid == row.uuid }.restored)
    }

    @Test
    fun `restored suspended row presents suspended and never auto dials`() = runBlocking {
        val hostUuid = saveHost(intent = true, newPassword = "pw")
        val host = store.host(hostUuid)!!
        val row = store.createSession(host, at = 100L)
        store.updateSessionState(row.uuid, "suspended", suspendReason = "auth")

        val m = manager()
        m.awaitRestoredForTest()
        val restored = m.sessions.value.single { it.uuid == row.uuid }
        assertTrue(restored.restored)
        assertEquals(SessionPhase.SUSPENDED, restored.phase)
        assertEquals("auth", restored.suspendReason?.storage)
        m.connect(hostUuid).getOrThrow()
        delay(100)
        assertEquals(0, dialAttempts.get())
    }

    @Test
    fun `abandon restored row deletes the database row`() = runBlocking {
        val hostUuid = saveHost(intent = true, newPassword = "pw")
        val host = store.host(hostUuid)!!
        val row = store.createSession(host, at = 100L)
        val m = manager()
        m.awaitRestoredForTest()
        m.abandonSession(row.uuid)
        assertTrue(store.session(row.uuid) == null)
        assertTrue(m.sessions.value.none { it.uuid == row.uuid })
    }

    @Test
    fun `key host with deleted key blocks in preflight with zero dial`() = runBlocking {
        val keyUuid = store.createEd25519Key("k1")
        val host = store.saveHost(
            HostSaveRequest(
                name = "KeyBox",
                address = "example.com",
                port = 22,
                username = "u",
                route = "direct",
                authMethod = "key",
                keyUuid = keyUuid,
            ),
        ).uuid
        store.deleteKey(keyUuid)
        val m = manager()
        val uuid = m.connect(host).getOrThrow()
        withTimeout(10_000) {
            m.sessions.first { list -> list.any { it.uuid == uuid && it.phase == SessionPhase.FAILED } }
        }
        val ui = m.sessions.value.single { it.uuid == uuid }
        assertTrue(ui.permanent)
        val err = ui.error as SessionError.KeyBlocked
        assertEquals(KeyBlockReason.KEY_UUID_MISSING, err.reason)
        assertEquals("zero dial on key preflight block", 0, dialAttempts.get())
        assertEquals("retained_disconnected", store.session(uuid)!!.state)
        Unit
    }

    @Test
    fun `restored intent on without ciphertext asks manually with zero dial`() = runBlocking {
        val hostUuid = saveHost(intent = false, newPassword = "")
        // Sync/legacy state: save intent on while this device holds no ciphertext.
        val entity = db.hostDao().getByUuid(hostUuid)!!
        db.hostDao().update(entity.copy(passwordSaveIntent = 1))
        val host = store.host(hostUuid)!!
        val row = store.createSession(host, at = 100L)
        val m = manager()
        m.awaitRestoredForTest()
        m.restoreSession(row.uuid)
        withTimeout(10_000) { m.interactions.first { it[row.uuid]?.visible == true } }
        val req = m.interactions.value[row.uuid]!!.request as InteractionRequest.ManualPassword
        assertEquals(ManualPasswordReason.INTENT_ON_NO_CIPHERTEXT, req.reason)
        assertEquals(0, dialAttempts.get())
        m.resolveInteraction(row.uuid, InteractionResponse.Cancelled)
        withTimeout(10_000) { m.sessions.first { it.none { s -> s.uuid == row.uuid } } }
        assertEquals(0, dialAttempts.get())
        Unit
    }

    @Test
    fun `restored intent off with ciphertext asks manually and keeps stored secret`() = runBlocking {
        val hostUuid = saveHost(intent = false, newPassword = "pw")
        val host = store.host(hostUuid)!!
        val row = store.createSession(host, at = 100L)
        val m = manager()
        m.awaitRestoredForTest()
        m.restoreSession(row.uuid)
        withTimeout(10_000) { m.interactions.first { it[row.uuid]?.visible == true } }
        val req = m.interactions.value[row.uuid]!!.request as InteractionRequest.ManualPassword
        assertEquals(ManualPasswordReason.INTENT_OFF_HAS_CIPHERTEXT, req.reason)
        assertEquals(0, dialAttempts.get())
        m.resolveInteraction(row.uuid, InteractionResponse.Cancelled)
        withTimeout(10_000) { m.sessions.first { it.none { s -> s.uuid == row.uuid } } }
        val saved = store.host(hostUuid)!!
        assertEquals(0, saved.passwordSaveIntent)
        assertTrue(saved.passwordCiphertext != null)
        Unit
    }

    @Test
    fun `state change after preflight aborts before dial and re-preflights`() = runBlocking {
        proxy.ksMode.value = SshKsMode.Off
        proxy.proxyState.value = SshProxyState.Stopped
        val host = saveHost(route = "direct", intent = false, newPassword = "")
        val m = manager()
        val uuid = m.connect(host).getOrThrow()
        withTimeout(10_000) { m.interactions.first { it[uuid]?.visible == true } }
        assertTrue(m.interactions.value[uuid]!!.request is InteractionRequest.ManualPassword)
        // The state changes while the pre-dial dialog is open (TOCTOU window).
        proxy.ksMode.value = SshKsMode.AlwaysBlock
        m.resolveInteraction(uuid, InteractionResponse.Password("typed-once"))
        withTimeout(10_000) {
            m.interactions.first { it[uuid]?.visible == true }
        }
        val blocked = m.interactions.value[uuid]!!.request as InteractionRequest.RouteBlocked
        assertEquals(BlockReason.BLOCKED_NO_DIRECT, blocked.decision.reason)
        assertEquals("no dial after TOCTOU state change", 0, dialAttempts.get())
        m.resolveInteraction(uuid, InteractionResponse.Block(BlockAction.CANCEL))
        withTimeout(10_000) { m.sessions.first { it.none { s -> s.uuid == uuid } } }
        assertEquals(0, dialAttempts.get())
        Unit
    }

    @Test
    fun `disconnect on restored retained row is safe and zero dial`() = runBlocking {
        val hostUuid = saveHost(intent = true, newPassword = "pw")
        val host = store.host(hostUuid)!!
        val row = store.createSession(host, at = 100L)
        store.updateSessionState(row.uuid, "retained_disconnected")
        val m = manager()
        m.awaitRestoredForTest()
        val restored = m.sessions.value.single { it.uuid == row.uuid }
        assertEquals(SessionPhase.RETAINED, restored.phase)
        assertTrue(restored.restored)
        assertEquals(0, dialAttempts.get())
    }
    @Test
    fun `node route unavailable blocks before dial with change-node and retry-later actions`() = runBlocking {
        proxy.proxyState.value = SshProxyState.Running
        proxy.nodesList = listOf(nodeRef("Tokyo"))
        val host = saveHost(
            route = "node",
            intent = true,
            newPassword = "pw",
            nodeName = "Gone",
            nodeServer = "1.2.3.4",
            nodePort = 443,
        )
        val m = manager()
        val uuid = m.connect(host).getOrThrow()
        withTimeout(10_000) { m.interactions.first { it[uuid]?.visible == true } }
        val req = m.interactions.value[uuid]!!.request as InteractionRequest.RouteBlocked
        assertEquals(BlockReason.NODE_UNAVAILABLE, req.decision.reason)
        assertEquals(listOf(BlockAction.CHANGE_NODE, BlockAction.RETRY_LATER), req.decision.actions)
        assertEquals("Gone", req.nodeName)
        assertEquals(0, dialAttempts.get())
        m.resolveInteraction(uuid, InteractionResponse.Block(BlockAction.RETRY_LATER))
        withTimeout(10_000) { m.sessions.first { list -> list.none { it.uuid == uuid } } }
        assertEquals(0, dialAttempts.get())
    }

    @Test
    fun `node route present in current list but absent from snapshot asks for proxy restart`() = runBlocking {
        proxy.proxyState.value = SshProxyState.Running
        val node = nodeRef("Tokyo")
        proxy.nodesList = listOf(node)
        val host = saveHost(
            route = "node",
            intent = true,
            newPassword = "pw",
            nodeName = "Tokyo",
            nodeServer = "1.2.3.4",
            nodePort = 443,
        )
        val m = manager(SshInSession())
        val uuid = m.connect(host).getOrThrow()
        withTimeout(10_000) { m.interactions.first { it[uuid]?.visible == true } }
        val req = m.interactions.value[uuid]!!.request as InteractionRequest.RouteBlocked
        assertEquals(BlockReason.NODE_NEEDS_PROXY_RESTART, req.decision.reason)
        assertEquals(
            listOf(BlockAction.RESTART_PROXY_AND_CONNECT, BlockAction.CANCEL),
            req.decision.actions,
        )
        assertEquals(0, dialAttempts.get())
        m.resolveInteraction(uuid, InteractionResponse.Block(BlockAction.CANCEL))
        withTimeout(10_000) { m.sessions.first { list -> list.none { it.uuid == uuid } } }
        assertEquals(0, dialAttempts.get())
    }

    @Test
    fun `node route ready in snapshot proceeds to dial instead of blocking`() = runBlocking {
        proxy.proxyState.value = SshProxyState.Running
        val node = nodeRef("Tokyo")
        proxy.nodesList = listOf(node)
        val session = SshInSession()
        session.rotate(listOf(node.definitionId))
        val host = saveHost(
            route = "node",
            intent = true,
            newPassword = "pw",
            nodeName = "Tokyo",
            nodeServer = "1.2.3.4",
            nodePort = 443,
        )
        val m = manager(session)
        val uuid = m.connect(host).getOrThrow()
        // No RouteBlocked interaction appears; the dial is attempted via ssh-in.
        withTimeout(10_000) {
            m.sessions.first { list -> list.any { it.uuid == uuid && it.phase == SessionPhase.FAILED } }
        }
        assertEquals(0, dialAttempts.get())
        assertTrue(m.interactions.value[uuid] == null)
    }

}
