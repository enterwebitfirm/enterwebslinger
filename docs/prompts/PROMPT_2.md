# Prompt 2: Complete UI, UX & Adaptive NOC Design System (Android Studio Agent)

> **How to run in Android Studio:** After Phase 1 finishes with a green `./gradlew assembleDebug`, paste this prompt into the built-in **Agent** panel. The Agent will build all Compose screens directly into your modules, add multi-device `@Preview` annotations for Android Studio's Preview pane, and verify compilation.

---

~~~markdown
/plan @GEMINI.md @docs/PRD_Enterweb_Slinger.md

Continue building **Enterweb Slinger** (`in.enterweb.slinger`) directly on top of the verified Phase 1 modules, routes, and contracts.

This is **Phase 2 of 4: Complete UI, UX & Adaptive NOC Design System**. Build the full Material 3 NOC Dark Mode design system, Adaptive Phone/Tablet/DeX shell, Authentication & Vault UX screens, and complete interactive Jetpack Compose UIs for **every hub and every tool** using cleanly hoisted `UiState` data classes and realistic NOC preview/mock data so every screen renders cleanly and is 100% navigable. Wire UI callbacks cleanly to ViewModel method stubs ready for Phase 3 (Working Logic) and Phase 4 (Authentication).

### 1. NOC Dark Mode Design System (`:core:designsystem`)
- **Color Palette:** Deep slate/charcoal surfaces (`#0B0F14` base, `#111822` surface, `#1A2332` elevated cards, `#273449` hairline borders, `#F8FAFC` primary text, `#94A3B8` muted text) with Cyan (`#00E5FF`) active telemetry, Emerald (`#10B981`) healthy, Amber (`#F59E0B`) warning/rate-limited, and Crimson Red (`#EF4444`) critical/write-gate accents.
- **Typography:** Clean geometric sans-serif paired with tabular monospace (`JetBrains Mono` / `Roboto Mono`) for IPs, CIDRs, MACs, hex dumps, syslogs, packet dissections, and VT100 terminal views.
- **Reusable NOC Components:** Status badges, 0–100 health radial gauges, 60/120 FPS Jetpack Compose Canvas sparkline/rolling chart components, clickable monospace **Entity Chips** (triggering Contextual Entity Tool Chaining), **Biometric Write-Gate Diff Modal**, **Universal Report Export Bottom Sheet** (PDF, Markdown, HTML, CSV, JSON, LDIF, `.pcap`), and **Android 17 Local Network Permission Banner & EPERM Recovery Dialog**. Use Material Vector Icons exclusively (zero emojis).

### 2. Adaptive Shell, Cross-App UX & Auth Screens (`:app` & `:feature:auth`)
- **Authentication & Vault UI (`:feature:auth`):**
  1. First-Run Vault Setup screen (Master Passphrase creation + strength meter, Biometric enrollment toggle, optional Enterprise OIDC/SSO toggle, StrongBox badge).
  2. Biometric & Passphrase Lock Screen (BiometricPrompt CTA, passphrase fallback, lockout countdown banner, hardware-encryption indicator).
  3. Enterprise SSO & RBAC Profile Sheet (Optional Entra ID / Google Workspace / Okta sign-in, active role badge: `READ_ONLY_AUDITOR` / `FIELD_OPERATOR` / `NETWORK_ADMIN`, auto-lock timeout picker).
  4. Tier-4 mTLS Companion Agent Pairing UI (QR/fingerprint verification sheet, client cert badge, jump-host latency).
- **Adaptive Phone & Tablet Shell (`:app`):** Transitions seamlessly between a **5-Hub Bottom Navigation Bar** on compact phones and a **Side Navigation Rail + Master-Detail Split-Pane** layout on tablets, foldables, and Samsung DeX (with `Ctrl+K` hardware keyboard shortcut handler).
- **Universal Command Palette (OmniPalette):** Global search overlay with instant fuzzy results across all tools, saved profiles, slash commands, and auto-detected clipboard entity action pills (IP, CIDR, MAC, domain, ASN).
- **Active Sessions Drawer:** Persistent drawer displaying live badges and zero-loss switching across active SSH/Serial terminals, MTR/iPerf3 runs, PCAP captures, VPN tunnels, and Pocket Staging Servers.
- **Contextual Entity Breadcrumb Trail:** Persistent clickable breadcrumb bar showing chained investigations (e.g., `LAN Scan -> 10.0.10.42 -> Port Scan -> SSH`).
- **Visual Runbook & Macro Engine UI:** Step-chaining builder for read-only diagnostic macros (e.g., Branch Outage Triage) plus a unified multi-tool bundle report viewer.
- **Glance Widget & Quick Settings Tile UI (`:app`):** Gateway Latency + Subnet Health Glance widget composables and Quick Settings tile state descriptors (VPN, PCAP, Staging Servers, AI Voice Mode).

