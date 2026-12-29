package `in`.enterweb.slinger.shell

import `in`.enterweb.slinger.feature.defend.tools.ZeroTrustOverlayDiagnosticsScreen
import `in`.enterweb.slinger.feature.defend.tools.AuditLogViewerScreen
import `in`.enterweb.slinger.feature.aiops.tools.IncidentCaseNotebookScreen
import `in`.enterweb.slinger.feature.aiops.tools.VendorCliCheatSheetsScreen
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Polyline
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import androidx.window.core.layout.WindowWidthSizeClass
import `in`.enterweb.slinger.core.data.runbook.RunbookReport
import `in`.enterweb.slinger.core.designsystem.components.AppearanceSettingsSheet
import `in`.enterweb.slinger.core.designsystem.components.BiometricWriteGateModal
import `in`.enterweb.slinger.core.designsystem.components.EntityActionSheet
import `in`.enterweb.slinger.core.designsystem.components.GlassCard
import `in`.enterweb.slinger.core.designsystem.components.UniversalReportExporterSheet
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.core.security.WriteGateControllerImpl
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.fragment.app.FragmentActivity
import `in`.enterweb.slinger.core.sessions.model.NetworkEntity
import `in`.enterweb.slinger.core.sessions.navigation.SlingerDestination
import `in`.enterweb.slinger.core.sessions.registry.SessionType
import `in`.enterweb.slinger.feature.auth.ChangePassphraseSheet
import `in`.enterweb.slinger.feature.aiops.AIOpsHubScreen
import `in`.enterweb.slinger.feature.aiops.tools.CompanionAgentPanelScreen
import `in`.enterweb.slinger.feature.aiops.tools.ConfigTranslatorHealthPostMortemScreen
import `in`.enterweb.slinger.feature.aiops.tools.MultimodalOcrVoiceModeScreen
import `in`.enterweb.slinger.feature.aiops.tools.ReActAgentCopilotScreen
import `in`.enterweb.slinger.feature.defend.DefendHubScreen
import `in`.enterweb.slinger.feature.defend.tools.FirewallHubCloudControllersScreen
import `in`.enterweb.slinger.feature.defend.tools.PortScannerAttackSurfaceScreen
import `in`.enterweb.slinger.feature.defend.tools.VpnWorkbenchGatewayProbesScreen
import `in`.enterweb.slinger.feature.defend.tools.WirelessAuditAaaLabScreen
import `in`.enterweb.slinger.feature.operate.OperateHubScreen
import `in`.enterweb.slinger.feature.operate.tools.ActiveDirectorySuiteScreen
import `in`.enterweb.slinger.feature.operate.tools.ApiNetDevOpsDcimScreen
import `in`.enterweb.slinger.feature.operate.tools.BatchAutomationScreen
import `in`.enterweb.slinger.feature.operate.tools.BmcHypervisorsContainersScreen
import `in`.enterweb.slinger.feature.operate.tools.DeepDeviceInspectorScreen
import `in`.enterweb.slinger.feature.operate.tools.DeviceConfigBackupScreen
import `in`.enterweb.slinger.feature.operate.tools.FileManagerStagingWolScreen
import `in`.enterweb.slinger.feature.operate.tools.OperateInventoryScreen
import `in`.enterweb.slinger.feature.operate.tools.RouterOsRemoteDesktopScreen
import `in`.enterweb.slinger.feature.operate.tools.ServerAdminSnmpAuditScreen
import `in`.enterweb.slinger.feature.operate.tools.TerminalSerialConsoleScreen
import `in`.enterweb.slinger.feature.operate.tools.TermuxBridgeScreen
import `in`.enterweb.slinger.feature.probe.ProbeHubScreen
import `in`.enterweb.slinger.feature.probe.tools.CalculatorsCryptoDataSuiteScreen
import `in`.enterweb.slinger.feature.probe.tools.CaptivePortalDebuggerScreen
import `in`.enterweb.slinger.feature.probe.tools.CoreProtocolProbesScreen
import `in`.enterweb.slinger.feature.probe.tools.DnsWorkbenchDnssecScreen
import `in`.enterweb.slinger.feature.probe.tools.EmailDeliverabilitySuiteScreen
import `in`.enterweb.slinger.feature.probe.tools.MultiProtocolPingMtrScreen
import `in`.enterweb.slinger.feature.probe.tools.PcapDissectorTcpViewScreen
import `in`.enterweb.slinger.feature.probe.tools.PhysicalRackCalculatorsScreen
import `in`.enterweb.slinger.feature.probe.tools.PmtuIperf3RacingScreen
import `in`.enterweb.slinger.feature.probe.tools.TlsHttpSecurityGraderScreen
import `in`.enterweb.slinger.feature.probe.tools.WhoisBgpPeeringHubScreen
import `in`.enterweb.slinger.feature.pulse.PulseHubScreen
import `in`.enterweb.slinger.feature.pulse.tools.BleCellularTelemetryScreen
import `in`.enterweb.slinger.feature.pulse.tools.FloorplanHeatmapScreen
import `in`.enterweb.slinger.feature.pulse.tools.IntrusionUptimeMonitorScreen
import `in`.enterweb.slinger.feature.pulse.tools.Ipv6PrefixInspectorScreen
import `in`.enterweb.slinger.feature.pulse.tools.LiveNetworkDashboardScreen
import `in`.enterweb.slinger.feature.pulse.tools.LiveReceiversCollectorScreen
import `in`.enterweb.slinger.feature.pulse.tools.MacVendorLookupScreen
import `in`.enterweb.slinger.feature.pulse.tools.MdnsBrowserScreen
import `in`.enterweb.slinger.feature.pulse.tools.MultiProtocolLanScannerScreen
import `in`.enterweb.slinger.feature.pulse.tools.NetworkTopologyMapScreen
import `in`.enterweb.slinger.feature.pulse.tools.PrinterNasBackupHealthScreen
import `in`.enterweb.slinger.feature.pulse.tools.SiemNmsQueryConsoleScreen
import `in`.enterweb.slinger.feature.pulse.tools.SignalThroughputChartsScreen
import `in`.enterweb.slinger.feature.pulse.tools.SpeedBufferbloatTestScreen
import `in`.enterweb.slinger.feature.pulse.tools.Wifi7MloInspectorScreen
import `in`.enterweb.slinger.feature.pulse.tools.WifiChannelAnalyzerScreen
import `in`.enterweb.slinger.settings.BackupRestoreScreen
import `in`.enterweb.slinger.settings.NetworkRoutingScreen
import `in`.enterweb.slinger.settings.OfflineAssetManagerScreen
import `in`.enterweb.slinger.settings.SettingsHubScreen
import `in`.enterweb.slinger.settings.WorkspaceManagementScreen

