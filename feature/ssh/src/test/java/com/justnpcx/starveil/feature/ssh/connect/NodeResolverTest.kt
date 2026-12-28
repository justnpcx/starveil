package com.justnpcx.starveil.feature.ssh.connect

import com.justnpcx.starveil.core.model.NodeRef
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.model.VlessSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NodeResolverTest {

    private fun node(name: String, server: String = "1.2.3.4", port: Int = 443) = NodeRef(
        name = name,
        definitionId = Profile(
            name = name,
            type = ProfileType.VLESS,
            server = server,
            port = port,
            settings = VlessSettings(uuid = "11111111-2222-3333-4444-555555555555"),
        ).nodeKey,
    )

    @Test
    fun `resolves a unique definition by endpoint and exact name`() {
        val n = node("Tokyo")
        val r = NodeResolver.resolve("Tokyo", "1.2.3.4", 443, listOf(n))
        assertTrue(r is NodeResolution.Available)
        assertEquals(n, (r as NodeResolution.Available).node)
    }

    @Test
    fun `deleted node is not found`() {
        assertEquals(
            NodeResolution.NotFound,
            NodeResolver.resolve("Tokyo", "1.2.3.4", 443, emptyList()),
        )
    }

    @Test
    fun `renamed node on same endpoint is rejected`() {
        val renamed = node("Osaka")
        assertEquals(
            NodeResolution.Renamed,
            NodeResolver.resolve("Tokyo", "1.2.3.4", 443, listOf(renamed)),
        )
    }

    @Test
    fun `duplicate matching definitions are ambiguous`() {
        val a = node("Tokyo")
        val b = node("Tokyo")
        assertEquals(
            NodeResolution.Ambiguous,
            NodeResolver.resolve("Tokyo", "1.2.3.4", 443, listOf(a, b)),
        )
    }

    @Test
    fun `multiple nodes on one endpoint narrow by name`() {
        val a = node("Tokyo")
        val b = node("Tokyo 2")
        val r = NodeResolver.resolve("Tokyo 2", "1.2.3.4", 443, listOf(a, b))
        assertTrue(r is NodeResolution.Available)
        assertEquals(b, (r as NodeResolution.Available).node)
    }

    @Test
    fun `missing stored fields fail closed`() {
        assertEquals(
            NodeResolution.MissingFields,
            NodeResolver.resolve(null, "1.2.3.4", 443, emptyList()),
        )
    }
}
