# Architecture — Enterweb Slinger

Enterweb Slinger is a multi-module, local-first Android application built with **Clean MVVM**, **Jetpack Compose**, **Hilt DI**, **Room (KSP)**, and a centralized **`build-logic` convention plugin** build.

---

## 1. Module Layering & Dependency Direction

Strict acyclic layering is enforced across all 13 Gradle modules:

```text
:app  ──►  :feature:*  ──►  :core:*
```

- **Zero feature-to-feature dependencies.** Feature modules (`:feature:pulse`, `:feature:probe`, `:feature:operate`, `:feature:defend`, `:feature:aiops`, `:feature:auth`) never import each other directly.
- **Cross-hub handoffs** (for example, launching an SSH session or port scan from a LAN scan host row) flow exclusively through **Entity Chaining** models (`SlingerDestination`) and `ActiveSessionRegistry` in `:core:sessions`.
- **Convention plugins** in `:build-logic:convention` eliminate duplicated Gradle boilerplate across modules:
  - `slinger.android.application` — centralizes `compileSdk = 37`, `minSdk = 34`, `targetSdk = 37`, `versionCode = 1`, `versionName = "1.0.0"`, Java 17 target, lint settings, and packaging exclusions.
  - `slinger.android.library` — shared Android library configuration.
  - `slinger.android.compose` — Compose compiler and BOM setup.
  - `slinger.android.hilt` — Hilt + KSP wiring.
  - `slinger.android.room` — Room + KSP wiring.

```mermaid
flowchart TB
    APP[":app<br/>(MainActivity, SlingerAdaptiveShell,<br/>SlingerVpnService, Glance Widgets, Settings)"]

    subgraph FEATURES["Feature Layer (No Horizontal Dependencies)"]
        AUTH[":feature:auth"]
        PULSE[":feature:pulse"]
        PROBE[":feature:probe"]
        OPERATE[":feature:operate"]
        DEFEND[":feature:defend"]
        AIOPS[":feature:aiops"]
    end

    subgraph CORE["Core Layer"]
        SESSIONS[":core:sessions<br/>(Entity Chaining & ActiveSessionRegistry)"]
        DS[":core:designsystem<br/>(Glass Theme & SecureScreenEffect)"]
        SEC[":core:security<br/>(Vault, WriteGate, PiiRedactor, SlingerLogger)"]
        NET[":core:network<br/>(Protocol/Firewall/DB Clients & VpnStateTracker)"]
        DATA[":core:data<br/>(Room DB, Repos, SAF Export, Runbooks)"]
    end

    BUILD[":build-logic:convention<br/>(Gradle Convention Plugins)"]
    AGENT["companion-agent/<br/>(Optional Go 1.22 mTLS 1.3 Daemon :8443)"]

    APP --> AUTH & PULSE & PROBE & OPERATE & DEFEND & AIOPS
    APP --> SESSIONS & DS & SEC & NET & DATA

    FEATURES --> SESSIONS & DS & SEC & NET & DATA
    NET -.->|"mTLS 1.3 (pinned cert)"| AGENT
    BUILD -.->|"applies config to"| APP & FEATURES & CORE
```

---

## 2. Adaptive Shell & Navigation Architecture

[`SlingerAdaptiveShell`](app/src/main/kotlin/in/enterweb/slinger/shell/SlingerAdaptiveShell.kt) hosts all navigation graphs inside a single adaptive layout:

- **Compact Phones:** Material 3 bottom navigation bar across the 5 hubs (`Pulse`, `Probe`, `Operate`, `Defend`, `AIOps`), full-screen tool routes, and an accessible top-bar OmniPalette launcher + Quick Theme Toggle (`NOC Dark` / `Daylight White` / `System`).
- **Tablets, Foldables & Samsung DeX:** Persistent side `NavigationRail` paired with a **master-detail split pane** listing grouped hub tools (`MasterToolSection`) on the left and live tool content on the right.
- **Isolated Global Routes:** System screens (`settings_hub`, `diagnostic_logs`, `workspaces`, `backup_restore`, `offline_assets`, `network_routing`, `runbook_builder`, `universal_exporter`) belong to `GLOBAL_ROUTES` and are intentionally popped/isolated so they never pollute individual hub back stacks or cross-hub saved state.
- **Cross-Hub Tool Placement:** Selected tools whose implementation resides in one module are surfaced under the operationally intuitive hub in the menu IA (e.g., `pulse_intrusion` surfaces under **Defend**, and `aiops_companion` surfaces under **Operate**) via `hubForRoute()`.

