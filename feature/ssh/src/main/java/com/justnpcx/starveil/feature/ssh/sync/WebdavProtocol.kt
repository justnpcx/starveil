package com.justnpcx.starveil.feature.ssh.sync

import com.justnpcx.starveil.core.model.SshInEndpoint
import com.justnpcx.starveil.core.model.SshKsMode
import com.justnpcx.starveil.core.model.json.Json
import java.net.URI
import java.security.MessageDigest
import java.util.UUID

/** Typed WebDAV failures; messages never contain URLs, credentials or hosts. */
enum class WebdavErrorCode(val wire: String) {
    NOT_CONFIGURED("not_configured"),
    LOCKED("locked"),
    INSECURE_HTTP("insecure_http"),
    INVALID_URL("invalid_url"),
    CERTIFICATE("certificate"),
    AUTH("auth"),
    UNREACHABLE("unreachable"),
    CROSS_HOST_REDIRECT("cross_host_redirect"),
    REDIRECT_DOWNGRADE("redirect_downgrade"),
    BLOCKED("blocked"),
    HTTP_ERROR("http_error"),
    INVALID_HEAD("head_mismatch"),
    OBJECT_MISSING("object_missing"),
    PAUSED("paused"),
    CONFLICT("conflict"),
    STORAGE("storage"),
}

class WebdavException(
    val code: WebdavErrorCode,
    val detail: String? = null,
    cause: Throwable? = null,
) : Exception(if (detail == null) code.wire else "${code.wire}:$detail", cause)

/** Result strings persisted in `ssh_webdav_config.last_result`. */
object WebdavResultStrings {
    fun ok(route: WebdavRoute, conflictMerged: Boolean = false): String =
        "${if (conflictMerged) "conflict_merged" else "ok"}@${route.wire}"

    fun failed(code: WebdavErrorCode, route: WebdavRoute? = null, detail: String? = null): String =
        "failed:${code.wire}" +
            (if (detail.isNullOrBlank()) "" else ":$detail") +
            (route?.let { "@${it.wire}" } ?: "")

    fun paused(reason: String, route: WebdavRoute? = null): String =
        "paused:$reason" + (route?.let { "@${it.wire}" } ?: "")

    fun isFailed(raw: String?): Boolean = raw?.startsWith("failed") == true

    fun isPaused(raw: String?): Boolean = raw?.startsWith("paused") == true

    fun isConflictMerged(raw: String?): Boolean = raw?.startsWith("conflict_merged") == true

    fun routeOf(raw: String?): String? =
        raw?.substringAfter('@', missingDelimiterValue = "")?.takeIf { it.isNotEmpty() }

    fun kindOf(raw: String?): String? =
        raw?.substringBefore('@')?.substringBefore(':')?.takeIf { it.isNotEmpty() }

    fun detailOf(raw: String?): String? =
        raw?.substringBefore('@')?.substringAfter(':', missingDelimiterValue = "")?.takeIf { it.isNotEmpty() }
}

data class WebdavUrl(
    val host: String,
    val port: Int,
    /** No trailing slash; empty string for the server root. */
    val basePath: String,
) {
    val scheme: String get() = "https"

    fun authority(): String = if (port == 443) host else "$host:$port"

    fun absolutePath(relativePath: String): String {
        val rel = relativePath.trimStart('/')
        return when {
            basePath.isEmpty() && rel.isEmpty() -> "/"
            basePath.isEmpty() -> "/$rel"
            rel.isEmpty() -> basePath
            else -> "$basePath/$rel"
        }
    }

    fun baseUrl(): String = "https://${authority()}$basePath"

    fun sameHostAndPort(other: WebdavUrl): Boolean =
        host.equals(other.host, ignoreCase = true) && port == other.port
}

object WebdavUrls {
    /**
     * Validates the configured base URL. `http://` is rejected with its own
     * explicit error; anything that is not a plain https origin + path is
     * invalid. Embedded credentials, query strings and fragments are refused.
     */
    fun validate(raw: String): WebdavUrl {
        val text = raw.trim()
        if (text.isEmpty()) throw WebdavException(WebdavErrorCode.INVALID_URL, "empty")
        val uri = try {
            URI(text)
        } catch (e: Exception) {
            throw WebdavException(WebdavErrorCode.INVALID_URL, "syntax", e)
        }
        val scheme = uri.scheme?.lowercase()
        if (scheme == "http") throw WebdavException(WebdavErrorCode.INSECURE_HTTP, "http")
        if (scheme != "https") throw WebdavException(WebdavErrorCode.INVALID_URL, "scheme")
        if (uri.rawUserInfo != null) throw WebdavException(WebdavErrorCode.INVALID_URL, "userinfo")
        if (uri.rawQuery != null) throw WebdavException(WebdavErrorCode.INVALID_URL, "query")
        if (uri.rawFragment != null) throw WebdavException(WebdavErrorCode.INVALID_URL, "fragment")
        val host = uri.host?.lowercase()
            ?: throw WebdavException(WebdavErrorCode.INVALID_URL, "host")
        if (host.isEmpty()) throw WebdavException(WebdavErrorCode.INVALID_URL, "host")
        val port = if (uri.port == -1) 443 else uri.port
        if (port !in 1..65535) throw WebdavException(WebdavErrorCode.INVALID_URL, "port")
        val rawPath = uri.rawPath ?: ""
        if (rawPath.split('/').any { it == ".." || it == "." }) {
            throw WebdavException(WebdavErrorCode.INVALID_URL, "path")
        }
        val basePath = rawPath.trimEnd('/')
        return WebdavUrl(host = host, port = port, basePath = basePath)
    }

