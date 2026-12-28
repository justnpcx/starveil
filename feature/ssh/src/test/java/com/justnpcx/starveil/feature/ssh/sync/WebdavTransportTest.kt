package com.justnpcx.starveil.feature.ssh.sync

import com.justnpcx.starveil.core.model.SshInEndpoint
import com.justnpcx.starveil.feature.ssh.connect.Socks5hDialer
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.KeyStore
import java.security.Provider
import java.security.SecureRandom
import java.security.Security
import java.util.Base64
import java.util.Collections
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test

/**
 * Real-socket tests for [SocketWebdavTransport]: local HTTPS server with a
 * runtime-generated self-signed certificate, a real SOCKS5h proxy fixture and
 * redirect/auth/TLS failure paths. No production trust override is involved:
 * only the test transport is injected with a trust-all client factory.
 */
class WebdavTransportTest {

    @Test
    fun `direct https sends basic auth headers and decodes chunked body`() = runBlocking {
        LocalHttpsServer(tls.serverContext) { req ->
            when (req.method) {
                "GET" -> TestResponse(
                    status = 200,
                    headers = mapOf("ETag" to "\"abc\"", "X-Custom" to "yes"),
                    body = "chunked-body".toByteArray(),
                    chunked = true,
                )
                "PUT" -> TestResponse(201, mapOf("ETag" to "\"def\""))
                "HEAD" -> TestResponse(200, mapOf("Content-Length" to "10"))
                else -> TestResponse(405)
            }
        }.use { server ->
            val cfg = config(server.port)
            val transport = SocketWebdavTransport({ tls.trustAllFactory }, 2_000, 3_000)
            val get = transport.execute(
                cfg,
                WebdavRoute.Direct,
                WebdavRequest("GET", "starveil-sync/v1/head.json", mapOf("X-Test" to "1")),
            )
            assertEquals(200, get.status)
            assertEquals("chunked-body", String(get.body))
            assertEquals("\"abc\"", get.etag)
            val getReq = server.requests.first { it.method == "GET" }
            assertEquals("/dav/starveil-sync/v1/head.json", getReq.target)
            val expectedAuth = "Basic " + Base64.getEncoder().encodeToString("alice:secret".toByteArray())
            assertEquals(expectedAuth, getReq.header("authorization"))
            assertEquals("127.0.0.1:${server.port}", getReq.header("host"))
            assertEquals("1", getReq.header("x-test"))

            val put = transport.execute(
                cfg,
                WebdavRoute.Direct,
                WebdavRequest(
                    "PUT",
                    "objects/1-x.bin",
                    mapOf("Content-Type" to "application/octet-stream", "If-Match" to "\"abc\""),
                    "abc".toByteArray(),
                ),
            )
            assertEquals(201, put.status)
            assertEquals("\"def\"", put.etag)
            val putReq = server.requests.first { it.method == "PUT" }
            assertEquals("abc", String(putReq.body))
            assertEquals("3", putReq.header("content-length"))
            assertEquals("application/octet-stream", putReq.header("content-type"))
            assertEquals("\"abc\"", putReq.header("if-match"))

            val head = transport.execute(cfg, WebdavRoute.Direct, WebdavRequest("HEAD", "objects/1-x.bin"))
            assertEquals(200, head.status)
            assertEquals(0, head.body.size)
        }
    }

    @Test
    fun `via proxy dials target through socks5h with credentials`() = runBlocking {
        LocalHttpsServer(tls.serverContext) { TestResponse(200, body = "proxied".toByteArray()) }.use { server ->
            LocalSocks5Server("ssh-split", "pw").use { socks ->
                val transport = SocketWebdavTransport(
                    sslSocketFactory = { tls.trustAllFactory },
                    connectTimeoutMs = 2_000,
                    readTimeoutMs = 3_000,
                    socksDialer = Socks5hDialer(connectTimeoutMs = 2_000, readTimeoutMs = 3_000),
                )
                val cfg = config(server.port)
                val route = WebdavRoute.ViaProxy(
                    SshInEndpoint("127.0.0.1", socks.port, "ssh-split", "pw"),
                )
                val res = transport.execute(cfg, route, WebdavRequest("GET", "head.json"))
                assertEquals(200, res.status)
                assertEquals("proxied", String(res.body))
                assertEquals(listOf("ssh-split" to "pw"), socks.authSeen.toList())
                assertTrue(socks.targets.contains("127.0.0.1:${server.port}"))
                assertTrue(server.requests.single().header("authorization")!!.startsWith("Basic "))
            }
        }
    }

