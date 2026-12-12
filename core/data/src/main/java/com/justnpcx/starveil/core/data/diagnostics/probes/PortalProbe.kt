package com.justnpcx.starveil.core.data.diagnostics.probes

import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What the portal probe concluded. */
enum class PortalVerdict {
    /** The endpoint answered exactly 204: nothing is intercepting. */
    OPEN,

    /** Something answered that is not the endpoint: a sign-in page. */
    PORTAL,

    /** No answer at all. Not evidence of a portal. */
    FAILED,
}

data class PortalResult(
    val verdict: PortalVerdict,
    val statusCode: Int? = null,
)

/**
 * Looks for a captive portal.
 *
 * The endpoint is plain HTTP and answers 204 with no body. A portal intercepts
 * the request and returns its own page, so anything that is not 204 — including
 * 200 with a sign-in form, a 302 to a portal host, or 511 — is a portal. HTTPS
 * cannot be used: it would fail the handshake instead of showing the page.
 *
 * With the tunnel up the request goes through it, so a portal on the local
 * network is invisible; the probe is meaningful when the tunnel is down.
 */
@Singleton
open class PortalProbe @Inject constructor() {

    open suspend fun probe(): PortalResult = withContext(Dispatchers.IO) {
        try {
            val connection = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                instanceFollowRedirects = false
                useCaches = false
            }
            try {
                val status = connection.responseCode
                PortalResult(classify(status), status)
            } finally {
                connection.disconnect()
            }
        } catch (e: Exception) {
            PortalResult(PortalVerdict.FAILED)
        }
    }

    companion object {
        const val TIMEOUT_MS = 5_000
        const val ENDPOINT = "http://connectivitycheck.gstatic.com/generate_204"

        fun classify(statusCode: Int): PortalVerdict = when (statusCode) {
            204 -> PortalVerdict.OPEN
            // 511 is the "network authentication required" a portal may use.
            511 -> PortalVerdict.PORTAL
            in 200..399 -> PortalVerdict.PORTAL
            else -> PortalVerdict.FAILED
        }
    }
}
