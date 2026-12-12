package com.justnpcx.starveil.core.data.diagnostics.doctor

import com.justnpcx.starveil.core.data.diagnostics.Redactor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * What the doctor found, in the order a reader needs it.
 *
 * The report is the shareable form: findings sorted by severity, each with its
 * cause and the remedy that answers it, and every line passed through
 * [Redactor] before it leaves. An empty report says so in words — a blank page
 * reads as a failure of the report, not as an all-clear.
 *
 * Pure: no clock, no repository, no Android. The timestamp is a parameter so a
 * test can fix it.
 */
class DiagnosticReport private constructor(
    val findings: List<Finding>,
    private val remedies: Map<String, Remedy>,
) {

    /** Findings ordered critical first, then by id so two runs agree. */
    val ordered: List<Finding> = findings.sortedWith(
        compareByDescending<Finding> { it.severity }.thenBy { it.id },
    )

    /**
     * The remedies "fix everything" may run, in the order the findings raise
     * them, each once.
     *
     * Only [RemedyKind.AUTO]: a system setting is a link the user follows, and
     * manual advice is not a plan step.
     */
    fun autoRemedies(): List<Remedy> {
        val seen = LinkedHashSet<String>()
        val plan = mutableListOf<Remedy>()
        for (finding in ordered) {
            val id = finding.remedyId ?: continue
            val remedy = remedies[id] ?: continue
            if (remedy.kind != RemedyKind.AUTO) continue
            if (seen.add(remedy.id)) plan += remedy
        }
        return plan
    }

    fun render(
        nowMs: Long = System.currentTimeMillis(),
        /**
         * Exact strings that must not survive — node servers, UUIDs, passwords.
         *
         * The shape rules in [Redactor] catch addresses, links and credentials
         * that look like themselves; this list catches the device's own values
         * even when a finding quotes them in a form the patterns miss.
         */
        secrets: Collection<String> = emptyList(),
    ): String {
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US).format(Date(nowMs))
        val text = buildString {
            appendLine("Starveil doctor report")
            appendLine("generated=$stamp")
            appendLine("findings=" + findings.size)
            appendLine()
            appendLine("--- findings ---")
            if (findings.isEmpty()) {
                appendLine("No problem found.")
            } else {
                for (finding in ordered) {
                    appendLine("[" + finding.severity.name + "] " + finding.title)
                    appendLine("  cause: " + finding.cause)
                    val remedy = finding.remedyId?.let { remedies[it] }
                    if (remedy != null) {
                        appendLine("  fix: " + remedy.title + remedy.describe())
                    }
                }
            }
            if (remedies.isNotEmpty()) {
                appendLine()
                appendLine("--- remedies ---")
                for (remedy in remedies.values.sortedBy { it.id }) {
                    appendLine(remedy.id + ": " + remedy.title + remedy.describe())
                }
            }
        }
        return Redactor.scrub(text, secrets)
    }

    private fun Remedy.describe(): String = buildString {
        append(" (")
        append(
            when (kind) {
                RemedyKind.AUTO -> "auto"
                RemedyKind.SYSTEM -> "system"
                RemedyKind.MANUAL -> "manual"
            },
        )
        if (reach == RemedyReach.SYSTEM) append(", system settings")
        if (undoable) append(", undoable")
        if (settleMs > 0) append(", settles in " + settleMs + "ms")
        append(")")
    }

    companion object {
        fun of(findings: List<Finding>, remedies: List<Remedy>): DiagnosticReport =
            DiagnosticReport(findings, remedies.associateBy { it.id })
    }
}
