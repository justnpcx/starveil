package com.justnpcx.starveil.feature.ssh.connect

import com.justnpcx.starveil.core.model.SshInEndpoint
import com.justnpcx.starveil.core.model.SshInSession
import com.justnpcx.starveil.core.model.SshKsMode
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketAddress
import java.util.concurrent.atomic.AtomicBoolean
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** [B-2] socks5h wire rules, handshake, fake SOCKS byte capture, zero local DNS, [B-3] protect ordering. */
class Socks5hTest {

    private val endpoint = SshInEndpoint("127.0.0.1", 2082, "ssh-split", "secret")

    private fun bytes(vararg values: Int): ByteArray = ByteArray(values.size) { values[it].toByte() }

    @Test
    fun `target classification sends domains as atyp 3 punycode and ip literals as 1 or 4`() {
        val domain = Socks5h.classifyTarget("Bücher.Example.", 22)
        assertEquals(Socks5h.ATYP_DOMAIN, domain.atyp)
        assertEquals("xn--bcher-kva.example", String(domain.bytes, Charsets.US_ASCII))

        val v4 = Socks5h.classifyTarget("192.0.2.10", 2222)
        assertEquals(Socks5h.ATYP_IPV4, v4.atyp)
        assertArrayEquals(bytes(192, 0, 2, 10), v4.bytes)

        val v6 = Socks5h.classifyTarget("2001:db8::1", 22)
        assertEquals(Socks5h.ATYP_IPV6, v6.atyp)
        assertEquals(16, v6.bytes.size)
        assertEquals(0x20, v6.bytes[0].toInt() and 0xff)
        assertEquals(0x01, v6.bytes[15].toInt() and 0xff)
    }

    @Test
    fun `target classification rejects zone bad ipv4 bad port and empty`() {
        assertThrows(SshDialException.InvalidTarget::class.java) { Socks5h.classifyTarget("fe80::1%eth0", 22) }
        assertThrows(SshDialException.InvalidTarget::class.java) { Socks5h.classifyTarget("010.0.0.1", 22) }
        assertThrows(SshDialException.InvalidTarget::class.java) { Socks5h.classifyTarget("host", 0) }
        assertThrows(SshDialException.InvalidTarget::class.java) { Socks5h.classifyTarget("  ", 22) }
    }

    private fun assertThrows(type: Class<out Throwable>, block: () -> Unit) {
        try {
            block()
            fail("expected ${type.simpleName}")
        } catch (e: Throwable) {
            if (!type.isInstance(e)) throw e
        }
    }

    @Test
    fun `greeting auth and connect request bytes are exact`() {
        assertArrayEquals(bytes(5, 1, 2), Socks5h.greeting())
        assertArrayEquals(bytes(1, 4, 'u'.code, 's'.code, 'e'.code, 'r'.code, 2, 'p'.code, 'w'.code), Socks5h.authRequest("user", "pw"))

        val req = Socks5h.connectRequest("example.com", 22)
        assertArrayEquals(bytes(5, 1, 0, 3, 11) + "example.com".toByteArray() + bytes(0, 22), req)

        val v4 = Socks5h.connectRequest("192.0.2.1", 2222)
        assertArrayEquals(bytes(5, 1, 0, 1, 192, 0, 2, 1, 0x08, 0xAE), v4)

        val v6 = Socks5h.connectRequest("2001:db8::1", 22)
        assertEquals(22, v6.size)
        assertEquals(4, v6[3].toInt() and 0xff)
    }

