package com.justnpcx.starveil.core.model

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * The ssh-in loopback credential session (task book §契约 / §ssh-in 单定义).
 *
 * One SOCKS5 username per intent — `ssh-split` for "follow the split rules"
 * and `ssh-node-<definition hash>` for "specific node" (segment I). The
 * username is a fixed intent word, not a secret. Only the password is random:
 * 32 bytes from [SecureRandom], rotated on every kernel start, kept in memory,
 * never persisted and never logged.
 *
 * The running config is a snapshot: [rotate] records the node definition ids
 * that were present when the kernel config was built. A node added or renamed
 * while the proxy runs is absent from the snapshot and must wait for a proxy
 * restart; [endpointForNode] refuses to fabricate an endpoint for it.
 *
 * [SshDialContract] reads [current]; the connection path rotates it when it
 * builds a kernel config and clears it when the proxy stops, so the endpoint
 * exists exactly as long as the kernel's ssh-in inbound does.
 */
class SshInSession(
    private val random: () -> ByteArray = {
        ByteArray(PASSWORD_BYTES).also { SecureRandom().nextBytes(it) }
    },
) {
    private val lock = Any()
    private var endpoint: SshInEndpoint? = null
    private var snapshotNodeIds: Set<String> = emptySet()

    /**
     * Generate a fresh password for a new kernel start and fix the node
     * snapshot to the definitions emitted into that running config.
     */
    fun rotate(nodeDefinitionIds: List<String> = emptyList()): SshInEndpoint = synchronized(lock) {
        val raw = random()
        require(raw.size >= 16) { "ssh-in password must be at least 16 bytes" }
        val password = Base64.getUrlEncoder().withoutPadding().encodeToString(raw)
        snapshotNodeIds = nodeDefinitionIds.toSet()
        SshInEndpoint(
            host = LOOPBACK_HOST,
            port = LoopbackPorts.SSH_PROXY,
            username = SPLIT_USERNAME,
            password = password,
        ).also { endpoint = it }
    }

    /** The live endpoint, or null when no proxy session is prepared. */
    fun current(): SshInEndpoint? = synchronized(lock) { endpoint }

    /** The node definitions present in the running kernel config snapshot. */
    fun snapshotNodeIds(): Set<String> = synchronized(lock) { snapshotNodeIds }

    /** Whether [definitionId] was emitted into the running config. */
    fun hasNodeInSnapshot(definitionId: String): Boolean =
        synchronized(lock) { endpoint != null && definitionId in snapshotNodeIds }

    /**
     * The endpoint carrying the node intent for [definitionId], or null when
     * the proxy is stopped or the node was not in the running config snapshot.
     */
    fun endpointForNode(definitionId: String): SshInEndpoint? = synchronized(lock) {
        val base = endpoint ?: return null
        if (definitionId !in snapshotNodeIds) return null
        base.copy(username = nodeUsername(definitionId))
    }

    /** The proxy stopped: forget the password and snapshot immediately. */
    fun clear() = synchronized(lock) {
        endpoint = null
        snapshotNodeIds = emptySet()
    }

    companion object {
        const val LOOPBACK_HOST = "127.0.0.1"
        const val SPLIT_USERNAME = "ssh-split"
        const val NODE_PREFIX = "ssh-node-"

        /**
         * Legacy sentinel token from an earlier release. Kept for reference only: the
         * kernel now provisions concrete `ssh-node-<hash>` users and routes
         * each one to its node outbound.
         */
        const val NODE_REJECT_SENTINEL = "ssh-node-*"
        const val PASSWORD_BYTES = 32

        /** `ssh-node-<first 32 hex of SHA-256(definitionId)>`, deterministic. */
        fun nodeUsername(definitionId: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(definitionId.toByteArray(Charsets.UTF_8))
            val hex = digest.take(16).joinToString("") { "%02x".format(it) }
            return NODE_PREFIX + hex
        }
    }
}
