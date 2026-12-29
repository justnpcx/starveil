package com.justnpcx.starveil.feature.ssh.session

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.justnpcx.starveil.core.model.NodeRef
import com.justnpcx.starveil.core.model.SshDialContract
import com.justnpcx.starveil.core.model.SshInEndpoint
import com.justnpcx.starveil.core.model.SshInSession
import com.justnpcx.starveil.core.model.SshKsMode
import com.justnpcx.starveil.core.model.SshProxyContract
import com.justnpcx.starveil.core.model.SshProxyState
import com.justnpcx.starveil.feature.ssh.connect.DirectDialer
import com.justnpcx.starveil.feature.ssh.connect.JumpReason
import com.justnpcx.starveil.feature.ssh.connect.ManualPasswordReason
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private class JumpCipher : SecretCipher {
    override fun wrap(plain: ByteArray): ByteArray = plain
    override fun unwrap(blob: ByteArray): ByteArray = blob
}

private class JumpProxy : SshProxyContract {
    override val proxyState = MutableStateFlow(SshProxyState.Stopped)
    override val ksMode = MutableStateFlow(SshKsMode.Off)
    override fun nodes(): List<NodeRef> = emptyList()
    override suspend fun requestStartProxy(): Boolean = false
    override fun protectSocket(socket: Socket): Boolean = true
}

private class JumpDial : SshDialContract {
    override fun sshInEndpoint(): SshInEndpoint? = null
}

private class JumpPlatform : SshSessionPlatform {
    override fun startForegroundService() = Unit
    override suspend fun awaitNetworkAvailable() = Unit
}

private class JumpRefusingSocket : Socket() {
    override fun setTcpNoDelay(on: Boolean) = Unit
    override fun connect(endpoint: SocketAddress?, timeout: Int) {
        throw IOException("refused")
    }
    override fun close() = Unit
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = android.app.Application::class)
class SshConnectionManagerJumpTest {

