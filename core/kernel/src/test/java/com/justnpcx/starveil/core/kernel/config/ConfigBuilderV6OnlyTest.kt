package com.justnpcx.starveil.core.kernel.config

import com.justnpcx.starveil.core.kernel.protocol.StarveilProtocols
import com.justnpcx.starveil.core.kernel.registry.ProtocolRegistry
import com.justnpcx.starveil.core.model.GroupMode
import com.justnpcx.starveil.core.model.MainlandRuleSets
import com.justnpcx.starveil.core.model.MatcherKind
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.ProfileType
import com.justnpcx.starveil.core.model.Rule
import com.justnpcx.starveil.core.model.RuleAction
import com.justnpcx.starveil.core.model.RuleMatcher
import com.justnpcx.starveil.core.model.VlessSettings
import com.justnpcx.starveil.core.model.WireGuardPeer
import com.justnpcx.starveil.core.model.WireGuardSettings
import com.justnpcx.starveil.core.model.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Q-round IPv6-only WireGuard: a redacted route64-shaped fixture and the
 * config assertions for tun, DNS64 servers, strategy, rule split, AllowedIPs
 * and keepalive. All keys are placeholders, never real credentials.
 */
class ConfigBuilderV6OnlyTest {

    private val builder = ConfigBuilder(ProtocolRegistry.default())

    private val route64Conf = """
        # Redacted route64-like fixture: all keys are placeholders.
        [Interface]
        PrivateKey = PLACEHOLDER_PRIVATE_KEY_NOT_REAL
        Address = 2001:db8:1:2::3/64
        DNS = 2001:db8::53, 2001:db8:1::53, 2001:db8:2::53, 2001:db8:3::53
        MTU = 1280
        ListenPort = 51821

        [Peer]
        PublicKey = PLACEHOLDER_PUBLIC_KEY_NOT_REAL
        PresharedKey = PLACEHOLDER_PSK_NOT_REAL
        AllowedIPs = ::/1, 8000::/1
        Endpoint = 198.51.100.10:51820
        PersistentKeepalive = 15
    """.trimIndent()

    private fun parsed(): Profile =
        StarveilProtocols.parseWireGuardConf(route64Conf)
            ?: error("fixture did not parse")

    @Suppress("UNCHECKED_CAST")
    private fun dnsOf(json: String): Map<String, Any?> =
        Json.parseObject(json)["dns"] as Map<String, Any?>

    @Suppress("UNCHECKED_CAST")
    private fun tunOf(json: String): Map<String, Any?> {
        val inbounds = Json.parseObject(json)["inbounds"] as List<Map<String, Any?>>
        return inbounds.first { it["type"] == "tun" }
    }

    @Suppress("UNCHECKED_CAST")
    private fun serversOf(dns: Map<String, Any?>): List<Map<String, Any?>> =
        dns["servers"] as List<Map<String, Any?>>

    @Suppress("UNCHECKED_CAST")
    private fun rulesOf(dns: Map<String, Any?>): List<Map<String, Any?>> =
        dns["rules"] as List<Map<String, Any?>>

    @Test
    fun `v6-only forces the tun IPv6 address even when the network has no IPv6`() {
        val json = builder.build(parsed(), ipv6 = false)
        val address = tunOf(json)["address"] as List<*>
        assertEquals(listOf("172.19.0.1/30", ConfigBuilder.IPV6_TUN_ADDRESS), address)
    }

    @Test
    fun `DNS64 servers keep import order and detour through the WireGuard endpoint`() {
        val json = builder.build(parsed(), ipv6 = false)
        val dns = dnsOf(json)
        assertEquals("prefer_ipv6", dns["strategy"])
        val udp = serversOf(dns).filter { it["type"] == "udp" }
        assertEquals(
            listOf(
                "2001:db8::53",
                "2001:db8:1::53",
                "2001:db8:2::53",
                "2001:db8:3::53",
            ),
            udp.map { it["server"] },
        )
        assertEquals(listOf(53, 53, 53, 53), udp.map { (it["server_port"] as Number).toInt() })
        assertEquals(listOf("proxy", "proxy", "proxy", "proxy"), udp.map { it["detour"] })
        assertEquals(
            listOf("wg-dns-0", "wg-dns-1", "wg-dns-2", "wg-dns-3"),
            udp.map { it["tag"] },
        )
        assertEquals("wg-dns-0", dns["final"])
    }

