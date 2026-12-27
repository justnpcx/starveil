package com.justnpcx.starveil.feature.ssh.connect

import com.justnpcx.starveil.core.model.SshKsMode
import com.justnpcx.starveil.core.model.json.Json

/** The three connection routes a host may carry (task book §KS 矩阵表). */
enum class SshRoute {
    DIRECT,
    SPLIT,
    NODE;

    companion object {
        fun fromStorage(raw: String?): SshRoute = when (raw) {
            "split" -> SPLIT
            "node" -> NODE
            else -> DIRECT
        }

        fun storageValue(route: SshRoute): String = when (route) {
            DIRECT -> "direct"
            SPLIT -> "split"
            NODE -> "node"
        }
    }
}

/**
 * The route snapshot stored in `ssh_session.route_snapshot`, canonical JSON
 * `{"route":…,"node_name":…,"node_server":…,"node_port":…}` with no
 * whitespace. Reconnect compares this against the host's current route: a
 * mismatch needs explicit confirmation before any dial.
 */
data class RouteSnapshot(
    val route: SshRoute,
    val nodeName: String? = null,
    val nodeServer: String? = null,
    val nodePort: Int? = null,
) {
    fun canonicalJson(): String = Json.write(
        linkedMapOf(
            "route" to SshRoute.storageValue(route),
            "node_name" to nodeName,
            "node_server" to nodeServer,
            "node_port" to nodePort,
        ),
    )

    companion object {
        fun fromJson(text: String): RouteSnapshot? = runCatching {
            val map = Json.parseObject(text)
            val route = when (map["route"] as? String) {
                "direct" -> SshRoute.DIRECT
                "split" -> SshRoute.SPLIT
                "node" -> SshRoute.NODE
                else -> return null
            }
            RouteSnapshot(
                route = route,
                nodeName = map["node_name"] as? String,
                nodeServer = map["node_server"] as? String,
                nodePort = (map["node_port"] as? Number)?.toInt(),
            )
        }.getOrNull()

        fun of(route: String, nodeName: String?, nodeServer: String?, nodePort: Int?): RouteSnapshot =
            RouteSnapshot(
                route = SshRoute.fromStorage(route),
                nodeName = nodeName,
                nodeServer = nodeServer,
                nodePort = nodePort,
            )

        fun of(host: com.justnpcx.starveil.feature.ssh.data.SshHostEntity): RouteSnapshot =
            of(host.route, host.nodeName, host.nodeServer, host.nodePort)
    }
}

/** How the hostname is resolved on the wire for the chosen route. */
enum class DnsMode { LOCAL, REMOTE }

/** A blocking dialog action, in the exact order the task book lists them. */
enum class BlockAction {
    /** Run the proxy (with VPN consent) then re-preflight and continue. */
    START_PROXY_AND_CONNECT,

    /** Change the route to "follow split routing" and connect again. */
    SWITCH_TO_SPLIT,

    /** Change the route to direct and connect again (IPv6 zone case). */
    SWITCH_TO_DIRECT,

    /** Open the route picker ("改走法"). */
    SWITCH_TO_ROUTE,

    CANCEL,
}

/** Why a route was refused at preflight (fail-closed). */
enum class BlockReason {
    /** Specific node is not connectable in phase one. */
    NODE_NOT_AVAILABLE,

    /** Split / node needs the proxy, which is not running. */
    PROXY_NOT_RUNNING,

    /** Direct is blocked by Kill Switch (block-on-disconnect with no proxy). */
    BLOCKED_NO_DIRECT,

    /** Direct is blocked by "always block" while the proxy is running. */
    ALWAYS_BLOCK_NO_DIRECT,

    /** IPv6 zone suffix is meaningless through a proxy; use direct. */
    IPV6_ZONE_VIA_PROXY,

    /** Proxy running, but protect failed: block, never fall through the tun. */
    PROTECT_FAILED,
}

/**
 * Result of the 18-cell Kill Switch × proxy × route preflight matrix.
 *
 * `evaluatedAt` timestamps the decision; the caller re-checks
 * [RouteFingerprint] immediately before TCP connect (TOCTOU guard).
 */
