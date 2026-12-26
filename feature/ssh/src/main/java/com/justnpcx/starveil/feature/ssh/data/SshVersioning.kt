package com.justnpcx.starveil.feature.ssh.data

import com.justnpcx.starveil.core.model.json.Json
import java.security.MessageDigest
import java.util.TreeMap

/**
 * Ancestor chain rules from task book §数据模型.
 *
 * Stored as a JSON array of content hashes, most recent first, max 32, never
 * contains the entity's own content hash, no duplicates.
 */
object AncestorChain {
    const val MAX = 32

    fun encode(hashes: List<String>): String = Json.write(hashes)

    fun decode(text: String): List<String> {
        val parsed = Json.parse(text)
        require(parsed is List<*>) { "ancestor_hashes is not a JSON array" }
        return parsed.map { it as? String ?: error("ancestor_hashes entry is not a string") }
    }

    /** Local new version: [old hash] + old chain, remove new self, dedupe, cap 32. */
    fun newChain(
        oldContentHash: String?,
        oldAncestors: List<String>,
        newContentHash: String,
    ): List<String> {
        val out = ArrayList<String>()
        if (oldContentHash != null && oldContentHash != newContentHash) out.add(oldContentHash)
        for (h in oldAncestors) {
            if (h != newContentHash && h !in out) out.add(h)
        }
        return out.take(MAX)
    }

    /** Tombstone chain: [parent_hash] + deleted version's ancestors, cap 32. */
    fun tombstoneChain(parentHash: String, deletedAncestors: List<String>): List<String> {
        val out = ArrayList<String>()
        out.add(parentHash)
        for (h in deletedAncestors) if (h !in out) out.add(h)
        return out.take(MAX)
    }

    data class Validation(val ok: Boolean, val reason: String? = null)

    /** Import validation: reject and report rather than silently reorder. */
    fun validate(
        contentHash: String,
        parentHash: String?,
        ancestors: List<String>,
    ): Validation {
        if (ancestors.size > MAX) return Validation(false, "ancestor chain longer than $MAX")
        if (ancestors.size != ancestors.distinct().size) {
            return Validation(false, "ancestor chain has duplicates")
        }
        if (contentHash in ancestors) {
            return Validation(false, "ancestor chain contains own content_hash")
        }
        if (parentHash != null && ancestors.firstOrNull() != parentHash) {
            return Validation(false, "parent_hash does not match chain head")
        }
        return Validation(true)
    }

    /**
     * Deterministic union of two chains for conflict/merge (role-independent).
     * Pinned slots (parent_hash, other current hash) are never truncated.
     */
    fun mergeChains(
        selfHash: String,
        parentHash: String?,
        otherHash: String?,
        chainA: List<String>,
        chainB: List<String>,
    ): List<String> {
        val out = ArrayList<String>()
        fun add(h: String?) {
            if (h == null || h == selfHash || h in out) return
            if (out.size < MAX) out.add(h)
        }
        add(parentHash)
        if (otherHash != parentHash) add(otherHash)
        val ordered = if (compareChains(chainA, chainB) <= 0) chainA to chainB else chainB to chainA
        val (first, second) = ordered
        val max = maxOf(first.size, second.size)
        for (i in 0 until max) {
            if (i < first.size) add(first[i])
            if (i < second.size) add(second[i])
        }
        return out
    }

    private fun compareChains(a: List<String>, b: List<String>): Int {
        val n = minOf(a.size, b.size)
        for (i in 0 until n) {
            val c = a[i].compareTo(b[i])
            if (c != 0) return c
        }
        return a.size.compareTo(b.size)
    }
}

/**
 * Deterministic content hash. A (this segment) defines the canonical payload
 * shape over the sync field set; F finalises the wire spec. Local-only columns
 * and updated_at never enter the hash.
 */
object SshContentHash {
    private fun sha256Hex(text: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(text.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    private fun canonical(map: Map<String, Any?>): String =
        Json.write(TreeMap(map))

    fun group(e: SshGroupEntity): String = sha256Hex(
        canonical(
            linkedMapOf(
                "uuid" to e.uuid,
                "name" to e.name,
                "sort_order" to e.sortOrder,
            ),
        ),
    )

    fun host(e: SshHostEntity): String = sha256Hex(
        canonical(
            linkedMapOf(
                "uuid" to e.uuid,
                "group_uuid" to e.groupUuid,
                "name" to e.name,
                "address" to e.address,
                "port" to e.port,
                "username" to e.username,
                "route" to e.route,
                "node_name" to e.nodeName,
                "node_server" to e.nodeServer,
                "node_port" to e.nodePort,
                "auth_method" to e.authMethod,
                "key_uuid" to e.keyUuid,
                "password_save_intent" to e.passwordSaveIntent,
                "secret_rev" to e.secretRev,
                "password_sync" to e.passwordSync,
                "tmux_enabled" to e.tmuxEnabled,
                "tmux_session" to e.tmuxSession,
                "tmux_exclusive" to e.tmuxExclusive,
                "osc52_enabled" to e.osc52Enabled,
                "font_size_dp" to e.fontSizeDp,
                "font_family" to e.fontFamily,
                "color_scheme" to e.colorScheme,
                "jump_host_uuid" to e.jumpHostUuid,
            ),
        ),
    )

    fun key(e: SshKeyEntity): String = sha256Hex(
        canonical(
            linkedMapOf(
                "uuid" to e.uuid,
                "name" to e.name,
                "algorithm" to e.algorithm,
                "public_key" to e.publicKey,
                "fingerprint" to e.fingerprint,
                "private_encrypted" to e.privateEncrypted,
                "source" to e.source,
                "sync_opt_in" to e.syncOptIn,
                "secret_rev" to e.secretRev,
                "require_auth_each_connect" to e.requireAuthEachConnect,
                "created_at" to e.createdAt,
            ),
        ),
    )

    fun knownHost(e: SshKnownHostEntity): String = sha256Hex(
        canonical(
            linkedMapOf(
                "uuid" to e.uuid,
                "address" to e.address,
                "port" to e.port,
                "algorithm" to e.algorithm,
                "fingerprint" to e.fingerprint,
                "trusted_at" to e.trustedAt,
                "source_device" to e.sourceDevice,
            ),
        ),
    )

    fun snippet(e: SshSnippetEntity): String = sha256Hex(
        canonical(
            linkedMapOf(
                "uuid" to e.uuid,
                "name" to e.name,
                "command" to e.command,
                "scope" to e.scope,
                "host_uuid" to e.hostUuid,
                "enabled" to e.enabled,
                "origin" to e.origin,
                "builtin_key" to e.builtinKey,
            ),
        ),
    )
}
