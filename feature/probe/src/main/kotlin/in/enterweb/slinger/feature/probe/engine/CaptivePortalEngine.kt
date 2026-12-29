package `in`.enterweb.slinger.feature.probe.engine

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import `in`.enterweb.slinger.core.security.logging.SlingerLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MalformedURLException
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.net.UnknownServiceException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.SSLException

data class Rfc8910ApiData(
    val userPortalUrl: String?,
    val venueInfoUrl: String?,
    val secondsRemaining: Long?,
    val bytesRemaining: Long?,
    val isCaptive: Boolean?
)

data class RedirectHop(
    val hopIndex: Int,
    val url: String,
    val statusCode: Int,
    val locationHeader: String?,
    val metaRefreshUrl: String?,
    val latencyMs: Long,
    val errorMessage: String? = null,
    val isCleartextBlocked: Boolean = false,
    val usedHttpsFallback: Boolean = false
)

data class DnsHijackResult(
    val testDomain: String,
    val systemResolvedIps: List<String>,
    val dohResolvedIps: List<String>,
    val isHijacked: Boolean,
    val nxdomainInterceptionDetected: Boolean,
    val details: String,
    val status: String = STATUS_NORMAL, // "NORMAL", "HIJACKED", "NXDOMAIN_INTERCEPTED", "INCONCLUSIVE"
    val errorMessage: String? = null,
    val systemIpv6Addresses: List<String> = emptyList(),
    val dohIpv6Addresses: List<String> = emptyList()
) {
    companion object {
        const val STATUS_NORMAL = "NORMAL"
        const val STATUS_HIJACKED = "HIJACKED"
        const val STATUS_NXDOMAIN_INTERCEPTED = "NXDOMAIN_INTERCEPTED"
        const val STATUS_INCONCLUSIVE = "INCONCLUSIVE"
    }
}

data class EgressPortStatus(
    val protocol: String, // "TCP" or "UDP"
    val port: Int,
    val serviceName: String,
    val status: String, // "OPEN", "BLOCKED/TIMEOUT", "INTERCEPTED"
    val latencyMs: Long?
)

data class CaptivePortalDiagnosticResult(
    val isOsCaptivePortalDetected: Boolean,
    val isNetworkValidated: Boolean,
    val captivePortalApiUrl: String?,
    val rfc8910Data: Rfc8910ApiData?,
    val redirectChain: List<RedirectHop>,
    val detectedPortalLoginUrl: String?,
    val dnsHijackResult: DnsHijackResult,
    val egressMatrix: List<EgressPortStatus>,
    val overallVerdict: String // "NO_CAPTIVE_PORTAL", "CAPTIVE_PORTAL_DETECTED", "WALLED_GARDEN_RESTRICTED", "DNS_HIJACKED", "PROBE_FAILED", "PROBE_INCONCLUSIVE"
)

