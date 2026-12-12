package com.justnpcx.starveil.core.data.diagnostics.services

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import java.net.Proxy
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Test

class ServiceCheckerTest {

    private val google = DEFAULT_SERVICES.first { it.id == "google" }

    @Test
    fun `a 204 on the service's own host is available`() {
        val status = ServiceClassifier.classify(
            google,
            ServiceResponse(204, "https://www.google.com/generate_204"),
        )
        assertEquals(ServiceStatus.AVAILABLE, status)
    }

    @Test
    fun `a 200 from another host is a restriction, not the service`() {
        val status = ServiceClassifier.classify(
            google,
            ServiceResponse(200, "https://portal.example.net/login"),
        )
        assertEquals(ServiceStatus.RESTRICTED, status)
    }

    @Test
    fun `a 200 page that names a proxy is a disallowed ISP`() {
        val status = ServiceClassifier.classify(
            google,
            ServiceResponse(
                200,
                google.url,
                "You seem to be using an unblocker or proxy. Please turn off any of these services.",
            ),
        )
        assertEquals(ServiceStatus.DISALLOWED_ISP, status)
    }

    @Test
    fun `a 200 page that refuses the country is a region refusal`() {
        val status = ServiceClassifier.classify(
            google,
            ServiceResponse(200, google.url, "This service is not available in your country."),
        )
        assertEquals(ServiceStatus.UNSUPPORTED_REGION, status)
    }

    @Test
    fun `the proxy verdict wins over the region sentence it also carries`() {
        val status = ServiceClassifier.classify(
            google,
            ServiceResponse(
                200,
                google.url,
                "You seem to be using a proxy. Some titles are not available in your region.",
            ),
        )
        assertEquals(ServiceStatus.DISALLOWED_ISP, status)
    }

    @Test
    fun `an ordinary page is still available`() {
        val status = ServiceClassifier.classify(
            google,
            ServiceResponse(200, google.url, "<html><body>hello</body></html>"),
        )
        assertEquals(ServiceStatus.AVAILABLE, status)
    }

    @Test
    fun `refused, region-locked and broken map to their own words`() {
        assertEquals(
            ServiceStatus.BLOCKED,
            ServiceClassifier.classify(google, ServiceResponse(403, google.url)),
        )
        assertEquals(
            ServiceStatus.UNSUPPORTED_REGION,
            ServiceClassifier.classify(google, ServiceResponse(451, google.url)),
        )
        assertEquals(
            ServiceStatus.RESTRICTED,
            ServiceClassifier.classify(google, ServiceResponse(302, "https://x.example")),
        )
        assertEquals(
            ServiceStatus.UNAVAILABLE,
            ServiceClassifier.classify(google, ServiceResponse(503, google.url)),
        )
    }

    @Test
    fun `results keep the list's order`() = runBlocking {
        val results = ServiceChecker().check(
            services = DEFAULT_SERVICES,
            fetcher = { url -> ServiceResponse(204, url) },
        )
        assertEquals(DEFAULT_SERVICES.map { it.id }, results.map { it.service.id })
    }

    @Test
    fun `a request past the deadline is a timeout, not a failure`() = runBlocking {
        val results = ServiceChecker().check(
            services = listOf(google),
            fetcher = {
                delay(500)
                ServiceResponse(204, google.url)
            },
            perRequestTimeoutMs = 50,
        )
        assertEquals(ServiceStatus.TIMEOUT, results.single().status)
    }

    @Test
    fun `a throwing fetcher is a failure with its message`() = runBlocking {
        val results = ServiceChecker().check(
            services = listOf(google),
            fetcher = { throw java.io.IOException("no route") },
        )
        assertEquals(ServiceStatus.FAILED, results.single().status)
        assertEquals("no route", results.single().detail)
    }

    @Test
    fun `no more than four requests are in flight`() = runBlocking {
        val inFlight = AtomicInteger()
        val peak = AtomicInteger()
        val services = (1..10).map { index ->
            google.copy(id = "g" + index, label = "G" + index, url = "https://www.google.com/" + index)
        }
        ServiceChecker().check(
            services = services,
            fetcher = {
                val now = inFlight.incrementAndGet()
                peak.updateAndGet { maxOf(it, now) }
                delay(20)
                inFlight.decrementAndGet()
                ServiceResponse(204, it)
            },
        )
        assertTrue(peak.get() <= 4)
    }

    @Test
    fun `with the tunnel down the check does not dial at all`() = runBlocking {
        val calls = AtomicInteger()
        val results = ServiceChecker().check(
            services = DEFAULT_SERVICES,
            fetcher = {
                calls.incrementAndGet()
                ServiceResponse(204, it)
            },
            tunnelUp = false,
        )
        assertTrue(results.isEmpty())
        assertEquals(0, calls.get())
    }

    /**
     * The production fetcher's route is the loopback SOCKS inbound, not the
     * physical network. Asserting the proxy here is what keeps a future edit
     * from quietly restoring the direct dial that leaked DNS and SNI.
     */
    @Test
    fun `the real fetcher dials the loopback SOCKS inbound`() {
        val proxy = HttpServiceFetcher().proxy
        assertEquals(Proxy.Type.SOCKS, proxy.type())
        assertEquals("127.0.0.1", (proxy.address() as java.net.InetSocketAddress).hostString)
        assertEquals(
            com.justnpcx.starveil.core.model.LoopbackPorts.DIAGNOSTIC_PROXY,
            (proxy.address() as java.net.InetSocketAddress).port,
        )
        assertFalse(proxy == Proxy.NO_PROXY)
    }
}
