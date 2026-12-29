package com.justnpcx.starveil.feature.ssh.connect

import com.justnpcx.starveil.core.model.json.Json
import com.justnpcx.starveil.feature.ssh.data.SshHostEntity

/** Why a jump chain cannot be used (fail-closed, zero dial). */
enum class JumpReason(val wire: String) {
    TOO_LONG("too_long"),
    SELF("self"),
    CYCLE("cycle"),
    DUPLICATE("duplicate"),
    MISSING("missing"),
    INVALID("invalid"),
}

sealed interface JumpResolution {
    /** Hops in order from the device to the target (first..last). */
    data class Ready(val hops: List<SshHostEntity>) : JumpResolution

    data class Blocked(
        val reason: JumpReason,
        val hopIndex: Int? = null,
        val hopName: String? = null,
        val missingUuid: String? = null,
    ) : JumpResolution
}

/**
 * Jump chain (ProxyJump) rules.
 *
 * `jump_host_uuid` holds the first hop; `jump_chain_json` holds the remaining
 * hops as a JSON string array (max 3 hops in total). The chain is explicit:
 * each selected jump host is connected directly inside the previous tunnel
 * using its own endpoint, credentials and host key.
 */
object JumpChain {
    const val MAX_JUMPS = 3
    const val MAX_CHAIN_JSON = 512
    private val UUID_RE = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")

    fun decodeExtra(json: String?): List<String> {
        if (json.isNullOrBlank()) return emptyList()
        val parsed = runCatching { Json.parse(json) }.getOrNull() as? List<*> ?: return emptyList()
        return parsed.mapNotNull { it as? String }
    }

    fun encodeExtra(extra: List<String>): String? = if (extra.isEmpty()) null else Json.write(extra)

    fun chainUuids(jumpHostUuid: String?, jumpChainJson: String?): List<String> {
        val out = ArrayList<String>()
        jumpHostUuid?.trim()?.takeIf { it.isNotEmpty() }?.let { out += it }
        decodeExtra(jumpChainJson).forEach { raw ->
            val id = raw.trim()
            if (id.isNotEmpty()) out += id
        }
        return out
    }

    fun chainUuids(host: SshHostEntity): List<String> =
        chainUuids(host.jumpHostUuid, host.jumpChainJson)

    /** Validates a synced jump_chain_json field shape (null or 1..2 UUID strings). */
    fun isValidExtraJson(json: String?): Boolean {
        if (json == null) return true
        if (json.length > MAX_CHAIN_JSON) return false
        val parsed = runCatching { Json.parse(json) }.getOrNull() as? List<*> ?: return false
        if (parsed.isEmpty() || parsed.size > MAX_JUMPS - 1) return false
        return parsed.all { it is String && UUID_RE.matches(it) }
    }

    /**
     * Editor/save validation. Returns an error code or null when valid.
     * Self-jump, duplicates, more than 3 hops, missing hosts and any cycle in
     * the jump graph reachable from this host are all rejected.
     */
    fun validateForSave(
        selfUuid: String?,
        chain: List<String>,
        allHosts: List<SshHostEntity>,
    ): String? {
        if (chain.size > MAX_JUMPS) return "too_long"
        if (chain.any { it.isBlank() || !UUID_RE.matches(it) }) return "invalid"
        if (chain.distinct().size != chain.size) return "duplicate"
        if (selfUuid != null && selfUuid in chain) return "self"
        val byUuid = allHosts.associateBy { it.uuid }
        for (id in chain) if (byUuid[id] == null) return "missing"
        val visiting = HashSet<String>()
        fun reachesSelf(uuid: String): Boolean {
            if (selfUuid != null && uuid == selfUuid) return true
            if (!visiting.add(uuid)) return true
            val h = byUuid[uuid]
            if (h != null) {
                val next = chainUuids(h)
                if (next.size > MAX_JUMPS) return true
                if (next.distinct().size != next.size) return true
                if (h.uuid in next) return true
                for (n in next) if (reachesSelf(n)) return true
            }
            visiting.remove(uuid)
            return false
        }
        for (id in chain) if (reachesSelf(id)) return "cycle"
        return null
    }

    /** Connection-time resolution: fail closed on any missing/invalid hop. */
    fun resolve(host: SshHostEntity, allHosts: List<SshHostEntity>): JumpResolution {
        val uuids = chainUuids(host)
        if (uuids.isEmpty()) return JumpResolution.Ready(emptyList())
        if (uuids.size > MAX_JUMPS) return JumpResolution.Blocked(JumpReason.TOO_LONG)
        if (uuids.any { !UUID_RE.matches(it) }) return JumpResolution.Blocked(JumpReason.INVALID)
        if (uuids.distinct().size != uuids.size) {
            val dupIndex = uuids.indexOfFirst { id -> uuids.indexOf(id) != uuids.lastIndexOf(id) }
            return JumpResolution.Blocked(JumpReason.DUPLICATE, dupIndex + 1)
        }
        if (host.uuid in uuids) {
            val i = uuids.indexOf(host.uuid)
            return JumpResolution.Blocked(JumpReason.SELF, i + 1, host.name)
        }
        val byUuid = allHosts.associateBy { it.uuid }
        val hops = ArrayList<SshHostEntity>()
        uuids.forEachIndexed { index, id ->
            val h = byUuid[id]
                ?: return JumpResolution.Blocked(JumpReason.MISSING, index + 1, null, id)
            hops += h
        }
        // Cycle check: any jump host whose own chain leads back to this host
        // or loops among jump hosts blocks before dialling.
        val visiting = HashSet<String>()
        fun cycleFrom(uuid: String): String? {
            if (uuid == host.uuid) return host.uuid
            if (!visiting.add(uuid)) return uuid
            val h = byUuid[uuid] ?: return null
            val next = chainUuids(h)
            if (next.size > MAX_JUMPS || next.distinct().size != next.size || h.uuid in next) {
                return uuid
            }
            for (n in next) {
                val hit = cycleFrom(n)
                if (hit != null) return hit
            }
            visiting.remove(uuid)
            return null
        }
        hops.forEachIndexed { index, hop ->
            visiting.clear()
            val hit = cycleFrom(hop.uuid)
            if (hit != null) {
                return JumpResolution.Blocked(JumpReason.CYCLE, index + 1, hop.name)
            }
        }
        return JumpResolution.Ready(hops)
    }
}
