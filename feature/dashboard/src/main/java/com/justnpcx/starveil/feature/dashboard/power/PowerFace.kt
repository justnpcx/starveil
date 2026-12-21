package com.justnpcx.starveil.feature.dashboard.power

import com.justnpcx.starveil.core.ui.components.ConnectionState
import com.justnpcx.starveil.feature.dashboard.DashboardNotice

/**
 * What the ring and the connection card are saying.
 *
 * The dashboard used to have two expressions — connected and not — and a
 * reader who was not connected could not tell "you never picked a node" from
 * "the tunnel died" from "you are offline". This is the resolved answer: one
 * state, one thing the ring does when tapped, and at most two ways to fix it.
 *
 * The model is a pure function of facts the screen already has. It does no
 * I/O and holds no Android type: the caller passes booleans, the tests pass
 * booleans, and the same inputs always give the same face.
 */
enum class PowerState {
    /**
     * The first read of the stored nodes and target is still in flight.
     *
     * A cold start opens an encrypted database, so the very first frame has no
     * data yet. That is not "no nodes" and not "no target": the ring waits
     * rather than naming a verdict nobody has read.
     */
    LOADING,

    /** Nothing selected to connect to. */
    NO_TARGET,

    /** A subscription is selected but it has no nodes. */
    NO_SERVERS,

    /** A connect attempt is running. */
    STARTING,

    /** The tunnel is up and the exit has not answered yet. */
    VERIFYING,

    /** Up, and a probe through the tunnel came back. */
    ON,

    /** Up but not trustworthy: leak, silence, or a failed exit probe. */
    BROKEN,

    /** The tunnel dropped and the app is bringing it back. */
    RECOVERING,

    /** Up, but the device has no network to carry anything. */
    WAITING_NETWORK,

    /** No network at all. */
    OFFLINE,

    /** The VPN consent was declined or never granted. */
    VPN_DENIED,

    /** Another VPN holds the tunnel. */
    VPN_TAKEN,

    /** The system revoked our tunnel. */
    VPN_LOST,

    /** The tunnel is up and forwarding nothing, because a policy said so. */
    BLOCKED,

    /** The routing preset sends everything direct; the tunnel is not the point. */
    DIRECT,

    /** A captive portal is intercepting traffic. */
    PORTAL,

    /** The device clock is far enough off to break TLS. */
    CLOCK_SKEW,

    /** The subscription's expiry date has passed. */
    EXPIRED,

    /** The subscription's traffic allowance is spent. */
    QUOTA_EXHAUSTED,

    /** Nothing wrong, nothing connected. */
    OFF,
}

/** The one thing a tap on the ring does, per state. */
enum class PowerAction {
    CONNECT,
    DISCONNECT,
    /** Bring the tunnel back: the self-heal ladder, from its first step. */
    RETRY,
    OPEN_NODES,
    OPEN_DIAGNOSTICS,
    OPEN_VPN_SETTINGS,
    OPEN_SETTINGS,
    /** Nothing to do but wait; the ring stays tappable but inert. */
    WAIT,
}

/**
 * The resolved face.
 *
 * [repair] is the pill the card shows; [secondary] is the quieter second way
 * out. Both are null when the state has nothing to fix.
 */
data class PowerFace(
    val state: PowerState,
    val primary: PowerAction,
    val repair: PowerAction? = null,
    val secondary: PowerAction? = null,
    val verified: Boolean = false,
)

/**
 * The facts the resolver is allowed to see.
 *
 * Everything defaults to "unknown is fine": a caller that cannot answer a
 * question passes the neutral value and the resolver picks a state that is
 * still true. The T2 probes (portal, clock) and T4 quota feed their flags
 * here; until they exist, they are false and their states are unreachable.
 */
data class PowerInputs(
    val connection: ConnectionState = ConnectionState.DISCONNECTED,
    val busy: Boolean = false,
    /** The first read of the stored target and node list has not landed yet. */
    val loading: Boolean = false,
    val hasTarget: Boolean = false,
    val hasAnyNode: Boolean = false,
    val vpnPermissionGranted: Boolean = true,
    val vpnTaken: Boolean = false,
    val networkAvailable: Boolean = true,
    val notice: DashboardNotice? = null,
    /** A probe through the tunnel came back for this session. */
    val exitMeasured: Boolean = false,
    /** The probe ran and every endpoint failed. */
    val exitProbeFailed: Boolean = false,
    /** The routing preset is "everything direct". */
    val presetDirect: Boolean = false,
    val portalSuspected: Boolean = false,
    val clockSkewed: Boolean = false,
    val subscriptionExpired: Boolean = false,
    val quotaExhausted: Boolean = false,
)

/**
 * The precedence, in order, and why.
 *
 * A running tunnel is described by its health before its environment: "up but
 * broken" is more useful than "up but offline", because the first one is
 * actionable. A stopped tunnel is described by what stops it, most specific
 * first: no nodes, no target, a VPN conflict, no network, a reconnect in
 * flight, a missing permission, a direct preset, and finally plain off.
 */
