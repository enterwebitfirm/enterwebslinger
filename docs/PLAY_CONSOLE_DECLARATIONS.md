# Play Console Declarations — Enterweb Slinger

**Application Name:** Enterweb Slinger  
**Package Name:** `in.enterweb.slinger`  
**Publisher:** Enterweb  
**SDK Targets:** `minSdk = 34` (Android 14), `targetSdk = 37` (Android 17), `compileSdk = 37`  
**Product Page:** https://enterweb.in/products/enterweb-slinger  
**Privacy Policy:** https://enterweb.in/app-privacy-policy  

---

## Foreground Service Types
- **`specialUse`** (`SlingerVpnService`): Declared on `in.enterweb.slinger.services.SlingerVpnService` in `app/src/main/AndroidManifest.xml` with `android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE` set to `"Local Network Diagnostic and Enterprise VPN Tunnel Workbench"`. No `dataSync` foreground service is declared or used in `AndroidManifest.xml`.
- **Justification (Play Console copy-paste):** Enterweb Slinger is a user-initiated enterprise network engineering workbench. `SlingerVpnService` uses `specialUse` exclusively to manage local diagnostic routing and enterprise VPN tunnel sessions explicitly started by the engineer, displaying an ongoing foreground notification with a one-tap disconnect action while active. It does not run automatic background syncing or telemetry collection.

---

## `VpnService` Policy Declaration
- **Core Purpose (Play Console copy-paste):** Enterweb Slinger provides enterprise network diagnostics and user-configured VPN profile management/tunneling directly to VPN gateways designated by the operator. Enterweb does not operate VPN exit servers, inspect traffic outside active user-started sessions, monetize traffic, or collect/share connection logs or browsing activity with third parties.
- **User-Initiated Prominent Disclosure Flow (for ≤ 90s Play Console review video):**
  1. Open **Defend → VPN Workbench** (or **Settings → Readiness Center → Authorize VPN**).
  2. Tap **Connect** (or **Authorize VPN**).
  3. The prominent in-app **VPN SERVICE DATA DISCLOSURE** dialog appears **before** `VpnService.prepare()` is called. It requires explicit affirmative action (**ACCEPT & CONTINUE** or **DECLINE**); outside tap is disabled (`dismissOnClickOutside = false`) and Back behaves strictly like Decline without persisting acceptance or launching the system VPN prompt.
  4. Declining dismisses cleanly with no loop or crash; tapping **Connect** again cleanly re-triggers the disclosure.
  5. Accepting persists acceptance in `slinger_vpn_disclosure` SharedPreferences and launches the Android OS `VpnService.prepare()` confirmation dialog.
- **Encrypted Data-Plane Gating Status:**
  - `VpnGatewayProbesViewModel` (`feature/defend/src/main/kotlin/in/enterweb/slinger/feature/defend/tools/VpnGatewayProbesViewModel.kt`) gates non-data-plane protocols (`PPTP`, `L2TP_IPSEC`, and unimplemented/stubbed backends) prior to calling `startForegroundService()`: it emits typed `SlingerError.UnsupportedDevice` (`ERR_VPN_DATA_PLANE_UNAVAILABLE`), logs via `SlingerLogger.recordError("DEFEND", "VPN", ...)`, and transitions session state to `VpnConnectionState.ERROR`.
  - `SlingerVpnService` (`app/src/main/kotlin/in/enterweb/slinger/services/SlingerVpnService.kt`) retains its fail-safe guard as defense-in-depth, refusing to call `VpnService.Builder.establish()` for any protocol without an active encrypted data plane and returning `ERR_VPN_DATA_PLANE_UNAVAILABLE` rather than blackholing device traffic through an unencrypted/sink TUN.

---

## `ACCESS_LOCAL_NETWORK` Declaration (Android 17+ / API 37+)
- **Manifest Declaration:** `<uses-permission android:name="android.permission.ACCESS_LOCAL_NETWORK" />` (`app/src/main/AndroidManifest.xml`).
- **Play Console Justification (copy-paste):**
  > Enterweb Slinger is a specialized enterprise network engineering and system administration tool used by IT/NOC engineers to diagnose and manage local LAN infrastructure they own or administer. On Android 17 (API 37+), `ACCESS_LOCAL_NETWORK` is required strictly for user-initiated on-device LAN operations—including subnet discovery (Multi-Protocol LAN Scanner), gateway/DNS reachability checks (Ping, MTR, iPerf3), SNMP/SSH/WinRM/SMB/API administration of local switches, routers, servers, and printers, and local diagnostic receivers (Syslog, SNMP Traps, NetFlow). All local network traffic stays strictly between the user's device and the targeted LAN hosts; Enterweb does not scan silently in the background, harvest LAN topology, or transmit local network data to Enterweb servers or third parties.
- **Runtime Gating:** Checked at runtime on API 37+ via `LocalNetworkGateImpl` and `PermissionReadinessRepository` (`READ_ONLY` detection + user-triggered runtime permission request with `NEARBY_WIFI_DEVICES` used on API 34–36).

---

## `ACCESS_FINE_LOCATION` Declaration (Foreground Only — No Background Location)
- **Manifest Declaration:** `<uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" />` and `<uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION" />`. **No** `ACCESS_BACKGROUND_LOCATION` is declared.
- **Play Console Justification (copy-paste):**
  > Enterweb Slinger requests foreground `ACCESS_FINE_LOCATION` solely because Android requires it to read active Wi-Fi metadata (SSID, BSSID, channel, RSSI, scan results) and cellular radio cell identifiers (`PCI`, `EARFCN`/`ARFCN`, `RSRP`, `RSRQ`) for professional RF engineering features: the Wi-Fi Channel Congestion Analyzer, Roaming Monitor, Floorplan RF Heatmap walk survey, and Cellular RF Telemetry screen. Enterweb Slinger does **not** track, log, store, or transmit the user's geographic/GPS coordinates to Enterweb servers or third parties, and does not access location in the background.
- **Core Feature Impact if Denied:** Users who decline `ACCESS_FINE_LOCATION` can still use all SSH, DNS, TLS, WHOIS, VPN profile management, and LAN socket tools that do not depend on Android Wi-Fi scan/cell APIs.

---

## App Access & Reviewer Instructions (`/feature:auth`)
- **First-Run Vault Setup:** There is **no hardcoded default passphrase** or bypass credential in production code.
- **Review Unlock Instructions:** On first launch, the app opens `VaultSetupScreen`, where the reviewer creates their own temporary master passphrase (minimum 8 characters) and may optionally enable device biometric unlock. All data remains strictly local on the device.

---

## Data Safety Summary Cross-Check
- **Data collected by Enterweb:** None. All diagnostics, credentials (Android Keystore AES-256-GCM), and captures stay locally on-device.
- **Data shared with third parties:** None by default. External endpoints (user-configured VPN gateways, Cloud AI after `PiiRedactionProxy`, WHOIS/DoH/Shodan/SIEM/ITSM APIs) receive requests only when explicitly configured and triggered by the user.
- **Account / data deletion:** No Enterweb cloud account exists; users can wipe individual profiles inside the app or erase all app data and Keystore keys via **Android Settings → Apps → Enterweb Slinger → Clear Storage** or uninstall.
- **Privacy Policy URL:** https://enterweb.in/app-privacy-policy
