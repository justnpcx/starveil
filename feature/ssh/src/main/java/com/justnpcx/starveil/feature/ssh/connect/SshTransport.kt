package com.justnpcx.starveil.feature.ssh.connect

import com.justnpcx.starveil.core.model.SshInEndpoint
import com.justnpcx.starveil.core.model.SshInSession
import java.net.Socket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.connectbot.sshlib.transport.Transport
import org.connectbot.sshlib.transport.TransportException

/**
 * Algorithm policy for the SSH handshake (task book §认证全链 RSA 落点):
 * RSA host keys and signatures prefer rsa-sha2-512 then rsa-sha2-256; `ssh-rsa`
 * (SHA-1) is deliberately absent so the library can never fall back to it.
 */
object SshAlgorithms {
    const val HOST_KEY_ALGORITHMS =
        "ssh-ed25519,ecdsa-sha2-nistp256,ecdsa-sha2-nistp384," +
            "ecdsa-sha2-nistp521,rsa-sha2-512,rsa-sha2-256"
}

/** Adapts an already-connected [Socket] to sshlib's [Transport]. */
class SocketTransport(
    private val socket: Socket,
) : Transport {

    override val isConnected: Boolean
        get() = socket.isConnected && !socket.isClosed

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

/**
 * Opens the TCP socket for an allowed route decision.
 *
 * - Direct: local DNS resolution + protect BEFORE connect (a failed protect
 *   throws [SshDialException.ProtectFailed]; connect is never called).
 * - Split: dials the loopback ssh-in SOCKS5 endpoint with socks5h wire rules
 *   (ATYP=0x03 domain, no local DNS). Null endpoint means the proxy is gone.
 * - Node: same ssh-in single inbound with the `ssh-node-<hash>` intent
 *   username. A non-node username here is a fail-closed bug, never a silent
 *   fallback to split.
 */
class SshSocketDialer(
    private val socksDialer: Socks5hDialer = Socks5hDialer(),
    private val directDialer: DirectDialer = DirectDialer(),
) {
    fun dial(
        decision: RouteDecision.Allowed,
        host: String,
        port: Int,
        endpoint: SshInEndpoint?,
        protect: (Socket) -> Boolean,
    ): Socket = when (decision.route) {
        SshRoute.DIRECT -> directDialer.openSocket(
            host = host,
            port = port,
            protectRequired = decision.protectRequired,
            protect = protect,
        )

        SshRoute.SPLIT -> {
            val ep = endpoint ?: throw SshDialException.ProxyUnavailable()
            socksDialer.openSocket(ep, host, port)
        }

        SshRoute.NODE -> {
            val ep = endpoint ?: throw SshDialException.ProxyUnavailable()
            if (!ep.username.startsWith(SshInSession.NODE_PREFIX)) {
                throw SshDialException.ProxyUnavailable()
            }
            socksDialer.openSocket(ep, host, port)
        }
    }
}
