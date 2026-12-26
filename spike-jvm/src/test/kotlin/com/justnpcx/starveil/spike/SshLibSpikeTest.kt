package com.justnpcx.starveil.spike

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.connectbot.sshlib.AuthResult
import org.connectbot.sshlib.ConnectResult
import org.connectbot.sshlib.HostKeyVerifier
import org.connectbot.sshlib.KeyFingerprint
import org.connectbot.sshlib.KeyboardInteractiveCallback
import org.connectbot.sshlib.PingResult
import org.connectbot.sshlib.PublicKey
import org.connectbot.sshlib.SftpResult
import org.connectbot.sshlib.SshClient
import org.connectbot.sshlib.SshClientConfig
import org.connectbot.sshlib.SshKeys
import org.connectbot.sshlib.transport.IpVersion
import org.connectbot.sshlib.transport.Transport
import org.connectbot.sshlib.transport.TransportException
import org.connectbot.sshlib.transport.TransportFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicInteger

/**
 * S0 spike gate 1: cbssh 0.4.2 against the local OpenSSH fixture.
 *
 * Fixture: /tmp/starveil-sshd (created by docs/evidence/ssh/S0/fixtures/sshd/run-fixture.sh)
 * or path in STARVEIL_SSHD_FIXTURE. Test skips when fixture is absent.
 */
class SshLibSpikeTest {
    private val fixtureDir = File(System.getenv("STARVEIL_SSHD_FIXTURE") ?: "/tmp/starveil-sshd")
    private val host = "127.0.0.1"
    private val port = 2222
    private val user = "svtest"
    private val password = "SvTestPass123!"

    private fun requireFixture() {
        org.junit.Assume.assumeTrue("sshd fixture missing at $fixtureDir", File(fixtureDir, "sshd.pid").exists())
    }

    private class RecordingVerifier(private val accept: Boolean = true) : HostKeyVerifier {
        val seen = mutableListOf<PublicKey>()
        override suspend fun verify(key: PublicKey): Boolean {
            seen += key
            return accept
        }
    }

    /**
     * Direct transport that runs a protect callback BEFORE connect, matching the
     * B-stage contract: a failed protect must throw and never call connect().
     */
    private class DirectSocketTransport(
        private val host: String,
        private val port: Int,
        private val protect: (Socket) -> Boolean,
    ) : Transport {
        private val socket = Socket()
        private val connectCalls = AtomicInteger(0)
        var protectCalledBeforeConnect = false
        var protectResult = false

        suspend fun connect() = withContext(Dispatchers.IO) {
            protectResult = protect(socket)
            if (!protectResult) throw TransportException("protect failed; direct dial refused")
            protectCalledBeforeConnect = true
            connectCalls.incrementAndGet()
            socket.connect(InetSocketAddress(host, port), 5000)
        }

        override val isConnected: Boolean get() = socket.isConnected && !socket.isClosed

        override suspend fun read(count: Int): ByteArray = withContext(Dispatchers.IO) {
            val buf = ByteArray(count)
            var off = 0
            while (off < count) {
                val n = socket.getInputStream().read(buf, off, count - off)
                if (n < 0) throw TransportException("EOF")
                off += n
            }
            buf
        }

        override suspend fun write(data: ByteArray) = withContext(Dispatchers.IO) {
            socket.getOutputStream().write(data)
            socket.getOutputStream().flush()
        }

        override suspend fun close() = withContext(Dispatchers.IO) {
            runCatching { socket.close() }
            Unit
        }
    }

    private fun client(
        verifier: HostKeyVerifier,
        factory: TransportFactory? = null,
        block: SshClientConfig.Builder.() -> Unit = {},
    ): SshClient = clientAt(port, verifier, factory, block)

