package com.justnpcx.starveil.feature.ssh.forward

import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.jvm.javaio.copyTo
import io.ktor.utils.io.jvm.javaio.toByteReadChannel
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.connectbot.sshlib.PortForwarder
import org.connectbot.sshlib.SshClient

/**
 * Minimal SOCKS5 (no-auth, CONNECT only) forwarder backed by sshlib's public
 * direct-tcpip transport API.
 *
 * sshlib 0.4.0's own DynamicPortForwarder launches per-connection handling
 * without catching exceptions; a client connecting to the local SOCKS port
 * while the SSH connection is already disconnected throws
 * IllegalStateException("Channel registry is disconnected") on an IO coroutine
 * and crashes the app. This implementation contains every failure inside the
 * per-connection coroutine and reports a SOCKS5 failure reply instead.
 */
class DynamicSocksForwarder private constructor(
    private val client: SshClient,
    private val serverSocket: ServerSocket,
    private val listenHost: String,
    private val listenPort: Int,
) : PortForwarder {

    private val active = AtomicBoolean(true)
    private val job: Job = SupervisorJob()
    private val scope = CoroutineScope(
        job + Dispatchers.IO + CoroutineExceptionHandler { _, _ -> },
    )

    init {
        scope.launch {
            while (isActive && active.get()) {
                val socket = try {
                    serverSocket.accept()
                } catch (_: Throwable) {
                    break
                }
                scope.launch {
                    try {
                        handle(socket)
                    } catch (_: Throwable) {
                        runCatching { socket.close() }
                    }
                }
            }
        }
    }

    override val boundHost: String get() = listenHost

    override val boundPort: Int get() = listenPort

    override val isActive: Boolean get() = active.get() && !serverSocket.isClosed

    override suspend fun stop() {
        if (!active.compareAndSet(true, false)) return
        runCatching { serverSocket.close() }
        job.cancelAndJoin()
    }

    override fun close() {
        if (active.compareAndSet(true, false)) {
            runCatching { serverSocket.close() }
            job.cancel()
        }
    }

    private suspend fun handle(socket: Socket) {
        try {
            val input = DataInputStream(socket.getInputStream())
            val output = DataOutputStream(BufferedOutputStream(socket.getOutputStream()))

            // Greeting: VER, NMETHODS, METHODS.
            val version = input.readUnsignedByte()
            if (version != 5) return
            val methodCount = input.readUnsignedByte()
            val methods = ByteArray(methodCount)
            input.readFully(methods)
            if (methods.none { it.toInt() == 0 }) {
                output.write(byteArrayOf(5, 0xFF.toByte()))
                output.flush()
                return
            }
            output.write(byteArrayOf(5, 0))
            output.flush()

            // Request: VER, CMD, RSV, ATYP, DST.ADDR, DST.PORT.
            if (input.readUnsignedByte() != 5) return
            val command = input.readUnsignedByte()
            input.readUnsignedByte() // RSV
            val addressType = input.readUnsignedByte()
            val targetHost = when (addressType) {
                1 -> {
                    val raw = ByteArray(4)
                    input.readFully(raw)
                    InetAddress.getByAddress(raw).hostAddress
                }
                3 -> {
                    val len = input.readUnsignedByte()
                    val raw = ByteArray(len)
                    input.readFully(raw)
                    String(raw, Charsets.UTF_8)
                }
                4 -> {
                    val raw = ByteArray(16)
                    input.readFully(raw)
                    InetAddress.getByAddress(raw).hostAddress
                }
                else -> {
                    sendReply(output, 0x08)
                    return
                }
            }
            val targetPort = input.readUnsignedShort()
            if (command != 1) {
                sendReply(output, 0x07)
                return
            }
            if (targetHost.isBlank() || targetPort !in 1..65535) {
                sendReply(output, 0x01)
                return
            }

            val readChannel = socket.getInputStream().toByteReadChannel(Dispatchers.IO)
            val writeChannel = ByteChannel(autoFlush = true)
            val writerJob = scope.launch {
                try {
                    writeChannel.copyTo(socket.getOutputStream())
                } catch (_: Throwable) {
                } finally {
                    runCatching { writeChannel.cancel(null) }
                }
            }
            val forwarder = withTimeoutOrNull(15_000L) {
                client.forwardStream(
                    readChannel,
                    writeChannel,
                    targetHost,
                    targetPort,
                    "127.0.0.1",
                    listenPort,
                )
            }
            if (forwarder == null) {
                sendReply(output, 0x01)
                readChannel.cancel(null)
                writeChannel.cancel(null)
                writerJob.cancel()
                return
            }
            sendReply(output, 0x00)
            try {
                writerJob.join()
            } finally {
                runCatching { forwarder.stop() }
                readChannel.cancel(null)
                runCatching { writeChannel.cancel(null) }
            }
        } finally {
            runCatching { socket.close() }
        }
    }

    private fun sendReply(output: DataOutputStream, code: Int) {
        output.write(byteArrayOf(5, code.toByte(), 0, 1, 0, 0, 0, 0, 0, 0))
        output.flush()
    }

    companion object {
        fun create(
            client: SshClient,
            host: String,
            port: Int,
        ): DynamicSocksForwarder? {
            val server = try {
                ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress(host, port))
                }
            } catch (_: Throwable) {
                return null
            }
            return DynamicSocksForwarder(client, server, host, server.localPort)
        }
    }
}