sealed interface RouteDecision {
    val route: SshRoute
    val ksMode: SshKsMode
    val proxyRunning: Boolean
    val fingerprint: RouteFingerprint

    data class Allowed(
        override val route: SshRoute,
        override val ksMode: SshKsMode,
        override val proxyRunning: Boolean,
        val dnsMode: DnsMode,
        /** True when the proxy's tun is up and the direct socket must be protected before connect. */
        val protectRequired: Boolean,
        /** Direct bypasses the proxy explicitly; shown in the preflight sheet. */
        val bypassesProxy: Boolean,
        val evaluatedAt: Long,
    ) : RouteDecision {
        override val fingerprint: RouteFingerprint
            get() = RouteFingerprint(ksMode, proxyRunning, route)
    }

    data class Blocked(
        override val route: SshRoute,
        override val ksMode: SshKsMode,
        override val proxyRunning: Boolean,
        val reason: BlockReason,
        val actions: List<BlockAction>,
        val evaluatedAt: Long,
    ) : RouteDecision {
        override val fingerprint: RouteFingerprint
            get() = RouteFingerprint(ksMode, proxyRunning, route)
    }
}

/** The state a preflight was computed from; compared again right before dial. */
data class RouteFingerprint(
    val ksMode: SshKsMode,
    val proxyRunning: Boolean,
    val route: SshRoute,
)

/**
 * The single definition of the KS × proxy × route matrix (task book §KS 矩阵表).
 */
object RoutePreflight {

    /**
     * True when the address carries an IPv6 zone suffix (`fe80::1%eth0`).
     * Such a zone only exists locally; through the proxy it is meaningless and
     * is blocked with a hint to switch to direct.
     */
    fun hasIpv6Zone(address: String): Boolean {
        val trimmed = address.trim().removePrefix("[").removeSuffix("]")
        return trimmed.contains('%')
    }

    fun evaluate(
        ksMode: SshKsMode,
        proxyRunning: Boolean,
        route: SshRoute,
        address: String = "",
        evaluatedAt: Long = System.currentTimeMillis(),
    ): RouteDecision {
        fun allowed(dnsMode: DnsMode, protect: Boolean, bypass: Boolean) =
            RouteDecision.Allowed(
                route = route,
                ksMode = ksMode,
                proxyRunning = proxyRunning,
                dnsMode = dnsMode,
                protectRequired = protect,
                bypassesProxy = bypass,
                evaluatedAt = evaluatedAt,
            )

        fun blocked(reason: BlockReason, actions: List<BlockAction>) =
            RouteDecision.Blocked(
                route = route,
                ksMode = ksMode,
                proxyRunning = proxyRunning,
                reason = reason,
                actions = actions,
                evaluatedAt = evaluatedAt,
            )

        if (route == SshRoute.NODE) {
            // Phase one: every cell blocks; the kernel side also rejects any
            // ssh-node-* intent, so a UI bypass cannot connect either.
            return blocked(
                BlockReason.NODE_NOT_AVAILABLE,
                listOf(BlockAction.SWITCH_TO_ROUTE, BlockAction.CANCEL),
            )
        }

        if (route == SshRoute.SPLIT && hasIpv6Zone(address)) {
            return blocked(
                BlockReason.IPV6_ZONE_VIA_PROXY,
                listOf(BlockAction.SWITCH_TO_DIRECT, BlockAction.CANCEL),
            )
        }

        if (route == SshRoute.DIRECT) {
            return when (ksMode) {
                SshKsMode.Off -> if (proxyRunning) {
                    allowed(DnsMode.LOCAL, protect = true, bypass = true)
                } else {
                    allowed(DnsMode.LOCAL, protect = false, bypass = false)
                }

                SshKsMode.BlockWhenDisconnected -> if (proxyRunning) {
                    allowed(DnsMode.LOCAL, protect = true, bypass = true)
                } else {
                    blocked(
                        BlockReason.BLOCKED_NO_DIRECT,
                        listOf(
                            BlockAction.START_PROXY_AND_CONNECT,
                            BlockAction.SWITCH_TO_SPLIT,
                            BlockAction.CANCEL,
                        ),
                    )
                }

                SshKsMode.AlwaysBlock -> if (proxyRunning) {
                    blocked(
                        BlockReason.ALWAYS_BLOCK_NO_DIRECT,
                        listOf(BlockAction.SWITCH_TO_SPLIT, BlockAction.CANCEL),
                    )
                } else {
                    blocked(
                        BlockReason.BLOCKED_NO_DIRECT,
                        listOf(
                            BlockAction.START_PROXY_AND_CONNECT,
                            BlockAction.SWITCH_TO_SPLIT,
                            BlockAction.CANCEL,
                        ),
                    )
                }
            }
        }

        // route == SPLIT
        return if (!proxyRunning) {
            blocked(
                BlockReason.PROXY_NOT_RUNNING,
                listOf(BlockAction.START_PROXY_AND_CONNECT, BlockAction.CANCEL),
            )
        } else {
            allowed(DnsMode.REMOTE, protect = false, bypass = false)
        }
    }

