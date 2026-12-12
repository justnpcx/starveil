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
)

/** A node as the resolver sees it: enough to match a lock and to name its outbound. */
data class LockCandidate(
    val name: String,
    val server: String,
    val port: Int,
    /** The outbound tag this node is emitted under, or null when it is not in this config. */
    val tag: String?,
)
