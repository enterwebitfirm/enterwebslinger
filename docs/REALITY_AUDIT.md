# Enterweb Slinger — Reality Audit Report

This audit documents the current state of every tool screen across `:feature:pulse`, `:feature:probe`, `:feature:operate`, `:feature:defend`, and `:feature:aiops`.

## Tool Screen Audit Matrix

| Tool Screen | File Path | Status | Missing Dependency / Permission / Wiring (Android 17 / API 37) |
|---|---|---|---|
| **Live Network Dashboard** | `feature/pulse/src/main/kotlin/in/enterweb/slinger/feature/pulse/tools/LiveNetworkDashboardScreen.kt` | `DEMO_DATA` | Unwired to `ConnectivityManager` / `WifiManager`; requires `ACCESS_FINE_LOCATION`, `ACCESS_WIFI_STATE`, `ACCESS_LOCAL_NETWORK`. |
| **Signal & Throughput Charts** | `feature/pulse/src/main/kotlin/in/enterweb/slinger/feature/pulse/tools/SignalThroughputChartsScreen.kt` | `DEMO_DATA` | Hardcoded RSSI/TxRx floats; requires polling loop on `WifiManager` / `TrafficStats`. |
| **Multi-Protocol LAN Scanner** | `feature/pulse/src/main/kotlin/in/enterweb/slinger/feature/pulse/tools/MultiProtocolLanScannerScreen.kt` | `REAL` | UI displays static host list; underlying `LanScannerEngine` runs real `InetAddress.isReachable` / `Socket` probes; requires `ACCESS_LOCAL_NETWORK`, `ACCESS_FINE_LOCATION`. |
| **Interactive Topology Map** | `feature/pulse/src/main/kotlin/in/enterweb/slinger/feature/pulse/tools/NetworkTopologyMapScreen.kt` | `DEMO_DATA` | Static Canvas drawing; unwired to `TopologyEngine.generateGraph()`. |
| **Speed & Bufferbloat Test** | `feature/pulse/src/main/kotlin/in/enterweb/slinger/feature/pulse/tools/SpeedBufferbloatTestScreen.kt` | `BROKEN/UNWIRED` | Start button has empty `onClick = { }`; unwired to `BufferbloatEngine` / TCP speed test sockets. |
| **Wi-Fi Channel Analyzer** | `feature/pulse/src/main/kotlin/in/enterweb/slinger/feature/pulse/tools/WifiChannelAnalyzerScreen.kt` | `DEMO_DATA` | Hardcoded roaming events & recommendations; requires `ACCESS_FINE_LOCATION`, `NEARBY_WIFI_DEVICES`, `WifiManager.getScanResults()`. |
| **Floorplan RF Heatmap** | `feature/pulse/src/main/kotlin/in/enterweb/slinger/feature/pulse/tools/FloorplanHeatmapScreen.kt` | `BROKEN/UNWIRED` | Record walk point button has empty `onClick = { }`; Canvas gesture callbacks unwired to `HeatmapEngine`. |
| **BLE & Cellular Telemetry** | `feature/pulse/src/main/kotlin/in/enterweb/slinger/feature/pulse/tools/BleCellularTelemetryScreen.kt` | `DEMO_DATA` | Hardcoded 5G NR / Eddystone metrics; requires `READ_PHONE_STATE`, `ACCESS_FINE_LOCATION`, `BLUETOOTH_SCAN`, `TelephonyManager.getAllCellInfo()`. |
| **Intrusion & Host Watcher** | `feature/pulse/src/main/kotlin/in/enterweb/slinger/feature/pulse/tools/IntrusionUptimeMonitorScreen.kt` | `DEMO_DATA` | Hardcoded target list; unwired to `CollectorService` / `LanIntrusionWorker` WorkManager. |
| **Syslog, SNMP & NetFlow Collectors** | `feature/pulse/src/main/kotlin/in/enterweb/slinger/feature/pulse/tools/LiveReceiversCollectorScreen.kt` | `DEMO_DATA` | Hardcoded log strings; unwired to `CollectorService` DatagramSockets (UDP 1514/1162); requires `INTERNET`, `ACCESS_LOCAL_NETWORK`. |
| **SIEM & NMS Query Console** | `feature/pulse/src/main/kotlin/in/enterweb/slinger/feature/pulse/tools/SiemNmsQueryConsoleScreen.kt` | `BROKEN/UNWIRED` | Execute query button has empty `onClick = { }`; unwired to `NmsClient` / Ktor HTTP client. |
| **Printer, NAS & Backup Health** | `feature/pulse/src/main/kotlin/in/enterweb/slinger/feature/pulse/tools/PrinterNasBackupHealthScreen.kt` | `DEMO_DATA` | Hardcoded RAID/Veeam status cards; unwired to SNMP / REST health clients. |
| **Multi-Protocol Ping & WinMTR** | `feature/probe/src/main/kotlin/in/enterweb/slinger/feature/probe/tools/MultiProtocolPingMtrScreen.kt` | `BROKEN/UNWIRED` | Start trace button has empty `onClick = { }`; unwired to `PingMtrEngine.pingHost()` / `runMtr()`. |
| **Path MTU & iPerf3 Client** | `feature/probe/src/main/kotlin/in/enterweb/slinger/feature/probe/tools/PmtuIperf3RacingScreen.kt` | `BROKEN/UNWIRED` | Run iPerf3 button has empty `onClick = { }`; unwired to `PmtuIperf3Engine.discoverPmtu()`. |
| **DNS & DNSSEC Workbench** | `feature/probe/src/main/kotlin/in/enterweb/slinger/feature/probe/tools/DnsWorkbenchDnssecScreen.kt` | `DEMO_DATA` | Hardcoded A/AAAA/MX/TXT records; unwired to `DnssecEngine.validateDnssec()`. |
| **Email Deliverability Suite** | `feature/probe/src/main/kotlin/in/enterweb/slinger/feature/probe/tools/EmailDeliverabilitySuiteScreen.kt` | `DEMO_DATA` | Hardcoded SPF/DMARC cards; unwired to `EmailDeliverabilityEngine.auditSpf()`. |
| **TLS & HTTP Security Grader** | `feature/probe/src/main/kotlin/in/enterweb/slinger/feature/probe/tools/TlsHttpSecurityGraderScreen.kt` | `DEMO_DATA` | Hardcoded Grade A+ TLS metrics; unwired to `TlsGraderEngine.gradeEndpoint()`. |
| **WHOIS, BGP & ISP Peering Hub** | `feature/probe/src/main/kotlin/in/enterweb/slinger/feature/probe/tools/WhoisBgpPeeringHubScreen.kt` | `DEMO_DATA` | Hardcoded AS13335 details; unwired to `BgpWhoisEngine.getAsnDetails()`. |
| **Core Protocol Probes** | `feature/probe/src/main/kotlin/in/enterweb/slinger/feature/probe/tools/CoreProtocolProbesScreen.kt` | `DEMO_DATA` | Hardcoded DHCP options & MOS score; unwired to `CoreProtocolEngine`. |
| **PCAP Dissector & TCPView** | `feature/probe/src/main/kotlin/in/enterweb/slinger/feature/probe/tools/PcapDissectorTcpViewScreen.kt` | `DEMO_DATA` | Hardcoded packet list; unwired to `PcapDissectorEngine`. |
| **Calculators & Crypto Suite** | `feature/probe/src/main/kotlin/in/enterweb/slinger/feature/probe/tools/CalculatorsCryptoDataSuiteScreen.kt` | `DEMO_DATA` | Hardcoded CIDR & SFP metrics; unwired to `CalculatorsCryptoEngine`. |
| **SSHv2 & USB Serial Console** | `feature/operate/src/main/kotlin/in/enterweb/slinger/feature/operate/tools/TerminalSerialConsoleScreen.kt` | `DEMO_DATA` | Hardcoded Cisco IOS terminal output & break button; requires `android.hardware.usb.host` feature, USB OTG serial / SSHJ driver wiring. |
| **SSH Batch Automation** | `feature/operate/src/main/kotlin/in/enterweb/slinger/feature/operate/tools/BatchAutomationScreen.kt` | `BROKEN/UNWIRED` | Execute batch button has empty `onClick = { }`; unwired to `WriteGateController` / `BatchAutomationEngine`. |
| **MikroTik API & Remote Desktop** | `feature/operate/src/main/kotlin/in/enterweb/slinger/feature/operate/tools/RouterOsRemoteDesktopScreen.kt` | `DEMO_DATA` | Hardcoded CCR2004 card; unwired to `MikroTikVncEngine`. |
| **File Manager & Staging** | `feature/operate/src/main/kotlin/in/enterweb/slinger/feature/operate/tools/FileManagerStagingWolScreen.kt` | `DEMO_DATA` | Switches toggle local UI boolean state only; unwired to `FileManagerStagingEngine` (local TFTP/HTTP socket servers). |
| **Active Directory Suite** | `feature/operate/src/main/kotlin/in/enterweb/slinger/feature/operate/tools/ActiveDirectorySuiteScreen.kt` | `BROKEN/UNWIRED` | Unlock account button has empty `onClick = { }`; unwired to `ActiveDirectoryEngine` / UnboundID LDAP SDK (LDAPS port 636). |
| **Server Admin & SNMP Audit** | `feature/operate/src/main/kotlin/in/enterweb/slinger/feature/operate/tools/ServerAdminSnmpAuditScreen.kt` | `DEMO_DATA` | Hardcoded switch port card; unwired to `ServerAdminEngine` / SNMP4J. |
| **BMC, Hypervisors & Containers** | `feature/operate/src/main/kotlin/in/enterweb/slinger/feature/operate/tools/BmcHypervisorsContainersScreen.kt` | `DEMO_DATA` | Hardcoded Dell iDRAC9 card; unwired to `BmcCloudContainerEngine`. |
| **API, NetDevOps & DCIM** | `feature/operate/src/main/kotlin/in/enterweb/slinger/feature/operate/tools/ApiNetDevOpsDcimScreen.kt` | `DEMO_DATA` | Hardcoded NetBox card; unwired to `NetDevOpsEngine`. |
| **Multi-Protocol VPN Workbench** | `feature/defend/src/main/kotlin/in/enterweb/slinger/feature/defend/tools/VpnWorkbenchGatewayProbesScreen.kt` | `BROKEN/UNWIRED` | Generate keypair button has empty `onClick = { }`; unwired to `VpnEngine` / WireGuard `tunnel` library. |
| **Multi-Vendor Firewall Hub** | `feature/defend/src/main/kotlin/in/enterweb/slinger/feature/defend/tools/FirewallHubCloudControllersScreen.kt` | `DEMO_DATA` | Hardcoded PA-3220 policy card; unwired to `FirewallEngine`. |
| **Port Scanner & Attack Surface** | `feature/defend/src/main/kotlin/in/enterweb/slinger/feature/defend/tools/PortScannerAttackSurfaceScreen.kt` | `BROKEN/UNWIRED` | Query Shodan/Censys button has empty `onClick = { }`; unwired to `PortScanReconEngine`. |
| **Wireless, ONVIF & AAA Lab** | `feature/defend/src/main/kotlin/in/enterweb/slinger/feature/defend/tools/WirelessAuditAaaLabScreen.kt` | `DEMO_DATA` | Hardcoded RADIUS EAP-TLS card; unwired to `WirelessAaaEngine`. |
| **ReAct Agent & Copilot** | `feature/aiops/src/main/kotlin/in/enterweb/slinger/feature/aiops/tools/ReActAgentCopilotScreen.kt` | `BROKEN/UNWIRED` | Execute ReAct diagnostic button has empty `onClick = { }`; unwired to `AiOpsViewModel.runDiagnostic()` / `ReActAgentEngine`. |
| **Multimodal Vision & Voice** | `feature/aiops/src/main/kotlin/in/enterweb/slinger/feature/aiops/tools/MultimodalOcrVoiceModeScreen.kt` | `BROKEN/UNWIRED` | Scan with camera button has empty `onClick = { }`; requires `CAMERA`, `RECORD_AUDIO` permissions; unwired to ML Kit / `MultimodalVisionVoiceEngine`. |
| **Config Translator & Post-Mortem** | `feature/aiops/src/main/kotlin/in/enterweb/slinger/feature/aiops/tools/ConfigTranslatorHealthPostMortemScreen.kt` | `BROKEN/UNWIRED` | Generate PDF post-mortem button has empty `onClick = { }`; unwired to `ConfigTranslatorEngine`. |
| **Go Companion Agent Panel** | `feature/aiops/src/main/kotlin/in/enterweb/slinger/feature/aiops/tools/CompanionAgentPanelScreen.kt` | `BROKEN/UNWIRED` | Trigger tcpdump button has empty `onClick = { }`; unwired to mTLS 1.3 Go Companion Agent socket. |

## Audit Summary Statistics

- **Total Tool Screens Audited:** 37
- **`REAL` (Real Socket / System Engine Execution):** 1 (Multi-Protocol LAN Scanner)
- **`DEMO_DATA` (Static Cards / Sample Metric Lists):** 21
- **`BROKEN/UNWIRED` (Empty `onClick` Action Handlers / Unconnected ViewModels):** 15
