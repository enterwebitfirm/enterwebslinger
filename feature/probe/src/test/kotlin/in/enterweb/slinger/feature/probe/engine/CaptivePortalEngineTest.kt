package `in`.enterweb.slinger.feature.probe.engine

import android.content.ContextWrapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.net.UnknownServiceException

class CaptivePortalEngineTest {

    private fun createEngine(): CaptivePortalEngine {
        val safeContext = object : ContextWrapper(null) {
            override fun getSystemService(name: String): Any? = null
        }
        return CaptivePortalEngine(safeContext)
    }

    private class FakeHttpURLConnection(
        url: URL,
        private val status: Int,
        private val body: String = "",
        private val headers: Map<String, String> = emptyMap(),
        private val errorOnResponse: Exception? = null
    ) : HttpURLConnection(url) {
        var disconnected: Boolean = false

        override fun connect() {}
        override fun disconnect() {
            disconnected = true
        }
        override fun usingProxy(): Boolean = false

        override fun getResponseCode(): Int {
            errorOnResponse?.let { throw it }
            return status
        }

        override fun getHeaderField(name: String?): String? {
            if (name == null) return null
            return headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value
        }

        override fun getInputStream(): InputStream {
            return ByteArrayInputStream(body.toByteArray(Charsets.UTF_8))
        }

        override fun getErrorStream(): InputStream? {
            return if (status >= 400) ByteArrayInputStream(body.toByteArray(Charsets.UTF_8)) else null
        }
    }

    @Test
    fun stage2_http204CleanNetwork_returnsSingleHealthyHop() {
        val engine = createEngine()
        val conns = mutableListOf<FakeHttpURLConnection>()
        val (chain, loginUrl) = engine.traceRedirectChain(
            initialUrl = CaptivePortalEngine.DEFAULT_PROBE_URL
        ) { url ->
            FakeHttpURLConnection(url, status = 204).also { conns.add(it) }
        }

        assertEquals(1, chain.size)
        assertEquals(204, chain[0].statusCode)
        assertNull(chain[0].errorMessage)
        assertFalse(chain[0].isCleartextBlocked)
        assertNull(loginUrl)
        assertTrue(conns.all { it.disconnected })
    }

    @Test
    fun stage2_redirectChainWithRelativeLocationAndMetaRefresh_detectsPortalUrl() {
        val engine = createEngine()
        val (chain, loginUrl) = engine.traceRedirectChain(
            initialUrl = "http://connectivitycheck.gstatic.com/generate_204"
        ) { url ->
            when (url.toString()) {
                "http://connectivitycheck.gstatic.com/generate_204" -> FakeHttpURLConnection(
                    url,
                    status = 302,
                    headers = mapOf("Location" to "/portal/login")
                )
                "http://connectivitycheck.gstatic.com/portal/login" -> FakeHttpURLConnection(
                    url,
                    status = 200,
                    body = """<html><head><meta http-equiv="refresh" content="0;url=https://wifi.example.test/auth"></head></html>"""
                )
                else -> FakeHttpURLConnection(url, status = 200, body = "<html>Sign in</html>")
            }
        }

        assertEquals(3, chain.size)
        assertEquals(302, chain[0].statusCode)
        assertEquals("https://wifi.example.test/auth", chain[1].metaRefreshUrl)
        assertEquals("https://wifi.example.test/auth", loginUrl)
    }

    @Test
    fun stage2_cleartextUnknownServiceException_fallsBackToHttpsCleanly() {
        val engine = createEngine()
        val (chain, loginUrl) = engine.traceRedirectChain(
            initialUrl = "http://custom-probe.example.test/generate_204"
        ) { url ->
            if (url.protocol == "http") {
                FakeHttpURLConnection(
                    url,
                    status = -1,
                    errorOnResponse = UnknownServiceException("CLEARTEXT communication to custom-probe.example.test not permitted by network security policy")
                )
            } else {
                FakeHttpURLConnection(url, status = 204)
            }
        }

        assertEquals(1, chain.size)
        assertEquals("https://custom-probe.example.test/generate_204", chain[0].url)
        assertEquals(204, chain[0].statusCode)
        assertTrue(chain[0].isCleartextBlocked)
        assertTrue(chain[0].usedHttpsFallback)
        assertNull(chain[0].errorMessage)
        assertNull(loginUrl)
    }

    @Test
    fun stage2_cleartextIOExceptionAndFallbackTimeout_reportsDiagnosticError() {
        val engine = createEngine()
        val (chain, _) = engine.traceRedirectChain(
            initialUrl = "http://blocked.example.test/check"
        ) { url ->
            if (url.protocol == "http") {
                FakeHttpURLConnection(
                    url,
                    status = -1,
                    errorOnResponse = IOException("Cleartext HTTP traffic to blocked.example.test not permitted")
                )
            } else {
                FakeHttpURLConnection(
                    url,
                    status = -1,
                    errorOnResponse = SocketTimeoutException("connect timed out")
                )
            }
        }

        assertEquals(1, chain.size)
        assertEquals(-1, chain[0].statusCode)
        assertTrue(chain[0].isCleartextBlocked)
        assertTrue(chain[0].usedHttpsFallback)
        assertNotNull(chain[0].errorMessage)
        assertTrue(chain[0].errorMessage!!.contains("timed out", ignoreCase = true))
    }

