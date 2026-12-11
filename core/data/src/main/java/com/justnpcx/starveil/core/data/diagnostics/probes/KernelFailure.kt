package com.justnpcx.starveil.core.data.diagnostics.probes

/**
 * Why a connection attempt failed, in the small set the kernel can actually
 * mean.
 *
 * The kernel's own words are kept for the report; this enum is what the doctor
 * reasons about. The mapping is by substring because the kernel's errors are
 * Go strings, not codes, and the wording differs between transports.
 */
enum class KernelFailure {
    /** The node's host name did not resolve. */
    SERVER_DNS,

    /** The node refused the TCP connection. */
    REFUSED,

    /** Nothing answered in time. */
    TIMEOUT,

    /** The connection was reset mid-handshake. */
    RESET,

    /** The TLS handshake failed: wrong SNI, wrong certificate, or a clock. */
    TLS_HANDSHAKE,

    /** The node rejected the credentials. */
    AUTH_REJECTED,

    /** UDP is blocked on the path. */
    UDP_BLOCKED,

    /** No outbound could carry the traffic. */
    NO_UPSTREAM,

    /** The system took the tunnel away. */
    TUNNEL_TAKEN,

    /** The local port the tunnel wanted is in use. */
    PORT_TAKEN,

    /** The core was not allowed to start. */
    CORE_BLOCKED,

    UNKNOWN;

    companion object {
        /**
         * Order matters: "i/o timeout" also contains "i/o", and "tls: failed to
         * verify certificate" must win over the generic "failed".
         */
        private val RULES: List<Pair<String, KernelFailure>> = listOf(
            "no such host" to SERVER_DNS,
            "name resolution" to SERVER_DNS,
            "dns" to SERVER_DNS,
            "connection refused" to REFUSED,
            "refused" to REFUSED,
            "i/o timeout" to TIMEOUT,
            "timeout" to TIMEOUT,
            "deadline exceeded" to TIMEOUT,
            "connection reset" to RESET,
            "reset by peer" to RESET,
            "tls" to TLS_HANDSHAKE,
            "handshake" to TLS_HANDSHAKE,
            "certificate" to TLS_HANDSHAKE,
            "authentication" to AUTH_REJECTED,
            "auth" to AUTH_REJECTED,
            "unauthorized" to AUTH_REJECTED,
            "udp" to UDP_BLOCKED,
            "no upstream" to NO_UPSTREAM,
            "tunnel" to TUNNEL_TAKEN,
            "address already in use" to PORT_TAKEN,
            "bind" to PORT_TAKEN,
            "not permitted" to CORE_BLOCKED,
            "blocked" to CORE_BLOCKED,
        )

        fun fromReason(reason: String?): KernelFailure {
            if (reason.isNullOrBlank()) return UNKNOWN
            val lower = reason.lowercase()
            return RULES.firstOrNull { lower.contains(it.first) }?.second ?: UNKNOWN
        }
    }
}
