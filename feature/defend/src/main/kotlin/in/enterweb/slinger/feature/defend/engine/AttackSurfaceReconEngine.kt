package `in`.enterweb.slinger.feature.defend.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

enum class ReconProvider(val displayName: String) {
    SHODAN("Shodan.io"),
    CENSYS("Censys Search"),
    VIRUSTOTAL("VirusTotal v3"),
    ABUSE_IPDB("AbuseIPDB"),
    CRT_SH("crt.sh Certificate Transparency"),
    VIEW_DNS("ViewDNS.info")
}

data class ReconHostSummary(
    val queryTarget: String,
    val provider: ReconProvider,
    val organization: String,
    val asn: String,
    val country: String,
    val openPorts: List<Int>,
    val vulnerabilityCount: Int,
    val reputationScore: String, // e.g., "Abuse: 0%", "Malicious: 2/88"
    val subdomains: List<String>,
    val lastUpdated: String
)

@Singleton
class AttackSurfaceReconEngine @Inject constructor() {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    suspend fun queryShodan(ip: String, apiKey: String?): ReconHostSummary = withContext(Dispatchers.IO) {
        if (apiKey.isNullOrBlank()) {
            return@withContext fallbackRecon(ip, ReconProvider.SHODAN, "Shodan API Key required in Vault")
        }

        try {
            val req = Request.Builder()
                .url("https://api.shodan.io/shodan/host/$ip?key=$apiKey")
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext fallbackRecon(ip, ReconProvider.SHODAN, "HTTP ${resp.code}: ${resp.message}")
                }
                val json = JSONObject(resp.body?.string().orEmpty())
                val org = json.optString("org", "Unknown Org")
                val asn = json.optString("asn", "Unknown ASN")
                val country = json.optString("country_name", "Unknown Country")
                val portsArray = json.optJSONArray("ports") ?: JSONArray()
                val ports = (0 until portsArray.length()).map { portsArray.getInt(it) }
                val vulns = json.optJSONArray("vulns")?.length() ?: 0

