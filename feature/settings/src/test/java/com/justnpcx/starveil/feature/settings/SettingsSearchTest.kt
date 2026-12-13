package com.justnpcx.starveil.feature.settings

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The settings search's matching rule.
 *
 * The index lists a group's labels plus the words people actually type; this
 * pins the rule those lists are read with, without a screen or resources.
 */
class SettingsSearchTest {

    private val killSwitch = listOf(
        "Block on disconnect",
        "Always-on VPN",
        "kill switch",
        "vpn",
    )

    @Test
    fun `an empty query shows everything`() {
        assertTrue(settingsMatches(killSwitch, ""))
        assertTrue(settingsMatches(killSwitch, "   "))
    }

    @Test
    fun `case and surrounding spaces do not matter`() {
        assertTrue(settingsMatches(killSwitch, "  KILL "))
        assertTrue(settingsMatches(killSwitch, "Vpn"))
    }

    @Test
    fun `any of the group's texts may answer`() {
        assertTrue(settingsMatches(killSwitch, "disconnect"))
        assertTrue(settingsMatches(killSwitch, "always"))
    }

    @Test
    fun `a query the group does not carry does not match`() {
        assertFalse(settingsMatches(killSwitch, "privacy"))
        assertFalse(settingsMatches(killSwitch, "dns"))
    }

    @Test
    fun `chinese keywords match as typed`() {
        val privacy = listOf("隐私", "privacy")
        assertTrue(settingsMatches(privacy, "隐私"))
        assertTrue(settingsMatches(privacy, "PRIVACY"))
    }
}