enum class SlingerHub(
    val title: String,
    val route: String,
    val icon: ImageVector,
    val destination: SlingerDestination,
    val graphRoute: String = "graph_$route"
) {
    PULSE("Pulse", "pulse", Icons.Default.Analytics, SlingerDestination.Pulse),
    PROBE("Probe", "probe", Icons.Default.Speed, SlingerDestination.Probe),
    OPERATE("Operate", "operate", Icons.Default.Build, SlingerDestination.Operate),
    DEFEND("Defend", "defend", Icons.Default.Security, SlingerDestination.Defend),
    AIOPS("AIOps", "aiops", Icons.Default.Psychology, SlingerDestination.AIOps)
}

private val GLOBAL_ROUTES = setOf(
    "settings_hub",
    "diagnostic_logs",
    "workspaces",
    "backup_restore",
    "offline_assets",
    "network_routing",
    "runbook_builder",
    "universal_exporter"
)

private val SYSTEM_MASTER_TOOLS = listOf(
    MasterToolItem("Settings & Readiness", "settings_hub", "Permissions, security, VPN disclosure & diagnostics"),
    MasterToolItem("Client Workspaces (MSP)", "workspaces", "Isolated client profiles, color codes & switching"),
    MasterToolItem("Vault & Backup/Restore", "backup_restore", "PBKDF2 encrypted vault & workspace archive"),
    MasterToolItem("Offline Databases & Assets", "offline_assets", "OUI, GeoIP, CVE & local LLM packs"),
    MasterToolItem("Interface Binding & Proxy", "network_routing", "Wi-Fi/Cellular/VPN binding & bastion proxy"),
    MasterToolItem("Live Diagnostic Logs", "diagnostic_logs", "Rotating redacted ring-buffer event stream")
)

private fun hubForRoute(route: String?): SlingerHub? {
    if (route == null) return null
    return when (route) {
        "pulse_intrusion" -> SlingerHub.DEFEND
        "aiops_companion" -> SlingerHub.OPERATE
        else -> SlingerHub.entries.firstOrNull { hub ->
            route == hub.route || route.startsWith("${hub.route}_")
        }
    }
}

data class MasterToolItem(
    val title: String,
    val route: String,
    val description: String
)

data class MasterToolSection(
    val title: String? = null,
    val icon: ImageVector? = null,
    val tools: List<MasterToolItem>
)

