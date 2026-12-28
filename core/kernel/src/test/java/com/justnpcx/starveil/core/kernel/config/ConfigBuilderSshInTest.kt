package com.justnpcx.starveil.core.kernel.config

import com.justnpcx.starveil.core.kernel.registry.ProtocolRegistry
import com.justnpcx.starveil.core.model.LoopbackPorts
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.model.SshInEndpoint
import com.justnpcx.starveil.core.model.SshInSession
import com.justnpcx.starveil.core.model.VlessSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** [B-2 / I] ssh-in single definition: split user + concrete node users/rules. */
class ConfigBuilderSshInTest {

    private val builder = ConfigBuilder(ProtocolRegistry.default())

    private fun profile(name: String = "node", server: String = "r.example.com", port: Int = 443) = Profile(
        name = name,
        type = ProfileType.VLESS,
        server = server,
        port = port,
        settings = VlessSettings(uuid = "11111111-2222-3333-4444-555555555555"),
    )

    private val endpoint = SshInEndpoint(
        host = "127.0.0.1",
        port = LoopbackPorts.SSH_PROXY,
        username = "ssh-split",
        password = "random-session-password",
    )

    @Test
    fun `ssh-in inbound is emitted with loopback listen port and only the split user when no nodes`() {
        val json = builder.build(profile(), sshIn = endpoint)
        assertTrue(json.contains("\"type\":\"socks\",\"tag\":\"ssh-in\",\"listen\":\"127.0.0.1\""))
        assertTrue(json.contains("\"listen_port\":${LoopbackPorts.SSH_PROXY}"))
        assertTrue(json.contains("\"users\":[{\"username\":\"ssh-split\",\"password\":\"random-session-password\"}]"))
        assertFalse("no node users without node definitions", json.contains("\"username\":\"ssh-node"))
    }

    @Test
    fun `all available nodes get concrete users outbounds and auth_user rules`() {
        val a = profile("Tokyo", "a.example.com", 443)
        val b = profile("Osaka", "b.example.com", 8443)
        val json = builder.build(a, sshIn = endpoint, sshNodeProfiles = listOf(a, b))
        val userA = SshInSession.nodeUsername(a.nodeKey)
        val userB = SshInSession.nodeUsername(b.nodeKey)

        // One inbound only, carrying split + both node users with the session password.
        assertEquals(1, Regex(Regex.escape("\"tag\":\"ssh-in\"")).findAll(json).count())
        assertTrue(json.contains("\"username\":\"ssh-split\""))
        assertTrue(json.contains("\"username\":\"$userA\""))
        assertTrue(json.contains("\"username\":\"$userB\""))
        assertFalse(json.contains("ssh-node-*"))

        // Both node outbounds and their routing rules exist.
        assertTrue(json.contains("\"tag\":\"ssh-node-out-0\""))
        assertTrue(json.contains("\"tag\":\"ssh-node-out-1\""))
        val ruleA = "\"auth_user\":[\"$userA\"],\"action\":\"route\",\"outbound\":\"ssh-node-out-0\""
        val ruleB = "\"auth_user\":[\"$userB\"],\"action\":\"route\",\"outbound\":\"ssh-node-out-1\""
        assertTrue(json.contains(ruleA))
        assertTrue(json.contains(ruleB))
        assertTrue(json.indexOf(ruleA) < json.indexOf("\"final\":"))
        // ssh-split has no terminal rule: it falls through to split routing.
        assertFalse(json.contains("\"auth_user\":[\"ssh-split\"]"))
    }

    @Test
    fun `group config also emits node users and rules for all available nodes`() {
        val a = profile("Tokyo", "a.example.com", 443)
        val b = profile("Osaka", "b.example.com", 8443)
        val json = builder.build(listOf(a, b), sshIn = endpoint, sshNodeProfiles = listOf(a, b))
        val userA = SshInSession.nodeUsername(a.nodeKey)
        assertTrue(json.contains("\"username\":\"$userA\""))
        assertTrue(json.contains("\"auth_user\":[\"$userA\"],\"action\":\"route\",\"outbound\":\"ssh-node-out-0\""))
        assertTrue(json.contains("\"tag\":\"ssh-node-out-1\""))
    }

    @Test
    fun `duplicate definitions are emitted once`() {
        val a = profile("Tokyo", "a.example.com", 443)
        val json = builder.build(a, sshIn = endpoint, sshNodeProfiles = listOf(a, a))
        val user = SshInSession.nodeUsername(a.nodeKey)
        assertEquals(1, Regex(Regex.escape("\"username\":\"$user\"")).findAll(json).count())
        assertEquals(1, Regex(Regex.escape("\"tag\":\"ssh-node-out-0\"")).findAll(json).count())
        assertFalse(json.contains("\"tag\":\"ssh-node-out-1\""))
    }

    @Test
    fun `no ssh-in inbound users or node outbounds without the endpoint`() {
        val a = profile()
        val json = builder.build(a, sshNodeProfiles = listOf(a))
        assertFalse(json.contains("\"tag\":\"ssh-in\""))
        assertFalse(json.contains("ssh-node-"))
    }

    @Test
    fun `blocking config never carries ssh-in or node users`() {
        val json = builder.buildBlocking()
        assertFalse(json.contains("\"tag\":\"ssh-in\""))
        assertFalse(json.contains("ssh-node-"))
        assertTrue(json.contains("\"final\":\"block\""))
    }

    @Test
    fun `ssh-in password is not echoed into route rules or logs`() {
        val a = profile()
        val json = builder.build(a, sshIn = endpoint, sshNodeProfiles = listOf(a))
        val occurrences = Regex(Regex.escape("random-session-password")).findAll(json).count()
        // Appears in the inbound users list (split + node entries) only.
        assertEquals(2, occurrences)
        assertFalse(json.substringBefore("\"inbounds\"").contains("random-session-password"))
    }
}
