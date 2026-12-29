# Product Requirements Document (PRD): Enterweb Slinger

| Metadata Field | Specification |
| :--- | :--- |
| **Product Name** | Enterweb Slinger |
| **Organization / Publisher** | Enterweb |
| **Application ID / Package** | `in.enterweb.slinger` |
| **Repository / Workspace** | `EnterwebSlinger` (Android Studio Multi-Module + `build-logic`) |
| **Document Version** | v1.0.0 — Release Candidate Specification |
| **Document Status** | Release Candidate (RC) — Android Studio Agent Engineering Baseline |
| **Target Platform** | Native Android (Unrooted Android 14–17 / API 34–37) + Optional Linux/Go Companion Agent |
| **Core Technology Stack** | Kotlin 2.x, Jetpack Compose, Material 3 Adaptive, Clean MVVM, Hilt DI, Coroutines/Flow, Room, Gradle Version Catalog + `build-logic` |
| **Target Audience** | Network Architects, System Administrators, Network Engineers, Security Engineers, IT Support & NOC Professionals |

---

## 1. Executive Summary & Product Vision

**Enterweb Slinger** is a unified, native Android enterprise networking, systems administration, security auditing, and AIOps workstation purpose-built for Network Operations Centers (NOCs), data centers, branch offices, and field engineering.

Enterprise infrastructure teams currently switch between dozens of fragmented mobile apps, laptops, serial dongles, and cloud portals to triage outages, inspect packets, manage Active Directory, audit firewalls, and stage network hardware. Enterweb Slinger unifies the complete operational lifecycle into a hardware-secured, adaptive mobile platform organized into five operational hubs: **Pulse**, **Probe**, **Operate**, **Defend**, and **AIOps**.