    @Test
    fun stage3_geoDnsSameSlash16_isNotFalsePositiveHijack() {
        val engine = createEngine()
        val res = engine.testDnsHijacking(
            testDomain = "google.com",
            systemDnsLookup = { host ->
                if (host == "google.com") {
                    listOf(InetAddress.getByName("142.250.122.102"), InetAddress.getByName("142.250.122.113"))
                } else {
                    throw UnknownHostException(host)
                }
            },
            dohLookup = { _, type ->
                if (type == "A") {
                    CaptivePortalEngine.DohLookupOutcome(listOf("142.250.118.102", "142.250.118.139"), null)
                } else {
                    CaptivePortalEngine.DohLookupOutcome(emptyList(), null)
                }
            }
        )

        assertFalse("GeoDNS /16 PoP variation must not trigger DNS hijack", res.isHijacked)
        assertFalse(res.nxdomainInterceptionDetected)
        assertEquals(DnsHijackResult.STATUS_NORMAL, res.status)
    }

    @Test
    fun stage3_privateBogonResolution_flagsHijack() {
        val engine = createEngine()
        val res = engine.testDnsHijacking(
            testDomain = "dns.google",
            systemDnsLookup = { host ->
                if (host == "dns.google") listOf(InetAddress.getByName("192.168.1.1"))
                else throw UnknownHostException(host)
            },
            dohLookup = { _, _ -> CaptivePortalEngine.DohLookupOutcome(listOf("8.8.8.8", "8.8.4.4"), null) }
        )

        assertTrue(res.isHijacked)
        assertEquals(DnsHijackResult.STATUS_HIJACKED, res.status)
    }

    @Test
    fun stage3_nxdomainInterception_flagsNxdomainHijack() {
        val engine = createEngine()
        val res = engine.testDnsHijacking(
            testDomain = "dns.google",
            systemDnsLookup = { host ->
                if (host == "dns.google") listOf(InetAddress.getByName("8.8.8.8"))
                else listOf(InetAddress.getByName("10.0.0.1"))
            },
            dohLookup = { _, _ -> CaptivePortalEngine.DohLookupOutcome(listOf("8.8.8.8"), null) }
        )

        assertTrue(res.nxdomainInterceptionDetected)
        assertTrue(res.isHijacked)
        assertEquals(DnsHijackResult.STATUS_NXDOMAIN_INTERCEPTED, res.status)
    }

    @Test
    fun stage3_dohUnreachable_reportsInconclusiveNotNormal() {
        val engine = createEngine()
        val res = engine.testDnsHijacking(
            testDomain = "dns.google",
            systemDnsLookup = { host ->
                if (host == "dns.google") listOf(InetAddress.getByName("8.8.8.8"))
                else throw UnknownHostException(host)
            },
            dohLookup = { _, _ -> CaptivePortalEngine.DohLookupOutcome(emptyList(), "DoH timed out (3000ms)") }
        )

        assertFalse(res.isHijacked)
        assertEquals(DnsHijackResult.STATUS_INCONCLUSIVE, res.status)
        assertTrue(res.details.contains("Inconclusive", ignoreCase = true))
        assertNotNull(res.errorMessage)
    }

    @Test
    fun stage2_cleartextRedirectOnSubsequentHop_preservesPortalUrlAndFlagsCleartextBlock() {
        val engine = createEngine()
        val (chain, loginUrl) = engine.traceRedirectChain(
            initialUrl = "http://connectivitycheck.gstatic.com/generate_204"
        ) { url ->
            when (url.host) {
                "connectivitycheck.gstatic.com" -> FakeHttpURLConnection(
                    url,
                    status = 302,
                    headers = mapOf("Location" to "http://portal.local.test/login")
                )
                else -> FakeHttpURLConnection(
                    url,
                    status = -1,
                    errorOnResponse = UnknownServiceException("CLEARTEXT communication to portal.local.test not permitted by network security policy")
                )
            }
        }

        assertEquals(2, chain.size)
        assertEquals(302, chain[0].statusCode)
        assertEquals(-1, chain[1].statusCode)
        assertTrue(chain[1].isCleartextBlocked)
        assertFalse(chain[1].usedHttpsFallback)
        assertNotNull(chain[1].errorMessage)
        assertEquals("http://portal.local.test/login", loginUrl)
    }

    @Test
    fun overallVerdict_returnsProbeFailedWhenHttpUnreachableAndOsUnvalidated() {
        val engine = createEngine()
        val verdict = engine.computeOverallVerdict(
            osCaptive = false,
            osValidated = false,
            chain = listOf(RedirectHop(1, "http://connectivitycheck.gstatic.com/generate_204", -1, null, null, 10L, "timeout")),
            detectedLoginUrl = null,
            dnsResult = DnsHijackResult("dns.google", emptyList(), emptyList(), false, false, "Inconclusive", DnsHijackResult.STATUS_INCONCLUSIVE),
            egressList = emptyList()
        )
        assertEquals("PROBE_FAILED", verdict)
    }
}
