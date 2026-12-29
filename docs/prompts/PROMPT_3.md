# Prompt 3: Security Vault & Complete Working Logic (Android Studio Agent)

> **How to run in Android Studio:** Paste this prompt after Phase 2 compiles cleanly. Because Android Studio's built-in Agent edits files directly on disk and has a 1M token context window, it will plan and implement module-by-module, verifying compilation and unit tests along the way. If you prefer incremental commits, approve each module batch as the Agent completes it.

---

~~~markdown
/plan @GEMINI.md @docs/PRD_Enterweb_Slinger.md

Continue building **Enterweb Slinger** (`in.enterweb.slinger`) by replacing all Phase 2 mock states with real, thread-safe, production-grade working logic across the Hardware Credential Vault, Core Infrastructure Engines, all 5 Operational Hubs, and the Tier-4 Go Companion Agent.

This is **Phase 3 of 4: Security Vault & Complete Working Logic**. Implement all cryptographic vault operations, PII redaction, networking/protocol engines, ViewModels, repositories, WorkManager workers, Glance Widgets, and Quick Settings Tiles. Wire write-gated and auth-gated operations to the Phase 1 `AuthSessionManager` and `WriteGateController` contracts (whose full biometric `CryptoObject`, OIDC/RBAC, and lock-state implementations will be finalized in Phase 4).

Execute in clean module checkpoints—running `./gradlew assembleDebug` after each major layer so errors never accumulate.

### Checkpoint A: Hardware Credential Vault, PII Proxy & Core Engines (`:core:security`, `:core:network`, `:core:data`, `:core:sessions`, `:app`)
- **`CredentialVaultImpl` (`:core:security`):** AES-256-GCM authenticated encryption backed by `AndroidKeyStore` (StrongBox preferred with TEE fallback) storing SSH keys, host passwords, PKCS#12 certs, AD credentials, VPN keys, and API tokens in Room/DataStore. Include `CharArray`/`ByteArray` zeroization helpers and cipher-binding hooks for Phase 4's `BiometricPrompt.CryptoObject`.
- **`PiiRedactionProxyImpl` (`:core:security`):** Deterministic bidirectional tokenizer/detokenizer replacing RFC 1918/private IPv4 & IPv6, MAC addresses, internal FQDNs, usernames, passwords, bearer tokens, and PEM key blocks with ephemeral tokens (`[IP_PRIV_01]`, `[MAC_01]`, `[SECRET_01]`), restoring originals locally in UI responses.
- **Android 17 Local Network Permission Gate (`:core:network`):** API 37+ `ACCESS_LOCAL_NETWORK` checker/requester + exception classifier catching LAN TCP timeouts and UDP `EPERM` (`ErrnoException`).
- **OmniPalette, Active Sessions & Entity Chaining (`:core:sessions`, `:app`):** Sub-30ms in-memory fuzzy matcher + clipboard entity parser (IP/CIDR/MAC/domain/ASN); foreground-aware session registry preserving live sockets/buffers across tab switches; breadcrumb routing pre-filling target fields across hubs.
- **Visual Runbook Engine & Universal Report Exporter (`:core:data`):** Coroutine DAG executor for chained read-only diagnostics + SAF (`ACTION_CREATE_DOCUMENT`) exporters for PDF (`PdfDocument`), Markdown, HTML, CSV, JSON, LDIF, and `.pcap`.
- **Glance Widgets & Quick Settings Tiles (`:app`):** Wire live gateway latency & subnet health into the Glance widget and bind the 4 Quick Settings Tiles to live VPN, PCAP Capture, Staging Server, and AI Voice services.

