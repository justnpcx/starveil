package com.justnpcx.starveil.core.model

import java.text.NumberFormat

/**
 * D: how a rule matcher is written for people.
 *
 * The stored matcher is a kind plus a bare value (see [RuleMatcher.encode]);
 * the list shows a compact notation instead of a `kind: value` sentence:
 *
 * - DOMAIN_SUFFIX → `*.example.com`
 * - DOMAIN        → `example.com`
 * - DOMAIN_KEYWORD → `*ads*`
 * - IP_CIDR       → `10.0.0.0/24` (the `/24` is self-explanatory)
 *
 * The star is display only; [RuleMatcher.encode] is unchanged.
 */
fun RuleMatcher.notation(): String = when (kind) {
    MatcherKind.DOMAIN_SUFFIX -> "*.$value"
    MatcherKind.DOMAIN -> value
    MatcherKind.DOMAIN_KEYWORD -> "*$value*"
    MatcherKind.IP_CIDR -> value
}

/** The display notation for a kind + stored value (no type prefix). */
fun ruleNotation(kind: MatcherKind, value: String): String = when (kind) {
    MatcherKind.DOMAIN_SUFFIX -> "*.$value"
    MatcherKind.DOMAIN -> value
    MatcherKind.DOMAIN_KEYWORD -> "*$value*"
    MatcherKind.IP_CIDR -> value
}

/**
 * D: strips the notation characters the user may type back off the value.
 *
 * The pipeline is trim → strip → validate → lowercase (domains) → save.
 * Stripping never changes the kind:
 *
 * - DOMAIN / DOMAIN_SUFFIX strip one leading `*.`; a value that is only stars
 *   (or empty after the strip) becomes empty, which validation treats as
 *   "required" rather than "invalid domain".
 * - DOMAIN_KEYWORD strips one leading and one trailing `*` (one layer only:
 *   `**a**` becomes `*a*`, displayed as `***a***`). An inner star is kept.
 * - IP_CIDR is not stripped at all, so a typed star fails CIDR validation.
 */
fun stripRuleInput(kind: MatcherKind, raw: String): String {
    val trimmed = raw.trim()
    return when (kind) {
        MatcherKind.DOMAIN_SUFFIX, MatcherKind.DOMAIN -> {
            val stripped = trimmed.removePrefix("*.")
            if (stripped.isEmpty() || stripped.all { it == '*' }) "" else stripped
        }
        MatcherKind.DOMAIN_KEYWORD -> {
            var value = trimmed
            if (value.startsWith("*")) value = value.substring(1)
            if (value.endsWith("*")) value = value.dropLast(1)
            value
        }
        MatcherKind.IP_CIDR -> trimmed
    }
}

/** The value that will be stored for [raw]: stripped, and lowercased for domains. */
fun normalizeRuleInput(kind: MatcherKind, raw: String): String {
    val stripped = stripRuleInput(kind, raw)
    return when (kind) {
        MatcherKind.DOMAIN, MatcherKind.DOMAIN_SUFFIX -> stripped.lowercase()
        MatcherKind.DOMAIN_KEYWORD, MatcherKind.IP_CIDR -> stripped
    }
}

/** Why a rule input cannot be saved, if it cannot. */
enum class RuleInputError { REQUIRED, INVALID_DOMAIN, INVALID_CIDR }

/**
 * D: validates the stripped value. Required wins over shape errors so that
 * `*`, `*.` and `**` under a domain kind read as "required", not "invalid".
 */
fun validateRuleInput(kind: MatcherKind, raw: String): RuleInputError? {
    val stripped = stripRuleInput(kind, raw)
    if (stripped.isEmpty()) return RuleInputError.REQUIRED
    return when (kind) {
        MatcherKind.DOMAIN, MatcherKind.DOMAIN_SUFFIX ->
            if (ruleHostValid(stripped)) null else RuleInputError.INVALID_DOMAIN
        MatcherKind.DOMAIN_KEYWORD -> null
        MatcherKind.IP_CIDR ->
            if (ruleCidrValid(stripped)) null else RuleInputError.INVALID_CIDR
    }
}

