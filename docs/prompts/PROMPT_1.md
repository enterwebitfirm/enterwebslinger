# Prompt 1: Staging the Development Environment & Core Architecture (Android Studio Agent)

> **How to run in Android Studio:**
> 1. Close the `New Project -> Create with AI...` dialog so you stay inside your open `EnterwebSlinger` repo.
> 2. Open the right-hand **Agent** panel and confirm you have saved `GEMINI.md` and `docs/PRD_Enterweb_Slinger.md` in your repo.
> 3. Paste the prompt below directly into the Agent input box. It uses `/plan` and `@` mentions so the Agent inspects your existing `build-logic` before making edits and verifies the build via Gradle.

---

~~~markdown
/plan @GEMINI.md @docs/PRD_Enterweb_Slinger.md

We are executing **Phase 1 of 4: Staging the Development Environment & Core Architecture** inside this `EnterwebSlinger` repository (`in.enterweb.slinger`).

First, inspect the existing `settings.gradle.kts`, root `build.gradle.kts`, `gradle/libs.versions.toml`, and `build-logic/` convention plugins so we build cleanly on top of what already exists without breaking Gradle sync. Do NOT implement full UI screens, live protocol engines, or full authentication logic yet—focus strictly on a compiling, modular Android 14–17 (API 34–37) foundation.

### 1. Multi-Module Gradle & `build-logic` Staging
Update `settings.gradle.kts`, `gradle/libs.versions.toml`, and `build-logic/` convention plugins to wire the complete Clean MVVM module graph (`minSdk = 34`, `targetSdk = 37`, `compileSdk = 37`, Kotlin 2.x, KSP, Compose BOM, Material 3 Adaptive):
- `:app` (Application shell, Hilt root, Adaptive Navigation host, Glance Widgets, Quick Settings Tiles)
- `:core:designsystem` (NOC Dark Mode Material 3 theme tokens & typography contracts)
- `:core:security` (`CredentialVault`, `AuthSessionManager`, `WriteGateController`, `PiiRedactionProxy` contracts)
- `:core:network` (Android 17 Local Network Permission Gate, `VpnService` dual-mode scaffolding, USB-OTG Serial Host contracts, protocol client interfaces, Tier-4 mTLS 1.3 Companion Agent contract)
- `:core:data` (Room database schema & DAOs for host profiles, nicknames, runbooks, uptime history, bounded telemetry ring buffers, offline OUI/CVE tables; SAF Universal Report Exporter contract)
- `:core:sessions` (Active Sessions Registry & Contextual Entity Tool Chaining router)
- `:feature:auth` (Authentication state machine & Vault unlock contracts)
- `:feature:pulse` (Hub 1: Observe & Monitor)
- `:feature:probe` (Hub 2: Diagnose & Inspect)
- `:feature:operate` (Hub 3: Manage, Transfer, Stage & Automate)
- `:feature:defend` (Hub 4: VPN, Firewalls, Recon & AAA)
- `:feature:aiops` (Hub 5: Hybrid Edge + Cloud AI Engineer)

### 2. Verified Dependency Catalog (`gradle/libs.versions.toml`)
Add conflict-free, verified Maven coordinates for:
- Hilt DI, Coroutines/Flow, Kotlinx Serialization, Type-Safe Navigation Compose, Room (KSP), DataStore Preferences, Lifecycle Process.
- OkHttp, Ktor Client/Server (Pocket Staging Servers & REST/WS), SSHJ / Apache MINA SSHD, SNMP4J, UnboundID LDAP SDK (AD DS), SMBJ (SMB2/3), JGit, Eclipse Paho MQTT, gRPC-Kotlin, USB-Serial-for-Android (FTDI, CH340, CP210x, PL2303), WireGuard-Android, BouncyCastle (`bcprov-jdk18on`, `bcpkix-jdk18on`).
- AndroidX Biometric, AppAuth-Android (optional OIDC/PKCE SSO), WorkManager, Jetpack Glance, CameraX, ML Kit Text Recognition & Barcode Scanning, Google AI Edge / AICore (Gemini Nano) & LiteRT-LM.

### 3. Manifest, XML Resources & R8/ProGuard Configs
Create/update in `:app`:
1. `AndroidManifest.xml` with standard & Android 17 permissions (`INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `CHANGE_WIFI_STATE`, `ACCESS_LOCAL_NETWORK`, `NEARBY_WIFI_DEVICES`, `ACCESS_FINE_LOCATION`, `BLUETOOTH_SCAN`, `BLUETOOTH_CONNECT`, `READ_PHONE_STATE`, `USE_BIOMETRIC`, `CAMERA`, `NFC`, `RECORD_AUDIO`, `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `FOREGROUND_SERVICE_DATA_SYNC`), optional hardware features (`usb.host`, `nfc`, `camera`, `bluetooth_le` with `required="false"`), `SlingerVpnService`, `SlingerForegroundService`, USB-OTG attachment intent filter (`@xml/device_filter`), 4 Quick Settings `TileService` stubs (VPN, PCAP, Staging Servers, AI Voice Mode), and Glance `AppWidgetReceiver`.
2. `res/xml/device_filter.xml` covering FTDI, CH340, CP210x, and PL2303 USB-serial adapters.
3. `res/xml/network_security_config.xml` enforcing HTTPS by default while cleanly allowing RFC 1918 local LAN cleartext where required for gateway admin, staging servers, and lab probes.
4. `proguard-rules.pro` protecting Kotlinx Serialization, Room, SNMP4J, UnboundID LDAP, SSHJ, BouncyCastle, and gRPC reflection classes.

### 4. Architectural Contracts & Hilt DI Wiring
Implement clean Kotlin contracts, sealed models, and Hilt stub bindings across `:core:*` and `:app`:
1. Type-Safe Navigation Routes (`SlingerDestination`: `AuthGate`, `Pulse`, `Probe`, `Operate`, `Defend`, `AIOps`, plus parameterized entity deep-link routes).
2. `NetworkEntity` (`Ipv4`, `Ipv6`, `Cidr`, `MacAddress`, `Domain`, `Asn`, `AdObject`, `PcapArtifact`) and `BreadcrumbNode` for Contextual Entity Tool Chaining.
3. `ActiveSessionRegistry` tracking live concurrent sessions (`SshTerminal`, `UsbSerial`, `ContinuousMtr`, `IPerf3Run`, `PcapCapture`, `VpnTunnel`, `StagingServer`).
4. `LocalNetworkGate` contract detecting API 37+ `ACCESS_LOCAL_NETWORK` status and classifying LAN TCP timeouts & UDP `EPERM`.
5. `CredentialVault`, `AuthSessionManager`, `WriteGateController`, and `PiiRedactionProxy` interfaces.
6. `CompanionAgentClient` mTLS 1.3 RPC contract (`Dhcp67Stage`, `Tftp69Stage`, `PromiscuousTcpdump`, `RawNmapScan`, `Arping`, `PassiveCdpLldp`, `AnsiblePlaybook`).

### 5. Mandatory Verification Before Finishing
After writing all files:
1. Run `./gradlew assembleDebug` (and Gradle sync).
2. Fix any version catalog conflicts, KSP/Hilt errors, manifest merge issues, or `build-logic` compilation failures until the debug APK builds cleanly with zero errors.
3. Summarize the created module tree and confirm readiness for Phase 2.
~~~