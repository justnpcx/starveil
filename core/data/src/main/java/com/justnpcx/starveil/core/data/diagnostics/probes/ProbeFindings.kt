package com.justnpcx.starveil.core.data.diagnostics.probes

import com.justnpcx.starveil.core.data.diagnostics.doctor.Finding
import com.justnpcx.starveil.core.data.diagnostics.doctor.Remedy
import com.justnpcx.starveil.core.data.diagnostics.doctor.RemedyKind
import com.justnpcx.starveil.core.data.diagnostics.doctor.RemedyReach
import com.justnpcx.starveil.core.data.diagnostics.doctor.Severity
import kotlin.math.abs

/**
 * What the probes found, and the remedies that answer them.
 *
 * The probes produce results; this is the one place that turns a result into a
 * finding, so the wording, the severity and the remedy id are decided once.
 * The remedy ids are the contract with T2d's "fix everything": it looks them
 * up in [REMEDIES], never at a call site.
 */
object ProbeFindings {

    const val REMEDY_RESTART_CORE = "restart-core"
    const val REMEDY_OPEN_DATE = "open-date-settings"
    const val REMEDY_SIGN_IN = "sign-in-to-network"
    const val REMEDY_EDIT_NODE = "edit-node"
    const val REMEDY_CHECK_NETWORK = "check-network"
    const val REMEDY_OPEN_VPN = "open-vpn-settings"
    const val REMEDY_OPEN_NETWORK = "open-network-settings"
    const val REMEDY_REVIEW_HOSTS = "review-hosts"
    const val REMEDY_OPEN_BATTERY = "open-battery-settings"

    val REMEDIES: List<Remedy> = listOf(
        Remedy(
            id = REMEDY_RESTART_CORE,
            title = "Restart the core",
            kind = RemedyKind.AUTO,
            settleMs = 3_000,
        ),
        Remedy(
            id = REMEDY_OPEN_DATE,
            title = "Open date and time settings",
            kind = RemedyKind.SYSTEM,
            reach = RemedyReach.SYSTEM,
        ),
        Remedy(
            id = REMEDY_SIGN_IN,
            title = "Sign in to the network",
            kind = RemedyKind.MANUAL,
        ),
        Remedy(
            id = REMEDY_EDIT_NODE,
            title = "Check the node's address and credentials",
            kind = RemedyKind.MANUAL,
        ),
        Remedy(
            id = REMEDY_CHECK_NETWORK,
            title = "Check the network",
            kind = RemedyKind.MANUAL,
        ),
        Remedy(
            id = REMEDY_OPEN_VPN,
            title = "Open VPN settings",
            kind = RemedyKind.SYSTEM,
            reach = RemedyReach.SYSTEM,
        ),
        Remedy(
            id = REMEDY_OPEN_NETWORK,
            title = "Open network settings",
            kind = RemedyKind.SYSTEM,
            reach = RemedyReach.SYSTEM,
        ),
        Remedy(
            id = REMEDY_REVIEW_HOSTS,
            title = "Review the hosts file",
            kind = RemedyKind.MANUAL,
        ),
        Remedy(
            id = REMEDY_OPEN_BATTERY,
            title = "Allow background running",
            kind = RemedyKind.SYSTEM,
            reach = RemedyReach.SYSTEM,
        ),
    )

    /** Null when the clock is fine or could not be read: not a finding. */
    fun clock(result: ClockResult): Finding? {
        if (result.verdict != ClockVerdict.SKEWED) return null
        val skew = result.skewMs ?: return null
        val minutes = abs(skew) / 60_000
        val direction = if (skew > 0) "behind" else "ahead of"
        return Finding(
            id = "clock-skew",
            severity = Severity.CRITICAL,
            title = "The device clock is wrong",
            cause = "It is $minutes min $direction the server; TLS handshakes will fail",
            remedyId = REMEDY_OPEN_DATE,
            args = listOf(minutes.toString(), if (skew > 0) "behind" else "ahead"),
        )
    }

