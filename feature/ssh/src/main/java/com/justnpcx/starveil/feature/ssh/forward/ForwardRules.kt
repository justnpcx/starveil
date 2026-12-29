package com.justnpcx.starveil.feature.ssh.forward

import com.justnpcx.starveil.feature.ssh.data.SshForwardRuleEntity

/**
 * Port forwarding rule rules (task book L segment).
 *
 * Local (-L) and dynamic (-D) bind loopback by default; binding a LAN address
 * requires the explicit bind_lan intent AND local confirmation
 * (bind_lan_effective). Remote (-R) uses the same safety switch for its
 * server-side listen address (GatewayPorts on the server decides whether a
 * non-loopback bind is accepted).
 */
object ForwardRules {
    const val LOCAL = "local"
    const val REMOTE = "remote"
    const val DYNAMIC = "dynamic"
    val TYPES = setOf(LOCAL, REMOTE, DYNAMIC)

    const val LOOPBACK = "127.0.0.1"
    const val LAN_WILDCARD = "0.0.0.0"

    fun isValidType(type: String): Boolean = type in TYPES

    fun isValidAddress(raw: String): Boolean {
        if (raw.isEmpty() || raw.length > 255) return false
        if (raw.any { it.isWhitespace() }) return false
        if (raw.any { c -> c.code < 0x20 || c.code == 0x7F || (c.code in 0x80..0x9F) }) return false
        if (raw.any { it in "\u202A\u202B\u202C\u202D\u202E\u2066\u2067\u2068\u2069\u200E\u200F" }) {
            return false
        }
        return true
    }

    fun isLoopback(address: String): Boolean {
        val a = address.trim().lowercase()
        return a == "127.0.0.1" || a == "localhost" || a == "::1"
    }

    /**
     * Actual listen/bind address. The synced intent alone never binds a LAN
     * address: the local-only effective value must also be confirmed.
     */
    fun effectiveListenHost(rule: SshForwardRuleEntity): String {
        return if (rule.bindLan == 1 && rule.bindLanEffective == 1) {
            rule.listenAddress.ifBlank { LAN_WILDCARD }
        } else {
            LOOPBACK
        }
    }

    fun isLanExposed(rule: SshForwardRuleEntity): Boolean {
        return rule.bindLan == 1 && rule.bindLanEffective == 1 && !isLoopback(rule.listenAddress)
    }

    fun targetLabel(rule: SshForwardRuleEntity): String {
        return when (rule.type) {
            DYNAMIC -> "${effectiveListenHost(rule)}:${rule.listenPort} (SOCKS5)"
            else -> {
                val target = rule.targetAddress.orEmpty()
                val port = rule.targetPort?.toString().orEmpty()
                "${effectiveListenHost(rule)}:${rule.listenPort} → $target:$port"
            }
        }
    }
}