    @Test
    fun `proxy domains have no AAAA suppression and every DNS64 server is evaluated in order`() {
        val json = builder.build(parsed(), ipv6 = true)
        val rules = rulesOf(dnsOf(json))

        assertTrue(
            "proxy domains must not get an empty-AAAA predefined rule",
            rules.none { it["action"] == "predefined" && it["query_type"] == listOf("AAAA") },
        )

        val evaluates = rules.filter { it["action"] == "evaluate" }
        assertEquals(listOf("wg-dns-0", "wg-dns-1", "wg-dns-2", "wg-dns-3"), evaluates.map { it["server"] })
        assertEquals(evaluates.map { it["tag"] }, evaluates.map { it["server"] })

        val responds = rules.filter { it["action"] == "respond" }
        assertEquals(
            listOf("wg-dns-0", "wg-dns-1", "wg-dns-2", "wg-dns-3"),
            responds.map { it["match_response"] },
        )
        // Ordered fallback: first server's respond precedes the second's.
        assertTrue(rules.indexOf(responds[0]) < rules.indexOf(responds[1]))
        assertEquals("NOERROR", responds[0]["response_rcode"])
    }

    @Test
    fun `direct rules and domestic names stay on their own resolvers, before DNS64`() {
        val mainland = MainlandRuleSets(
            geositeCnPath = "/data/user/0/app/files/rulesets/geosite-cn.srs",
            geoipCnPath = "/data/user/0/app/files/rulesets/geoip-cn.srs",
        )
        val rules = listOf(
            Rule(matcher = RuleMatcher(MatcherKind.DOMAIN, "direct.example"), action = RuleAction.DIRECT),
            Rule(matcher = RuleMatcher(MatcherKind.DOMAIN_SUFFIX, "proxied.example"), action = RuleAction.PROXY),
        )
        val json = builder.build(
            parsed(),
            rules = rules,
            mainland = mainland,
            preset = com.justnpcx.starveil.core.model.RoutePreset.BYPASS_MAINLAND,
            ipv6 = true,
        )
        val dnsRules = rulesOf(dnsOf(json))

        val directRule = dnsRules.first { it["domain"] == listOf("direct.example") }
        assertEquals("route", directRule["action"])
        assertEquals("local", directRule["server"])

        val cnRule = dnsRules.first { it["rule_set"] == "geosite-cn" }
        assertEquals("route", cnRule["action"])
        assertEquals("dns-cn", cnRule["server"])

        val firstEvaluate = dnsRules.indexOfFirst { it["action"] == "evaluate" }
        assertTrue("direct rule must be before DNS64 evaluate", dnsRules.indexOf(directRule) < firstEvaluate)
        assertTrue("domestic rule must be before DNS64 evaluate", dnsRules.indexOf(cnRule) < firstEvaluate)
        // The proxied domain is not routed to local/dns-cn: it falls through to DNS64.
        assertTrue(dnsRules.none { (it["domain_suffix"] as? List<*>)?.contains("proxied.example") == true })
        // dns-cn exists for the domestic branch and resolves its own host locally.
        val cnServer = serversOf(dnsOf(json)).first { it["tag"] == "dns-cn" }
        assertEquals("https", cnServer["type"])
        assertEquals("local", cnServer["domain_resolver"])
    }

    @Test
    fun `AllowedIPs, keepalive, psk and IPv4 endpoint stay verbatim in the endpoint`() {
        val json = builder.build(parsed(), ipv6 = false)
        assertTrue(json.contains("\"address\":\"198.51.100.10\",\"port\":51820"))
        assertTrue(json.contains("\"pre_shared_key\":\"PLACEHOLDER_PSK_NOT_REAL\""))
        assertTrue(json.contains("\"allowed_ips\":[\"::/1\",\"8000::/1\"]"))
        assertTrue(json.contains("\"persistent_keepalive_interval\":15"))
        assertTrue(json.contains("\"address\":[\"2001:db8:1:2::3/64\"]"))
        assertTrue(json.contains("\"mtu\":1280"))
        assertTrue(json.contains("\"listen_port\":51821"))
        assertFalse("AllowedIPs must never be rewritten to ::/0", json.contains("\"allowed_ips\":[\"::/0\"]"))
    }

