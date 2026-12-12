package com.justnpcx.starveil.core.data.diagnostics

import com.justnpcx.starveil.core.data.geo.DnsSnapshot
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Everything the diagnostic bundle says, as plain values.
 *
 * The builder takes primitives rather than repositories on purpose: the same
 * function runs in a test with a fixed input, and a test is the only way to
 * prove that the redaction list is complete.
 */
data class DiagnosticInput(
    val appVersion: String,
    val kernelVersion: String,
    val androidSdk: Int,
    val dns: DnsSnapshot,
    /** Epoch millis of the last leak self-check; 0 when it never ran. */
    val leakCheckedAtMs: Long,
    val leakLeaking: Boolean,
    val nodeCount: Int,
    val groupCount: Int,
    val ruleCount: Int,
    val routePreset: String,
    val killSwitchMode: String,
    val localApiEnabled: Boolean,
    val perAppDirectCount: Int,
    val dnsMetricsEnabled: Boolean,
    /** Already-redacted kernel log lines, oldest first. */
    val logLines: List<String>,
    /**
     * Exact strings that must not survive: node servers, subscription URLs,
     * the local API token. The patterns in [DiagnosticBundle] catch the shapes;
     * this list catches this device's own values.
     */
    val secrets: Collection<String>,
)

/**
 * The text a user pastes into a GitHub issue.
 *
 * ## What is deliberately absent
 *
 * Node links, passwords, UUIDs, tokens, subscription URLs, node server
 * addresses and the local API token. Those are removed twice: [scrub] deletes
 * every exact value the caller names, then removes anything shaped like a
 * link, a URL, a credential, a UUID, or an IP address.
 *
 * The bundle is built from counts and versions, never from the profile table,
 * so most of those values are never in the text to begin with. The log section
 * is the one place they can arrive from, which is why it goes through the same
 * scrub.
 *
 * ## What is deliberately present
 *
 * The leak self-check's own limitation is written into the bundle, not just
 * the screen: the app is excluded from its own tunnel, so a "no leak" result
 * cannot prove anything about DNS or IP leakage, and the bundle must not read
 * as a clean bill of health when it travels without the app around it.
 */
object DiagnosticBundle {

    fun build(input: DiagnosticInput, nowMs: Long = System.currentTimeMillis()): String {
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US).format(Date(nowMs))
        val leak = when {
            input.leakCheckedAtMs == 0L -> "never run"
            input.leakLeaking -> "leak found at " + formatTime(input.leakCheckedAtMs)
            else -> "no leak found at " + formatTime(input.leakCheckedAtMs)
        }
        val text = buildString {
            appendLine("Starveil diagnostic bundle")
            appendLine("generated=$stamp")
            appendLine("app=" + input.appVersion)
            appendLine("kernel=" + input.kernelVersion)
            appendLine("android_sdk=" + input.androidSdk)
            appendLine()
            appendLine("--- configuration summary (counts only) ---")
            appendLine("nodes=" + input.nodeCount)
            appendLine("groups=" + input.groupCount)
            appendLine("rules=" + input.ruleCount)
            appendLine("route_preset=" + input.routePreset)
            appendLine("kill_switch=" + input.killSwitchMode)
            appendLine("local_api=" + if (input.localApiEnabled) "on" else "off")
            appendLine("per_app_direct=" + input.perAppDirectCount)
            appendLine("dns_sampling=" + if (input.dnsMetricsEnabled) "on" else "off")
            appendLine()
            appendLine("--- DNS (GeoIP probe, not tunnel DNS) ---")
            appendLine(
                "samples=" + input.dns.samples +
                    " p50=" + input.dns.p50Ms + "ms" +
                    " p95=" + input.dns.p95Ms + "ms" +
                    " fallback=" + input.dns.fallbackPct + "%" +
                    " cache=" + input.dns.cacheHitPct + "%",
            )
            appendLine("note=these are the app's own DoH lookups for node hostnames; they say nothing about DNS inside the tunnel")
            appendLine()
            appendLine("--- leak self-check ---")
            appendLine("result=" + leak)
            appendLine("note=the app is excluded from its own tunnel, so this cannot prove that DNS or IP does not leak; it only reports what it can see")
            appendLine()
            appendLine("--- recent kernel log (last " + input.logLines.size + " lines, redacted) ---")
            input.logLines.forEach { appendLine(it) }
        }
        return scrub(text, input.secrets)
    }

    private fun formatTime(epochMs: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(epochMs))

    /**
     * Removes what must not leave the device.
     *
     * The rules live in [Redactor], which the doctor report and the crash
     * reporter also use: one implementation, so a rule cannot be improved in
     * one report and forgotten in another.
     */
    fun scrub(text: String, secrets: Collection<String>): String =
        Redactor.scrub(text, secrets)
}
