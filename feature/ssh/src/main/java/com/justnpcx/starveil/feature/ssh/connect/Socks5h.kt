package com.justnpcx.starveil.feature.ssh.connect

import com.justnpcx.starveil.core.model.SshInEndpoint
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.IDN
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** Typed dial failures; messages never contain host names or credentials. */
sealed class SshDialException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class DnsResolution(cause: Throwable? = null) : SshDialException("dns-resolution", cause)
    class Timeout(cause: Throwable? = null) : SshDialException("timeout", cause)
    class ConnectRefused(cause: Throwable? = null) : SshDialException("connect-refused", cause)
    class ProtectFailed : SshDialException("protect-failed")
    class PreflightChanged : SshDialException("preflight-changed")
    class ProxyUnavailable : SshDialException("proxy-unavailable")
    class SocksAuthRejected : SshDialException("socks-auth-rejected")
    class SocksRejected(val replyCode: Int) : SshDialException("socks-rejected:$replyCode")
    class InvalidTarget(val reason: String) : SshDialException("invalid-target:$reason")
}

/**
 * SOCKS5 wire encoder for socks5h (task book §socks5h 线缆律).
 *
 * - Domain names are always sent as ATYP=0x03 with IDNA punycode ASCII; the
 *   local resolver is never consulted for them.
 * - IP literals use ATYP=0x01 (IPv4) / 0x04 (IPv6); IPv6 zone suffixes are
 *   meaningless through a proxy and are rejected (preflight tells the user to
 *   switch to direct).
 * - Username/password sub-negotiation (RFC 1929) is mandatory: only method
 *   0x02 is offered, so an unauthenticated server is refused (fail-closed).
 */
object Socks5h {

    const val VERSION = 0x05
    const val METHOD_USERPASS = 0x02
    const val METHOD_NO_ACCEPTABLE = 0xFF
    const val CMD_CONNECT = 0x01
    const val ATYP_IPV4 = 0x01
    const val ATYP_DOMAIN = 0x03
    const val ATYP_IPV6 = 0x04
    const val AUTH_VERSION = 0x01

    data class Target(
        val atyp: Int,
        val bytes: ByteArray,
    )

    /**
     * Classifies the target host for the CONNECT request.
     * [host] must already be a bare address (no brackets).
     */
    fun classifyTarget(rawHost: String, port: Int): Target {
        if (port !in 1..65535) throw SshDialException.InvalidTarget("port")
        val host = rawHost.trim()
        if (host.isEmpty()) throw SshDialException.InvalidTarget("empty")
        if (host.contains('%')) throw SshDialException.InvalidTarget("zone")

        // IPv4 literal (strict dotted quad; no leading-zero guessing).
        if (IPV4_LIKE.matches(host)) {
            val bytes = HostAddressNormalizer.parseIpv4Literal(host)
                ?: throw SshDialException.InvalidTarget("ipv4")
            return Target(ATYP_IPV4, bytes)
        }

        // IPv6 literal.
        if (host.contains(':')) {
            val bytes = HostAddressNormalizer.parseIpv6(host)
                ?: throw SshDialException.InvalidTarget("ipv6")
            return Target(ATYP_IPV6, bytes)
        }

        // Domain: lowercase, strip trailing dot, IDNA ToASCII (punycode).
        var name = host.lowercase()
        while (name.endsWith(".")) name = name.dropLast(1)
        val ascii = try {
            IDN.toASCII(name, IDN.USE_STD3_ASCII_RULES).lowercase()
        } catch (e: IllegalArgumentException) {
            throw SshDialException.InvalidTarget("idna")
        }
        val bytes = ascii.toByteArray(Charsets.US_ASCII)
        if (bytes.isEmpty() || bytes.size > 255) throw SshDialException.InvalidTarget("domain-length")
        return Target(ATYP_DOMAIN, bytes)
    }

    fun greeting(): ByteArray = byteArrayOf(VERSION.toByte(), 1, METHOD_USERPASS.toByte())

