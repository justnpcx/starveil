package com.justnpcx.starveil.core.model

/**
 * Ports the kernel listens on, on loopback only.
 *
 * Android keeps this app's own sockets outside its own tun, so a diagnostic
 * that must leave through the tunnel has no route to the node except a proxy
 * the kernel owns. These are contracts between the config builder (which
 * emits the listener) and the app-side client (which dials it), so they live
 * where both can see them.
 */
object LoopbackPorts {

    /**
     * The SOCKS inbound the doctor's service check dials.
     *
     * Distinct from the subscription fetcher's port: a diagnostic must work
     * whether or not the user opted into fetching subscriptions through the
     * tunnel. The inbound is emitted with every config (see
     * `ConfigBuilder.render`), because the check has to be usable at any time
     * the tunnel is up.
     */
    const val DIAGNOSTIC_PROXY = 2081

    /** The SOCKS5 inbound the SSH terminal dials (task book §ssh-in 单定义). */
    const val SSH_PROXY = 2082
}
