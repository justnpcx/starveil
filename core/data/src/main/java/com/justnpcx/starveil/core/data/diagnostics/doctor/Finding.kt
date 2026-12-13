package com.justnpcx.starveil.core.data.diagnostics.doctor

/**
 * What the doctor found, as data.
 *
 * A finding is not a log line: it names a cause and, when the app can do
 * something about it, the remedy that answers it. The screen renders this;
 * the report serialises it; neither invents wording of its own.
 */
enum class Severity { INFO, WARNING, CRITICAL }

/**
 * How a remedy is applied.
 *
 * [AUTO] is the only kind "fix everything" may run on its own. [SYSTEM] leaves
 * the app (a system VPN setting, battery optimisation) and is therefore always
 * a link, never a silent jump. [MANUAL] is advice: the user has to do it.
 */
enum class RemedyKind { AUTO, SYSTEM, MANUAL }

/** Where a remedy acts, which is what makes [RemedyKind.SYSTEM] a link. */
enum class RemedyReach { APP, SYSTEM }

/**
 * One way to answer a finding.
 *
 * [settleMs] is how long the effect takes before it is worth re-checking; a
 * fix that is verified one second after it was applied reports its own
 * failure. [undoable] says whether the app can put it back, which is what the
 * UI uses to decide between "undo" and "you will have to change it back".
 */
data class Remedy(
    val id: String,
    val title: String,
    val kind: RemedyKind,
    val reach: RemedyReach = RemedyReach.APP,
    val undoable: Boolean = false,
    val settleMs: Long = 0L,
)

/**
 * One problem, its cause, and the remedy that answers it.
 *
 * [id] is stable so a dismissed finding stays dismissed across a re-check;
 * [remedyId] may be null for a finding that is informational only.
 *
 * [args] are the values a translated sentence needs (minutes, a status code, a
 * host, a count). The English [title] and [cause] stay as the report's text;
 * the screen renders the same fact from its id and these args, so the doctor
 * speaks the page's language without the report becoming locale-dependent.
 */
data class Finding(
    val id: String,
    val severity: Severity,
    val title: String,
    val cause: String,
    val remedyId: String? = null,
    val args: List<String> = emptyList(),
)
