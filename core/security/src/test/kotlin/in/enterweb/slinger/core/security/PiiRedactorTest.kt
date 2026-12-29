package `in`.enterweb.slinger.core.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PiiRedactorTest {

    @Test
    fun redact_masksSecretsWhilePreservingIpsPortsAndErrorCodes() {
        val raw = "Sophos HTTP 401 on 192.168.10.1:4444 [ERR_HTTP_401] password=MyUltraSecretPass99! token=tok_live_987654"
        val redacted = PiiRedactor.redact(raw)

        // Secrets must be stripped
        assertFalse(redacted.contains("MyUltraSecretPass99"))
        assertFalse(redacted.contains("tok_live_987654"))
        assertTrue(redacted.contains("[REDACTED_SECRET]"))

        // Diagnostic troubleshooting context MUST be preserved
        assertTrue(redacted.contains("192.168.10.1:4444"))
        assertTrue(redacted.contains("HTTP 401"))
        assertTrue(redacted.contains("ERR_HTTP_401"))
    }

    @Test
    fun redact_masksWireGuardPrivateKeyAndPresharedKey() {
        val wgConf = """
            [Interface]
            PrivateKey = cGFzc3dvcmQta2V5LWFzZGYxMjM0NTY3ODkwMTIzNDU=
            Address = 10.66.0.2/32
            [Peer]
            PresharedKey = cHNrLXNlY3JldC10b2tlbi0xMjM0NTY3ODkwMTIzNDU=
            Endpoint = 203.0.113.10:51820
        """.trimIndent()

        val redacted = PiiRedactor.redact(wgConf)

        assertFalse(redacted.contains("cGFzc3dvcmQta2V5LWFzZGYxMjM0NTY3ODkwMTIzNDU="))
        assertFalse(redacted.contains("cHNrLXNlY3JldC10b2tlbi0xMjM0NTY3ODkwMTIzNDU="))
        assertTrue(redacted.contains("[REDACTED_PRIVATE_KEY]"))
        assertTrue(redacted.contains("[REDACTED_PSK]"))
        assertTrue(redacted.contains("10.66.0.2/32"))
        assertTrue(redacted.contains("203.0.113.10:51820"))
    }

    @Test
    fun redact_masksPemKeysBearerHeadersJwtsApiKeysAndCommunities() {
        val pemKey = """
            -----BEGIN OPENSSH PRIVATE KEY-----
            b3BlbnNzaC1rZXktdjEAAAAABG5vbmUAAAAEbm9uZQAAAAAAAAAB
            -----END OPENSSH PRIVATE KEY-----
        """.trimIndent()
        val apiKey = "AIzaSyD-1234567890abcdefghijklmnopqrstuv"
        val jwt = "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJhZG1pbiJ9.SflKxwRJSMeKKF2QT4fwpMeJf36POk6yJV_adQssw5c"
        val line = "$pemKey Authorization: Bearer $jwt api_key=$apiKey snmp-server community PrivateRO123"

        val redacted = PiiRedactor.redact(line)

        assertFalse(redacted.contains("b3BlbnNzaC1rZXktdjE"))
        assertFalse(redacted.contains(jwt))
        assertFalse(redacted.contains(apiKey))
        assertFalse(redacted.contains("PrivateRO123"))
        assertTrue(redacted.contains("[REDACTED_PRIVATE_KEY]"))
        assertTrue(redacted.contains("[REDACTED_TOKEN]"))
        assertTrue(redacted.contains("[REDACTED_SNMP_COMMUNITY]"))
    }

    @Test
    fun redact_masksEmailsUsernamesUrlCredentialsXmlSecretsAndSsid() {
        val raw = "https://admin:TopSecret@10.0.0.1:4444/api?key=abc123&mode=1 " +
            "<Password>XmlPass!</Password> email=noc@enterweb.in username=jdoe SSID=\"Corp-HQ-5G\""

        val redacted = PiiRedactor.redact(raw)

        assertFalse(redacted.contains("TopSecret"))
        assertFalse(redacted.contains("abc123"))
        assertFalse(redacted.contains("XmlPass!"))
        assertFalse(redacted.contains("noc@enterweb.in"))
        assertFalse(redacted.contains("jdoe"))
        assertFalse(redacted.contains("Corp-HQ-5G"))
        assertTrue(redacted.contains("10.0.0.1:4444"))
        assertTrue(redacted.contains("[REDACTED_EMAIL]"))
        assertTrue(redacted.contains("[REDACTED_USER]"))
        assertTrue(redacted.contains("[REDACTED_SSID]"))
    }

    @Test
    fun redact_handlesNullAndEmptyGracefully() {
        assertEquals("", PiiRedactor.redact(null))
        assertEquals("", PiiRedactor.redact(""))
    }

    @Test
    fun redact_masksGeminiAqAndAizaStandaloneKeys() {
        val aqKey = "AQ.FakeTestKey1234567890_abcdefg"
        val aqWithDot = "AQ.FakeTest.Key_123456-7890abcdef"
        val aizaKey = "AIzaSyFakeTestKey0123456789012345678901"
        val raw = "HTTP 403 on 10.10.20.1:443 keys: $aqKey. alt=$aqWithDot legacy=$aizaKey"

        val redacted = PiiRedactor.redact(raw)

        assertFalse(redacted.contains(aqKey))
        assertFalse(redacted.contains(aqWithDot))
        assertFalse(redacted.contains(aizaKey))
        assertTrue(redacted.contains("[REDACTED_TOKEN]."))
        assertTrue(redacted.contains("10.10.20.1:443"))
        assertTrue(redacted.contains("HTTP 403"))
    }

    @Test
    fun redact_masksXGoogApiKeyHeaderCaseInsensitiveAndQuotedVariants() {
        val aqKey = "AQ.FakeHeaderKey1234567890_xyz"
        val raw = """
            x-goog-api-key: $aqKey
            X-Goog-Api-Key: "  synthetic quoted key  "
            X-GOOG-API-KEY='synthetic_single_quoted'
            {"x-goog-api-key": "synthetic_json_header_val"}
        """.trimIndent()

        val redacted = PiiRedactor.redact(raw)

        assertFalse(redacted.contains(aqKey))
        assertFalse(redacted.contains("synthetic quoted key"))
        assertFalse(redacted.contains("synthetic_single_quoted"))
        assertFalse(redacted.contains("synthetic_json_header_val"))
        assertTrue(redacted.contains("[REDACTED_SECRET]"))
    }

    @Test
    fun redact_masksUrlKeyQueryParametersWithoutCorruptingPlaceholders() {
        val aqKey = "AQ.FakeQueryKey1234567890_abcdef"
        val aizaKey = "AIzaSyFakeQueryKey012345678901234567890"
        val raw = "GET https://generativelanguage.googleapis.com/v1beta/models?key=$aqKey&alt=sse " +
            "and https://example.com/v1?foo=1&key=$aizaKey " +
            "and https://example.com/v2?key=[REDACTED_TOKEN]&ok=1"

        val redacted = PiiRedactor.redact(raw)

        assertFalse(redacted.contains(aqKey))
        assertFalse(redacted.contains(aizaKey))
        assertTrue(redacted.contains("?key=[REDACTED_TOKEN]&alt=sse"))
        assertTrue(redacted.contains("&key=[REDACTED_TOKEN]"))
        assertTrue(redacted.contains("?key=[REDACTED_TOKEN]&ok=1"))
    }
}
