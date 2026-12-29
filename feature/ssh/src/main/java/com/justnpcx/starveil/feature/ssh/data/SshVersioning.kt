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
     * Tombstone chain validation: parent_hash must be non-null and the chain
     * head (tombstone chains start with parent_hash and include it).
     */
    fun validateTombstone(parentHash: String, ancestors: List<String>): Validation {
        if (ancestors.size > MAX) return Validation(false, "ancestor chain longer than $MAX")
        if (ancestors.size != ancestors.distinct().size) {
            return Validation(false, "ancestor chain has duplicates")
        }
        if (ancestors.firstOrNull() != parentHash) {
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
 * Deterministic content hash (task book §数据模型 + F segment wire spec).
 *
 * Canonical JSON: object keys sorted, UTF-8, no whitespace, numbers in
 * canonical JSON form. Hash input = entity_type + uuid + the entity's sync
 * field set (the envelope field set). Local-only columns, updated_at, and
 * secret material/fingerprints never enter the hash.
 */
object SshContentHash {
    const val GROUP = "group"
    const val HOST = "host"
    const val KEY = "key"
    const val KNOWN_HOST = "known_host"
    const val SNIPPET = "snippet"
    const val FORWARD_RULE = "forward_rule"
    const val PREF = "pref"
    const val SUBSCRIPTION = "subscription"

    private fun sha256Hex(text: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(text.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    private fun canonical(map: Map<String, Any?>): String =
        Json.write(TreeMap(map))

    /** Generic canonical hash over entity_type + uuid + field set. */
    fun compute(entityType: String, uuid: String, fields: Map<String, Any?>): String {
        val map = TreeMap<String, Any?>()
        map["entity_type"] = entityType
        map["uuid"] = uuid
        map.putAll(fields)
        return sha256Hex(Json.write(map))
    }

    fun groupFields(name: String, sortOrder: Int): Map<String, Any?> = linkedMapOf(
        "name" to name,
        "sort_order" to sortOrder,
    )

    fun hostFields(
        groupUuid: String?,
        name: String,
        address: String,
        port: Int,
        username: String,
        route: String,
        nodeName: String?,
        nodeServer: String?,
        nodePort: Int?,
        authMethod: String,
        keyUuid: String?,
        passwordSaveIntent: Int,
        passwordSync: Int,
        secretRev: String?,
        tmuxEnabled: Int,
        tmuxSession: String,
        tmuxExclusive: Int,
        osc52Enabled: Int,
        fontSizeDp: Double?,
        fontFamily: String?,
        colorScheme: String?,
        jumpHostUuid: String?,
        jumpChainJson: String?,
    ): Map<String, Any?> = linkedMapOf(
        "group_uuid" to groupUuid,
        "name" to name,
        "address" to address,
        "port" to port,
        "username" to username,
        "route" to route,
        "node_name" to nodeName,
        "node_server" to nodeServer,
        "node_port" to nodePort,
        "auth_method" to authMethod,
        "key_uuid" to keyUuid,
        "password_save_intent" to passwordSaveIntent,
        "password_sync" to passwordSync,
        "secret_rev" to secretRev,
        "tmux_enabled" to tmuxEnabled,
        "tmux_session" to tmuxSession,
        "tmux_exclusive" to tmuxExclusive,
        "osc52_enabled" to osc52Enabled,
        "font_size_dp" to fontSizeDp,
        "font_family" to fontFamily,
        "color_scheme" to colorScheme,
        "jump_host_uuid" to jumpHostUuid,
        "jump_chain_json" to jumpChainJson,
    )

    fun keyFields(
        name: String,
        algorithm: String,
        publicKey: String,
        fingerprint: String,
        privateEncrypted: Int,
        source: String,
        syncOptIn: Int,
        secretRev: String?,
        requireAuthEachConnect: Int,
        createdAt: Long,
    ): Map<String, Any?> = linkedMapOf(
        "name" to name,
        "algorithm" to algorithm,
        "public_key" to publicKey,
        "fingerprint" to fingerprint,
        "private_encrypted" to privateEncrypted,
        "source" to source,
        "sync_opt_in" to syncOptIn,
        "secret_rev" to secretRev,
        "require_auth_each_connect" to requireAuthEachConnect,
        "created_at" to createdAt,
    )

    fun knownHostFields(
        address: String,
        port: Int,
        algorithm: String,
        fingerprint: String,
    ): Map<String, Any?> = linkedMapOf(
        "address" to address,
        "port" to port,
        "algorithm" to algorithm,
        "fingerprint" to fingerprint,
    )

    fun snippetFields(
        name: String,
        command: String,
        scope: String,
        hostUuid: String?,
        enabled: Int,
        origin: String,
        builtinKey: String?,
    ): Map<String, Any?> = linkedMapOf(
        "name" to name,
        "command" to command,
        "scope" to scope,
        "host_uuid" to hostUuid,
        "enabled" to enabled,
        "origin" to origin,
        "builtin_key" to builtinKey,
    )

    fun forwardRuleFields(
        hostUuid: String,
        type: String,
        listenAddress: String,
        listenPort: Int,
        targetAddress: String?,
        targetPort: Int?,
        enabled: Int,
        bindLan: Int,
    ): Map<String, Any?> = linkedMapOf(
        "host_uuid" to hostUuid,
        "type" to type,
        "listen_address" to listenAddress,
        "listen_port" to listenPort,
        "target_address" to targetAddress,
        "target_port" to targetPort,
        "enabled" to enabled,
        "bind_lan" to bindLan,
    )

    fun group(e: SshGroupEntity): String =
        compute(GROUP, e.uuid, groupFields(e.name, e.sortOrder))

    fun host(e: SshHostEntity): String = compute(
        HOST,
        e.uuid,
        hostFields(
            groupUuid = e.groupUuid,
            name = e.name,
            address = e.address,
            port = e.port,
            username = e.username,
            route = e.route,
            nodeName = e.nodeName,
            nodeServer = e.nodeServer,
            nodePort = e.nodePort,
            authMethod = e.authMethod,
            keyUuid = e.keyUuid,
            passwordSaveIntent = e.passwordSaveIntent,
            passwordSync = e.passwordSync,
            secretRev = e.secretRev,
            tmuxEnabled = e.tmuxEnabled,
            tmuxSession = e.tmuxSession,
            tmuxExclusive = e.tmuxExclusive,
            osc52Enabled = e.osc52Enabled,
            fontSizeDp = e.fontSizeDp,
            fontFamily = e.fontFamily,
            colorScheme = e.colorScheme,
            jumpHostUuid = e.jumpHostUuid,
            jumpChainJson = e.jumpChainJson,
        ),
    )

    fun key(e: SshKeyEntity): String = compute(
        KEY,
        e.uuid,
        keyFields(
            name = e.name,
            algorithm = e.algorithm,
            publicKey = e.publicKey,
            fingerprint = e.fingerprint,
            privateEncrypted = e.privateEncrypted,
            source = e.source,
            syncOptIn = e.syncOptIn,
            secretRev = e.secretRev,
            requireAuthEachConnect = e.requireAuthEachConnect,
            createdAt = e.createdAt,
        ),
    )

    fun knownHost(e: SshKnownHostEntity): String = compute(
        KNOWN_HOST,
        e.uuid,
        knownHostFields(e.address, e.port, e.algorithm, e.fingerprint),
    )

    fun snippet(e: SshSnippetEntity): String = compute(
        SNIPPET,
        e.uuid,
        snippetFields(
            name = e.name,
            command = e.command,
            scope = e.scope,
            hostUuid = e.hostUuid,
            enabled = e.enabled,
            origin = e.origin,
            builtinKey = e.builtinKey,
        ),
    )

    fun forwardRule(e: SshForwardRuleEntity): String = compute(
        FORWARD_RULE,
        e.uuid,
        forwardRuleFields(
            hostUuid = e.hostUuid,
            type = e.type,
            listenAddress = e.listenAddress,
            listenPort = e.listenPort,
            targetAddress = e.targetAddress,
            targetPort = e.targetPort,
            enabled = e.enabled,
            bindLan = e.bindLan,
        ),
    )

    fun pref(key: String, valueJson: String): String =
        compute(PREF, key, linkedMapOf("key" to key, "value_json" to valueJson))

    fun subscription(blobBase64: String): String =
        compute(SUBSCRIPTION, "subscription", linkedMapOf("blob_base64" to blobBase64))
}
