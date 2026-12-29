# Implementation Plan: 5 High-Priority Core Platform & MSP Management Features

Enterweb Slinger (`in.enterweb.slinger`) — Targeting Android 14–17 (API 34–37)

## Executive Summary
This plan details the implementation of the 5 high-priority core platform & MSP management features:
1. **Multi-Site / Client Workspaces (MSP Isolation)**
2. **Unified Settings & Permission Readiness Center**
3. **Encrypted Vault & Workspace Backup / Restore (`.slingerbackup`)**
4. **Offline Database & Asset Manager**
5. **Global Interface Binding & Bastion Proxy Settings**

All screens will adhere strictly to our **Glassmorphism Dark / Daylight White** dynamic theme tokens (no hardcoded dark backgrounds), respect `statusBarsPadding()` and `navigationBarsPadding()` with zero header overlap, and integrate seamlessly into `SlingerDestination`, `SlingerAdaptiveShell`, and `OmniPalette`.

---

## Architecture & Module Allocation

```
:app
  ├── shell/
  │    ├── SlingerAdaptiveShell.kt (Top-bar Workspace Pill, Settings & Proxy badges)
  │    ├── OmniPalette.kt & OmniSearchEngine.kt (New routes & slash commands)
  │    └── WorkspaceSwitcherSheet.kt
  ├── settings/
  │    ├── SettingsHubScreen.kt
  │    ├── WorkspaceManagementScreen.kt
  │    ├── BackupRestoreScreen.kt
  │    ├── OfflineAssetManagerScreen.kt
  │    └── NetworkRoutingScreen.kt
:core:data
  ├── local/
  │    ├── WorkspaceEntity.kt & WorkspaceDao.kt
  │    ├── OfflineAssetEntity.kt & OfflineAssetDao.kt
  │    ├── SlingerDatabase.kt (Version 7, Migration 6->7)
  │    └── migrations/MIGRATION_6_7.kt
  ├── workspace/
  │    └── WorkspaceManager.kt (@Singleton)
  └── assets/
       ├── OfflineAssetManager.kt (@Singleton)
       └── OfflineAssetRefreshWorker.kt (WorkManager)
:core:security
  ├── backup/
  │    └── SlingerBackupManager.kt (Argon2id + AES-256-GCM + AAD)
  └── vault/ (workspaceId & isGlobal scoping)
:core:network
  ├── routing/
  │    ├── NetworkRoutingConfig.kt
  │    ├── GlobalNetworkRoutingManager.kt
  │    ├── NetworkBindingProvider.kt (@Singleton)
  │    └── ProxyBypassMatcher.kt
  └── readiness/
       └── PermissionReadinessRepository.kt (@Singleton)
:core:sessions
  └── navigation/
       └── SlingerDestination.kt (SettingsHub, Workspaces, BackupRestore, OfflineAssets, NetworkRouting)
```

---

## Phase-by-Phase Implementation Details

### Phase 1: Multi-Site / Client Workspaces (MSP Isolation)
* **Room Schema & Migration:**
  - Create `WorkspaceEntity` (`id`, `name`, `clientCode`, `subnetHint`, `colorHex`, `notes`, `createdAt`, `isDefault`).
  - Create `WorkspaceDao` with Flow queries and CRUD operations.
  - Add `workspaceId: String = "default_workspace"` and indexes to `host_profiles`, `runbooks`, `vault_credentials` (plus `isGlobal: Boolean`), `host_watch_targets`, `speed_test_results`.
  - Create `MIGRATION_6_7` to create `workspaces` table, seed default workspace, alter tenant tables to add `workspaceId`, and create indexes safely without data loss.
* **WorkspaceManager:**
  - `@Singleton WorkspaceManager` persisting `activeWorkspaceId` (defaults to `"default_workspace"`), exposing `activeWorkspace: StateFlow<WorkspaceEntity>`, `workspaces: StateFlow<List<WorkspaceEntity>>`.
  - Scoping queries across DAOs with `workspaceId`.
  - Scoping `VaultStorageAdapterImpl` and `CredentialVault` so client A's credentials never appear in client B's workspace (while allowing `isGlobal` shared keys).
* **UI:**
  - Compact `WorkspacePill` in `SlingerAdaptiveShell` header.
  - `WorkspaceSwitcherSheet`: 1-tap workspace switching, create, edit, delete (with confirmation dialog).
  - `WorkspaceManagementScreen`: comprehensive management with per-site item counts.

### Phase 2: Unified Settings & Permission Readiness Center
* **Live Readiness Inspector (`PermissionReadinessRepository`):**
  - Evaluates 9 subsystem readiness items:
    1. Android 17 Local Network (`ACCESS_LOCAL_NETWORK` / `NEARBY_WIFI_DEVICES`)
    2. Location & System GPS toggle (`ACCESS_FINE_LOCATION` + `LocationManager.isLocationEnabled()`)
    3. Bluetooth & Radio (`BLUETOOTH_SCAN`, `BLUETOOTH_CONNECT` + `BluetoothAdapter.isEnabled`)
    4. Cellular RF (`READ_PHONE_STATE`)
    5. Camera & Activity Recognition (`CAMERA`, `ACTIVITY_RECOGNITION`)
    6. NFC Hardware & Radio (`NfcAdapter.isEnabled`)
    7. Notifications (`POST_NOTIFICATIONS`)
    8. Battery Optimization / Doze Exemption (Play-Store-safe check via `PowerManager.isIgnoringBatteryOptimizations` with instructions for Samsung One UI)
    9. VPN Consent & USB-OTG Host (`VpnService.prepare` + `UsbManager.deviceList`)
  - Provides status (`READY`, `DEGRADED`, `BLOCKED`), description, and 1-tap intent/action launcher.