---

## 3. Security Boundaries & Trust Model

### 3.1 Hardware-Backed Secret Storage (`CredentialVault`)
[`CredentialVaultImpl`](core/security/src/main/kotlin/in/enterweb/slinger/core/security/CredentialVaultImpl.kt) encrypts credentials, SSH keys, API tokens, and vault data at rest using **AndroidKeyStore AES-256-GCM** (`AES/GCM/NoPadding`, 128-bit authentication tag). Keys prefer **StrongBox** (`setIsStrongBoxBacked(true)`) and gracefully fall back to the device hardware TEE when `StrongBoxUnavailableException` is thrown.

### 3.2 Scoped Screen-Capture Protection (`SecureScreenEffect`)
Rather than locking the entire app behind a blanket `FLAG_SECURE`, [`SecureScreenEffect()`](core/designsystem/src/main/kotlin/in/enterweb/slinger/core/designsystem/components/SecureScreenEffect.kt) implements a **reference-counted per-Activity `FLAG_SECURE` registry**. Overlapping sensitive composables safely keep `FLAG_SECURE` active until the last one disposes. It is applied strictly to:
- `VaultSetupScreen` and `LockScreen` (`:feature:auth`)
- `BackupRestoreScreen` (`:app` settings)
- `ActiveDirectorySuiteScreen` (LAPS/BitLocker exposure, `:feature:operate`)
- `CalculatorsCryptoDataSuiteScreen` (key/crypto output, `:feature:probe`)
- Sensitive dialog windows (`BiometricWriteGateModal`, `ChangePassphraseSheet`)

Non-sensitive diagnostic screens remain capturable for field reporting and visual QA.

### 3.3 Deterministic Biometric Write-Gate (`WriteGateController`)
[`WriteGateControllerImpl`](core/security/src/main/kotlin/in/enterweb/slinger/core/security/WriteGateControllerImpl.kt) serializes every state-mutating request (`requestMutex`) and suspends until the user reviews a visual diff and completes `BiometricPrompt`. Approval verifies the submitted SHA-256 digest of `action.proposedDiff` in constant time via `MessageDigest.isEqual()`, rejecting tampered diffs before execution.

### 3.4 Two-Tier Redaction (`PiiRedactor` vs. `PiiRedactionProxy`)
1. **[`PiiRedactor`](core/security/src/main/kotlin/in/enterweb/slinger/core/security/PiiRedactor.kt) (Local Diagnostics):** Sanitizes PEM/OpenSSH/PGP private key blocks, cloud/API keys (including Gemini `AQ.` auth keys and legacy `AIza` keys), GitHub/Slack tokens, JWTs, Bearer/Basic headers, WireGuard/IPsec PSKs, SNMP communities, XML secret tags, URL userinfo/secret query parameters, emails, user identifiers, and SSIDs — while **preserving IP addresses, ports, CIDRs, HTTP statuses, and error codes** so local logs stay actionable.
2. **[`PiiRedactionProxyImpl`](core/security/src/main/kotlin/in/enterweb/slinger/core/security/PiiRedactionProxyImpl.kt) (Outbound Cloud AI):** Additionally tokenizes private/public IPv4 & IPv6 addresses, MAC addresses (colon/hyphen & Cisco dotted), and internal hostnames (`.local`, `.lan`, `.internal`, `.corp`, `.home`, `.intranet`) into ephemeral in-memory placeholders before any prompt leaves the device. Gemini API calls in [`GeminiApiClient`](feature/aiops/src/main/kotlin/in/enterweb/slinger/feature/aiops/llm/GeminiApiClient.kt) pass keys via headers without rewriting hosts based on key prefix (`AQ.` vs. `AIza`) or appending `?key=`.