    @Test
    fun `self signed certificate is rejected by default trust`() = runBlocking {
        LocalHttpsServer(tls.serverContext) { TestResponse(200, body = "nope".toByteArray()) }.use { server ->
            val cfg = WebdavConnectionConfig(
                baseUrl = WebdavUrls.validate("https://localhost:${server.port}/dav"),
                username = "alice",
                password = "secret",
            )
            val transport = SocketWebdavTransport(connectTimeoutMs = 2_000, readTimeoutMs = 3_000)
            val error = runCatching {
                transport.execute(cfg, WebdavRoute.Direct, WebdavRequest("GET", "head.json"))
            }.exceptionOrNull()
            assertTrue("expected WebdavException, got $error", error is WebdavException)
            assertEquals(WebdavErrorCode.CERTIFICATE, (error as WebdavException).code)
            assertTrue(server.requests.isEmpty())
        }
    }

    @Test
    fun `auth failures map to AUTH with status detail`() = runBlocking {
        LocalHttpsServer(tls.serverContext) { req ->
            TestResponse(if (req.target.endsWith("401")) 401 else 403)
        }.use { server ->
            val cfg = config(server.port)
            val transport = SocketWebdavTransport({ tls.trustAllFactory }, 2_000, 3_000)
            val e401 = runCatching {
                transport.execute(cfg, WebdavRoute.Direct, WebdavRequest("GET", "401"))
            }.exceptionOrNull() as WebdavException
            assertEquals(WebdavErrorCode.AUTH, e401.code)
            assertEquals("401", e401.detail)
            val e403 = runCatching {
                transport.execute(cfg, WebdavRoute.Direct, WebdavRequest("GET", "403"))
            }.exceptionOrNull() as WebdavException
            assertEquals(WebdavErrorCode.AUTH, e403.code)
            assertEquals("403", e403.detail)
        }
    }

    @Test
    fun `cross host redirect is rejected before contacting the other host`() = runBlocking {
        LocalHttpsServer(tls.serverContext) { TestResponse(200, body = "other".toByteArray()) }.use { other ->
            LocalHttpsServer(tls.serverContext) {
                TestResponse(
                    302,
                    mapOf("Location" to "https://127.0.0.1:${other.port}/dav/head.json"),
                )
            }.use { server ->
                // Base host is localhost, redirect target host is 127.0.0.1 -> cross-host.
                val cfg = config(server.port, host = "localhost")
                val transport = SocketWebdavTransport({ tls.trustAllFactory }, 2_000, 3_000)
                val error = runCatching {
                    transport.execute(cfg, WebdavRoute.Direct, WebdavRequest("GET", "head.json"))
                }.exceptionOrNull() as WebdavException
                assertEquals(WebdavErrorCode.CROSS_HOST_REDIRECT, error.code)
                assertEquals(1, server.requests.size)
                assertTrue(server.requests.single().header("authorization")!!.startsWith("Basic "))
                assertEquals(0, other.connections)
                assertTrue(other.requests.isEmpty())
            }
        }
    }

    @Test
    fun `https to http downgrade redirect is rejected`() = runBlocking {
        val portRef = AtomicInteger()
        LocalHttpsServer(tls.serverContext) {
            TestResponse(302, mapOf("Location" to "http://127.0.0.1:${portRef.get()}/dav/head.json"))
        }.use { server ->
            portRef.set(server.port)
            val cfg = config(server.port)
            val transport = SocketWebdavTransport({ tls.trustAllFactory }, 2_000, 3_000)
            val error = runCatching {
                transport.execute(cfg, WebdavRoute.Direct, WebdavRequest("GET", "head.json"))
            }.exceptionOrNull() as WebdavException
            assertEquals(WebdavErrorCode.REDIRECT_DOWNGRADE, error.code)
            assertEquals(1, server.requests.size)
        }
    }

    @Test
    fun `same host redirect is followed with credentials and query preserved`() = runBlocking {
        LocalHttpsServer(tls.serverContext) { req ->
            when (req.target) {
                "/dav/start" -> TestResponse(302, mapOf("Location" to "/dav/final?x=1"))
                else -> TestResponse(200, body = "ok".toByteArray())
            }
        }.use { server ->
            val cfg = config(server.port)
            val transport = SocketWebdavTransport({ tls.trustAllFactory }, 2_000, 3_000)
            val res = transport.execute(cfg, WebdavRoute.Direct, WebdavRequest("GET", "start"))
            assertEquals(200, res.status)
            assertEquals("ok", String(res.body))
            assertEquals(2, server.requests.size)
            assertEquals("/dav/start", server.requests[0].target)
            assertEquals("/dav/final?x=1", server.requests[1].target)
            assertTrue(server.requests.all { it.header("authorization")!!.startsWith("Basic ") })
        }
    }

