package `in`.enterweb.slinger.core.network.firewall.adapter

import `in`.enterweb.slinger.core.network.firewall.model.FirewallConfigBackup
import `in`.enterweb.slinger.core.network.firewall.model.FirewallHealthTelemetry
import `in`.enterweb.slinger.core.network.firewall.model.FirewallInterfaceStats
import `in`.enterweb.slinger.core.network.firewall.model.FirewallRule
import `in`.enterweb.slinger.core.network.firewall.model.FirewallServiceStatus
import `in`.enterweb.slinger.core.network.firewall.model.FirewallVendor
import `in`.enterweb.slinger.core.network.firewall.model.FirewallVpnTunnel
import `in`.enterweb.slinger.core.network.firewall.model.HaClusterRole
import `in`.enterweb.slinger.core.network.tls.SecureClientFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OPNsenseAdapter @Inject constructor(
    private val secureClientFactory: SecureClientFactory
) : FirewallVendorAdapter {

    override val vendor: FirewallVendor = FirewallVendor.OPNSENSE

    override suspend fun fetchHealth(
        host: String,
        port: Int,
        authSecret: String?,
        snmpCommunity: String?
    ): FirewallHealthTelemetry = withContext(Dispatchers.IO) {
        if (authSecret.isNullOrBlank()) {
            throw IllegalStateException("OPNsense API key:secret required to poll $host:$port")
        }

        val (key, secret) = parseApiCredentials(authSecret)
        var model = "OPNsense"
        var firmware = "OPNsense"

        val client = secureClientFactory.createPinnedHttpClient(host, port)
        val statusReq = Request.Builder()
            .url("https://$host:$port/api/core/system/status")
            .addHeader("Authorization", Credentials.basic(key, secret))
            .get()
            .build()
        client.newCall(statusReq).execute().use { resp ->
            val body = FirewallHttpHelper.validateResponse(resp, vendor, host, "fetchHealth")
            FirewallHttpHelper.parseJsonObjectSafely(body, vendor, "fetchHealth($host)")?.let { json ->
                if (json.has("system")) {
                    val sys = json.optJSONObject("system")
                    if (sys != null) {
                        model = sys.optString("product_name", model)
                        firmware = sys.optString("product_version", firmware)
                    }
                }
            }
        }

        FirewallHealthTelemetry(
            haRole = HaClusterRole.STANDALONE,
            model = model,
            firmwareVersion = firmware
        )
    }

    override suspend fun fetchInterfaces(
        host: String,
        port: Int,
        authSecret: String?,
        snmpCommunity: String?
    ): List<FirewallInterfaceStats> = withContext(Dispatchers.IO) {
        if (authSecret.isNullOrBlank()) return@withContext emptyList()
        val (key, secret) = parseApiCredentials(authSecret)
        val client = secureClientFactory.createPinnedHttpClient(host, port)
        val req = Request.Builder()
            .url("https://$host:$port/api/diagnostics/interface/get_interface_statistics")
            .addHeader("Authorization", Credentials.basic(key, secret))
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext emptyList()
            val body = resp.body?.string().orEmpty()
            return@withContext parseInterfaceStatisticsJson(body)
        }
    }

    override suspend fun fetchVpnTunnels(
        host: String,
        port: Int,
        authSecret: String?,
        snmpCommunity: String?
    ): List<FirewallVpnTunnel> = withContext(Dispatchers.IO) {
        emptyList()
    }

    override suspend fun fetchRules(
        host: String,
        port: Int,
        authSecret: String?
    ): List<FirewallRule> = withContext(Dispatchers.IO) {
        emptyList()
    }

    override suspend fun fetchServices(
        host: String,
        port: Int,
        authSecret: String?
    ): List<FirewallServiceStatus> = withContext(Dispatchers.IO) {
        emptyList()
    }

    override suspend fun toggleRule(
        host: String,
        port: Int,
        authSecret: String?,
        ruleId: String,
        enable: Boolean
    ): Boolean = withContext(Dispatchers.IO) {
        if (authSecret.isNullOrBlank()) return@withContext false
        val (key, secret) = parseApiCredentials(authSecret)
        try {
            val client = secureClientFactory.createPinnedHttpClient(host, port)
            val body = "".toRequestBody("application/json".toMediaType())
            val req = Request.Builder()
                .url("https://$host:$port/api/firewall/filter/toggleRule/${SafeXmlUtils.encodeUrlComponent(ruleId)}")
                .addHeader("Authorization", Credentials.basic(key, secret))
                .post(body)
                .build()
            client.newCall(req).execute().use { resp ->
                return@withContext resp.isSuccessful
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: `in`.enterweb.slinger.core.network.tls.UntrustedCertificateException) {
            throw e
        } catch (e: Exception) {
            FirewallHttpHelper.logParseWarning(vendor, "toggleRule($host)", e)
            false
        }
    }

    override suspend fun restartService(
        host: String,
        port: Int,
        authSecret: String?,
        serviceId: String
    ): Boolean = withContext(Dispatchers.IO) {
        if (authSecret.isNullOrBlank()) return@withContext false
        val (key, secret) = parseApiCredentials(authSecret)
        try {
            val client = secureClientFactory.createPinnedHttpClient(host, port)
            val body = "".toRequestBody("application/json".toMediaType())
            val req = Request.Builder()
                .url("https://$host:$port/api/core/service/restart/${SafeXmlUtils.encodeUrlComponent(serviceId)}")
                .addHeader("Authorization", Credentials.basic(key, secret))
                .post(body)
                .build()
            client.newCall(req).execute().use { resp ->
                return@withContext resp.isSuccessful
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: `in`.enterweb.slinger.core.network.tls.UntrustedCertificateException) {
            throw e
        } catch (e: Exception) {
            FirewallHttpHelper.logParseWarning(vendor, "restartService($host)", e)
            false
        }
    }

    override suspend fun exportConfigBackup(
        host: String,
        port: Int,
        authSecret: String?
    ): FirewallConfigBackup = withContext(Dispatchers.IO) {
        if (authSecret.isNullOrBlank()) {
            throw IllegalStateException("OPNsense API key:secret required to export configuration.")
        }
        val (key, secret) = parseApiCredentials(authSecret)
        val client = secureClientFactory.createPinnedHttpClient(host, port)
        val req = Request.Builder()
            .url("https://$host:$port/api/core/backup/download/this")
            .addHeader("Authorization", Credentials.basic(key, secret))
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            val bytes = resp.body?.bytes()
            if (!resp.isSuccessful || bytes == null || bytes.isEmpty()) {
                throw IllegalStateException("OPNsense backup download failed (HTTP ${resp.code})")
            }
            return@withContext FirewallConfigBackup(
                vendor = FirewallVendor.OPNSENSE,
                filename = "OPNsense_config_${host}_${System.currentTimeMillis()}.xml",
                content = bytes
            )
        }
    }

    fun parseInterfaceStatisticsJson(jsonStr: String): List<FirewallInterfaceStats> {
        val list = mutableListOf<FirewallInterfaceStats>()
        try {
            val root = JSONObject(jsonStr)
            val keys = root.keys()
            while (keys.hasNext()) {
                val ifName = keys.next()
                val obj = root.optJSONObject(ifName) ?: continue
                val status = obj.optString("status", "down")
                val isUp = status.equals("up", true) || status.equals("associated", true)
                val inBytes = obj.optLong("bytes received", 0L)
                val outBytes = obj.optLong("bytes transmitted", 0L)
                val inErrors = obj.optLong("input errors", 0L)
                val outErrors = obj.optLong("output errors", 0L)
                val inDrops = obj.optLong("input drops", 0L)

                list.add(
                    FirewallInterfaceStats(
                        name = ifName,
                        type = if (ifName.contains("wan", true)) "WAN" else "LAN",
                        isUp = isUp,
                        speedMbps = 0L,
                        rxBytes = inBytes,
                        txBytes = outBytes,
                        rxErrors = inErrors,
                        txErrors = outErrors,
                        rxDrops = inDrops
                    )
                )
            }
        } catch (e: Exception) {
            FirewallHttpHelper.logParseWarning(vendor, "parseInterfaceStatisticsJson", e)
        }
        return list
    }

    private fun parseApiCredentials(secret: String): Pair<String, String> {
        val parts = secret.split(":", limit = 2)
        return if (parts.size == 2) parts[0] to parts[1] else secret to ""
    }
}
