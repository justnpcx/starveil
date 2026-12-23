package com.justnpcx.starveil.core.model

/**
 * ISO country-code helpers.
 *
 * The UI shows a neutral two-letter code badge, not a regional-indicator flag:
 * flags are not rendered consistently across Android fonts and they were
 * repeated in every label. Only the validated code survives here.
 */
object CountryFlags {

    /** The trimmed uppercase ISO-3166 alpha-2 code, or null when not a valid code. */
    fun code(iso: String?): String? {
        val code = iso?.trim()?.uppercase() ?: return null
        if (code.length != 2 || !code.all { it in 'A'..'Z' }) return null
        return code
    }
}

/**
 * The name as the UI shows it. The stored name never changes, and no flag
 * prefix is added: the country badge lives in its own slot on the row.
 */
fun Profile.displayName(): String = name