                ReconHostSummary(
                    queryTarget = ip,
                    provider = ReconProvider.SHODAN,
                    organization = org,
                    asn = asn,
                    country = country,
                    openPorts = ports,
                    vulnerabilityCount = vulns,
                    reputationScore = "Vulns Indexed: $vulns",
                    subdomains = emptyList(),
                    lastUpdated = json.optString("last_update", "Recent")
                )
            }
        } catch (e: Exception) {
            fallbackRecon(ip, ReconProvider.SHODAN, "Query failed: ${e.message}")
        }
    }

    suspend fun queryAbuseIpdb(ip: String, apiKey: String?): ReconHostSummary = withContext(Dispatchers.IO) {
        if (apiKey.isNullOrBlank()) {
            return@withContext fallbackRecon(ip, ReconProvider.ABUSE_IPDB, "AbuseIPDB API Key required in Vault")
        }

        try {
            val req = Request.Builder()
                .url("https://api.abuseipdb.com/api/v2/check?ipAddress=$ip&maxAgeInDays=90")
                .addHeader("Key", apiKey)
                .addHeader("Accept", "application/json")
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext fallbackRecon(ip, ReconProvider.ABUSE_IPDB, "HTTP ${resp.code}")
                }
                val data = JSONObject(resp.body?.string().orEmpty()).optJSONObject("data")
                    ?: return@withContext fallbackRecon(ip, ReconProvider.ABUSE_IPDB, "Malformed JSON")

                val score = data.optInt("abuseConfidenceScore", 0)
                val isp = data.optString("isp", "Unknown ISP")
                val country = data.optString("countryCode", "Unknown")
                val reports = data.optInt("totalReports", 0)

                ReconHostSummary(
                    queryTarget = ip,
                    provider = ReconProvider.ABUSE_IPDB,
                    organization = isp,
                    asn = "ASN Unknown",
                    country = country,
                    openPorts = emptyList(),
                    vulnerabilityCount = 0,
                    reputationScore = "Abuse Score: $score% ($reports reports)",
                    subdomains = emptyList(),
                    lastUpdated = data.optString("lastReportedAt", "N/A")
                )
            }
        } catch (e: Exception) {
            fallbackRecon(ip, ReconProvider.ABUSE_IPDB, "Query failed: ${e.message}")
        }
    }

    suspend fun queryCensys(ip: String, apiId: String?, apiSecret: String?): ReconHostSummary = withContext(Dispatchers.IO) {
        if (apiId.isNullOrBlank() || apiSecret.isNullOrBlank()) {
            return@withContext fallbackRecon(ip, ReconProvider.CENSYS, "Censys API ID & Secret required in Vault")
        }

        try {
            val credential = okhttp3.Credentials.basic(apiId, apiSecret)
            val req = Request.Builder()
                .url("https://search.censys.io/api/v2/hosts/$ip")
                .addHeader("Authorization", credential)
                .addHeader("Accept", "application/json")
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext fallbackRecon(ip, ReconProvider.CENSYS, "HTTP ${resp.code}: ${resp.message}")
                }
                val json = JSONObject(resp.body?.string().orEmpty()).optJSONObject("result")
                    ?: return@withContext fallbackRecon(ip, ReconProvider.CENSYS, "Malformed JSON")

                val asObj = json.optJSONObject("autonomous_system")
                val asn = asObj?.optInt("asn")?.let { "AS$it" } ?: "ASN Unknown"
                val org = asObj?.optString("name", "Unknown Org") ?: "Unknown Org"
                val location = json.optJSONObject("location")
                val country = location?.optString("country", "Unknown") ?: "Unknown"

                val services = json.optJSONArray("services") ?: JSONArray()
                val ports = mutableListOf<Int>()
                for (i in 0 until services.length()) {
                    services.optJSONObject(i)?.optInt("port")?.let { ports.add(it) }
                }

                ReconHostSummary(
                    queryTarget = ip,
                    provider = ReconProvider.CENSYS,
                    organization = org,
                    asn = asn,
                    country = country,
                    openPorts = ports.distinct().sorted(),
                    vulnerabilityCount = 0,
                    reputationScore = "Services Active: ${ports.size}",
                    subdomains = emptyList(),
                    lastUpdated = json.optString("last_observed_at", "Recent")
                )
            }
        } catch (e: Exception) {
            fallbackRecon(ip, ReconProvider.CENSYS, "Query failed: ${e.message}")
        }
    }

    suspend fun queryVirusTotal(target: String, apiKey: String?): ReconHostSummary = withContext(Dispatchers.IO) {
        if (apiKey.isNullOrBlank()) {
            return@withContext fallbackRecon(target, ReconProvider.VIRUSTOTAL, "VirusTotal API Key required in Vault")
        }

        try {
            val isIp = target.matches(Regex("\\d+\\.\\d+\\.\\d+\\.\\d+"))
            val url = if (isIp) "https://www.virustotal.com/api/v3/ip_addresses/$target"
                      else "https://www.virustotal.com/api/v3/domains/$target"

            val req = Request.Builder()
                .url(url)
                .addHeader("x-apikey", apiKey)
                .addHeader("Accept", "application/json")
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext fallbackRecon(target, ReconProvider.VIRUSTOTAL, "HTTP ${resp.code}: ${resp.message}")
                }
                val root = JSONObject(resp.body?.string().orEmpty()).optJSONObject("data")?.optJSONObject("attributes")
                    ?: return@withContext fallbackRecon(target, ReconProvider.VIRUSTOTAL, "Malformed JSON")

                val stats = root.optJSONObject("last_analysis_stats")
                val mal = stats?.optInt("malicious", 0) ?: 0
                val susp = stats?.optInt("suspicious", 0) ?: 0
                val harm = stats?.optInt("harmless", 0) ?: 0
                val und = stats?.optInt("undetected", 0) ?: 0
                val total = mal + susp + harm + und

                val asOwner = root.optString("as_owner", "Unknown")
                val country = root.optString("country", "Unknown")

                ReconHostSummary(
                    queryTarget = target,
                    provider = ReconProvider.VIRUSTOTAL,
                    organization = asOwner,
                    asn = root.optInt("asn", 0).let { if (it > 0) "AS$it" else "N/A" },
                    country = country,
                    openPorts = emptyList(),
                    vulnerabilityCount = mal,
                    reputationScore = "Detections: $mal/$total (Suspicious: $susp)",
                    subdomains = emptyList(),
                    lastUpdated = "VT v3 Live"
                )
            }
        } catch (e: Exception) {
            fallbackRecon(target, ReconProvider.VIRUSTOTAL, "Query failed: ${e.message}")
        }
    }

    suspend fun queryViewDns(target: String, apiKey: String?): ReconHostSummary = withContext(Dispatchers.IO) {
        if (apiKey.isNullOrBlank()) {
            return@withContext fallbackRecon(target, ReconProvider.VIEW_DNS, "ViewDNS API Key required in Vault")
        }

        try {
            val req = Request.Builder()
                .url("https://api.viewdns.info/reverseip/?host=$target&apikey=$apiKey&output=json")
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext fallbackRecon(target, ReconProvider.VIEW_DNS, "HTTP ${resp.code}: ${resp.message}")
                }
                val respObj = JSONObject(resp.body?.string().orEmpty()).optJSONObject("response")
                val count = respObj?.optInt("domain_count", 0) ?: 0
                val domainsArr = respObj?.optJSONArray("domains") ?: JSONArray()
                val domainsList = mutableListOf<String>()
                for (i in 0 until minOf(domainsArr.length(), 25)) {
                    domainsArr.optJSONObject(i)?.optString("name")?.let { if (it.isNotBlank()) domainsList.add(it) }
                }

                ReconHostSummary(
                    queryTarget = target,
                    provider = ReconProvider.VIEW_DNS,
                    organization = "Reverse IP Co-hosted",
                    asn = "N/A",
                    country = "Global",
                    openPorts = emptyList(),
                    vulnerabilityCount = 0,
                    reputationScore = "Co-hosted Domains: $count",
                    subdomains = domainsList,
                    lastUpdated = "ViewDNS Stream"
                )
            }
        } catch (e: Exception) {
            fallbackRecon(target, ReconProvider.VIEW_DNS, "Query failed: ${e.message}")
        }
    }

    suspend fun queryRdapOrDns(target: String): ReconHostSummary = withContext(Dispatchers.IO) {
        val isIp = target.matches(Regex("\\d+\\.\\d+\\.\\d+\\.\\d+"))
        val url = if (isIp) "https://rdap.arin.net/registry/ip/$target"
                  else "https://rdap.org/domain/$target"

        try {
            val req = Request.Builder()
                .url(url)
                .addHeader("Accept", "application/rdap+json, application/json")
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext fallbackRecon(target, ReconProvider.CRT_SH, "RDAP HTTP ${resp.code}")
                }
                val json = JSONObject(resp.body?.string().orEmpty())
                val name = json.optString("name", "RDAP Record")
                val handle = json.optString("handle", "N/A")
                val country = json.optString("country", "Unknown")
                val startAddr = json.optString("startAddress", "")
                val endAddr = json.optString("endAddress", "")
                val rangeStr = if (startAddr.isNotBlank() && endAddr.isNotBlank()) " ($startAddr - $endAddr)" else ""

                ReconHostSummary(
                    queryTarget = target,
                    provider = ReconProvider.CRT_SH,
                    organization = "$name$rangeStr",
                    asn = handle,
                    country = country,
                    openPorts = emptyList(),
                    vulnerabilityCount = 0,
                    reputationScore = "Status: ${json.optJSONArray("status")?.optString(0) ?: "Active"}",
                    subdomains = emptyList(),
                    lastUpdated = "ARIN / IANA RDAP"
                )
            }
        } catch (e: Exception) {
            fallbackRecon(target, ReconProvider.CRT_SH, "RDAP query failed: ${e.message}")
        }
    }

    suspend fun queryCertificateTransparency(domain: String): ReconHostSummary = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("https://crt.sh/?q=$domain&output=json")
                .addHeader("User-Agent", "Enterweb-Slinger-Recon/1.0")
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext fallbackRecon(domain, ReconProvider.CRT_SH, "HTTP ${resp.code}")
                }
                val subdomains = parseCrtShJson(resp.body?.string().orEmpty())

                ReconHostSummary(
                    queryTarget = domain,
                    provider = ReconProvider.CRT_SH,
                    organization = "Certificate Authority Logs",
                    asn = "Public CT",
                    country = "Global",
                    openPorts = emptyList(),
                    vulnerabilityCount = 0,
                    reputationScore = "SANs Found: ${subdomains.size}",
                    subdomains = subdomains,
                    lastUpdated = "Live CT Stream"
                )
            }
        } catch (e: Exception) {
            fallbackRecon(domain, ReconProvider.CRT_SH, "CT query failed: ${e.message}")
        }
    }

    fun parseCrtShJson(jsonStr: String): List<String> {
        val subdomains = mutableSetOf<String>()
        val nameRegex = Regex("\"(?:common_name|name_value)\"\\s*:\\s*\"([^\"]+)\"")
        nameRegex.findAll(jsonStr).forEach { match ->
            val value = match.groupValues[1]
            value.replace("\\n", "\n").split("\n").forEach { line ->
                val clean = line.trim().lowercase().removePrefix("*.")
                if (clean.isNotBlank()) {
                    subdomains.add(clean)
                }
            }
        }
        return subdomains.toList().sorted()
    }

    private fun fallbackRecon(target: String, provider: ReconProvider, note: String): ReconHostSummary {
        return ReconHostSummary(
            queryTarget = target,
            provider = provider,
            organization = "N/A ($note)",
            asn = "N/A",
            country = "Unknown",
            openPorts = emptyList(),
            vulnerabilityCount = 0,
            reputationScore = note,
            subdomains = emptyList(),
            lastUpdated = "Unreachable"
        )
    }
}
