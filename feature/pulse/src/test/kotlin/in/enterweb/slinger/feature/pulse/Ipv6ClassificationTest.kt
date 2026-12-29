package `in`.enterweb.slinger.feature.pulse

import org.junit.Assert.assertEquals
import org.junit.Test

class Ipv6ClassificationTest {

    private fun classifyScope(ip: String): String {
        return when {
            ip == "::1" -> "LOOPBACK"
            ip.lowercase().startsWith("fe80") -> "LINK_LOCAL"
            ip.lowercase().startsWith("fc") || ip.lowercase().startsWith("fd") -> "UNIQUE_LOCAL"
            else -> "GLOBAL"
        }
    }

    private fun classifyOrigin(ip: String, prefixLen: Int): String {
        val lower = ip.lowercase()
        return when {
            lower.contains("ff:fe") -> "EUI-64"
            prefixLen == 128 -> "STATEFUL_DHCPV6"
            lower.startsWith("fe80") -> "LINK_LOCAL_SLAAC"
            else -> "PRIVACY_RFC4941"
        }
    }

    @Test
    fun testIpv6ScopeClassification() {
        assertEquals("GLOBAL", classifyScope("2001:db8::1"))
        assertEquals("UNIQUE_LOCAL", classifyScope("fd00::1234"))
        assertEquals("LINK_LOCAL", classifyScope("fe80::1"))
        assertEquals("LOOPBACK", classifyScope("::1"))
    }

    @Test
    fun testSlaacOriginClassification() {
        assertEquals("EUI-64", classifyOrigin("2001:db8::0211:22ff:fe33:4455", 64))
        assertEquals("STATEFUL_DHCPV6", classifyOrigin("2001:db8::100", 128))
        assertEquals("PRIVACY_RFC4941", classifyOrigin("2001:db8::a1b2:c3d4:e5f6", 64))
    }
}