    fun authRequest(username: String, password: String): ByteArray {
        val user = username.toByteArray(Charsets.UTF_8)
        val pass = password.toByteArray(Charsets.UTF_8)
        if (user.isEmpty() || user.size > 255 || pass.isEmpty() || pass.size > 255) {
            throw SshDialException.InvalidTarget("credentials")
        }
        return ByteArray(3 + user.size + pass.size).also { out ->
            var i = 0
            out[i++] = AUTH_VERSION.toByte()
            out[i++] = user.size.toByte()
            user.copyInto(out, i); i += user.size
            out[i++] = pass.size.toByte()
            pass.copyInto(out, i)
        }
    }

    fun connectRequest(host: String, port: Int): ByteArray {
        val target = classifyTarget(host, port)
        val lengthPrefix = if (target.atyp == ATYP_DOMAIN) 1 else 0
        val out = ByteArray(4 + lengthPrefix + target.bytes.size + 2)
        var i = 0
        out[i++] = VERSION.toByte()
        out[i++] = CMD_CONNECT.toByte()
        out[i++] = 0
        out[i++] = target.atyp.toByte()
        if (target.atyp == ATYP_DOMAIN) out[i++] = target.bytes.size.toByte()
        target.bytes.copyInto(out, i); i += target.bytes.size
        out[i++] = (port shr 8).toByte()
        out[i] = (port and 0xff).toByte()
        return out
    }

    private val IPV4_LIKE = Regex("^[0-9.]+$")

    /**
     * Performs greeting + username/password auth + CONNECT over an already
     * connected socket. Throws [SshDialException] on any refusal.
     */
    fun handshake(
        input: InputStream,
        output: OutputStream,
        endpoint: SshInEndpoint,
        targetHost: String,
        targetPort: Int,
    ) {
        // 1. Method selection: username/password only.
        output.write(greeting())
        output.flush()
        val methodReply = readExactly(input, 2)
        if (methodReply[0].toInt() and 0xff != VERSION) {
            throw SshDialException.SocksAuthRejected()
        }
        val method = methodReply[1].toInt() and 0xff
        if (method != METHOD_USERPASS) {
            throw SshDialException.SocksAuthRejected()
        }

        // 2. RFC 1929 username/password sub-negotiation.
        output.write(authRequest(endpoint.username, endpoint.password))
        output.flush()
        val authReply = readExactly(input, 2)
        if (authReply[0].toInt() and 0xff != AUTH_VERSION || authReply[1].toInt() != 0) {
            throw SshDialException.SocksAuthRejected()
        }

        // 3. CONNECT with socks5h target encoding.
        output.write(connectRequest(targetHost, targetPort))
        output.flush()
        val head = readExactly(input, 4)
        if (head[0].toInt() and 0xff != VERSION) {
            throw SshDialException.SocksRejected(-1)
        }
        val rep = head[1].toInt() and 0xff
        if (rep != 0) throw SshDialException.SocksRejected(rep)
        val atyp = head[3].toInt() and 0xff
        val addressLength = when (atyp) {
            ATYP_IPV4 -> 4
            ATYP_IPV6 -> 16
            ATYP_DOMAIN -> {
                val len = readExactly(input, 1)[0].toInt() and 0xff
                len
            }

            else -> throw SshDialException.SocksRejected(-2)
        }
        readExactly(input, addressLength + 2) // BND.ADDR + BND.PORT
    }

    private fun readExactly(input: InputStream, count: Int): ByteArray {
        val out = ByteArray(count)
        var off = 0
        while (off < count) {
            val n = input.read(out, off, count - off)
            if (n < 0) throw SshDialException.SocksRejected(-3)
            off += n
        }
        return out
    }
}

/**
 * Shared socks5h socket opener: dials the loopback ssh-in endpoint, authenticates
 * and CONNECTs using the socks5h wire rules. Both the SSH transport and the
 * WebDAV HTTP path (G) use this one implementation.
 *
 * The target host is never resolved locally: only the loopback proxy address
 * reaches [InetSocketAddress], and it is a literal.
 */