    /**
     * Resolves a redirect Location against the current request path. Only
     * same-host https redirects are followed; cross-host targets are rejected
     * before any connection so credentials never travel there, and https->http
     * downgrades are rejected.
     */
    fun resolveRedirect(base: WebdavUrl, currentPath: String, location: String): String {
        val current = URI("https://${base.authority()}$currentPath")
        val target = try {
            current.resolve(location.trim())
        } catch (e: Exception) {
            throw WebdavException(WebdavErrorCode.INVALID_URL, "redirect", e)
        }
        val scheme = target.scheme?.lowercase()
        if (scheme != "https") throw WebdavException(WebdavErrorCode.REDIRECT_DOWNGRADE, "redirect")
        val host = target.host?.lowercase()
            ?: throw WebdavException(WebdavErrorCode.INVALID_URL, "redirect_host")
        val port = if (target.port == -1) 443 else target.port
        if (!host.equals(base.host, ignoreCase = true) || port != base.port) {
            throw WebdavException(WebdavErrorCode.CROSS_HOST_REDIRECT, "redirect")
        }
        if (target.rawUserInfo != null) {
            throw WebdavException(WebdavErrorCode.CROSS_HOST_REDIRECT, "redirect_userinfo")
        }
        val path = target.rawPath ?: "/"
        val query = target.rawQuery
        return if (query.isNullOrEmpty()) path else "$path?$query"
    }
}

/**
 * The immutable version object + head pointer protocol (task book G segment).
 *
 * `object_hash` is always the SHA-256 of the envelope file bytes (lowercase
 * hex); it is never the hash of head.json. `object_name` is
 * `objects/<rev>-<hash>.bin` relative to `starveil-sync/v1/`.
 */
data class WebdavHead(
    val deviceId: String,
    val objectHash: String,
    val objectName: String,
    val parentHash: String?,
    val rev: Int,
    val schemaVer: Int = SCHEMA_VER,
    val updatedAt: Long,
) {
    /** Canonical JSON: keys sorted, no whitespace, UTF-8. */
    fun canonicalJson(): String = buildString {
        append("{\"device_id\":\"").append(deviceId)
        append("\",\"object_hash\":\"").append(objectHash)
        append("\",\"object_name\":\"").append(objectName)
        append("\",\"parent_hash\":")
        if (parentHash == null) append("null") else append("\"").append(parentHash).append("\"")
        append(",\"rev\":").append(rev)
        append(",\"schema_ver\":").append(schemaVer)
        append(",\"updated_at\":").append(updatedAt)
        append('}')
    }

    fun bytes(): ByteArray = canonicalJson().toByteArray(Charsets.UTF_8)

    companion object {
        const val SCHEMA_VER = 1
        const val SYNC_ROOT = "starveil-sync/v1"
        const val HEAD_FILE = "$SYNC_ROOT/head.json"
        const val OBJECTS_PREFIX = "$SYNC_ROOT/objects"
        val HEX64 = Regex("^[0-9a-f]{64}$")
        val OBJECT_NAME = Regex("^objects/([0-9]+)-([0-9a-f]{64})\\.bin$")
        private val KEYS = setOf(
            "device_id",
            "object_hash",
            "object_name",
            "parent_hash",
            "rev",
            "schema_ver",
            "updated_at",
        )

        fun objectName(rev: Int, hash: String): String = "objects/$rev-$hash.bin"

        fun objectPath(rev: Int, hash: String): String = "$OBJECTS_PREFIX/$rev-$hash.bin"

        fun build(
            rev: Int,
            deviceId: String,
            objectHash: String,
            parentHash: String?,
            updatedAt: Long,
        ): WebdavHead = WebdavHead(
            deviceId = deviceId,
            objectHash = objectHash,
            objectName = objectName(rev, objectHash),
            parentHash = parentHash,
            rev = rev,
            schemaVer = SCHEMA_VER,
            updatedAt = updatedAt,
        )

        /**
         * Strict parse + validation: exact field set, canonical JSON bytes,
         * schema_ver = 1, object_name matches rev/hash, parent_hash !=
         * object_hash and both hashes are 64 lowercase hex chars.
         */
        fun parse(bytes: ByteArray): WebdavHead? {
            val text = try {
                String(bytes, Charsets.UTF_8)
            } catch (e: Exception) {
                return null
            }
            val map = try {
                Json.parseObject(text)
            } catch (e: Exception) {
                return null
            }
            if (map.keys != KEYS) return null
            val schemaVer = intValue(map["schema_ver"]) ?: return null
            if (schemaVer != SCHEMA_VER) return null
            val rev = intValue(map["rev"]) ?: return null
            if (rev < 1) return null
            val deviceId = map["device_id"] as? String ?: return null
            if (runCatching { UUID.fromString(deviceId) }.isFailure) return null
            val objectHash = map["object_hash"] as? String ?: return null
            if (!HEX64.matches(objectHash)) return null
            val objectName = map["object_name"] as? String ?: return null
            val match = OBJECT_NAME.matchEntire(objectName) ?: return null
            val revInName = match.groupValues[1].toIntOrNull() ?: return null
            if (revInName != rev || objectName != objectName(rev, objectHash)) return null
            val parentRaw = map["parent_hash"]
            val parentHash = when (parentRaw) {
                null -> null
                is String -> {
                    if (!HEX64.matches(parentRaw)) return null
                    if (parentRaw == objectHash) return null
                    parentRaw
                }
                else -> return null
            }
            val updatedAt = longValue(map["updated_at"]) ?: return null
            if (updatedAt < 0) return null
            val head = WebdavHead(
                deviceId = deviceId,
                objectHash = objectHash,
                objectName = objectName,
                parentHash = parentHash,
                rev = rev,
                schemaVer = schemaVer,
                updatedAt = updatedAt,
            )
            if (head.canonicalJson() != text) return null
            return head
        }

        fun parseOrThrow(bytes: ByteArray): WebdavHead =
            parse(bytes) ?: throw WebdavException(WebdavErrorCode.INVALID_HEAD, "head_mismatch")

        private fun intValue(value: Any?): Int? = when (value) {
            is Int -> value
            is Long -> if (value in Int.MIN_VALUE..Int.MAX_VALUE) value.toInt() else null
            else -> null
        }

        private fun longValue(value: Any?): Long? = when (value) {
            is Int -> value.toLong()
            is Long -> value
            else -> null
        }
    }
}