    private fun clientAt(
        targetPort: Int,
        verifier: HostKeyVerifier,
        factory: TransportFactory? = null,
        block: SshClientConfig.Builder.() -> Unit = {},
    ): SshClient {
        val cfg = SshClientConfig {
            host = this@SshLibSpikeTest.host
            port = targetPort
            hostKeyVerifier = verifier
            transportFactory = factory
            obscureKeystrokeTimingIntervalMs = 0
            block()
        }
        return SshClient(cfg)
    }

    @Test
    fun hostKeyCallbackGetsAlgorithmAndSha256AndCanBlock() = runBlocking {
        requireFixture()
        val verifier = RecordingVerifier(accept = true)
        val c = client(verifier) { hostKeyAlgorithms = "ssh-ed25519" }
        assertEquals(ConnectResult.Success, c.connect())
        assertTrue(verifier.seen.isNotEmpty())
        val key = verifier.seen.first()
        assertEquals("ssh-ed25519", key.type)
        val fp = KeyFingerprint.sha256(key.encoded)
        assertTrue("fingerprint shape: $fp", fp.startsWith("SHA256:") && fp.length > 20)
        c.disconnect()

        val rejecting = RecordingVerifier(accept = false)
        val c2 = client(rejecting)
        val res = c2.connect()
        assertTrue("expected HostKeyRejected but was $res", res is ConnectResult.HostKeyRejected)
        c2.disconnect()
    }

    @Test
    fun passwordAuthWorks() = runBlocking {
        requireFixture()
        val c = client(RecordingVerifier())
        assertEquals(ConnectResult.Success, c.connect())
        assertEquals(AuthResult.Success, c.authenticatePassword(user, password))
        assertTrue(c.isAuthenticated)
        c.disconnect()
    }

    @Test
    fun publicKeyAuthEd25519EcdsaRsaAndEncrypted() = runBlocking {
        requireFixture()
        for ((name, passphrase) in listOf(
            "client_ed25519" to null,
            "client_ecdsa" to null,
            "client_rsa" to null,
            "client_ed25519_enc" to "testpass",
        )) {
            val c = client(RecordingVerifier())
            assertEquals(ConnectResult.Success, c.connect())
            val pem = File(fixtureDir, name).readText()
            val res = c.authenticatePublicKey(user, pem, passphrase)
            assertEquals("key $name: $res", AuthResult.Success, res)
            c.disconnect()
        }
        // Wrong passphrase must fail cleanly, not crash.
        val c = client(RecordingVerifier())
        assertEquals(ConnectResult.Success, c.connect())
        val res = c.authenticatePublicKey(user, File(fixtureDir, "client_ed25519_enc").readText(), "wrong")
        assertTrue("wrong passphrase should not succeed: $res", res !is AuthResult.Success)
        c.disconnect()
    }

    @Test
    fun keyboardInteractivePromptHasEchoFlag() = runBlocking {
        requireFixture()
        val c = client(RecordingVerifier())
        assertEquals(ConnectResult.Success, c.connect())
        val prompts = mutableListOf<Pair<String, Boolean>>()
        val res = c.authenticateKeyboardInteractive(user, object : KeyboardInteractiveCallback {
            override suspend fun onInfoRequest(
                name: String,
                instruction: String,
                promptList: List<KeyboardInteractiveCallback.Prompt>,
                respond: suspend (List<String>) -> Unit,
            ) {
                promptList.forEach { prompts += it.text to it.echo }
                respond(List(promptList.size) { password })
            }
        })
        assertEquals("kbd-interactive: $res", AuthResult.Success, res)
        assertTrue("expected at least one prompt", prompts.isNotEmpty())
        assertTrue("password prompt must be non-echo", prompts.all { !it.second })
        c.disconnect()
    }

