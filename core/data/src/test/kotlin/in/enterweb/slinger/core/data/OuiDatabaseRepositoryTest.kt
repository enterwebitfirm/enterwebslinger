package `in`.enterweb.slinger.core.data

import `in`.enterweb.slinger.core.data.repository.OuiDatabaseRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class OuiDatabaseRepositoryTest {

    private lateinit var repository: OuiDatabaseRepository

    @Before
    fun setUp() {
        repository = OuiDatabaseRepository()
    }

    @Test
    fun testResolveKnownSeedVendors() {
        assertEquals("Cisco Systems", repository.resolveVendor("00:00:0C:11:22:33"))
        assertEquals("Ubiquiti Networks", repository.resolveVendor("04:18:D6:AA:BB:CC"))
        assertEquals("Apple", repository.resolveVendor("70:3A:0E:12:34:56"))
        assertEquals("Raspberry Pi Foundation", repository.resolveVendor("B8:27:EB:00:11:22"))
        assertEquals("MikroTik", repository.resolveVendor("00:0C:42:AA:BB:CC"))
    }

    @Test
    fun testDecodeGloballyUniqueUnicastMac() {
        // Cisco 00:00:0C:4A:12:34 (0x00: bit 0 = 0 unicast, bit 1 = 0 globally unique)
        val info = repository.decodeMac("00:00:0C:4A:12:34")
        assertEquals("00:00:0C:4A:12:34", info.macAddress)
        assertEquals("00:00:0C:4A:12:34", info.normalizedMac)
        assertEquals("00:00:0C", info.ouiPrefix)
        assertEquals("Cisco Systems", info.vendorName)
        assertFalse(info.isMulticast)
        assertFalse(info.isLocallyAdministered)
        assertEquals("00000000", info.firstOctetBinary)
        assertTrue(info.bit0IgText.contains("Unicast"))
        assertTrue(info.bit1UlText.contains("Globally Unique"))
        assertEquals("00-00-0C-4A-12-34", info.hyphenFormat)
        assertEquals("0000.0c4a.1234", info.ciscoFormat)
        assertEquals("00000C4A1234", info.bareUpperFormat)

        // EUI-64 check: 00 xor 02 = 02 -> fe80::0200:0cff:fe4a:1234
        assertEquals("fe80::0200:0cff:fe4a:1234", info.derivedEui64Ipv6)
        assertEquals("ff02::1:ff4a:1234", info.solicitedNodeMulticast)
        assertEquals("33:33:ff:4a:12:34", info.ethernetMulticastMapping)
    }

    @Test
    fun testDecodeLocallyAdministeredPrivacyMac() {
        // DA:A1:19:8C:3F:2B -> 0xDA = 1101 1010b -> bit 1 = 1 (Locally Administered), second nibble A (OS privacy randomized)
        val info = repository.decodeMac("DA-A1-19-8C-3F-2B")
        assertTrue(info.isLocallyAdministered)
        assertFalse(info.isMulticast)
        assertTrue(info.isOsRandomized)
        assertNotNull(info.randomizationDetail)
        assertTrue(info.randomizationDetail!!.contains("Privacy MAC"))
        assertEquals("11011010", info.firstOctetBinary)
        assertTrue(info.vendorName.contains("Randomized / Locally Administered"))
    }

    @Test
    fun testDecodeMulticastMac() {
        // 01:00:5E:00:00:01 (IPv4 Multicast) -> 0x01: bit 0 = 1 (Multicast)
        val info = repository.decodeMac("01005E000001")
        assertTrue(info.isMulticast)
        assertEquals("01:00:5E:00:00:01", info.normalizedMac)
        assertTrue(info.specialPurposeTag!!.contains("IPv4 Multicast Destination"))
    }

    @Test
    fun testSpecialPurposeRoutingAndHypervisorMacs() {
        // VRRP IPv4: 00:00:5E:00:01:0A (VRID 10)
        val vrrp = repository.decodeMac("00:00:5E:00:01:0A")
        assertTrue(vrrp.specialPurposeTag!!.contains("VRRP IPv4"))

        // HSRP v1: 00:00:0C:07:AC:01 (Group 1)
        val hsrp1 = repository.decodeMac("00-00-0C-07-AC-01")
        assertTrue(hsrp1.specialPurposeTag!!.contains("HSRP v1"))

        // STP Bridge: 01:80:C2:00:00:00
        val stp = repository.decodeMac("0180.c200.0000")
        assertTrue(stp.specialPurposeTag!!.contains("STP"))

        // Cisco CDP: 01:00:0C:CC:CC:CC
        val cdp = repository.decodeMac("01000CCCCCCC")
        assertTrue(cdp.specialPurposeTag!!.contains("Cisco CDP"))

        // VMware: 00:50:56:12:34:56
        val vmware = repository.decodeMac("00:50:56:12:34:56")
        assertTrue(vmware.specialPurposeTag!!.contains("VMware"))

        // Docker: 02:42:AC:11:00:02
        val docker = repository.decodeMac("02:42:AC:11:00:02")
        assertTrue(docker.specialPurposeTag!!.contains("Docker"))
    }

    @Test
    fun testCalculateEui64() {
        // Test standard EUI-64 calculation
        val eui64 = repository.calculateEui64("001A2B3C4D5E")
        // 00 xor 02 = 02
        assertEquals("fe80::021a:2bff:fe3c:4d5e", eui64)
    }
}
