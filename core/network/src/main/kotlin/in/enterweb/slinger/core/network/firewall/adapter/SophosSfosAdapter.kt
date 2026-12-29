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
import okhttp3.FormBody
import okhttp3.Request
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SophosSfosAdapter @Inject constructor(
    private val secureClientFactory: SecureClientFactory,
    private val snmpClientEngine: SnmpClientEngine
) : FirewallVendorAdapter {

    override val vendor: FirewallVendor = FirewallVendor.SOPHOS_SFOS

    override suspend fun fetchHealth(
        host: String,
        port: Int,
        authSecret: String?,
        snmpCommunity: String?
    ): FirewallHealthTelemetry = withContext(Dispatchers.IO) {
        var cpu = 0
        var memory = 0
        var disk = 0
        var sessions = 0L
        var model = "Sophos SFOS"
        var firmware = ""
        var serial = ""
        var uptime = 0L
        var hasTelemetry = false
        var lastError: Exception? = null

        // Try SNMP SFOS MIB if community is provided
        if (!snmpCommunity.isNullOrBlank()) {
            try {
                val oids = listOf(
                    "1.3.6.1.4.1.2604.1.1.1.0", // sfosCpuPercent
                    "1.3.6.1.4.1.2604.1.1.2.0", // sfosMemoryPercent
                    "1.3.6.1.4.1.2604.1.1.3.0", // sfosDiskPercent
                    "1.3.6.1.4.1.2604.1.1.4.0", // sfosActiveLiveUsers
                    "1.3.6.1.2.1.1.3.0"         // sysUpTime
                )
                val creds = SnmpCredentials(community = snmpCommunity)
                val res = snmpClientEngine.get(host, 161, oids, creds)
                if (res.isNotEmpty()) {
                    res["1.3.6.1.4.1.2604.1.1.1.0"]?.toIntOrNull()?.let { cpu = it; hasTelemetry = true }
                    res["1.3.6.1.4.1.2604.1.1.2.0"]?.toIntOrNull()?.let { memory = it; hasTelemetry = true }
                    res["1.3.6.1.4.1.2604.1.1.3.0"]?.toIntOrNull()?.let { disk = it; hasTelemetry = true }
                    res["1.3.6.1.4.1.2604.1.1.4.0"]?.toLongOrNull()?.let { sessions = it; hasTelemetry = true }
                    res["1.3.6.1.2.1.1.3.0"]?.toLongOrNull()?.let { uptime = it / 100; hasTelemetry = true }
                }
            } catch (e: Exception) {
                lastError = e
            }
        }

        // Try SFOS XML API
        if (!authSecret.isNullOrBlank()) {
            val (user, pass) = parseCredentials(authSecret)
            val xmlReq = buildRequestXml(user, pass, "<Get><SystemInfo/><Interface/></Get>")
            try {
                val client = secureClientFactory.createPinnedHttpClient(host, port)
                val formBody = FormBody.Builder().add("reqxml", xmlReq).build()
                val request = Request.Builder()
                    .url("https://$host:$port/webconsole/APIController")
                    .post(formBody)
                    .build()
                client.newCall(request).execute().use { resp ->
                    val xml = FirewallHttpHelper.validateResponse(resp, vendor, host, "fetchHealth")
                    if (xml.contains("<Response")) {
                        val parsed = parseSystemInfoXml(xml)
                        if (parsed.model.isNotBlank()) model = parsed.model
                        if (parsed.firmware.isNotBlank()) firmware = parsed.firmware
                        if (parsed.serial.isNotBlank()) serial = parsed.serial
                        if (parsed.uptime > 0) uptime = parsed.uptime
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
                    "PULSE", "SOPHOS_SFOS", "fetchHealth failed on $host:$port: ${e.message}", "HTTPS"
                )
            }
        }

        if (!hasTelemetry) {
            throw lastError ?: IllegalStateException("No credentials/SNMP telemetry reachable on Sophos SFOS $host:$port")
        }

        FirewallHealthTelemetry(
            cpuPercent = cpu,
            memoryPercent = memory,
            diskPercent = disk,
            activeConnections = sessions,
            haRole = HaClusterRole.STANDALONE,
            uptimeSeconds = uptime,
            model = model,
            firmwareVersion = firmware.ifBlank { "SFOS" },
            serialNumber = serial,
            cpuHistory = listOf(cpu),
            memoryHistory = listOf(memory),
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
        val (user, pass) = parseCredentials(authSecret)
        val xmlReq = buildRequestXml(user, pass, "<Get><Interface/></Get>")
        val client = secureClientFactory.createPinnedHttpClient(host, port)
        val formBody = FormBody.Builder().add("reqxml", xmlReq).build()
        val request = Request.Builder()
            .url("https://$host:$port/webconsole/APIController")
            .post(formBody)
            .build()
        client.newCall(request).execute().use { resp ->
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
        emptyList()
    }

    override suspend fun fetchRules(
        host: String,
        port: Int,
        authSecret: String?
    ): List<FirewallRule> = withContext(Dispatchers.IO) {
        if (authSecret.isNullOrBlank()) return@withContext emptyList()
        val (user, pass) = parseCredentials(authSecret)
        val xmlReq = buildRequestXml(user, pass, "<Get><FirewallRule/></Get>")
        val client = secureClientFactory.createPinnedHttpClient(host, port)
        val formBody = FormBody.Builder().add("reqxml", xmlReq).build()
        val request = Request.Builder()
            .url("https://$host:$port/webconsole/APIController")
            .post(formBody)
            .build()
        client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext emptyList()
            val xml = resp.body?.string().orEmpty()
            return@withContext parseFirewallRulesXml(xml)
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
            val (user, pass) = parseCredentials(authSecret)
            val status = if (enable) "Enable" else "Disable"
            val safeRuleId = SafeXmlUtils.escapeXml(ruleId)
            val updatePayload = """
                <Set operation="update">
                    <FirewallRule>
                        <Name>$safeRuleId</Name>
                        <Status>$status</Status>
                    </FirewallRule>
                </Set>
            """.trimIndent()
            val xmlReq = buildRequestXml(user, pass, updatePayload)
            try {
                val client = secureClientFactory.createPinnedHttpClient(host, port)
                val formBody = FormBody.Builder().add("reqxml", xmlReq).build()
                val request = Request.Builder()
                    .url("https://$host:$port/webconsole/APIController")
                    .post(formBody)
                    .build()
                client.newCall(request).execute().use { resp ->
                    return@withContext resp.isSuccessful && (resp.body?.string()?.contains("200") == true)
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
            val (user, pass) = parseCredentials(authSecret)
            val safeServiceId = SafeXmlUtils.escapeXml(serviceId)
            val updatePayload = """
                <Set operation="update">
                    <Service>
                        <Name>$safeServiceId</Name>
                        <Action>Restart</Action>
                    </Service>
                </Set>
            """.trimIndent()
            val xmlReq = buildRequestXml(user, pass, updatePayload)
            try {
                val client = secureClientFactory.createPinnedHttpClient(host, port)
                val formBody = FormBody.Builder().add("reqxml", xmlReq).build()
                val request = Request.Builder()
                    .url("https://$host:$port/webconsole/APIController")
                    .post(formBody)
                    .build()
                client.newCall(request).execute().use { resp ->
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
            throw IllegalStateException("API credentials required to export Sophos SFOS configuration.")
        }
        val (user, pass) = parseCredentials(authSecret)
        val xmlReq = buildRequestXml(user, pass, "<Get><Configuration/></Get>")
        val client = secureClientFactory.createPinnedHttpClient(host, port)
        val formBody = FormBody.Builder().add("reqxml", xmlReq).build()
        val request = Request.Builder()
            .url("https://$host:$port/webconsole/APIController")
            .post(formBody)
            .build()
        client.newCall(request).execute().use { resp ->
            val xml = FirewallHttpHelper.validateResponse(resp, vendor, host, "exportConfigBackup")
            if (xml.isBlank()) {
                throw IllegalStateException("Sophos SFOS backup export returned empty payload from $host:$port")
            }
            return@withContext FirewallConfigBackup(
                vendor = FirewallVendor.SOPHOS_SFOS,
                filename = "Sophos_SFOS_backup_${host}_${System.currentTimeMillis()}.xml",
                content = xml.toByteArray(Charsets.UTF_8)
            )
        }
    }

    fun buildRequestXml(username: String, pass: String, innerBody: String): String {
        return """
            <Request APIVersion="1900.1">
                <Login>
                    <Username>${SafeXmlUtils.escapeXml(username)}</Username>
                    <Password>${SafeXmlUtils.escapeXml(pass)}</Password>
                </Login>
                $innerBody
            </Request>
        """.trimIndent()
    }

    fun parseSystemInfoXml(xml: String): SophosSysInfo {
        var model = ""
        var firmware = ""
        var serial = ""
        var uptime = 0L
        try {
            val dbf = SafeXmlUtils.createHardenedDocumentBuilderFactory()
            val db = dbf.newDocumentBuilder()
            val doc = db.parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))
            val root = doc.documentElement

            val nodes = root.getElementsByTagName("SystemInfo")
            if (nodes.length > 0) {
                val elem = nodes.item(0) as Element
                model = getTagValue("Model", elem)
                firmware = getTagValue("ApplianceVersion", elem)
                serial = getTagValue("SerialNumber", elem)
                uptime = getTagValue("Uptime", elem).toLongOrNull() ?: 0L
            }
        } catch (e: Exception) {
            FirewallHttpHelper.logParseWarning(vendor, "parseSystemInfoXml", e)
        }
        return SophosSysInfo(model, firmware, serial, uptime)
    }

    fun parseInterfacesXml(xml: String): List<FirewallInterfaceStats> {
        val list = mutableListOf<FirewallInterfaceStats>()
        try {
            val dbf = SafeXmlUtils.createHardenedDocumentBuilderFactory()
            val db = dbf.newDocumentBuilder()
            val doc = db.parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))
            val nodes = doc.getElementsByTagName("Interface")
            for (i in 0 until nodes.length) {
                val node = nodes.item(i)
                if (node.nodeType == Node.ELEMENT_NODE) {
                    val elem = node as Element
                    val name = getTagValue("Name", elem)
                    val status = getTagValue("Status", elem)
                    val ip = getTagValue("IPAddress", elem)
                    val mac = getTagValue("MACAddress", elem)
                    val speed = getTagValue("Speed", elem).toLongOrNull() ?: 0L
                    val rx = getTagValue("RxBytes", elem).toLongOrNull() ?: 0L
                    val tx = getTagValue("TxBytes", elem).toLongOrNull() ?: 0L
                    val isUp = status.equals("Connected", ignoreCase = true) || status.equals("Up", ignoreCase = true)
                    if (name.isNotBlank()) {
                        list.add(
                            FirewallInterfaceStats(
                                name = name,
                                type = if (name.contains("WAN", true)) "WAN" else "LAN",
                                isUp = isUp,
                                speedMbps = speed,
                                macAddress = mac.ifBlank { null },
                                ipv4Cidr = ip.ifBlank { null },
                                rxBytes = rx,
                                txBytes = tx
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {}
        return list
    }

    fun parseFirewallRulesXml(xml: String): List<FirewallRule> {
        val list = mutableListOf<FirewallRule>()
        try {
            val dbf = SafeXmlUtils.createHardenedDocumentBuilderFactory()
            val db = dbf.newDocumentBuilder()
            val doc = db.parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))
            val nodes = doc.getElementsByTagName("FirewallRule")
            for (i in 0 until nodes.length) {
                val node = nodes.item(i)
                if (node.nodeType == Node.ELEMENT_NODE) {
                    val elem = node as Element
                    val name = getTagValue("Name", elem)
                    val status = getTagValue("Status", elem)
                    val action = getTagValue("Action", elem).ifBlank { "PERMIT" }
                    val hitCount = getTagValue("HitCount", elem).toLongOrNull() ?: 0L
                    val isEnabled = status.equals("Enable", ignoreCase = true) || status.equals("Enabled", ignoreCase = true)
                    if (name.isNotBlank()) {
                        list.add(
                            FirewallRule(
                                ruleId = name,
                                name = name,
                                action = action,
                                hitCount = hitCount,
                                isEnabled = isEnabled
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {}
        return list
    }

    private fun getTagValue(tag: String, element: Element): String {
        val list = element.getElementsByTagName(tag)
        if (list.length > 0) {
            return list.item(0).textContent.trim()
        }
        return ""
    }

    private fun parseCredentials(secret: String): Pair<String, String> {
        val parts = secret.split(":", limit = 2)
        return if (parts.size == 2) parts[0] to parts[1] else "admin" to secret
    }

    data class SophosSysInfo(
        val model: String,
        val firmware: String,
        val serial: String,
        val uptime: Long
    )
}
