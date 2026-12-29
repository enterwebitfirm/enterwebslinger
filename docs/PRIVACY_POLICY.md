# Privacy Policy — Enterweb Slinger

**Application Name:** Enterweb Slinger  
**Package Name:** `in.enterweb.slinger`  
**Publisher:** Enterweb  
**Effective Date:** November 23, 2026  
**Document Version:** 1.0.0  

---

## 1. Overview & Local-First Commitment

Enterweb ("we," "us," or "our") builds **Enterweb Slinger**, a native Android enterprise networking, systems administration, security auditing, and AIOps application.

Enterweb Slinger is designed around a **local-first, zero-telemetry architecture**:
* We do **not** operate central analytics or collection servers that harvest your network topology, IP scans, credentials, packet captures, terminal history, or infrastructure logs.
* All diagnostics, captures, and administrative operations run directly on your Android device or communicate strictly with infrastructure endpoints and third-party APIs that **you explicitly configure**.
* Enterweb Slinger contains **no third-party advertising SDKs**, **no cross-app tracking**, and **we never sell or rent user data**.

---

## 2. Android `VpnService` Disclosure & Local Traffic Inspection

Enterweb Slinger uses the Android `VpnService` API strictly to deliver core, user-initiated network engineering capabilities in two mutually exclusive modes:

### 2.1 Local Traffic Inspection Mode (PCAP Dissector & Per-App Socket Monitor)
* **Purpose:** Captures local device traffic into `.pcap`/`.pcapng` format for Wireshark-grade protocol inspection (L2–L7, GRE/VXLAN/MPLS, TLS SNI/JA4) and maps active device connections to installed applications (Per-App TCPView) on unrooted Android devices.
* **Local-Only Handling:** All packets routed through the local `VpnService` TUN interface are processed **exclusively in local memory and device storage**. Packet payloads, DNS queries, destination IPs, and app socket metadata are **never** transmitted to Enterweb or any external third party.
* **Retention:** Volatile capture buffers are strictly bounded in memory and purged when a session is cleared or closed. Files persist only if you explicitly save/export them via Android's Storage Access Framework (SAF).

### 2.2 Multi-Protocol VPN Workbench (WireGuard, OpenVPN, IKEv2/IPSec)
* **Purpose:** Establishes encrypted VPN tunnels (including optional per-app split routing and DNS leak testing) to enterprise or personal VPN gateways that you configure. Only protocols with an active end-to-end encrypted data plane are permitted to route device traffic via `VpnService`.
* **Data Handling:** Encrypted tunnel traffic flows directly between your Android device and your designated VPN endpoint. Enterweb does not operate VPN servers, does not intercept tunneled traffic, and does not log your connection metadata or browsing activity.

`VpnService` is never started silently; it requires explicit user approval via the standard Android VPN confirmation prompt and maintains a persistent system notification with a one-tap disconnect action whenever active.

---

## 3. Hardware-Backed `CredentialVault` & Biometric Authentication

Enterweb Slinger includes a local **CredentialVault** for storing SSH private keys, host passwords, PKCS#12 certificates, Active Directory bind credentials, VPN private keys, and user-provided API tokens.

* **Hardware-Backed Encryption:** Secrets are encrypted at rest using **AES-256-GCM** keys generated inside the **Android Keystore** (utilizing hardware Trusted Execution Environment / StrongBox where supported by your device).
* **Biometric Privacy:** App unlock, vault decryption, and **Deterministic Biometric Write-Gates** (mandatory prior to state-mutating actions such as AD password resets, firewall policy updates, device reboots, or RADIUS CoA) invoke Android's native `BiometricPrompt` API bound to a `CryptoObject`. Enterweb Slinger **never accesses, reads, or stores** raw fingerprint, facial, or device PIN templates; the Android OS returns only a cryptographic authentication unlock token.
* **Screen & Memory Protection:** Sensitive vault and authentication screens apply `FLAG_SECURE` to prevent screenshots and recents-drawer previews, and decrypted key buffers are zeroed from memory upon lock.
* **Optional Enterprise SSO / Authentication:** If your organization enables optional OIDC/OAuth2 Single Sign-On (e.g., Microsoft Entra ID, Google Workspace, or Okta) for team role enforcement, authentication tokens are exchanged directly with your organization's Identity Provider via PKCE and stored exclusively inside the local Android Keystore. Enterweb does not receive or retain your enterprise identity tokens.

---

## 4. AI Processing: Offline On-Device AI, PII Redaction Proxy & Optional Cloud AI

Enterweb Slinger's **AIOps Hub** supports both fully air-gapped on-device intelligence and strictly opt-in cloud AI assistance.

