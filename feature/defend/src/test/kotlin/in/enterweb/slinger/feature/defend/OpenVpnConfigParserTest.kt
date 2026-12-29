package `in`.enterweb.slinger.feature.defend

import `in`.enterweb.slinger.feature.defend.engine.OpenVpnProtocolParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenVpnConfigParserTest {

    private val parser = OpenVpnProtocolParser()

    @Test
    fun testOpenVpnConfigInlineCertsParsing() {
        val ovpnContent = """
            client
            dev tun
            proto udp
            remote vpn.corp.enterweb.in 1194
            cipher AES-256-GCM
            auth SHA256
            auth-user-pass
            key-direction 1

            <ca>
            -----BEGIN CERTIFICATE-----
            CA_CERTIFICATE_CONTENT_HERE
            -----END CERTIFICATE-----
            </ca>

            <cert>
            -----BEGIN CERTIFICATE-----
            CLIENT_CERTIFICATE_CONTENT_HERE
            -----END CERTIFICATE-----
            </cert>

            <key>
            -----BEGIN PRIVATE KEY-----
            CLIENT_PRIVATE_KEY_CONTENT_HERE
            -----END PRIVATE KEY-----
            </key>

            <tls-auth>
            -----BEGIN OpenVPN Static key V1-----
            TLS_AUTH_KEY_HERE
            -----END OpenVPN Static key V1-----
            </tls-auth>
        """.trimIndent()

        val parsed = parser.parseOvpnConfig(ovpnContent)
        assertEquals("vpn.corp.enterweb.in", parsed.remoteHost)
        assertEquals(1194, parsed.remotePort)
        assertEquals("udp", parsed.protocol)
        assertEquals("tun", parsed.dev)
        assertEquals("AES-256-GCM", parsed.cipher)
        assertEquals("SHA256", parsed.auth)
        assertTrue(parsed.authUserPass)
        assertEquals("1", parsed.keyDirection)

        assertNotNull(parsed.caCert)
        assertTrue(parsed.caCert!!.contains("CA_CERTIFICATE_CONTENT_HERE"))

        assertNotNull(parsed.clientCert)
        assertTrue(parsed.clientCert!!.contains("CLIENT_CERTIFICATE_CONTENT_HERE"))

        assertNotNull(parsed.clientKey)
        assertTrue(parsed.clientKey!!.contains("CLIENT_PRIVATE_KEY_CONTENT_HERE"))

        assertNotNull(parsed.tlsAuthKey)
        assertTrue(parsed.tlsAuthKey!!.contains("TLS_AUTH_KEY_HERE"))
        assertEquals("BOTH", parsed.authMode)
    }

    @Test
    fun testOpenVpnConfigTlsCryptAndPkcs12() {
        val ovpnContent = """
            client
            dev tun
            proto tcp
            remote vpn.secure.enterweb.in 443
            cipher CHACHA20-POLY1305
            auth SHA512
            pkcs12 /data/user/0/in.enterweb.slinger/files/client.p12

            <tls-crypt>
            -----BEGIN OpenVPN Static key V1-----
            TLS_CRYPT_PAYLOAD_HERE
            -----END OpenVPN Static key V1-----
            </tls-crypt>
        """.trimIndent()

        val parsed = parser.parseOvpnConfig(ovpnContent)
        assertEquals("vpn.secure.enterweb.in", parsed.remoteHost)
        assertEquals(443, parsed.remotePort)
        assertEquals("tcp", parsed.protocol)
        assertEquals("CHACHA20-POLY1305", parsed.cipher)
        assertEquals("SHA512", parsed.auth)
        assertEquals("CERT", parsed.authMode)
        assertEquals("/data/user/0/in.enterweb.slinger/files/client.p12", parsed.pkcs12Path)
        assertNotNull(parsed.tlsCryptKey)
        assertTrue(parsed.tlsCryptKey!!.contains("TLS_CRYPT_PAYLOAD_HERE"))
    }

    @Test
    fun testOpenVpnUserPassOnly() {
        val ovpnContent = """
            client
            dev tun
            proto udp
            remote userpass.enterweb.in 1194
            auth-user-pass
        """.trimIndent()

        val parsed = parser.parseOvpnConfig(ovpnContent)
        assertEquals("USER_PASS", parsed.authMode)
        assertTrue(parsed.authUserPass)
    }
}
