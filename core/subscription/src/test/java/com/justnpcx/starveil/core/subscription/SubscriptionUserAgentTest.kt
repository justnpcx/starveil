package com.justnpcx.starveil.core.subscription

import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.ServerSocket
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The request that asks for quota has to look like a Clash client.
 *
 * A panel sends `subscription-userinfo` only to clients it recognises, and the
 * failure is silent: the subscription really is unlimited, but the app draws
 * "the provider said nothing". This pins the header value and the header name
 * together so a future edit cannot change one without the other.
 *
 * A raw `ServerSocket` rather than a test HTTP library: the unit-test classpath
 * is the Android SDK's, which does not carry `com.sun.net.httpserver`, and one
 * request/response does not justify a dependency.
 */
class SubscriptionUserAgentTest {

    @Test
    fun `the fetch sends a clash-compatible user agent`() = runBlocking {
        val server = ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.1"))
        val port = server.localPort
        var seenAgent: String? = null
        val worker = thread(isDaemon = true) {
            server.accept().use { socket ->
                val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.US_ASCII))
                var line = reader.readLine()
                while (!line.isNullOrEmpty()) {
                    if (line.startsWith("User-Agent:", ignoreCase = true)) {
                        seenAgent = line.substringAfter(':').trim()
                    }
                    line = reader.readLine()
                }
                val body = "proxies: []\n"
                val response = buildString {
                    append("HTTP/1.1 200 OK\r\n")
                    append("Content-Type: text/yaml\r\n")
                    append("subscription-userinfo: upload=0; download=1024; total=0; expire=0\r\n")
                    append("Content-Length: ${body.length}\r\n")
                    append("Connection: close\r\n\r\n")
                    append(body)
                }
                socket.getOutputStream().write(response.toByteArray(Charsets.UTF_8))
                socket.getOutputStream().flush()
            }
        }

        val fetched = try {
            HttpUrlConnectionFetcher().fetchWithMeta("http://127.0.0.1:$port/sub")
        } finally {
            worker.join(2_000)
            server.close()
        }

        assertEquals(SUBSCRIPTION_USER_AGENT, seenAgent)
        assertTrue(
            "the UA must name a Clash family client, or panels withhold the quota header",
            seenAgent!!.startsWith("clash"),
        )
        // The header this test's server sends is what the parser reads; the
        // pair is the contract, not the UA alone.
        assertEquals("upload=0; download=1024; total=0; expire=0", fetched.userInfoHeader)
    }
}
