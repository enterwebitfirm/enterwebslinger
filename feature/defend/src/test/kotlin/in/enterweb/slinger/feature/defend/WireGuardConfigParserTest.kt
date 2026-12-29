package `in`.enterweb.slinger.feature.defend

import `in`.enterweb.slinger.feature.defend.engine.VpnWorkbenchEngine
import `in`.enterweb.slinger.feature.defend.engine.WireGuardConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WireGuardConfigParserTest {

    private val engine = VpnWorkbenchEngine()

    @Test
    fun testCurve25519KeyGeneration() {
        val keyPair = engine.generateCurve25519KeyPair()
        assertNotNull(keyPair.privateKeyBase64)
        assertNotNull(keyPair.publicKeyBase64)
        assertTrue(keyPair.privateKeyBase64.length >= 32)
        assertTrue(keyPair.publicKeyBase64.length >= 32)
    }

    @Test
    fun testWireGuardConfigParsing() {
        val confText = """
            [Interface]
            PrivateKey = dummyPrivateKey12345678901234567890=
            Address = 10.200.0.2/32, fd42:42:42::2/64
            DNS = 1.1.1.1, 8.8.8.8

            [Peer]
            PublicKey = dummyPublicKey123456789012345678901=
            Endpoint = wg.enterweb.in:51820
            AllowedIPs = 0.0.0.0/0, ::/0
            PersistentKeepalive = 25
        """.trimIndent()

        val parsed = engine.parseWireGuardConfig(confText)
        assertEquals("10.200.0.2/32, fd42:42:42::2/64", parsed.interfaceAddress)
        assertEquals("dummyPrivateKey12345678901234567890=", parsed.privateKey)
        assertEquals("dummyPublicKey123456789012345678901=", parsed.peerPublicKey)
        assertEquals("wg.enterweb.in:51820", parsed.peerEndpoint)
        assertEquals(25, parsed.persistentKeepalive)
        assertEquals(2, parsed.dnsServers.size)
        assertEquals("1.1.1.1", parsed.dnsServers[0])
    }

    @Test
    fun testWireGuardConfigBuilder() {
        val config = WireGuardConfig(
            interfaceAddress = "10.0.0.5/24",
            dnsServers = listOf("1.1.1.1"),
            privateKey = "privKey==",
            peerPublicKey = "pubKey==",
            peerEndpoint = "gateway.corp.com:51820",
            allowedIps = listOf("10.0.0.0/8"),
            persistentKeepalive = 30
        )

        val outputText = engine.buildWireGuardConfigText(config)
        assertTrue(outputText.contains("[Interface]"))
        assertTrue(outputText.contains("PrivateKey = privKey=="))
        assertTrue(outputText.contains("Address = 10.0.0.5/24"))
        assertTrue(outputText.contains("[Peer]"))
        assertTrue(outputText.contains("PublicKey = pubKey=="))
        assertTrue(outputText.contains("Endpoint = gateway.corp.com:51820"))
    }
}
