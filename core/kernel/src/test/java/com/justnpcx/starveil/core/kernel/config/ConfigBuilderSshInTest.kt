package com.justnpcx.starveil.core.kernel.config

import com.justnpcx.starveil.core.kernel.registry.ProtocolRegistry
import com.justnpcx.starveil.core.model.LoopbackPorts
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.model.SshInEndpoint
import com.justnpcx.starveil.core.model.VlessSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** [B-2] ssh-in single definition: one loopback socks inbound, split user only, node reject guard. */
class ConfigBuilderSshInTest {

    private val builder = ConfigBuilder(ProtocolRegistry.default())

    private fun profile() = Profile(
        name = "node",
        type = ProfileType.VLESS,
        server = "r.example.com",
        port = 443,
        settings = VlessSettings(uuid = "11111111-2222-3333-4444-555555555555"),
    )

    private val endpoint = SshInEndpoint(
        host = "127.0.0.1",
        port = LoopbackPorts.SSH_PROXY,
        username = "ssh-split",
        password = "random-session-password",
    )

    @Test
    fun `ssh-in inbound is emitted with loopback listen port and only the split user`() {
        val json = builder.build(profile(), sshIn = endpoint)
        assertTrue(json.contains("\"type\":\"socks\",\"tag\":\"ssh-in\",\"listen\":\"127.0.0.1\""))
        assertTrue(json.contains("\"listen_port\":${LoopbackPorts.SSH_PROXY}"))
        assertTrue(json.contains("\"users\":[{\"username\":\"ssh-split\",\"password\":\"random-session-password\"}]"))
        assertFalse("node intent usernames are never provisioned in phase one", json.contains("\"username\":\"ssh-node"))
        assertFalse("only ssh-split may authenticate", json.contains("\"username\":\"ssh-node"))
    }

    @Test
    fun `ssh-in route guard rejects ssh-node sentinel and leaves ssh-split to split rules`() {
        val json = builder.build(profile(), sshIn = endpoint)
        assertTrue(json.contains("\"auth_user\":[\"ssh-node-*\"],\"action\":\"reject\""))
        // The guard must come before the final rule and must not name ssh-split.
        val guardIndex = json.indexOf("\"auth_user\":[\"ssh-node-*\"],\"action\":\"reject\"")
        val finalIndex = json.indexOf("\"final\":")
        assertTrue(guardIndex > 0)
        assertTrue(finalIndex > guardIndex)
        assertFalse(json.contains("\"auth_user\":[\"ssh-split\"]"))
    }

    @Test
    fun `no ssh-in inbound or guard without the endpoint`() {
        val json = builder.build(profile())
        assertFalse(json.contains("\"tag\":\"ssh-in\""))
        assertFalse(json.contains("ssh-node-*"))
    }

    @Test
    fun `blocking config never carries ssh-in`() {
        val json = builder.buildBlocking()
        assertFalse(json.contains("\"tag\":\"ssh-in\""))
        assertFalse(json.contains("ssh-node-*"))
        assertTrue(json.contains("\"final\":\"block\""))
    }

    @Test
    fun `ssh-in password is not echoed into route rules or logs`() {
        val json = builder.build(profile(), sshIn = endpoint)
        val occurrences = Regex(Regex.escape("random-session-password")).findAll(json).count()
        assertEquals("password appears only in the inbound users block", 1, occurrences)
    }
}