### 3. Complete Screen & Tool UIs Across All 5 Hubs
Build categorized hub landing dashboards (quick-status KPIs + tool cards) and full interactive detail screens for every tool:

- **Hub 1 — Pulse (`:feature:pulse`):**
  1. Live Network & Interface Dashboard (Wi-Fi + USB-C Ethernet: SSID, BSSID, link speed, WAN/LAN IPv4/IPv6, CIDR, gateway, DNS, DHCP options) + One-Tap Gateway Admin Launcher.
  2. Real-Time 60-Second Wi-Fi RSSI & Interface Byte-Rate Charts (Canvas 60/120 FPS).
  3. Multi-Protocol LAN Scanner (IP, MAC, OUI vendor badge, mDNS/UPnP/NetBIOS tags, custom nickname editor).
  4. Interactive Network Topology Map (pinch-zoom canvas, force-directed vs. hierarchical toggle, node inspector sheet).
  5. Internet Speed & Bufferbloat Test (throughput gauges + unloaded vs. loaded latency grade A+ to F).
  6. Wi-Fi Scanner & 2.4/5/6 GHz Channel Congestion Analyzer (channel overlap curve + optimal channel banner) & Wi-Fi Roaming Event Monitor timeline.
  7. Floorplan RF Heatmap & Step-Walk Survey (floorplan import, sensor walk-points, 2D RSSI gradient overlay).
  8. BLE & Cellular RF Telemetry (BLE beacon list + LTE/5G PCI, EARFCN/ARFCN, RSRP, RSRQ gauges).
  9. 24/7 LAN Intrusion & WAN Outage Monitor + Host Watcher / Uptime Monitor dashboard.
  10. Live Receivers & Collectors: Syslog Receiver (RFC 3164/5424 severity/facility filters), SNMP Trap & Inform Receiver, and NetFlow/IPFIX/sFlow Collector (top talkers & port breakdown).
  11. SIEM & NMS Query Console (LibreNMS, Zabbix, Prometheus PromQL, Splunk SPL, Sentinel KQL, Elastic, Wazuh, Graylog, Loki LogQL selector + query editor + results table).
  12. Printer, NAS & Backup Health Monitor (toner/jam bars, Synology/TrueNAS/QNAP RAID/SMART, Veeam/Proxmox jobs).

