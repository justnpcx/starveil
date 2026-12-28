package com.justnpcx.starveil.core.model

import java.net.Socket
import kotlinx.coroutines.flow.StateFlow

/**
 * Cross-feature contracts for the SSH terminal (task book §契约, frozen after
 * S0). `:feature:ssh` sees only these interfaces; the implementations live in
 * the app layer and may reach the VPN controller and subscription storage.
 */
enum class SshProxyState { Running, Stopped }

enum class SshKsMode { Off, BlockWhenDisconnected, AlwaysBlock }

/**
 * A node the user may route a host through: display name + definition identity.
 *
 * [definitionId] is the full node definition key (`type|server|port|name`),
 * the same identity a site lock resolves by (task book §数据模型 / §I 段).
 * Optional group fields let the host editor's node picker show folder counts
 * without leaking the subscription model into `:feature:ssh`.
 */
data class NodeRef(
    val name: String,
    val definitionId: String,
    val groupId: Long? = null,
    val groupName: String? = null,
) {
    val definitionType: String? get() = parseDefinition()?.type
    val definitionServer: String? get() = parseDefinition()?.server
    val definitionPort: Int? get() = parseDefinition()?.port
    val definitionName: String? get() = parseDefinition()?.name

    private fun parseDefinition(): ParsedDefinition? {
        val parts = definitionId.split('|', limit = 4)
        if (parts.size != 4) return null
        val port = parts[2].toIntOrNull() ?: return null
        return ParsedDefinition(parts[0], parts[1], port, parts[3])
    }

    private data class ParsedDefinition(
        val type: String,
        val server: String,
        val port: Int,
        val name: String,
    )
}

/**
 * The loopback SOCKS5 inbound the kernel owns for SSH.
 *
 * The username is a fixed intent word (not a secret); only the password is
 * random per kernel session, kept in memory, rotated on kernel restart, and
 * never persisted or logged. [toString] is redacted so an accidental log line
 * cannot leak it.
 */
data class SshInEndpoint(
    val host: String,
    val port: Int,
    val username: String,
    val password: String,
) {
    override fun toString(): String =
        "SshInEndpoint(host=$host, port=$port, username=$username, password=<redacted>)"
}

interface SshProxyContract {
    val proxyState: StateFlow<SshProxyState>
    val ksMode: StateFlow<SshKsMode>

    /** Nodes available to the "指定节点" route, by definition identity. */
    fun nodes(): List<NodeRef>

    /** Trigger the system VPN consent; false when the user declines. */
    suspend fun requestStartProxy(): Boolean

    /** Protect a socket before connect; false means the caller must block. */
    fun protectSocket(socket: Socket): Boolean
}

interface SshDialContract {
    /** Null while the proxy is stopped. */
    fun sshInEndpoint(): SshInEndpoint?
}

/**
 * Opaque subscription credential payload: null means no subscription / clear.
 * feature:ssh never parses the blob; version identity lives in ssh_sync_blob.
 */
interface SubscriptionCredentialContract {
    fun read(): ByteArray?
    fun write(blob: ByteArray?): Result<Unit>
}
