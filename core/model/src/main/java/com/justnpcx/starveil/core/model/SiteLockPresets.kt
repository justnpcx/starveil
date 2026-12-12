package com.justnpcx.starveil.core.model

/**
 * One service a user can lock in one tap.
 *
 * [domains] are suffixes, matched after sniffing. [cidrs] are the service's
 * published address ranges, used when no name reaches the router — a literal
 * IP, ECH/DoH with no SNI, or a connection that beat the sniffer's deadline.
 * They are a fallback, not the primary match, and they are only listed where
 * the operator publishes ranges that belong to the service itself; a broad
 * CDN range would pin unrelated sites too.
 */
data class SiteLockPreset(
    val id: String,
    val label: String,
    val domains: List<String>,
    val cidrs: List<String> = emptyList(),
) {
    /** What "add this preset" writes into a lock: names first, then ranges. */
    val targets: List<String> get() = domains + cidrs
}

/**
 * The seven services the lock feature ships presets for.
 *
 * One table, so an update is one edit. The list follows `docs/25`; a name
 * that changes upstream is added here rather than typed on the device.
 */
object SiteLockPresets {

    val ALL: List<SiteLockPreset> = listOf(
        SiteLockPreset(
            id = "claude",
            label = "Claude",
            domains = listOf("claude.ai", "anthropic.com", "claudeusercontent.com"),
            // Anthropic's own published range.
            cidrs = listOf("160.79.104.0/23"),
        ),
        SiteLockPreset(
            id = "chatgpt",
            label = "ChatGPT",
            domains = listOf(
                "chatgpt.com",
                "chat.openai.com",
                "openai.com",
                "oaistatic.com",
                "oaiusercontent.com",
            ),
        ),
        SiteLockPreset(
            id = "gemini",
            label = "Gemini",
            domains = listOf(
                "gemini.google.com",
                "bard.google.com",
                "generativelanguage.googleapis.com",
            ),
            // Google-owned ranges. Broad, but every address in them is Google's.
            cidrs = listOf("142.250.0.0/15", "172.217.0.0/16", "216.58.192.0/19"),
        ),
        SiteLockPreset(
            id = "grok",
            label = "Grok",
            domains = listOf("grok.com", "x.ai", "api.x.ai"),
        ),
        SiteLockPreset(
            id = "perplexity",
            label = "Perplexity",
            domains = listOf("perplexity.ai"),
        ),
        SiteLockPreset(
            id = "deepseek",
            label = "DeepSeek",
            domains = listOf("deepseek.com", "chat.deepseek.com", "api.deepseek.com"),
        ),
        SiteLockPreset(
            id = "cursor",
            label = "Cursor",
            domains = listOf("cursor.com", "cursor.sh", "cursorapi.com"),
        ),
    )

    fun byId(id: String): SiteLockPreset? = ALL.firstOrNull { it.id == id }
}