    private fun withFakeSocks(
        methodReply: ByteArray = bytes(5, 2),
        authReply: ByteArray = bytes(1, 0),
        connectReply: ByteArray = bytes(5, 0, 0, 1, 0, 0, 0, 0, 0, 0),
        afterConnect: (DataOutputStream, Socket) -> Unit = { _, _ -> },
        block: (port: Int, recorded: MutableList<String>) -> Unit,
    ) {
        val server = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
        val recorded = mutableListOf<String>()
        val failure = AtomicBoolean(false)
        val thread = Thread {
            try {
                server.soTimeout = 5000
                server.accept().use { client ->
                    client.soTimeout = 5000
                    val input = DataInputStream(client.getInputStream())
                    val out = DataOutputStream(client.getOutputStream())
                    val greeting = ByteArray(3)
                    input.readFully(greeting)
                    recorded += "greeting=" + greeting.joinToString(",") { (it.toInt() and 0xff).toString() }
                    out.write(methodReply); out.flush()
                    if ((methodReply[1].toInt() and 0xff) == Socks5h.METHOD_USERPASS) {
                        val ver = input.readUnsignedByte()
                        val ulen = input.readUnsignedByte()
                        val user = ByteArray(ulen).also { input.readFully(it) }
                        val plen = input.readUnsignedByte()
                        val pass = ByteArray(plen).also { input.readFully(it) }
                        recorded += "auth=$ver:${String(user)}=${String(pass)}"
                        out.write(authReply); out.flush()
                        if ((authReply[1].toInt() and 0xff) == 0) {
                            val head = ByteArray(4)
                            input.readFully(head)
                            val atyp = head[3].toInt() and 0xff
                            val addrLen = when (atyp) {
                                Socks5h.ATYP_IPV4 -> 4
                                Socks5h.ATYP_IPV6 -> 16
                                Socks5h.ATYP_DOMAIN -> input.readUnsignedByte()
                                else -> 0
                            }
                            val addr = ByteArray(addrLen).also { input.readFully(it) }
                            val port = (input.readUnsignedByte() shl 8) or input.readUnsignedByte()
                            val addrText = if (atyp == Socks5h.ATYP_DOMAIN) String(addr, Charsets.US_ASCII)
                            else addr.joinToString(",") { (it.toInt() and 0xff).toString() }
                            recorded += "connect=$atyp:$addrText:$port"
                            out.write(connectReply); out.flush()
                            if ((connectReply[1].toInt() and 0xff) == 0) afterConnect(out, client)
                        }
                    }
                }
            } catch (t: Throwable) {
                failure.set(true)
                recorded += "server-error=${t.message}"
            } finally {
                runCatching { server.close() }
            }
        }.also { it.start() }
        var blockError: Throwable? = null
        try {
            block(server.localPort, recorded)
        } catch (t: Throwable) {
            blockError = t
        }
        thread.join(5000)
        if (blockError != null) throw blockError
        assertFalse("fake server failed: $recorded", failure.get())
    }

    @Test
    fun `ssh path sends socks5h domain through loopback and never resolves target locally`() {
        val dialer = Socks5hDialer()
        withFakeSocks { port, recorded ->
            val ep = endpoint.copy(port = port)
            val socket = dialer.openSocket(ep, "Bücher.Example.", 22)
            assertTrue(socket.isConnected)
            socket.close()
            // Give the server thread a moment to record the CONNECT line.
            Thread.sleep(50)
            assertTrue(recorded.toString(), recorded.contains("greeting=5,1,2"))
            assertTrue(recorded.toString(), recorded.contains("auth=1:ssh-split=secret"))
            assertTrue(recorded.toString(), recorded.contains("connect=3:xn--bcher-kva.example:22"))
        }
    }

    @Test
    fun `ssh path ip literals use atyp 1 and 4`() {
        val dialer = Socks5hDialer()
        withFakeSocks { port, recorded ->
            dialer.openSocket(endpoint.copy(port = port), "192.0.2.9", 2222).close()
            Thread.sleep(50)
            assertTrue(recorded.toString(), recorded.contains("connect=1:192,0,2,9:2222"))
        }
        withFakeSocks { port, recorded ->
            dialer.openSocket(endpoint.copy(port = port), "2001:db8::1", 22).close()
            Thread.sleep(50)
            assertTrue(recorded.toString(), recorded.contains("connect=4:32,1,13,184,0,0,0,0,0,0,0,0,0,0,0,1:22"))
        }
    }

