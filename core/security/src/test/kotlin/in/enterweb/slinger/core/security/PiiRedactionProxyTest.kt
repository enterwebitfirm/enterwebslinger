package `in`.enterweb.slinger.core.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PiiRedactionProxyTest {

    private lateinit var piiRedactionProxy: PiiRedactionProxy

    @Before
    fun setUp() {
        piiRedactionProxy = PiiRedactionProxyImpl()
    }

    @Test
    fun testRedactAndRestoreIpAndMac() {
        val originalPrompt = "Check connectivity from host 10.0.10.42 to gateway 10.0.10.1 with MAC 70:3a:0e:9f:12:44"
        val result = piiRedactionProxy.redactPii(originalPrompt)

        assertFalse(result.redactedPrompt.contains("10.0.10.42"))
        assertFalse(result.redactedPrompt.contains("10.0.10.1"))
        assertFalse(result.redactedPrompt.contains("70:3a:0e:9f:12:44"))
        assertTrue(result.redactedPrompt.contains("[LAN_IP_1]"))
        assertTrue(result.redactedPrompt.contains("[LAN_IP_2]"))
        assertTrue(result.redactedPrompt.contains("[MAC_1]"))

        val restored = piiRedactionProxy.restorePii(result.redactedPrompt, result.replacementsMap)
        assertEquals(originalPrompt, restored)
    }

    @Test
    fun testRedactInternalDomainsAndSecrets() {
        val original = "Target dc01.corp.internal and gateway router.lan with password = SuperSecret123"
        val result = piiRedactionProxy.redactPii(original)

        assertFalse(result.redactedPrompt.contains("dc01.corp.internal"))
        assertFalse(result.redactedPrompt.contains("router.lan"))
        assertFalse(result.redactedPrompt.contains("SuperSecret123"))
        assertTrue(result.redactedPrompt.contains("[INTERNAL_HOST_1]"))
        assertTrue(result.redactedPrompt.contains("[INTERNAL_HOST_2]"))
        assertTrue(result.redactedPrompt.contains("[SECRET_1]"))

        val restored = piiRedactionProxy.restorePii(result.redactedPrompt, result.replacementsMap)
        assertEquals(original, restored)
    }

    @Test
    fun testOutboundRedactionWithRagContext() {
        val prompt = "Why is host 192.168.1.50 slow?"
        val ragContext = "Telemetry for host 192.168.1.50 (MAC aa:bb:cc:dd:ee:ff) on switch.local: port GigabitEthernet0/1"

        val outbound = piiRedactionProxy.redactOutbound(prompt, ragContext)

        assertFalse(outbound.redactedPrompt.contains("192.168.1.50"))
        assertFalse(outbound.redactedRagContext!!.contains("192.168.1.50"))
        assertFalse(outbound.redactedRagContext.contains("aa:bb:cc:dd:ee:ff"))
        assertFalse(outbound.redactedRagContext.contains("switch.local"))

        val restoredPrompt = piiRedactionProxy.restorePii(outbound.redactedPrompt, outbound.combinedReplacementsMap)
        assertEquals(prompt, restoredPrompt)

        val restoredRag = piiRedactionProxy.restorePii(outbound.redactedRagContext, outbound.combinedReplacementsMap)
        assertEquals(ragContext, restoredRag)
    }

    @Test
    fun testStreamingDetokenizerHandlesChunkBoundarySplits() {
        val prompt = "10.0.10.15"
        val redaction = piiRedactionProxy.redactPii(prompt)
        val token = redaction.redactedPrompt // e.g. "[LAN_IP_1]"
        val originalIp = "10.0.10.15"

        val detokenizer = piiRedactionProxy.createStreamingDetokenizer(redaction.replacementsMap)

        // Split the token across two chunks: e.g. "[LAN_" and "IP_1] is active"
        val chunk1 = "Host at [LAN_"
        val chunk2 = "IP_1] is active and responding."

        val out1 = detokenizer.detokenizeChunk(chunk1)
        val out2 = detokenizer.detokenizeChunk(chunk2)
        val flush = detokenizer.flush()

        val fullOutput = out1 + out2 + flush
        assertEquals("Host at $originalIp is active and responding.", fullOutput)
    }

    @Test
    fun testRedactAndRestoreGeminiAqAndAizaKeys() {
        val aqKey = "AQ.FakeTestKey1234567890_abcdefg"
        val aizaKey = "AIzaSyFakeTestKey0123456789012345678901"
        val original = "Keys are $aqKey and $aizaKey on host 10.0.10.2."

        val result = piiRedactionProxy.redactPii(original)

        assertFalse(result.redactedPrompt.contains(aqKey))
        assertFalse(result.redactedPrompt.contains(aizaKey))
        assertFalse(result.redactedPrompt.contains("10.0.10.2"))
        assertTrue(result.redactedPrompt.contains("[SECRET_1]"))
        assertTrue(result.redactedPrompt.contains("[SECRET_2]"))
        assertTrue(result.redactedPrompt.contains("[LAN_IP_1]"))
        assertEquals(original, piiRedactionProxy.restorePii(result.redactedPrompt, result.replacementsMap))
    }

    @Test
    fun testRedactAndRestoreXGoogApiKeyHeaderVariants() {
        val aqKey = "AQ.FakeHeaderKey1234567890_abcdef"
        val original = """X-Goog-Api-Key: "  $aqKey  " and x-goog-api-key='fake_short_key' and {"x-goog-api-key": "json_key_123"}"""

        val result = piiRedactionProxy.redactPii(original)

        assertFalse(result.redactedPrompt.contains(aqKey))
        assertFalse(result.redactedPrompt.contains("fake_short_key"))
        assertFalse(result.redactedPrompt.contains("json_key_123"))
        assertEquals(original, piiRedactionProxy.restorePii(result.redactedPrompt, result.replacementsMap))
    }

    @Test
    fun testRedactAndRestoreUrlKeyQueryParams() {
        val aqKey = "AQ.FakeQueryKey1234567890_abcdef"
        val aizaKey = "AIzaSyFakeQueryKey012345678901234567890"
        val original = "POST https://generativelanguage.googleapis.com/v1beta/models:streamGenerateContent?key=$aqKey&alt=sse " +
            "and https://example.org/api?mode=1&key=$aizaKey"

        val result = piiRedactionProxy.redactPii(original)

        assertFalse(result.redactedPrompt.contains(aqKey))
        assertFalse(result.redactedPrompt.contains(aizaKey))
        assertTrue(result.redactedPrompt.contains("&alt=sse"))
        assertEquals(original, piiRedactionProxy.restorePii(result.redactedPrompt, result.replacementsMap))
    }

    @Test
    fun testRedactOutboundPreservesPreRedactedDiagnosticLogPlaceholders() {
        val prompt = "Explain the failure from 192.168.1.10"
        val ragLogs = """
            #### 7. Recent Diagnostic Logs (Redacted Ring Buffer)
            2026-12-29T00:00:00.000Z [ERROR] [AIOPS/GeminiApiClient] | x-goog-api-key=[REDACTED_SECRET] url=https://example.com?key=[REDACTED_TOKEN] host=192.168.1.10
        """.trimIndent()

        val outbound = piiRedactionProxy.redactOutbound(prompt, ragLogs)

        assertFalse(outbound.redactedPrompt.contains("192.168.1.10"))
        assertFalse(outbound.redactedRagContext!!.contains("192.168.1.10"))
        assertTrue(outbound.redactedRagContext.contains("[REDACTED_SECRET]"))
        assertTrue(outbound.redactedRagContext.contains("[REDACTED_TOKEN]"))
    }
}
