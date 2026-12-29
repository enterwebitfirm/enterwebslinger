package `in`.enterweb.slinger.feature.aiops

import `in`.enterweb.slinger.feature.aiops.engine.ConfigTranslatorEngine
import `in`.enterweb.slinger.feature.aiops.engine.DiffType
import `in`.enterweb.slinger.feature.aiops.engine.NetworkVendor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ConfigTranslatorTest {

    private lateinit var translator: ConfigTranslatorEngine

    @Before
    fun setUp() {
        translator = ConfigTranslatorEngine()
    }

    @Test
    fun testCiscoToJunosTranslation() {
        val ciscoConfig = """
            interface GigabitEthernet0/1
             ip address 10.0.10.1 255.255.255.0
             no shutdown
            ip route 0.0.0.0 0.0.0.0 10.0.10.254
        """.trimIndent()

        val result = translator.translate(ciscoConfig, NetworkVendor.CISCO_IOS, NetworkVendor.JUNIPER_JUNOS)

        assertTrue(result.translatedConfig.contains("set interfaces ge-0/0/1"))
        assertTrue(result.translatedConfig.contains("family inet address 10.0.10.1/24"))
        assertTrue(result.translatedConfig.contains("set routing-options static route 0.0.0.0/0 next-hop 10.0.10.254"))
        assertTrue(result.translatedConfig.contains("delete interfaces ge-0/0/1 disable"))
        assertTrue(result.diffLines.any { it.type == DiffType.INSERTION })
    }

    @Test
    fun testCiscoToFortiosTranslation() {
        val ciscoConfig = """
            interface GigabitEthernet0/1
             ip address 10.0.10.1 255.255.255.0
             no shutdown
        """.trimIndent()

        val result = translator.translate(ciscoConfig, NetworkVendor.CISCO_IOS, NetworkVendor.FORTINET_FORTIOS)

        assertTrue(result.translatedConfig.contains("config system interface"))
        assertTrue(result.translatedConfig.contains("set ip 10.0.10.1 255.255.255.0"))
        assertTrue(result.translatedConfig.contains("set status up"))
    }

    @Test
    fun testCiscoToMikrotikTranslation() {
        val ciscoConfig = """
            ip address 10.0.10.1 255.255.255.0
            ip route 0.0.0.0 0.0.0.0 10.0.10.254
            vlan 30
        """.trimIndent()

        val result = translator.translate(ciscoConfig, NetworkVendor.CISCO_IOS, NetworkVendor.MIKROTIK_ROUTEROS)

        assertTrue(result.translatedConfig.contains("/ip address add address=10.0.10.1/24"))
        assertTrue(result.translatedConfig.contains("/ip route add dst-address=0.0.0.0/0 gateway=10.0.10.254"))
        assertTrue(result.translatedConfig.contains("/interface vlan add name=vlan30 vlan-id=30"))
    }

    @Test
    fun testCiscoToPanosTranslation() {
        val ciscoConfig = """
            ip address 10.0.10.1 255.255.255.0
            ip route 0.0.0.0 0.0.0.0 10.0.10.254
        """.trimIndent()

        val result = translator.translate(ciscoConfig, NetworkVendor.CISCO_IOS, NetworkVendor.PALO_ALTO_PANOS)

        assertTrue(result.translatedConfig.contains("set network interface ethernet ethernet1/1 layer3 ip 10.0.10.1/24"))
        assertTrue(result.translatedConfig.contains("set network virtual-router default"))
    }

    @Test
    fun testCiscoToOpnsenseTranslation() {
        val ciscoConfig = "ip address 10.0.10.1 255.255.255.0"
        val result = translator.translate(ciscoConfig, NetworkVendor.CISCO_IOS, NetworkVendor.OPNSENSE_PFSENSE)

        assertTrue(result.translatedConfig.contains("<interfaces>"))
        assertTrue(result.translatedConfig.contains("<ipaddr>10.0.10.1</ipaddr>"))
        assertTrue(result.translatedConfig.contains("<subnet>24</subnet>"))
    }

    @Test
    fun testCiscoToSophosTranslation() {
        val ciscoConfig = "ip address 10.0.10.1 255.255.255.0"
        val result = translator.translate(ciscoConfig, NetworkVendor.CISCO_IOS, NetworkVendor.SOPHOS_SFOS)

        assertTrue(result.translatedConfig.contains("system network interface edit Port1 ip 10.0.10.1 netmask 24"))
    }

    @Test
    fun testMyersDiffCalculation() {
        val orig = listOf("interface Gi0/1", " ip address 10.0.10.1")
        val trans = listOf("set interfaces ge-0/0/1", " set address 10.0.10.1/24")
        val diff = translator.computeMyersDiff(orig, trans)

        assertTrue(diff.any { it.type == DiffType.DELETION })
        assertTrue(diff.any { it.type == DiffType.INSERTION })
    }
}
