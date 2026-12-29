# Changelog

All notable changes to **Enterweb Slinger** (`in.enterweb.slinger`) are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

---

## [Unreleased]

### Planned (v1.1 Backlog)
- Implement verified end-to-end encrypted VPN TUN data plane backends (starting with WireGuard) and add them to `VpnGatewayProbesViewModel.VERIFIED_DATA_PLANE_PROTOCOLS`.
- Evaluate and tighten `:feature:defend` custom `X509TrustManager` probe paths if flagged by Google Play static checks.
- Routine dependency, AGP, and Gradle upgrades tracked in `gradle/libs.versions.toml`.
- Deferred screen merges and additional cross-hub workflow refinements.

---

## [1.0.0] - 2026-12-29

Initial production release of **Enterweb Slinger** for Android 14–17 (API 34–37).

### Added
- **5 Operational Hubs & Adaptive Shell (`SlingerAdaptiveShell`):**
  - **Pulse:** Live dashboard, 60s signal/throughput charts, multi-protocol LAN scanner, interactive topology map, speed & bufferbloat test, Wi-Fi channel/roaming analyzer, Wi-Fi 7/MLO inspector, floorplan RF heatmap, BLE & cellular telemetry, IPv6 SLAAC inspector, mDNS/Matter/Thread browser, live Syslog/SNMP/NetFlow collectors, SIEM/NMS console, printer/NAS/backup health.
  - **Probe:** Multi-protocol Ping & WinMTR, Path MTU & iPerf3 client, captive portal & egress debugger, DNS & DNSSEC workbench, email deliverability suite, TLS & HTTP security grader, WHOIS/BGP/RPKI peering hub, core protocol probes, PCAP dissector & TCPView, MAC/OUI lookup, calculators & crypto suite, physical-layer & rack calculators.
  - **Operate:** Host inventory, deep device inspector, SSHv2 & USB-OTG serial console (Apache-2.0 VT100/xterm-256color emulator), Termux Linux & local shell bridge, MikroTik API & remote desktop, unified file manager & Pocket Staging, config backup & golden diff, concurrent SSH batch automation, Active Directory (AD DS) suite, WinRM/Linux server admin, BMC/hypervisors/DBs/cloud, NetDevOps/NetBox/ITSM, and Tier-4 Go Companion Agent panel.
  - **Defend:** Multi-protocol VPN workbench & gateway probes, multi-vendor firewall hub, port scanner & attack surface recon, 24/7 intrusion & host watcher, wireless/ONVIF/AAA identity lab, overlay & zero-trust mesh, immutable SHA-256 hash-chained audit log.
  - **AIOps:** Autonomous ReAct agent & copilot, multimodal CameraX OCR & voice rack mode, config translator & post-mortem generator, incident case notebook, offline vendor CLI cheat sheets (7 platforms).
- **v1.0 Menu IA & Isolated Global Routes:** Compact phone bottom navigation bar and tablet/foldable/DeX navigation rail + master-detail split pane, with isolated global system routes (`settings_hub`, `diagnostic_logs`, `workspaces`, `backup_restore`, `offline_assets`, `network_routing`, `runbook_builder`, `universal_exporter`), OmniPalette command search, and dual NOC Dark / Daylight White glassmorphism theme.
- **Hardware-Backed `CredentialVault` & Biometric Write-Gates:** Android Keystore AES-256-GCM encryption (StrongBox preferred with TEE fallback) and SHA-256 diff-bound `BiometricPrompt` confirmation via `WriteGateController`.
- **Scoped `FLAG_SECURE` (`SecureScreenEffect`):** Reference-counted per-Activity window security applied strictly to Auth (`VaultSetupScreen`, `LockScreen`), Vault Backup/Restore, AD DS Suite, Calculators & Crypto Suite, and sensitive modal dialogs (`BiometricWriteGateModal`, `ChangePassphraseSheet`).
- **Local Diagnostic Logging & AIOps RAG Injection:** `SlingerLogger` rotating ring buffer (2,000 in-memory entries, 5.0 MB disk cap across `slinger_diag.log` and `slinger_diag.log.1`) with automatic `PiiRedactor` sanitization, dedicated Live Diagnostic Logs screen, and redacted log injection into `NetworkRagContextBuilder`.
- **Gemini `AQ.` Key Support & Redaction:** `GeminiApiClient` accepts both `AQ.` auth keys and legacy `AIza` keys via header auth without host rewriting or `?key=` query strings; both `PiiRedactor` and `PiiRedactionProxyImpl` redact `AQ.` and `AIza` tokens.
- **Optional Tier-4 Go Companion Agent (`companion-agent/`):** Go 1.22 mTLS 1.3 daemon for offloading root-only Linux/Layer-2 tasks.
- **Repository Governance & Documentation:** Added `README.md`, `ARCHITECTURE.md`, `SECURITY.md`, `CONTRIBUTING.md`, `LICENSE`, `NOTICE`, `.editorconfig`, `.github/` templates/CODEOWNERS/CI workflow, and `docs/TEAM_HANDOFF_AND_RELEASE_RUNBOOK.md`.

### Security & Platform Compliance
- **Dual-Layer `VpnService` Data-Plane Gating:** `VpnGatewayProbesViewModel.VERIFIED_DATA_PLANE_PROTOCOLS` and `SlingerVpnService` fail closed (`ERR_VPN_DATA_PLANE_UNAVAILABLE`) for unverified VPN backends rather than blackholing device traffic.
- **16 KB ELF64 Page-Size Compliance:** Configured `packaging.jniLibs.useLegacyPackaging = false` in `app/build.gradle.kts` for Android 15–17 compatibility.
- **Network Security Config:** Enforced global `cleartextTrafficPermitted="false"` with debug-only user CA overrides and minimal loopback/captive-portal exceptions.
- **Play Policy Readiness:** Documented `VpnService` prominent disclosure flow, `specialUse` foreground service subtype, `ACCESS_LOCAL_NETWORK` (API 37+), and foreground-only `ACCESS_FINE_LOCATION` in `docs/PLAY_CONSOLE_DECLARATIONS.md`.
- **Verified Quality Gate:** 71 suites / 336 unit tests passing (`testDebugUnitTest`) and 0 lint errors (`:app:lintRelease`).
