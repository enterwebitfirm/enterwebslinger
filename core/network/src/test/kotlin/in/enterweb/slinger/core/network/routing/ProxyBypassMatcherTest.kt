package `in`.enterweb.slinger.core.network.routing

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProxyBypassMatcherTest {

    private val defaultBypass = listOf(
        "localhost",
        "127.0.0.1",
        "10.0.0.0/8",
        "172.16.0.0/12",
        "192.168.0.0/16",
        "*.local",
        "*.lan"
    )

    @Test
    fun testExactMatches() {
        assertTrue(ProxyBypassMatcher.isBypassed("localhost", defaultBypass))
        assertTrue(ProxyBypassMatcher.isBypassed("127.0.0.1", defaultBypass))
        assertFalse(ProxyBypassMatcher.isBypassed("127.0.0.2", listOf("127.0.0.1")))
    }

    @Test
    fun testWildcardDomainMatching() {
        assertTrue(ProxyBypassMatcher.isBypassed("switch.local", defaultBypass))
        assertTrue(ProxyBypassMatcher.isBypassed("core-router.server.local", defaultBypass))
        assertTrue(ProxyBypassMatcher.isBypassed("nas.lan", defaultBypass))
        assertFalse(ProxyBypassMatcher.isBypassed("enterweb.in", defaultBypass))
        assertFalse(ProxyBypassMatcher.isBypassed("google.com", defaultBypass))
    }

    @Test
    fun testCidrMatching() {
        // 10.0.0.0/8
        assertTrue(ProxyBypassMatcher.isBypassed("10.1.2.3", defaultBypass))
        assertTrue(ProxyBypassMatcher.isBypassed("10.254.254.1", defaultBypass))
        assertFalse(ProxyBypassMatcher.isBypassed("11.0.0.1", defaultBypass))

        // 192.168.0.0/16
        assertTrue(ProxyBypassMatcher.isBypassed("192.168.1.1", defaultBypass))
        assertTrue(ProxyBypassMatcher.isBypassed("192.168.50.254", defaultBypass))
        assertFalse(ProxyBypassMatcher.isBypassed("192.169.1.1", defaultBypass))

        // 172.16.0.0/12 (172.16.0.0 - 172.31.255.255)
        assertTrue(ProxyBypassMatcher.isBypassed("172.16.0.1", defaultBypass))
        assertTrue(ProxyBypassMatcher.isBypassed("172.31.255.254", defaultBypass))
        assertFalse(ProxyBypassMatcher.isBypassed("172.32.0.1", defaultBypass))
        assertFalse(ProxyBypassMatcher.isBypassed("172.15.255.254", defaultBypass))

        // Public internet IPs
        assertFalse(ProxyBypassMatcher.isBypassed("8.8.8.8", defaultBypass))
        assertFalse(ProxyBypassMatcher.isBypassed("1.1.1.1", defaultBypass))
    }

    @Test
    fun testEmptyOrInvalidInputs() {
        assertFalse(ProxyBypassMatcher.isBypassed("", defaultBypass))
        assertFalse(ProxyBypassMatcher.isBypassed("   ", defaultBypass))
        assertFalse(ProxyBypassMatcher.isBypassed("10.0.0.1", emptyList()))
    }
}
