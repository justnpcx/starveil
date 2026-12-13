package com.justnpcx.starveil.core.data.diagnostics.probes

import com.justnpcx.starveil.core.data.diagnostics.doctor.Finding
import com.justnpcx.starveil.core.data.diagnostics.doctor.Severity

/**
 * What the environment looks like, as booleans and strings.
 *
 * The scanner reads the platform; these are the only facts the rules are
 * allowed to see, so the rules can be tested without a device.
 */
data class EnvironmentSignals(
    /** The device's default route is a VPN. It may or may not be ours. */
    val vpnActive: Boolean = false,
    /** The VPN on the default route is this app's own tunnel. */
    val ownTunnelActive: Boolean = false,
    /** The private DNS resolver in force, or null when it is off/opportunistic. */
    val privateDnsHost: String? = null,
    /** Non-default host mappings in /system/etc/hosts. */
    val hostsEntries: Int = 0,
    /** The OS is free to freeze this app in the background. */
    val batteryOptimized: Boolean = false,
)

/**
 * The environment findings, decided from the signals alone.
 *
 * None of these is a failure of the app: they are things outside it that can
 * make a working tunnel look broken, which is exactly what a doctor is for.
 */
object EnvironmentRules {

    fun evaluate(signals: EnvironmentSignals): List<Finding> = buildList {
        // Our own tunnel is the default route all day; reporting it as "another
        // VPN holds the tunnel" made the doctor cry wolf on every run.
        if (signals.vpnActive && !signals.ownTunnelActive) {
            add(
                Finding(
                    id = "env-vpn",
                    severity = Severity.INFO,
                    title = "A VPN is the device's active route",
                    cause = "If Starveil is not the one, another app holds the tunnel",
                    remedyId = ProbeFindings.REMEDY_OPEN_VPN,
                ),
            )
        }
        val host = signals.privateDnsHost
        if (!host.isNullOrBlank()) {
            add(
                Finding(
                    id = "env-private-dns",
                    severity = Severity.WARNING,
                    title = "Private DNS is on",
                    cause = "DNS-over-TLS to $host can bypass the tunnel's own resolver",
                    remedyId = ProbeFindings.REMEDY_OPEN_NETWORK,
                    args = listOf(host),
                ),
            )
        }
        if (signals.hostsEntries > 0) {
            add(
                Finding(
                    id = "env-hosts",
                    severity = Severity.WARNING,
                    title = "The hosts file overrides " + signals.hostsEntries + " names",
                    cause = "Those names resolve locally, inside and outside the tunnel",
                    remedyId = ProbeFindings.REMEDY_REVIEW_HOSTS,
                    args = listOf(signals.hostsEntries.toString()),
                ),
            )
        }
        if (signals.batteryOptimized) {
            add(
                Finding(
                    id = "env-battery",
                    severity = Severity.WARNING,
                    title = "Battery optimisation is on",
                    cause = "The OS may freeze the tunnel in the background",
                    remedyId = ProbeFindings.REMEDY_OPEN_BATTERY,
                ),
            )
        }
    }
}
