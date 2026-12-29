package `in`.enterweb.slinger.feature.aiops.engine

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import dagger.hilt.android.qualifiers.ApplicationContext
import `in`.enterweb.slinger.core.data.local.FirewallDeviceDao
import `in`.enterweb.slinger.core.data.local.HostProfileDao
import `in`.enterweb.slinger.core.data.local.IncidentCaseDao
import `in`.enterweb.slinger.core.data.local.SpeedTestDao
import `in`.enterweb.slinger.core.data.repository.LocalKbRetriever
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.Inet6Address
import javax.inject.Inject
import javax.inject.Singleton

data class RagContextSources(
    val activeNetwork: Boolean = true,
    val lanHosts: Boolean = true,
    val firewallFleet: Boolean = true,
    val recentDiagnostics: Boolean = true,
    val activeIncident: Boolean = true,
    val localKb: Boolean = true,
    val diagnosticLogs: Boolean = true
) {
    fun summaryLabel(lanCount: Int, firewallCount: Int): String {
        val active = mutableListOf<String>()
        if (activeNetwork) active.add("Active Net")
        if (lanHosts && lanCount > 0) active.add("$lanCount LAN Hosts")
        if (firewallFleet && firewallCount > 0) active.add("$firewallCount Fleet Nodes")
        if (recentDiagnostics) active.add("Diagnostics")
        if (activeIncident) active.add("Active Incident")
        if (localKb) active.add("CLI KB")
        if (diagnosticLogs) active.add("Logs")
        return if (active.isEmpty()) "RAG: Disabled" else "RAG: " + active.joinToString(" + ")
    }
}