### Checkpoint B: Hub 1 — Pulse (`:feature:pulse`)
- `ConnectivityManager`, `WifiManager`, `LinkProperties`, and `TrafficStats` collectors for live Wi-Fi & USB-C Ethernet dashboards, 60-second RSSI/byte-rate ring buffers, and Gateway Admin browser launch.
- Unrooted Multi-Protocol LAN Scanner (parallel TCP/UDP probes across local CIDR, `NsdManager`/mDNS, UPnP SSDP multicast `239.255.255.250:1900`, NetBIOS UDP 137, offline OUI lookup, Room nicknames) + Topology Map layout engine integrating SNMP & CDP/LLDP parsers.
- Internet Speed & Bufferbloat engine (unloaded vs. loaded RTT delta grading under concurrent HTTP streams).
- Wi-Fi Scanner (`WifiManager.scanResults`), 2.4/5/6 GHz congestion scorer, Roaming BSSID/channel logger, and Floorplan RF Heatmap (`SensorManager` step detector + rotation vector + 2D IDW RSSI interpolation).
- BLE Scanner (`BluetoothLeScanner`) and Cellular RF collector (`TelephonyManager.allCellInfo` -> PCI, EARFCN/ARFCN, RSRP, RSRQ).
- `WorkManager` 24/7 LAN Intrusion (MAC diffing), WAN Outage, TLS cert expiration, and latency anomaly monitor + Host Watcher (ICMP/TCP/HTTP).
- Foreground-service unprivileged receivers: Syslog (UDP/TCP 1514, RFC 3164/5424, bounded ring buffer), SNMP Traps/Informs (UDP 1162), and NetFlow v5/v9 / IPFIX / sFlow (UDP 2055/4739/6343).
- REST query clients for SIEM/NMS (LibreNMS, Zabbix, Prometheus, Splunk, Sentinel, Elastic, Wazuh, Graylog, Loki) and SNMP/IPP/REST pollers for Printers, Synology/TrueNAS/QNAP NAS, and Veeam/Proxmox backups.

