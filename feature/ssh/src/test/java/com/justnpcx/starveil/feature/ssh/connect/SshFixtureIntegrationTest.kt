package com.justnpcx.starveil.feature.ssh.connect

import java.io.File
import java.net.InetAddress
import java.net.Socket
import kotlinx.coroutines.runBlocking
import org.connectbot.sshlib.AuthResult
import org.connectbot.sshlib.ConnectResult
import org.connectbot.sshlib.HostKeyVerifier
import org.connectbot.sshlib.SshClient
import org.connectbot.sshlib.SshClientConfig
import org.connectbot.sshlib.SshKeys
import org.connectbot.sshlib.transport.TransportFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.robolectric.annotation.Config

/**
 * [B-5] real-fixture connectivity tests against the local OpenSSH (2222) and
 * keyboard-interactive (2223) fixtures from S0. These run locally when the
 * fixtures are listening and are skipped in CI where they do not exist.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = android.app.Application::class)
class SshFixtureIntegrationTest {

    private val sshdDir = File("/tmp/starveil-sshd")
    private val kbdDir = File("/tmp/starveil-kbd")

    private fun portOpen(port: Int): Boolean = runCatching {
        Socket().use { it.connect(java.net.InetSocketAddress(InetAddress.getLoopbackAddress(), port), 300) }
        true
    }.getOrDefault(false)

    private fun requireSshd() {
        assumeTrue("sshd fixture dir missing", sshdDir.isDirectory)
        assumeTrue("sshd fixture not listening on 2222", portOpen(2222))
    }

    private fun connect(
        port: Int,
        hostKeyAlgorithms: String = SshAlgorithms.HOST_KEY_ALGORITHMS,
        onHostKey: (org.connectbot.sshlib.PublicKey) -> Unit = {},
    ): Pair<SshClient, ConnectResult> {
        val socket = Socket()
        socket.tcpNoDelay = true
        socket.connect(java.net.InetSocketAddress(InetAddress.getLoopbackAddress(), port), 5000)
        val transport = SocketTransport(socket)
        val client = SshClient(
            SshClientConfig {
                host = "127.0.0.1"
                this.port = port
                hostKeyVerifier = object : HostKeyVerifier {
                    override suspend fun verify(key: org.connectbot.sshlib.PublicKey): Boolean {
                        onHostKey(key)
                        return true
                    }
                }
                transportFactory = TransportFactory { transport }
                this.hostKeyAlgorithms = hostKeyAlgorithms
                // Robolectric JVM JCE lacks working ChaCha20ParameterSpec handling; production
                // keeps the sshlib default list (chacha20-poly1305 first, verified in S0 spike).
                encryptionAlgorithms = "aes128-ctr"
                obscureKeystrokeTimingIntervalMs = 0
            },
        )
        val result = runBlocking { client.connect() }
        return client to result
    }

    private suspend fun close(client: SshClient) {
        runCatching { client.disconnect() }
    }

    @Test
    fun `ed25519 ecdsa and rsa imported keys authenticate against OpenSSH`() = runBlocking {
        requireSshd()
        SshKeys.ensureEd25519Support()
        for (name in listOf("client_ed25519", "client_ecdsa", "client_rsa")) {
            val pem = File(sshdDir, name).readText()
            val (client, connect) = connect(2222)
            assertTrue("$name connect: $connect", connect is ConnectResult.Success)
            val auth = client.authenticatePublicKey("svtest", pem, null)
            assertTrue("$name auth: $auth", auth is AuthResult.Success)
            close(client)
        }
    }

    @Test
    fun `encrypted private key rejects wrong passphrase locally and authenticates with the right one`() = runBlocking {
        requireSshd()
        SshKeys.ensureEd25519Support()
        val pem = File(sshdDir, "client_ed25519_enc").readText()
        val wrong = runCatching { SshKeys.decodePemPrivateKey(pem, "wrong-pass") }
        assertTrue("wrong passphrase must fail local decode", wrong.isFailure)
        val ok = SshKeys.decodePemPrivateKey(pem, "testpass")
        assertTrue(ok.private != null)

        val (client, connect) = connect(2222)
        assertTrue(connect is ConnectResult.Success)
        val auth = client.authenticatePublicKey("svtest", pem, "testpass")
        assertTrue("$auth", auth is AuthResult.Success)
        close(client)
    }

    @Test
    fun `password authentication succeeds with fixture password and fails with a wrong one`() = runBlocking {
        requireSshd()
        val (good, connect) = connect(2222)
        assertTrue("connect: $connect", connect is ConnectResult.Success)
        assertTrue(good.authenticatePassword("svtest", "SvTestPass123!") is AuthResult.Success)
        val session = good.openSession()
        assertTrue("password session open", session != null)
        assertTrue(session!!.requestShell())
        session.write("echo SHELL_OK\n".toByteArray())
        val out = StringBuilder()
        val deadline = System.currentTimeMillis() + 4000
        while (System.currentTimeMillis() < deadline && !out.contains("SHELL_OK")) {
            val r = session.stdout.receiveCatching()
            if (r.isClosed) break
            out.append(String(r.getOrNull() ?: break))
        }
        assertTrue("shell output=$out", out.contains("SHELL_OK"))
        session.close()
        close(good)

        val (bad, connect2) = connect(2222)
        assertTrue(connect2 is ConnectResult.Success)
        val failure = bad.authenticatePassword("svtest", "wrong-password")
        assertTrue("expected failure, got $failure", failure is AuthResult.Failure)
        close(bad)
    }

    @Test
    fun `rsa host key negotiates rsa-sha2 and never ssh-rsa`() = runBlocking {
        requireSshd()
        var negotiated: String? = null
        val (client, connect) = connect(2222, hostKeyAlgorithms = "rsa-sha2-512,rsa-sha2-256") { }
        assertTrue("$connect", connect is ConnectResult.Success)
        negotiated = client.connectionInfo?.serverHostKeyAlgorithm
        assertTrue("negotiated=$negotiated", negotiated == "rsa-sha2-512" || negotiated == "rsa-sha2-256")
        assertFalse(negotiated.equals("ssh-rsa", ignoreCase = true))
        close(client)
        assertFalse(SshAlgorithms.HOST_KEY_ALGORITHMS.contains("ssh-rsa"))
    }

    @Test
    fun `sha1-only ssh-rsa host key server is rejected without downgrade`() = runBlocking {
        assumeTrue("sha1 fixture dir missing", sshdDir.isDirectory)
        assumeTrue("sha1-only sshd fixture not listening on 2224", portOpen(2224))
        val (client, connect) = connect(2224)
        assertTrue("expected handshake refusal, got $connect", connect !is ConnectResult.Success)
        close(client)
    }

    private suspend fun <T> withTimeoutOrNull(ms: Long, block: suspend () -> T): T? =
        kotlinx.coroutines.withTimeoutOrNull(ms) { block() }
}