    private lateinit var db: SshDatabase
    private lateinit var store: SshStore
    private lateinit var proxy: JumpProxy
    private lateinit var platform: JumpPlatform
    private val dialAttempts = AtomicInteger(0)
    private val managers = mutableListOf<SshConnectionManager>()

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, SshDatabase::class.java)
            .addCallback(SshDatabase.seedCallback("TestPhone", { 1_000L }))
            .allowMainThreadQueries()
            .build()
        store = SshStore(db, JumpCipher(), clock = { 5_000L })
        proxy = JumpProxy()
        platform = JumpPlatform()
        dialAttempts.set(0)
    }

    @After
    fun tearDown() {
        managers.forEach { runCatching { it.shutdownForTest() } }
        managers.clear()
        db.close()
    }

    private fun manager(): SshConnectionManager {
        val m = SshConnectionManager(store, proxy, JumpDial(), platform, SshInSession())
        managers += m
        m.delayFn = { delay(it) }
        val direct = DirectDialer(
            resolver = { listOf(InetAddress.getByName("192.0.2.5")) },
            socketFactory = {
                dialAttempts.incrementAndGet()
                JumpRefusingSocket()
            },
        )
        m.dialer = SshSocketDialer(Socks5hDialer(), direct)
        return m
    }

    private suspend fun saveHost(
        name: String,
        address: String = "10.0.0.$name",
        jumpHostUuid: String? = null,
        jumpChainJson: String? = null,
        intent: Boolean = true,
        newPassword: String = if (intent) "pw" else "",
    ): String = store.saveHost(
        HostSaveRequest(
            name = name,
            address = address,
            port = 22,
            username = "u",
            authMethod = "password",
            passwordSaveIntent = intent,
            newPassword = newPassword,
            jumpHostUuid = jumpHostUuid,
            jumpChainJson = jumpChainJson,
        ),
    ).uuid

    private suspend fun awaitFailed(m: SshConnectionManager, uuid: String): SessionUi =
        withTimeout(10_000) {
            m.sessions.first { list -> list.any { it.uuid == uuid && it.phase == SessionPhase.FAILED } }
                .single { it.uuid == uuid }
        }

    @Test
    fun `deleted jump host blocks before dial with edit guidance`() = runBlocking {
        val jump = saveHost("jumpbox")
        val target = saveHost("target", jumpHostUuid = jump)
        store.deleteHost(jump)
        val m = manager()
        val uuid = m.connect(target).getOrThrow()
        val ui = awaitFailed(m, uuid)
        assertTrue(ui.permanent)
        val err = ui.error as SessionError.JumpBlocked
        assertEquals(JumpReason.MISSING, err.reason)
        assertEquals(1, err.hopIndex)
        assertEquals(jump, err.missingUuid)
        assertEquals(0, dialAttempts.get())
        assertEquals("retained_disconnected", store.session(uuid)!!.state)
    }

    @Test
    fun `cycle and over three hops block before dial`() = runBlocking {
        val a = saveHost("a")
        val b = saveHost("b")
        val target = saveHost("target", jumpHostUuid = a)
        // Force a <-> b cycle directly (save validation rejects it).
        db.hostDao().update(db.hostDao().getByUuid(a)!!.copy(jumpHostUuid = b))
        db.hostDao().update(db.hostDao().getByUuid(b)!!.copy(jumpHostUuid = a))
        val m = manager()
        val uuid = m.connect(target).getOrThrow()
        val ui = awaitFailed(m, uuid)
        val err = ui.error as SessionError.JumpBlocked
        assertEquals(JumpReason.CYCLE, err.reason)
        assertEquals(0, dialAttempts.get())

        // Over three hops (4 total) cannot be saved; inject the raw columns.
        val c = saveHost("c")
        val d = saveHost("d")
        val e = saveHost("e")
        db.hostDao().update(
            db.hostDao().getByUuid(e)!!.copy(
                jumpHostUuid = a,
                jumpChainJson = "[\"$b\",\"$c\",\"$d\"]",
            ),
        )
        val m2 = manager()
        val uuid2 = m2.connect(e).getOrThrow()
        val ui2 = awaitFailed(m2, uuid2)
        assertEquals(JumpReason.TOO_LONG, (ui2.error as SessionError.JumpBlocked).reason)
        assertEquals(0, dialAttempts.get())
    }

    @Test
    fun `jump host auth dialog names hop one and cancel aborts with zero dial`() = runBlocking {
        val jump = saveHost("jumpbox", intent = false)
        val target = saveHost("target", jumpHostUuid = jump)
        val m = manager()
        val uuid = m.connect(target).getOrThrow()
        withTimeout(10_000) { m.interactions.first { it[uuid]?.visible == true } }
        val req = m.interactions.value[uuid]!!.request as InteractionRequest.ManualPassword
        assertEquals(1, req.hopIndex)
        assertEquals("jumpbox", req.hopName)
        assertEquals(ManualPasswordReason.NONE, req.reason)
        assertEquals(0, dialAttempts.get())
        m.resolveInteraction(uuid, InteractionResponse.Cancelled)
        withTimeout(10_000) { m.sessions.first { it.none { s -> s.uuid == uuid } } }
        assertEquals(0, dialAttempts.get())
    }

    @Test
    fun `hop failure is localized to hop index name and step with zero dial`() = runBlocking {
        val jump = saveHost("jumpbox")
        val target = saveHost("target", jumpHostUuid = jump)
        // Break the first hop address after saving so preflight normalisation fails.
        db.hostDao().update(db.hostDao().getByUuid(jump)!!.copy(address = "exa mple.com"))
        val m = manager()
        val uuid = m.connect(target).getOrThrow()
        val ui = awaitFailed(m, uuid)
        val err = ui.error as SessionError.HopFailure
        assertEquals(1, err.hopIndex)
        assertEquals("jumpbox", err.hopName)
        assertEquals(ConnectStep.PREFLIGHT, err.step)
        assertTrue(err.cause is SessionError.AddressInvalid)
        assertEquals(0, dialAttempts.get())
    }
}
