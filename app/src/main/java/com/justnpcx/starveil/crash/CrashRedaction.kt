package com.justnpcx.starveil.crash

import com.justnpcx.starveil.core.data.diagnostics.Redactor

/**
 * Removes anything from a crash report that identifies a node or a credential.
 *
 * This app's exceptions are full of exactly the strings that must not leave the
 * device: a dial failure names the node's address, a parse failure quotes the
 * link it could not parse, and a config error can carry a UUID. Sentry would
 * happily store all of it, and the report is not something the user can review
 * before it goes.
 *
 * So the rule is by shape, not by key: whatever looks like a share link, a URL,
 * a UUID, an IP address or a long key is replaced, wherever it appears. That
 * over-redacts occasionally — a URL in a message that would have been useful —
 * and that is the correct direction to be wrong in.
 *
 * Pure and free of the SDK, so the rules can be tested without a DSN, a network
 * or a crash.
 */
object CrashRedaction {

    /**
     * The rules are [Redactor]'s, shared with the diagnostic bundle and the
     * doctor report. A crash reporter with its own copy is a second place to
     * forget a rule, and a crash report is the one artefact the user never
     * reviews before it leaves.
     */
    fun scrub(text: String): String = Redactor.scrub(text)
}
