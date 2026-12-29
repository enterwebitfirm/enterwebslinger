package `in`.enterweb.slinger.shell

import `in`.enterweb.slinger.core.data.local.HostProfileDao
import `in`.enterweb.slinger.core.data.local.HostProfileEntity
import `in`.enterweb.slinger.core.sessions.model.EntityClipboardParser
import `in`.enterweb.slinger.core.sessions.model.NetworkEntity
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OmniSearchEngine @Inject constructor(
    private val hostProfileDao: HostProfileDao
) {

    private val toolRegistry = listOf(
        OmniSearchResult("Live Network Dashboard", "PULSE", "pulse_dashboard"),
        OmniSearchResult("Signal & Throughput Charts", "PULSE", "pulse_charts"),
        OmniSearchResult("Multi-Protocol LAN Scanner", "PULSE", "pulse_lan_scan"),
        OmniSearchResult("Interactive Topology Map", "PULSE", "pulse_topology"),
        OmniSearchResult("Speed & Bufferbloat Test", "PULSE", "pulse_speed"),
        OmniSearchResult("Wi-Fi Channel & Roaming", "PULSE", "pulse_wifi_analyzer"),
        OmniSearchResult("Floorplan RF Heatmap", "PULSE", "pulse_heatmap"),
        OmniSearchResult("BLE & Cellular Telemetry", "PULSE", "pulse_rf_telemetry"),
        OmniSearchResult("Live Syslog, SNMP & NetFlow", "PULSE", "pulse_collectors"),
        OmniSearchResult("SIEM & NMS Query Console", "PULSE", "pulse_siem"),
        OmniSearchResult("Printer, NAS & Backup Health", "PULSE", "pulse_nas_health"),
        OmniSearchResult("Wi-Fi 7 / MLO Inspector", "PULSE", "pulse_wifi7_mlo"),
        OmniSearchResult("mDNS, Matter & Thread Browser", "PULSE", "pulse_mdns_browser"),
        OmniSearchResult("IPv6 SLAAC & Prefix Inspector", "PULSE", "pulse_ipv6_inspector"),

        OmniSearchResult("Multi-Protocol Ping & WinMTR", "PROBE", "probe_ping_mtr"),
        OmniSearchResult("Path MTU & iPerf3 Client", "PROBE", "probe_pmtu_iperf"),
        OmniSearchResult("DNS & DNSSEC Workbench", "PROBE", "probe_dns_sec"),
        OmniSearchResult("Email Deliverability Suite", "PROBE", "probe_email"),
        OmniSearchResult("TLS & HTTP Security Grader", "PROBE", "probe_tls_grader"),
        OmniSearchResult("WHOIS, BGP & ISP Peering Hub", "PROBE", "probe_bgp_whois"),
        OmniSearchResult("Core Protocol Probes", "PROBE", "probe_core_protocols"),
        OmniSearchResult("PCAP Dissector & TCPView", "PROBE", "probe_pcap_tcpview"),
        OmniSearchResult("Calculators & Crypto Suite", "PROBE", "probe_calculators"),
        OmniSearchResult("MAC Vendor & OUI Lookup", "PROBE", "probe_mac_lookup"),
        OmniSearchResult("Captive Portal & Egress Debugger", "PROBE", "probe_captive_portal"),
        OmniSearchResult("Physical Layer & Rack Calculators", "PROBE", "probe_physical_rack"),

        OmniSearchResult("Host & Device Inventory", "OPERATE", "operate_inventory"),
        OmniSearchResult("Deep Device Inspector", "OPERATE", "operate_deep_inspector"),
        OmniSearchResult("SSHv2 & USB-OTG Serial Console", "OPERATE", "operate_terminal"),
        OmniSearchResult("Concurrent SSH Batch Automation", "OPERATE", "operate_batch"),
        OmniSearchResult("MikroTik API & Remote Desktop", "OPERATE", "operate_vnc_mikrotik"),
        OmniSearchResult("Unified File Manager & Staging", "OPERATE", "operate_files_staging"),
        OmniSearchResult("Active Directory (AD DS) Suite", "OPERATE", "operate_ad"),
        OmniSearchResult("WinRM & Linux Server Admin", "OPERATE", "operate_servers_snmp"),
        OmniSearchResult("Config Backup & Golden Diff", "OPERATE", "operate_config_backup"),
        OmniSearchResult("BMC, Hypervisors, DBs & Cloud", "OPERATE", "operate_bmc_cloud"),
        OmniSearchResult("API, NetDevOps, NetBox & ITSM", "OPERATE", "operate_netdevops_itsm"),
        OmniSearchResult("Termux Linux Bridge & Local Shell", "OPERATE", "operate_termux"),
        OmniSearchResult("Tier-4 Go Companion Agent Panel", "OPERATE", "aiops_companion"),

        OmniSearchResult("Multi-Protocol VPN Workbench", "DEFEND", "defend_vpn"),
        OmniSearchResult("Multi-Vendor Firewall Hub", "DEFEND", "defend_firewall"),
        OmniSearchResult("Port Scanner & Attack Surface", "DEFEND", "defend_port_recon"),
        OmniSearchResult("Intrusion & Host Watcher", "DEFEND", "pulse_intrusion"),
        OmniSearchResult("Wireless, ONVIF & AAA Identity Lab", "DEFEND", "defend_aaa_wireless"),
        OmniSearchResult("Overlay & Zero-Trust Mesh Diagnostics", "DEFEND", "defend_zerotrust"),
        OmniSearchResult("Immutable Change & Audit Log", "DEFEND", "defend_audit_log"),

        OmniSearchResult("Autonomous ReAct Agent & Copilot", "AIOPS", "aiops_copilot"),
        OmniSearchResult("Multimodal OCR & Voice Rack Mode", "AIOPS", "aiops_vision_voice"),
        OmniSearchResult("Config Translator & Post-Mortem", "AIOPS", "aiops_translator"),
        OmniSearchResult("Incident Case Notebook & Post-Mortem", "AIOPS", "aiops_notebook"),
        OmniSearchResult("Offline Vendor CLI Cheat Sheets", "AIOPS", "aiops_cheatsheets"),

        // Core Platform & MSP Management Features
        OmniSearchResult("Settings & Readiness Center", "SETTINGS", "settings_hub"),
        OmniSearchResult("Client Workspaces (MSP)", "SETTINGS", "workspaces"),
        OmniSearchResult("Vault & Workspace Backup/Restore", "SECURITY SETTINGS", "backup_restore"),
        OmniSearchResult("Offline Databases & LLM Assets", "SETTINGS", "offline_assets"),
        OmniSearchResult("Interface Binding & Bastion Proxy", "NETWORK SETTINGS", "network_routing"),
        OmniSearchResult("Live Diagnostic Logs (Ring Buffer)", "SYSTEM", "diagnostic_logs")
    )

    private val slashCommands = listOf(
        Pair("/ping", OmniSearchResult("Multi-Protocol Ping & WinMTR", "SLASH COMMAND", "probe_ping_mtr")),
        Pair("/mtr", OmniSearchResult("Multi-Protocol Ping & WinMTR", "SLASH COMMAND", "probe_ping_mtr")),
        Pair("/scan", OmniSearchResult("Multi-Protocol LAN Scanner", "SLASH COMMAND", "pulse_lan_scan")),
        Pair("/iperf", OmniSearchResult("Path MTU & iPerf3 Client", "SLASH COMMAND", "probe_pmtu_iperf")),
        Pair("/dns", OmniSearchResult("DNS & DNSSEC Workbench", "SLASH COMMAND", "probe_dns_sec")),
        Pair("/tls", OmniSearchResult("TLS & HTTP Security Grader", "SLASH COMMAND", "probe_tls_grader")),
        Pair("/whois", OmniSearchResult("WHOIS, BGP & ISP Peering Hub", "SLASH COMMAND", "probe_bgp_whois")),
        Pair("/pcap", OmniSearchResult("PCAP Dissector & TCPView", "SLASH COMMAND", "probe_pcap_tcpview")),
        Pair("/ssh", OmniSearchResult("SSHv2 & USB-OTG Serial Console", "SLASH COMMAND", "operate_terminal")),
        Pair("/batch", OmniSearchResult("Concurrent SSH Batch Automation", "SLASH COMMAND", "operate_batch")),
        Pair("/vnc", OmniSearchResult("MikroTik API & Remote Desktop", "SLASH COMMAND", "operate_vnc_mikrotik")),
        Pair("/files", OmniSearchResult("Unified File Manager & Staging", "SLASH COMMAND", "operate_files_staging")),
        Pair("/ad", OmniSearchResult("Active Directory (AD DS) Suite", "SLASH COMMAND", "operate_ad")),
        Pair("/snmp", OmniSearchResult("WinRM & Linux Server Admin", "SLASH COMMAND", "operate_servers_snmp")),
        Pair("/vpn", OmniSearchResult("Multi-Protocol VPN Workbench", "SLASH COMMAND", "defend_vpn")),
        Pair("/firewall", OmniSearchResult("Multi-Vendor Firewall Hub", "SLASH COMMAND", "defend_firewall")),
        Pair("/ports", OmniSearchResult("Port Scanner & Attack Surface", "SLASH COMMAND", "defend_port_recon")),
        Pair("/mac", OmniSearchResult("MAC Vendor & OUI Lookup", "SLASH COMMAND", "probe_mac_lookup")),
        Pair("/oui", OmniSearchResult("MAC Vendor & OUI Lookup", "SLASH COMMAND", "probe_mac_lookup")),
        Pair("/captive", OmniSearchResult("Captive Portal & Egress Debugger", "SLASH COMMAND", "probe_captive_portal")),
        Pair("/portal", OmniSearchResult("Captive Portal & Egress Debugger", "SLASH COMMAND", "probe_captive_portal")),
        Pair("/rack", OmniSearchResult("Physical Layer & Rack Calculators", "SLASH COMMAND", "probe_physical_rack")),
        Pair("/poe", OmniSearchResult("Physical Layer & Rack Calculators", "SLASH COMMAND", "probe_physical_rack")),
        Pair("/pinout", OmniSearchResult("Physical Layer & Rack Calculators", "SLASH COMMAND", "probe_physical_rack")),
        Pair("/wifi7", OmniSearchResult("Wi-Fi 7 / MLO Inspector", "SLASH COMMAND", "pulse_wifi7_mlo")),
        Pair("/mlo", OmniSearchResult("Wi-Fi 7 / MLO Inspector", "SLASH COMMAND", "pulse_wifi7_mlo")),
        Pair("/mdns", OmniSearchResult("mDNS, Matter & Thread Browser", "SLASH COMMAND", "pulse_mdns_browser")),
        Pair("/matter", OmniSearchResult("mDNS, Matter & Thread Browser", "SLASH COMMAND", "pulse_mdns_browser")),
        Pair("/ipv6", OmniSearchResult("IPv6 SLAAC & Prefix Inspector", "SLASH COMMAND", "pulse_ipv6_inspector")),
        Pair("/slaac", OmniSearchResult("IPv6 SLAAC & Prefix Inspector", "SLASH COMMAND", "pulse_ipv6_inspector")),
        Pair("/inventory", OmniSearchResult("Host & Device Inventory", "SLASH COMMAND", "operate_inventory")),
        Pair("/inspect", OmniSearchResult("Deep Device Inspector", "SLASH COMMAND", "operate_deep_inspector")),
        Pair("/golden", OmniSearchResult("Config Backup & Golden Diff", "SLASH COMMAND", "operate_config_backup")),
        Pair("/ai", OmniSearchResult("Autonomous ReAct Agent & Copilot", "SLASH COMMAND", "aiops_copilot")),
        Pair("/voice", OmniSearchResult("Multimodal OCR & Voice Rack Mode", "SLASH COMMAND", "aiops_vision_voice")),
        Pair("/runbook", OmniSearchResult("Visual Runbook & Macro Engine", "SLASH COMMAND", "runbook_builder")),
        Pair("/export", OmniSearchResult("Universal Report Exporter", "SLASH COMMAND", "universal_exporter")),
        Pair("/termux", OmniSearchResult("Termux Linux Bridge & Local Shell", "SLASH COMMAND", "operate_termux")),
        Pair("/sh", OmniSearchResult("Termux Linux Bridge & Local Shell", "SLASH COMMAND", "operate_termux")),
        Pair("/bash", OmniSearchResult("Termux Linux Bridge & Local Shell", "SLASH COMMAND", "operate_termux")),
        Pair("/zerotrust", OmniSearchResult("Overlay & Zero-Trust Mesh Diagnostics", "SLASH COMMAND", "defend_zerotrust")),
        Pair("/audit", OmniSearchResult("Immutable Change & Audit Log", "SLASH COMMAND", "defend_audit_log")),
        Pair("/incident", OmniSearchResult("Incident Case Notebook & Post-Mortem", "SLASH COMMAND", "aiops_notebook")),
        Pair("/cheatsheet", OmniSearchResult("Offline Vendor CLI Cheat Sheets", "SLASH COMMAND", "aiops_cheatsheets")),
        Pair("/cli", OmniSearchResult("Offline Vendor CLI Cheat Sheets", "SLASH COMMAND", "aiops_cheatsheets")),
        Pair("/passphrase", OmniSearchResult("Change Master Passphrase", "SECURITY SETTINGS", "change_passphrase")),
        Pair("/security", OmniSearchResult("Change Master Passphrase", "SECURITY SETTINGS", "change_passphrase")),

        // Core Platform Slash Commands
        Pair("/settings", OmniSearchResult("Settings & Readiness Center", "SLASH COMMAND", "settings_hub")),
        Pair("/readiness", OmniSearchResult("Settings & Readiness Center", "SLASH COMMAND", "settings_hub")),
        Pair("/workspace", OmniSearchResult("Client Workspaces (MSP)", "SLASH COMMAND", "workspaces")),
        Pair("/workspaces", OmniSearchResult("Client Workspaces (MSP)", "SLASH COMMAND", "workspaces")),
        Pair("/msp", OmniSearchResult("Client Workspaces (MSP)", "SLASH COMMAND", "workspaces")),
        Pair("/backup", OmniSearchResult("Vault & Workspace Backup/Restore", "SLASH COMMAND", "backup_restore")),
        Pair("/restore", OmniSearchResult("Vault & Workspace Backup/Restore", "SLASH COMMAND", "backup_restore")),
        Pair("/assets", OmniSearchResult("Offline Databases & LLM Assets", "SLASH COMMAND", "offline_assets")),
        Pair("/proxy", OmniSearchResult("Interface Binding & Bastion Proxy", "SLASH COMMAND", "network_routing")),
        Pair("/routing", OmniSearchResult("Interface Binding & Bastion Proxy", "SLASH COMMAND", "network_routing")),
        Pair("/bind", OmniSearchResult("Interface Binding & Bastion Proxy", "SLASH COMMAND", "network_routing")),
        Pair("/logs", OmniSearchResult("Live Diagnostic Logs (Ring Buffer)", "SLASH COMMAND", "diagnostic_logs")),
        Pair("/diag", OmniSearchResult("Live Diagnostic Logs (Ring Buffer)", "SLASH COMMAND", "diagnostic_logs"))
    )

    suspend fun getSavedProfiles(): List<HostProfileEntity> {
        return try {
            hostProfileDao.getHostProfiles()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            `in`.enterweb.slinger.core.security.logging.SlingerLogger.w(
                hub = "SYSTEM",
                module = "OmniSearchEngine",
                message = "Failed to load saved host profiles: ${e.message}"
            )
            emptyList()
        }
    }

    fun search(query: String, savedProfiles: List<HostProfileEntity> = emptyList()): List<OmniSearchResult> {
        if (query.isBlank()) return toolRegistry

        val trimmed = query.trim().lowercase()
        val results = mutableListOf<OmniSearchResult>()

        // 1. Slash commands match
        if (trimmed.startsWith("/")) {
            slashCommands.forEach { (cmd, result) ->
                if (cmd.startsWith(trimmed) || trimmed.startsWith(cmd)) {
                    results.add(result)
                }
            }
        }

        // 2. Regex entity detection for direct actions (IPv4, IPv6, CIDR, MAC, Domain, ASN)
        val entities = EntityClipboardParser.parseText(query)
        entities.forEach { entity ->
            when (entity) {
                is NetworkEntity.Ipv4, is NetworkEntity.Ipv6 -> {
                    results.add(OmniSearchResult("Ping ${entity.rawValue}", "DIRECT ACTION", "probe_ping_mtr"))
                    results.add(OmniSearchResult("Port Recon ${entity.rawValue}", "DIRECT ACTION", "defend_port_recon"))
                    results.add(OmniSearchResult("SSH Terminal ${entity.rawValue}", "DIRECT ACTION", "operate_terminal"))
                }
                is NetworkEntity.Cidr -> {
                    results.add(OmniSearchResult("Scan Subnet ${entity.rawValue}", "DIRECT ACTION", "pulse_lan_scan"))
                    results.add(OmniSearchResult("Subnet Calculator ${entity.rawValue}", "DIRECT ACTION", "probe_calculators"))
                }
                is NetworkEntity.MacAddress -> {
                    results.add(OmniSearchResult("Locate MAC ${entity.rawValue}", "DIRECT ACTION", "pulse_lan_scan"))
                    results.add(OmniSearchResult("Wake-On-LAN ${entity.rawValue}", "DIRECT ACTION", "operate_files_staging"))
                }
                is NetworkEntity.Domain -> {
                    results.add(OmniSearchResult("DNS Query ${entity.rawValue}", "DIRECT ACTION", "probe_dns_sec"))
                    results.add(OmniSearchResult("TLS Grade ${entity.rawValue}", "DIRECT ACTION", "probe_tls_grader"))
                    results.add(OmniSearchResult("WHOIS ${entity.rawValue}", "DIRECT ACTION", "probe_bgp_whois"))
                }
                is NetworkEntity.Asn -> {
                    results.add(OmniSearchResult("BGP Prefix & Peering ${entity.rawValue}", "DIRECT ACTION", "probe_bgp_whois"))
                }
                else -> Unit
            }
        }

        // 3. Saved Host Profiles from Room
        savedProfiles.forEach { profile ->
            if (profile.ipAddress.contains(trimmed) ||
                profile.nickname?.lowercase()?.contains(trimmed) == true ||
                profile.vendor?.lowercase()?.contains(trimmed) == true
            ) {
                val label = profile.nickname ?: profile.vendor ?: "Host Profile"
                results.add(OmniSearchResult("${profile.ipAddress} ($label)", "HOST PROFILE", "pulse_lan_scan"))
            }
        }

        // 4. Fuzzy tool registry search
        toolRegistry.forEach { item ->
            if (item.title.lowercase().contains(trimmed) ||
                item.category.lowercase().contains(trimmed) ||
                item.route.lowercase().contains(trimmed)
            ) {
                if (!results.any { it.route == item.route && it.title == item.title }) {
                    results.add(item)
                }
            }
        }

        return results
    }
}