### Checkpoint C: Hub 2 — Probe (`:feature:probe`)
- Multi-Protocol Ping (ICMP via `ProcessBuilder("/system/bin/ping")` + `InetAddress`, TCP connect, HTTP/HTTPS with TTL, jitter, min/avg/max, loss), Continuous WinMTR/Traceroute (TTL probes + Welford online stats separating ICMP rate-limiting from true loss), PMTUD binary search (576–9000 bytes + TCP MSS clamp), iPerf3 client (control + multi-stream TCP/UDP), and ALPN / Happy Eyeballs dual-stack racer.
- Raw wire-format DNS (UDP/TCP 53), DoH (RFC 8484), DoT (RFC 7858), DNSSEC Root-to-Authoritative validator, Email Deliverability auditor (recursive SPF 10-lookup limit, DKIM/DMARC/BIMI/MTA-STS, parallel 50+ RBL checks, SMTP STARTTLS probe, MIME `Received:` delay waterfall), and TLS/HTTP Security Grader (`SSLSocket`, X.509 chain, OCSP, HSTS/CSP/XFO).
- WHOIS TCP 43 client, BGP/Peering/RPKI/RIPEstat/PeeringDB/RIPE Atlas clients, Patricia Trie route validator, IRR prefix-list generator, and protocol probes (DHCP Discover option decoder, NTP SNTP offset, SIP OPTIONS + ITU-T G.107 E-model MOS, TR-069/TR-369 ACS).
- `VpnService` TUN packet interceptor + `.pcap`/`.pcapng` binary parser/dissector (L2–L7, GRE/VXLAN/MPLS, Wireshark-style display filter evaluator, TCP Follow Stream, TLS ClientHello SNI & JA4) and Per-App Live Socket Monitor (`ConnectivityManager.getConnectionOwnerUid` + `PackageManager`).
- Deterministic math/crypto/data engines: IPv4 CIDR/VLSM & IPv6 subnetting, Tunnel MSS & WireGuard `AllowedIPs`, MAC OUI/randomized checker, Optical Fiber link budget + Bellcore SR-4731 `.sor` binary parser, and BouncyCastle PKI/Crypto/Data tools (CSR, X.509, Ed25519/RSA, RFC 6238 TOTP, PEM/PKCS#12, JWT decoder, JQ/YQ/Regex/TextFSM).

### Checkpoint D: Hub 3 — Operate (`:feature:operate`)
- Interactive SSHv2/Telnet & USB-OTG Serial (`UsbManager` + FTDI/CH340/CP210x/PL2303, baud config, 250ms Cisco ROMMON `BREAK`) with VT100/ANSI state parser and Cisco IOS/NX-OS `show` parsers.
- Concurrent SSH Batch Automation (Jinja variable substitution, coroutine fan-out, Myers diff, Write-Gate integration).
- MikroTik RouterOS binary API + MNDP UDP 5678 listener; pure-Kotlin VNC/RFB client + Guacamole WebSocket bridge.
- Unified File Manager adapters (FTP/FTPS, SFTP/SCP, SMB2/3, WebDAV, NFS, Local) with foreground resumable transfer queue; toggleable Ktor/Datagram Pocket Staging Servers (TFTP 6969, FTP/FTPS 2121, HTTP/HTTPS 8080, DHCP 1067); Wake-on-LAN UDP magic packet sender.
- Active Directory LDAPS (636)/StartTLS/GC repository (OU browsing, unlock, UTF-16LE `unicodePwd` reset via Write-Gate, LAPS/BitLocker fetch, replication/FSMO checks), WinRM/PowerShell + SSH Linux `systemd`/`journalctl`/`ss`/`lsof`, and SNMP v1/v2c/v3 GET/SET/WALK/BULK + switch port/VLAN/PoE auditor.
- Redfish/IPMI v2.0 RMCP+ BMC client, Proxmox/ESXi/Hyper-V & Cisco UC clients, Docker/K8s API + WebSocket exec/logs, Cloud Quick-Ops (AWS/Azure/Entra ID/GCP/Cloudflare), Database wire/query clients (PostgreSQL, MySQL/MariaDB, MSSQL, Redis RESP), API/IoT/NetDevOps clients (REST, RESTCONF, GraphQL, SOAP, WS, MQTT, CoAP, gNMI, dynamic gRPC, NETCONF SSH 830), NetBox/Nautobot & JGit encrypted Config Vault, CameraX QR/Barcode + `NfcAdapter` read/write, and JSM/ServiceNow/PagerDuty ITSM connectors.

### Checkpoint E: Hub 4 — Defend (`:feature:defend`)
- Multi-Protocol VPN Engine via Android `VpnService` (WireGuard with Curve25519 keygen, QR export, `addAllowedApplication` split routing; OpenVPN; IKEv2/IPSec; PKCS#12 import; DNS leak test).
- Enterprise VPN Gateway probes (IKEv1/v2 UDP 500/4500, SSL VPN portals) and Multi-Vendor Firewall / Cloud Controller REST adapters (ASA/FTD, PAN-OS, FortiOS, pfSense/OPNsense, Sophos, Meraki, Catalyst Center, FortiManager, Panorama, Aruba, Mist, CloudVision, UniFi/UISP, Sophos Central).
- Asynchronous TCP/UDP Port Scanner & banner grabber with offline CVE signature matcher, External Recon API clients (Shodan, Censys, VirusTotal, AbuseIPDB, ViewDNS, `crt.sh`), Wireless Rogue/Evil Twin AP detector, ONVIF WS-Discovery client, TCP/UDP port-knocking engine, and AAA/802.1X Identity Lab (RADIUS Auth/Acct/CoA UDP 3799, RadSec TLS 2083, synthetic EAP-TLS/PEAP, TACACS+, Diameter CER/CEA, Kerberos KDC AS-REQ).

### Checkpoint F: Hub 5 — AIOps (`:feature:aiops`) & Tier-4 Companion Agent (`companion-agent/`)
- Autonomous Multi-Tool ReAct Agent strictly bound to read-only diagnostic use cases across Hubs 1–4, dispatching to Offline On-Device LLM (Gemini Nano AICore / LiteRT-LM fallback) or Cloud Gemini API wrapped in `PiiRedactionProxy`.
- Multimodal Vision OCR (`CameraX` + `ML Kit` + structured parsers for BSODs, Linux panics, SFP DOM stickers, switch LEDs, floorplan walls) and Hands-Free Voice Rack Mode (`SpeechRecognizer` + Bluetooth `TextToSpeech`, strictly read-only unless routed through `WriteGateController`).
- Cross-Vendor Config Translator & Blast-Radius Linter (shadowed rules, IP collisions, timed rollback command generator) and 0–100 Health Audit + Post-Mortem PDF/Markdown generator.
- **Tier-4 Companion Agent:** Complete Android mTLS 1.3 client (`SSLContext` with Keystore client cert + server pin) AND complete standalone `companion-agent/main.go` + `companion-agent/go.mod` for the hardened Linux/Raspberry Pi Go daemon streaming root-only L2 tasks (port 67 DHCP, port 69 TFTP, promiscuous `tcpdump`, `nmap -sS/-O`, `arping`, passive CDP/LLDP, `ansible-playbook`).

### Mandatory Verification Before Finishing
1. Write deterministic JUnit tests covering IPv4/IPv6 VLSM, Tunnel MSS, Welford WinMTR, SPF 10-lookup enforcement, `PiiRedactionProxy`, PCAP/OTDR binary parsers, and Blast-Radius Linter.
2. Run `./gradlew assembleDebug testDebugUnitTest` and fix every compiler or test failure until all checks pass cleanly.
~~~