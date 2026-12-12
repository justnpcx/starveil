package com.justnpcx.starveil.core.data.diagnostics.services

import com.justnpcx.starveil.core.model.LoopbackPorts
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/** One request, small enough to fake in a test. */
fun interface ServiceFetcher {
    suspend fun fetch(url: String): ServiceResponse
}

/** Turns a response into the one word the row shows. */
object ServiceClassifier {

    fun classify(service: ServiceDefinition, response: ServiceResponse): ServiceStatus {
        val code = response.statusCode
        return when {
            // 451 is the one status that means "not in this region" by itself.
            code == 451 -> ServiceStatus.UNSUPPORTED_REGION
            code in 200..299 -> {
                val host = hostOf(response.finalUrl)
                if (host == null || service.allowedHosts.any { host == it || host.endsWith(".$it") }) {
                    ServiceStatus.AVAILABLE
                } else {
                    // A 200 from somewhere else is a login wall or a local
                    // landing page, not the service.
                    ServiceStatus.RESTRICTED
                }
            }
            code == 401 || code == 407 -> ServiceStatus.RESTRICTED
            code == 403 -> ServiceStatus.BLOCKED
            code in 300..399 -> ServiceStatus.RESTRICTED
            code in 500..599 -> ServiceStatus.UNAVAILABLE
            else -> ServiceStatus.FAILED
        }
    }

    private fun hostOf(url: String): String? = runCatching {
        URL(url).host.lowercase()
    }.getOrNull()
}

/**
 * Checks the services through the tunnel.
 *
 * Every request leaves through the kernel's loopback SOCKS inbound
 * ([LoopbackPorts.DIAGNOSTIC_PROXY]), never through the physical network. The
 * app's own sockets are outside its own tun, so a bare `openConnection()`
 * measured the phone's direct route while the row claimed to describe the
 * current exit — and, with the tunnel down, sent plaintext DNS and SNI for
 * Google, YouTube, ChatGPT and Netflix straight out. The guard in [check]
 * makes "not connected" a refusal rather than a silent direct dial.
 *
 * Four at a time and a per-request deadline: the check is a diagnostic, not a
 * benchmark, and a list that takes half a minute is one nobody runs twice. The
 * deadline is a parameter so the tests do not have to wait five seconds.
 */
@Singleton
class ServiceChecker @Inject constructor() {

    suspend fun check(
        services: List<ServiceDefinition> = DEFAULT_SERVICES,
        fetcher: ServiceFetcher = HttpServiceFetcher(),
        perRequestTimeoutMs: Long = PER_REQUEST_TIMEOUT_MS,
        /** False makes the check a no-op: no tunnel, no dial. */
        tunnelUp: Boolean = true,
    ): List<ServiceResult> {
        // Defence in depth: the screen also disables the button, but a caller
        // that forgets must not turn a diagnostic into a direct request.
        if (!tunnelUp) return emptyList()
        return coroutineScope {
        val permits = Semaphore(MAX_CONCURRENT)
        services
            .map { service ->
                async {
                    permits.withPermit {
                        val started = System.nanoTime()
                        val outcome = try {
                            val response = withTimeout(perRequestTimeoutMs) {
                                fetcher.fetch(service.url)
                            }
                            ServiceResult(
                                service = service,
                                status = ServiceClassifier.classify(service, response),
                                latencyMs = elapsedMs(started),
                                detail = response.finalUrl.takeIf { it != service.url },
                            )
                        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                            ServiceResult(service, ServiceStatus.TIMEOUT, elapsedMs(started))
                        } catch (e: Exception) {
                            ServiceResult(
                                service,
                                ServiceStatus.FAILED,
                                elapsedMs(started),
                                e.message,
                            )
                        }
                        outcome
                    }
                }
            }
            .awaitAll()
            .sortedBy { services.indexOf(it.service) }
        }
    }

    private fun elapsedMs(startedNanos: Long): Long =
        (System.nanoTime() - startedNanos) / 1_000_000

    private companion object {
        const val MAX_CONCURRENT = 4
        const val PER_REQUEST_TIMEOUT_MS = 5_000L
    }
}

/**
 * The real request, through the kernel's loopback SOCKS inbound.
 *
 * Redirects are not followed: the location is the answer. A service that sends
 * you to a different host is restricted, and following the redirect would hide
 * that behind a 200.
 *
 * [proxy] is a constructor parameter so a test can assert that the production
 * default is the loopback SOCKS listener rather than
 * [Proxy.Type.DIRECT] — the leak this class exists to remove was a default,
 * not a branch.
 */
class HttpServiceFetcher(
    private val timeoutMs: Int = 5_000,
    internal val proxy: Proxy = Proxy(
        Proxy.Type.SOCKS,
        InetSocketAddress("127.0.0.1", LoopbackPorts.DIAGNOSTIC_PROXY),
    ),
) : ServiceFetcher {

    override suspend fun fetch(url: String): ServiceResponse = withContext(Dispatchers.IO) {
        val connection = (URL(url).openConnection(proxy) as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            instanceFollowRedirects = false
            useCaches = false
            setRequestProperty("User-Agent", "Mozilla/5.0 (Starveil doctor)")
        }
        try {
            val code = connection.responseCode
            val location = connection.getHeaderField("Location") ?: url
            val body = runCatching {
                connection.inputStream.bufferedReader().use { reader ->
                    val buffer = CharArray(BODY_LIMIT)
                    val read = reader.read(buffer)
                    if (read <= 0) "" else String(buffer, 0, read)
                }
            }.getOrDefault("")
            ServiceResponse(statusCode = code, finalUrl = location, bodyPrefix = body)
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val BODY_LIMIT = 512
    }
}
