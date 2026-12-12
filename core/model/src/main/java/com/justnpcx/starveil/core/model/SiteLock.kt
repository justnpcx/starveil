package com.justnpcx.starveil.core.model

/**
 * A site that must always leave through one node.
 *
 * The node is stored by its definition — name, address, port — not by id. An
 * id changes on every subscription refresh; the definition does not, and a
 * lock that forgets itself when a subscription updates is not a lock. The same
 * definition is what finds the node again after a rename.
 */
data class SiteLock(
    val id: Long,
    val domains: List<String>,
    val nodeName: String,
    val nodeServer: String,
    val nodePort: Int,
) {
    /**
     * The name suffixes in this lock.
     *
     * [domains] holds both kinds of target — names and address ranges — so a
     * preset can add its published ranges without a second table. The split
     * is by shape and lives here so the rule emitter and the UI agree.
     */
    val domainSuffixes: List<String>
        get() = domains.filterNot(::isAddressRange)

    /** The CIDR entries in this lock, used when no name is available. */
    val addressRanges: List<String>
        get() = domains.filter(::isAddressRange)
}

/**
 * Whether an entry is a CIDR rather than a name suffix.
 *
 * IPv6 ranges always carry a colon; IPv4 ranges are dotted quads with a
 * `/prefix`. A bare address is not accepted: a lock on one host would be
 * stale the moment its address changes, and a suffix is the honest unit.
 */
fun isAddressRange(value: String): Boolean {
    val trimmed = value.trim()
    val slash = trimmed.lastIndexOf('/')
    if (slash <= 0 || slash == trimmed.lastIndex) return false
    val prefix = trimmed.substring(slash + 1)
    if (prefix.toIntOrNull()?.let { it in 0..128 } != true) return false
    val address = trimmed.substring(0, slash)
    val bits = prefix.toIntOrNull() ?: return false
    return if (address.contains(':')) {
        bits in 0..128 &&
            address.all { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' || it == ':' }
    } else {
        bits in 0..32 && address.split('.').let { parts ->
            parts.size == 4 && parts.all { part ->
                part.toIntOrNull()?.let { it in 0..255 } == true
            }
        }
    }
}

/** A node as the resolver sees it: enough to match a lock and to name its outbound. */
data class LockCandidate(
    val name: String,
    val server: String,
    val port: Int,
    /** The outbound tag this node is emitted under, or null when it is not in this config. */
    val tag: String?,
)
