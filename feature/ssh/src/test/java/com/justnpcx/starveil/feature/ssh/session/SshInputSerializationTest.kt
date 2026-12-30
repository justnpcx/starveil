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
import com.justnpcx.starveil.feature.ssh.crypto.SecretCipher
import com.justnpcx.starveil.feature.ssh.data.SshDatabase
import com.justnpcx.starveil.feature.ssh.data.SshStore
import java.net.Socket
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.connectbot.sshlib.SessionExit
import org.connectbot.sshlib.SshSession
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private class SerCipher : SecretCipher {
    override fun wrap(plain: ByteArray): ByteArray = plain
    override fun unwrap(blob: ByteArray): ByteArray = blob
}

private class SerProxy : SshProxyContract {
    override val proxyState = MutableStateFlow(SshProxyState.Stopped)
    override val ksMode = MutableStateFlow(SshKsMode.Off)
    override fun nodes(): List<NodeRef> = emptyList()
    override suspend fun requestStartProxy(): Boolean = false
    override fun protectSocket(socket: Socket): Boolean = true
}

private class SerDial : SshDialContract {
    override fun sshInEndpoint(): SshInEndpoint? = null
}

private class SerPlatform : SshSessionPlatform {
    override fun startForegroundService() = Unit
    override suspend fun awaitNetworkAvailable() = Unit
}

/**
 * Fake shell channel whose [write] blocks on [gate] so concurrent senders
 * overlap deterministically and record their order.
 */
private class GatedSession : SshSession {
    val writes: MutableList<ByteArray> = Collections.synchronizedList(mutableListOf())
    private val active = AtomicInteger(0)
    val maxActive = AtomicInteger(0)
    @Volatile
    var gate: CompletableDeferred<Unit>? = null

    override suspend fun write(data: ByteArray) {
        val now = active.incrementAndGet()
        maxActive.updateAndGet { maxOf(it, now) }
        writes += data.copyOf()
        gate?.await()
        active.decrementAndGet()
    }

    private val closed = Channel<ByteArray>().also { it.close() }
    override val localChannelNumber: Int = 1
    override val remoteChannelNumber: Int = 1
    override val isOpen: Boolean = true
    override val stdout: ReceiveChannel<ByteArray> = closed
    override val stderr: ReceiveChannel<ByteArray> = closed
    override val exitInfo: Deferred<SessionExit> = CompletableDeferred()
    override suspend fun requestPty(
        terminalType: String,
        widthChars: Int,
        heightRows: Int,
        widthPixels: Int,
        heightPixels: Int,
        terminalModes: ByteArray,
    ): Boolean = true
    override suspend fun resizeTerminal(
        widthChars: Int,
        heightRows: Int,
        widthPixels: Int,
        heightPixels: Int,
    ): Boolean = true
    override suspend fun requestShell(): Boolean = true
    override suspend fun requestExec(command: String): Boolean = true
    override suspend fun requestSubsystem(name: String): Boolean = true
    override suspend fun read(): ByteArray? = null
    override suspend fun readExtended(): Pair<Int, ByteArray>? = null
    override suspend fun sendEof() = Unit
    override fun close() = Unit
}

/**
 * B-1 regression: per-session input writes must be serialized and stay in order.
 * SessionChannel.write() is not safe for concurrent callers, and IME commits
 * arrive as separate small writes per code point (e.g. "你" then "好").
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = android.app.Application::class)
class SshInputSerializationTest {

    private lateinit var db: SshDatabase
    private lateinit var manager: SshConnectionManager

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, SshDatabase::class.java)
            .addCallback(SshDatabase.seedCallback("TestPhone", { 1_000L }))
            .allowMainThreadQueries()
            .build()
        val store = SshStore(db, SerCipher(), clock = { 5_000L })
        manager = SshConnectionManager(store, SerProxy(), SerDial(), SerPlatform())
        manager.clock = { 0L }
    }

    @After
    fun tearDown() {
        runCatching { manager.shutdownForTest() }
        db.close()
    }

    @Test
    fun `concurrent sendInput calls are serialized and keep their order and bytes`() = runBlocking {
        val session = GatedSession()
        manager.attachChannelForTest("s1", session)
        val gate = CompletableDeferred<Unit>()
        session.gate = gate

        val payloads = listOf(
            "你".toByteArray(Charsets.UTF_8),
            "好".toByteArray(Charsets.UTF_8),
            "\uD83D\uDE00".toByteArray(Charsets.UTF_8),
        )
        // launch in runBlocking's single-threaded context: each sender starts
        // in call order and suspends inside write() or on the input lock.
        val jobs = payloads.map { bytes -> launch { manager.sendInput("s1", bytes) } }

        withTimeout(2_000) {
            while (session.writes.isEmpty()) delay(1)
        }
        // Give the remaining senders time to enter (or queue behind) write().
        delay(100)
        assertEquals("only one channel write may be in flight", 1, session.maxActive.get())

        gate.complete(Unit)
        jobs.forEach { it.join() }

        assertEquals("every write must run exactly once", payloads.size, session.writes.size)
        payloads.forEachIndexed { i, expected ->
            assertArrayEquals("write #$i bytes", expected, session.writes[i])
        }
        assertEquals("writes must never overlap", 1, session.maxActive.get())
        assertTrue(session.writes.isNotEmpty())
    }

    @Test
    fun `sendInput ignores empty payloads`() = runBlocking {
        val session = GatedSession()
        manager.attachChannelForTest("s2", session)
        manager.sendInput("s2", ByteArray(0))
        assertTrue(session.writes.isEmpty())
    }
}
