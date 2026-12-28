package com.justnpcx.starveil.feature.ssh.sync

import com.justnpcx.starveil.feature.ssh.connect.DirectDialer
import com.justnpcx.starveil.feature.ssh.connect.Socks5hDialer
import com.justnpcx.starveil.feature.ssh.connect.SshDialException
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.Base64
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Strict-TLS WebDAV HTTP transport over either a direct socket or the ssh-in
 * socks5h inbound (task book G segment).
 *
 * - Only https is ever dialled; redirects follow same-host https only and
 *   never carry credentials to another host; https->http is rejected.
 * - TLS uses the platform trust store with endpoint identification (HTTPS
 *   hostname verification). There is no trust-all path and self-signed
 *   certificates are rejected in phase one.
 * - No HTTP dependency is added: the small HTTP/1.1 exchange is implemented
 *   over the socket, matching the S0 probe conclusion.
 */
class SocketWebdavTransport(
    private val sslSocketFactory: () -> SSLSocketFactory = { SSLContext.getDefault().socketFactory },
    private val connectTimeoutMs: Int = 10_000,
    private val readTimeoutMs: Int = 20_000,
    private val maxResponseBytes: Int = 20 * 1024 * 1024,
    private val maxRedirects: Int = 5,
    private val socksDialer: Socks5hDialer = Socks5hDialer(),
    private val directDialer: DirectDialer = DirectDialer(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : WebdavTransport {

    override suspend fun execute(
        config: WebdavConnectionConfig,
        route: WebdavRoute,
        request: WebdavRequest,
    ): WebdavResponse = withContext(ioDispatcher) {
        executeBlocking(config, route, request)
    }

    private fun executeBlocking(
        config: WebdavConnectionConfig,
        route: WebdavRoute,
        request: WebdavRequest,
    ): WebdavResponse {
        val base = config.baseUrl
        if (base.scheme != "https") throw WebdavException(WebdavErrorCode.INSECURE_HTTP, "http")
        var path = base.absolutePath(request.relativePath)
        var method = request.method
        var body = request.body
        var redirects = 0
        while (true) {
            val response = exchange(config, route, method, path, request.headers, body)
            val status = response.status
            val location = response.header("Location")
            if (status in REDIRECT_CODES && location != null) {
                if (redirects >= maxRedirects) {
                    throw WebdavException(WebdavErrorCode.HTTP_ERROR, "redirect_loop")
                }
                redirects++
                path = WebdavUrls.resolveRedirect(base, path, location)
                if (status == 303) {
                    method = "GET"
                    body = null
                }
                continue
            }
            if (status == 401 || status == 403) {
                throw WebdavException(WebdavErrorCode.AUTH, status.toString())
            }
            return response
        }
    }

    private fun exchange(
        config: WebdavConnectionConfig,
        route: WebdavRoute,
        method: String,
        path: String,
        headers: Map<String, String>,
        body: ByteArray?,
    ): WebdavResponse {
        val base = config.baseUrl
        val raw = openRawSocket(route, base.host, base.port)
        val socket = try {
            wrapTls(raw, base.host, base.port)
        } catch (e: WebdavException) {
            runCatching { raw.close() }
            throw e
        }
        return try {
            val requestBytes = buildRequest(config, method, path, headers, body)
            socket.getOutputStream().apply {
                write(requestBytes)
                flush()
            }
            readResponse(socket.getInputStream(), method)
        } catch (e: WebdavException) {
            throw e
        } catch (e: SSLException) {
            throw WebdavException(WebdavErrorCode.CERTIFICATE, "tls", e)
        } catch (e: SocketTimeoutException) {
            throw WebdavException(WebdavErrorCode.UNREACHABLE, "timeout", e)
        } catch (e: IOException) {
            throw WebdavException(WebdavErrorCode.UNREACHABLE, "io", e)
        } finally {
            runCatching { socket.close() }
        }
    }

    private fun openRawSocket(route: WebdavRoute, host: String, port: Int): Socket {
        return when (route) {
            is WebdavRoute.Blocked ->
                throw WebdavException(WebdavErrorCode.BLOCKED, route.reason.wire)
            is WebdavRoute.ViaProxy -> try {
                socksDialer.openSocket(route.endpoint, host, port)
            } catch (e: SshDialException) {
                throw WebdavException(WebdavErrorCode.UNREACHABLE, "proxy", e)
            }
            is WebdavRoute.Direct -> try {
                directDialer.openSocket(
                    host = host,
                    port = port,
                    protectRequired = false,
                    protect = { false },
                )
            } catch (e: SshDialException) {
                throw WebdavException(WebdavErrorCode.UNREACHABLE, "direct", e)
            }
        }
    }

    private fun wrapTls(raw: Socket, host: String, port: Int): SSLSocket {
        val ssl = try {
            sslSocketFactory().createSocket(raw, host, port, true) as SSLSocket
        } catch (e: IOException) {
            throw WebdavException(WebdavErrorCode.CERTIFICATE, "tls", e)
        }
        ssl.useClientMode = true
        ssl.sslParameters = ssl.sslParameters.apply {
            endpointIdentificationAlgorithm = "HTTPS"
        }
        ssl.soTimeout = readTimeoutMs
        try {
            ssl.startHandshake()
        } catch (e: SSLException) {
            runCatching { ssl.close() }
            throw WebdavException(WebdavErrorCode.CERTIFICATE, "handshake", e)
        } catch (e: SocketTimeoutException) {
            runCatching { ssl.close() }
            throw WebdavException(WebdavErrorCode.UNREACHABLE, "timeout", e)
        } catch (e: IOException) {
            runCatching { ssl.close() }
            throw WebdavException(WebdavErrorCode.UNREACHABLE, "io", e)
        }
        return ssl
    }

    private fun buildRequest(
        config: WebdavConnectionConfig,
        method: String,
        path: String,
        headers: Map<String, String>,
        body: ByteArray?,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        fun line(text: String) {
            out.write(text.toByteArray(Charsets.US_ASCII))
            out.write(CRLF)
        }
        line("$method $path HTTP/1.1")
        line("Host: ${config.baseUrl.authority()}")
        line("Connection: close")
        line("User-Agent: Starveil-Webdav/1")
        line("Accept: */*")
        if (config.username.isNotEmpty() || config.password.isNotEmpty()) {
            val token = Base64.getEncoder().encodeToString(
                "${config.username}:${config.password}".toByteArray(Charsets.UTF_8),
            )
            line("Authorization: Basic $token")
        }
        for ((name, value) in headers) {
            if (name.equals("Host", true) || name.equals("Authorization", true) ||
                name.equals("Content-Length", true) || name.equals("Connection", true)
            ) {
                continue
            }
            line("$name: $value")
        }
        if (body != null) {
            line("Content-Length: ${body.size}")
        }
        line("")
        if (body != null) out.write(body)
        return out.toByteArray()
    }

    private fun readResponse(input: InputStream, method: String): WebdavResponse {
        val statusLine = readLine(input) ?: throw IOException("empty response")
        val parts = statusLine.split(' ', limit = 3)
        if (parts.size < 2 || !parts[0].startsWith("HTTP/")) {
            throw WebdavException(WebdavErrorCode.HTTP_ERROR, "bad_status")
        }
        val status = parts[1].toIntOrNull()
            ?: throw WebdavException(WebdavErrorCode.HTTP_ERROR, "bad_status")
        val headers = LinkedHashMap<String, String>()
        while (true) {
            val line = readLine(input) ?: break
            if (line.isEmpty()) break
            val idx = line.indexOf(':')
            if (idx <= 0) continue
            val name = line.substring(0, idx).trim()
            val value = line.substring(idx + 1).trim()
            headers[name] = value
        }
        fun header(name: String): String? =
            headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value

        val noBody = method.equals("HEAD", ignoreCase = true) ||
            status in 100..199 || status == 204 || status == 304
        val body = if (noBody) {
            ByteArray(0)
        } else {
            val transfer = header("Transfer-Encoding")?.lowercase()
            if (transfer?.contains("chunked") == true) {
                readChunked(input)
            } else {
                val lengthHeader = header("Content-Length")
                if (lengthHeader != null) {
                    val length = lengthHeader.trim().toLongOrNull()
                        ?: throw WebdavException(WebdavErrorCode.HTTP_ERROR, "bad_length")
                    if (length < 0 || length > maxResponseBytes) {
                        throw WebdavException(WebdavErrorCode.HTTP_ERROR, "too_large")
                    }
                    readFully(input, length.toInt())
                } else {
                    readUntilEof(input)
                }
            }
        }
        return WebdavResponse(status, headers, body)
    }

    private fun readLine(input: InputStream): String? {
        val out = ByteArrayOutputStream()
        var seenAny = false
        while (true) {
            val b = input.read()
            if (b < 0) {
                if (!seenAny) return null
                break
            }
            seenAny = true
            if (b == '\n'.code) break
            if (b == '\r'.code) continue
            if (out.size() >= MAX_LINE) throw WebdavException(WebdavErrorCode.HTTP_ERROR, "line_too_long")
            out.write(b)
        }
        return String(out.toByteArray(), Charsets.ISO_8859_1)
    }

    private fun readFully(input: InputStream, count: Int): ByteArray {
        val out = ByteArray(count)
        var off = 0
        while (off < count) {
            val n = input.read(out, off, count - off)
            if (n < 0) throw IOException("truncated body")
            off += n
        }
        return out
    }

    private fun readChunked(input: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        while (true) {
            val line = readLine(input) ?: throw IOException("truncated chunk")
            val sizeText = line.substringBefore(';').trim()
            val size = sizeText.toIntOrNull(16) ?: throw WebdavException(WebdavErrorCode.HTTP_ERROR, "bad_chunk")
            if (size == 0) {
                // Trailers until the blank line.
                while (true) {
                    val trailer = readLine(input) ?: break
                    if (trailer.isEmpty()) break
                }
                break
            }
            if (size < 0 || out.size() + size > maxResponseBytes) {
                throw WebdavException(WebdavErrorCode.HTTP_ERROR, "too_large")
            }
            out.write(readFully(input, size))
            // Consume the CRLF after each chunk.
            readLine(input)
        }
        return out.toByteArray()
    }

    private fun readUntilEof(input: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            if (out.size() + n > maxResponseBytes) {
                throw WebdavException(WebdavErrorCode.HTTP_ERROR, "too_large")
            }
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }

    private companion object {
        val CRLF = "\r\n".toByteArray(Charsets.US_ASCII)
        const val MAX_LINE = 16 * 1024
        val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
    }
}