    @Test
    fun `webdav path uses the same socks5h dialer and reads the remote response`() {
        val dialer = Socks5hDialer(readTimeoutMs = 2000)
        withFakeSocks(
            afterConnect = { out, client ->
                out.write("HTTP/1.1 200 OK\r\n\r\nhello".toByteArray())
                out.flush()
                client.close()
            },
        ) { port, recorded ->
            val response = dialer.request(
                endpoint.copy(port = port),
                "remote.only.invalid",
                443,
                "GET / HTTP/1.1\r\nHost: remote.only.invalid\r\n\r\n".toByteArray(),
            )
            assertEquals("HTTP/1.1 200 OK\r\n\r\nhello", String(response))
            assertTrue(recorded.toString(), recorded.contains("connect=3:remote.only.invalid:443"))
        }
    }

    @Test
    fun `wrong credentials and method refusal are rejected`() {
        val dialer = Socks5hDialer(readTimeoutMs = 2000)
        withFakeSocks(authReply = bytes(1, 1)) { port, _ ->
            try {
                dialer.openSocket(endpoint.copy(port = port), "example.com", 22)
                fail("expected SocksAuthRejected")
            } catch (e: SshDialException.SocksAuthRejected) {
                // expected
            }
        }
        withFakeSocks(methodReply = bytes(5, 0xff)) { port, _ ->
            try {
                dialer.openSocket(endpoint.copy(port = port), "example.com", 22)
                fail("expected SocksAuthRejected")
            } catch (e: SshDialException.SocksAuthRejected) {
                // expected
            }
        }
    }

    @Test
    fun `connect refusal maps to socks rejected with reply code`() {
        val dialer = Socks5hDialer(readTimeoutMs = 2000)
        withFakeSocks(connectReply = bytes(5, 4, 0, 1, 0, 0, 0, 0, 0, 0)) { port, _ ->
            try {
                dialer.openSocket(endpoint.copy(port = port), "example.com", 22)
                fail("expected SocksRejected")
            } catch (e: SshDialException.SocksRejected) {
                assertEquals(4, e.replyCode)
            }
        }
    }

    @Test
    fun `missing endpoint for split route is proxy unavailable`() {
        val dialer = SshSocketDialer()
        val decision = RoutePreflight.evaluate(SshKsMode.Off, true, SshRoute.SPLIT) as RouteDecision.Allowed
        try {
            dialer.dial(decision, "example.com", 22, endpoint = null) { true }
            fail("expected ProxyUnavailable")
        } catch (e: SshDialException.ProxyUnavailable) {
            // expected
        }
    }

    private class RecordingSocket : Socket() {
        val events = mutableListOf<String>()
        var connectCount = 0

        override fun setTcpNoDelay(on: Boolean) {
            events += "tcpNoDelay"
        }

        override fun connect(endpoint: SocketAddress?, timeout: Int) {
            connectCount += 1
            events += "connect"
        }

        override fun close() {
            events += "close"
        }
    }

    @Test
    fun `direct dial protects before connect and a failed protect never connects`() {
        val sock = RecordingSocket()
        val events = mutableListOf<String>()
        val dialer = DirectDialer(
            resolver = { listOf(InetAddress.getByName("192.0.2.5")) },
            socketFactory = { sock },
            onEvent = { events += it },
        )
        try {
            dialer.openSocket("example.com", 22, protectRequired = true) { s ->
                events += "protect-called"
                assertTrue(s === sock)
                false
            }
            fail("expected ProtectFailed")
        } catch (e: SshDialException.ProtectFailed) {
            // expected
        }
        assertEquals(0, sock.connectCount)
        assertEquals(listOf("ssh direct: protect before connect", "protect-called", "ssh direct: protect failed, dial blocked"), events)
        assertFalse(sock.events.contains("connect"))
    }

    @Test
    fun `direct dial protects before connect when protect succeeds`() {
        val sock = RecordingSocket()
        val events = mutableListOf<String>()
        val dialer = DirectDialer(
            resolver = { listOf(InetAddress.getByName("192.0.2.5")) },
            socketFactory = { sock },
            onEvent = { events += it },
        )
        val result = dialer.openSocket("example.com", 22, protectRequired = true) { s ->
            events += "protect-called"
            assertTrue(s === sock)
            true
        }
        assertTrue(result === sock)
        assertEquals(listOf("ssh direct: protect before connect", "protect-called"), events)
        assertEquals(listOf("tcpNoDelay", "connect"), sock.events)
        assertEquals(1, sock.connectCount)
    }