### 4.1 Offline On-Device AI Engine
* In **Offline / On-Device Mode**, Enterweb Slinger runs quantized models directly on your Android hardware via **Gemini Nano (Android AICore)** or **LiteRT-LM**.
* All router/switch logs, syslogs, OCR outputs, and generated CLI commands remain 100% on-device with zero network transmission.

### 4.2 Zero-Leakage PII Redaction Proxy
* Prior to any optional Cloud AI request, Enterweb Slinger routes all outbound prompts, logs, and diagnostic evidence through its local **Zero-Leakage PII Redaction Proxy**.
* The proxy deterministically identifies and replaces sensitive infrastructure identifiers—including RFC 1918/private IPv4 and IPv6 addresses, MAC addresses, internal domain names (FQDNs), usernames, and recognized secret/token formats—with ephemeral session tokens (e.g., `[IP_PRIV_01]`, `[MAC_01]`).
* Token-to-value lookup maps live strictly in volatile local memory for the active session and are restored locally in the UI when displaying AI outputs.
* **Pre-Flight Transparency:** Engineers may inspect the exact redacted payload before transmission. While automated redaction substantially mitigates disclosure risk, you remain responsible for reviewing free-form logs for proprietary or non-standard sensitive data prior to sending them to a cloud provider.

### 4.3 Optional Cloud AI Providers
* Cloud AI integration (such as Google Gemini API or other user-configured endpoints) is **disabled unless explicitly enabled by you**.
* When enabled, only the redacted prompt and explicitly selected diagnostic context are sent directly over HTTPS/TLS from your device to your chosen cloud AI provider. Processing by that provider is governed by the provider's own privacy policy and API terms. Enterweb never intercepts, logs, or trains models on your prompts or infrastructure outputs.

---

## 5. Android Permissions & Local Data Processing Matrix

Permissions are requested strictly on a just-in-time basis for the features you choose to use:

