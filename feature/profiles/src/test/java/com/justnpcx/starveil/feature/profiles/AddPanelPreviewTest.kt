package com.justnpcx.starveil.feature.profiles

import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.subscription.LinkPreview
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** The import preview names the node's endpoint, never its credentials. */
class AddPanelPreviewTest {

    @Test
    fun `a WireGuard preview shows protocol and endpoint without any key`() {
        val preview = LinkPreview(
            nodes = listOf(
                Profile(
                    name = "WireGuard 198.51.100.10:51820",
                    type = ProfileType.WIREGUARD,
                    server = "198.51.100.10",
                    port = 51820,
                ),
            ),
            subscriptionUrl = null,
        )
        val described = preview.describe()
        assertEquals("wireguard · 198.51.100.10:51820", described)
        assertFalse(described.contains("PLACEHOLDER"))
        assertFalse(described.contains("PrivateKey", ignoreCase = true))
    }
}