fun resolvePowerFace(input: PowerInputs): PowerFace {
    if (input.connection == ConnectionState.CONNECTING) {
        return PowerFace(PowerState.STARTING, PowerAction.WAIT)
    }

    if (input.connection == ConnectionState.CONNECTED ||
        input.connection == ConnectionState.WARNING
    ) {
        if (input.presetDirect) {
            return PowerFace(PowerState.DIRECT, PowerAction.DISCONNECT)
        }
        if (input.connection == ConnectionState.WARNING || input.exitProbeFailed) {
            return PowerFace(
                state = PowerState.BROKEN,
                primary = PowerAction.RETRY,
                repair = PowerAction.RETRY,
                secondary = PowerAction.OPEN_DIAGNOSTICS,
            )
        }
        if (!input.networkAvailable) {
            return PowerFace(
                state = PowerState.WAITING_NETWORK,
                primary = PowerAction.WAIT,
                secondary = PowerAction.OPEN_DIAGNOSTICS,
            )
        }
        if (input.exitMeasured) {
            return PowerFace(PowerState.ON, PowerAction.DISCONNECT, verified = true)
        }
        return PowerFace(PowerState.VERIFYING, PowerAction.DISCONNECT)
    }

    // Disconnected, or blocked by the kill switch.
    // The first frame of a cold start has read nothing yet: an encrypted
    // database is still opening. Saying "no nodes" or "no node" here was the
    // false empty state the user saw for seconds before the data arrived.
    if (input.loading) {
        return PowerFace(PowerState.LOADING, PowerAction.WAIT)
    }
    // "No nodes" is a fact about the list, not about the target: a stored
    // target whose list has not been read yet (the frame after a cold start)
    // is still a target, and the ring must not offer to go and add nodes when
    // there is one selected.
    if (!input.hasAnyNode && !input.hasTarget) {
        return PowerFace(
            state = PowerState.NO_SERVERS,
            primary = PowerAction.OPEN_NODES,
            secondary = PowerAction.OPEN_SETTINGS,
        )
    }
    if (!input.hasTarget) {
        return PowerFace(PowerState.NO_TARGET, PowerAction.OPEN_NODES)
    }
    if (input.quotaExhausted) {
        return PowerFace(
            state = PowerState.QUOTA_EXHAUSTED,
            primary = PowerAction.OPEN_NODES,
            secondary = PowerAction.OPEN_DIAGNOSTICS,
        )
    }
    if (input.subscriptionExpired) {
        return PowerFace(
            state = PowerState.EXPIRED,
            primary = PowerAction.OPEN_NODES,
            secondary = PowerAction.OPEN_DIAGNOSTICS,
        )
    }
    if (input.vpnTaken) {
        return PowerFace(
            state = PowerState.VPN_TAKEN,
            primary = PowerAction.OPEN_VPN_SETTINGS,
            secondary = PowerAction.OPEN_DIAGNOSTICS,
        )
    }
    if (!input.networkAvailable) {
        return PowerFace(
            state = PowerState.OFFLINE,
            primary = PowerAction.WAIT,
            secondary = PowerAction.OPEN_DIAGNOSTICS,
        )
    }
    if (input.portalSuspected) {
        return PowerFace(
            state = PowerState.PORTAL,
            primary = PowerAction.OPEN_DIAGNOSTICS,
            secondary = PowerAction.CONNECT,
        )
    }
    if (input.clockSkewed) {
        return PowerFace(
            state = PowerState.CLOCK_SKEW,
            primary = PowerAction.OPEN_SETTINGS,
            secondary = PowerAction.OPEN_DIAGNOSTICS,
        )
    }
    if (input.notice is DashboardNotice.TunnelReconnecting ||
        input.notice is DashboardNotice.SwitchingNode
    ) {
        return PowerFace(
            state = PowerState.RECOVERING,
            primary = PowerAction.WAIT,
            secondary = PowerAction.OPEN_DIAGNOSTICS,
        )
    }
    if (input.connection == ConnectionState.BLOCKED) {
        // A blocking tunnel is not a lost one. The Kill Switch and the site
        // locks both leave a kernel running and refusing traffic on purpose;
        // calling that "the system revoked our tunnel" named a cause that did
        // not happen, and RETRY only put it back in the same state.
        val deliberate = input.notice is DashboardNotice.KillSwitchBlocking ||
            input.notice is DashboardNotice.SiteLocksBlocking ||
            input.notice is DashboardNotice.SiteLocksBlockFailed ||
            input.notice is DashboardNotice.KillSwitchFailed
        if (deliberate) {
            return PowerFace(
                state = PowerState.BLOCKED,
                primary = PowerAction.OPEN_SETTINGS,
                secondary = PowerAction.OPEN_DIAGNOSTICS,
            )
        }
        return PowerFace(
            state = PowerState.VPN_LOST,
            primary = PowerAction.RETRY,
            repair = PowerAction.RETRY,
            secondary = PowerAction.OPEN_DIAGNOSTICS,
        )
    }
    if (!input.vpnPermissionGranted) {
        return PowerFace(PowerState.VPN_DENIED, PowerAction.CONNECT)
    }
    // DIRECT is a fact about a running tunnel whose preset forwards nothing,
    // not about the stored preset alone. Treating it as a stopped state made
    // the ring's documented DISCONNECT action run the connect path — without
    // the consent request — so under Global direct a tap did nothing.
    return PowerFace(PowerState.OFF, PowerAction.CONNECT)
}
