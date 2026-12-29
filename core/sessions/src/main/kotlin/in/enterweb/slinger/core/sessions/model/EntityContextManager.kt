package `in`.enterweb.slinger.core.sessions.model

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class CompatibleTool(
    val title: String,
    val hub: String,
    val route: String,
    val description: String
)

@Singleton
class EntityContextManager @Inject constructor() {

    private val _breadcrumbs = MutableStateFlow<List<BreadcrumbNode>>(emptyList())
    val breadcrumbs: StateFlow<List<BreadcrumbNode>> = _breadcrumbs.asStateFlow()

    private val _selectedEntity = MutableStateFlow<NetworkEntity?>(null)
    val selectedEntity: StateFlow<NetworkEntity?> = _selectedEntity.asStateFlow()

    fun recordEntity(toolName: String, entity: NetworkEntity, summary: String = "") {
        _selectedEntity.value = entity
        val currentList = _breadcrumbs.value.toMutableList()
        // Avoid duplicate consecutive node
        if (currentList.lastOrNull()?.entity?.rawValue != entity.rawValue) {
            val node = BreadcrumbNode(
                id = UUID.randomUUID().toString(),
                timestampEpochMs = System.currentTimeMillis(),
                toolName = toolName,
                entity = entity,
                summary = summary.ifBlank { "Inspected ${entity.rawValue}" }
            )
            // Keep up to 10 breadcrumbs
            if (currentList.size >= 10) {
                currentList.removeAt(0)
            }
            currentList.add(node)
            _breadcrumbs.value = currentList
        }
    }

    fun selectEntity(entity: NetworkEntity?) {
        _selectedEntity.value = entity
    }

    fun clearBreadcrumbs() {
        _breadcrumbs.value = emptyList()
        _selectedEntity.value = null
    }

    fun getCompatibleTools(entity: NetworkEntity): List<CompatibleTool> {
        return when (entity) {
            is NetworkEntity.Ipv4, is NetworkEntity.Ipv6 -> listOf(
                CompatibleTool("Deep Device Inspector", "OPERATE", "operate_deep_inspector", "Multi-protocol deep interrogation (SNMP walk, CLI/API telemetry, MIB audit)"),
                CompatibleTool("Ping & WinMTR", "PROBE", "probe_ping_mtr", "Run ICMP/TCP ping and path trace to ${entity.rawValue}"),
                CompatibleTool("Port Scanner & Recon", "DEFEND", "defend_port_recon", "Enumerate open ports and services on ${entity.rawValue}"),
                CompatibleTool("SSH / Telnet Terminal", "OPERATE", "operate_terminal", "Open interactive SSH shell to ${entity.rawValue}"),
                CompatibleTool("PMTU & iPerf3 Client", "PROBE", "probe_pmtu_iperf", "Test bandwidth throughput and path MTU"),
                CompatibleTool("LAN Subnet Scanner", "PULSE", "pulse_lan_scan", "Scan the subnet containing ${entity.rawValue}")
            )
            is NetworkEntity.Cidr -> listOf(
                CompatibleTool("LAN Subnet Scanner", "PULSE", "pulse_lan_scan", "Sweep subnet ${entity.rawValue} for live hosts"),
                CompatibleTool("Subnet Calculator", "PROBE", "probe_calculators", "Compute usable IPs, broadcast, and CIDR masks"),
                CompatibleTool("Firewall Rules Hub", "DEFEND", "defend_firewall", "Audit routing and firewall rules for ${entity.rawValue}")
            )
            is NetworkEntity.MacAddress -> listOf(
                CompatibleTool("LAN Subnet Scanner", "PULSE", "pulse_lan_scan", "Locate host with MAC ${entity.rawValue}"),
                CompatibleTool("Staging & Wake-on-LAN", "OPERATE", "operate_files_staging", "Send WOL magic packet to ${entity.rawValue}"),
                CompatibleTool("Live Receivers & ARP", "PULSE", "pulse_collectors", "Inspect ARP cache table for ${entity.rawValue}")
            )
            is NetworkEntity.Domain -> listOf(
                CompatibleTool("DNS & DNSSEC Workbench", "PROBE", "probe_dns_sec", "Perform recursive DNS query and DNSSEC validation"),
                CompatibleTool("TLS & HTTP Security Grader", "PROBE", "probe_tls_grader", "Grade TLS cipher suite and cert chain on ${entity.rawValue}"),
                CompatibleTool("WHOIS & BGP Hub", "PROBE", "probe_bgp_whois", "Query WHOIS registry and ASN peering for ${entity.rawValue}"),
                CompatibleTool("Ping & WinMTR", "PROBE", "probe_ping_mtr", "Test latency and path hops to ${entity.rawValue}")
            )
            is NetworkEntity.Asn -> listOf(
                CompatibleTool("WHOIS & BGP Hub", "PROBE", "probe_bgp_whois", "Inspect BGP prefixes and upstream peering for ${entity.rawValue}")
            )
            is NetworkEntity.AdObject -> listOf(
                CompatibleTool("Active Directory Suite", "OPERATE", "operate_ad", "Inspect AD attributes, groups, and LAPS for ${entity.rawValue}")
            )
            is NetworkEntity.PcapArtifact -> listOf(
                CompatibleTool("PCAP Dissector & TCPView", "PROBE", "probe_pcap_tcpview", "Dissect packets and reconstruct TCP streams")
            )
        }
    }
}

typealias EntityChainController = EntityContextManager
