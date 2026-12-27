package com.justnpcx.starveil.feature.ssh.connect

/** What the remote host offers for keeping a session alive across drops. */
enum class Multiplexer {
    TMUX,
    SCREEN,
    /** Neither: the connection degrades to a plain shell; banner says so. */
    NONE,
}

/** Result of the exec-channel probe (`command -v tmux`, then `screen`). */
sealed interface ProbeResult {
    data class Detected(val multiplexer: Multiplexer, val atMs: Long) : ProbeResult
    data class Failed(val reason: String, val atMs: Long) : ProbeResult
}

/**
 * tmux / screen / none policy (task book §服务端不死 / B-7).
 */
object MultiplexerPolicy {
    const val PROBE_TIMEOUT_MS = 5_000L
    const val PROBE_TMUX_COMMAND = "command -v tmux"
    const val PROBE_SCREEN_COMMAND = "command -v screen"

    private val SESSION_NAME = Regex("[A-Za-z0-9_-]{1,32}")

    fun isValidSessionName(name: String): Boolean = SESSION_NAME.matches(name)

    /**
     * Sanitises a configured base session name into the whitelist; invalid
     * characters are replaced, an empty result falls back to `starveil`.
     */
    fun sanitizeSessionName(raw: String): String {
        val replaced = raw.trim().map { ch ->
            if (ch.isLetterOrDigit() && ch.code < 128 || ch == '_' || ch == '-') ch else '_'
        }.joinToString("")
        val trimmed = replaced.take(32)
        return trimmed.ifEmpty { "starveil" }
    }

    /**
     * tmux session name for the n-th session on one host: base, base-2, base-3…
     * The base is truncated so the total length never exceeds 32.
     */
    fun sessionNameFor(baseRaw: String, ordinal: Int): String {
        val base = sanitizeSessionName(baseRaw)
        if (ordinal <= 0) return base
        val suffix = "-${ordinal + 1}"
        val maxBase = (32 - suffix.length).coerceAtLeast(1)
        return base.take(maxBase) + suffix
    }

    /** POSIX single-quote escaping for a shell command argument. */
    fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

    /**
     * Command sent through the shell channel after login.
     *
     * tmux normal: `tmux new-session -A -s <name>` (attach or create).
     * tmux exclusive: `new-session -A -d` creates/ensures detached then
     * `attach-session -d -t <name>` detaches other clients on attach.
     * screen: `screen -d -R <name>`.
     * none: null (plain shell; caller shows the degradation banner).
     */
    fun attachCommand(multiplexer: Multiplexer, sessionName: String, exclusive: Boolean): String? {
        val name = sanitizeSessionName(sessionName)
        val quoted = shellQuote(name)
        return when (multiplexer) {
            Multiplexer.TMUX -> if (exclusive) {
                "tmux new-session -A -d -s $quoted \\; attach-session -d -t $quoted"
            } else {
                "tmux new-session -A -s $quoted"
            }

            Multiplexer.SCREEN -> "screen -d -R $quoted"
            Multiplexer.NONE -> null
        }
    }

    /** How "end session" behaves for each multiplexer (three distinct meanings). */
    sealed interface EndAction {
        /** tmux: the server-side session is killed. */
        data class KillTmux(val command: String) : EndAction

        /** screen: quit the detached screen session (`screen -X quit`). */
        data class ScreenQuit(val command: String) : EndAction

        /** No multiplexer: disconnect only; remote shell may keep running. */
        data object DisconnectOnly : EndAction
    }

    fun endAction(multiplexer: Multiplexer, sessionName: String): EndAction {
        val quoted = shellQuote(sanitizeSessionName(sessionName))
        return when (multiplexer) {
            Multiplexer.TMUX -> EndAction.KillTmux("tmux kill-session -t $quoted")
            Multiplexer.SCREEN -> EndAction.ScreenQuit("screen -S $quoted -X quit")
            Multiplexer.NONE -> EndAction.DisconnectOnly
        }
    }

    /** One-line linger guidance shown with the degradation banner. */
    const val LINGER_HINT = "loginctl enable-linger <user>"

    /** Maps probe stdout to a multiplexer; blank output means "not found". */
    fun parseProbeOutput(stdout: String): Multiplexer? {
        val line = stdout.trim().lineSequence().firstOrNull()?.trim().orEmpty()
        if (line.isEmpty()) return null
        return Multiplexer.TMUX
    }
}

/**
 * Per-host probe cache (task book §服务端不死: 按主机缓存、编辑页可重探).
 * Results are cached until cleared; a failed probe is cached too and the
 * edit page can force a fresh probe.
 */
class MultiplexerProbeCache {
    private val cache = LinkedHashMap<String, ProbeResult>()

    @Synchronized
    fun get(hostUuid: String): ProbeResult? = cache[hostUuid]

    @Synchronized
    fun put(hostUuid: String, result: ProbeResult) {
        cache[hostUuid] = result
    }

    @Synchronized
    fun clear(hostUuid: String) {
        cache.remove(hostUuid)
    }

    @Synchronized
    fun clearAll() {
        cache.clear()
    }
}