    @Test
    fun `a v6-only node with no DNS fails explicitly instead of connecting broken`() {
        val profile = parsed().copy(
            settings = (parsed().settings as WireGuardSettings).copy(dns = emptyList()),
        )
        assertThrows(WireGuardDnsMissingException::class.java) {
            builder.build(profile, ipv6 = false)
        }
    }

    @Test
    fun `a non-v6-only profile ignores imported DNS and matches the baseline byte for byte`() {
        val dualStack = Profile(
            name = "wg-dual",
            type = ProfileType.WIREGUARD,
            server = "wg.example.com",
            port = 51820,
            settings = WireGuardSettings(
                privateKey = "PLACEHOLDER_PRIVATE_KEY_NOT_REAL",
                address = listOf("10.7.0.2/32", "2001:db8::2/128"),
                peers = listOf(
                    WireGuardPeer(
                        publicKey = "PLACEHOLDER_PUBLIC_KEY_NOT_REAL",
                        endpointAddress = "wg.example.com",
                        endpointPort = 51820,
                        allowedIps = listOf("0.0.0.0/0", "::/0"),
                        persistentKeepalive = 25,
                    ),
                ),
                dns = listOf("2001:db8::53", "2001:db8:1::53"),
            ),
        )
        val withDns = builder.build(dualStack, ipv6 = false)
        val withoutDns = builder.build(
            dualStack.copy(settings = (dualStack.settings as WireGuardSettings).copy(dns = emptyList())),
            ipv6 = false,
        )
        assertEquals(withoutDns, withDns)
        val dns = dnsOf(withDns)
        assertEquals("ipv4_only", dns["strategy"])
        assertTrue(serversOf(dns).none { it["tag"].toString().startsWith("wg-dns-") })
        val address = tunOf(withDns)["address"] as List<*>
        assertEquals(listOf("172.19.0.1/30"), address)
    }

    @Test
    fun `a group of v6-only WireGuard members detours each DNS server through its own endpoint`() {
        val first = parsed()
        val second = parsed().copy(
            name = "second",
            settings = (parsed().settings as WireGuardSettings).copy(
                address = listOf("2001:db8:9:9::3/64"),
                dns = listOf("2001:db8:10::53", "2001:db8:11::53"),
            ),
        )
        val json = builder.build(listOf(first, second), mode = GroupMode.SELECTOR, ipv6 = false)
        val dns = dnsOf(json)
        assertEquals("prefer_ipv6", dns["strategy"])
        val udp = serversOf(dns).filter { it["type"] == "udp" }
        assertEquals(
            listOf(
                "2001:db8::53",
                "2001:db8:1::53",
                "2001:db8:2::53",
                "2001:db8:3::53",
                "2001:db8:10::53",
                "2001:db8:11::53",
            ),
            udp.map { it["server"] },
        )
        assertEquals(
            listOf("proxy-0", "proxy-0", "proxy-0", "proxy-0", "proxy-1", "proxy-1"),
            udp.map { it["detour"] },
        )
        val address = tunOf(json)["address"] as List<*>
        assertEquals(listOf("172.19.0.1/30", ConfigBuilder.IPV6_TUN_ADDRESS), address)
    }

    @Test
    fun `a mixed group that is not all v6-only keeps the baseline DNS block`() {
        val vless = Profile(
            name = "vless",
            type = ProfileType.VLESS,
            server = "r.example.com",
            port = 443,
            settings = VlessSettings(uuid = "11111111-2222-3333-4444-555555555555"),
        )
        val json = builder.build(listOf(parsed(), vless), ipv6 = false)
        val dns = dnsOf(json)
        assertEquals("ipv4_only", dns["strategy"])
        assertTrue(serversOf(dns).none { it["tag"].toString().startsWith("wg-dns-") })
        val address = tunOf(json)["address"] as List<*>
        assertEquals(listOf("172.19.0.1/30"), address)
    }
}
