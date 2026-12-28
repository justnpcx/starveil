package com.justnpcx.starveil.feature.ssh.ui.terminal

/**
 * OSC 52 clipboard-write policy. Default-off is enforced by the caller passing
 * the host's effective flag; read requests are always refused. Accepted writes
 * are capped at 64 KiB each and 10 per rolling 60 seconds; overflow drops the
 * write and returns notify=true at most once per 60-second window so toasts do
 * not flood.
 */
sealed interface Osc52Decision {
    data object IgnoredDisabled : Osc52Decision
    data object IgnoredReadRequest : Osc52Decision
    data class Dropped(val notify: Boolean) : Osc52Decision
    data class Write(val text: String) : Osc52Decision
}

class Osc52Policy(
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val maxBytes: Int = 64 * 1024,
    private val maxWritesPerWindow: Int = 10,
    private val windowMs: Long = 60_000L,
) {
    private val acceptedAt = ArrayDeque<Long>()
    private var lastDropNoticeAt: Long? = null

    fun evaluate(enabled: Boolean, data: String): Osc52Decision {
        if (data == "?") return Osc52Decision.IgnoredReadRequest
        if (!enabled) return Osc52Decision.IgnoredDisabled
        val now = clock()
        prune(now)
        if (data.toByteArray(Charsets.UTF_8).size > maxBytes) return drop(now)
        if (acceptedAt.size >= maxWritesPerWindow) return drop(now)
        acceptedAt.addLast(now)
        return Osc52Decision.Write(data)
    }

    private fun prune(now: Long) {
        while (acceptedAt.isNotEmpty() && now - acceptedAt.first() >= windowMs) {
            acceptedAt.removeFirst()
        }
    }

    private fun drop(now: Long): Osc52Decision.Dropped {
        val last = lastDropNoticeAt
        val notify = last == null || now - last >= windowMs
        if (notify) lastDropNoticeAt = now
        return Osc52Decision.Dropped(notify)
    }
}
