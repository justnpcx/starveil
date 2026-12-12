package com.justnpcx.starveil.core.data.diagnostics.services

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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
}
