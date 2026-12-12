package com.justnpcx.starveil.core.data.diagnostics

/**
 * The one place text is stripped before it leaves the device.
 *
 * Two reports used to carry their own rules — the diagnostic bundle and the
 * crash reporter — and two rule sets is one rule set that can be forgotten.
 * The rules are by shape, not by key: whatever looks like a share link, a URL,
 * a credential, a UUID, an address or a long key is replaced, wherever it
 * appears. That over-redacts occasionally, and that is the correct direction
 * to be wrong in.
 *
 * Exact values the caller names are removed first, longest first, so a server
 * that is a prefix of a subscription URL does not leave a fragment behind.
 */
object Redactor {

    fun scrub(text: String, secrets: Collection<String> = emptyList()): String {
        var out = text
        secrets
            .filter { it.length >= MIN_SECRET_LENGTH }
            .sortedByDescending { it.length }
            .forEach { secret -> out = out.replace(secret, "[redacted]") }

        out = LINK.replace(out, "[redacted link]")
        out = URL.replace(out, "[redacted url]")
        out = BEARER.replace(out, "Bearer [redacted]")
        // JSON first: the key and its quoted value are one token, and the
        // generic rule below would leave the closing quote behind.
        out = JSON_CREDENTIAL.replace(out) { match ->
            "\"" + match.groupValues[1] + "\":\"[redacted]\""
        }
        out = CREDENTIAL.replace(out) { match -> match.groupValues[1] + "=[redacted]" }
        out = UUID.replace(out, "[redacted uuid]")
        out = IPV4.replace(out, "[redacted address]")
        out = HOSTNAME.replace(out, "[redacted host]")
        out = BRACKETED_IPV6.replace(out, "[redacted address]")
        out = IPV6.replace(out, "[redacted address]")
        out = LONG_KEY.replace(out, "[redacted secret]")
        return out
    }

    /** Short strings would match everywhere; nothing that short is a secret. */
    private const val MIN_SECRET_LENGTH = 4

    /**
     * Share links first: they embed a UUID, an address and often a name, and
     * replacing the link as a whole is the only way to be sure of all three.
     */
    private val LINK = Regex(
        "(?i)\\b(?:ss|ssr|vless|vmess|trojan|hysteria2?|hy2|tuic|wireguard|wg|socks5?)://\\S+",
    )

    /** A subscription URL is an ordinary https URL with a token in it, so every URL goes. */
    private val URL = Regex("(?i)https?://\\S+")

    private val BEARER = Regex("(?i)bearer\\s+\\S+")

    private val CREDENTIAL = Regex(
        "(?i)\\b(password|passwd|pwd|token|secret|uuid|private[_-]?key)\\b\\s*[=:]\\s*\\S+",
    )

    /**
     * The same names as a JSON pair, with the value quoted.
     *
     * `"password": "hunter2"` is one token to a reader and two to the generic
     * rule; replacing only the value left the key and a dangling quote in a
     * report, which is how a copied config kept half a credential.
     */
    private val JSON_CREDENTIAL = Regex(
        "\"(password|passwd|pwd|token|secret|uuid|private[_-]?key)\"\\s*:\\s*\"[^\"]*\"",
        RegexOption.IGNORE_CASE,
    )

    private val UUID = Regex(
        "\\b[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}\\b",
    )

    /** An address, with an optional port: `host:port` is how a dial error names a node. */
    private val IPV4 = Regex("\\b(?:\\d{1,3}\\.){3}\\d{1,3}(?::\\d{1,5})?\\b")

    /**
     * A bare host name. A node's server is often a name rather than an address,
     * and a finding that quotes it would put it in the report; over-redacting
     * a public service name is the cheaper mistake.
     *
     * Lower case only, which is what a host name is in practice and what keeps
     * a Java class ("java.lang.IllegalStateException") out of the rule. The
     * last label must be letters, so a version ("1.14.8") is not a host either.
     */
    private val HOSTNAME = Regex(
        // The lookahead stops a package prefix ("java.lang" in a class name)
        // from matching on its own: a host name is not followed by another dot.
        // Case-insensitive: a provider may publish `Example.COM`, and a host
        // name is not lower case by definition.
        // The labels before the last are case-insensitive; the last one must
        // be lower case, which is what keeps a Java class name
        // ("java.lang.IllegalStateException") out of the rule.
        "\\b(?i:(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)+)(?-i:[a-z]{2,24})\\b(?!\\.)",
    )

    /** Go writes an IPv6 endpoint as `[addr]:port`; catch the bracketed form first. */
    private val BRACKETED_IPV6 = Regex("\\[[0-9a-fA-F:]{4,}\\]")

    /**
     * Only forms that cannot be a clock time: eight groups, or anything with a
     * double colon. A looser pattern ate every "20:10:44" in the log.
     */
    private val IPV6 = Regex(
        "\\b(?:[0-9A-Fa-f]{1,4}:){7}[0-9A-Fa-f]{1,4}\\b|\\b(?:[0-9A-Fa-f]{1,4}:)+:(?:[0-9A-Fa-f]{1,4}(?::[0-9A-Fa-f]{1,4})*)?\\b",
    )

    /**
     * A base64 or hex key. Nothing in a log or a stack trace is this long
     * without punctuation, so the false-positive rate is low and the cost of
     * one is a slightly less readable line.
     *
     * Both alphabets: `+/` is standard base64, `-_` is base64url, and a REALITY
     * public key is the URL-safe kind.
     */
    private val LONG_KEY = Regex("\\b[A-Za-z0-9+/_-]{40,}={0,2}")
}