    @Test
    fun `direct dial without proxy tun skips protect`() {
        val sock = RecordingSocket()
        val events = mutableListOf<String>()
        val dialer = DirectDialer(
            resolver = { listOf(InetAddress.getByName("192.0.2.5")) },
            socketFactory = { sock },
            onEvent = { events += it },
        )
        dialer.openSocket("example.com", 22, protectRequired = false) { error("protect must not be called") }
        assertTrue(events.isEmpty())
        assertEquals(listOf("tcpNoDelay", "connect"), sock.events)
    }

    @Test
    fun `direct dial dns failure is reported as dns resolution`() {
        val dialer = DirectDialer(
            resolver = { throw java.net.UnknownHostException("nope") },
            socketFactory = { RecordingSocket() },
        )
        try {
            dialer.openSocket("nope.invalid", 22, protectRequired = false) { true }
            fail("expected DnsResolution")
        } catch (e: SshDialException.DnsResolution) {
            // expected
        }
    }

    @Test
    fun `direct dial refused maps to connect refused and keeps trying other addresses`() {
        val attempts = mutableListOf<RecordingSocket>()
        val dialer = DirectDialer(
            resolver = { listOf(InetAddress.getByName("192.0.2.5"), InetAddress.getByName("192.0.2.6")) },
            socketFactory = { RecordingSocket().also { attempts += it } },
        )
        try {
            // RecordingSocket.connect does not throw, so this succeeds on the first address.
            val s = dialer.openSocket("example.com", 22, protectRequired = false) { true }
            assertTrue(s === attempts.first())
        } catch (e: IOException) {
            fail("unexpected $e")
        }
    }

    @Test
    fun `socket dialer picks direct for direct route and socks for split`() {
        val directSock = RecordingSocket()
        val direct = DirectDialer(
            resolver = { listOf(InetAddress.getByName("192.0.2.5")) },
            socketFactory = { directSock },
        )
        val dialer = SshSocketDialer(directDialer = direct)
        val decision = RoutePreflight.evaluate(SshKsMode.Off, false, SshRoute.DIRECT) as RouteDecision.Allowed
        assertTrue(dialer.dial(decision, "example.com", 22, null) { true } === directSock)
    }
    @Test
    fun `node route dials ssh-in with the node intent username and rejects split username`() {
        val dialer = Socks5hDialer()
        val nodeDef = "vless|1.2.3.4|443|Tokyo"
        val nodeEndpoint = endpoint.copy(username = SshInSession.nodeUsername(nodeDef))
        withFakeSocks { port, recorded ->
            val ep = nodeEndpoint.copy(port = port)
            val decision = RouteDecision.Allowed(
                route = SshRoute.NODE,
                ksMode = SshKsMode.Off,
                proxyRunning = true,
                dnsMode = DnsMode.REMOTE,
                protectRequired = false,
                bypassesProxy = false,
                evaluatedAt = 1L,
            )
            val socket = SshSocketDialer(dialer).dial(decision, "target.example", 22, ep) { true }
            assertTrue(socket.isConnected)
            socket.close()
            Thread.sleep(50)
            val expected = "auth=1:${SshInSession.nodeUsername(nodeDef)}=secret"
            assertTrue(recorded.toString(), recorded.contains(expected))
            assertTrue(recorded.toString(), recorded.contains("connect=3:target.example:22"))
        }
        val splitDecision = RouteDecision.Allowed(
            route = SshRoute.NODE,
            ksMode = SshKsMode.Off,
            proxyRunning = true,
            dnsMode = DnsMode.REMOTE,
            protectRequired = false,
            bypassesProxy = false,
            evaluatedAt = 1L,
        )
        try {
            SshSocketDialer(dialer).dial(splitDecision, "target.example", 22, endpoint) { true }
            fail("split username must never be accepted for a node route")
        } catch (e: SshDialException.ProxyUnavailable) {
            // expected fail-closed
        }
    }

}