    @Test
    fun `redirect loop stops after max redirects`() = runBlocking {
        LocalHttpsServer(tls.serverContext) {
            TestResponse(302, mapOf("Location" to "/dav/loop"))
        }.use { server ->
            val cfg = config(server.port)
            val transport = SocketWebdavTransport(
                sslSocketFactory = { tls.trustAllFactory },
                connectTimeoutMs = 2_000,
                readTimeoutMs = 3_000,
                maxRedirects = 2,
            )
            val error = runCatching {
                transport.execute(cfg, WebdavRoute.Direct, WebdavRequest("GET", "loop"))
            }.exceptionOrNull() as WebdavException
            assertEquals(WebdavErrorCode.HTTP_ERROR, error.code)
            assertEquals("redirect_loop", error.detail)
            assertEquals(3, server.requests.size)
        }
    }

    @Test
    fun `blocked route is rejected without opening a socket`() = runBlocking {
        LocalHttpsServer(tls.serverContext) { TestResponse(200) }.use { server ->
            val cfg = config(server.port)
            val transport = SocketWebdavTransport({ tls.trustAllFactory }, 2_000, 3_000)
            val error = runCatching {
                transport.execute(
                    cfg,
                    WebdavRoute.Blocked(WebdavBlockReason.KS_BLOCKED_NO_PROXY),
                    WebdavRequest("GET", "head.json"),
                )
            }.exceptionOrNull() as WebdavException
            assertEquals(WebdavErrorCode.BLOCKED, error.code)
            assertEquals("ks_blocked_no_proxy", error.detail)
            assertEquals(0, server.connections)
        }
    }

    @Test
    fun `closed port maps to UNREACHABLE`() = runBlocking {
        val tmp = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        val port = tmp.localPort
        tmp.close()
        val cfg = config(port)
        val transport = SocketWebdavTransport({ tls.trustAllFactory }, 500, 1_000)
        val error = runCatching {
            transport.execute(cfg, WebdavRoute.Direct, WebdavRequest("GET", "head.json"))
        }.exceptionOrNull() as WebdavException
        assertEquals(WebdavErrorCode.UNREACHABLE, error.code)
        assertEquals("direct", error.detail)
    }

    private fun config(
        port: Int,
        host: String = "127.0.0.1",
        path: String = "/dav",
        username: String = "alice",
        password: String = "secret",
    ): WebdavConnectionConfig = WebdavConnectionConfig(
        baseUrl = WebdavUrls.validate("https://$host:$port$path"),
        username = username,
        password = password,
    )

    companion object {
        private lateinit var tls: TestTls
        private val removedProviders = mutableListOf<Provider>()

        @BeforeClass
        @JvmStatic
        fun setUpTls() {
            // Robolectric tests in the same JVM may leave Android's Conscrypt
            // provider installed globally; its EC AlgorithmParameters breaks
            // the JDK SunJSSE NamedGroup initialisation. Remove it for this
            // class and restore it afterwards.
            val conscrypt = Security.getProviders().filter {
                it.javaClass.name.contains("conscrypt", ignoreCase = true) ||
                    it.name.contains("Conscrypt", ignoreCase = true)
            }
            for (provider in conscrypt) {
                if (Security.removeProvider(provider.name) != null) {
                    removedProviders += provider
                }
            }
            tls = TestTls()
        }

        @AfterClass
        @JvmStatic
        fun tearDownTls() {
            tls.cleanup()
            removedProviders.forEach { Security.addProvider(it) }
            removedProviders.clear()
        }
    }
}

private class TestTls {
    private val dir = File(
        System.getProperty("java.io.tmpdir") ?: "/tmp",
        "starveil-webdav-test-${UUID.randomUUID()}",
    )
    private val password = "changeit"
    private val keyStoreFile: File

    init {
        require(dir.mkdirs() || dir.isDirectory) { "cannot create test tls dir" }
        keyStoreFile = File(dir, "webdav-test.p12")
        val keytool = listOf(
            File(System.getProperty("java.home"), "bin/keytool").absolutePath,
            "-genkeypair",
            "-alias", "webdav-test",
            "-keyalg", "RSA",
            "-keysize", "2048",
            "-validity", "3650",
            "-dname", "CN=localhost",
            "-ext", "SAN=dns:localhost,ip:127.0.0.1",
            "-storetype", "PKCS12",
            "-keystore", keyStoreFile.absolutePath,
            "-storepass", password,
            "-keypass", password,
            "-noprompt",
        )
        val process = ProcessBuilder(keytool).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().readText()
        val exit = process.waitFor()
        require(exit == 0) { "keytool failed ($exit): $output" }
    }