- **Hub 2 — Probe (`:feature:probe`):**
  1. Multi-Protocol Ping (ICMP/TCP/HTTP, TTL, jitter, min/avg/max/loss, live chart) & Continuous WinMTR/Traceroute hop table (Welford stats highlighting ICMP rate-limiting vs. true loss).
  2. Path MTU Discovery (576–9000 binary search + TCP MSS clamp badge), iPerf3 Throughput & Jitter Client, and ALPN / Happy Eyeballs IPv4-vs-IPv6 racing visualizer.
  3. DNS, DoH & DoT Workbench (record chips + multi-resolver benchmark table) & DNSSEC Chain-of-Trust tree visualizer (Root -> Authoritative DS/DNSKEY/RRSIG/NSEC3).
  4. Email Deliverability Suite (SPF 10-lookup counter, DKIM/DMARC/BIMI/MTA-STS scorecard, 50+ RBL matrix, STARTTLS banner, header relay delay waterfall).
  5. TLS & HTTP Security Grader (A+ to F grade, TLS 1.0–1.3 matrix, X.509 cert chain viewer, OCSP & HSTS/CSP/XFO checklist).
  6. WHOIS, BGP & ISP Peering Hub (WHOIS, BGP peer probe, Patricia Trie validation, RPKI ROA, RIPEstat/BGPlay, PeeringDB, IRR prefix-list generator, RIPE Atlas triggers).
  7. Core Infrastructure Protocol Probes (DHCP Discover options, NTP/ToD offset, SIP OPTIONS, VoIP MOS gauge, TR-069/TR-369 ACS).
  8. Wireshark-Grade PCAP Dissector (display filter bar, color-coded packet list, L2–L7/GRE/VXLAN/MPLS protocol tree, hex/ASCII pane, Follow Stream & TLS SNI/JA4 drawer) & Per-App Live Socket Monitor (TCPView).
  9. IP, Tunnel & MAC Calculators (IPv4 CIDR/VLSM, IPv6, GRE/VXLAN/IPSec/WireGuard MSS & AllowedIPs, MAC OUI/randomized), Optical Fiber & OTDR `.sor` trace viewer (link budget, dBm/mW, SFP DOM), and PKI/Crypto/Data Utilities (CSR/Cert/Ed25519/RSA, TOTP, PEM/PKCS#12, JWT, JQ/YQ/Regex/TextFSM).

- **Hub 3 — Operate (`:feature:operate`):**
  1. Interactive SSHv2 & Telnet Terminal + USB-OTG Serial Console (multi-tab VT100/ANSI pane, extra-key bar: Ctrl/Esc/Tab/Arrows/250ms ROMMON Break, baud controls, snippet drawer, Cisco IOS/NX-OS show parser).
  2. Concurrent SSH Batch Automation (host group picker, Jinja template editor, per-host Myers diff viewer, biometric write-gate CTA).
  3. MikroTik RouterOS API & MNDP Console + Remote Desktop Client (pure-Kotlin VNC/RFB & Apache Guacamole touch trackpad + special keys).
  4. Unified File & Shared Folder Manager (FTP/FTPS/SFTP/SCP/SMB2-3/WebDAV/NFS/Local + resumable transfer queue), Pocket Staging Servers panel (TFTP 6969, FTP/FTPS 2121, HTTP/HTTPS 8080, DHCP 1067 toggles + live logs), and Wake-on-LAN Manager.
  5. Active Directory (AD DS) Management Suite (OU tree, user/group/computer cards, unlock & UTF-16LE password reset dialogs, masked LAPS/BitLocker revealers, DC replication & FSMO roles).
  6. Windows & Linux Server Admin (WinRM/PowerShell, services/event logs; SSH Linux systemd, live journalctl tail, `ss`/`lsof`) & SNMP Workstation / Switch Port Audit matrix (VLAN, PoE draw, error counters).
  7. Data Center BMC (Redfish/IPMI thermals & power/PXE), Hypervisors (Proxmox/ESXi/Hyper-V), Cisco UC (SIP trunks/DSPs), Containers & Cloud Quick-Ops (Docker/K8s pods/logs/exec + AWS/Azure/Entra ID/GCP/Cloudflare), and Database Quick-Admin (PostgreSQL/MySQL/MSSQL/Redis).
  8. API, IoT & NetDevOps Workbench (REST, RESTCONF, GraphQL, SOAP, WebSockets, MQTT 3.1.1/5.0, CoAP, gNMI, dynamic gRPC, NETCONF SSH 830), NetBox/Nautobot & Git Config Vault (Myers diff), and DCIM Asset Scanner (QR/barcode + NFC) & ITSM Console (JSM/ServiceNow/PagerDuty).

- **Hub 4 — Defend (`:feature:defend`):**
  1. Multi-Protocol VPN Workbench (WireGuard/OpenVPN/IKEv2, per-app split routing picker, Curve25519 keygen, QR/PKCS#12 import-export, DNS leak test) & Enterprise VPN Gateway Probes.
  2. Multi-Vendor Firewall Hub (ASA/FTD, PAN-OS, FortiOS, pfSense/OPNsense, Sophos policy match, zero-hit rules, drop logs, ACL translator, backups) & Vendor Cloud Controller Connectors (Meraki, Catalyst Center, FortiManager, Panorama, Aruba Central/ClearPass, Mist, CloudVision, UniFi/UISP, Sophos Central).
  3. Port Scanner & Banner Grabber (Top-100, Intense, Custom 1–65535 + offline CVE badges) & External Attack-Surface Recon (Shodan, Censys, VirusTotal, AbuseIPDB, ViewDNS, crt.sh).
  4. Wireless, ONVIF & LAN Security Audits (Rogue/Evil Twin AP alerts, ONVIF camera grid, stealth TCP/UDP port-knocking) & AAA / 802.1X Identity Lab (RADIUS Auth/Acct/CoA/RadSec, EAP-TLS/PEAP, TACACS+, Diameter CER/CEA, Kerberos KDC, JWT decoder).

- **Hub 5 — AIOps (`:feature:aiops`):**
  1. Autonomous Multi-Tool ReAct Agent & AI Copilot chat (log/error paste area, expandable read-only tool trace, evidence-backed root-cause verdict, On-Device vs. Cloud badge, Zero-Leakage PII Redaction live preview toggle).
  2. Multimodal Vision OCR CameraX screen (mode selector: BSOD/Kernel Panic, Switch LEDs, SFP Stickers, Floorplan walls) & Hands-Free Voice Rack Mode HUD (high-contrast waveform, Bluetooth earbud indicator, live transcript).
  3. Cross-Vendor Config Translator & Blast-Radius Linter (Cisco IOS, Junos, FortiOS, PAN-OS, MikroTik diff + shadowed rule/IP collision warnings + timed rollback viewer) & Automated 0–100 Health Audit + Post-Mortem export preview.
  4. Tier-4 Hardened mTLS Go Companion Agent control panel (connection status, remote L2 tool launchers).

### 4. Android Studio Preview & Build Verification
1. Add `@Preview` annotations (`Phone`, `Foldable`, and `Tablet/DeX` width classes) to the Adaptive Shell and each Hub landing screen so they can be inspected immediately in Android Studio's Compose Preview pane.
2. Run `./gradlew assembleDebug` and fix every Compose, Material 3, resource, or Hilt error until the build succeeds cleanly.
~~~