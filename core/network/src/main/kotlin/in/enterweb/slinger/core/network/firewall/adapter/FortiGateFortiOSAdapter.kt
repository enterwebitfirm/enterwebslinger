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
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FortiGateFortiOSAdapter @Inject constructor(
    private val secureClientFactory: SecureClientFactory
) : FirewallVendorAdapter {

    override val vendor: FirewallVendor = FirewallVendor.FORTINET_FORTIOS

    override suspend fun fetchHealth(
        host: String,
        port: Int,
        authSecret: String?,
        snmpCommunity: String?
    ): FirewallHealthTelemetry = withContext(Dispatchers.IO) {
        if (authSecret.isNullOrBlank()) {
            throw IllegalStateException("FortiOS REST API token is required to poll $host:$port")
        }

        var cpu = 0
        var mem = 0
        var disk = 0
        var sessions = 0L
        var model = "FortiGate"
        var firmware = "FortiOS"
        var serial = ""

        val client = secureClientFactory.createPinnedHttpClient(host, port)
        val statusReq = Request.Builder()
            .url("https://$host:$port/api/v2/monitor/system/status")
            .addHeader("Authorization", "Bearer $authSecret")
            .get()
            .build()
        client.newCall(statusReq).execute().use { resp ->
            val body = FirewallHttpHelper.validateResponse(resp, vendor, host, "fetchHealth")
            FirewallHttpHelper.parseJsonObjectSafely(body, vendor, "fetchHealth($host)")?.let { json ->
                if (json.has("model_name")) model = json.optString("model_name", model)
                if (json.has("version")) firmware = "FortiOS " + json.optString("version", firmware)
                if (json.has("serial")) serial = json.optString("serial", serial)
            }
        }

        val usageReq = Request.Builder()
            .url("https://$host:$port/api/v2/monitor/system/resource/usage")
            .addHeader("Authorization", "Bearer $authSecret")
            .get()
            .build()
        client.newCall(usageReq).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (resp.isSuccessful && body.isNotBlank()) {
                val parsed = parseResourceUsage(body)
                cpu = parsed.cpu
                mem = parsed.mem
                disk = parsed.disk
                sessions = parsed.sessions
            }
        }

        FirewallHealthTelemetry(
            cpuPercent = cpu,
            memoryPercent = mem,
            diskPercent = disk,
            activeConnections = sessions,
            haRole = HaClusterRole.STANDALONE,
            model = model,
            firmwareVersion = firmware,
            serialNumber = serial,
            cpuHistory = listOf(cpu),
            memoryHistory = listOf(mem),
            sessionHistory = listOf(sessions)
        )
    }

    override suspend fun fetchInterfaces(
        host: String,
        port: Int,
        authSecret: String?,
        snmpCommunity: String?
    ): List<FirewallInterfaceStats> = withContext(Dispatchers.IO) {
        if (authSecret.isNullOrBlank()) return@withContext emptyList()
        val client = secureClientFactory.createPinnedHttpClient(host, port)
        val req = Request.Builder()
            .url("https://$host:$port/api/v2/monitor/system/interface")
            .addHeader("Authorization", "Bearer $authSecret")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext emptyList()
            val body = resp.body?.string().orEmpty()
            return@withContext parseInterfacesJson(body)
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
        if (authSecret.isNullOrBlank()) return@withContext emptyList()
        val client = secureClientFactory.createPinnedHttpClient(host, port)
        val req = Request.Builder()
            .url("https://$host:$port/api/v2/cmdb/firewall/policy")
            .addHeader("Authorization", "Bearer $authSecret")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext emptyList()
            val body = resp.body?.string().orEmpty()
            return@withContext parsePoliciesJson(body)
        }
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
        try {
            val client = secureClientFactory.createPinnedHttpClient(host, port)
            val statusStr = if (enable) "enable" else "disable"
            val body = JSONObject().put("status", statusStr).toString()
            val safeRuleId = SafeXmlUtils.encodeUrlComponent(ruleId)
            val req = Request.Builder()
                .url("https://$host:$port/api/v2/cmdb/firewall/policy/$safeRuleId")
                .addHeader("Authorization", "Bearer $authSecret")
                .put(body.toRequestBody("application/json".toMediaType()))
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
        false
    }

    override suspend fun exportConfigBackup(
        host: String,
        port: Int,
        authSecret: String?
    ): FirewallConfigBackup = withContext(Dispatchers.IO) {
        if (authSecret.isNullOrBlank()) {
            throw IllegalStateException("FortiOS API token required to export configuration backup.")
        }
        val client = secureClientFactory.createPinnedHttpClient(host, port)
        val req = Request.Builder()
            .url("https://$host:$port/api/v2/monitor/system/config/backup?destination=file")
            .addHeader("Authorization", "Bearer $authSecret")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            val bytes = resp.body?.bytes()
            if (!resp.isSuccessful || bytes == null || bytes.isEmpty()) {
                throw IllegalStateException("FortiGate backup export failed (HTTP ${resp.code})")
            }
            return@withContext FirewallConfigBackup(
                vendor = FirewallVendor.FORTINET_FORTIOS,
                filename = "FortiGate_backup_${host}_${System.currentTimeMillis()}.conf",
                content = bytes
            )
        }
    }

    fun parseResourceUsage(jsonStr: String): FortiOSUsage {
        var cpu = 0
        var mem = 0
        var disk = 0
        var sessions = 0L
        try {
            val root = JSONObject(jsonStr)
            val results = root.optJSONObject("results") ?: root
            val cpuArr = results.optJSONArray("cpu")
            if (cpuArr != null && cpuArr.length() > 0) {
                cpu = cpuArr.getJSONObject(0).optInt("current", cpu)
            }
            val memArr = results.optJSONArray("mem")
            if (memArr != null && memArr.length() > 0) {
                mem = memArr.getJSONObject(0).optInt("current", mem)
            }
            val diskArr = results.optJSONArray("disk")
            if (diskArr != null && diskArr.length() > 0) {
                disk = diskArr.getJSONObject(0).optInt("current", disk)
            }
            val sessArr = results.optJSONArray("session")
            if (sessArr != null && sessArr.length() > 0) {
                sessions = sessArr.getJSONObject(0).optLong("current", sessions)
            }
        } catch (e: Exception) {
            FirewallHttpHelper.logParseWarning(vendor, "parseResourceUsage", e)
        }
        return FortiOSUsage(cpu, mem, disk, sessions)
    }

    fun parseInterfacesJson(jsonStr: String): List<FirewallInterfaceStats> {
        val list = mutableListOf<FirewallInterfaceStats>()
        try {
            val root = JSONObject(jsonStr)
            val results = root.optJSONObject("results") ?: return emptyList()
            val keys = results.keys()
            while (keys.hasNext()) {
                val ifName = keys.next()
                val obj = results.optJSONObject(ifName) ?: continue
                val link = obj.optBoolean("link", false)
                val speed = obj.optLong("speed", 0L)
                val ip = obj.optString("ip", "")
                val mask = obj.optInt("mask", 24)
                val mac = obj.optString("mac", "")
                val rx = obj.optLong("rx_bytes", 0L)
                val tx = obj.optLong("tx_bytes", 0L)
                val errors = obj.optLong("rx_errors", 0L) + obj.optLong("tx_errors", 0L)
                val drops = obj.optLong("rx_dropped", 0L) + obj.optLong("tx_dropped", 0L)

                val cidr = if (ip.isNotBlank()) "$ip/$mask" else null
                list.add(
                    FirewallInterfaceStats(
                        name = ifName,
                        type = if (ifName.contains("wan", true)) "WAN" else "LAN",
                        isUp = link,
                        speedMbps = speed,
                        macAddress = mac.ifBlank { null },
                        ipv4Cidr = cidr,
                        rxBytes = rx,
                        txBytes = tx,
                        rxErrors = errors,
                        rxDrops = drops
                    )
                )
            }
        } catch (_: Exception) {}
        return list
    }

    fun parsePoliciesJson(jsonStr: String): List<FirewallRule> {
        val list = mutableListOf<FirewallRule>()
        try {
            val root = JSONObject(jsonStr)
            val results = root.optJSONArray("results") ?: return emptyList()
            for (i in 0 until results.length()) {
                val obj = results.getJSONObject(i)
                val id = obj.optString("policyid", i.toString())
                val name = obj.optString("name", "Policy_$id")
                val action = if (obj.optString("action", "accept").equals("accept", true)) "PERMIT" else "DENY"
                val status = obj.optString("status", "enable").equals("enable", true)
                val hits = obj.optLong("hitcount", 0L)
                list.add(
                    FirewallRule(
                        ruleId = id,
                        name = name,
                        action = action,
                        hitCount = hits,
                        isEnabled = status
                    )
                )
            }
        } catch (_: Exception) {}
        return list
    }

    data class FortiOSUsage(
        val cpu: Int,
        val mem: Int,
        val disk: Int,
        val sessions: Long
    )
}