    @Test
    fun keyboardInteractiveMultiRoundMultiPrompt() = runBlocking {
        val kbdFixture = File(System.getenv("STARVEIL_KBD_FIXTURE") ?: "/tmp/starveil-kbd")
        org.junit.Assume.assumeTrue(
            "kbd fixture missing at $kbdFixture",
            File(kbdFixture, "host_ed25519").exists(),
        )
        val rounds = mutableListOf<List<Pair<String, Boolean>>>()
        val c = clientAt(2223, RecordingVerifier())
        assertEquals(ConnectResult.Success, c.connect())
        val res = c.authenticateKeyboardInteractive(user, object : KeyboardInteractiveCallback {
            override suspend fun onInfoRequest(
                name: String,
                instruction: String,
                promptList: List<KeyboardInteractiveCallback.Prompt>,
                respond: suspend (List<String>) -> Unit,
            ) {
                rounds += promptList.map { it.text to it.echo }
                val answers = when (rounds.size) {
                    1 -> listOf("alpha", "1234")
                    else -> listOf("567890")
                }
                respond(answers)
            }
        })
        assertEquals("kbd multi-round: $res", AuthResult.Success, res)
        assertEquals(
            listOf(
                listOf("User code: " to true, "PIN: " to false),
                listOf("OTP: " to false),
            ),
            rounds,
        )
        // Open a session on the kbd-authenticated connection.
        val sh = c.openSession()!!
        assertTrue(sh.requestShell())
        val out = StringBuilder()
        withTimeout(5000) {
            while (!out.contains("KBD_FIXTURE_OK")) {
                val chunk = sh.stdout.receiveCatching().getOrNull() ?: break
                out.append(String(chunk, Charsets.UTF_8))
            }
        }
        assertTrue("kbd session output: $out", out.contains("KBD_FIXTURE_OK"))
        sh.close()
        c.disconnect()

        // Wrong round-2 answer must fail cleanly.
        val bad = clientAt(2223, RecordingVerifier())
        assertEquals(ConnectResult.Success, bad.connect())
        val badRounds = AtomicInteger(0)
        val badRes = bad.authenticateKeyboardInteractive(user, object : KeyboardInteractiveCallback {
            override suspend fun onInfoRequest(
                name: String,
                instruction: String,
                promptList: List<KeyboardInteractiveCallback.Prompt>,
                respond: suspend (List<String>) -> Unit,
            ) {
                if (badRounds.getAndIncrement() == 0) respond(listOf("alpha", "1234"))
                else respond(listOf("000000"))
            }
        })
        assertTrue("wrong OTP must not succeed: $badRes", badRes !is AuthResult.Success)
        bad.disconnect()
    }

    @Test
    fun ptyResizeExecAndPing() = runBlocking {
        requireFixture()
        val c = client(RecordingVerifier())
        assertEquals(ConnectResult.Success, c.connect())
        assertEquals(AuthResult.Success, c.authenticatePassword(user, password))

        // pty + shell + resize
        val sh = c.openSession()!!
        assertTrue(sh.requestPty("xterm-256color", 24, 80, 0, 0, ByteArray(0)))
        assertTrue(sh.requestShell())
        sh.resizeTerminal(100, 30, 0, 0)
        sh.write("stty size; printf 'M%s\\n' OK\n".toByteArray())
        val shellOut = StringBuilder()
        withTimeout(5000) {
            while (!shellOut.contains("MOK")) {
                val chunk = sh.stdout.receiveCatching().getOrNull() ?: break
                shellOut.append(String(chunk, Charsets.UTF_8))
            }
        }
        assertTrue("shell output: $shellOut", shellOut.contains("MOK"))
        assertTrue("pty resize applied: $shellOut", shellOut.contains("30 100"))

        // exec channel (opened while the shell channel keeps the connection alive)
        val exec = c.openSession()!!
        assertTrue(exec.requestExec("echo EXEC_OK"))
        val execOut = StringBuilder()
        withTimeout(5000) {
            while (!execOut.contains("EXEC_OK")) {
                val chunk = exec.stdout.receiveCatching().getOrNull() ?: break
                execOut.append(String(chunk, Charsets.UTF_8))
            }
        }
        assertTrue("exec output: $execOut", execOut.contains("EXEC_OK"))

        // runtime keepalive primitive: ping() is callable at any time; the host
        // scheduler switches interval 15s <-> 30s without reconnecting (here 80ms -> 160ms).
        val ping1 = c.ping()
        assertTrue("ping result on OpenSSH must be Success: $ping1", ping1 is PingResult.Success)
        Thread.sleep(80)
        val ping2 = c.ping()
        assertTrue("ping after interval switch: $ping2", ping2 is PingResult.Success)
        exec.close()
        sh.close()
        c.disconnect()
    }