    /** Null when nothing is intercepting. */
    fun portal(result: PortalResult): Finding? {
        if (result.verdict != PortalVerdict.PORTAL) return null
        val status = result.statusCode?.toString() ?: "a page"
        return Finding(
            id = "captive-portal",
            severity = Severity.CRITICAL,
            title = "A captive portal is intercepting traffic",
            cause = "The check answered $status instead of 204",
            remedyId = REMEDY_SIGN_IN,
            args = listOf(status),
        )
    }

    /** Null when the tunnel carries traffic. */
    fun path(result: PathResult): Finding? {
        if (result.verified) return null
        return Finding(
            id = "path-broken",
            severity = Severity.CRITICAL,
            title = "Traffic does not leave through the tunnel",
            cause = result.reason ?: "no exit answered through the tunnel",
            remedyId = REMEDY_RESTART_CORE,
        )
    }

    fun kernel(failure: KernelFailure, detail: String?): Finding = Finding(
        id = "kernel-" + failure.name.lowercase(),
        severity = if (failure == KernelFailure.UNKNOWN) Severity.WARNING else Severity.CRITICAL,
        title = failure.title(),
        cause = detail?.takeIf { it.isNotBlank() } ?: failure.explanation(),
        remedyId = failure.remedyId(),
    )

    private fun KernelFailure.title(): String = when (this) {
        KernelFailure.SERVER_DNS -> "The node's address did not resolve"
        KernelFailure.REFUSED -> "The node refused the connection"
        KernelFailure.TIMEOUT -> "The node did not answer in time"
        KernelFailure.RESET -> "The connection was reset"
        KernelFailure.TLS_HANDSHAKE -> "The TLS handshake failed"
        KernelFailure.AUTH_REJECTED -> "The node rejected the credentials"
        KernelFailure.UDP_BLOCKED -> "UDP is blocked on this path"
        KernelFailure.NO_UPSTREAM -> "No outbound could carry the traffic"
        KernelFailure.TUNNEL_TAKEN -> "The system took the tunnel away"
        KernelFailure.PORT_TAKEN -> "The tunnel's port is already in use"
        KernelFailure.CORE_BLOCKED -> "The core was not allowed to start"
        KernelFailure.UNKNOWN -> "The tunnel failed"
    }

    private fun KernelFailure.explanation(): String = when (this) {
        KernelFailure.SERVER_DNS -> "The kernel could not resolve the server name"
        KernelFailure.REFUSED -> "The server is up but is not listening on that port"
        KernelFailure.TIMEOUT -> "Nothing answered before the deadline"
        KernelFailure.RESET -> "The peer closed the connection mid-handshake"
        KernelFailure.TLS_HANDSHAKE -> "Certificate, SNI or the clock"
        KernelFailure.AUTH_REJECTED -> "The password, UUID or method does not match the server"
        KernelFailure.UDP_BLOCKED -> "QUIC or UDP is filtered on this network"
        KernelFailure.NO_UPSTREAM -> "The routing rules left nothing to send through"
        KernelFailure.TUNNEL_TAKEN -> "Another VPN or the system revoked it"
        KernelFailure.PORT_TAKEN -> "Another process holds the local port"
        KernelFailure.CORE_BLOCKED -> "The OS refused the tunnel or its socket"
        KernelFailure.UNKNOWN -> "The kernel did not name a reason"
    }

    private fun KernelFailure.remedyId(): String = when (this) {
        KernelFailure.SERVER_DNS -> REMEDY_CHECK_NETWORK
        KernelFailure.REFUSED,
        KernelFailure.TIMEOUT,
        KernelFailure.RESET,
        KernelFailure.TLS_HANDSHAKE,
        KernelFailure.AUTH_REJECTED,
        KernelFailure.UDP_BLOCKED,
        -> REMEDY_EDIT_NODE

        KernelFailure.NO_UPSTREAM,
        KernelFailure.TUNNEL_TAKEN,
        KernelFailure.PORT_TAKEN,
        KernelFailure.CORE_BLOCKED,
        KernelFailure.UNKNOWN,
        -> REMEDY_RESTART_CORE
    }
}