fun webdavSha256Hex(bytes: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
    val sb = StringBuilder(digest.size * 2)
    for (b in digest) {
        sb.append(HEX_CHARS[(b.toInt() shr 4) and 0x0f])
        sb.append(HEX_CHARS[b.toInt() and 0x0f])
    }
    return sb.toString()
}

private const val HEX_CHARS = "0123456789abcdef"

sealed interface WebdavRoute {
    val wire: String
    val isDirect: Boolean get() = false

    data class ViaProxy(val endpoint: SshInEndpoint) : WebdavRoute {
        override val wire: String get() = "proxy"
    }

    data object Direct : WebdavRoute {
        override val wire: String get() = "direct"
        override val isDirect: Boolean get() = true
    }

    data class Blocked(val reason: WebdavBlockReason) : WebdavRoute {
        override val wire: String get() = "blocked"
    }
}

enum class WebdavBlockReason(val wire: String) {
    KS_BLOCKED_NO_PROXY("ks_blocked_no_proxy"),
    PROXY_ENDPOINT_UNAVAILABLE("proxy_endpoint_unavailable"),
}

/**
 * The WebDAV route part of the KS matrix (task book G segment):
 *
 * | KS \ proxy | running                 | stopped              |
 * | Off        | via ssh-in ssh-split    | direct (explicit)    |
 * | BlockWhen  | via ssh-in ssh-split    | blocked              |
 * | AlwaysBlock| via ssh-in ssh-split    | blocked              |
 *
 * Never bypasses KS and never falls back from a running proxy to direct.
 */
object WebdavRouter {
    fun decide(
        ksMode: SshKsMode,
        proxyRunning: Boolean,
        endpoint: SshInEndpoint?,
    ): WebdavRoute {
        if (proxyRunning) {
            return if (endpoint == null) {
                WebdavRoute.Blocked(WebdavBlockReason.PROXY_ENDPOINT_UNAVAILABLE)
            } else {
                WebdavRoute.ViaProxy(endpoint)
            }
        }
        return when (ksMode) {
            SshKsMode.Off -> WebdavRoute.Direct
            SshKsMode.BlockWhenDisconnected,
            SshKsMode.AlwaysBlock,
            -> WebdavRoute.Blocked(WebdavBlockReason.KS_BLOCKED_NO_PROXY)
        }
    }
}

/** One HTTP exchange request, with a path relative to the configured base URL. */
data class WebdavRequest(
    val method: String,
    val relativePath: String,
    val headers: Map<String, String> = emptyMap(),
    val body: ByteArray? = null,
)

data class WebdavResponse(
    val status: Int,
    val headers: Map<String, String>,
    val body: ByteArray,
) {
    fun header(name: String): String? =
        headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value

    val etag: String? get() = header("ETag")
}

data class WebdavConnectionConfig(
    val baseUrl: WebdavUrl,
    val username: String,
    val password: String,
) {
    override fun toString(): String =
        "WebdavConnectionConfig(url=${baseUrl.baseUrl()}, username=$username, password=<redacted>)"
}

interface WebdavTransport {
    suspend fun execute(
        config: WebdavConnectionConfig,
        route: WebdavRoute,
        request: WebdavRequest,
    ): WebdavResponse
}