Every core capability runs natively on **unrooted Android 14–17 phones, tablets, foldables, and Samsung DeX** using standard Android APIs (`VpnService`, USB Host API, CameraX, ML Kit, BiometricPrompt, WorkManager, Glance, and Android 17's `ACCESS_LOCAL_NETWORK` permission). True root-only Linux and Layer-2 operations are cleanly offloaded over mutual-TLS 1.3 to an optional lightweight Go Companion Agent deployed on a Raspberry Pi or Linux jump host.

### 1.1 Strategic Goals & Verification Targets
* **Mean Time to Triage (MTTT):** Execute end-to-end branch outage triage (LAN scan + gateway/DNS verification + continuous path trace + SAF bundle export) in under 90 seconds via Contextual Entity Chaining and one-tap Visual Runbooks.
* **Zero-Laptop Field Readiness:** Deliver rack-side operational parity (USB-OTG serial console, bench staging servers, switch port/PoE audits, AD account unlocks, optical DOM inspection) directly on Android hardware.
* **Enterprise Security Posture:** Enforce zero plaintext credential storage, hardware-backed `BiometricPrompt.CryptoObject` unlock, deterministic Biometric Write-Gates on every state-mutating operation, and zero PII leakage on optional cloud AI requests.
* **Build & Verification Discipline:** Every feature module builds cleanly through shared `build-logic` Gradle convention plugins, validates across compact/expanded Compose `@Preview` suites, and passes unit and API 37 instrumented verification directly in Android Studio.

---

## 2. Target Personas & Primary Use Cases

| Persona | Operating Context | Key Pain Points Solved | Primary Hubs |
| :--- | :--- | :--- | :--- |
| **Network Architect** | Core routing, WAN/ISP peering, DC design | Visualizing topologies, verifying BGP/RPKI/IRR hygiene, calculating VLSM/tunnel MSS, translating cross-vendor configs | Probe, Pulse, AIOps |
| **Network Engineer (NOC / Field)** | Wiring closets, server racks, branch outages | Carrying laptops for console cables, diagnosing Wi-Fi roaming/RF dead zones, running live MTR/iPerf3/PCAP, bench staging | Pulse, Probe, Operate |
| **System Administrator** | Enterprise AD DS, hybrid cloud, virtualization | Unlocking AD accounts & LAPS keys remotely, tailing Linux `journalctl`, running WinRM/Docker/K8s/DB queries, checking NAS/backups | Operate, Pulse |
| **Security & Infrastructure Engineer** | Firewall governance, VPN triage, 802.1X/AAA labs | Testing RADIUS/TACACS+/EAP-TLS, grading TLS/HTTP hardening, auditing zero-hit firewall rules, assessing external exposure | Defend, Probe |
| **On-Call IT Support Technician** | After-hours incidents, hands-free rack work | Decoding BSODs/switch LEDs quickly, running standardized outage macros, acknowledging ITSM tickets with attached reports | AIOps, Pulse, Operate |

---

## 3. Android Studio Multi-Module Architecture & Platform Specs

### 3.1 Clean MVVM + `build-logic` Module Topology
Enterweb Slinger enforces unidirectional data flow (`Compose UI -> ViewModel -> UseCase -> Repository -> Protocol Engine / Data Source`) governed by shared Gradle convention plugins inside `build-logic`:

~~~text
EnterwebSlinger/
├── build-logic/                     # Shared Gradle convention plugins (android-app, android-library, compose, hilt, room)
├── docs/                            # PRD, Privacy Policy, and Agent Phase Prompts
├── GEMINI.md                        # Root Android Studio Agent instructions & architecture guardrails
├── app/                             # Adaptive 5-Hub Shell, NavHost, OmniPalette, Glance Widgets, QS Tiles
├── core/
│   ├── designsystem/                # NOC Dark Mode Material 3 tokens, tabular monospace typography, canvas charts
│   ├── security/                    # CredentialVault (AES-256-GCM), BiometricPrompt/CryptoObject, Write-Gate, PII Proxy
│   ├── network/                     # Android 17 LAN Gate, VpnService (PCAP + VPN), USB-OTG Serial, Protocol & mTLS Clients
│   ├── data/                        # Room DB, bounded telemetry ring buffers, OUI/CVE tables, SAF Report Exporter
│   └── sessions/                    # Active Sessions Registry & Contextual Entity Tool Chaining router
├── feature/
│   ├── auth/                        # Master Vault Setup, Biometric Lock, OIDC/PKCE SSO, RBAC, Target Auth Orchestrators
│   ├── pulse/                       # Hub 1: Observe & Monitor
│   ├── probe/                       # Hub 2: Diagnose & Inspect
│   ├── operate/                     # Hub 3: Manage, Transfer, Stage & Automate
│   ├── defend/                      # Hub 4: VPN, Firewalls, Recon & AAA
│   └── aiops/                       # Hub 5: Hybrid Edge + Cloud AI Engineer
└── companion-agent/                 # Optional Tier-4 hardened mTLS 1.3 Go daemon (Linux / Raspberry Pi)
~~~

### 3.2 Data Models & Persistence Strategy
* **Encrypted Secrets (`CredentialVault`):** Stored exclusively as AES-256-GCM ciphertext backed by `AndroidKeyStore` (StrongBox preferred with TEE fallback). Zero plaintext secrets in `SharedPreferences` or unencrypted Room columns.
* **Structured Operational Store (Room SQLite):** Host profiles, custom LAN nicknames, Visual Runbook DAGs, uptime logs, roaming event timelines, VPN/staging configs, and offline read-only OUI vendor / CVE signature tables.
* **Bounded Volatile Ring Buffers:** Live Syslog (UDP/TCP 1514), SNMP Traps (UDP 1162), NetFlow/IPFIX/sFlow streams, PCAP dissector captures, and 60-second RSSI/byte-rate charts use fixed-capacity ring buffers to guarantee zero OOM crashes during extended NOC shifts.
* **User-Controlled Exports:** All exported reports (PDF, Markdown, HTML, CSV, JSON, LDIF, `.pcap`) are written strictly via Android Storage Access Framework (`ACTION_CREATE_DOCUMENT`).

### 3.3 Platform & Permission Matrix (Android 14–17 / API 34–37)

| Permission / System API | Scope & Usage | Graceful Fallback Behavior |
| :--- | :--- | :--- |
| `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `CHANGE_WIFI_STATE` | Interface telemetry, active probes, Wi-Fi state, REST/API integrations | Offline continuity for calculators, crypto tools, imported `.pcap`/`.sor` files, USB-OTG Serial, and on-device LLM |
| `ACCESS_LOCAL_NETWORK` (API 37+) | Android 17 LAN discovery, SSH, SMB, SNMP, local staging servers | Proactive **Android 17 Local Network Permission Gate** + runtime recovery dialogs on LAN TCP timeouts & UDP `EPERM` |
| `VpnService` | Multi-protocol VPN tunnels (WireGuard/OpenVPN/IKEv2), local PCAP capture, Per-App Socket Monitor | Explicit OS VPN consent dialog; clean mode switcher handling Android's single-active-VPN constraint |
| `USB Host API` (`android.hardware.usb.host`, optional) | Unrooted USB-OTG serial console (FTDI, CH340, CP210x, PL2303) | Gracefully hidden/disabled on non-OTG hardware; SSH/Telnet unaffected |
| `USE_BIOMETRIC` + `AndroidKeyStore` | App unlock, CredentialVault decryption, Deterministic Biometric Write-Gates | Device credential (PIN/Pattern/Passphrase) + Master Passphrase recovery fallback |
| `CAMERA`, `NFC`, `RECORD_AUDIO` | Vision OCR (BSOD/LEDs/SFP/floorplans), DCIM QR/Barcode/NFC assets, Voice Rack Mode | Requested just-in-time only when launching the relevant tool |
| `NEARBY_WIFI_DEVICES`, `ACCESS_FINE_LOCATION`, `BLUETOOTH_SCAN`/`CONNECT`, `READ_PHONE_STATE` | Wi-Fi channel/roaming telemetry, BLE beacons, LTE/5G RF metrics (`PCI`, `EARFCN`/`ARFCN`, `RSRP`, `RSRQ`) | Feature-scoped prompts; non-RF tools continue uninterrupted |
| `WorkManager`, `POST_NOTIFICATIONS`, Foreground Services, `Glance` | 24/7 LAN Intrusion/WAN Outage monitor, Uptime Watcher, live listeners, Home Screen Widgets, Quick Settings Tiles | Persistent notification controls with one-tap stop; battery optimization guidance |

---

## 4. Design System & Adaptive UX Requirements

### 4.1 NOC Dark Mode Design Tokens
* **Surface Hierarchy:** Deep Slate Base (`#0B0F14`), Primary Surface (`#111822`), Elevated Card (`#1A2332`), Hairline Border (`#273449`), High-Contrast Primary Text (`#F8FAFC`), Muted Secondary Text (`#94A3B8`).
* **Semantic Status Accents:**
  * **Active Telemetry / Live Links:** Cyan (`#00E5FF`)
  * **Healthy / Online / Pass:** Emerald (`#10B981`)
  * **Warning / Degraded / Rate-Limited:** Amber (`#F59E0B`)
  * **Critical / Outage / Write-Gate Alert:** Crimson Red (`#EF4444`)
* **Typography:** Clean geometric sans-serif for headers/labels paired with **tabular monospace** (`JetBrains Mono` / `Roboto Mono`) for IPs, CIDRs, MACs, hex dumps, syslogs, packet tables, and VT100/ANSI terminals.
* **Iconography:** Material Vector Icons exclusively (zero emojis in UI chrome).

### 4.2 Adaptive Form-Factor Behavior
* **Compact (Phones):** 5-Hub Bottom Navigation Bar (`Pulse`, `Probe`, `Operate`, `Defend`, `AIOps`), top OmniPalette bar, and Active Sessions Drawer trigger.
* **Medium / Expanded (Tablets, Foldables, Samsung DeX):** Persistent Side Navigation Rail + **Master-Detail Split-Pane** layouts (e.g., LAN Scanner list alongside Port Scanner or SSH Terminal) with hardware keyboard shortcuts (`Ctrl+K` for OmniPalette, terminal control chords).

---

## 5. Core Platform Shell & Cross-App Infrastructure Requirements

| ID | Capability | Detailed Functional Specification |
| :--- | :--- | :--- |
| **CORE-01** | **Adaptive Phone & Tablet Shell** | Transitions seamlessly between bottom navigation bar (compact) and side navigation rail + split-pane views (tablets, foldables, DeX) while preserving live sessions and scroll state. |
| **CORE-02** | **Universal Command Palette (OmniPalette)** | Sub-30ms fuzzy search across all tools, saved profiles, and slash commands; auto-detects pasted IPv4/IPv6, CIDR, MAC, domain, or ASN strings to surface instant action pills. |
| **CORE-03** | **Active Sessions Drawer** | Lets engineers switch seamlessly between live SSH/Serial terminals, active MTR/iPerf3 runs, packet captures, VPN tunnels, and staging servers without losing session state. |
| **CORE-04** | **Contextual Entity Tool Chaining** | Passes discovered targets (IPs, MACs, domains, ASNs, AD objects, PCAPs) directly from one tool into another with a clickable investigation breadcrumb trail. |
| **CORE-05** | **Visual Runbook & Macro Engine** | Chains multiple read-only diagnostics into one-tap automated workflows (e.g., Branch Outage Triage) compiling all results into a unified report bundle. |
| **CORE-06** | **Hardware-Backed Credential Vault** | Encrypts SSH keys, passwords, PKCS#12 certificates, AD credentials, and API tokens using `AndroidKeyStore` AES-256-GCM gated by biometric authentication. |
| **CORE-07** | **Universal Report Exporter** | Exports scans, device configs, AD audits, packet captures, and post-mortems to **PDF, Markdown, HTML, CSV, JSON, LDIF, or `.pcap`** via Android Storage Access Framework (SAF). |
| **CORE-08** | **Home Screen Widgets & Quick Settings Tiles** | Glance widgets surface live gateway latency and subnet health; notification-shade Quick Settings tiles toggle VPN, PCAP capture, Pocket Staging Servers, and AI Voice mode. |
| **CORE-09** | **Android 17 Local Network Permission Gate** | Detects and requests `ACCESS_LOCAL_NETWORK` cleanly on API 37+; intercepts denied LAN TCP timeouts and UDP `EPERM` errors with graceful recovery prompts. |

---

## 6. Functional Requirements: The 5 Operational Hubs

### 6.1 Hub 1: Pulse (Observe & Monitor)

| ID | Tool / Module | Functional Specification |
| :--- | :--- | :--- |
| **PLS-01** | **Live Network & Interface Dashboard** | Displays real-time Wi-Fi and USB-C Ethernet parameters: SSID, BSSID, link speed, WAN/LAN IPv4 & IPv6, subnet CIDR, gateway, DNS, and DHCP options. |
| **PLS-02** | **Real-Time Signal & Throughput Charts** | Plots rolling 60-second Wi-Fi RSSI curves alongside live interface TX/RX byte-rate graphs at smooth 60/120 FPS. |
| **PLS-03** | **One-Tap Gateway Admin Launcher** | Opens the detected default gateway's web management console directly in a browser tab. |
| **PLS-04** | **Multi-Protocol LAN Scanner** | Discovers local subnet hosts without `/proc/net/arp` by combining TCP/UDP probes, mDNS/Bonjour, UPnP/SSDP, NetBIOS UDP 137, offline OUI vendor lookup, and custom device nicknames. |
| **PLS-05** | **Interactive Network Topology Map** | Renders a pinch-zoom force-directed or hierarchical device map built from LAN discovery sweeps, SNMP tables, and parsed CDP/LLDP neighbor data. |
| **PLS-06** | **Internet Speed & Bufferbloat Test** | Measures download/upload bandwidth alongside unloaded vs. loaded latency to grade connection bufferbloat (A+ to F). |
| **PLS-07** | **Wi-Fi Scanner & Channel Congestion Analyzer** | Audits nearby 2.4, 5, and 6 GHz access points to visualize channel overlap, signal strength, security modes, and optimal channel recommendations. |
| **PLS-08** | **Wi-Fi Roaming Event Monitor** | Logs real-time BSSID transitions, channel switches, and signal drops while walking across multi-AP environments. |
| **PLS-09** | **Floorplan RF Heatmap & Step-Walk Survey** | Overlays Wi-Fi RSSI measurements onto imported floorplan images using 2D interpolation (IDW) and the device's step and rotation sensors. |
| **PLS-10** | **BLE & Cellular RF Telemetry** | Scans nearby Bluetooth Low Energy beacons/services and reads live LTE/5G radio metrics (`PCI`, `EARFCN`/`ARFCN`, `RSRP`, `RSRQ`) via Android telephony APIs. |
| **PLS-11** | **24/7 LAN Intrusion & WAN Outage Monitor** | Runs periodic `WorkManager` checks to detect unknown MAC arrivals, WAN drops, certificate expirations, and latency baseline anomalies. |
| **PLS-12** | **Host Watcher / Uptime Monitor** | Continuously tracks multiple endpoints over ICMP, TCP, or HTTP to record uptime percentages, packet loss, and response history. |
| **PLS-13** | **Live Syslog Receiver** | Collects RFC 3164/5424 syslog streams in real time on unprivileged ports (e.g., UDP/TCP 1514) with severity/facility filtering and bounded ring-buffer storage. |
| **PLS-14** | **SNMP Trap & Inform Receiver** | Listens on an unprivileged UDP port (e.g., 1162) to decode and display asynchronous vendor hardware and link alerts live. |
| **PLS-15** | **NetFlow, IPFIX & sFlow Collector** | Ingests and decodes live router flow exports (UDP 2055/4739/6343) to display top talkers, port breakdowns, and byte/packet volume. |
| **PLS-16** | **SIEM & NMS Query Console** | Queries LibreNMS, Zabbix, Prometheus (PromQL), Splunk (SPL), Microsoft Sentinel (KQL), Elastic SIEM, Wazuh, Graylog, and Grafana Loki (LogQL) over REST APIs. |
| **PLS-17** | **Printer, NAS & Backup Health Monitor** | Checks network printer toner/jams via SNMP/IPP, Synology/TrueNAS/QNAP RAID/SMART health, and Veeam or Proxmox backup job statuses. |

### 6.2 Hub 2: Probe (Diagnose & Inspect)

| ID | Tool / Module | Functional Specification |
| :--- | :--- | :--- |
| **PRB-01** | **Multi-Protocol Ping** | Streams live ICMP, TCP connect, and HTTP/HTTPS ping latency with TTL, jitter, min/avg/max statistics, and packet loss tracking. |
| **PRB-02** | **Continuous WinMTR & Traceroute** | Runs continuous hop-by-hop path tracing with Welford rolling statistics to separate harmless ICMP rate-limiting from genuine downstream packet loss. |
| **PRB-03** | **Path MTU Discovery (PMTUD)** | Executes a binary search between 576 and 9000 bytes to pinpoint exact path MTU ceilings and recommend TCP MSS clamp values. |
| **PRB-04** | **iPerf3 Throughput & Jitter Client** | Runs active multi-stream TCP and UDP bandwidth tests against any standard `iperf3` server to verify WAN or Wi-Fi throughput and jitter. |
| **PRB-05** | **ALPN & Happy Eyeballs Tester** | Compares IPv4 vs. IPv6 dual-stack connection racing and inspects negotiated HTTP/2 or HTTP/3 ALPN protocols. |
| **PRB-06** | **DNS, DoH & DoT Workbench** | Queries all standard DNS record types over UDP/TCP 53, DNS-over-HTTPS (RFC 8484), or DNS-over-TLS (RFC 7858) and benchmarks multiple public/internal resolvers side by side. |
| **PRB-07** | **DNSSEC Chain-of-Trust Visualizer** | Walks DNS delegations from root to authoritative zone to verify DS, DNSKEY, RRSIG, and NSEC3 cryptographic validity. |
| **PRB-08** | **Email Deliverability Suite** | Audits SPF records (enforcing the 10-DNS-lookup limit), DKIM keys, DMARC/BIMI/MTA-STS policies, 50+ spam blacklists (RBLs), SMTP STARTTLS banners, and raw email header relay delays. |
| **PRB-09** | **TLS & HTTP Security Grader** | Grades external and internal HTTPS endpoints by probing TLS 1.0–1.3 support, cipher strength, full X.509 certificate chains, OCSP stapling, and HTTP hardening headers (HSTS, CSP, XFO). |
| **PRB-10** | **WHOIS, BGP & ISP Peering Hub** | Performs WHOIS lookups, BGP peer probes, Patricia Trie route validation, RPKI ROA checks, RIPEstat/BGPlay hijack lookups, PeeringDB queries, IRR prefix-list generation, and RIPE Atlas probe triggers. |
| **PRB-11** | **Core Infrastructure Protocol Probes** | Executes live DHCP Discover option decoding, NTP/ToD clock checks, SIP OPTIONS pings, ITU-T G.107 VoIP MOS calculations, and TR-069/TR-369 ACS reachability probes. |
| **PRB-12** | **Wireshark-Grade PCAP Dissector** | Captures local device traffic via `VpnService` or opens imported `.pcap`/`.pcapng` files with a Wireshark-style display filter bar, Follow Stream view, TLS SNI/JA4 extraction, and L2–L7/GRE/VXLAN/MPLS decoding. |
| **PRB-13** | **Per-App Live Socket Monitor (TCPView)** | Uses `VpnService` and Android UID attribution to map every active connection on the device to its exact app, destination IP/ASN, TLS hostname, and byte count. |
| **PRB-14** | **IP, Tunnel & MAC Calculators** | Calculates IPv4 CIDR/VLSM subnets, IPv6 allocations, GRE/VXLAN/IPSec/WireGuard TCP MSS values, WireGuard split-tunnel `AllowedIPs`, and MAC OUI/randomized-address checks. |
| **PRB-15** | **Optical Fiber & OTDR `.sor` Toolkit** | Computes optical link budgets and dBm/mW conversions, checks SFP transceiver DOM thresholds, and renders Bellcore SR-4731 `.sor` OTDR trace files. |
| **PRB-16** | **PKI, Crypto & Data Utilities** | Generates CSRs, self-signed certs, Ed25519/RSA SSH keys, and RFC 6238 TOTP codes alongside PEM/PKCS#12 conversion, JWT decoding, and JQ/YQ/Regex/TextFSM testing. |

### 6.3 Hub 3: Operate (Manage, Transfer, Stage & Automate)

| ID | Tool / Module | Functional Specification |
| :--- | :--- | :--- |
| **OPR-01** | **Interactive SSHv2 & Telnet Terminal** | Multi-tab VT100/ANSI terminal sessions with custom extra-key bars (Ctrl, Esc, Tab, arrows), snippet macros, and Cisco IOS/NX-OS `show` output parsing. |
| **OPR-02** | **USB-OTG Serial Console** | Connects directly to switches, routers, and firewalls via USB-to-RJ45/RS-232 adapters (FTDI, CH340, CP210x, PL2303) with full baud control and 250ms Cisco ROMMON `BREAK` signaling without root. |
| **OPR-03** | **Concurrent SSH Batch Automation** | Fans out Jinja-style command templates across multiple hosts simultaneously with per-host diffs and biometric confirmation for state-mutating pushes. |
| **OPR-04** | **MikroTik RouterOS API & MNDP Console** | Connects natively to RouterOS APIs to inspect interfaces, BGP peers, and resources while discovering nearby MikroTik devices via MNDP UDP 5678. |
| **OPR-05** | **Remote Desktop Client** | Controls remote servers and workstations using a built-in pure-Kotlin VNC/RFB client and an Apache Guacamole HTML5/WebSocket bridge with touch trackpad and special keys. |
| **OPR-06** | **Unified File & Shared Folder Manager** | Browses, edits, and transfers files across FTP, FTPS, SFTP, SCP, Windows/NAS Shared Folders (SMB2/SMB3), WebDAV, NFS, and local storage with a resumable transfer queue. |
| **OPR-07** | **Pocket Staging Servers** | Runs toggleable local TFTP (port 6969), FTP/FTPS (port 2121), HTTP/HTTPS (port 8080), and DHCP (port 1067) servers with live transfer logs for bench staging. |
| **OPR-08** | **Wake-on-LAN (WoL) Manager** | Stores device MAC/broadcast profiles and dispatches UDP magic packets to power on sleeping workstations and servers remotely. |
| **OPR-09** | **Active Directory (AD DS) Management Suite** | Connects over LDAPS (636)/StartTLS/Global Catalog to browse OUs, manage users/groups/computers, unlock accounts, perform UTF-16LE password resets, read LAPS and BitLocker recovery keys, and check DC replication and FSMO roles. |
| **OPR-10** | **Windows & Linux Server Administration** | Executes WinRM/PowerShell commands and manages Windows services/event logs alongside SSH-backed Linux `systemd` units, `journalctl` live tails, and `ss`/`lsof` sockets. |
| **OPR-11** | **SNMP Workstation & Switch Port Audit** | Performs SNMP v1/v2c/v3 GET/SET/WALK/BULK queries and audits switch interfaces, VLAN assignments, PoE draw, and error counters. |
| **OPR-12** | **Data Center BMC, Hypervisors & Cisco UC** | Monitors server thermals and controls power/PXE boot via Redfish and IPMI v2.0 RMCP+, browses Proxmox/ESXi/Hyper-V VMs, and inspects Cisco UC SIP trunks and DSPs. |
| **OPR-13** | **Containers & Cloud Quick-Ops** | Inspects Docker containers and Kubernetes pods/logs/exec sessions alongside quick operational APIs for AWS, Azure/Entra ID, GCP, and Cloudflare. |
| **OPR-14** | **Database Quick-Admin** | Connects to PostgreSQL, MySQL/MariaDB, MSSQL, and Redis (RESP) to browse schemas, run parameterized queries, inspect slow queries/locks, and export rows. |
| **OPR-15** | **API, IoT & NetDevOps Workbench** | Tests and subscribes across REST, RESTCONF, GraphQL, SOAP/WSDL, WebSockets, MQTT 3.1.1/5.0, CoAP, gNMI streaming telemetry, dynamic gRPC, and NETCONF over SSH 830. |
| **OPR-16** | **NetBox / Nautobot & Git Config Vault** | Browses/updates NetBox IPAM/DCIM assets from the field and syncs versioned encrypted device configs to GitHub/GitLab/Gitea with Myers diff views. |
| **OPR-17** | **DCIM Asset Scanner & ITSM Console** | Scans rack QR/barcodes or reads/writes NFC asset tags and lets on-call engineers acknowledge Jira Service Management, ServiceNow, or PagerDuty incidents with attached reports. |

### 6.4 Hub 4: Defend (VPN, Firewalls, Recon & AAA)

| ID | Tool / Module | Functional Specification |
| :--- | :--- | :--- |
| **DFD-01** | **Multi-Protocol VPN Workbench** | Establishes WireGuard, OpenVPN, and IKEv2/IPSec tunnels via Android `VpnService` with per-app split routing, Curve25519 keygen, QR export, PKCS#12 import, and DNS leak testing. |
| **DFD-02** | **Enterprise VPN Gateway Probes** | Probes external IKEv1/v2 and SSL VPN gateways (Cisco, Palo Alto, Fortinet) to verify reachability, cipher suites, and portal availability. |
| **DFD-03** | **Multi-Vendor Firewall Hub** | Connects to Cisco ASA/FTD, Palo Alto PAN-OS, Fortinet FortiOS, pfSense/OPNsense, and Sophos firewalls to check policy matches, zero-hit rules, drop logs, ACL translations, and config backups. |
| **DFD-04** | **Vendor Cloud Controller Connectors** | Queries native REST APIs for Cisco Meraki, Catalyst Center, FortiManager, Panorama, HPE Aruba Central/ClearPass, Juniper Mist, Arista CloudVision, UniFi/UISP, and Sophos Central. |
| **DFD-05** | **Port Scanner & Banner Grabber** | Runs configurable TCP/UDP port sweeps (Top-100, Intense, Custom 1–65535) with service banner grabbing and offline CVE signature matching. |
| **DFD-06** | **External Attack-Surface Recon** | Integrates with Shodan, Censys, VirusTotal, AbuseIPDB, ViewDNS, and `crt.sh` Certificate Transparency logs to audit external exposure and IP reputation. |
| **DFD-07** | **Wireless, ONVIF & LAN Security Audits** | Detects rogue/Evil Twin Wi-Fi access points, discovers ONVIF IP cameras, runs stealth TCP/UDP port-knocking sequences, and audits LAN exposure. |
| **DFD-08** | **AAA & 802.1X Identity Lab** | Tests RADIUS Auth/Acct, CoA/Disconnect (UDP 3799), RadSec (TLS 2083), synthetic 802.1X EAP-TLS/PEAP-over-RADIUS handshakes, TACACS+, Diameter CER/CEA, Kerberos KDC, and offline JWT decoding. |

### 6.5 Hub 5: AIOps (Hybrid Edge + Cloud AI Engineer)

| ID | Tool / Module | Functional Specification |
| :--- | :--- | :--- |
| **AIO-01** | **Autonomous Multi-Tool ReAct Agent** | Plans and runs sequences of read-only network diagnostics automatically to synthesize a single evidence-backed root-cause verdict. |
| **AIO-02** | **Offline On-Device LLM Engine** | Runs quantized models locally via Gemini Nano (AICore) or LiteRT-LM so engineers can decode syslogs and generate vendor CLI commands inside air-gapped data centers. |
| **AIO-03** | **Zero-Leakage PII Redaction Proxy** | Deterministically replaces private IPs, MACs, internal domains, usernames, and secrets with ephemeral placeholders before any cloud AI call and restores them locally in the UI. |
| **AIO-04** | **Deterministic Biometric Write-Gates** | Halts any AI or voice workflow before state-mutating actions (AD password resets, firewall edits, reboots, RADIUS CoA) to enforce a visual diff preview and biometric sign-off. |
| **AIO-05** | **Multimodal Vision OCR (CameraX + ML Kit)** | Scans Windows BSODs, Linux kernel panics, switch port LEDs, SFP optical stickers, and building floorplans to extract diagnostics, DOM thresholds, and wall layouts. |
| **AIO-06** | **Hands-Free Voice Rack Mode** | Accepts spoken read-only diagnostic commands and reads concise telemetry results over Bluetooth earbuds for technicians working on ladders or inside server racks. |
| **AIO-07** | **Cross-Vendor Config Translator & Blast-Radius Linter** | Translates configurations across Cisco IOS, Junos, FortiOS, PAN-OS, and MikroTik while flagging shadowed rules, IP collisions, and generating timed rollback commands. |
| **AIO-08** | **Automated Health Audits & Post-Mortem Generator** | Scores overall network health from 0 to 100 and generates executive plus technical PDF/Markdown incident post-mortems from collected evidence. |

### 6.6 Optional Tier-4 Extension: Hardened mTLS Go Companion Agent

| ID | Component | Functional Specification |
| :--- | :--- | :--- |
| **T4-01** | **Hardened Transport & Pairing** | Lightweight Go daemon on a Raspberry Pi or Linux jump host communicating strictly over **mutual-TLS 1.3** with pinned server fingerprints and Android Keystore client certificates. |
| **T4-02** | **Offloaded Root-Only Linux / Layer-2 Tasks** | Unlocks capabilities blocked on unrooted Android—true port 67 DHCP / port 69 TFTP boot staging, promiscuous L2 `tcpdump`, raw `nmap -sS`/`-O`, `arping`, passive CDP/LLDP sniffing, and `ansible-playbook`—streamed directly into Enterweb Slinger's native UI. |

---

## 7. Authentication, Security & Privacy Governance

1. **Multi-Layer App Authentication:** First-run Master Passphrase setup + Hardware-Backed Biometric Unlock (`BIOMETRIC_STRONG` + `CryptoObject` binding), idle auto-lock, `FLAG_SECURE` screen protection, brute-force exponential backoff, and graceful recovery for `KeyPermanentlyInvalidatedException`.
2. **Optional Enterprise Identity (OIDC/PKCE & RBAC):** Opt-in OAuth2/OIDC SSO (Microsoft Entra ID, Google Workspace, Okta) with offline JWT validation and Role-Based Access Control (`READ_ONLY_AUDITOR`, `FIELD_OPERATOR`, `NETWORK_ADMIN`).
3. **Deterministic Biometric Write-Gates:** Mandatory suspension barrier for all state-mutating operations requiring diff review + fresh biometric sign-off + immutable local audit trail.
4. **Zero-Leakage Cloud AI Boundary:** Cloud AI is strictly opt-in; 100% of outbound prompts pass through the deterministic PII Redaction Proxy with a visible pre-flight inspection toggle.
5. **Memory & Socket Hygiene:** Volatile buffer zeroization (`Arrays.fill`) on lock, strict `Closeable` resource management, and R8/ProGuard keep rules for reflection-heavy SDKs.

---

## 8. Non-Functional Requirements (NFRs) & Android Studio Quality Gates

| Category | Target Metric / Verification Method |
| :--- | :--- |
| **UI Frame Pacing** | 60/120 FPS sustained on real-time RSSI/throughput charts and Topology Map; zero main-thread I/O (`StrictMode` clean in debug). |
| **OmniPalette Latency** | <30ms fuzzy indexing and entity detection verified by unit benchmark tests. |
| **Session Resilience** | Active SSH, USB-OTG Serial, PCAP, VPN, and Pocket Staging sessions survive rotation, foldable hinge changes, DeX docking, and backgrounding. |
| **Offline Continuity** | Full offline execution for calculators, PKI/crypto utilities, `.pcap`/`.sor` analysis, USB-OTG serial, local LAN discovery, and on-device LLM. |
| **IDE Verification Loop** | Every phase must pass `./gradlew assembleDebug`, `./gradlew testDebugUnitTest`, and `connectedDebugAndroidTest` on `Medium Phone API 37.0` before advancing. |

---

## 9. Release Candidate (v1.0.0) Delivery Milestones

| Phase | Scope | Android Studio Exit Criteria |
| :--- | :--- | :--- |
| **Phase 1: Staging & Architecture** | `build-logic` convention plugins, multi-module Gradle setup (`minSdk 34`, `targetSdk 37`), `AndroidManifest.xml`, ProGuard, Hilt DI, Navigation, Permission Gate & Companion contracts. | `./gradlew assembleDebug` green with zero unresolved symbols; Android 17 `ACCESS_LOCAL_NETWORK` gate verified on API 37 emulator. |
| **Phase 2: Adaptive NOC UI/UX** | Material 3 Dark Mode design system, Adaptive Shell, Auth UX, OmniPalette, Active Sessions Drawer, Entity Chaining, and all 5-Hub screens with multi-device `@Preview`. | `./gradlew assembleDebug` green; Compose Previews clean across Phone, Foldable, Tablet, and DeX window classes. |
| **Phase 3: Vault & Working Logic** | `CredentialVault`, PII Redaction Proxy, all Hub 1–5 live protocol repositories, Glance Widgets, Quick Settings Tiles, and `companion-agent/main.go`. | `./gradlew testDebugUnitTest` green for all math, parser, redaction, and protocol tests; zero leaked sockets/coroutines. |
| **Phase 4: Authentication & Hardening** | Complete `:feature:auth` engine (Biometric `CryptoObject`, Passphrase recovery, OIDC/RBAC, Write-Gates, Target Auth Orchestrators, `FLAG_SECURE`) + 6-batch security audit. | `./gradlew check` and `connectedDebugAndroidTest` green on API 37 emulator; signed release AAB/APK ready for publication. |