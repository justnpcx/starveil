package com.justnpcx.starveil.feature.ssh.sftp

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Pure path, formatting and list rules for the SFTP page. */
object SftpPaths {
    fun normalize(path: String): String {
        val out = ArrayList<String>()
        for (part in path.split('/')) {
            when (part) {
                "", "." -> Unit
                ".." -> if (out.isNotEmpty()) out.removeAt(out.size - 1)
                else -> out.add(part)
            }
        }
        return if (out.isEmpty()) "/" else "/" + out.joinToString("/")
    }

    fun join(dir: String, name: String): String {
        val base = normalize(dir)
        return if (base == "/") "/$name" else "$base/$name"
    }

    fun parent(path: String): String? {
        val norm = normalize(path)
        if (norm == "/") return null
        val idx = norm.lastIndexOf('/')
        return if (idx <= 0) "/" else norm.substring(0, idx)
    }

    fun name(path: String): String {
        val norm = normalize(path)
        return if (norm == "/") "/" else norm.substringAfterLast('/')
    }

    fun breadcrumbs(path: String): List<SftpBreadcrumb> {
        val norm = normalize(path)
        val result = ArrayList<SftpBreadcrumb>()
        result.add(SftpBreadcrumb("/", "/"))
        if (norm == "/") return result
        var acc = ""
        for (part in norm.trim('/').split('/')) {
            acc = "$acc/$part"
            result.add(SftpBreadcrumb(part, acc))
        }
        return result
    }

    /** Entry names: non-blank, no separators, no dot segments, no NUL, <= 255 chars. */
    fun isValidName(name: String): Boolean {
        if (name.isEmpty() || name.length > 255) return false
        if (name != name.trim()) return false
        if (name == "." || name == "..") return false
        if (name.contains('/') || name.contains('\u0000')) return false
        return true
    }

    fun visibleEntries(entries: List<SftpEntry>, showHidden: Boolean): List<SftpEntry> =
        entries
            .asSequence()
            .filter { showHidden || !it.name.startsWith(".") }
            .sortedWith(
                compareByDescending<SftpEntry> { it.isDirectory }
                    .thenBy { it.name.lowercase(Locale.ROOT) }
                    .thenBy { it.name },
            )
            .toList()

    fun formatBytes(bytes: Long): String {
        if (bytes < 0) return "0 B"
        if (bytes < 1024) return "$bytes B"
        val units = arrayOf("KB", "MB", "GB", "TB")
        var value = bytes.toDouble() / 1024.0
        var idx = 0
        while (value >= 1024.0 && idx < units.lastIndex) {
            value /= 1024.0
            idx++
        }
        val text = if (value >= 100.0) {
            String.format(Locale.ROOT, "%.0f", value)
        } else {
            String.format(Locale.ROOT, "%.1f", value)
        }
        return "$text ${units[idx]}"
    }

    fun percent(done: Long, total: Long?): Int? {
        if (total == null || total <= 0L) return null
        return ((done.coerceIn(0L, total)) * 100L / total).toInt().coerceIn(0, 100)
    }

    private val mtimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT)

    fun formatMtime(epochSeconds: Long?, zone: ZoneId = ZoneId.systemDefault()): String {
        if (epochSeconds == null || epochSeconds <= 0L) return ""
        return runCatching {
            Instant.ofEpochSecond(epochSeconds).atZone(zone).format(mtimeFormatter)
        }.getOrDefault("")
    }
}