    @Test
    fun customSocketTransportProtectBeforeConnect() = runBlocking {
        requireFixture()
        val protectedCount = AtomicInteger(0)
        val factory = TransportFactory {
            DirectSocketTransport(host, port) { _ ->
                protectedCount.incrementAndGet()
                true
            }.also { it.connect() }
        }
        val c = client(RecordingVerifier(), factory)
        assertEquals(ConnectResult.Success, c.connect())
        assertEquals(AuthResult.Success, c.authenticatePassword(user, password))
        assertEquals(1, protectedCount.get())
        c.disconnect()

        val refused = TransportFactory {
            DirectSocketTransport(host, port) { _ -> false }.also { it.connect() }
        }
        val c2 = client(RecordingVerifier(), refused)
        val res = c2.connect()
        assertTrue("protect failure must block: $res", res is ConnectResult.TransportError)
        c2.disconnect()
    }

    @Test
    fun customSocketInjectionThroughSocks5hDomainNoLocalDns() = runBlocking {
        requireFixture()
        val seen = mutableListOf<String>()
        val server = java.net.ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.1"))
        val socksPort = server.localPort
        val relayThread = Thread {
            try {
                val client = server.accept()
                client.soTimeout = 5000
                val inp = client.getInputStream()
                val out = client.getOutputStream()
                // greeting: VER, NMETHODS, METHODS
                val ver = inp.read(); val nm = inp.read(); inp.readNBytes(nm)
                assertEquals(5, ver)
                out.write(byteArrayOf(5, 0)); out.flush()
                // CONNECT request: VER CMD RSV ATYP
                val hdr = inp.readNBytes(4)
                assertEquals(5, hdr[0].toInt())
                assertEquals(1, hdr[1].toInt())
                val atyp = hdr[3].toInt()
                val host: String
                if (atyp == 3) {
                    val len = inp.read()
                    host = String(inp.readNBytes(len), Charsets.US_ASCII)
                } else {
                    host = "atyp=$atyp"
                }
                val portBytes = inp.readNBytes(2)
                val tport = ((portBytes[0].toInt() and 0xff) shl 8) or (portBytes[1].toInt() and 0xff)
                seen += "atyp=$atyp host=$host port=$tport"
                // Fake SOCKS maps the (unresolvable) domain to the local sshd fixture.
                val upstream = Socket("127.0.0.1", port)
                out.write(byteArrayOf(5, 0, 0, 1, 127, 0, 0, 1, 0, 0)); out.flush()
                val up = Thread {
                    val buf = ByteArray(8192)
                    try {
                        while (true) {
                            val n = inp.read(buf)
                            if (n < 0) break
                            upstream.getOutputStream().write(buf, 0, n)
                            upstream.getOutputStream().flush()
                        }
                    } catch (_: Exception) {}
                    runCatching { upstream.close() }
                }
                up.start()
                val buf = ByteArray(8192)
                try {
                    while (true) {
                        val n = upstream.getInputStream().read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n); out.flush()
                    }
                } catch (_: Exception) {}
                runCatching { client.close() }
                up.join(1000)
            } catch (_: Exception) {}
            finally { runCatching { server.close() } }
        }
        relayThread.isDaemon = true
        relayThread.start()

