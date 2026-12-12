package com.justnpcx.starveil.core.data.diagnostics.services

/**
 * Whether a service is usable through the current route.
 *
 * The first three are the answers a user can act on. The rest are the
 * distinctions the original design drew that this app can actually observe;
 * "originals only" and "coming soon" are catalogue states of a streaming
 * service, not something a request can reveal, so they are not modelled.
 */
enum class ServiceStatus {
    AVAILABLE,
    /** The service answered, but not for this route: a login wall or a redirect. */
    RESTRICTED,
    /** The service refused the request outright. */
    BLOCKED,
    /** The request never completed in time. */
    TIMEOUT,
    /** It answered with something unusable. */
    FAILED,
    /** The region is refused by law or by the service's own policy. */
    UNSUPPORTED_REGION,
    /**
     * The service answered, and said this looks like a proxy or VPN.
     *
     * Streaming services are the case: a residential check can pass while the
     * page still refuses to play. That is neither "blocked" (the request went
     * through) nor "restricted" (a login wall); it is the exit being named.
     */
    DISALLOWED_ISP,
    UNAVAILABLE,
}

/** One service, and the host its request must stay on. */
data class ServiceDefinition(
    val id: String,
    val label: String,
    val url: String,
    /** Hosts that count as "the service itself"; a redirect elsewhere is a restriction. */
    val allowedHosts: List<String>,
)

/** What a request came back with, small enough to classify without a parser. */
data class ServiceResponse(
    val statusCode: Int,
    val finalUrl: String,
    /** The first few hundred characters, for a redirect page that answers 200. */
    val bodyPrefix: String = "",
)

data class ServiceResult(
    val service: ServiceDefinition,
    val status: ServiceStatus,
    val latencyMs: Long,
    val detail: String? = null,
)

/** The default list. Adding one is adding a row here, nothing else. */
val DEFAULT_SERVICES: List<ServiceDefinition> = listOf(
    ServiceDefinition(
        id = "google",
        label = "Google",
        url = "https://www.google.com/generate_204",
        allowedHosts = listOf("google.com", "www.google.com"),
    ),
    ServiceDefinition(
        id = "youtube",
        label = "YouTube",
        url = "https://www.youtube.com/generate_204",
        allowedHosts = listOf("youtube.com", "www.youtube.com"),
    ),
    ServiceDefinition(
        id = "chatgpt",
        label = "ChatGPT",
        url = "https://chatgpt.com/robots.txt",
        allowedHosts = listOf("chatgpt.com", "chat.openai.com"),
    ),
    ServiceDefinition(
        id = "netflix",
        label = "Netflix",
        url = "https://www.netflix.com/title/81280792",
        allowedHosts = listOf("netflix.com", "www.netflix.com"),
    ),
)
