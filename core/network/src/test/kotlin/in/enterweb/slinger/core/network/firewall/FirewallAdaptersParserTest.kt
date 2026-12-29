package `in`.enterweb.slinger.core.network.firewall

import `in`.enterweb.slinger.core.network.firewall.adapter.FortiGateFortiOSAdapter
import `in`.enterweb.slinger.core.network.firewall.adapter.JuniperSrxAdapter
import `in`.enterweb.slinger.core.network.firewall.adapter.MikroTikAdapter
import `in`.enterweb.slinger.core.network.firewall.adapter.OPNsenseAdapter
import `in`.enterweb.slinger.core.network.firewall.adapter.PaloAltoPanOsAdapter
import `in`.enterweb.slinger.core.network.firewall.adapter.SophosSfosAdapter
import `in`.enterweb.slinger.core.network.snmp.SnmpClientEngine
import `in`.enterweb.slinger.core.network.tls.SecureClientFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FirewallAdaptersParserTest {

    private val mockSecureClientFactory = mock(SecureClientFactory::class.java)
    private val mockSnmpClientEngine = mock(SnmpClientEngine::class.java)

    @Test
    fun testSophosXmlApiParser_parsesSystemInfoAndRules() {
        val adapter = SophosSfosAdapter(mockSecureClientFactory, mockSnmpClientEngine)

        val xmlSystemInfo = """
            <Response APIVersion="1900.1">
                <Status code="200">Configuration applied successfully.</Status>
                <SystemInfo>
                    <Model>Sophos XGS 2100</Model>
                    <ApplianceVersion>SFOS 20.0.1 MR-1</ApplianceVersion>
                    <SerialNumber>C2100987654321A</SerialNumber>
                    <Uptime>864000</Uptime>
                </SystemInfo>
            </Response>
        """.trimIndent()

        val sysInfo = adapter.parseSystemInfoXml(xmlSystemInfo)
        assertEquals("Sophos XGS 2100", sysInfo.model)
        assertEquals("SFOS 20.0.1 MR-1", sysInfo.firmware)
        assertEquals("C2100987654321A", sysInfo.serial)
        assertEquals(864000L, sysInfo.uptime)

        val xmlRules = """
            <Response APIVersion="1900.1">
                <FirewallRule>
                    <Name>ALLOW_LAN_OUTBOUND</Name>
                    <Status>Enable</Status>
                    <Action>PERMIT</Action>
                    <HitCount>12540</HitCount>
                </FirewallRule>
                <FirewallRule>
                    <Name>BLOCK_SUSPICIOUS</Name>
                    <Status>Disable</Status>
                    <Action>DENY</Action>
                    <HitCount>45</HitCount>
                </FirewallRule>
            </Response>
        """.trimIndent()

        val rules = adapter.parseFirewallRulesXml(xmlRules)
        assertEquals(2, rules.size)
        assertEquals("ALLOW_LAN_OUTBOUND", rules[0].name)
        assertTrue(rules[0].isEnabled)
        assertEquals(12540L, rules[0].hitCount)
        assertEquals("BLOCK_SUSPICIOUS", rules[1].name)
        assertFalse(rules[1].isEnabled)
    }

    @Test
    fun testFortiOSJsonParser_parsesUsageAndPolicies() {
        val adapter = FortiGateFortiOSAdapter(mockSecureClientFactory)

        val jsonUsage = """
            {
                "results": {
                    "cpu": [{ "current": 22 }],
                    "mem": [{ "current": 48 }],
                    "disk": [{ "current": 19 }],
                    "session": [{ "current": 3810 }]
                }
            }
        """.trimIndent()

        val usage = adapter.parseResourceUsage(jsonUsage)
        assertEquals(22, usage.cpu)
        assertEquals(48, usage.mem)
        assertEquals(19, usage.disk)
        assertEquals(3810L, usage.sessions)

        val jsonPolicies = """
            {
                "results": [
                    {
                        "policyid": 10,
                        "name": "LAN_TO_WAN",
                        "action": "accept",
                        "status": "enable",
                        "hitcount": 94210
                    },
                    {
                        "policyid": 20,
                        "name": "BLOCK_TOR",
                        "action": "deny",
                        "status": "disable",
                        "hitcount": 12
                    }
                ]
            }
        """.trimIndent()

        val policies = adapter.parsePoliciesJson(jsonPolicies)
        assertEquals(2, policies.size)
        assertEquals("LAN_TO_WAN", policies[0].name)
        assertEquals("PERMIT", policies[0].action)
        assertTrue(policies[0].isEnabled)
        assertEquals(94210L, policies[0].hitCount)
        assertEquals("BLOCK_TOR", policies[1].name)
        assertEquals("DENY", policies[1].action)
        assertFalse(policies[1].isEnabled)
    }

    @Test
    fun testPanOsXmlParser_parsesSystemInfoAndSessions() {
        val adapter = PaloAltoPanOsAdapter(mockSecureClientFactory)

        val xmlSysInfo = """
            <response status="success">
                <result>
                    <system>
                        <model>PA-3220</model>
                        <sw-version>11.1.2-h3</sw-version>
                        <serial>015301004921</serial>
                        <uptime>12 days, 4 hours</uptime>
                    </system>
                </result>
            </response>
        """.trimIndent()

        val info = adapter.parsePanSystemInfo(xmlSysInfo)
        assertEquals("PA-3220", info.model)
        assertEquals("11.1.2-h3", info.swVersion)
        assertEquals("015301004921", info.serial)
        assertEquals(12 * 86400L, info.uptimeSeconds)

        val xmlSessions = """
            <response status="success">
                <result>
                    <num-active>8940</num-active>
                    <num-max>500000</num-max>
                </result>
            </response>
        """.trimIndent()

        val count = adapter.parsePanSessionCount(xmlSessions)
        assertEquals(8940L, count)
    }

    @Test
    fun testOPNsenseInterfaceParser_parsesNetworkStats() {
        val adapter = OPNsenseAdapter(mockSecureClientFactory)

        val jsonStats = """
            {
                "igb0": {
                    "status": "up",
                    "bytes received": 125000000,
                    "bytes transmitted": 45000000,
                    "input errors": 2,
                    "output errors": 0,
                    "input drops": 1
                },
                "igb1": {
                    "status": "down",
                    "bytes received": 0,
                    "bytes transmitted": 0,
                    "input errors": 0,
                    "output errors": 0,
                    "input drops": 0
                }
            }
        """.trimIndent()

        val ifaces = adapter.parseInterfaceStatisticsJson(jsonStats)
        assertEquals(2, ifaces.size)
        val igb0 = ifaces.first { it.name == "igb0" }
        assertTrue(igb0.isUp)
        assertEquals(125000000L, igb0.rxBytes)
        assertEquals(45000000L, igb0.txBytes)
        assertEquals(2L, igb0.rxErrors)

        val igb1 = ifaces.first { it.name == "igb1" }
        assertFalse(igb1.isUp)
    }

    @Test
    fun testMikroTikParser_parsesResourcesAndRules() {
        val adapter = MikroTikAdapter(mockSecureClientFactory, mockSnmpClientEngine)

        val jsonResource = """
            {
                "cpu-load": 25,
                "free-memory": 750000000,
                "total-memory": 1000000000,
                "free-hdd-space": 60000000,
                "total-hdd-space": 100000000,
                "board-name": "CCR2004-16G-2S+",
                "version": "7.12.1"
            }
        """.trimIndent()

        val health = adapter.parseResourceJson(jsonResource)
        assertEquals(25, health.cpuPercent)
        assertEquals(25, health.memoryPercent)
        assertEquals(40, health.diskPercent)
        assertEquals("CCR2004-16G-2S+", health.model)
        assertEquals("RouterOS 7.12.1", health.firmwareVersion)

        val jsonRules = """
            [
                {
                    ".id": "*1",
                    "comment": "DEFCONF_ALLOW_LAN",
                    "chain": "forward",
                    "action": "accept",
                    "protocol": "tcp",
                    "dst-port": "443",
                    "bytes": 98120,
                    "disabled": false
                }
            ]
        """.trimIndent()

        val rules = adapter.parseRulesJson(jsonRules)
        assertEquals(1, rules.size)
        assertEquals("DEFCONF_ALLOW_LAN", rules[0].name)
        assertEquals("PERMIT", rules[0].action)
        assertTrue(rules[0].isEnabled)
        assertEquals(98120L, rules[0].hitCount)
    }

    @Test
    fun testJuniperSrxParser_parsesRouteEngineAndPolicies() {
        val adapter = JuniperSrxAdapter(mockSecureClientFactory, mockSnmpClientEngine)

        val xmlRouteEngine = """
            <route-engine-information>
                <route-engine>
                    <model>SRX300</model>
                    <cpu-idle>88</cpu-idle>
                    <memory-buffer-utilization>42</memory-buffer-utilization>
                    <up-time>120000</up-time>
                </route-engine>
            </route-engine-information>
        """.trimIndent()

        val health = adapter.parseRouteEngineXml(xmlRouteEngine)
        assertEquals(12, health.cpuPercent) // 100 - 88
        assertEquals(42, health.memoryPercent)
        assertEquals("SRX300", health.model)

        val xmlPolicies = """
            <security-policies>
                <security-policy>
                    <policy-name>TRUST_TO_UNTRUST_WEB</policy-name>
                    <policy-action>permit</policy-action>
                    <from-zone-name>trust</from-zone-name>
                    <to-zone-name>untrust</to-zone-name>
                </security-policy>
            </security-policies>
        """.trimIndent()

        val policies = adapter.parsePoliciesXml(xmlPolicies)
        assertEquals(1, policies.size)
        assertEquals("TRUST_TO_UNTRUST_WEB", policies[0].name)
        assertEquals("PERMIT", policies[0].action)
        assertEquals("trust", policies[0].sourceZone)
        assertEquals("untrust", policies[0].destZone)
    }
}