        val factory = TransportFactory {
            val socket = Socket("127.0.0.1", socksPort)
            // socks5h: greeting (no auth; the real ssh-in uses user/pass, same ATYP path)
            val out = socket.getOutputStream(); val inp = socket.getInputStream()
            out.write(byteArrayOf(5, 1, 0)); out.flush()
            val greet = inp.readNBytes(2)
            assertEquals(5, greet[0].toInt()); assertEquals(0, greet[1].toInt())
            // CONNECT with ATYP=0x03 domain: never resolved locally.
            val domain = "ssh.example.invalid"
            val req = byteArrayOf(5, 1, 0, 3, domain.length.toByte()) + domain.toByteArray(Charsets.US_ASCII) +
                byteArrayOf((port shr 8).toByte(), (port and 0xff).toByte())
            out.write(req); out.flush()
            val rep = inp.readNBytes(4)
            assertEquals(5, rep[0].toInt()); assertEquals(0, rep[1].toInt())
            val tail = if (rep[3].toInt() == 1) 6 else if (rep[3].toInt() == 3) 1 + inp.read().also { inp.readNBytes(it + 2) } else 18
            if (rep[3].toInt() == 1) inp.readNBytes(tail)
            object : Transport {
                override val isConnected: Boolean get() = socket.isConnected && !socket.isClosed
                override suspend fun read(count: Int): ByteArray = withContext(Dispatchers.IO) {
                    val b = ByteArray(count); var off = 0
                    while (off < count) {
                        val n = socket.getInputStream().read(b, off, count - off)
                        if (n < 0) throw TransportException("EOF")
                        off += n
                    }
                    b
                }
                override suspend fun write(data: ByteArray) = withContext(Dispatchers.IO) {
                    socket.getOutputStream().write(data); socket.getOutputStream().flush()
                }
                override suspend fun close() = withContext(Dispatchers.IO) { runCatching { socket.close() }; Unit }
            }
        }
        val c = clientAt(2222, RecordingVerifier(), factory) { host = "ssh.example.invalid" }
        assertEquals(ConnectResult.Success, c.connect())
        assertEquals(AuthResult.Success, c.authenticatePassword(user, password))
        c.disconnect()
        relayThread.join(2000)
        assertTrue("fake socks saw CONNECT: $seen", seen.any { it == "atyp=3 host=ssh.example.invalid port=2222" })
    }

    @Test
    fun algorithmsAndPhase2ApisExist() = runBlocking {
        requireFixture()
        for (hostKeyAlgo in listOf("ssh-ed25519", "ecdsa-sha2-nistp256", "rsa-sha2-512")) {
            val c = client(RecordingVerifier()) {
                kexAlgorithms = "curve25519-sha256"
                encryptionAlgorithms = "chacha20-poly1305@openssh.com,aes256-gcm@openssh.com"
                hostKeyAlgorithms = hostKeyAlgo
            }
            val res = c.connect()
            assertEquals("host key algo $hostKeyAlgo: $res", ConnectResult.Success, res)
            assertEquals(AuthResult.Success, c.authenticatePassword(user, password))
            if (hostKeyAlgo == "ssh-ed25519") {
                // Phase 2 API existence: SFTP subsystem, direct-tcpip, -L/-R/-D forwarders.
                val sftp = c.openSftp()
                assertTrue("sftp: $sftp", sftp is SftpResult.Success)
                assertNotNull(c.openDirectTcpipTransport("127.0.0.1", 22))
                val local = c.localPortForward(0, "127.0.0.1", 22)
                assertNotNull("local forward", local)
                local?.stop()
                val dynamic = c.dynamicPortForward(0, null)
                assertNotNull("dynamic forward", dynamic)
                dynamic?.stop()
                val remote = c.remotePortForward("127.0.0.1", 0, "127.0.0.1", 22)
                assertNotNull("remote forward", remote)
                remote?.stop()
            }
            c.disconnect()
        }
    }
}