/** D: the preview line under the editor field; null when nothing would be saved. */
fun ruleInputPreview(kind: MatcherKind, raw: String): String? {
    val value = normalizeRuleInput(kind, raw)
    if (value.isEmpty()) return null
    return ruleNotation(kind, value)
}

/** A host name: letters, digits, dots and hyphens, no scheme and no port. */
private val RULE_HOST = Regex("^[A-Za-z0-9]([A-Za-z0-9.-]*[A-Za-z0-9])?$")

private val RULE_IPV4 =
    Regex("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})(/(\\d{1,2}))?$")

private fun ruleHostValid(value: String): Boolean =
    value.length <= 253 && RULE_HOST.matches(value) && !value.contains("..")

private fun ruleCidrValid(value: String): Boolean {
    val address = value.substringBefore('/')
    val prefixText = value.substringAfter('/', "")
    val prefix = prefixText.ifEmpty { null }?.toIntOrNull()
    if (prefixText.isNotEmpty() && prefix == null) return false

    RULE_IPV4.matchEntire(value)?.let { match ->
        val octets = (1..4).map { match.groupValues[it].toInt() }
        if (octets.any { it > 255 }) return false
        return (prefix ?: 32) in 0..32
    }
    if (!address.contains(':')) return false
    return runCatching {
        java.net.InetAddress.getByName(address) is java.net.Inet6Address &&
            (prefix ?: 128) in 0..128
    }.getOrDefault(false)
}

/** R-05: Unicode left-to-right isolate (LRI) and pop directional isolate (PDI). */
const val BIDI_ISOLATE_START: Char = '\u2066'
const val BIDI_ISOLATE_END: Char = '\u2069'

/**
 * R-05: wraps a technical token (rule notation, domain, CIDR) in an LTR
 * isolate so an RTL paragraph cannot reorder its leading/trailing stars,
 * dots or slashes. Display layer only: stored values and [notation] are
 * unchanged.
 */
fun isolateBidiToken(token: String): String =
    "$BIDI_ISOLATE_START$token$BIDI_ISOLATE_END"

/** R-05: drops isolate controls for TalkBack-facing clean strings and tests. */
fun stripBidiIsolates(text: String): String =
    text.replace(BIDI_ISOLATE_START.toString(), "").replace(BIDI_ISOLATE_END.toString(), "")

/**
 * D: middle ellipsis for rule notation.
 *
 * Unlike a node name, a rule notation carries meaning at its leading star
 * (`*.` / `*`) and at its tail (the end of the domain or the closing star of a
 * keyword), so a cut keeps the leading star plus at least 3 characters of head
 * and at least 3 characters of tail whenever the budget allows. Under 6 kept
 * characters it falls back to a balanced split of the body.
 */
fun notationEllipsis(text: String, maxCodePoints: Int): String {
    if (maxCodePoints <= 0) return ""
    val count = text.codePointCount(0, text.length)
    if (count <= maxCodePoints) return text
    if (maxCodePoints == 1) return "…"

    val prefix = when {
        text.startsWith("*.") -> "*."
        text.startsWith("*") -> "*"
        else -> ""
    }
    val budget = maxCodePoints - prefix.codePointCount(0, prefix.length)
    if (budget <= 0) return "…"
    if (budget == 1) return if (prefix.isEmpty()) "…" else prefix + "…"

    val keep = budget - 1
    val body = text.substring(prefix.length)
    val bodyCount = body.codePointCount(0, body.length)
    if (bodyCount <= keep) return text

    val headCount: Int
    val tailCount: Int
    if (keep < 6) {
        headCount = keep / 2
        tailCount = keep - headCount
    } else {
        val tail = maxOf(3, (3 * keep + 9) / 10)
        val head = (keep - tail).coerceAtLeast(3)
        headCount = head
        tailCount = keep - head
    }
    val headEnd = body.offsetByCodePoints(0, headCount.coerceIn(0, bodyCount))
    val tailStart = body.offsetByCodePoints(0, (bodyCount - tailCount).coerceIn(0, bodyCount))
    return prefix + body.substring(0, headEnd) + "…" + body.substring(tailStart)
}

/** D: hit counts are grouped in the reader's locale (1,234). */
fun formatRuleHits(hits: Long): String = NumberFormat.getIntegerInstance().format(hits)
