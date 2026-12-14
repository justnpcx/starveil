package com.justnpcx.starveil.core.data.geo

/**
 * One question: which country is this address in?
 *
 * A port rather than the concrete [GeoIpLookup] so a caller that only needs the
 * answer (the dashboard, labelling an exit) can be tested without an Android
 * context and the 11 MB database. Null means "not known"; it is never a guess.
 */
fun interface CountryLookup {
    fun countryCode(ip: String): String?
}
