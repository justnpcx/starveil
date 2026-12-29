package com.justnpcx.starveil.feature.ssh.forward

import com.justnpcx.starveil.feature.ssh.data.SshForwardRuleEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ForwardRulesTest {

    private fun rule(
        type: String = ForwardRules.LOCAL,
        listenAddress: String = "0.0.0.0",
        listenPort: Int = 8080,
        targetAddress: String? = "10.0.0.5",
        targetPort: Int? = 80,
        bindLan: Int = 0,
        bindLanEffective: Int = 0,
    ) = SshForwardRuleEntity(
        uuid = "r1",
        hostUuid = "h1",
        type = type,
        listenAddress = listenAddress,
        listenPort = listenPort,
        targetAddress = targetAddress,
        targetPort = targetPort,
        bindLan = bindLan,
        bindLanEffective = bindLanEffective,
    )

    @Test
    fun `effective listen host is loopback unless intent and local confirm are both on`() {
        assertEquals("127.0.0.1", ForwardRules.effectiveListenHost(rule(bindLan = 0, bindLanEffective = 0)))
        assertEquals("127.0.0.1", ForwardRules.effectiveListenHost(rule(bindLan = 1, bindLanEffective = 0)))
        assertEquals("127.0.0.1", ForwardRules.effectiveListenHost(rule(bindLan = 0, bindLanEffective = 1)))
        assertEquals("0.0.0.0", ForwardRules.effectiveListenHost(rule(bindLan = 1, bindLanEffective = 1)))
        assertFalse(ForwardRules.isLanExposed(rule(bindLan = 1, bindLanEffective = 0)))
        assertTrue(ForwardRules.isLanExposed(rule(bindLan = 1, bindLanEffective = 1)))
    }

    @Test
    fun `labels show effective listen address and target`() {
        assertEquals(
            "127.0.0.1:8080 → 10.0.0.5:80",
            ForwardRules.targetLabel(rule(bindLan = 1, bindLanEffective = 0)),
        )
        assertEquals(
            "0.0.0.0:8080 → 10.0.0.5:80",
            ForwardRules.targetLabel(rule(bindLan = 1, bindLanEffective = 1)),
        )
        assertEquals(
            "127.0.0.1:1080 (SOCKS5)",
            ForwardRules.targetLabel(
                rule(type = ForwardRules.DYNAMIC, listenPort = 1080, targetAddress = null, targetPort = null),
            ),
        )
    }

    @Test
    fun `address validation rejects blanks whitespace and control characters`() {
        assertTrue(ForwardRules.isValidAddress("10.0.0.5"))
        assertTrue(ForwardRules.isValidAddress("example.internal"))
        assertFalse(ForwardRules.isValidAddress(""))
        assertFalse(ForwardRules.isValidAddress("   "))
        assertFalse(ForwardRules.isValidAddress("10.0.0.5 extra"))
        assertFalse(ForwardRules.isValidAddress("10.0.0.5\n"))
        assertFalse(ForwardRules.isValidAddress("bad\u202Eaddr"))
    }
}
