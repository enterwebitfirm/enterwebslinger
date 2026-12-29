package `in`.enterweb.slinger.feature.aiops.engine

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import `in`.enterweb.slinger.core.data.local.FirewallDeviceDao
import `in`.enterweb.slinger.core.data.local.HostProfileDao
import `in`.enterweb.slinger.core.data.repository.OuiDatabaseRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.URL
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket

data class DiagnosticToolDefinition(
    val name: String,
    val description: String,
    val parameterHelp: String
)

data class ToolExecutionResult(
    val toolName: String,
    val input: String,
    val output: String,
    val isSuccess: Boolean,
    val durationMs: Long
)

@Singleton
class DiagnosticToolRegistry @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val hostProfileDao: HostProfileDao,
    private val firewallDeviceDao: FirewallDeviceDao,
    private val ouiDatabaseRepository: OuiDatabaseRepository
) {

    // Secondary parameterless constructor for unit testing
    constructor() : this(
        context = android.content.ContextWrapper(null),
        hostProfileDao = object : HostProfileDao {
            override fun getAllHostProfiles() = kotlinx.coroutines.flow.emptyFlow<List<`in`.enterweb.slinger.core.data.local.HostProfileEntity>>()
            override suspend fun getHostProfiles() = emptyList<`in`.enterweb.slinger.core.data.local.HostProfileEntity>()
            override fun getHostProfilesByWorkspace(workspaceId: String) = kotlinx.coroutines.flow.emptyFlow<List<`in`.enterweb.slinger.core.data.local.HostProfileEntity>>()
            override suspend fun getHostProfilesListByWorkspace(workspaceId: String) = emptyList<`in`.enterweb.slinger.core.data.local.HostProfileEntity>()
            override suspend fun insertOrUpdate(profile: `in`.enterweb.slinger.core.data.local.HostProfileEntity) {}
            override suspend fun deleteByIp(ipAddress: String) {}
            override suspend fun deleteByIpAndWorkspace(ipAddress: String, workspaceId: String) {}
            override suspend fun deleteByWorkspace(workspaceId: String) {}
            override suspend fun countByWorkspace(workspaceId: String) = 0
        },
        firewallDeviceDao = object : FirewallDeviceDao {
            override fun getFirewallsForWorkspace(workspaceId: String) = kotlinx.coroutines.flow.emptyFlow<List<`in`.enterweb.slinger.core.data.local.FirewallDeviceEntity>>()
            override suspend fun getFirewallsListForWorkspace(workspaceId: String) = emptyList<`in`.enterweb.slinger.core.data.local.FirewallDeviceEntity>()
            override fun getAllFirewalls() = kotlinx.coroutines.flow.emptyFlow<List<`in`.enterweb.slinger.core.data.local.FirewallDeviceEntity>>()
            override suspend fun getFirewallById(id: String) = null
            override suspend fun insertOrUpdate(device: `in`.enterweb.slinger.core.data.local.FirewallDeviceEntity) {}
            override suspend fun deleteById(id: String) {}
            override suspend fun deleteByWorkspace(workspaceId: String) {}
            override suspend fun countByWorkspace(workspaceId: String) = 0
        },
        ouiDatabaseRepository = OuiDatabaseRepository(null)
    )

    val availableTools: List<DiagnosticToolDefinition> = listOf(
        DiagnosticToolDefinition("get_live_network_status", "Enumerates local network interfaces, MTUs, MACs, default routes, and assigned IPs.", "none (leave blank)"),
        DiagnosticToolDefinition("get_lan_devices", "Queries discovered LAN hosts with IP, MAC, and vendor.", "filter (optional, e.g. Cisco or 192.168.1)"),
        DiagnosticToolDefinition("run_ping", "Checks IP/Host ICMP/TCP reachability, loss %, and round-trip latency.", "host (e.g. 10.0.10.1 or 8.8.8.8)"),
        DiagnosticToolDefinition("run_dns_lookup", "Resolves A and AAAA DNS records and measures lookup latency.", "domain (e.g. google.com or internal.corp)"),
        DiagnosticToolDefinition("run_port_scan", "Probes specific TCP port(s) for open/closed state and connection time.", "host:ports (e.g. 10.0.10.1:22,80,443)"),
        DiagnosticToolDefinition("run_tls_check", "Inspects remote TLS/SSL certificate chain, expiry, and cipher suite.", "host:port (e.g. cloudflare.com:443)"),
        DiagnosticToolDefinition("lookup_mac_vendor", "Decomposes MAC address, OUI vendor, and OS privacy randomization.", "mac (e.g. 70:3a:0e:9f:12:44)"),
        DiagnosticToolDefinition("get_firewall_fleet_health", "Queries multi-vendor firewall appliances for CPU, RAM, HA, and sessions.", "nameOrIp (optional, leave blank for all)"),
        // Backwards compatibility aliases
        DiagnosticToolDefinition("ping", "Legacy alias for run_ping", "host"),
        DiagnosticToolDefinition("dns", "Legacy alias for run_dns_lookup", "domain"),
        DiagnosticToolDefinition("tls", "Legacy alias for run_tls_check", "host:port"),
        DiagnosticToolDefinition("lan_scan", "Legacy alias for get_lan_devices", "filter"),
        DiagnosticToolDefinition("interfaces", "Legacy alias for get_live_network_status", "none"),
        DiagnosticToolDefinition("port_check", "Legacy alias for run_port_scan", "host:port"),
        DiagnosticToolDefinition("http_probe", "Tests HTTP/HTTPS endpoint reachability and status code", "url")
    )

    suspend fun executeTool(toolName: String, input: String): ToolExecutionResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        val cleanInput = input.trim()

        try {
            val output = when (toolName.lowercase()) {
                "get_live_network_status", "interfaces" -> executeInterfaces()
                "get_lan_devices", "lan_scan" -> executeLanDevices(cleanInput)
                "run_ping", "ping" -> executePing(cleanInput.ifBlank { "8.8.8.8" })
                "run_dns_lookup", "dns" -> executeDns(cleanInput.ifBlank { "google.com" })
                "run_port_scan", "port_check" -> executePortCheck(cleanInput.ifBlank { "8.8.8.8:53" })
                "run_tls_check", "tls" -> executeTls(cleanInput.ifBlank { "1.1.1.1:443" })
                "lookup_mac_vendor" -> executeMacLookup(cleanInput)
                "get_firewall_fleet_health" -> executeFirewallFleetHealth(cleanInput)
                "http_probe" -> executeHttpProbe(cleanInput.ifBlank { "https://1.1.1.1" })
                else -> "Unknown diagnostic tool '$toolName'. Supported: ${availableTools.joinToString { it.name }}"
            }
            val elapsed = System.currentTimeMillis() - start
            ToolExecutionResult(toolName, cleanInput, output, isSuccess = !output.contains("FAILED") && !output.contains("Error"), durationMs = elapsed)
        } catch (e: Exception) {
            val elapsed = System.currentTimeMillis() - start
            ToolExecutionResult(toolName, cleanInput, "Error executing $toolName: ${e.message}", isSuccess = false, durationMs = elapsed)
        }
    }

    private fun executePing(target: String): String {
        val host = target.replace(Regex("^https?://"), "").split("/").first().split(":").first()
        val start = System.currentTimeMillis()
        var reachable = false
        var latencyMs: Long = 1

        try {
            val addr = InetAddress.getByName(host)
            val isIcmp = addr.isReachable(600)
            latencyMs = (System.currentTimeMillis() - start).coerceAtLeast(1)
            if (isIcmp) {
                reachable = true
            } else {
                // Fallback TCP probe on common ports (443, 80, 53)
                val testPorts = listOf(443, 80, 53)
                for (p in testPorts) {
                    try {
                        Socket().use { s ->
                            s.connect(InetSocketAddress(addr, p), 300)
                            reachable = true
                            latencyMs = (System.currentTimeMillis() - start).coerceAtLeast(1)
                            return@use
                        }
                    } catch (_: Exception) {}
                    if (reachable) break
                }
            }
        } catch (e: Exception) {
            return "PING $host: FAILED to resolve host (${e.message})."
        }

        return if (reachable) {
            "PING $host: Host is UP. RTT = ${latencyMs}ms. Status: REACHABLE, Packet Loss: 0%."
        } else {
            "PING $host: Host unreachable after timeout (tried ICMP + TCP 443/80/53). Packet Loss: 100%."
        }
    }

    private fun executeDns(domain: String): String {
        val cleanDomain = domain.replace(Regex("^https?://"), "").split("/").first().split(":").first()
        val start = System.currentTimeMillis()
        val addresses = try {
            InetAddress.getAllByName(cleanDomain)
        } catch (e: Exception) {
            return "DNS Lookup for '$cleanDomain' FAILED: ${e.message}"
        }
        val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1)
        val ipList = addresses.joinToString(", ") { it.hostAddress ?: "" }
        return "DNS resolved '$cleanDomain' in ${elapsed}ms -> $ipList (${addresses.size} records found)."
    }

    private fun executeTls(target: String): String {
        val parts = target.replace(Regex("^https?://"), "").split("/").first().split(":")
        val host = parts[0]
        val port = if (parts.size > 1) parts[1].toIntOrNull() ?: 443 else 443

        val sslContext = SSLContext.getDefault()
        val socket = sslContext.socketFactory.createSocket() as SSLSocket

        return try {
            socket.soTimeout = 3000
            val params = socket.sslParameters
            params.endpointIdentificationAlgorithm = "HTTPS"
            socket.sslParameters = params
            socket.connect(InetSocketAddress(host, port), 2500)
            socket.startHandshake()
            val session = socket.session
            val peerCerts = session.peerCertificates
            val certInfo = if (peerCerts.isNotEmpty() && peerCerts[0] is X509Certificate) {
                val cert = peerCerts[0] as X509Certificate
                val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                val expires = sdf.format(cert.notAfter)
                val daysLeft = ((cert.notAfter.time - System.currentTimeMillis()) / (1000 * 60 * 60 * 24)).coerceAtLeast(0)
                "Subject: ${cert.subjectX500Principal.name.take(45)}..., Issuer: ${cert.issuerX500Principal.name.take(45)}..., Expiry: $expires ($daysLeft days remaining)"
            } else {
                "No X509 certificates extracted."
            }

            "TLS Handshake SUCCESS to $host:$port. Protocol: ${session.protocol}, Cipher: ${session.cipherSuite}. Cert: $certInfo"
        } catch (e: Exception) {
            "TLS Handshake FAILED to $host:$port: ${e.message}"
        } finally {
            try { socket.close() } catch (_: Exception) {}
        }
    }

    private suspend fun executeLanDevices(filter: String): String {
        val hosts = hostProfileDao.getHostProfiles()
        val filtered = if (filter.isNotBlank()) {
            hosts.filter {
                it.ipAddress.contains(filter, ignoreCase = true) ||
                (it.vendor?.contains(filter, ignoreCase = true) == true) ||
                (it.nickname?.contains(filter, ignoreCase = true) == true)
            }
        } else {
            hosts
        }

        if (filtered.isEmpty()) {
            return "No LAN devices matched filter '$filter'. (Total registered hosts in workspace: ${hosts.size})"
        }

        val sb = StringBuilder("Discovered LAN Devices (${filtered.size}):\n")
        for (h in filtered.take(20)) {
            val vendor = h.vendor ?: "Unknown"
            val name = h.nickname?.let { " ($it)" } ?: ""
            sb.appendLine("- ${h.ipAddress} | MAC: ${h.macAddress ?: "Unknown"} | $vendor$name")
        }
        return sb.toString().trimEnd()
    }

    private fun executeInterfaces(): String {
        val sb = StringBuilder()
        val interfaces = try {
            NetworkInterface.getNetworkInterfaces()?.toList() ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
        val upIfaces = interfaces.filter {
            try { it.isUp && !it.isLoopback } catch (_: Exception) { false }
        }

        sb.appendLine("Active Network Interfaces (${upIfaces.size} UP):")
        if (upIfaces.isEmpty()) {
            sb.appendLine("- No active physical or virtual network interfaces currently reported as UP.")
        } else {
            for (iface in upIfaces.take(6)) {
                val addrs = try { iface.inetAddresses.toList().mapNotNull { it.hostAddress } } catch (_: Exception) { emptyList() }
                val mac = try { iface.hardwareAddress?.joinToString(":") { "%02X".format(it) } ?: "Virtual" } catch (_: Exception) { "Virtual" }
                val mtu = try { iface.mtu } catch (_: Exception) { 1500 }
                sb.appendLine("- ${iface.name}: MTU=$mtu, MAC=$mac, IPs=${addrs.joinToString(", ")}")
            }
        }
        return sb.toString().trimEnd()
    }

    private fun executePortCheck(target: String): String {
        val parts = target.split(":")
        val host = parts[0]
        val rawPorts = if (parts.size > 1) parts[1] else "80"
        val portList = rawPorts.split(",").mapNotNull { it.trim().toIntOrNull() }.ifEmpty { listOf(80) }

        val sb = StringBuilder()
        for (p in portList.take(5)) {
            val start = System.currentTimeMillis()
            var open = false
            var errorReason = ""
            try {
                Socket().use { s ->
                    s.connect(InetSocketAddress(host, p), 1500)
                    open = true
                }
            } catch (e: Exception) {
                errorReason = e.message ?: "Connection Refused"
            }
            val elapsed = System.currentTimeMillis() - start
            if (open) {
                sb.appendLine("PORT $host:$p: OPEN (${elapsed}ms)")
            } else {
                sb.appendLine("PORT $host:$p: CLOSED/FILTERED (${elapsed}ms, $errorReason)")
            }
        }
        return sb.toString().trimEnd()
    }

    private fun executeMacLookup(macInput: String): String {
        val info = ouiDatabaseRepository.decodeMac(macInput)
        return "MAC Decomposition for '${info.macAddress}': Vendor='${info.vendorName}', OUI='${info.ouiPrefix}', Block='${info.ieeeBlockType}', Randomized=${info.isOsRandomized} (${info.randomizationDetail ?: "Standard hardware burned-in"})"
    }

    private suspend fun executeFirewallFleetHealth(nameOrIp: String): String {
        val allFw = firewallDeviceDao.getFirewallsListForWorkspace("default_workspace")
        val matched = if (nameOrIp.isNotBlank()) {
            allFw.filter { it.name.contains(nameOrIp, ignoreCase = true) || it.host.contains(nameOrIp, ignoreCase = true) }
        } else {
            allFw
        }

        if (matched.isEmpty()) {
            return "No firewall devices found matching '$nameOrIp'. (Registered in fleet: ${allFw.size})"
        }

        val sb = StringBuilder("Firewall Fleet Health (${matched.size}):\n")
        for (fw in matched) {
            sb.appendLine("- [${fw.vendor}] ${fw.name} (${fw.host}:${fw.managementPort}) | Status: ${fw.lastStatus} | CPU: ${fw.cpuPercent}%, RAM: ${fw.memoryPercent}%, Sessions: ${fw.activeSessions} | HA: ${fw.haState}")
        }
        return sb.toString().trimEnd()
    }

    private fun executeHttpProbe(urlString: String): String {
        val formattedUrl = if (!urlString.startsWith("http://") && !urlString.startsWith("https://")) {
            "https://$urlString"
        } else {
            urlString
        }

        var conn: HttpURLConnection? = null
        return try {
            val url = URL(formattedUrl)
            conn = url.openConnection() as HttpURLConnection
            conn.connectTimeout = 1500
            conn.readTimeout = 1500
            conn.requestMethod = "HEAD"
            conn.instanceFollowRedirects = true

            val start = System.currentTimeMillis()
            val code = conn.responseCode
            val message = conn.responseMessage ?: ""
            val elapsed = System.currentTimeMillis() - start
            val server = conn.getHeaderField("Server") ?: "Unknown"

            "HTTP PROBE to $formattedUrl: Status $code ($message), Latency: ${elapsed}ms, Server: $server"
        } catch (e: Exception) {
            "HTTP PROBE to $formattedUrl: FAILED (${e.message})"
        } finally {
            conn?.disconnect()
        }
    }
}
