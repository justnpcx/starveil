package com.justnpcx.starveil.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.justnpcx.starveil.core.data.diagnostics.doctor.Finding
import com.justnpcx.starveil.core.data.diagnostics.doctor.Remedy
import com.justnpcx.starveil.core.data.diagnostics.doctor.Severity
import com.justnpcx.starveil.core.data.diagnostics.probes.ProbeFindings

/**
 * The doctor's words, in the page's language.
 *
 * The finding keeps its English title and cause: the copyable report is a
 * technical artifact and must read the same whoever copies it. The screen maps
 * the stable id and [Finding.args] to resources instead, so the card speaks
 * the UI's language without making the report locale-dependent.
 *
 * An id this build does not know falls back to the finding's own text — a
 * newer kernel failure still says something useful rather than an empty row.
 */
@Composable
internal fun findingTitle(finding: Finding): String = when (finding.id) {
    "clock-skew" -> stringResource(R.string.doctor_finding_clock_title)
    "captive-portal" -> stringResource(R.string.doctor_finding_portal_title)
    "path-broken" -> stringResource(R.string.doctor_finding_path_title)
    "env-vpn" -> stringResource(R.string.doctor_finding_vpn_title)
    "env-private-dns" -> stringResource(R.string.doctor_finding_private_dns_title)
    "env-hosts" -> stringResource(
        R.string.doctor_finding_hosts_title,
        finding.args.getOrNull(0).orEmpty(),
    )

    "env-battery" -> stringResource(R.string.doctor_finding_battery_title)
    else -> kernelTitle(finding.id) ?: finding.title
}

@Composable
internal fun findingCause(finding: Finding): String = when (finding.id) {
    "clock-skew" -> {
        val minutes = finding.args.getOrNull(0).orEmpty()
        if (finding.args.getOrNull(1) == "behind") {
            stringResource(R.string.doctor_finding_clock_behind, minutes)
        } else {
            stringResource(R.string.doctor_finding_clock_ahead, minutes)
        }
    }

    "captive-portal" -> stringResource(
        R.string.doctor_finding_portal_cause,
        finding.args.getOrNull(0).orEmpty(),
    )

    // The path probe's reason is the kernel's own sentence; translating it
    // would be inventing a diagnosis the kernel did not give.
    "path-broken" -> finding.cause
    "env-vpn" -> stringResource(R.string.doctor_finding_vpn_cause)
    "env-private-dns" -> stringResource(
        R.string.doctor_finding_private_dns_cause,
        finding.args.getOrNull(0).orEmpty(),
    )

    "env-hosts" -> stringResource(R.string.doctor_finding_hosts_cause)
    "env-battery" -> stringResource(R.string.doctor_finding_battery_cause)
    else -> kernelCause(finding.id) ?: finding.cause
}

@Composable
internal fun severityLabel(severity: Severity): String = when (severity) {
    Severity.CRITICAL -> stringResource(R.string.doctor_severity_critical)
    Severity.WARNING -> stringResource(R.string.doctor_severity_warning)
    Severity.INFO -> stringResource(R.string.doctor_severity_info)
}

@Composable
internal fun remedyTitle(remedy: Remedy): String = when (remedy.id) {
    ProbeFindings.REMEDY_RESTART_CORE -> stringResource(R.string.doctor_remedy_restart)
    ProbeFindings.REMEDY_OPEN_DATE -> stringResource(R.string.doctor_remedy_open_date)
    ProbeFindings.REMEDY_SIGN_IN -> stringResource(R.string.doctor_remedy_sign_in)
    ProbeFindings.REMEDY_EDIT_NODE -> stringResource(R.string.doctor_remedy_edit_node)
    ProbeFindings.REMEDY_CHECK_NETWORK -> stringResource(R.string.doctor_remedy_check_network)
    ProbeFindings.REMEDY_OPEN_VPN -> stringResource(R.string.doctor_remedy_open_vpn)
    ProbeFindings.REMEDY_OPEN_NETWORK -> stringResource(R.string.doctor_remedy_open_network)
    ProbeFindings.REMEDY_REVIEW_HOSTS -> stringResource(R.string.doctor_remedy_review_hosts)
    ProbeFindings.REMEDY_OPEN_BATTERY -> stringResource(R.string.doctor_remedy_open_battery)
    else -> remedy.title
}

@Composable
private fun kernelTitle(id: String): String? = when (id) {
    "kernel-server_dns" -> stringResource(R.string.doctor_kernel_server_dns_title)
    "kernel-refused" -> stringResource(R.string.doctor_kernel_refused_title)
    "kernel-timeout" -> stringResource(R.string.doctor_kernel_timeout_title)
    "kernel-reset" -> stringResource(R.string.doctor_kernel_reset_title)
    "kernel-tls_handshake" -> stringResource(R.string.doctor_kernel_tls_title)
    "kernel-auth_rejected" -> stringResource(R.string.doctor_kernel_auth_title)
    "kernel-udp_blocked" -> stringResource(R.string.doctor_kernel_udp_title)
    "kernel-no_upstream" -> stringResource(R.string.doctor_kernel_no_upstream_title)
    "kernel-tunnel_taken" -> stringResource(R.string.doctor_kernel_tunnel_taken_title)
    "kernel-port_taken" -> stringResource(R.string.doctor_kernel_port_taken_title)
    "kernel-core_blocked" -> stringResource(R.string.doctor_kernel_core_blocked_title)
    "kernel-unknown" -> stringResource(R.string.doctor_kernel_unknown_title)
    else -> null
}

@Composable
private fun kernelCause(id: String): String? = when (id) {
    "kernel-server_dns" -> stringResource(R.string.doctor_kernel_server_dns_cause)
    "kernel-refused" -> stringResource(R.string.doctor_kernel_refused_cause)
    "kernel-timeout" -> stringResource(R.string.doctor_kernel_timeout_cause)
    "kernel-reset" -> stringResource(R.string.doctor_kernel_reset_cause)
    "kernel-tls_handshake" -> stringResource(R.string.doctor_kernel_tls_cause)
    "kernel-auth_rejected" -> stringResource(R.string.doctor_kernel_auth_cause)
    "kernel-udp_blocked" -> stringResource(R.string.doctor_kernel_udp_cause)
    "kernel-no_upstream" -> stringResource(R.string.doctor_kernel_no_upstream_cause)
    "kernel-tunnel_taken" -> stringResource(R.string.doctor_kernel_tunnel_taken_cause)
    "kernel-port_taken" -> stringResource(R.string.doctor_kernel_port_taken_cause)
    "kernel-core_blocked" -> stringResource(R.string.doctor_kernel_core_blocked_cause)
    "kernel-unknown" -> stringResource(R.string.doctor_kernel_unknown_cause)
    else -> null
}