* **UI:**
  - `SettingsHubScreen`:
    - Overall Readiness Score Card (e.g., `8/9 Ready`) + live checklist with 1-tap fix buttons.
    - Glass cards linking to Appearance, Master Passphrase, Workspaces, Backup/Restore, Offline Assets, Interface/Proxy, External AI/PII, and About/Privacy.

### Phase 3: Encrypted Vault & Workspace Backup / Restore (`.slingerbackup`)
* **Cryptographic Archive Format:**
  - Binary/JSON archive with header:
    - `magic`: `"SLGRBK1"`
    - `kdf`: `"Argon2id"` (BouncyCastle `Argon2BytesGenerator`, fallback PBKDF2 600k iterations)
    - `salt`: 16 random bytes
    - `nonce`: 12 random bytes
    - `createdAt`, `workspaceCount`, `includesVaultSecrets`, `includesFloorplans`
  - AES-256-GCM encryption with header as Additional Authenticated Data (AAD).
* **Backup & Restore Flow:**
  - Export: Biometric / Master Passphrase check if secrets included -> prompt user for Backup Passphrase (min 10 chars) -> SAF `CreateDocument` -> encrypt & save.
  - Import: SAF `OpenDocument` -> prompt passphrase -> verify AAD & decrypt (catch `AEADBadTagException` with clear error) -> preview contents -> Merge into Existing or Import as New Workspace -> re-encrypt credentials under target phone's AndroidKeyStore.
* **UI:**
  - `BackupRestoreScreen` with tabbed or card-based Export/Import flow and visual progress/confirmation.

### Phase 4: Offline Database & Asset Manager
* **Asset Registry (`OfflineAssetManager` & Room `OfflineAssetEntity`):**
  - Track 4 offline engines:
    1. IEEE OUI Vendor Database
    2. Offline CVE & Service Banner Signature DB
    3. Offline GeoIP & ASN Lookup DB
    4. On-Device LLM Weights (Gemini Nano AICore / LiteRT-LM `.litertlm`)
  - Status tracking (`INSTALLED`, `UPDATING`, `OUTDATED`, `NOT_INSTALLED`, `ERROR`), SHA-256 verification, record count, disk size.
  - WorkManager `OfflineAssetRefreshWorker` (Periodic, unmetered Wi-Fi + battery not low).
* **UI:**
  - `OfflineAssetManagerScreen` with cards, progress bars, Update, SAF Import, Checksum Verification, Clear Cache, and Scheduled Refresh toggle.

### Phase 5: Global Interface Binding & Bastion Proxy Settings
* **Manifest & Engine:**
  - Add `<uses-permission android:name="android.permission.CHANGE_NETWORK_STATE" />` to `AndroidManifest.xml`.
  - `NetworkRoutingConfig` (Interface Mode, Proxy Mode, Host, Port, Credentials in Vault, Bypass list).
  - `NetworkBindingProvider`:
    - `ConnectivityManager.requestNetwork()` for interface pinning (`WIFI`, `ETHERNET`, `CELLULAR`, `VPN`).
    - `createBoundSocket()`, `bindDatagramSocket()`, `resolveHost()`.
    - Dynamic `OkHttpClient` configurator.
    - `ProxyBypassMatcher` for CIDR ranges (`10.0.0.0/8`, `192.168.0.0/16`, `172.16.0.0/12`) and wildcards (`*.local`).
* **UI:**
  - `NetworkRoutingScreen` with live detected interfaces (IPs & status), interface pinning radio, SOCKS5/HTTP/Active SSH `-D` proxy configuration, bypass CIDR editor, and "Test Routing & Egress IP" button.
  - Top bar routing/proxy active badge in `SlingerAdaptiveShell`.

---

## Verification & Testing
1. Unit tests:
   - `WorkspaceScopingTest.kt`: verify workspace isolation, default workspace seeding, and migration integrity.
   - `SlingerBackupSecurityTest.kt`: verify Argon2id key derivation, AES-256-GCM round-trip, wrong passphrase rejection (`AEADBadTagException`), and AAD tamper rejection.
   - `ProxyBypassMatcherTest.kt`: verify CIDR matching (`10.0.0.0/8`, `192.168.1.5`, `172.16.0.0/12`) and wildcard domain matching (`*.local`, `localhost`).
   - `OfflineAssetChecksumTest.kt`: verify SHA-256 checksum computation and validation.
2. Gradle build:
   - Run `assembleDebug` and `testDebugUnitTest` to ensure 100% compilation and green test suite.
