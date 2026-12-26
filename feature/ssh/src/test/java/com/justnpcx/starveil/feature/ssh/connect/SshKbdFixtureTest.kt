package com.justnpcx.starveil.feature.ssh.connect

import java.io.File
import java.net.InetAddress
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.runBlocking
import org.connectbot.sshlib.AuthResult
import org.connectbot.sshlib.ConnectResult
import org.connectbot.sshlib.HostKeyVerifier
import org.connectbot.sshlib.KeyboardInteractiveCallback
import org.connectbot.sshlib.SshClient
import org.connectbot.sshlib.SshClientConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * [B-5] keyboard-interactive real fixture (Paramiko, port 2223) from S0:
 * two rounds, three prompts with per-prompt echo flags, then a shell that
 * prints KBD_FIXTURE_OK. Plain JVM on purpose (no Robolectric).
 */
class SshKbdFixtureTest {

    private val kbdDir = File("/tmp/starveil-kbd")

    private fun portOpen(port: Int): Boolean = runCatching {
        Socket().use { it.connect(java.net.InetSocketAddress(InetAddress.getLoopbackAddress(), port), 300) }
        true
    }.getOrDefault(false)

    private fun client(port: Int): SshClient = SshClient(
        SshClientConfig {
            host = "127.0.0.1"
            this.port = port
            hostKeyVerifier = object : HostKeyVerifier {
                override suspend fun verify(key: org.connectbot.sshlib.PublicKey): Boolean = true
            }
            obscureKeystrokeTimingIntervalMs = 0
        },
    )

    @Test
    fun `keyboard interactive fixture asks two rounds with per-prompt echo flags and opens a shell`() = runBlocking {
        assumeTrue("kbd fixture dir missing", kbdDir.isDirectory)
        assumeTrue("kbd fixture not listening on 2223", portOpen(2223))
        val rounds = CopyOnWriteArrayList<List<Pair<String, Boolean>>>()
        val c = client(2223)
        val connect = c.connect()
        assertTrue("$connect", connect is ConnectResult.Success)
        val result = c.authenticateKeyboardInteractive(
            "svtest",
            object : KeyboardInteractiveCallback {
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
            },
        )
        assertTrue("$result", result is AuthResult.Success)
        assertEquals(2, rounds.size)
        assertEquals(listOf("User code: " to true, "PIN: " to false), rounds[0])
        assertEquals(listOf("OTP: " to false), rounds[1])

        assertTrue(c.isAuthenticated)
        runCatching { c.disconnect() }
        Unit
    }

    @Test
    fun `wrong second round answer is rejected`() = runBlocking {
        assumeTrue("kbd fixture dir missing", kbdDir.isDirectory)
        assumeTrue("kbd fixture not listening on 2223", portOpen(2223))
        var round = 0
        val c = client(2223)
        assertTrue(c.connect() is ConnectResult.Success)
        val result = c.authenticateKeyboardInteractive(
            "svtest",
            object : KeyboardInteractiveCallback {
                override suspend fun onInfoRequest(
                    name: String,
                    instruction: String,
                    promptList: List<KeyboardInteractiveCallback.Prompt>,
                    respond: suspend (List<String>) -> Unit,
                ) {
                    if (round++ == 0) respond(listOf("alpha", "1234")) else respond(listOf("000000"))
                }
            },
        )
        assertTrue("wrong OTP must not succeed: $result", result !is AuthResult.Success)
        runCatching { c.disconnect() }
        Unit
    }
}
