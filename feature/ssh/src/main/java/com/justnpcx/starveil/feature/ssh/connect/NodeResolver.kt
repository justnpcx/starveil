package com.justnpcx.starveil.feature.ssh.connect

import com.justnpcx.starveil.core.model.NodeRef

/** Outcome of resolving a host's stored node definition against current nodes. */
sealed interface NodeResolution {
    data class Available(val node: NodeRef) : NodeResolution

    /** No node on the stored endpoint at all (deleted/unavailable). */
    data object NotFound : NodeResolution

    /** A node exists on the endpoint but its name no longer matches (renamed). */
    data object Renamed : NodeResolution

    /** More than one node matches the stored definition. */
    data object Ambiguous : NodeResolution

    /** The host has no complete node definition stored. */
    data object MissingFields : NodeResolution
}

/**
 * Resolves a host's stored node by definition (task book §I 段: SiteLock
 * precedent — ambiguity/not found rejects; a renamed node no longer matches).
 *
 * Matching is endpoint-first (server + port) and then exact display name,
 * because the node definition key includes the name; a node renamed after
 * the host was saved must fail closed instead of silently connecting to a
 * different definition.
 */
object NodeResolver {
    fun resolve(
        nodeName: String?,
        nodeServer: String?,
        nodePort: Int?,
        nodes: List<NodeRef>,
    ): NodeResolution {
        val name = nodeName?.trim().orEmpty()
        val server = nodeServer?.trim().orEmpty()
        if (name.isEmpty() || server.isEmpty() || nodePort == null) {
            return NodeResolution.MissingFields
        }
        val byEndpoint = nodes.filter {
            it.definitionServer == server && it.definitionPort == nodePort
        }
        if (byEndpoint.isEmpty()) return NodeResolution.NotFound
        val exact = byEndpoint.filter { it.name == name && it.definitionName == name }
        return when (exact.size) {
            1 -> NodeResolution.Available(exact.single())
            0 -> NodeResolution.Renamed
            else -> NodeResolution.Ambiguous
        }
    }
}