| Permission / API | Features Enabled | Data Accessed & Handling |
| :--- | :--- | :--- |
| **`ACCESS_LOCAL_NETWORK` (Android 17+ / API 37+), `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `CHANGE_WIFI_STATE`** | Live Dashboard, Multi-Protocol LAN Scanner, Ping/MTR/iPerf3, Pocket Staging Servers, Syslog/SNMP/NetFlow Receivers | Reads local interface IP, gateway, DNS, DHCP options, SSID/BSSID, and communicates with local LAN targets. Processed locally only. |
| **`NEARBY_WIFI_DEVICES` & `ACCESS_FINE_LOCATION`** | Wi-Fi Channel Congestion Analyzer, Roaming Monitor, Floorplan RF Heatmap, Rogue AP Audit | Required by Android OS to retrieve nearby Wi-Fi scan results (SSID, BSSID, RSSI, channel). Enterweb Slinger does **not** track, log, or transmit your geographic/GPS location. |
| **`BLUETOOTH_SCAN` & `BLUETOOTH_CONNECT`** | BLE RF Telemetry, Hands-Free Voice Rack Mode | Scans nearby BLE beacons/services and routes audio to Bluetooth headsets. Never uploaded. |
| **`READ_PHONE_STATE`** | Cellular RF Telemetry | Reads live LTE/5G radio signal metrics (`PCI`, `EARFCN`/`ARFCN`, `RSRP`, `RSRQ`). We do **not** read phone numbers, call logs, contacts, or SMS. |
| **`CAMERA`** | Multimodal Vision OCR (BSODs, Linux panics, switch LEDs, SFP stickers, floorplans), DCIM QR/Barcode Scanner, WireGuard QR Import | Frames are processed locally via **CameraX** and on-device **Google ML Kit**. Camera images are never uploaded to Enterweb. |
| **`RECORD_AUDIO`** | Hands-Free Voice Rack Mode | Captures spoken diagnostic commands strictly while Voice Rack Mode is toggled on. Audio is processed via Android's configured speech recognizer and is not archived by Enterweb Slinger. |
| **`USB Host API` & `NFC`** | USB-OTG Serial Console (FTDI, CH340, CP210x, PL2303), DCIM NFC Asset Tagging | Communicates directly with attached USB serial cables and physical NFC tags. |
| **Motion Sensors (`SensorManager`)** | Floorplan RF Heatmap Step-Walk Survey | Reads step count and orientation strictly during an active walk survey to map RSSI onto user-imported floorplan images. |
| **Storage Access Framework (SAF)** | Universal Report Exporter, PCAP / `.sor` Importer, Unified File Manager | Accesses only the specific files or directories explicitly selected by the user. |
| **`WorkManager`, `POST_NOTIFICATIONS`, Foreground Services, `Glance`** | 24/7 LAN Intrusion/WAN Outage Monitor, Uptime Watcher, Live Receivers, Home Screen Widgets, Quick Settings Tiles | Runs user-configured background monitoring locally and displays status alerts on-device. |

---

## 6. User-Configured Infrastructure, External APIs & Tier-4 Companion Agent

Enterweb Slinger connects directly to systems and third-party services only when explicitly configured and triggered by you:
* **Self-Managed Infrastructure:** Active Directory (LDAPS/GC), SSH/Telnet/WinRM hosts, SMB/SFTP/FTP/WebDAV/NFS shares, SNMP switches, Databases (PostgreSQL, MySQL/MariaDB, MSSQL, Redis), BMCs (Redfish/IPMI), Hypervisors, Docker/Kubernetes, Firewalls, and Vendor Cloud Controllers.
* **Optional External Recon, NMS, SIEM & ITSM APIs:** Shodan, Censys, VirusTotal, AbuseIPDB, ViewDNS, `crt.sh`, WHOIS, RIPEstat/PeeringDB/RIPE Atlas, LibreNMS, Zabbix, Prometheus, Splunk, Microsoft Sentinel, Elastic SIEM, Wazuh, Graylog, Grafana Loki, NetBox/Nautobot, GitHub/GitLab/Gitea, Jira Service Management, ServiceNow, and PagerDuty.
* **Optional Tier-4 Go Companion Agent:** Communicates directly between your Android device and your self-hosted Linux/Raspberry Pi jump host via **mutual-TLS 1.3 (mTLS)** with pinned certificates.

When you query an external service (such as WHOIS, public DoH/DoT resolvers, or Shodan), your device transmits the requested lookup target directly to that service under its respective privacy policy.

---

## 7. Google Play Data Safety Summary

For transparency under Google Play's Data Safety framework:
* **Data Collected by Enterweb:** None. Enterweb Slinger does not transmit personal or operational data to Enterweb servers.
* **Data Shared with Third Parties:** None by default. Data is transmitted to third-party endpoints (e.g., cloud AI providers, Shodan, SIEM/ITSM APIs, or user-configured VPN gateways) solely when explicitly configured and initiated by the user.
* **Security Practices:** All stored credentials are encrypted in transit (TLS 1.2/1.3, SSHv2, LDAPS, mTLS 1.3) and at rest (Android Keystore AES-256-GCM). Users can delete all app data at any time.
* **OS / Store Diagnostics:** If installed through Google Play, Google Play Services may collect standard anonymized crash or ANR diagnostics governed by your Android device settings and Google's Privacy Policy. Enterweb Slinger does not append IP logs, packet captures, or vault contents to crash reports.

---

## 8. Data Storage, Retention & Deletion

* **On-Device Storage:** Host profiles, nicknames, uptime records, bounded telemetry buffers, and offline OUI/CVE tables reside locally in Android's private app sandbox (Room database).
* **Exported Reports:** Reports exported via SAF remain under your full control in your chosen storage location.
* **Complete Erasure:** You may delete individual profiles, credentials, or logs inside Enterweb Slinger at any time, or permanently destroy all local databases and Android Keystore vault keys via **Android Settings -> Apps -> Enterweb Slinger -> Clear Storage** or by uninstalling the app.

---

## 9. Regional Privacy Rights (DPDP Act, GDPR, CCPA/CPRA)

Depending on your jurisdiction—including under India's **Digital Personal Data Protection Act (DPDP Act, 2023)**, the EU/UK **GDPR**, and the California **CCPA/CPRA**—you have rights to access, correct, export, and erase personal data, and to withdraw consent.
* All operational data stored by Enterweb Slinger can be accessed, exported (Universal Report Exporter), or erased directly on your device at any time.
* For any correspondence or enterprise support records you voluntarily share with Enterweb via email, you may submit a data access or deletion request using the contact details in Section 12.

---

## 10. Children's Privacy

Enterweb Slinger is a specialized enterprise IT and network engineering tool not intended for children under 16 (or the applicable age of digital consent in your jurisdiction). We do not knowingly collect personal information from children.

---

## 11. Policy Updates

We may update this Privacy Policy to reflect new capabilities, Android OS permission updates (including Android 17+ privacy changes), or legal requirements. Revisions will carry an updated **Effective Date** and be published alongside release notes and our store listing.

---

## 12. Contact & Security Disclosure

For privacy inquiries, data rights requests, or responsible security vulnerability disclosures regarding Enterweb Slinger:

* **Publisher:** Enterweb
* **Application:** Enterweb Slinger (`in.enterweb.slinger`)
* **Privacy & Security Email:** privacy@enterweb.in
* **Published Policy URL:** https://enterweb.in/app-privacy-policy
* **Product Page:** https://enterweb.in/products/enterweb-slinger
* **Registered Office:** Baliyari, Nawada, Bihar -805103, IN