@Composable
fun SlingerAdaptiveShell(
    viewModel: ShellViewModel = hiltViewModel(),
    navController: NavHostController = rememberNavController()
) {
    val windowAdaptiveInfo = currentWindowAdaptiveInfo()
    val isExpanded = windowAdaptiveInfo.windowSizeClass.windowWidthSizeClass != WindowWidthSizeClass.COMPACT
    val context = androidx.compose.ui.platform.LocalContext.current

    val activeSessions by viewModel.activeSessionRegistry.activeSessions.collectAsState()
    val breadcrumbs by viewModel.entityContextManager.breadcrumbs.collectAsState()
    val selectedEntity by viewModel.entityContextManager.selectedEntity.collectAsState()
    val activeWorkspace by viewModel.workspaceManager.activeWorkspace.collectAsState()
    val routingConfig by viewModel.networkBindingProvider.config.collectAsState()

    var showOmniPalette by remember { mutableStateOf(false) }
    var showActiveSessionsDrawer by remember { mutableStateOf(false) }
    var showRunbookBuilder by remember { mutableStateOf(false) }
    var showReportExporter by remember { mutableStateOf(false) }
    var showChangePassphraseSheet by remember { mutableStateOf(false) }
    var showWorkspaceSwitcher by remember { mutableStateOf(false) }
    var pendingExportReport by remember { mutableStateOf<RunbookReport?>(null) }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: SlingerHub.PULSE.route
    val isOnGlobalRoute = currentRoute in GLOBAL_ROUTES

    val matchedHub = hubForRoute(currentRoute)
    var lastActiveHubName by rememberSaveable { mutableStateOf(SlingerHub.PULSE.name) }
    LaunchedEffect(matchedHub) {
        if (matchedHub != null) {
            lastActiveHubName = matchedHub.name
        }
    }
    val currentHub = matchedHub ?: SlingerHub.entries.firstOrNull { it.name == lastActiveHubName } ?: SlingerHub.PULSE

    fun navigateToHub(hub: SlingerHub) {
        val startedOnGlobal = navController.currentDestination?.route in GLOBAL_ROUTES
        if (startedOnGlobal) {
            while (navController.currentDestination?.route in GLOBAL_ROUTES) {
                if (!navController.popBackStack()) break
            }
        }
        val routeAfterPop = navController.currentDestination?.route
        val hubAfterPop = hubForRoute(routeAfterPop)
        lastActiveHubName = hub.name

        if (startedOnGlobal && hubAfterPop == hub) {
            return
        }
        if (routeAfterPop == hub.route) {
            return
        }
        if (hubAfterPop == hub) {
            // Re-tapping active hub from a sub-tool returns cleanly to hub overview
            if (!navController.popBackStack(hub.route, inclusive = false)) {
                navController.navigate(hub.graphRoute) {
                    popUpTo(hub.graphRoute) {
                        inclusive = true
                        saveState = false
                    }
                    launchSingleTop = true
                    restoreState = false
                }
            }
            return
        }
        // Switch hubs cleanly without saving global or cross-hub routes into saved back stacks
        navController.navigate(hub.graphRoute) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = false
            }
            launchSingleTop = true
            restoreState = false
        }
    }

    val hubSections = remember(currentHub) {
        when (currentHub) {
            SlingerHub.PULSE -> listOf(
                MasterToolSection(
                    title = "LIVE TELEMETRY & DISCOVERY",
                    icon = Icons.Default.Router,
                    tools = listOf(
                        MasterToolItem("Live Network Dashboard", "pulse_dashboard", "Wi-Fi & Ethernet IP, Subnet, Gateway & DNS"),
                        MasterToolItem("Signal & Throughput Charts", "pulse_charts", "Real-time 60s RSSI curves & TX/RX byte-rate"),
                        MasterToolItem("Multi-Protocol LAN Scanner", "pulse_lan_scan", "Subnet sweep, TCP/ICMP live discovery"),
                        MasterToolItem("Interactive Topology Map", "pulse_topology", "Pinch-zoom force-directed & hierarchical map"),
                    )
                ),
                MasterToolSection(
                    title = "WIRELESS, RF & IPv6",
                    icon = Icons.Default.Wifi,
                    tools = listOf(
                        MasterToolItem("Speed & Bufferbloat Test", "pulse_speed", "Download/Upload bandwidth & latency grade"),
                        MasterToolItem("Wi-Fi Channel & Roaming", "pulse_wifi_analyzer", "2.4/5/6 GHz congestion & BSSID roaming timeline"),
                        MasterToolItem("Wi-Fi 7 / MLO Inspector", "pulse_wifi7_mlo", "802.11be MLD links, 320 MHz & 4096-QAM"),
                        MasterToolItem("Floorplan RF Heatmap", "pulse_heatmap", "2D RSSI gradient walk-survey interpolation"),
                        MasterToolItem("BLE & Cellular Telemetry", "pulse_rf_telemetry", "BLE beacons & LTE/5G PCI, EARFCN, RSRP, RSRQ"),
                        MasterToolItem("IPv6 SLAAC & Prefix Inspector", "pulse_ipv6_inspector", "Global/ULA/Link-Local, EUI-64, NAT64 & RDNSS"),
                    )
                ),
                MasterToolSection(
                    title = "COLLECTORS, IOT & INFRA HEALTH",
                    icon = Icons.Default.Analytics,
                    tools = listOf(
                        MasterToolItem("mDNS, Matter & Thread Browser", "pulse_mdns_browser", "DNS-SD discovery, TXT key-value decoding & IP resolution"),
                        MasterToolItem("Live Syslog, SNMP & NetFlow", "pulse_collectors", "RFC 3164/5424 syslog, SNMP traps & NetFlow v9"),
                        MasterToolItem("SIEM & NMS Query Console", "pulse_siem", "PromQL, SPL, KQL & LogQL query workbench"),
                        MasterToolItem("Printer, NAS & Backup Health", "pulse_nas_health", "Toner/jam status, RAID/SMART & backup jobs"),
                    )
                )
            )
            SlingerHub.PROBE -> listOf(
                MasterToolSection(
                    title = "PATH & REACHABILITY",
                    icon = Icons.Default.Speed,
                    tools = listOf(
                        MasterToolItem("Multi-Protocol Ping & WinMTR", "probe_ping_mtr", "ICMP/TCP/HTTP latency streaming & hop-by-hop Welford MTR"),
                        MasterToolItem("Path MTU & iPerf3 Client", "probe_pmtu_iperf", "576-9000 MTU binary search, iPerf3 & Happy Eyeballs racing"),
                        MasterToolItem("Captive Portal & Egress Debugger", "probe_captive_portal", "Redirect chain tracer, RFC 8910 API, DNS hijack & egress matrix"),
                    )
                ),
                MasterToolSection(
                    title = "DNS, EMAIL, TLS & BGP",
                    icon = Icons.Default.Dns,
                    tools = listOf(
                        MasterToolItem("DNS & DNSSEC Workbench", "probe_dns_sec", "UDP/TCP/DoH/DoT bench & Root->Authoritative DNSSEC tree"),
                        MasterToolItem("Email Deliverability Suite", "probe_email", "SPF 10-lookup, DKIM/DMARC, 50+ RBLs, STARTTLS & headers"),
                        MasterToolItem("TLS & HTTP Security Grader", "probe_tls_grader", "A+ to F endpoint grader, cipher matrix & cert chain viewer"),
                        MasterToolItem("WHOIS, BGP & ISP Peering Hub", "probe_bgp_whois", "WHOIS, BGP peer probes, RPKI ROA, PeeringDB & RIPE Atlas"),
                    )
                ),
                MasterToolSection(
                    title = "PROTOCOLS & PACKET INSPECTION",
                    icon = Icons.Default.Polyline,
                    tools = listOf(
                        MasterToolItem("Core Protocol Probes", "probe_core_protocols", "DHCP options, NTP offset, SIP OPTIONS & VoIP MOS"),
                        MasterToolItem("PCAP Dissector & TCPView", "probe_pcap_tcpview", "Wireshark-grade dissector, display filters & per-app TCPView"),
                    )
                ),
                MasterToolSection(
                    title = "IDENTIFIERS & CALCULATORS",
                    icon = Icons.Default.Calculate,
                    tools = listOf(
                        MasterToolItem("MAC Vendor & OUI Lookup", "probe_mac_lookup", "IEEE OUI database lookup & EUI-64 MAC decoder"),
                        MasterToolItem("Calculators & Crypto Suite", "probe_calculators", "IPv4/v6/tunnel calculators, OTDR .sor viewer & PKI/JWT/JQ"),
                        MasterToolItem("Physical Layer & Rack Calculators", "probe_physical_rack", "RJ45 Canvas pinouts, 802.3bt PoE planner, Rack BTU & TCP BDP"),
                    )
                )
            )
            SlingerHub.OPERATE -> listOf(
                MasterToolSection(
                    title = "INVENTORY & CONSOLES",
                    icon = Icons.Default.Terminal,
                    tools = listOf(
                        MasterToolItem("Host & Device Inventory", "operate_inventory", "Workspace host directory, protocol badges & 1-tap launchers"),
                        MasterToolItem("Deep Device Inspector", "operate_deep_inspector", "Multi-protocol SNMP/CLI deep walk & firewall telemetry"),
                        MasterToolItem("SSHv2 & USB-OTG Serial Console", "operate_terminal", "VT100 terminal, extra keys, ROMMON break & Cisco show parser"),
                        MasterToolItem("Termux Linux & Local Shell", "operate_termux", "Localhost SSH :8022, RUN_COMMAND IPC & unrooted /system/bin/sh"),
                        MasterToolItem("MikroTik API & Remote Desktop", "operate_vnc_mikrotik", "RouterOS API, MNDP discovery & pure-Kotlin VNC / Guacamole"),
                    )
                ),
                MasterToolSection(
                    title = "FILES, BACKUPS & AUTOMATION",
                    icon = Icons.Default.Code,
                    tools = listOf(
                        MasterToolItem("Unified File Manager & Staging", "operate_files_staging", "SFTP/SMB/FTP/WebDAV & Pocket Staging Servers (TFTP/FTP/HTTP/DHCP)"),
                        MasterToolItem("Config Backup & Golden Diff", "operate_config_backup", "SSH running-config snapshots, Myers diff & golden version tagging"),
                        MasterToolItem("Concurrent SSH Batch Automation", "operate_batch", "Jinja templates, fan-out pushes, Myers diffs & write-gate"),
                    )
                ),
                MasterToolSection(
                    title = "SERVERS, IDENTITY & CLOUD",
                    icon = Icons.Default.DeveloperBoard,
                    tools = listOf(
                        MasterToolItem("Active Directory (AD DS) Suite", "operate_ad", "OU browser, unlocks, UTF-16LE password resets & LAPS/BitLocker"),
                        MasterToolItem("WinRM & Linux Server Admin", "operate_servers_snmp", "PowerShell/WinRM, systemd, journalctl tail & SNMP port audit"),
                        MasterToolItem("BMC, Hypervisors, DBs & Cloud", "operate_bmc_cloud", "Redfish/IPMI, Proxmox/ESXi, Docker/K8s & SQL/Redis Quick-Admin"),
                        MasterToolItem("API, NetDevOps, NetBox & ITSM", "operate_netdevops_itsm", "REST/gRPC/MQTT, NetBox IPAM, Git config vault & Jira/PagerDuty"),
                        MasterToolItem("Tier-4 Go Companion Agent Panel", "aiops_companion", "Hardened mTLS 1.3 Linux/Raspberry Pi root L2 controller"),
                    )
                )
            )
            SlingerHub.DEFEND -> listOf(
                MasterToolSection(
                    tools = listOf(
                        MasterToolItem("Multi-Protocol VPN Workbench", "defend_vpn", "WireGuard, OpenVPN, IKEv2 tunnels & gateway probes"),
                        MasterToolItem("Multi-Vendor Firewall Hub", "defend_firewall", "ASA, PAN-OS, FortiOS policy match, drop logs & cloud connectors"),
                        MasterToolItem("Port Scanner & Attack Surface", "defend_port_recon", "TCP/UDP sweeps, banner grabber & Shodan/Censys recon"),
                        MasterToolItem("Intrusion & Host Watcher", "pulse_intrusion", "24/7 new MAC arrival alerts & endpoint uptime"),
                        MasterToolItem("Wireless, ONVIF & AAA Identity Lab", "defend_aaa_wireless", "Rogue AP alerts, ONVIF camera grid & RADIUS/802.1X lab"),
                        MasterToolItem("Overlay & Zero-Trust Mesh", "defend_zerotrust", "Tailscale DERP matrix, ZeroTier root & Cloudflare Tunnel PoPs"),
                        MasterToolItem("Immutable Change & Audit Log", "defend_audit_log", "Cryptographic SHA-256 hash-chain, asciinema .cast & Keystore signatures"),
                    )
                )
            )
            SlingerHub.AIOPS -> listOf(
                MasterToolSection(
                    tools = listOf(
                        MasterToolItem("Autonomous ReAct Agent & Copilot", "aiops_copilot", "Multi-step tool agent with Zero-Leakage PII Redaction"),
                        MasterToolItem("Multimodal OCR & Voice Rack Mode", "aiops_vision_voice", "CameraX BSOD/LEDs/SFP scanner & hands-free voice HUD"),
                        MasterToolItem("Config Translator & Post-Mortem", "aiops_translator", "Cross-vendor CLI translator, blast-radius linter & PDF post-mortem"),
                        MasterToolItem("Incident Case Notebook", "aiops_notebook", "Pin diagnostic evidence, track P1–P4 incidents & export post-mortems"),
                        MasterToolItem("Offline Vendor CLI Cheat Sheets", "aiops_cheatsheets", "7 Platforms: Cisco, Junos, FortiOS, PAN-OS, RouterOS, Linux, PowerShell"),
                    )
                )
            )
        }
    }

    val currentTheme by viewModel.themePreferencesManager.themeMode.collectAsState()
    val currentBlur by viewModel.themePreferencesManager.blurIntensity.collectAsState()
    var showAppearanceSettings by remember { mutableStateOf(false) }

    val colors = LocalSlingerGlassColors.current

    val navItemColors = NavigationBarItemDefaults.colors(
        selectedIconColor = colors.accentCyan,
        selectedTextColor = colors.accentCyan,
        indicatorColor = colors.surfaceGlassElevated,
        unselectedIconColor = colors.textSecondary,
        unselectedTextColor = colors.textSecondary,
    )

    val navRailColors = NavigationRailItemDefaults.colors(
        selectedIconColor = colors.accentCyan,
        selectedTextColor = colors.accentCyan,
        indicatorColor = colors.surfaceGlassElevated,
        unselectedIconColor = colors.textSecondary,
        unselectedTextColor = colors.textSecondary,
    )

    Scaffold(
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surfaceGlass)
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    ) {
                        Text(
                            text = "ENTERWEB SLINGER",
                            color = colors.accentCyan,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        // Active Workspace Pill
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(colors.surfaceGlassElevated)
                                .border(1.dp, Color(activeWorkspace.colorHex).copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                                .clickable { showWorkspaceSwitcher = true }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(Color(activeWorkspace.colorHex))
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = activeWorkspace.clientCode,
                                color = colors.textPrimary,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Routing / Proxy active badge indicator
                    if (routingConfig.isRoutingModified) {
                        Box(
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(colors.accentAmber.copy(alpha = 0.15f))
                                .border(1.dp, colors.accentAmber, RoundedCornerShape(6.dp))
                                .clickable { navController.navigate("network_routing") }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(colors.accentAmber)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "ROUTING",
                                    color = colors.accentAmber,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }

                    // Settings & Readiness Center Button
                    IconButton(onClick = {
                        navController.navigate("settings_hub") {
                            launchSingleTop = true
                        }
                    }) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Settings Hub",
                            tint = colors.accentCyan,
                        )
                    }

                    IconButton(onClick = { viewModel.toggleQuickTheme() }) {
                        Icon(
                            imageVector = if (colors.isDark) Icons.Default.LightMode else Icons.Default.DarkMode,
                            contentDescription = "Quick Toggle Light/Dark Theme",
                            tint = colors.accentCyan,
                        )
                    }

                    IconButton(onClick = { showOmniPalette = true }) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search OmniPalette",
                            tint = colors.accentCyan,
                        )
                    }

                    IconButton(onClick = { showActiveSessionsDrawer = true }) {
                        BadgedBox(
                            badge = {
                                if (activeSessions.isNotEmpty()) {
                                    Badge { Text(text = "${activeSessions.size}") }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.List,
                                contentDescription = "Active Sessions",
                                tint = colors.textPrimary,
                            )
                        }
                    }
                }

                if (breadcrumbs.isNotEmpty()) {
                    EntityBreadcrumbBar(
                        breadcrumbs = breadcrumbs,
                        onEntityClick = { entity -> viewModel.selectEntity(entity) },
                        onClear = { viewModel.clearBreadcrumbs() }
                    )
                }
            }
        },
        bottomBar = {
            if (!isExpanded) {
                NavigationBar(
                    containerColor = colors.surfaceGlass,
                ) {
                    SlingerHub.entries.forEach { hub ->
                        NavigationBarItem(
                            selected = !isOnGlobalRoute && currentHub == hub,
                            onClick = { navigateToHub(hub) },
                            icon = { Icon(imageVector = hub.icon, contentDescription = hub.title) },
                            label = { Text(text = hub.title, fontSize = 10.sp) },
                            colors = navItemColors,
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(colors.backgroundStart, colors.backgroundEnd)
                    )
                )
        ) {
            if (isExpanded) {
                // Side Navigation Rail (Tablet / Foldable / DeX)
                NavigationRail(containerColor = colors.surfaceGlass) {
                    SlingerHub.entries.forEach { hub ->
                        NavigationRailItem(
                            selected = !isOnGlobalRoute && currentHub == hub,
                            onClick = { navigateToHub(hub) },
                            icon = { Icon(imageVector = hub.icon, contentDescription = hub.title) },
                            label = { Text(text = hub.title, fontSize = 10.sp) },
                            colors = navRailColors,
                        )
                    }
                }

                // Master Pane (Split-Pane Navigation on Expanded Screens)
                val masterSections = if (isOnGlobalRoute) listOf(MasterToolSection(tools = SYSTEM_MASTER_TOOLS)) else hubSections
                val masterHeader = if (isOnGlobalRoute) "SETTINGS & SYSTEM" else "${currentHub.title.uppercase()} HUB TOOLS"
                Column(
                    modifier = Modifier
                        .width(320.dp)
                        .fillMaxHeight()
                        .background(colors.surfaceGlass)
                        .border(1.dp, colors.borderHairline)
                        .padding(12.dp)
                ) {
                    Text(
                        text = masterHeader,
                        color = colors.accentCyan,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    LazyColumn {
                        masterSections.forEachIndexed { index, section ->
                            val sectionTitle = section.title
                            if (sectionTitle != null) {
                                item(key = "section_${currentHub.name}_$sectionTitle") {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = if (index == 0) 2.dp else 10.dp, bottom = 4.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            section.icon?.let { sectionIcon ->
                                                Icon(
                                                    imageVector = sectionIcon,
                                                    contentDescription = null,
                                                    tint = colors.accentCyan,
                                                    modifier = Modifier
                                                        .size(13.dp)
                                                        .padding(end = 0.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                            }
                                            Text(
                                                text = sectionTitle,
                                                color = colors.textSecondary,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = FontFamily.Monospace,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(3.dp))
                                        HorizontalDivider(color = colors.borderHairline, thickness = 1.dp)
                                    }
                                }
                            }
                            items(section.tools, key = { it.route }) { tool ->
                                val isSelected = currentRoute == tool.route
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 3.dp)
                                        .background(
                                            if (isSelected) colors.surfaceGlassElevated else colors.surfaceGlass,
                                            RoundedCornerShape(8.dp)
                                        )
                                        .border(
                                            1.dp,
                                            if (isSelected) colors.accentCyan else colors.borderHairline,
                                            RoundedCornerShape(8.dp)
                                        )
                                        .clickable {
                                            navController.navigate(tool.route) {
                                                launchSingleTop = true
                                            }
                                        }
                                        .padding(10.dp)
                                ) {
                                    Column {
                                        Text(
                                            text = tool.title,
                                            color = if (isSelected) colors.accentCyan else colors.textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = tool.description,
                                            color = colors.textSecondary,
                                            fontSize = 10.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Detail Pane: Active NavHost View
            Box(modifier = Modifier.weight(1f)) {
                NavHost(
                    navController = navController,
                    startDestination = SlingerHub.PULSE.graphRoute,
                    modifier = Modifier.fillMaxSize()
                ) {
                    // Hub 1: Pulse (Nested Graph)
                    navigation(startDestination = SlingerHub.PULSE.route, route = SlingerHub.PULSE.graphRoute) {
                        composable("pulse") {
                            PulseHubScreen(onToolSelected = { toolId -> navController.navigate(toolId) })
                        }
                        composable("pulse_dashboard") {
                            LiveNetworkDashboardScreen(
                                onOpenGatewayAdmin = { gatewayUrl ->
                                    val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, gatewayUrl.toUri()).apply {
                                        addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    try {
                                        context.startActivity(intent)
                                    } catch (e: kotlinx.coroutines.CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        `in`.enterweb.slinger.core.security.logging.SlingerLogger.w(
                                            hub = "PULSE",
                                            module = "AdaptiveShell",
                                            message = "No handler to open gateway admin URL: ${e.message}"
                                        )
                                    }
                                }
                            )
                        }
                        composable("pulse_charts") { SignalThroughputChartsScreen() }
                        composable("pulse_lan_scan") {
                            MultiProtocolLanScannerScreen(
                                onEntityClick = { entity ->
                                    viewModel.entityContextManager.recordEntity("LAN Scanner", entity)
                                    viewModel.selectEntity(entity)
                                }
                            )
                        }
                        composable("pulse_topology") {
                            NetworkTopologyMapScreen(
                                onEntityClick = { entity ->
                                    viewModel.entityContextManager.recordEntity("Topology Map", entity)
                                    viewModel.selectEntity(entity)
                                }
                            )
                        }
                        composable("pulse_speed") { SpeedBufferbloatTestScreen() }
                        composable("pulse_wifi_analyzer") { WifiChannelAnalyzerScreen() }
                        composable("pulse_heatmap") { FloorplanHeatmapScreen() }
                        composable("pulse_rf_telemetry") { BleCellularTelemetryScreen() }
                        composable("pulse_collectors") { LiveReceiversCollectorScreen() }
                        composable("pulse_siem") { SiemNmsQueryConsoleScreen() }
                        composable("pulse_nas_health") { PrinterNasBackupHealthScreen() }
                        composable("pulse_wifi7_mlo") { Wifi7MloInspectorScreen() }
                        composable("pulse_mdns_browser") {
                            MdnsBrowserScreen(
                                onEntityClick = { entity ->
                                    viewModel.entityContextManager.recordEntity("mDNS Browser", entity)
                                    viewModel.selectEntity(entity)
                                }
                            )
                        }
                        composable("pulse_ipv6_inspector") {
                            Ipv6PrefixInspectorScreen(
                                onEntityClick = { entity ->
                                    viewModel.entityContextManager.recordEntity("IPv6 Inspector", entity)
                                    viewModel.selectEntity(entity)
                                }
                            )
                        }
                    }

                    // Hub 2: Probe (Nested Graph)
                    navigation(startDestination = SlingerHub.PROBE.route, route = SlingerHub.PROBE.graphRoute) {
                        composable("probe") {
                            ProbeHubScreen(onToolSelected = { toolId -> navController.navigate(toolId) })
                        }
                        composable("probe_ping_mtr") { MultiProtocolPingMtrScreen() }
                        composable("probe_pmtu_iperf") { PmtuIperf3RacingScreen() }
                        composable("probe_dns_sec") { DnsWorkbenchDnssecScreen() }
                        composable("probe_email") { EmailDeliverabilitySuiteScreen() }
                        composable("probe_tls_grader") { TlsHttpSecurityGraderScreen() }
                        composable("probe_bgp_whois") { WhoisBgpPeeringHubScreen() }
                        composable("probe_core_protocols") { CoreProtocolProbesScreen() }
                        composable("probe_pcap") { PcapDissectorTcpViewScreen() }
                        composable("probe_pcap_tcpview") { PcapDissectorTcpViewScreen() }
                        composable("probe_calculators") { CalculatorsCryptoDataSuiteScreen() }
                        composable("probe_mac_lookup") {
                            MacVendorLookupScreen(
                                onEntityClick = { entity ->
                                    viewModel.entityContextManager.recordEntity("MAC Lookup", entity)
                                    viewModel.selectEntity(entity)
                                }
                            )
                        }
                        composable("probe_captive_portal") { CaptivePortalDebuggerScreen() }
                        composable("probe_physical_rack") { PhysicalRackCalculatorsScreen() }
                    }

                    // Hub 3: Operate (Nested Graph)
                    navigation(startDestination = SlingerHub.OPERATE.route, route = SlingerHub.OPERATE.graphRoute) {
                        composable("operate") {
                            OperateHubScreen(onToolSelected = { toolId -> navController.navigate(toolId) })
                        }
                        composable("operate_inventory") {
                            OperateInventoryScreen(
                                onLaunchSsh = { _, _ -> navController.navigate("operate_terminal") },
                                onLaunchSftp = { _, _ -> navController.navigate("operate_files_staging") },
                                onLaunchRdp = { _, _ -> navController.navigate("operate_vnc_mikrotik") },
                                onDeepInspect = { _ -> navController.navigate("operate_deep_inspector") }
                            )
                        }
                        composable("operate_deep_inspector") {
                            DeepDeviceInspectorScreen(onNavigateToTopology = { navController.navigate("pulse_topology") })
                        }
                        composable("operate_terminal") { TerminalSerialConsoleScreen() }
                        composable("operate_ssh") { TerminalSerialConsoleScreen() }
                        composable("operate_batch") { BatchAutomationScreen() }
                        composable("operate_vnc_mikrotik") { RouterOsRemoteDesktopScreen() }
                        composable("operate_files_staging") { FileManagerStagingWolScreen() }
                        composable("operate_ad") { ActiveDirectorySuiteScreen() }
                        composable("operate_servers_snmp") { ServerAdminSnmpAuditScreen() }
                        composable("operate_config_backup") { DeviceConfigBackupScreen() }
                        composable("operate_bmc_cloud") { BmcHypervisorsContainersScreen() }
                        composable("operate_netdevops_itsm") { ApiNetDevOpsDcimScreen() }
                        composable("operate_termux") { TermuxBridgeScreen() }
                        composable("aiops_companion") { CompanionAgentPanelScreen() }
                    }

                    // Hub 4: Defend (Nested Graph)
                    navigation(startDestination = SlingerHub.DEFEND.route, route = SlingerHub.DEFEND.graphRoute) {
                        composable("defend") {
                            DefendHubScreen(onToolSelected = { toolId -> navController.navigate(toolId) })
                        }
                        composable("defend_vpn") { VpnWorkbenchGatewayProbesScreen() }
                        composable("defend_firewall") { FirewallHubCloudControllersScreen() }
                        composable("defend_port_recon") { PortScannerAttackSurfaceScreen() }
                        composable("pulse_intrusion") { IntrusionUptimeMonitorScreen() }
                        composable("defend_aaa_wireless") { WirelessAuditAaaLabScreen() }
                        composable("defend_zerotrust") { ZeroTrustOverlayDiagnosticsScreen(overlayEngine = viewModel.zeroTrustOverlayEngine) }
                        composable("defend_audit_log") { AuditLogViewerScreen(auditLogRepository = viewModel.auditLogRepository) }
                    }

                    // Hub 5: AIOps (Nested Graph)
                    navigation(startDestination = SlingerHub.AIOPS.route, route = SlingerHub.AIOPS.graphRoute) {
                        composable("aiops") {
                            AIOpsHubScreen(onToolSelected = { toolId -> navController.navigate(toolId) })
                        }
                        composable("aiops_copilot") {
                            ReActAgentCopilotScreen(
                                onNavigateToTranslator = { _ -> navController.navigate("aiops_translator") },
                                onNavigateToLogs = { navController.navigate("diagnostic_logs") { launchSingleTop = true } }
                            )
                        }
                        composable("aiops_vision_voice") {
                            MultimodalOcrVoiceModeScreen(
                                onNavigateToCopilotChat = { query ->
                                    navController.navigate("aiops_copilot")
                                },
                                onNavigateToTool = { route ->
                                    navController.navigate(route)
                                }
                            )
                        }
                        composable("aiops_translator") {
                            ConfigTranslatorHealthPostMortemScreen(
                                onNavigateToCopilotChat = { query ->
                                    navController.navigate("aiops_copilot")
                                }
                            )
                        }
                        composable("aiops_notebook") {
                            IncidentCaseNotebookScreen(
                                incidentRepository = viewModel.incidentCaseRepository,
                                onNavigateToCopilotChat = { query ->
                                    navController.navigate("aiops_copilot")
                                }
                            )
                        }
                        composable("aiops_cheatsheets") {
                            VendorCliCheatSheetsScreen(
                                onExplainInChat = { cmd, vendor ->
                                    navController.navigate("aiops_copilot")
                                }
                            )
                        }
                    }

                    // Settings & Core Platform Global Routes (isolated from hub back stacks)
                    composable("settings_hub") {
                        SettingsHubScreen(
                            readinessRepository = viewModel.permissionReadinessRepository,
                            workspaceManager = viewModel.workspaceManager,
                            onNavigateBack = { navController.popBackStack() },
                            onOpenAppearance = { showAppearanceSettings = true },
                            onOpenPassphrase = { showChangePassphraseSheet = true },
                            onNavigateWorkspaces = { navController.navigate("workspaces") { launchSingleTop = true } },
                            onNavigateBackupRestore = { navController.navigate("backup_restore") { launchSingleTop = true } },
                            onNavigateOfflineAssets = { navController.navigate("offline_assets") { launchSingleTop = true } },
                            onNavigateNetworkRouting = { navController.navigate("network_routing") { launchSingleTop = true } },
                            onNavigateDiagnosticLogs = { navController.navigate("diagnostic_logs") { launchSingleTop = true } },
                            onOpenAboutPrivacy = {
                                val intent = android.content.Intent(
                                    android.content.Intent.ACTION_VIEW,
                                    "https://enterweb.in/app-privacy-policy".toUri()
                                )
                                try {
                                    context.startActivity(intent)
                                } catch (e: kotlinx.coroutines.CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    `in`.enterweb.slinger.core.security.logging.SlingerLogger.w(
                                        hub = "SYSTEM",
                                        module = "AdaptiveShell",
                                        message = "No handler to open privacy URL: ${e.message}"
                                    )
                                }
                            }
                        )
                    }
                    composable("diagnostic_logs") {
                        `in`.enterweb.slinger.settings.DiagnosticLogScreen(
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }
                    composable("workspaces") {
                        WorkspaceManagementScreen(
                            workspaceManager = viewModel.workspaceManager,
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }
                    composable("backup_restore") {
                        BackupRestoreScreen(
                            backupManager = viewModel.slingerBackupManager,
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }
                    composable("offline_assets") {
                        OfflineAssetManagerScreen(
                            assetManager = viewModel.offlineAssetManager,
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }
                    composable("network_routing") {
                        NetworkRoutingScreen(
                            routingProvider = viewModel.networkBindingProvider,
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }

                    // Macro & Reporting Routes
                    composable("runbook_builder") {
                        LaunchedEffect(Unit) {
                            showRunbookBuilder = true
                            navController.popBackStack()
                        }
                    }
                    composable("universal_exporter") {
                        LaunchedEffect(Unit) {
                            showReportExporter = true
                            navController.popBackStack()
                        }
                    }
                }
            }
        }
    }

    // Overlays strictly conditionally composed (if open)
    if (showWorkspaceSwitcher) {
        WorkspaceSwitcherSheet(
            workspaceManager = viewModel.workspaceManager,
            onManageWorkspaces = {
                showWorkspaceSwitcher = false
                navController.navigate("workspaces")
            },
            onDismiss = { showWorkspaceSwitcher = false }
        )
    }

    if (showAppearanceSettings) {
        AppearanceSettingsSheet(
            currentTheme = currentTheme,
            currentBlur = currentBlur,
            onSelectTheme = { viewModel.setThemeMode(it) },
            onSelectBlur = { viewModel.setBlurIntensity(it) },
            onDismiss = { showAppearanceSettings = false }
        )
    }

    if (showOmniPalette) {
        OmniPalette(
            searchEngine = viewModel.omniSearchEngine,
            onResultSelected = { result ->
                when (result.route) {
                    "runbook_builder" -> showRunbookBuilder = true
                    "universal_exporter" -> showReportExporter = true
                    "change_passphrase" -> showChangePassphraseSheet = true
                    "appearance_settings" -> showAppearanceSettings = true
                    else -> navController.navigate(result.route)
                }
                showOmniPalette = false
            },
            onDismiss = { showOmniPalette = false }
        )
    }

    if (showActiveSessionsDrawer) {
        ActiveSessionsDrawer(
            sessions = activeSessions,
            onSelectSession = { sessionId ->
                val session = activeSessions.firstOrNull { it.sessionId == sessionId }
                if (session != null) {
                    val targetRoute = when (session.sessionType) {
                        is SessionType.SshTerminal, is SessionType.SshPortForwarding, is SessionType.UsbSerial, is SessionType.LocalShell, is SessionType.Telnet -> "operate_terminal"
                        is SessionType.RemoteDesktop -> "operate_vnc_mikrotik"
                        is SessionType.TermuxSsh -> "operate_termux"
                        is SessionType.ContinuousMtr -> "probe_ping_mtr"
                        is SessionType.IPerf3Run -> "probe_pmtu_iperf"
                        is SessionType.PcapCapture -> "probe_pcap"
                        is SessionType.VpnTunnel -> "defend_vpn"
                        is SessionType.StagingServer -> "operate_files_staging"
                        is SessionType.TelemetryListener -> "pulse_collectors"
                    }
                    navController.navigate(targetRoute)
                }
                showActiveSessionsDrawer = false
            },
            onCloseSession = { sessionId ->
                viewModel.closeSession(sessionId)
            },
            onDismiss = { showActiveSessionsDrawer = false }
        )
    }

    if (showRunbookBuilder) {
        RunbookBuilderSheet(
            runbookExecutor = viewModel.runbookExecutor,
            onExportReport = { report ->
                pendingExportReport = report
                showReportExporter = true
                showRunbookBuilder = false
            },
            onDismiss = { showRunbookBuilder = false }
        )
    }

    if (showReportExporter) {
        UniversalReportExporterSheet(
            onDocumentCreated = { uri, format ->
                pendingExportReport?.let { report ->
                    val exportFormat = runCatching { `in`.enterweb.slinger.core.data.export.ExportFormat.valueOf(format.name) }.getOrDefault(`in`.enterweb.slinger.core.data.export.ExportFormat.MARKDOWN)
                    viewModel.exportRunbookReport(uri, exportFormat, report)
                }
                showReportExporter = false
            },
            onDismiss = { showReportExporter = false }
        )
    }

    if (showChangePassphraseSheet) {
        ChangePassphraseSheet(
            onChangePassphrase = { current, new ->
                viewModel.changeMasterPassphrase(current, new)
            },
            onDismiss = { showChangePassphraseSheet = false }
        )
    }

    selectedEntity?.let { entity ->
        val compatibleTools = remember(entity) {
            viewModel.entityContextManager.getCompatibleTools(entity)
        }
        EntityActionSheet(
            entity = entity,
            compatibleTools = compatibleTools,
            onSelectTool = { tool ->
                navController.navigate(tool.route)
                viewModel.selectEntity(null)
            },
            onDismiss = { viewModel.selectEntity(null) }
        )
    }

    // Global Biometric Write-Gate Modal covering Operate, Defend, and AIOps (incl. Voice Rack Mode)
    val pendingWriteGate by viewModel.writeGateController.pendingAction.collectAsState()
    val hostContext = LocalContext.current
    pendingWriteGate?.let { action ->
        BiometricWriteGateModal(
            action = action,
            onConfirm = {
                val activity = hostContext as? FragmentActivity
                if (activity == null) {
                    viewModel.writeGateController.rejectCurrentAction("Biometric host activity unavailable.")
                    return@BiometricWriteGateModal
                }
                val executor = ContextCompat.getMainExecutor(activity)
                val promptInfo = BiometricPrompt.PromptInfo.Builder()
                    .setTitle("Approve Write-Gate Action")
                    .setSubtitle(action.title)
                    .setAllowedAuthenticators(
                        BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
                    )
                    .build()
                val prompt = BiometricPrompt(
                    activity,
                    executor,
                    object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                            super.onAuthenticationSucceeded(result)
                            val diffHash = WriteGateControllerImpl.computeDiffHash(action.proposedDiff)
                            viewModel.writeGateController.approveCurrentAction(diffHash)
                        }

                        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                            super.onAuthenticationError(errorCode, errString)
                            if (errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                                errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                                errorCode == BiometricPrompt.ERROR_CANCELED
                            ) {
                                viewModel.writeGateController.cancelCurrentAction()
                            } else {
                                viewModel.writeGateController.rejectCurrentAction(errString.toString())
                            }
                        }
                    }
                )
                prompt.authenticate(promptInfo)
            },
            onDismiss = { viewModel.writeGateController.cancelCurrentAction() }
        )
    }
}
