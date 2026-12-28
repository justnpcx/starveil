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
import com.justnpcx.starveil.feature.ssh.connect.Socks5hDialer
import com.justnpcx.starveil.feature.ssh.connect.SshSocketDialer
import com.justnpcx.starveil.feature.ssh.crypto.EnvelopeKeyMaterialCipher
import com.justnpcx.starveil.feature.ssh.crypto.InMemoryKeystoreAesGcm
import com.justnpcx.starveil.feature.ssh.crypto.JcaKeyAuthCipher
import com.justnpcx.starveil.feature.ssh.crypto.SecretCipher
import com.justnpcx.starveil.feature.ssh.crypto.SshKeyParser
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private class GateCipher : SecretCipher {
    override fun wrap(plain: ByteArray): ByteArray = plain
    override fun unwrap(blob: ByteArray): ByteArray = blob
}

private class GateProxy : SshProxyContract {
    override val proxyState = MutableStateFlow(SshProxyState.Stopped)
    override val ksMode = MutableStateFlow(SshKsMode.Off)
    override fun nodes(): List<NodeRef> = emptyList()
    override suspend fun requestStartProxy(): Boolean = false
    override fun protectSocket(socket: Socket): Boolean = true
}

private class GateDial : SshDialContract {
    override fun sshInEndpoint(): SshInEndpoint? = null
}

private class GatePlatform : SshSessionPlatform {
    override fun startForegroundService() = Unit
    override suspend fun awaitNetworkAvailable() = Unit
}

private class GateRefusingSocket : Socket() {
    override fun setTcpNoDelay(on: Boolean) = Unit
    override fun connect(endpoint: SocketAddress?, timeout: Int) {
        throw IOException("refused")
    }
    override fun close() = Unit
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = android.app.Application::class)
class SshConnectionManagerAuthGateTest {

    private lateinit var db: SshDatabase
    private lateinit var store: SshStore
    private lateinit var keystore: InMemoryKeystoreAesGcm
    private val dialAttempts = AtomicInteger(0)
    private val managers = mutableListOf<SshConnectionManager>()

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, SshDatabase::class.java)
            .addCallback(SshDatabase.seedCallback("TestPhone", { 1_000L }))
            .allowMainThreadQueries()
            .build()
        keystore = InMemoryKeystoreAesGcm()
        store = SshStore(
            db,
            GateCipher(),
            clock = { 100_000L },
            keyCipher = EnvelopeKeyMaterialCipher(keystore),
        )
        dialAttempts.set(0)
    }

    @After
    fun tearDown() {
        managers.forEach { runCatching { it.shutdownForTest() } }
        managers.clear()
        db.close()
    }

    private fun manager(): SshConnectionManager {
        val m = SshConnectionManager(store, GateProxy(), GateDial(), GatePlatform())
        managers += m
        m.clock = { 100_000L }
        m.jitter = { 0.5 }
        m.delayFn = { delay(it) }
        val direct = DirectDialer(
            resolver = { listOf(InetAddress.getByName("192.0.2.5")) },
            socketFactory = {
                dialAttempts.incrementAndGet()
                GateRefusingSocket()
            },
        )
        m.dialer = SshSocketDialer(Socks5hDialer(), direct)
        return m
    }

    private suspend fun awaitVisible(m: SshConnectionManager, uuid: String): InteractionRequest {
        withTimeout(10_000) { m.interactions.first { it[uuid]?.visible == true } }
        return m.interactions.value.getValue(uuid).request
    }

    private suspend fun seedAuthKey(): Pair<String, String> {
        val keyUuid = store.createKey("locked-key")
        val key = store.key(keyUuid)!!
        val cipher = store.newKeyAuthCipher(key, encrypt = true)!!
        store.setRequireAuthEachConnect(keyUuid, true, JcaKeyAuthCipher(cipher, encrypt = true))
        val host = store.saveHost(
            HostSaveRequest(
                name = "Box",
                address = "example.com",
                port = 22,
                username = "u",
                route = "direct",
                authMethod = "key",
                keyUuid = keyUuid,
                passwordSaveIntent = false,
                newPassword = "",
            ),
        ).uuid
        return keyUuid to host
    }

    @Test
    fun `per-connection auth key asks biometric before dial and cancel aborts`() = runBlocking {
        val (keyUuid, host) = seedAuthKey()
        val m = manager()
        val uuid = m.connect(host).getOrThrow()
        val req = awaitVisible(m, uuid)
        assertTrue("expected key biometric gate, got $req", req is InteractionRequest.KeyBiometric)
        assertEquals(keyUuid, store.key(keyUuid)?.uuid)
        assertEquals(0, dialAttempts.get())
        m.resolveInteraction(uuid, InteractionResponse.Cancelled)
        withTimeout(10_000) { m.sessions.first { list -> list.none { it.uuid == uuid } } }
        assertNull(store.session(uuid))
        assertEquals(0, dialAttempts.get())
    }

    @Test
    fun `biometric unlock proceeds to decrypt and dial`() = runBlocking {
        val (_, host) = seedAuthKey()
        val m = manager()
        val uuid = m.connect(host).getOrThrow()
        val req = awaitVisible(m, uuid)
        assertTrue(req is InteractionRequest.KeyBiometric)
        m.resolveInteraction(uuid, InteractionResponse.BiometricUnlocked)
        withTimeout(10_000) { m.sessions.first { list -> list.any { it.uuid == uuid && it.phase == SessionPhase.FAILED } } }
        assertEquals(1, dialAttempts.get())
    }

    @Test
    fun `unencrypted generated key without auth gate dials directly`() = runBlocking {
        val keyUuid = store.createKey("plain-key")
        val host = store.saveHost(
            HostSaveRequest(
                name = "Box",
                address = "example.com",
                port = 22,
                username = "u",
                route = "direct",
                authMethod = "key",
                keyUuid = keyUuid,
                passwordSaveIntent = false,
                newPassword = "",
            ),
        ).uuid
        val m = manager()
        val uuid = m.connect(host).getOrThrow()
        withTimeout(10_000) { m.sessions.first { list -> list.any { it.uuid == uuid && it.phase == SessionPhase.FAILED } } }
        assertEquals(1, dialAttempts.get())
        val parsed = SshKeyParser.decodeKeyPair(
            store.decryptPrivateKeyPem(store.key(keyUuid)!!)!!.toByteArray(),
            null,
        )
        assertTrue(parsed.public.encoded.isNotEmpty())
    }
}