class Socks5hDialer(
    private val connectTimeoutMs: Int = 10_000,
    private val readTimeoutMs: Int = 15_000,
    private val socketFactory: () -> Socket = { Socket() },
) {
    fun openSocket(endpoint: SshInEndpoint, host: String, port: Int): Socket {
        val socket = socketFactory()
        try {
            socket.tcpNoDelay = true
            socket.soTimeout = readTimeoutMs
            socket.connect(InetSocketAddress(endpoint.host, endpoint.port), connectTimeoutMs)
            Socks5h.handshake(socket.getInputStream(), socket.getOutputStream(), endpoint, host, port)
            // Handshake is done: SSH needs blocking reads with no idle timeout.
            socket.soTimeout = 0
            return socket
        } catch (e: SshDialException) {
            runCatching { socket.close() }
            throw e
        } catch (e: SocketTimeoutException) {
            runCatching { socket.close() }
            throw SshDialException.Timeout(e)
        } catch (e: IOException) {
            runCatching { socket.close() }
            throw SshDialException.ConnectRefused(e)
        }
    }

    /**
     * WebDAV-style HTTP exchange through ssh-in: dials [host]:[port] remotely
     * (socks5h), sends [requestBytes], reads the response bytes. Same wire
     * rules as SSH (ATYP=0x03 + punycode, zero local DNS).
     */
    fun request(endpoint: SshInEndpoint, host: String, port: Int, requestBytes: ByteArray): ByteArray {
        val socket = openSocket(endpoint, host, port)
        return socket.use { s ->
            s.soTimeout = readTimeoutMs
            s.getOutputStream().write(requestBytes)
            s.getOutputStream().flush()
            try {
                s.getInputStream().readBytes()
            } catch (e: SocketTimeoutException) {
                ByteArray(0)
            }
        }
    }
}

/**
 * Local direct dial (task book §直连本地解析 + protect 后 connect / B-3).
 *
 * Resolution is local; the socket is protected BEFORE connect whenever the
 * proxy tun is up. A failed protect throws [SshDialException.ProtectFailed]
 * and connect is never called — no silent fall-through into the tun.
 */
class DirectDialer(
    private val resolver: (String) -> List<InetAddress> = { InetAddress.getAllByName(it).toList() },
    private val socketFactory: () -> Socket = { Socket() },
    private val connectTimeoutMs: Int = 10_000,
    private val onEvent: (String) -> Unit = {},
) {
    fun openSocket(
        host: String,
        port: Int,
        protectRequired: Boolean,
        protect: (Socket) -> Boolean,
    ): Socket {
        val bare = host.trim().let {
            if (it.startsWith("[") && it.endsWith("]")) it.substring(1, it.length - 1) else it
        }
        val addresses = try {
            resolver(bare)
        } catch (e: UnknownHostException) {
            throw SshDialException.DnsResolution(e)
        }
        if (addresses.isEmpty()) throw SshDialException.DnsResolution()

        var lastError: Throwable? = null
        for (addr in addresses) {
            val socket = socketFactory()
            try {
                socket.tcpNoDelay = true
                if (protectRequired) {
                    // Protect BEFORE connect; false is a hard block.
                    onEvent("ssh direct: protect before connect")
                    if (!protect(socket)) {
                        onEvent("ssh direct: protect failed, dial blocked")
                        throw SshDialException.ProtectFailed()
                    }
                }
                socket.connect(InetSocketAddress(addr, port), connectTimeoutMs)
                return socket
            } catch (e: SshDialException.ProtectFailed) {
                runCatching { socket.close() }
                throw e
            } catch (e: SocketTimeoutException) {
                runCatching { socket.close() }
                lastError = e
            } catch (e: IOException) {
                runCatching { socket.close() }
                lastError = e
            }
        }
        throw when (lastError) {
            is SocketTimeoutException -> SshDialException.Timeout(lastError)
            else -> SshDialException.ConnectRefused(lastError)
        }
    }
}