    val serverContext: SSLContext
        get() {
            val store = KeyStore.getInstance("PKCS12")
            keyStoreFile.inputStream().use { store.load(it, password.toCharArray()) }
            val kmf = KeyManagerFactory.getInstance("SunX509")
            kmf.init(store, password.toCharArray())
            return SSLContext.getInstance("TLS", "SunJSSE").apply {
                init(kmf.keyManagers, null, SecureRandom())
            }
        }

    val trustAllFactory: SSLSocketFactory by lazy {
        val trustAll = arrayOf<TrustManager>(
            object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<java.security.cert.X509Certificate>, authType: String) {}
                override fun checkServerTrusted(chain: Array<java.security.cert.X509Certificate>, authType: String) {}
                override fun getAcceptedIssuers(): Array<java.security.cert.X509Certificate> = emptyArray()
            },
        )
        SSLContext.getInstance("TLS", "SunJSSE").apply {
            init(null, trustAll, SecureRandom())
        }.socketFactory
    }

    fun cleanup() {
        dir.deleteRecursively()
    }
}

private data class RecordedRequest(
    val method: String,
    val target: String,
    val headers: Map<String, String>,
    val body: ByteArray,
) {
    fun header(name: String): String? = headers[name.lowercase()]
}

private data class TestResponse(
    val status: Int,
    val headers: Map<String, String> = emptyMap(),
    val body: ByteArray = ByteArray(0),
    val chunked: Boolean = false,
)

private class LocalHttpsServer(
    serverContext: SSLContext,
    private val handler: (RecordedRequest) -> TestResponse,
) : Closeable {
    private val serverSocket: SSLServerSocket =
        (serverContext.serverSocketFactory.createServerSocket() as SSLServerSocket).apply {
            reuseAddress = true
            bind(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0))
        }
    val port: Int = serverSocket.localPort
    val requests: MutableList<RecordedRequest> = Collections.synchronizedList(mutableListOf())
    @Volatile
    var connections = 0
    private val pool = Executors.newCachedThreadPool()
    private val acceptThread = thread(isDaemon = true, name = "webdav-test-https-$port") {
        while (!serverSocket.isClosed) {
            val socket = try {
                serverSocket.accept() as SSLSocket
            } catch (_: Exception) {
                break
            }
            connections++
            pool.execute {
                try {
                    socket.use { s ->
                        s.soTimeout = 3_000
                        s.startHandshake()
                        val request = readRequest(s.getInputStream()) ?: return@use
                        requests += request
                        writeResponse(s.getOutputStream(), handler(request))
                    }
                } catch (_: Exception) {
                    runCatching { socket.close() }
                }
            }
        }
    }

    override fun close() {
        runCatching { serverSocket.close() }
        pool.shutdownNow()
    }

    private fun readRequest(input: InputStream): RecordedRequest? {
        val requestLine = readLine(input) ?: return null
        val parts = requestLine.split(' ')
        if (parts.size < 2) return null
        val headers = LinkedHashMap<String, String>()
        while (true) {
            val line = readLine(input) ?: break
            if (line.isEmpty()) break
            val idx = line.indexOf(':')
            if (idx > 0) {
                headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
            }
        }
        val length = headers["content-length"]?.toIntOrNull() ?: 0
        val body = ByteArray(length)
        var off = 0
        while (off < length) {
            val n = input.read(body, off, length - off)
            if (n < 0) break
            off += n
        }
        return RecordedRequest(parts[0], parts[1], headers, if (off == length) body else body.copyOf(off))
    }

    private fun writeResponse(output: OutputStream, response: TestResponse) {
        val reason = when (response.status) {
            200 -> "OK"
            201 -> "Created"
            302 -> "Found"
            401 -> "Unauthorized"
            403 -> "Forbidden"
            404 -> "Not Found"
            405 -> "Method Not Allowed"
            else -> "Status"
        }
        val head = buildString {
            append("HTTP/1.1 ${response.status} $reason\r\n")
            for ((name, value) in response.headers) {
                append("$name: $value\r\n")
            }
            if (response.chunked) {
                append("Transfer-Encoding: chunked\r\n")
            } else if (response.status != 204 && response.status != 304) {
                append("Content-Length: ${response.body.size}\r\n")
            }
            append("Connection: close\r\n\r\n")
        }
        output.write(head.toByteArray(Charsets.ISO_8859_1))
        if (response.chunked) {
            var pos = 0
            while (pos < response.body.size) {
                val end = minOf(pos + 5, response.body.size)
                val chunk = response.body.copyOfRange(pos, end)
                output.write("${chunk.size.toString(16)}\r\n".toByteArray(Charsets.US_ASCII))
                output.write(chunk)
                output.write("\r\n".toByteArray(Charsets.US_ASCII))
                pos = end
            }
            output.write("0\r\n\r\n".toByteArray(Charsets.US_ASCII))
        } else if (response.body.isNotEmpty()) {
            output.write(response.body)
        }
        output.flush()
    }

    private fun readLine(input: InputStream): String? {
        val out = ByteArrayOutputStream()
        var seen = false
        while (true) {
            val b = input.read()
            if (b < 0) return if (seen) out.toString(Charsets.ISO_8859_1.name()) else null
            seen = true
            if (b == '\n'.code) break
            if (b == '\r'.code) continue
            out.write(b)
        }
        return out.toString(Charsets.ISO_8859_1.name())
    }
}

