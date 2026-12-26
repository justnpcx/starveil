package com.justnpcx.starveil.core.model

import java.security.SecureRandom
import java.util.Base64

/**
 * The ssh-in loopback credential session (task book §契约 / §ssh-in 单定义).
 *
 * One SOCKS5 username per intent — `ssh-split` for "follow the split rules"
 * (the second-phase node intent is `ssh-node-<definition hash>`). The username
 * is a fixed intent word, not a secret. Only the password is random: 32 bytes
 * from [SecureRandom], rotated on every kernel start, kept in memory, never
 * persisted and never logged.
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

    /** Generate a fresh password for a new kernel start and make it current. */
    fun rotate(): SshInEndpoint = synchronized(lock) {
        val raw = random()
        require(raw.size >= 16) { "ssh-in password must be at least 16 bytes" }
        val password = Base64.getUrlEncoder().withoutPadding().encodeToString(raw)
        SshInEndpoint(
            host = LOOPBACK_HOST,
            port = LoopbackPorts.SSH_PROXY,
            username = SPLIT_USERNAME,
            password = password,
        ).also { endpoint = it }
    }

    /** The live endpoint, or null when no proxy session is prepared. */
    fun current(): SshInEndpoint? = synchronized(lock) { endpoint }

    /** The proxy stopped: forget the password immediately. */
    fun clear() = synchronized(lock) { endpoint = null }

    companion object {
        const val LOOPBACK_HOST = "127.0.0.1"
        const val SPLIT_USERNAME = "ssh-split"
        const val NODE_PREFIX = "ssh-node-"

        /**
         * Reserved reject-rule token from the task book. sing-box's
         * `auth_user` is exact-match (`rule_item_auth_user.go`), so this
         * literal is a sentinel only; the B-stage kernel-side guarantee comes
         * from the `users` list containing no `ssh-node-*` account at all.
         * Segment I adds real node usernames and their reject rules.
         */
        const val NODE_REJECT_SENTINEL = "ssh-node-*"
        const val PASSWORD_BYTES = 32
    }
}
