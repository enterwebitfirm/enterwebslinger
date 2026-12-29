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
import okhttp3.Request
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PaloAltoPanOsAdapter @Inject constructor(
    private val secureClientFactory: SecureClientFactory
) : FirewallVendorAdapter {

    override val vendor: FirewallVendor = FirewallVendor.PALO_ALTO_PANOS

    override suspend fun fetchHealth(
        host: String,
        port: Int,
        authSecret: String?,
        snmpCommunity: String?
    ): FirewallHealthTelemetry = withContext(Dispatchers.IO) {
        if (authSecret.isNullOrBlank()) {
            throw IllegalStateException("PAN-OS API key required to poll $host:$port")
        }

        var sessions = 0L
        var model = "Palo Alto PAN-OS"
        var firmware = "PAN-OS"
        var serial = ""
        var uptime = 0L

        val client = secureClientFactory.createPinnedHttpClient(host, port)
        val infoReq = Request.Builder()
            .url("https://$host:$port/api/?type=op&cmd=<show><system><info></info></system></show>")
            .addHeader("X-PAN-KEY", authSecret)
            .get()
            .build()
        client.newCall(infoReq).execute().use { resp ->
            val xml = FirewallHttpHelper.validateResponse(resp, vendor, host, "fetchHealth")
            val parsed = parsePanSystemInfo(xml)
            if (parsed.model.isNotBlank()) model = parsed.model
            if (parsed.swVersion.isNotBlank()) firmware = "PAN-OS " + parsed.swVersion
            if (parsed.serial.isNotBlank()) serial = parsed.serial
            if (parsed.uptimeSeconds > 0) uptime = parsed.uptimeSeconds
        }

        val sessReq = Request.Builder()
            .url("https://$host:$port/api/?type=op&cmd=<show><session><info></info></session></show>")
            .addHeader("X-PAN-KEY", authSecret)
            .get()
            .build()
        client.newCall(sessReq).execute().use { resp ->
            if (resp.isSuccessful) {
                val xml = resp.body?.string().orEmpty()
                val count = parsePanSessionCount(xml)
                if (count > 0) sessions = count
            }
        }

        FirewallHealthTelemetry(
            activeConnections = sessions,
            haRole = HaClusterRole.STANDALONE,
            uptimeSeconds = uptime,
            model = model,
            firmwareVersion = firmware,
            serialNumber = serial,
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
            .url("https://$host:$port/api/?type=op&cmd=<show><interface>all</interface></show>")
            .addHeader("X-PAN-KEY", authSecret)
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext emptyList()
            val xml = resp.body?.string().orEmpty()
            return@withContext parsePanInterfaces(xml)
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
        try {
            val client = secureClientFactory.createPinnedHttpClient(host, port)
            val disabledVal = if (enable) "no" else "yes"
            val safeRuleId = SafeXmlUtils.escapeXml(ruleId)
            val cmd = "<set><security><rules><entry name=\"$safeRuleId\"><disabled>$disabledVal</disabled></entry></rules></security></set>"
            val encodedCmd = SafeXmlUtils.encodeUrlComponent(cmd)
            val req = Request.Builder()
                .url("https://$host:$port/api/?type=op&cmd=$encodedCmd")
                .addHeader("X-PAN-KEY", authSecret)
                .get()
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
            throw IllegalStateException("PAN-OS API key required to export configuration.")
        }
        val client = secureClientFactory.createPinnedHttpClient(host, port)
        val req = Request.Builder()
            .url("https://$host:$port/api/?type=export&category=configuration")
            .addHeader("X-PAN-KEY", authSecret)
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            val bytes = resp.body?.bytes()
            if (!resp.isSuccessful || bytes == null || bytes.isEmpty()) {
                throw IllegalStateException("PAN-OS backup export failed (HTTP ${resp.code})")
            }
            return@withContext FirewallConfigBackup(
                vendor = FirewallVendor.PALO_ALTO_PANOS,
                filename = "PAN_OS_running_config_${host}_${System.currentTimeMillis()}.xml",
                content = bytes
            )
        }
    }

    fun parsePanSystemInfo(xml: String): PanSysInfo {
        var model = ""
        var sw = ""
        var serial = ""
        var uptimeSec = 0L
        try {
            val dbf = SafeXmlUtils.createHardenedDocumentBuilderFactory()
            val db = dbf.newDocumentBuilder()
            val doc = db.parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))
            model = getTagValue("model", doc.documentElement)
            sw = getTagValue("sw-version", doc.documentElement)
            serial = getTagValue("serial", doc.documentElement)
            val upStr = getTagValue("uptime", doc.documentElement)
            if (upStr.contains("days")) {
                val days = upStr.substringBefore("days").trim().toLongOrNull() ?: 0L
                uptimeSec = days * 86400L
            }
        } catch (e: Exception) {
            FirewallHttpHelper.logParseWarning(vendor, "parsePanSystemInfo", e)
        }
        return PanSysInfo(model, sw, serial, uptimeSec)
    }

    fun parsePanSessionCount(xml: String): Long {
        try {
            val dbf = SafeXmlUtils.createHardenedDocumentBuilderFactory()
            val db = dbf.newDocumentBuilder()
            val doc = db.parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))
            val numActive = getTagValue("num-active", doc.documentElement)
            return numActive.toLongOrNull() ?: 0L
        } catch (_: Exception) {
            return 0L
        }
    }

    fun parsePanInterfaces(xml: String): List<FirewallInterfaceStats> {
        val list = mutableListOf<FirewallInterfaceStats>()
        try {
            val dbf = SafeXmlUtils.createHardenedDocumentBuilderFactory()
            val db = dbf.newDocumentBuilder()
            val doc = db.parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))
            val entries = doc.getElementsByTagName("entry")
            for (i in 0 until entries.length) {
                val node = entries.item(i)
                if (node.nodeType == Node.ELEMENT_NODE) {
                    val elem = node as Element
                    val name = elem.getAttribute("name")
                    val state = getTagValue("state", elem)
                    val ip = getTagValue("ip", elem)
                    val mac = getTagValue("mac", elem)
                    val speed = getTagValue("speed", elem).toLongOrNull() ?: 0L
                    if (name.isNotBlank()) {
                        list.add(
                            FirewallInterfaceStats(
                                name = name,
                                type = if (name.contains("untrust", true)) "WAN" else "LAN",
                                isUp = state.equals("up", true),
                                speedMbps = speed,
                                macAddress = mac.ifBlank { null },
                                ipv4Cidr = ip.ifBlank { null }
                            )
                        )
                    }
                }
            }
        } catch (e: Exception) {
            FirewallHttpHelper.logParseWarning(vendor, "parsePanInterfaces", e)
        }
        return list
    }

    private fun getTagValue(tag: String, element: Element): String {
        val list = element.getElementsByTagName(tag)
        if (list.length > 0) {
            return list.item(0).textContent.trim()
        }
        return ""
    }

    data class PanSysInfo(
        val model: String,
        val swVersion: String,
        val serial: String,
        val uptimeSeconds: Long
    )
}
