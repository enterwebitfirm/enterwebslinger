# Enterweb Slinger

**Enterweb Slinger** (`in.enterweb.slinger`) is a native Android enterprise networking, systems administration, security auditing, and AIOps workbench built by **Enterweb** for unrooted Android 14–17 (API 34–37) phones, foldables, tablets, and Samsung DeX.

- **Product Page:** [https://enterweb.in/products/enterweb-slinger](https://enterweb.in/products/enterweb-slinger)
- **Privacy Policy:** [https://enterweb.in/app-privacy-policy](https://enterweb.in/app-privacy-policy)
- **Security & Privacy Contact:** [privacy@enterweb.in](mailto:privacy@enterweb.in)
- **Repository:** `https://github.com/enterwebitfirm/enterwebslinger` (private)
- **Current Version:** `1.0.0` (`versionCode = 1`) — managed in [`build-logic/convention/src/main/kotlin/in/enterweb/slinger/buildlogic/AndroidApplicationConventionPlugin.kt`](build-logic/convention/src/main/kotlin/in/enterweb/slinger/buildlogic/AndroidApplicationConventionPlugin.kt)

> **License:** Proprietary software. Copyright (c) 2026 Enterweb. All rights reserved. See [LICENSE](LICENSE) and third-party attributions in [NOTICE](NOTICE).

---

## Operational Hubs

Enterweb Slinger organizes its unrooted field-engineering suite into **5 operational hubs** inside an adaptive navigation shell (`SlingerAdaptiveShell`), paired with a global **OmniPalette** command launcher and isolated **Settings & System** routes:

| Hub | Route Prefix | Focus Areas |
| :--- | :--- | :--- |
| **Pulse** | `pulse` | Live network dashboard, 60s signal/throughput charts, multi-protocol LAN scanner, interactive topology map, speed & bufferbloat test, Wi-Fi channel/roaming analyzer, Wi-Fi 7 / MLO inspector, floorplan RF heatmap, BLE & cellular telemetry, IPv6 SLAAC inspector, mDNS/Matter/Thread browser, live Syslog/SNMP/NetFlow collectors, SIEM & NMS query console, printer/NAS/backup health. |
| **Probe** | `probe` | Multi-protocol Ping & WinMTR, Path MTU & iPerf3 client, captive portal & egress debugger, DNS & DNSSEC workbench, email deliverability suite (SPF/DKIM/DMARC/RBL), TLS & HTTP security grader, WHOIS/BGP/RPKI peering hub, core protocol probes (DHCP/NTP/SIP), PCAP dissector & per-app TCPView, MAC/OUI lookup, calculators & crypto suite, physical-layer & rack calculators. |
| **Operate** | `operate` | Workspace host inventory, deep device inspector, SSHv2 & USB-OTG serial console (VT100 / xterm-256color), Termux Linux & local shell bridge, MikroTik RouterOS API & remote desktop, unified SFTP/SMB/FTP/WebDAV file manager & Pocket Staging, config backup & golden diff, concurrent SSH batch automation, Active Directory (AD DS) suite, WinRM/Linux server admin, BMC/hypervisors/DBs/cloud, NetDevOps/NetBox/ITSM, and optional Tier-4 Go Companion Agent panel. |
| **Defend** | `defend` | Multi-protocol VPN workbench & gateway probes, multi-vendor firewall hub (PAN-OS, FortiOS, OPNsense, MikroTik, Juniper SRX, Sophos SFOS), port scanner & attack surface recon, 24/7 intrusion & host watcher, wireless/ONVIF/AAA identity lab, overlay & zero-trust mesh, immutable SHA-256 hash-chained change/audit log. |
| **AIOps** | `aiops` | Autonomous ReAct agent & copilot (with Zero-Trust `PiiRedactionProxy` and diagnostic log RAG injection), multimodal CameraX OCR & voice rack mode, cross-vendor config translator & post-mortem generator, incident case notebook, offline vendor CLI cheat sheets (7 platforms). |

**Global System Routes (isolated from hub back stacks):** Settings & Readiness (`settings_hub`), Client Workspaces / MSP (`workspaces`), Vault & Backup/Restore (`backup_restore`), Offline Databases & Assets (`offline_assets`), Interface Binding & Proxy (`network_routing`), Live Diagnostic Logs (`diagnostic_logs`), Runbook Builder (`runbook_builder`), and Universal Report Exporter (`universal_exporter`).

---

## Supported Platforms & Verified Stack

- **Android:** `minSdk = 34` (Android 14) · `targetSdk = 37` (Android 17) · `compileSdk = 37`
- **Form Factors:** Compact phones (bottom navigation bar), foldables, tablets, and Samsung DeX (navigation rail + master-detail split pane)
- **Toolchain:** Temurin JDK 21, Gradle `9.9.1`, AGP `9.5.3`, Kotlin `2.2.10`, KSP `2.3.6` (JVM compilation target 17)
- **Frameworks & Key Libraries:** Jetpack Compose (BOM `2024.12.01`), Material 3 & Material 3 Adaptive, Hilt (`2.60.1`), Room (`2.8.5`), Coroutines (`1.10.1`), Kotlinx Serialization (`1.8.0`), OkHttp (`4.12.0`), Ktor (`3.0.3`), Android `VpnService`, Android Hardware Keystore / StrongBox TEE, CameraX, ML Kit, Glance widgets, WorkManager, SSHJ, SNMP4J, UnboundID LDAP SDK, BouncyCastle, WireGuard Android, usb-serial-for-android, AppAuth.
- **Optional Companion Daemon:** Go `1.22` mTLS 1.3 daemon in [`companion-agent/`](companion-agent/) for offloading root-only Linux/Layer-2 tasks (`dhcp67`, `tftp69`, `tcpdump`, `nmap`, `arping`, `cdp_lldp`, `ansible`).

---

## Quickstart

### Prerequisites
1. **Temurin JDK 21** — set `JAVA_HOME` in your shell/OS environment (or select Temurin 21 in Android Studio → *Settings → Build, Execution, Deployment → Build Tools → Gradle*). Do **not** hardcode a workstation-specific `org.gradle.java.home` in tracked `gradle.properties`.
2. **Android SDK 37** (plus Build-Tools and Platform-Tools) installed via Android Studio SDK Manager.
3. **Android Studio** (latest stable supporting AGP `9.5.x` / API 37).
4. **Optional (Companion Agent):** Go `1.22+` if modifying or testing `companion-agent/`.

### Local Configuration
Create a `local.properties` file at the repository root (gitignored) pointing to your Android SDK, or let Android Studio generate it automatically:

```properties
# Windows example
sdk.dir=C\:\\Users\\<you>\\AppData\\Local\\Android\\Sdk

# macOS example
# sdk.dir=/Users/<you>/Library/Android/sdk

# Linux example
# sdk.dir=/home/<you>/Android/Sdk
```

### Build, Test & Lint Verification

Windows (PowerShell):
```powershell
.\gradlew.bat testDebugUnitTest :app:lintRelease :app:assembleDebug
```

macOS / Linux:
```bash
./gradlew testDebugUnitTest :app:lintRelease :app:assembleDebug
```

The verified pre-merge gate is `testDebugUnitTest :app:lintRelease` (currently **71 suites / 336 unit tests passing, 0 lint errors**).

---

## Module Topology

The repository contains **13 Gradle modules** plus the optional Go daemon:

```text
:app                       Android entry point, SlingerAdaptiveShell, SlingerVpnService, Glance widgets, Settings
:core:designsystem         NOC Dark / Daylight White glassmorphism theme, GlassComponents, SecureScreenEffect
:core:security             CredentialVault, WriteGateController, PiiRedactor, PiiRedactionProxy, SlingerLogger
:core:network              Shared protocol/firewall/DB clients, VpnStateTracker, PinnedCertTrustManager, mTLS client
:core:data                 Room DB (KSP), repositories, OfflineAssetManager, SafReportExporter, RunbookExecutor
:core:sessions             Entity Chaining navigation destinations & ActiveSessionRegistry (no feature cycles)
:feature:auth              VaultSetupScreen, LockScreen, optional OIDC/OAuth2 PKCE SSO, companion pairing
:feature:pulse             Telemetry, LAN discovery, Wi-Fi/BLE/Cellular RF, mDNS, collectors, SIEM/NMS
:feature:probe             Ping/MTR, PMTU/iPerf3, captive portal, DNS/DNSSEC, email, TLS, BGP/WHOIS, PCAP
:feature:operate           Inventory, SSHv2/USB serial (xterm-256color), Termux, SFTP/SMB, AD DS, BMC, NetDevOps
:feature:defend            VPN workbench/probes, firewall hub, port recon, intrusion watcher, AAA, audit log
:feature:aiops             ReAct copilot, Gemini API client, CameraX OCR/voice, config translator, notebook
:build-logic:convention    5 Gradle convention plugins (application, library, compose, hilt, room)
companion-agent/           Optional Go 1.22 hardened mTLS 1.3 Linux/Layer-2 offload daemon (:8443)
```

---

## Release Signing Setup

Release signing credentials are **never** stored in version control. [`app/build.gradle.kts`](app/build.gradle.kts) reads credentials from either a gitignored `keystore.properties` file or the following environment variables (recommended for CI and release machines):

| Environment Variable | `keystore.properties` Key | Description |
| :--- | :--- | :--- |
| `SLINGER_STORE_FILE` | `storeFile` | Path to the release/upload `.jks` or `.keystore` file |
| `SLINGER_KEY_ALIAS` | `keyAlias` | Signing key alias |
| `SLINGER_STORE_PASSWORD` | `storePassword` | Keystore password |
| `SLINGER_KEY_PASSWORD` | `keyPassword` | Key password |

Copy [`keystore.properties.template`](keystore.properties.template) to `keystore.properties` only for local offline signing, or export the `SLINGER_*` variables in your current shell session. Never commit `keystore.properties`, `*.jks`, `*.keystore`, `*.p12`, or API keys (`AQ.` / `AIza`).

See [`docs/TEAM_HANDOFF_AND_RELEASE_RUNBOOK.md`](docs/TEAM_HANDOFF_AND_RELEASE_RUNBOOK.md) for full signed APK/AAB packaging and 16 KB page-size verification instructions.

---

## Documentation Index

- [ARCHITECTURE.md](ARCHITECTURE.md) — Module layering, adaptive shell, security boundaries, VPN data-plane gating, and Mermaid diagram.
- [CONTRIBUTING.md](CONTRIBUTING.md) — Branching strategy, commit conventions, code/UI standards, and mandatory PR verification gate.
- [SECURITY.md](SECURITY.md) — Vulnerability disclosure policy (`privacy@enterweb.in`), supported versions, and contributor security rules.
- [CHANGELOG.md](CHANGELOG.md) — Release history following Keep a Changelog.
- [LICENSE](LICENSE) — Proprietary license terms (Enterweb).
- [NOTICE](NOTICE) — Third-party open-source attributions and copyright notices.
- [docs/TEAM_HANDOFF_AND_RELEASE_RUNBOOK.md](docs/TEAM_HANDOFF_AND_RELEASE_RUNBOOK.md) — Developer onboarding, version bumps, release builds, Play Console checklist, and v1.1 backlog.
- [docs/PRIVACY_POLICY.md](docs/PRIVACY_POLICY.md) — Local-first privacy policy mirrored at `https://enterweb.in/app-privacy-policy`.
- [docs/PLAY_CONSOLE_DECLARATIONS.md](docs/PLAY_CONSOLE_DECLARATIONS.md) — Google Play Console justifications for `VpnService`, `specialUse` FGS, `ACCESS_LOCAL_NETWORK`, and `ACCESS_FINE_LOCATION`.
