package `in`.enterweb.slinger.core.network.firewall.adapter

import `in`.enterweb.slinger.core.network.firewall.model.FirewallConfigBackup
import `in`.enterweb.slinger.core.network.firewall.model.FirewallHealthTelemetry
import `in`.enterweb.slinger.core.network.firewall.model.FirewallInterfaceStats
import `in`.enterweb.slinger.core.network.firewall.model.FirewallRule
import `in`.enterweb.slinger.core.network.firewall.model.FirewallServiceStatus
import `in`.enterweb.slinger.core.network.firewall.model.FirewallVendor
import `in`.enterweb.slinger.core.network.firewall.model.FirewallVpnTunnel
import `in`.enterweb.slinger.core.network.firewall.model.HaClusterRole
import `in`.enterweb.slinger.core.network.snmp.SnmpClientEngine
import `in`.enterweb.slinger.core.network.snmp.SnmpCredentials
import `in`.enterweb.slinger.core.network.tls.SecureClientFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MikroTikAdapter @Inject constructor(
    private val secureClientFactory: SecureClientFactory,
    private val snmpClientEngine: SnmpClientEngine
) : FirewallVendorAdapter {

    override val vendor: FirewallVendor = FirewallVendor.MIKROTIK

    override suspend fun fetchHealth(
        host: String,
        port: Int,
        authSecret: String?,
        snmpCommunity: String?
    ): FirewallHealthTelemetry = withContext(Dispatchers.IO) {
        var cpu = 0
        var mem = 0
        var disk = 0
        val sessions = 0L
        var model = "MikroTik RouterBOARD"
        var firmware = "RouterOS"
        var uptime = 0L
        var hasTelemetry = false
        var lastError: Exception? = null

        // 1. Try SNMP MIB if community provided
        if (!snmpCommunity.isNullOrBlank()) {
            try {
                val oids = listOf(
                    "1.3.6.1.4.1.14988.1.1.1.2.1.3.0", // mtxHlProcessorLoad
                    "1.3.6.1.2.1.25.2.3.1.6.1",       // hrStorageUsed.1 (RAM)
                    "1.3.6.1.2.1.25.2.3.1.5.1",       // hrStorageSize.1 (RAM)
                    "1.3.6.1.2.1.1.3.0"               // sysUpTime
                )
                val creds = SnmpCredentials(community = snmpCommunity)
                val res = snmpClientEngine.get(host, 161, oids, creds)
                if (res.isNotEmpty()) {
                    res["1.3.6.1.4.1.14988.1.1.1.2.1.3.0"]?.toIntOrNull()?.let { cpu = it; hasTelemetry = true }
                    val ramUsed = res["1.3.6.1.2.1.25.2.3.1.6.1"]?.toLongOrNull()
                    val ramTotal = res["1.3.6.1.2.1.25.2.3.1.5.1"]?.toLongOrNull()
                    if (ramUsed != null && ramTotal != null && ramTotal > 0) {
                        mem = ((ramUsed * 100) / ramTotal).toInt().coerceIn(0, 100)
                        hasTelemetry = true
                    }
                    res["1.3.6.1.2.1.1.3.0"]?.toLongOrNull()?.let { uptime = it / 100; hasTelemetry = true }
                }
            } catch (e: Exception) {
                lastError = e
            }
        }

        // 2. Try RouterOS REST API (port 443 / 80 or managementPort)
        if (!authSecret.isNullOrBlank()) {
            val (user, pass) = parseApiCredentials(authSecret)
            try {
                val targetPort = if (port == 8728) 443 else port
                val client = secureClientFactory.createPinnedHttpClient(host, targetPort)
                val req = Request.Builder()
                    .url("https://$host:$targetPort/rest/system/resource")
                    .addHeader("Authorization", Credentials.basic(user, pass))
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    val body = FirewallHttpHelper.validateResponse(resp, vendor, host, "fetchHealth")
                    if (body.isNotBlank()) {
                        val parsed = parseResourceJson(body)
                        if (parsed.cpuPercent > 0) cpu = parsed.cpuPercent
                        if (parsed.memoryPercent > 0) mem = parsed.memoryPercent
                        if (parsed.diskPercent > 0) disk = parsed.diskPercent
                        if (parsed.uptimeSeconds > 0) uptime = parsed.uptimeSeconds
                        if (parsed.model.isNotBlank()) model = parsed.model
                        if (parsed.firmwareVersion.isNotBlank()) firmware = parsed.firmwareVersion
                        hasTelemetry = true
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: `in`.enterweb.slinger.core.network.tls.UntrustedCertificateException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                `in`.enterweb.slinger.core.security.logging.SlingerLogger.w(
                    "PULSE", "MIKROTIK", "fetchHealth failed on $host:$port: ${e.message}", "HTTPS"
                )
            }
        }

        if (!hasTelemetry) {
            throw lastError ?: IllegalStateException("No credentials or SNMP telemetry reachable on MikroTik $host:$port")
        }

        FirewallHealthTelemetry(
            cpuPercent = cpu,
            memoryPercent = mem,
            diskPercent = disk,
            activeConnections = sessions,
            haRole = HaClusterRole.STANDALONE,
            uptimeSeconds = uptime,
            model = model,
            firmwareVersion = firmware,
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
        val (user, pass) = parseApiCredentials(authSecret)
        val targetPort = if (port == 8728) 443 else port
        val client = secureClientFactory.createPinnedHttpClient(host, targetPort)
        val req = Request.Builder()
            .url("https://$host:$targetPort/rest/interface")
            .addHeader("Authorization", Credentials.basic(user, pass))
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
        if (authSecret.isNullOrBlank()) return@withContext emptyList()
        val (user, pass) = parseApiCredentials(authSecret)
        val targetPort = if (port == 8728) 443 else port
        val client = secureClientFactory.createPinnedHttpClient(host, targetPort)
        val req = Request.Builder()
            .url("https://$host:$targetPort/rest/ip/ipsec/active-peers")
            .addHeader("Authorization", Credentials.basic(user, pass))
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext emptyList()
            val body = resp.body?.string().orEmpty()
            return@withContext parseIpsecPeersJson(body)
        }
    }

    override suspend fun fetchRules(
        host: String,
        port: Int,
        authSecret: String?
    ): List<FirewallRule> = withContext(Dispatchers.IO) {
        if (authSecret.isNullOrBlank()) return@withContext emptyList()
        val (user, pass) = parseApiCredentials(authSecret)
        val targetPort = if (port == 8728) 443 else port
        val client = secureClientFactory.createPinnedHttpClient(host, targetPort)
        val req = Request.Builder()
            .url("https://$host:$targetPort/rest/ip/firewall/filter")
            .addHeader("Authorization", Credentials.basic(user, pass))
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext emptyList()
            val body = resp.body?.string().orEmpty()
            return@withContext parseRulesJson(body)
        }
    }

    override suspend fun fetchServices(
        host: String,
        port: Int,
        authSecret: String?
    ): List<FirewallServiceStatus> = withContext(Dispatchers.IO) {
        if (authSecret.isNullOrBlank()) return@withContext emptyList()
        val (user, pass) = parseApiCredentials(authSecret)
        val targetPort = if (port == 8728) 443 else port
        val client = secureClientFactory.createPinnedHttpClient(host, targetPort)
        val req = Request.Builder()
            .url("https://$host:$targetPort/rest/ip/service")
            .addHeader("Authorization", Credentials.basic(user, pass))
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext emptyList()
            val body = resp.body?.string().orEmpty()
            return@withContext parseServicesJson(body)
        }
    }

    override suspend fun toggleRule(
        host: String,
        port: Int,
        authSecret: String?,
        ruleId: String,
        enable: Boolean
    ): Boolean = withContext(Dispatchers.IO) {
        if (!authSecret.isNullOrBlank()) {
            val (user, pass) = parseApiCredentials(authSecret)
            try {
                val targetPort = if (port == 8728) 443 else port
                val client = secureClientFactory.createPinnedHttpClient(host, targetPort)
                val json = JSONObject().put("disabled", (!enable).toString())
                val req = Request.Builder()
                    .url("https://$host:$targetPort/rest/ip/firewall/filter/${SafeXmlUtils.encodeUrlComponent(ruleId)}")
                    .addHeader("Authorization", Credentials.basic(user, pass))
                    .patch(json.toString().toRequestBody("application/json".toMediaType()))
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
            }
        }
        false
    }

    override suspend fun restartService(
        host: String,
        port: Int,
        authSecret: String?,
        serviceId: String
    ): Boolean = withContext(Dispatchers.IO) {
        if (!authSecret.isNullOrBlank()) {
            val (user, pass) = parseApiCredentials(authSecret)
            try {
                val targetPort = if (port == 8728) 443 else port
                val client = secureClientFactory.createPinnedHttpClient(host, targetPort)
                val json = JSONObject().put("disabled", "false")
                val req = Request.Builder()
                    .url("https://$host:$targetPort/rest/ip/service/${SafeXmlUtils.encodeUrlComponent(serviceId)}")
                    .addHeader("Authorization", Credentials.basic(user, pass))
                    .patch(json.toString().toRequestBody("application/json".toMediaType()))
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
            }
        }
        false
    }

    override suspend fun exportConfigBackup(
        host: String,
        port: Int,
        authSecret: String?
    ): FirewallConfigBackup = withContext(Dispatchers.IO) {
        if (authSecret.isNullOrBlank()) {
            throw IllegalStateException("RouterOS credentials required to export configuration.")
        }
        val (user, pass) = parseApiCredentials(authSecret)
        val targetPort = if (port == 8728) 443 else port
        val client = secureClientFactory.createPinnedHttpClient(host, targetPort)
        val req = Request.Builder()
            .url("https://$host:$targetPort/rest/export")
            .addHeader("Authorization", Credentials.basic(user, pass))
            .post("{}".toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful || body.isBlank()) {
                throw IllegalStateException("MikroTik export failed (HTTP ${resp.code})")
            }
            return@withContext FirewallConfigBackup(
                vendor = FirewallVendor.MIKROTIK,
                filename = "MikroTik_RouterOS_${host}_${System.currentTimeMillis()}.rsc",
                content = body.toByteArray(Charsets.UTF_8)
            )
        }
    }

    fun parseResourceJson(jsonStr: String): FirewallHealthTelemetry {
        return try {
            val obj = FirewallHttpHelper.parseJsonArrayOrFirstSafely(jsonStr, vendor, "parseResourceJson")
                ?: return FirewallHealthTelemetry()
            val cpu = obj.optInt("cpu-load", 0)
            val freeMem = obj.optLong("free-memory", 0L)
            val totalMem = obj.optLong("total-memory", 0L)
            val memPercent = if (totalMem > 0) (((totalMem - freeMem) * 100) / totalMem).toInt().coerceIn(0, 100) else 0
            val freeHdd = obj.optLong("free-hdd-space", 0L)
            val totalHdd = obj.optLong("total-hdd-space", 0L)
            val diskPercent = if (totalHdd > 0) (((totalHdd - freeHdd) * 100) / totalHdd).toInt().coerceIn(0, 100) else 0
            val boardName = obj.optString("board-name", "MikroTik RouterBOARD")
            val version = obj.optString("version", "RouterOS v7")

            FirewallHealthTelemetry(
                cpuPercent = cpu,
                memoryPercent = memPercent,
                diskPercent = diskPercent,
                activeConnections = 0L,
                model = boardName,
                firmwareVersion = "RouterOS $version"
            )
        } catch (e: Exception) {
            FirewallHttpHelper.logParseWarning(vendor, "parseResourceJson", e)
            FirewallHealthTelemetry()
        }
    }

    fun parseInterfacesJson(jsonStr: String): List<FirewallInterfaceStats> {
        val list = mutableListOf<FirewallInterfaceStats>()
        try {
            val arr = JSONArray(jsonStr)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val name = obj.optString("name", "ether$i")
                val type = obj.optString("type", "ether")
                val running = obj.optBoolean("running", true)
                val mac = obj.optString("mac-address", "")
                val rx = obj.optLong("rx-byte", 0L)
                val tx = obj.optLong("tx-byte", 0L)
                val rxErr = obj.optLong("rx-error", 0L)
                val txErr = obj.optLong("tx-error", 0L)
                val rxDrop = obj.optLong("rx-drop", 0L)
                val txDrop = obj.optLong("tx-drop", 0L)

                list.add(
                    FirewallInterfaceStats(
                        name = name,
                        type = when {
                            name.contains("wan", true) || name.contains("sfp", true) -> "WAN"
                            name.contains("vlan", true) -> "VLAN"
                            name.contains("bridge", true) -> "LAN"
                            else -> "PHYSICAL"
                        },
                        isUp = running,
                        speedMbps = 1000L,
                        macAddress = mac,
                        rxBytes = rx,
                        txBytes = tx,
                        rxErrors = rxErr,
                        txErrors = txErr,
                        rxDrops = rxDrop,
                        txDrops = txDrop
                    )
                )
            }
        } catch (_: Exception) {}
        return list
    }

    fun parseRulesJson(jsonStr: String): List<FirewallRule> {
        val list = mutableListOf<FirewallRule>()
        try {
            val arr = JSONArray(jsonStr)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val id = obj.optString(".id", (i + 1).toString()).removePrefix("*")
                val comment = obj.optString("comment", obj.optString("chain", "filter-$id"))
                val chain = obj.optString("chain", "forward")
                val action = obj.optString("action", "accept").uppercase()
                val proto = obj.optString("protocol", "ANY").uppercase()
                val portStr = obj.optString("dst-port", "0-65535")
                val src = obj.optString("src-address", "0.0.0.0/0")
                val dst = obj.optString("dst-address", "0.0.0.0/0")
                val disabled = obj.optBoolean("disabled", false)
                val bytes = obj.optLong("bytes", 0L)

                val portRange = parsePortRange(portStr)
                val mappedAction = if (action == "ACCEPT") "PERMIT" else "DENY"

                list.add(
                    FirewallRule(
                        ruleId = id,
                        name = comment,
                        sourceZone = chain,
                        destZone = "target",
                        sourceCidr = src,
                        destCidr = dst,
                        protocol = proto,
                        destPortRange = portRange,
                        action = mappedAction,
                        hitCount = bytes,
                        lastHitEpochMs = System.currentTimeMillis(),
                        isEnabled = !disabled
                    )
                )
            }
        } catch (_: Exception) {}
        return list
    }

    fun parseServicesJson(jsonStr: String): List<FirewallServiceStatus> {
        val list = mutableListOf<FirewallServiceStatus>()
        try {
            val arr = JSONArray(jsonStr)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val id = obj.optString(".id", i.toString()).removePrefix("*")
                val name = obj.optString("name", "service-$id")
                val port = obj.optInt("port", 0)
                val disabled = obj.optBoolean("disabled", false)

                list.add(
                    FirewallServiceStatus(
                        serviceId = id,
                        name = "$name (Port $port)",
                        description = "RouterOS $name daemon",
                        isRunning = !disabled
                    )
                )
            }
        } catch (_: Exception) {}
        return list
    }

    fun parseIpsecPeersJson(jsonStr: String): List<FirewallVpnTunnel> {
        val list = mutableListOf<FirewallVpnTunnel>()
        try {
            val arr = JSONArray(jsonStr)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val id = obj.optString(".id", i.toString()).removePrefix("*")
                val remote = obj.optString("remote-address", "0.0.0.0")
                val state = obj.optString("state", "established")
                val rx = obj.optLong("rx-bytes", 0L)
                val tx = obj.optLong("tx-bytes", 0L)

                list.add(
                    FirewallVpnTunnel(
                        tunnelId = "MIKROTIK_IPSEC_$id",
                        name = "IPsec Peer $remote",
                        type = "IPSEC_S2S",
                        status = if (state.equals("established", true)) "UP" else "DOWN",
                        remotePeer = remote,
                        rxBytes = rx,
                        txBytes = tx
                    )
                )
            }
        } catch (_: Exception) {}
        return list
    }

    private fun parsePortRange(str: String): IntRange {
        return try {
            if (str.contains("-")) {
                val parts = str.split("-")
                (parts[0].toInt()..parts[1].toInt())
            } else {
                val p = str.toInt()
                (p..p)
            }
        } catch (_: Exception) {
            0..65535
        }
    }

    private fun parseApiCredentials(secret: String): Pair<String, String> {
        val parts = secret.split(":", limit = 2)
        return if (parts.size == 2) parts[0] to parts[1] else secret to ""
    }
}
