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
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class JuniperSrxAdapter @Inject constructor(
    private val secureClientFactory: SecureClientFactory,
    private val snmpClientEngine: SnmpClientEngine
) : FirewallVendorAdapter {

    override val vendor: FirewallVendor = FirewallVendor.JUNIPER_SRX

    override suspend fun fetchHealth(
        host: String,
        port: Int,
        authSecret: String?,
        snmpCommunity: String?
    ): FirewallHealthTelemetry = withContext(Dispatchers.IO) {
        var cpu = 0
        var mem = 0
        var model = "Juniper SRX"
        var firmware = "Junos OS"
        var uptime = 0L
        var hasTelemetry = false
        var lastError: Exception? = null

        // 1. Try SNMP MIB if community is provided
        if (!snmpCommunity.isNullOrBlank()) {
            try {
                val oids = listOf(
                    "1.3.6.1.4.1.2636.3.1.13.1.8.9.1.0.0", // jnxOperatingCPU
                    "1.3.6.1.4.1.2636.3.1.13.1.11.9.1.0.0", // jnxOperatingBuffer (Memory)
                    "1.3.6.1.2.1.1.3.0"                     // sysUpTime
                )
                val creds = SnmpCredentials(community = snmpCommunity)
                val res = snmpClientEngine.get(host, 161, oids, creds)
                if (res.isNotEmpty()) {
                    res["1.3.6.1.4.1.2636.3.1.13.1.8.9.1.0.0"]?.toIntOrNull()?.let { cpu = it; hasTelemetry = true }
                    res["1.3.6.1.4.1.2636.3.1.13.1.11.9.1.0.0"]?.toIntOrNull()?.let { mem = it; hasTelemetry = true }
                    res["1.3.6.1.2.1.1.3.0"]?.toLongOrNull()?.let { uptime = it / 100; hasTelemetry = true }
                }
            } catch (e: Exception) {
                lastError = e
            }
        }

        // 2. Try Junos REST / XML RPC (port 443 / 80)
        if (!authSecret.isNullOrBlank()) {
            val (user, pass) = parseApiCredentials(authSecret)
            try {
                val client = secureClientFactory.createPinnedHttpClient(host, port)
                val req = Request.Builder()
                    .url("https://$host:$port/rpc/get-route-engine-information")
                    .addHeader("Authorization", Credentials.basic(user, pass))
                    .addHeader("Accept", "application/xml")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    val xml = FirewallHttpHelper.validateResponse(resp, vendor, host, "fetchHealth")
                    if (xml.isNotBlank()) {
                        val parsed = parseRouteEngineXml(xml)
                        if (parsed.cpuPercent > 0) cpu = parsed.cpuPercent
                        if (parsed.memoryPercent > 0) mem = parsed.memoryPercent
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
                    "PULSE", "JUNIPER_SRX", "fetchHealth failed on $host:$port: ${e.message}", "HTTPS"
                )
            }
        }

        if (!hasTelemetry) {
            throw lastError ?: IllegalStateException("No credentials or SNMP telemetry reachable on Juniper SRX $host:$port")
        }

        FirewallHealthTelemetry(
            cpuPercent = cpu,
            memoryPercent = mem,
            haRole = HaClusterRole.STANDALONE,
            uptimeSeconds = uptime,
            model = model,
            firmwareVersion = firmware,
            cpuHistory = listOf(cpu),
            memoryHistory = listOf(mem)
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
        val client = secureClientFactory.createPinnedHttpClient(host, port)
        val req = Request.Builder()
            .url("https://$host:$port/rpc/get-interface-information")
            .addHeader("Authorization", Credentials.basic(user, pass))
            .addHeader("Accept", "application/xml")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext emptyList()
            val xml = resp.body?.string().orEmpty()
            return@withContext parseInterfacesXml(xml)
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
        val client = secureClientFactory.createPinnedHttpClient(host, port)
        val req = Request.Builder()
            .url("https://$host:$port/rpc/get-security-ipsec-security-associations-information")
            .addHeader("Authorization", Credentials.basic(user, pass))
            .addHeader("Accept", "application/xml")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext emptyList()
            val xml = resp.body?.string().orEmpty()
            return@withContext parseIpsecXml(xml)
        }
    }

    override suspend fun fetchRules(
        host: String,
        port: Int,
        authSecret: String?
    ): List<FirewallRule> = withContext(Dispatchers.IO) {
        if (authSecret.isNullOrBlank()) return@withContext emptyList()
        val (user, pass) = parseApiCredentials(authSecret)
        val client = secureClientFactory.createPinnedHttpClient(host, port)
        val req = Request.Builder()
            .url("https://$host:$port/rpc/get-firewall-policies")
            .addHeader("Authorization", Credentials.basic(user, pass))
            .addHeader("Accept", "application/xml")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext emptyList()
            val xml = resp.body?.string().orEmpty()
            return@withContext parsePoliciesXml(xml)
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
        if (!authSecret.isNullOrBlank()) {
            val (user, pass) = parseApiCredentials(authSecret)
            try {
                val client = secureClientFactory.createPinnedHttpClient(host, port)
                val safeRuleId = SafeXmlUtils.escapeXml(ruleId)
                val cmdXml = if (enable) {
                    "<load-configuration action=\"activate\"><configuration><security><policies><policy><name>$safeRuleId</name></policy></policies></security></configuration></load-configuration>"
                } else {
                    "<load-configuration action=\"deactivate\"><configuration><security><policies><policy><name>$safeRuleId</name></policy></policies></security></configuration></load-configuration>"
                }
                val req = Request.Builder()
                    .url("https://$host:$port/rpc/load-configuration")
                    .addHeader("Authorization", Credentials.basic(user, pass))
                    .post(cmdXml.toRequestBody("application/xml".toMediaType()))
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
                val client = secureClientFactory.createPinnedHttpClient(host, port)
                val cmdXml = "<restart-process><process>${SafeXmlUtils.escapeXml(serviceId)}</process></restart-process>"
                val req = Request.Builder()
                    .url("https://$host:$port/rpc/restart-process")
                    .addHeader("Authorization", Credentials.basic(user, pass))
                    .post(cmdXml.toRequestBody("application/xml".toMediaType()))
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
            throw IllegalStateException("Junos credentials required to export configuration.")
        }
        val (user, pass) = parseApiCredentials(authSecret)
        val client = secureClientFactory.createPinnedHttpClient(host, port)
        val req = Request.Builder()
            .url("https://$host:$port/rpc/get-configuration")
            .addHeader("Authorization", Credentials.basic(user, pass))
            .addHeader("Accept", "application/xml")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            val xml = resp.body?.string().orEmpty()
            if (!resp.isSuccessful || xml.isBlank()) {
                throw IllegalStateException("Juniper SRX backup export failed (HTTP ${resp.code})")
            }
            return@withContext FirewallConfigBackup(
                vendor = FirewallVendor.JUNIPER_SRX,
                filename = "Juniper_SRX_${host}_${System.currentTimeMillis()}.xml",
                content = xml.toByteArray(Charsets.UTF_8)
            )
        }
    }

    fun parseRouteEngineXml(xml: String): FirewallHealthTelemetry {
        return try {
            val factory = SafeXmlUtils.createHardenedDocumentBuilderFactory()
            val builder = factory.newDocumentBuilder()
            val doc = builder.parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))
            doc.documentElement.normalize()

            val cpu = doc.getElementsByTagName("cpu-idle").item(0)?.textContent?.trim()?.toIntOrNull()?.let { 100 - it } ?: 0
            val mem = doc.getElementsByTagName("memory-buffer-utilization").item(0)?.textContent?.trim()?.toIntOrNull() ?: 0
            val uptime = doc.getElementsByTagName("up-time").item(0)?.textContent?.trim()?.toLongOrNull() ?: 0L
            val model = doc.getElementsByTagName("model").item(0)?.textContent?.trim() ?: "Juniper SRX"

            FirewallHealthTelemetry(
                cpuPercent = cpu.coerceIn(0, 100),
                memoryPercent = mem.coerceIn(0, 100),
                diskPercent = 0,
                uptimeSeconds = uptime,
                model = model,
                firmwareVersion = "Junos OS"
            )
        } catch (_: Exception) {
            FirewallHealthTelemetry()
        }
    }

    fun parseInterfacesXml(xml: String): List<FirewallInterfaceStats> {
        val list = mutableListOf<FirewallInterfaceStats>()
        try {
            val factory = SafeXmlUtils.createHardenedDocumentBuilderFactory()
            val builder = factory.newDocumentBuilder()
            val doc = builder.parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))
            val entries = doc.getElementsByTagName("physical-interface")

            for (i in 0 until entries.length) {
                val node = entries.item(i)
                if (node.nodeType == Node.ELEMENT_NODE) {
                    val elem = node as Element
                    val name = elem.getElementsByTagName("name").item(0)?.textContent?.trim() ?: "ge-0/0/$i"
                    val oper = elem.getElementsByTagName("oper-status").item(0)?.textContent?.trim() ?: "unknown"
                    val speed = elem.getElementsByTagName("speed").item(0)?.textContent?.trim().orEmpty()
                    val speedMbps = speed.removeSuffix("mbps").toLongOrNull() ?: 0L
                    val inBytes = elem.getElementsByTagName("input-bytes").item(0)?.textContent?.trim()?.toLongOrNull() ?: 0L
                    val outBytes = elem.getElementsByTagName("output-bytes").item(0)?.textContent?.trim()?.toLongOrNull() ?: 0L

                    list.add(
                        FirewallInterfaceStats(
                            name = name,
                            type = if (name.startsWith("ge-0/0/0") || name.contains("wan", true)) "WAN" else "LAN",
                            isUp = oper.equals("up", ignoreCase = true),
                            speedMbps = speedMbps,
                            rxBytes = inBytes,
                            txBytes = outBytes
                        )
                    )
                }
            }
        } catch (_: Exception) {}
        return list
    }

    fun parseIpsecXml(xml: String): List<FirewallVpnTunnel> {
        val list = mutableListOf<FirewallVpnTunnel>()
        try {
            val factory = SafeXmlUtils.createHardenedDocumentBuilderFactory()
            val builder = factory.newDocumentBuilder()
            val doc = builder.parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))
            val entries = doc.getElementsByTagName("ipsec-security-associations-block")

            for (i in 0 until entries.length) {
                val node = entries.item(i)
                if (node.nodeType == Node.ELEMENT_NODE) {
                    val elem = node as Element
                    val remote = elem.getElementsByTagName("sa-remote-gateway").item(0)?.textContent?.trim() ?: "0.0.0.0"
                    val state = elem.getElementsByTagName("sa-status").item(0)?.textContent?.trim() ?: "down"

                    list.add(
                        FirewallVpnTunnel(
                            tunnelId = "JUNIPER_IPSEC_$i",
                            name = "SRX IPsec to $remote",
                            type = "IPSEC_S2S",
                            status = if (state.equals("up", true)) "UP" else "DOWN",
                            remotePeer = remote
                        )
                    )
                }
            }
        } catch (_: Exception) {}
        return list
    }

    fun parsePoliciesXml(xml: String): List<FirewallRule> {
        val list = mutableListOf<FirewallRule>()
        try {
            val factory = SafeXmlUtils.createHardenedDocumentBuilderFactory()
            val builder = factory.newDocumentBuilder()
            val doc = builder.parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))
            val entries = doc.getElementsByTagName("security-policy")

            for (i in 0 until entries.length) {
                val node = entries.item(i)
                if (node.nodeType == Node.ELEMENT_NODE) {
                    val elem = node as Element
                    val name = elem.getElementsByTagName("policy-name").item(0)?.textContent?.trim() ?: "policy_$i"
                    val action = elem.getElementsByTagName("policy-action").item(0)?.textContent?.trim()?.uppercase() ?: "UNKNOWN"
                    val fromZone = elem.getElementsByTagName("from-zone-name").item(0)?.textContent?.trim() ?: "trust"
                    val toZone = elem.getElementsByTagName("to-zone-name").item(0)?.textContent?.trim() ?: "untrust"

                    list.add(
                        FirewallRule(
                            ruleId = (i + 1).toString(),
                            name = name,
                            sourceZone = fromZone,
                            destZone = toZone,
                            sourceCidr = "0.0.0.0/0",
                            destCidr = "0.0.0.0/0",
                            protocol = "ANY",
                            destPortRange = 0..65535,
                            action = if (action.contains("PERMIT")) "PERMIT" else "DENY",
                            hitCount = 0L,
                            isEnabled = true
                        )
                    )
                }
            }
        } catch (_: Exception) {}
        return list
    }

    private fun parseApiCredentials(secret: String): Pair<String, String> {
        val parts = secret.split(":", limit = 2)
        return if (parts.size == 2) parts[0] to parts[1] else secret to ""
    }
}