@Singleton
class NetworkRagContextBuilder @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val hostProfileDao: HostProfileDao,
    private val firewallDeviceDao: FirewallDeviceDao,
    private val incidentCaseDao: IncidentCaseDao,
    private val speedTestDao: SpeedTestDao,
    private val localKbRetriever: LocalKbRetriever
) {

    @SuppressLint("MissingPermission")
    suspend fun buildRagContext(
        query: String,
        sources: RagContextSources = RagContextSources(),
        workspaceId: String = "default_workspace",
        pinnedIncidentId: String? = null,
        recentDiagnosticsSummary: String? = null,
        injectedLogLines: String? = null,
        maxCharBudget: Int = 10000
    ): String = withContext(Dispatchers.IO) {
        val sb = StringBuilder()
        sb.appendLine("### LIVE NETWORK TELEMETRY (RAG CONTEXT)")
        sb.appendLine("Workspace: $workspaceId | Generated: ${System.currentTimeMillis()}")
        sb.appendLine()

        // 1. Active Network Telemetry
        if (sources.activeNetwork) {
            sb.appendLine("#### 1. Active Interface & Connectivity")
            try {
                val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                val activeNet = cm?.activeNetwork
                val caps = cm?.getNetworkCapabilities(activeNet)
                val linkProps = cm?.getLinkProperties(activeNet)

                val transport = when {
                    caps == null -> "DISCONNECTED"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WIFI"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "CELLULAR"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ETHERNET"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
                    else -> "OTHER"
                }

                sb.appendLine("- Transport: $transport")
                if (linkProps != null) {
                    sb.appendLine("- Interface: ${linkProps.interfaceName ?: "Unknown"}")
                    val ipv4 = linkProps.linkAddresses.map { it.address }.filterIsInstance<Inet4Address>().map { it.hostAddress }
                    val ipv6 = linkProps.linkAddresses.map { it.address }.filterIsInstance<Inet6Address>().map { it.hostAddress }
                    if (ipv4.isNotEmpty()) sb.appendLine("- Local IPv4: ${ipv4.joinToString(", ")}")
                    if (ipv6.isNotEmpty()) sb.appendLine("- Local IPv6: ${ipv6.joinToString(", ")}")

                    val gateways = linkProps.routes.mapNotNull { it.gateway?.hostAddress }.filter { it.isNotBlank() && it != "0.0.0.0" }
                    if (gateways.isNotEmpty()) sb.appendLine("- Gateways: ${gateways.joinToString(", ")}")

                    val dns = linkProps.dnsServers.mapNotNull { it.hostAddress }
                    if (dns.isNotEmpty()) sb.appendLine("- DNS Servers: ${dns.joinToString(", ")}")
                }

                if (transport == "WIFI") {
                    try {
                        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                        @Suppress("DEPRECATION")
                        val info = wm?.connectionInfo
                        if (info != null && info.networkId != -1) {
                            val ssid = info.ssid.replace("\"", "")
                            val bssid = info.bssid ?: "Unknown"
                            val rssi = info.rssi
                            sb.appendLine("- WiFi: SSID='$ssid', BSSID=$bssid, RSSI=${rssi}dBm")
                        }
                    } catch (_: Exception) {}
                }

                val latestSpeed = speedTestDao.getLatestSpeedTestForWorkspace(workspaceId)
                    ?: speedTestDao.getLatestSpeedTest()
                if (latestSpeed != null) {
                    sb.appendLine("- Latest Speed/Bufferbloat: Down=${latestSpeed.downloadMbps}Mbps, Up=${latestSpeed.uploadMbps}Mbps, Latency=${latestSpeed.unloadedLatencyMs}ms (Loaded Delta: +${latestSpeed.deltaMs}ms), Grade=${latestSpeed.grade}, ISP=${latestSpeed.ispName ?: "Unknown"}")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                sb.appendLine("- Active Interface probe: ${e.message}")
            }
            sb.appendLine()
        }

        // 2. LAN Devices & Alerts
        if (sources.lanHosts) {
            sb.appendLine("#### 2. Discovered LAN Hosts & Devices")
            try {
                val allHosts = hostProfileDao.getHostProfilesListByWorkspace(workspaceId)
                val relevantHosts = if (query.isNotBlank()) {
                    // Check if specific IP or vendor is mentioned
                    val filtered = allHosts.filter { host ->
                        val v = host.vendor
                        val n = host.nickname
                        query.contains(host.ipAddress, ignoreCase = true) ||
                        (v != null && query.contains(v, ignoreCase = true)) ||
                        (n != null && query.contains(n, ignoreCase = true))
                    }
                    if (filtered.isNotEmpty()) filtered else allHosts.take(40)
                } else {
                    allHosts.take(40)
                }

                if (relevantHosts.isEmpty()) {
                    sb.appendLine("No LAN hosts registered in workspace '$workspaceId'.")
                } else {
                    sb.appendLine("Found ${relevantHosts.size} hosts (showing top ${relevantHosts.size}):")
                    for (h in relevantHosts) {
                        val favTag = if (h.isFavorite) " [FAVORITE]" else ""
                        val vendor = h.vendor?.take(25) ?: "Unknown Vendor"
                        val name = h.nickname?.let { " ($it)" } ?: ""
                        sb.appendLine("- ${h.ipAddress} | MAC: ${h.macAddress ?: "Unknown"} | $vendor$name$favTag")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                sb.appendLine("Error loading LAN hosts: ${e.message}")
            }
            sb.appendLine()
        }

        // 3. Firewall & Device Fleet Health
        if (sources.firewallFleet) {
            sb.appendLine("#### 3. Firewall & Infrastructure Device Fleet")
            try {
                val firewalls = firewallDeviceDao.getFirewallsListForWorkspace(workspaceId)
                if (firewalls.isEmpty()) {
                    sb.appendLine("No firewall appliances configured in workspace '$workspaceId'.")
                } else {
                    for (fw in firewalls) {
                        sb.appendLine("- [${fw.vendor}] ${fw.name} (${fw.host}:${fw.managementPort}) | Status: ${fw.lastStatus} | HA: ${fw.haState} | CPU: ${fw.cpuPercent}%, RAM: ${fw.memoryPercent}%, Sessions: ${fw.activeSessions} | Firmware: ${fw.modelFirmware.ifBlank { "N/A" }}")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                sb.appendLine("Error loading firewall fleet: ${e.message}")
            }
            sb.appendLine()
        }

        // 4. Recent Diagnostics
        if (sources.recentDiagnostics && !recentDiagnosticsSummary.isNullOrBlank()) {
            sb.appendLine("#### 4. Recent Diagnostic Probes")
            sb.appendLine(recentDiagnosticsSummary.trim())
            sb.appendLine()
        }

        // 5. Active Incident Case & Evidence
        if (sources.activeIncident && pinnedIncidentId != null) {
            sb.appendLine("#### 5. Active Incident Case Evidence")
            try {
                val incident = incidentCaseDao.getCaseById(pinnedIncidentId)
                if (incident != null) {
                    sb.appendLine("Incident: [${incident.severity}] ${incident.title} (Status: ${incident.status})")
                    if (incident.summaryNotes.isNotBlank()) {
                        sb.appendLine("Summary: ${incident.summaryNotes}")
                    }
                    val evidence = incidentCaseDao.getEvidenceForCase(pinnedIncidentId)
                    if (evidence.isNotEmpty()) {
                        sb.appendLine("Captured Evidence Items (${evidence.size}):")
                        for (ev in evidence.take(5)) {
                            sb.appendLine("- [${ev.sourceTool}] ${ev.title}: ${ev.structuredJsonOrText.take(120)}...")
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                sb.appendLine("Error loading incident case: ${e.message}")
            }
            sb.appendLine()
        }

        // 6. Local Vendor CLI & Runbook Knowledge Base
        if (sources.localKb && query.isNotBlank()) {
            sb.appendLine("#### 6. Relevant Vendor CLI Reference & Runbooks")
            try {
                val snippets = localKbRetriever.retrieveRelevantSnippets(query, maxCount = 5, workspaceId = workspaceId)
                if (snippets.isEmpty()) {
                    sb.appendLine("No specific vendor command templates matched query tokens.")
                } else {
                    for (snip in snippets) {
                        sb.appendLine("- [${snip.vendor} | ${snip.category}] ${snip.title}:")
                        sb.appendLine("  `${snip.content.replace("\n", " ; ")}`")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                sb.appendLine("Error retrieving CLI KB snippets: ${e.message}")
            }
            sb.appendLine()
        }

        // 7. Recent Redacted Diagnostic Logs (SlingerLogger ring buffer)
        if (sources.diagnosticLogs) {
            val rawLogs = injectedLogLines ?: `in`.enterweb.slinger.core.security.logging.SlingerLogger.getRecentForAiOps(limit = 40)
            if (rawLogs.isNotBlank()) {
                val safeLogs = `in`.enterweb.slinger.core.security.PiiRedactor.redact(rawLogs)
                val cappedLogs = if (safeLogs.length > 3_500) {
                    val tail = safeLogs.takeLast(3_500)
                    val firstNewline = tail.indexOf('\n')
                    if (firstNewline in 0 until tail.lastIndex) tail.substring(firstNewline + 1) else tail
                } else {
                    safeLogs
                }
                sb.appendLine("#### 7. Recent Diagnostic Logs (Redacted Ring Buffer)")
                sb.appendLine(cappedLogs)
                sb.appendLine()
            }
        }

        truncateToBudget(sb.toString(), maxCharBudget)
    }

    private fun truncateToBudget(content: String, budget: Int): String {
        if (content.length <= budget) return content
        val truncated = content.take(budget - 60)
        return truncated + "\n\n... [Live RAG Context truncated to adhere to token budget]"
    }
}