    /**
     * TOCTOU guard: immediately before TCP connect, re-read KS/proxy/route and
     * compare against what preflight saw. False means abort and preflight again.
     */
    fun stillValid(
        decision: RouteDecision,
        currentKs: SshKsMode,
        currentProxyRunning: Boolean,
        currentRoute: SshRoute,
    ): Boolean =
        decision is RouteDecision.Allowed &&
            decision.ksMode == currentKs &&
            decision.proxyRunning == currentProxyRunning &&
            decision.route == currentRoute

    /** Login method shown in the preflight sheet. */
    enum class LoginKind { KEY, PASSWORD, PASSWORD_2FA }

    fun loginKind(authMethod: String): LoginKind = when (authMethod) {
        "password" -> LoginKind.PASSWORD
        "password_2fa" -> LoginKind.PASSWORD_2FA
        else -> LoginKind.KEY
    }
}

/**
 * What happens to an already-connected session when the environment changes
 * (task book §存量会话处置, fail-closed in time).
 */
enum class ExistingSessionOutcome {
    KEEP,
    /** Direct session dies now; session row becomes retained_disconnected. */
    DISCONNECT_RETAINED,
    /** Split/node session loses ssh-in: suspend reconnect (reason route). */
    SUSPEND_RECONNECT,
}

object SessionImpactPolicy {

    /** KS switched to "always block": direct sessions die immediately. */
    fun onKsModeChanged(newMode: SshKsMode, sessionRoute: SshRoute): ExistingSessionOutcome =
        if (newMode == SshKsMode.AlwaysBlock && sessionRoute == SshRoute.DIRECT) {
            ExistingSessionOutcome.DISCONNECT_RETAINED
        } else {
            ExistingSessionOutcome.KEEP
        }

    /**
     * Proxy stopped: split/node sessions lose their inbound (suspend reconnect);
     * direct sessions die in any blocking KS mode and may stay when KS is off.
     */
    fun onProxyStopped(ksMode: SshKsMode, sessionRoute: SshRoute): ExistingSessionOutcome =
        if (sessionRoute != SshRoute.DIRECT) {
            ExistingSessionOutcome.SUSPEND_RECONNECT
        } else if (ksMode != SshKsMode.Off) {
            ExistingSessionOutcome.DISCONNECT_RETAINED
        } else {
            ExistingSessionOutcome.KEEP
        }
}

/** Why a reconnect was paused waiting for the user to confirm a change. */
enum class ReconnectChangeReason { ROUTE, KS }

data class ReconnectChange(
    val reasons: Set<ReconnectChangeReason>,
) {
    val suspendReason: String
        get() = if (ReconnectChangeReason.KS in reasons) "ks" else "route"
}

/**
 * Reconnect guard: if the route/node or KS mode differs from when the session
 * was established, zero dial until the user confirms (foreground banner, or
 * background suspension + notification).
 */
object ReconnectGuard {
    fun diff(
        oldRoute: RouteSnapshot,
        newRoute: RouteSnapshot,
        oldKs: SshKsMode?,
        newKs: SshKsMode,
    ): ReconnectChange? {
        val reasons = buildSet {
            if (oldRoute != newRoute) add(ReconnectChangeReason.ROUTE)
            if (oldKs != null && oldKs != newKs) add(ReconnectChangeReason.KS)
        }
        return if (reasons.isEmpty()) null else ReconnectChange(reasons)
    }
}
