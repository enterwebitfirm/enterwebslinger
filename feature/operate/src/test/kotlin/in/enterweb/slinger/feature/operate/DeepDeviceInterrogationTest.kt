package `in`.enterweb.slinger.feature.operate

import `in`.enterweb.slinger.feature.operate.engine.TerminalEngine
import `in`.enterweb.slinger.feature.operate.engine.VendorFamily
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeepDeviceInterrogationTest {

    @Test
    fun testVendorDetection_fromEnterpriseOids() {
        assertEquals(VendorFamily.FORTINET, VendorFamily.detectFromOid(".1.3.6.1.4.1.12356.101.1.1"))
        assertEquals(VendorFamily.PALO_ALTO, VendorFamily.detectFromOid("1.3.6.1.4.1.25461.2.3.1"))
        assertEquals(VendorFamily.CISCO, VendorFamily.detectFromOid(".1.3.6.1.4.1.9.1.283"))
        assertEquals(VendorFamily.MIKROTIK, VendorFamily.detectFromOid(".1.3.6.1.4.1.14988.1"))
        assertEquals(VendorFamily.JUNIPER, VendorFamily.detectFromOid(".1.3.6.1.4.1.2636.1.1.1.2"))
        assertEquals(VendorFamily.PFSENSE_OPNSENSE, VendorFamily.detectFromOid(".1.3.6.1.4.1.12325.1.200.1.3.1"))
        assertEquals(VendorFamily.LINUX_GENERIC, VendorFamily.detectFromOid(".1.3.6.1.4.1.8072.3.2.10"))
        assertEquals(VendorFamily.UNKNOWN, VendorFamily.detectFromOid(".1.3.6.1.4.1.99999.1"))
    }

    @Test
    fun testVendorDetection_fromBanners() {
        assertEquals(VendorFamily.FORTINET, VendorFamily.detectFromBanner("SSH-2.0-FortiGate-60F"))
        assertEquals(VendorFamily.PALO_ALTO, VendorFamily.detectFromBanner("Server: PAN-OS 10.2"))
        assertEquals(VendorFamily.CISCO, VendorFamily.detectFromBanner("SSH-2.0-Cisco-1.25"))
        assertEquals(VendorFamily.MIKROTIK, VendorFamily.detectFromBanner("SSH-2.0-ROSSSH"))
        assertEquals(VendorFamily.JUNIPER, VendorFamily.detectFromBanner("SSH-2.0-OpenSSH_7.4 Junos"))
        assertEquals(VendorFamily.PFSENSE_OPNSENSE, VendorFamily.detectFromBanner("pfSense WebGUI"))
        assertEquals(VendorFamily.LINUX_GENERIC, VendorFamily.detectFromBanner("Linux 5.15.0-generic Ubuntu"))
    }

    @Test
    fun testCiscoShowVersionParser() {
        val mockTerminalEngine = TerminalEngine(
            activeSessionRegistry = org.mockito.Mockito.mock(`in`.enterweb.slinger.core.sessions.registry.ActiveSessionRegistry::class.java),
            credentialVault = org.mockito.Mockito.mock(`in`.enterweb.slinger.core.security.CredentialVault::class.java),
            hostKeyFingerprintDao = org.mockito.Mockito.mock(`in`.enterweb.slinger.core.data.local.HostKeyFingerprintDao::class.java),
            telnetClientEngine = org.mockito.Mockito.mock(`in`.enterweb.slinger.core.network.telnet.TelnetClientEngine::class.java),
            auditLogRepository = org.mockito.Mockito.mock(`in`.enterweb.slinger.core.data.repository.AuditLogRepository::class.java)
        )

        val output = """
            Cisco IOS Software, C2960X Software (C2960X-UNIVERSALK9-M), Version 15.2(7)E7, RELEASE SOFTWARE (fc3)
            Technical Support: http://www.cisco.com/techsupport
            Copyright (c) 1986-2022 by Cisco Systems, Inc.
            Compiled Thu 17-Feb-22 08:35 by prod_rel_team

            Switch uptime is 42 weeks, 3 days, 14 hours, 28 minutes
            System returned to ROM by power-on
            System restarted at 11:24:18 UTC Tue Feb 1 2022
            System image file is "flash:/c2960x-universalk9-mz.152-7.E7.bin"

            cisco WS-C2960X-48FPS-L (APM86392) processor (revision B0) with 524288K bytes of memory.
            Processor board ID FCW2145A0Z7
            Last reset from power-on
            1 Virtual Ethernet interface
            48 Gigabit Ethernet interfaces
            4 Small Form-factor Pluggable(SFP) interfaces
            512K bytes of flash-simulated non-volatile configuration memory.
            Base ethernet MAC Address       : 70:70:8B:2A:44:00
            Motherboard assembly number     : 73-14197-03
            Power supply part number        : 341-0529-02
            Motherboard serial number       : FOC21442V1B
            Model revision number           : B0
            Motherboard revision number     : A0
            Model number                    : WS-C2960X-48FPS-L
            System serial number            : FCW2145A0Z7
        """.trimIndent()

        val parsed = mockTerminalEngine.parseShowVersion(output)
        assertEquals("FCW2145A0Z7", parsed.serialNumber)
        assertEquals("42 weeks, 3 days, 14 hours, 28 minutes", parsed.uptime)
        assertTrue(parsed.osVersion.contains("15.2(7)E7"))
    }

    @Test
    fun testCiscoShowIpInterfaceBriefParser() {
        val mockTerminalEngine = TerminalEngine(
            activeSessionRegistry = org.mockito.Mockito.mock(`in`.enterweb.slinger.core.sessions.registry.ActiveSessionRegistry::class.java),
            credentialVault = org.mockito.Mockito.mock(`in`.enterweb.slinger.core.security.CredentialVault::class.java),
            hostKeyFingerprintDao = org.mockito.Mockito.mock(`in`.enterweb.slinger.core.data.local.HostKeyFingerprintDao::class.java),
            telnetClientEngine = org.mockito.Mockito.mock(`in`.enterweb.slinger.core.network.telnet.TelnetClientEngine::class.java),
            auditLogRepository = org.mockito.Mockito.mock(`in`.enterweb.slinger.core.data.repository.AuditLogRepository::class.java)
        )

        val output = """
            Interface              IP-Address      OK? Method Status                Protocol
            GigabitEthernet0/1     unassigned      YES unset  up                    up
            GigabitEthernet0/2     10.10.20.1      YES manual up                    up
            GigabitEthernet0/3     unassigned      YES unset  administratively down down
            Vlan1                  192.168.1.254   YES NVRAM  up                    up
        """.trimIndent()

        val parsed = mockTerminalEngine.parseShowIpInterfaceBrief(output)
        assertEquals(4, parsed.size)
        assertEquals("GigabitEthernet0/1", parsed[0].interfaceName)
        assertEquals("up", parsed[0].status)
        assertEquals("10.10.20.1", parsed[1].ipAddress)
        assertEquals("administratively down", parsed[2].status)
        assertEquals("down", parsed[2].protocol)
        assertEquals("Vlan1", parsed[3].interfaceName)
        assertEquals("192.168.1.254", parsed[3].ipAddress)
    }

    @Test
    fun testDeepInspectorTabIndexClamping() {
        assertEquals(0, `in`.enterweb.slinger.feature.operate.tools.clampInspectorTabIndex(-3, 7))
        assertEquals(0, `in`.enterweb.slinger.feature.operate.tools.clampInspectorTabIndex(0, 7))
        assertEquals(4, `in`.enterweb.slinger.feature.operate.tools.clampInspectorTabIndex(4, 7))
        assertEquals(6, `in`.enterweb.slinger.feature.operate.tools.clampInspectorTabIndex(99, 7))
        assertEquals(0, `in`.enterweb.slinger.feature.operate.tools.clampInspectorTabIndex(2, 0))
    }
}