### 3.5 Rotating Local Diagnostic Logger (`SlingerLogger`)
[`SlingerLogger`](core/security/src/main/kotlin/in/enterweb/slinger/core/security/logging/SlingerLogger.kt) is initialized in [`SlingerApp`](app/src/main/kotlin/in/enterweb/slinger/SlingerApp.kt) at `<filesDir>/logs`. It retains up to **2,000 entries** in an in-memory ring buffer exposed via `StateFlow` and persists asynchronously to rotating files capped at **5.0 MB** (`2.5 MB` active `slinger_diag.log` + `2.5 MB` rotated `slinger_diag.log.1`). Every entry passes through `PiiRedactor` prior to storage, and `NetworkRagContextBuilder` feeds recent entries through `SlingerLogger.getRecentForAiOps()` (still subject to `PiiRedactionProxy` for cloud AI).

### 3.6 Network Security Policy
[`app/src/main/res/xml/network_security_config.xml`](app/src/main/res/xml/network_security_config.xml) disables cleartext HTTP globally (`cleartextTrafficPermitted="false"`), restricts trust anchors in release builds to system CAs (user CAs enabled only in `<debug-overrides>`), and permits cleartext HTTP solely for loopback Pocket Staging (`localhost`, `127.0.0.1`) and standard captive-portal probing (`connectivitycheck.gstatic.com`).

---

## 4. `VpnService` Dual-Layer Data-Plane Gating

Enterweb Slinger never routes device traffic into a stub or sink TUN interface. Protection operates in two layers:

1. **ViewModel Pre-Flight Gate:** [`VpnGatewayProbesViewModel.VERIFIED_DATA_PLANE_PROTOCOLS`](feature/defend/src/main/kotlin/in/enterweb/slinger/feature/defend/tools/VpnGatewayProbesViewModel.kt) explicitly lists only protocols with a verified end-to-end encrypted TUN backend (currently `emptySet()` in `1.0.0`). Any unverified protocol fails fast *before* `startForegroundService()`, emitting `SlingerError.UnsupportedDevice` (`ERR_VPN_DATA_PLANE_UNAVAILABLE`), logging via `SlingerLogger`, and transitioning state to `VpnConnectionState.ERROR`.
2. **Service Defense-in-Depth Guard:** [`SlingerVpnService`](app/src/main/kotlin/in/enterweb/slinger/services/SlingerVpnService.kt) immediately satisfies Android 14+ `startForeground(..., FOREGROUND_SERVICE_TYPE_SPECIAL_USE)`, checks for captive portals (`NET_CAPABILITY_CAPTIVE_PORTAL`), observes transport handoffs, and refuses to call `VpnService.Builder.establish()` for any unbacked protocol—tearing down cleanly with `ERR_VPN_DATA_PLANE_UNAVAILABLE`.

---

## 5. Optional Tier-4 Companion Agent (`companion-agent/`)

Root-only Linux and Layer-2 operations that unrooted Android blocks (`dhcp67`, `tftp69`, `tcpdump`, `nmap`, `arping`, `cdp_lldp`, `ansible`) can be offloaded to the standalone **Go 1.22** daemon in [`companion-agent/`](companion-agent/). It communicates directly with the user's self-hosted Linux or Raspberry Pi jump host over **mutual-TLS 1.3** (default `:8443`) using pinned client/server certificates (`certs/server.crt`, `certs/server.key`, `certs/ca.crt`), streaming newline-delimited JSON `TaskResponse` frames back to `CompanionAgentClientImpl` in `:core:network`.

---

## 6. Binary & Packaging Hardening

- **16 KB ELF64 Page-Size Compliance:** [`app/build.gradle.kts`](app/build.gradle.kts) sets `packaging.jniLibs.useLegacyPackaging = false` so native libraries are stored uncompressed and page-aligned for Android 15–17 16 KB page-size devices.
- **R8 / ProGuard:** Release builds enable `isMinifyEnabled = true` and `isShrinkResources = true`, with reflection-safe keep rules in [`app/proguard-rules.pro`](app/proguard-rules.pro) covering Kotlinx Serialization, Hilt, Room, Glance, and protocol libraries.