private class LocalSocks5Server(
    private val expectedUser: String,
    private val expectedPass: String,
) : Closeable {
    private val serverSocket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    val port: Int = serverSocket.localPort
    val authSeen: MutableList<Pair<String, String>> = Collections.synchronizedList(mutableListOf())
    val targets: MutableList<String> = Collections.synchronizedList(mutableListOf())
    private val pool = Executors.newCachedThreadPool()
    private val acceptThread = thread(isDaemon = true, name = "webdav-test-socks-$port") {
        while (!serverSocket.isClosed) {
            val client = try {
                serverSocket.accept()
            } catch (_: Exception) {
                break
            }
            pool.execute { handle(client) }
        }
    }

    private fun handle(client: Socket) {
        var target: Socket? = null
        try {
            client.soTimeout = 3_000
            val input = DataInputStream(client.getInputStream())
            val output = DataOutputStream(client.getOutputStream())
            val ver = input.readUnsignedByte()
            val nMethods = input.readUnsignedByte()
            input.readFully(ByteArray(nMethods))
            require(ver == 5)
            output.write(byteArrayOf(5, 2))
            output.flush()
            val authVer = input.readUnsignedByte()
            val userLen = input.readUnsignedByte()
            val user = String(ByteArray(userLen).also { input.readFully(it) }, Charsets.UTF_8)
            val passLen = input.readUnsignedByte()
            val pass = String(ByteArray(passLen).also { input.readFully(it) }, Charsets.UTF_8)
            authSeen += user to pass
            if (authVer != 1 || user != expectedUser || pass != expectedPass) {
                output.write(byteArrayOf(1, 1))
                output.flush()
                return
            }
            output.write(byteArrayOf(1, 0))
            output.flush()
            val reqVer = input.readUnsignedByte()
            val cmd = input.readUnsignedByte()
            input.readUnsignedByte()
            val atyp = input.readUnsignedByte()
            val host = when (atyp) {
                1 -> InetAddress.getByAddress(ByteArray(4).also { input.readFully(it) }).hostAddress
                3 -> String(
                    ByteArray(input.readUnsignedByte()).also { input.readFully(it) },
                    Charsets.US_ASCII,
                )
                4 -> InetAddress.getByAddress(ByteArray(16).also { input.readFully(it) }).hostAddress
                else -> throw IOException("bad atyp")
            }
            val port = input.readUnsignedShort()
            require(reqVer == 5 && cmd == 1)
            targets += "$host:$port"
            val t = Socket()
            t.connect(InetSocketAddress(host, port), 2_000)
            target = t
            output.write(byteArrayOf(5, 0, 0, 1, 127, 0, 0, 1, 0, 0))
            output.flush()
            val forward = thread(isDaemon = true) {
                try {
                    client.getInputStream().copyTo(t.getOutputStream())
                    t.shutdownOutput()
                } catch (_: Exception) {
                }
            }
            try {
                t.getInputStream().copyTo(client.getOutputStream())
                client.shutdownOutput()
            } catch (_: Exception) {
            }
            forward.join(1_000)
        } catch (_: Exception) {
        } finally {
            runCatching { target?.close() }
            runCatching { client.close() }
        }
    }

    override fun close() {
        runCatching { serverSocket.close() }
        pool.shutdownNow()
    }
}