@Singleton
class CaptivePortalEngine @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    companion object {
        const val DEFAULT_PROBE_URL = "http://connectivitycheck.gstatic.com/generate_204"
        const val DEFAULT_DNS_TEST_DOMAIN = "dns.google"
        private const val MAX_REDIRECT_HOPS = 8
        private const val CONNECT_TIMEOUT_MS = 3000
        private const val READ_TIMEOUT_MS = 3000
        private val META_REFRESH_REGEX = Regex(
            """<meta\s+[^>]*http-equiv\s*=\s*["']?refresh["']?[^>]*content\s*=\s*["']\s*\d+\s*;\s*url\s*=\s*([^"'>\s]+)\s*["']""",
            RegexOption.IGNORE_CASE
        )
    }

    @SuppressLint("MissingPermission")
    suspend fun runFullDiagnostic(probeUrl: String = DEFAULT_PROBE_URL): CaptivePortalDiagnosticResult = withContext(Dispatchers.IO) {
        val activeNet = connectivityManager?.activeNetwork
        val caps = activeNet?.let { connectivityManager.getNetworkCapabilities(it) }

        val osCaptive = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL) == true
        val osValidated = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        // LinkProperties.getCaptivePortalApiUrl() and CaptivePortalData are @SystemApi (not in public android.jar SDK 34–37),
        // so third-party apps cannot call them without non-SDK/hidden-API reflection. Rely cleanly on Stages 2–4.
        val apiUrl: String? = null

        // 1. RFC 8910 JSON Query
        val rfc8910 = if (!apiUrl.isNullOrBlank()) fetchRfc8910Data(apiUrl) else null

        // 2. HTTP Redirect Chain Tracer
        val (chain, detectedLoginUrl) = traceRedirectChain(probeUrl.trim().ifBlank { DEFAULT_PROBE_URL })

        // 3. DNS Hijack Detection
        val dnsResult = testDnsHijacking()

        // 4. Concurrent Egress Port Matrix
        val egressList = testEgressPorts()

        val verdict = computeOverallVerdict(
            osCaptive = osCaptive,
            osValidated = osValidated,
            chain = chain,
            detectedLoginUrl = detectedLoginUrl,
            dnsResult = dnsResult,
            egressList = egressList
        )

        CaptivePortalDiagnosticResult(
            isOsCaptivePortalDetected = osCaptive,
            isNetworkValidated = osValidated,
            captivePortalApiUrl = apiUrl,
            rfc8910Data = rfc8910,
            redirectChain = chain,
            detectedPortalLoginUrl = detectedLoginUrl,
            dnsHijackResult = dnsResult,
            egressMatrix = egressList,
            overallVerdict = verdict
        )
    }

    internal fun computeOverallVerdict(
        osCaptive: Boolean,
        osValidated: Boolean,
        chain: List<RedirectHop>,
        detectedLoginUrl: String?,
        dnsResult: DnsHijackResult,
        egressList: List<EgressPortStatus>
    ): String = when {
        osCaptive || chain.any { it.statusCode in 300..399 } || !detectedLoginUrl.isNullOrBlank() -> "CAPTIVE_PORTAL_DETECTED"
        dnsResult.isHijacked || dnsResult.nxdomainInterceptionDetected -> "DNS_HIJACKED"
        chain.isNotEmpty() && chain.all { it.statusCode <= 0 } && !osValidated -> "PROBE_FAILED"
        egressList.isNotEmpty() && egressList.count { it.status == "OPEN" } < egressList.size / 2 -> "WALLED_GARDEN_RESTRICTED"
        chain.isNotEmpty() && chain.all { it.statusCode <= 0 } -> "PROBE_INCONCLUSIVE"
        dnsResult.status == DnsHijackResult.STATUS_INCONCLUSIVE && !osValidated -> "PROBE_INCONCLUSIVE"
        else -> "NO_CAPTIVE_PORTAL"
    }

    private fun fetchRfc8910Data(
        apiUrl: String,
        connectionOpener: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection }
    ): Rfc8910ApiData? {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL(apiUrl)
            conn = connectionOpener(url)
            conn.connectTimeout = CONNECT_TIMEOUT_MS
            conn.readTimeout = READ_TIMEOUT_MS
            conn.requestMethod = "GET"
            conn.setRequestProperty("Accept", "application/json")

            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_OK) {
                val jsonStr = conn.inputStream.bufferedReader().use { it.readText() }
                val obj = JSONObject(jsonStr)
                Rfc8910ApiData(
                    userPortalUrl = if (obj.has("user-portal-url")) obj.getString("user-portal-url") else null,
                    venueInfoUrl = if (obj.has("venue-info-url")) obj.getString("venue-info-url") else null,
                    secondsRemaining = if (obj.has("seconds-remaining")) obj.optLong("seconds-remaining") else null,
                    bytesRemaining = if (obj.has("bytes-remaining")) obj.optLong("bytes-remaining") else null,
                    isCaptive = if (obj.has("captive")) obj.optBoolean("captive") else null
                )
            } else {
                drainAndCloseErrorStream(conn)
                null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SlingerLogger.w(
                hub = "PROBE",
                module = "CaptivePortal",
                message = "RFC 8910 API query failed for $apiUrl: ${e.javaClass.simpleName} - ${e.message}",
                protocol = "HTTP"
            )
            null
        } finally {
            conn?.disconnect()
        }
    }

    internal fun traceRedirectChain(
        initialUrl: String,
        connectionOpener: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection }
    ): Pair<List<RedirectHop>, String?> {
        val hops = mutableListOf<RedirectHop>()
        val visited = mutableSetOf<String>()
        var currentUrl = initialUrl.trim()
        var detectedPortalUrl: String? = null
        var step = 0

        if (!currentUrl.startsWith("http://", ignoreCase = true) && !currentUrl.startsWith("https://", ignoreCase = true)) {
            hops.add(
                RedirectHop(
                    hopIndex = 1,
                    url = currentUrl,
                    statusCode = -1,
                    locationHeader = null,
                    metaRefreshUrl = null,
                    latencyMs = 0L,
                    errorMessage = "Unsupported URL scheme (expected http:// or https://)"
                )
            )
            return Pair(hops, null)
        }

        while (step < MAX_REDIRECT_HOPS) {
            visited.add(currentUrl)
            val start = System.currentTimeMillis()
            var hopUrl = currentUrl
            var statusCode = -1
            var locationHeader: String? = null
            var metaRefresh: String? = null
            var errorMessage: String? = null
            var cleartextBlocked = false
            var usedHttpsFallback = false

            val attempt = executeHttpHop(currentUrl, connectionOpener)
            if (attempt.cleartextBlocked) {
                cleartextBlocked = true
                SlingerLogger.w(
                    hub = "PROBE",
                    module = "CaptivePortal",
                    message = "Cleartext HTTP blocked by network_security_config for $currentUrl: ${attempt.errorMessage}",
                    protocol = "HTTP"
                )
                if (currentUrl.startsWith("http://", ignoreCase = true) && step == 0) {
                    val httpsFallbackUrl = "https://" + currentUrl.substring(7)
                    usedHttpsFallback = true
                    hopUrl = httpsFallbackUrl
                    val fallbackAttempt = executeHttpHop(httpsFallbackUrl, connectionOpener)
                    statusCode = fallbackAttempt.statusCode
                    locationHeader = fallbackAttempt.locationHeader
                    metaRefresh = fallbackAttempt.metaRefreshUrl
                    errorMessage = fallbackAttempt.errorMessage?.let {
                        "HTTP cleartext blocked; HTTPS fallback failed: $it"
                    }
                } else {
                    statusCode = -1
                    errorMessage = attempt.errorMessage ?: "Cleartext HTTP blocked by network security policy"
                }
            } else {
                statusCode = attempt.statusCode
                locationHeader = attempt.locationHeader
                metaRefresh = attempt.metaRefreshUrl
                errorMessage = attempt.errorMessage
            }

            val latency = (System.currentTimeMillis() - start).coerceAtLeast(0L)
            hops.add(
                RedirectHop(
                    hopIndex = step + 1,
                    url = hopUrl,
                    statusCode = statusCode,
                    locationHeader = locationHeader,
                    metaRefreshUrl = metaRefresh,
                    latencyMs = latency,
                    errorMessage = errorMessage,
                    isCleartextBlocked = cleartextBlocked,
                    usedHttpsFallback = usedHttpsFallback
                )
            )

            val nextTarget = locationHeader?.trim()?.takeIf { it.isNotEmpty() }
                ?: metaRefresh?.trim()?.takeIf { it.isNotEmpty() }
            if (nextTarget != null) {
                val resolvedNext = try {
                    if (nextTarget.startsWith("http://", ignoreCase = true) || nextTarget.startsWith("https://", ignoreCase = true)) {
                        nextTarget
                    } else {
                        URL(URL(hopUrl), nextTarget).toString()
                    }
                } catch (e: MalformedURLException) {
                    SlingerLogger.w(
                        hub = "PROBE",
                        module = "CaptivePortal",
                        message = "Malformed redirect target '$nextTarget' from $hopUrl: ${e.message}",
                        protocol = "HTTP"
                    )
                    null
                }
                if (resolvedNext == null || resolvedNext in visited) {
                    if (resolvedNext != null && detectedPortalUrl == null) {
                        detectedPortalUrl = resolvedNext
                    }
                    break
                }
                currentUrl = resolvedNext
                detectedPortalUrl = currentUrl
                step++
            } else {
                break
            }
        }

        return Pair(hops, detectedPortalUrl)
    }

    private data class HopAttempt(
        val statusCode: Int,
        val locationHeader: String? = null,
        val metaRefreshUrl: String? = null,
        val errorMessage: String? = null,
        val cleartextBlocked: Boolean = false
    )

    private fun executeHttpHop(
        targetUrl: String,
        connectionOpener: (URL) -> HttpURLConnection
    ): HopAttempt {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL(targetUrl)
            conn = connectionOpener(url)
            conn.instanceFollowRedirects = false
            conn.connectTimeout = CONNECT_TIMEOUT_MS
            conn.readTimeout = READ_TIMEOUT_MS
            conn.requestMethod = "GET"
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Android; CaptivePortalProbe)")

            val statusCode = conn.responseCode
            val locationHeader = conn.getHeaderField("Location")
            var metaRefresh: String? = null

            if (statusCode == HttpURLConnection.HTTP_OK) {
                val body = conn.inputStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                metaRefresh = extractMetaRefreshUrl(body)
            } else if (statusCode in 201..399) {
                runCatching { conn.inputStream?.use { it.readBytes() } }
            } else {
                drainAndCloseErrorStream(conn)
            }

            HopAttempt(
                statusCode = statusCode,
                locationHeader = locationHeader,
                metaRefreshUrl = metaRefresh
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: UnknownServiceException) {
            val isCleartext = isCleartextPolicyException(e)
            if (!isCleartext) {
                SlingerLogger.w("PROBE", "CaptivePortal", "HTTP service error for $targetUrl: ${e.message}", "HTTP")
            }
            HopAttempt(
                statusCode = -1,
                errorMessage = if (isCleartext) {
                    "Cleartext HTTP blocked by network security policy"
                } else {
                    e.message ?: e.javaClass.simpleName
                },
                cleartextBlocked = isCleartext
            )
        } catch (e: SocketTimeoutException) {
            SlingerLogger.w("PROBE", "CaptivePortal", "Probe timed out for $targetUrl: ${e.message}", "HTTP")
            HopAttempt(statusCode = -1, errorMessage = "Request timed out (${CONNECT_TIMEOUT_MS}ms)")
        } catch (e: UnknownHostException) {
            SlingerLogger.w("PROBE", "CaptivePortal", "DNS lookup failed for $targetUrl: ${e.message}", "HTTP")
            HopAttempt(statusCode = -1, errorMessage = "Host unreachable / DNS resolution failed")
        } catch (e: SSLException) {
            SlingerLogger.w("PROBE", "CaptivePortal", "TLS error probing $targetUrl: ${e.message}", "TLS")
            HopAttempt(statusCode = -1, errorMessage = "TLS handshake failed: ${e.message ?: e.javaClass.simpleName}")
        } catch (e: MalformedURLException) {
            SlingerLogger.w("PROBE", "CaptivePortal", "Invalid probe URL '$targetUrl': ${e.message}", "HTTP")
            HopAttempt(statusCode = -1, errorMessage = "Invalid URL: ${e.message ?: targetUrl}")
        } catch (e: IOException) {
            val isCleartext = isCleartextPolicyException(e)
            SlingerLogger.w(
                hub = "PROBE",
                module = "CaptivePortal",
                message = "HTTP probe I/O error for $targetUrl: ${e.javaClass.simpleName} - ${e.message}",
                protocol = "HTTP"
            )
            HopAttempt(
                statusCode = -1,
                errorMessage = if (isCleartext) {
                    "Cleartext HTTP blocked by network security policy"
                } else {
                    e.message ?: e.javaClass.simpleName
                },
                cleartextBlocked = isCleartext
            )
        } catch (e: Exception) {
            SlingerLogger.w(
                hub = "PROBE",
                module = "CaptivePortal",
                message = "Unexpected probe error for $targetUrl: ${e.javaClass.simpleName} - ${e.message}",
                protocol = "HTTP"
            )
            HopAttempt(statusCode = -1, errorMessage = e.message ?: e.javaClass.simpleName)
        } finally {
            conn?.disconnect()
        }
    }

    internal fun extractMetaRefreshUrl(htmlBody: String): String? {
        if (htmlBody.isBlank()) return null
        return META_REFRESH_REGEX.find(htmlBody)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun isCleartextPolicyException(e: Throwable): Boolean {
        val msg = e.message.orEmpty()
        return msg.contains("cleartext", ignoreCase = true) ||
            msg.contains("network security policy", ignoreCase = true)
    }

    private fun drainAndCloseErrorStream(conn: HttpURLConnection?) {
        try {
            conn?.errorStream?.use { it.readBytes() }
        } catch (_: Exception) {
            // Best-effort stream close before disconnect()
        }
    }

    internal fun testDnsHijacking(
        testDomain: String = DEFAULT_DNS_TEST_DOMAIN,
        systemDnsLookup: (String) -> List<InetAddress> = { host -> InetAddress.getAllByName(host).toList() },
        dohLookup: (domain: String, recordType: String) -> DohLookupOutcome = { domain, recordType ->
            queryDohJson(domain, recordType)
        },
        randomNxdomainHost: String = "slinger-${UUID.randomUUID().toString().take(8)}.invalid.slinger.test"
    ): DnsHijackResult {
        var systemError: String? = null
        val systemAddresses: List<InetAddress> = try {
            systemDnsLookup(testDomain)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            systemError = "${e.javaClass.simpleName}: ${e.message ?: "resolution failed"}"
            SlingerLogger.w("PROBE", "CaptivePortal", "System DNS lookup failed for $testDomain: $systemError", "DNS")
            emptyList()
        }

        val systemIpv4 = systemAddresses.filterIsInstance<Inet4Address>().mapNotNull { it.hostAddress }.distinct()
        val systemIpv6 = systemAddresses.filterIsInstance<Inet6Address>().mapNotNull { it.hostAddress }.distinct()

        val dohV4Outcome = dohLookup(testDomain, "A")
        val dohV6Outcome = if (systemIpv6.isNotEmpty()) {
            dohLookup(testDomain, "AAAA")
        } else {
            DohLookupOutcome(ips = emptyList(), errorMessage = null)
        }

        val dohIpv4 = dohV4Outcome.ips.distinct()
        val dohIpv6 = dohV6Outcome.ips.distinct()

        // Test NXDOMAIN Interception
        var nxError: String? = null
        val nxIps: List<String> = try {
            systemDnsLookup(randomNxdomainHost).mapNotNull { it.hostAddress }.distinct()
        } catch (e: CancellationException) {
            throw e
        } catch (_: UnknownHostException) {
            // Expected response for a nonexistent domain
            emptyList()
        } catch (e: Exception) {
            nxError = "${e.javaClass.simpleName}: ${e.message ?: "NXDOMAIN check failed"}"
            SlingerLogger.w("PROBE", "CaptivePortal", "NXDOMAIN probe error for $randomNxdomainHost: $nxError", "DNS")
            emptyList()
        }

        val nxIntercepted = nxIps.isNotEmpty()
        val bogonSystemIps = (systemIpv4 + systemIpv6).filter { isPrivateOrBogonIp(it) }
        val hasBogonHijack = bogonSystemIps.isNotEmpty()

        val ipv4ExactOverlap = systemIpv4.intersect(dohIpv4.toSet()).isNotEmpty()
        val ipv4SamePrefix16 = systemIpv4.isNotEmpty() && dohIpv4.isNotEmpty() && sharesIpv4Prefix16(systemIpv4, dohIpv4)
        val ipv4Mismatch = systemIpv4.isNotEmpty() && dohIpv4.isNotEmpty() && !ipv4ExactOverlap && !ipv4SamePrefix16

        val ipv6ExactOverlap = systemIpv6.intersect(dohIpv6.toSet()).isNotEmpty()
        val ipv6Mismatch = systemIpv6.isNotEmpty() && dohIpv6.isNotEmpty() && !ipv6ExactOverlap &&
            !sharesIpv6Prefix32(systemIpv6, dohIpv6)

        val anyFamilyCompared = (systemIpv4.isNotEmpty() && dohIpv4.isNotEmpty()) ||
            (systemIpv6.isNotEmpty() && dohIpv6.isNotEmpty())

        val combinedError = listOfNotNull(
            systemError?.let { "System DNS: $it" },
            if (!anyFamilyCompared) dohV4Outcome.errorMessage?.let { "DoH A: $it" } else null,
            if (systemIpv6.isNotEmpty() && dohIpv6.isEmpty()) dohV6Outcome.errorMessage?.let { "DoH AAAA: $it" } else null,
            nxError?.let { "NXDOMAIN: $it" }
        ).joinToString(" | ").ifBlank { null }

        val isHijacked = nxIntercepted || hasBogonHijack || ipv4Mismatch || ipv6Mismatch

        val status: String
        val details: String
        when {
            nxIntercepted -> {
                status = DnsHijackResult.STATUS_NXDOMAIN_INTERCEPTED
                details = "NXDOMAIN Interception Active: Nonexistent domain '$randomNxdomainHost' resolved to ${nxIps.joinToString()}"
            }
            hasBogonHijack -> {
                status = DnsHijackResult.STATUS_HIJACKED
                details = "DNS Hijacking Detected: Public domain '$testDomain' resolved to private/bogon IP(s): ${bogonSystemIps.joinToString()}"
            }
            ipv4Mismatch -> {
                status = DnsHijackResult.STATUS_HIJACKED
                details = "DNS Interception Detected: System IPv4 (${systemIpv4.joinToString()}) diverges from DoH (${dohIpv4.joinToString()}) for '$testDomain'"
            }
            ipv6Mismatch -> {
                status = DnsHijackResult.STATUS_HIJACKED
                details = "DNS Interception Detected: System IPv6 (${systemIpv6.joinToString()}) diverges from DoH (${dohIpv6.joinToString()}) for '$testDomain'"
            }
            !anyFamilyCompared -> {
                status = DnsHijackResult.STATUS_INCONCLUSIVE
                details = when {
                    systemIpv4.isEmpty() && systemIpv6.isEmpty() ->
                        "DNS Check Inconclusive: System resolver returned no addresses for '$testDomain' (${combinedError ?: "unresolved"})."
                    dohIpv4.isEmpty() && dohIpv6.isEmpty() ->
                        "DNS Check Inconclusive: Public DoH resolver unreachable (${dohV4Outcome.errorMessage ?: "no answers"})."
                    else ->
                        "DNS Check Inconclusive: Address family mismatch between system resolver and DoH response."
                }
            }
            !ipv4ExactOverlap && ipv4SamePrefix16 -> {
                status = DnsHijackResult.STATUS_NORMAL
                details = "DNS Resolution Normal (Anycast/GeoDNS PoP variation): System and DoH IPv4 answers share the same /16 prefix for '$testDomain'."
            }
            else -> {
                status = DnsHijackResult.STATUS_NORMAL
                details = "DNS Resolution Normal: System resolver matches public DoH answers for '$testDomain'."
            }
        }

        return DnsHijackResult(
            testDomain = testDomain,
            systemResolvedIps = systemIpv4.ifEmpty { systemIpv6 },
            dohResolvedIps = dohIpv4.ifEmpty { dohIpv6 },
            isHijacked = isHijacked,
            nxdomainInterceptionDetected = nxIntercepted,
            details = details,
            status = status,
            errorMessage = combinedError,
            systemIpv6Addresses = systemIpv6,
            dohIpv6Addresses = dohIpv6
        )
    }

    internal data class DohLookupOutcome(
        val ips: List<String>,
        val errorMessage: String?
    )

    internal fun queryDohJson(
        domain: String,
        recordType: String,
        connectionOpener: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection }
    ): DohLookupOutcome {
        val expectedTypeCode = if (recordType.equals("AAAA", ignoreCase = true)) 28 else 1
        var dohConn: HttpURLConnection? = null
        return try {
            val url = URL("https://1.1.1.1/dns-query?name=$domain&type=$recordType")
            dohConn = connectionOpener(url)
            dohConn.setRequestProperty("Accept", "application/dns-json")
            dohConn.connectTimeout = CONNECT_TIMEOUT_MS
            dohConn.readTimeout = READ_TIMEOUT_MS

            val code = dohConn.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                drainAndCloseErrorStream(dohConn)
                return DohLookupOutcome(emptyList(), "HTTP $code from DoH resolver")
            }

            val jsonStr = dohConn.inputStream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (jsonStr.isBlank()) {
                return DohLookupOutcome(emptyList(), "Empty DoH response")
            }
            val obj = JSONObject(jsonStr)
            val dnsStatus = obj.optInt("Status", 0)
            if (dnsStatus != 0) {
                return DohLookupOutcome(emptyList(), "DoH DNS status $dnsStatus")
            }
            val answers = obj.optJSONArray("Answer") ?: return DohLookupOutcome(emptyList(), "No Answer section in DoH response")
            val ips = mutableListOf<String>()
            for (i in 0 until answers.length()) {
                val ans = answers.optJSONObject(i) ?: continue
                if (ans.optInt("type") == expectedTypeCode) {
                    val data = ans.optString("data").trim()
                    if (data.isNotBlank()) ips.add(data)
                }
            }
            DohLookupOutcome(ips = ips, errorMessage = if (ips.isEmpty()) "No $recordType records returned" else null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: SocketTimeoutException) {
            SlingerLogger.w("PROBE", "CaptivePortal", "DoH timeout ($recordType) for $domain: ${e.message}", "DNS")
            DohLookupOutcome(emptyList(), "DoH timed out (${CONNECT_TIMEOUT_MS}ms)")
        } catch (e: Exception) {
            SlingerLogger.w("PROBE", "CaptivePortal", "DoH query error ($recordType) for $domain: ${e.javaClass.simpleName} - ${e.message}", "DNS")
            DohLookupOutcome(emptyList(), "${e.javaClass.simpleName}: ${e.message ?: "DoH failed"}")
        } finally {
            dohConn?.disconnect()
        }
    }

    internal fun isPrivateOrBogonIp(ip: String): Boolean {
        return try {
            val addr = InetAddress.getByName(ip)
            val bytes = addr.address
            val isCgnat = addr is Inet4Address && bytes.size == 4 &&
                (bytes[0].toInt() and 0xFF) == 100 &&
                (bytes[1].toInt() and 0xFF) in 64..127
            val isUniqueLocalV6 = addr is Inet6Address && bytes.size == 16 &&
                ((bytes[0].toInt() and 0xFE) == 0xFC)
            addr.isLoopbackAddress ||
                addr.isSiteLocalAddress ||
                addr.isLinkLocalAddress ||
                addr.isAnyLocalAddress ||
                addr.isMulticastAddress ||
                isCgnat ||
                isUniqueLocalV6
        } catch (_: Exception) {
            false
        }
    }

    private fun sharesIpv4Prefix16(a: List<String>, b: List<String>): Boolean {
        val prefixesA = a.mapNotNull { ipv4Prefix16(it) }.toSet()
        val prefixesB = b.mapNotNull { ipv4Prefix16(it) }.toSet()
        return prefixesA.intersect(prefixesB).isNotEmpty()
    }

    private fun ipv4Prefix16(ip: String): String? {
        val parts = ip.split(".")
        return if (parts.size == 4 && parts.all { p -> p.toIntOrNull()?.let { it in 0..255 } == true }) {
            "${parts[0]}.${parts[1]}"
        } else {
            null
        }
    }

    private fun sharesIpv6Prefix32(a: List<String>, b: List<String>): Boolean {
        val prefixesA = a.mapNotNull { ipv6Prefix32(it) }.toSet()
        val prefixesB = b.mapNotNull { ipv6Prefix32(it) }.toSet()
        return prefixesA.intersect(prefixesB).isNotEmpty()
    }

    private fun ipv6Prefix32(ip: String): String? {
        return try {
            val addr = InetAddress.getByName(ip)
            if (addr !is Inet6Address || addr.address.size < 4) return null
            val bytes = addr.address
            "%02x%02x:%02x%02x".format(bytes[0], bytes[1], bytes[2], bytes[3])
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun testEgressPorts(): List<EgressPortStatus> = coroutineScope {
        val portSpecs = listOf(
            Triple("TCP", 80, "HTTP"),
            Triple("TCP", 443, "HTTPS"),
            Triple("TCP", 53, "DNS (TCP)"),
            Triple("UDP", 53, "DNS (UDP)"),
            Triple("TCP", 22, "SSH"),
            Triple("UDP", 123, "NTP"),
            Triple("UDP", 500, "IKE / IPsec"),
            Triple("UDP", 4500, "IPsec NAT-T"),
            Triple("UDP", 51820, "WireGuard Probe")
        )

        val deferreds = portSpecs.map { (proto, port, name) ->
            async(Dispatchers.IO) {
                if (proto == "TCP") {
                    val start = System.currentTimeMillis()
                    val isOpen = try {
                        Socket().use { sock ->
                            sock.connect(InetSocketAddress("1.1.1.1", port), 2000)
                        }
                        true
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        false
                    }
                    val latency = System.currentTimeMillis() - start

                    EgressPortStatus(
                        protocol = proto,
                        port = port,
                        serviceName = name,
                        status = if (isOpen) "OPEN" else "BLOCKED/TIMEOUT",
                        latencyMs = if (isOpen) latency else null
                    )
                } else {
                    val start = System.currentTimeMillis()
                    val isOpen = try {
                        DatagramSocket().use { sock ->
                            sock.soTimeout = 1500
                            val probePayload = byteArrayOf(0x00)
                            val pack = DatagramPacket(probePayload, probePayload.size, InetAddress.getByName("1.1.1.1"), port)
                            sock.send(pack)
                        }
                        true
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        false
                    }
                    val latency = System.currentTimeMillis() - start

                    EgressPortStatus(
                        protocol = proto,
                        port = port,
                        serviceName = name,
                        status = if (isOpen) "OPEN" else "BLOCKED/TIMEOUT",
                        latencyMs = if (isOpen) latency else null
                    )
                }
            }
        }
        deferreds.awaitAll()
    }
}
