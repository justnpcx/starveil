package com.justnpcx.starveil.core.data.diagnostics.probes

import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What the clock probe concluded. */
enum class ClockVerdict {
    /** The server's clock and ours agree within the threshold. */
    OK,

    /** They differ by more than the threshold: TLS will fail in confusing ways. */
    SKEWED,

    /** The probe could not get an answer; that is not a verdict about the clock. */
    UNKNOWN,
}

data class ClockResult(
    val verdict: ClockVerdict,
    /** Server time minus device time, in ms; null when unknown. */
    val skewMs: Long? = null,
    /** The endpoint that answered, for the report. */
    val endpoint: String? = null,
)

/**
 * Compares the device clock with an HTTP server's `Date` header.
 *
 * A phone whose clock is minutes off cannot complete a TLS handshake, and the
 * error it shows ("certificate not yet valid") says nothing about the clock.
 * Two minutes is the threshold: below it a handshake still works, above it the
 * failure is worth naming.
 *
 * The probe is deliberately a plain request with a short timeout. It is not a
 * time service: the `Date` header has one-second resolution, which is far more
 * than enough to catch a clock that is minutes or hours wrong.
 */
@Singleton
open class ClockProbe @Inject constructor() {

    open suspend fun probe(): ClockResult = withContext(Dispatchers.IO) {
        for (endpoint in ENDPOINTS) {
            val result = try {
                val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "HEAD"
                    connectTimeout = TIMEOUT_MS
                    readTimeout = TIMEOUT_MS
                    instanceFollowRedirects = false
                    useCaches = false
                }
                try {
                    connection.responseCode
                    val serverMs = connection.getHeaderFieldDate("Date", -1L)
                    if (serverMs <= 0L) {
                        null
                    } else {
                        classify(serverMs, System.currentTimeMillis(), endpoint = endpoint)
                    }
                } finally {
                    connection.disconnect()
                }
            } catch (e: Exception) {
                null
            }
            if (result != null) return@withContext result
        }
        ClockResult(ClockVerdict.UNKNOWN)
    }

    companion object {
        const val THRESHOLD_MS = 120_000L
        const val TIMEOUT_MS = 5_000

        /** HTTPS only: an HTTP `Date` can be rewritten by a captive portal. */
        val ENDPOINTS = listOf(
            "https://connectivitycheck.gstatic.com/generate_204",
            "https://www.cloudflare.com/cdn-cgi/trace",
        )

        fun classify(
            serverEpochMs: Long,
            deviceEpochMs: Long,
            thresholdMs: Long = THRESHOLD_MS,
            endpoint: String? = null,
        ): ClockResult {
            val skew = serverEpochMs - deviceEpochMs
            val verdict = if (kotlin.math.abs(skew) >= thresholdMs) {
                ClockVerdict.SKEWED
            } else {
                ClockVerdict.OK
            }
            return ClockResult(verdict, skew, endpoint)
        }
    }
}
