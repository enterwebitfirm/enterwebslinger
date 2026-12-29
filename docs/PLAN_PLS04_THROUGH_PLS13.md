# Implementation Plan: PLS-04 through PLS-13 Upgrades & Fixes

**Module:** `:feature:pulse` and supporting `:core:*` modules (`:core:data`, `:core:network`, `:core:security`, `:core:designsystem`)  
**Strict Guardrail:** Preserve and do NOT modify or regress **PLS-01 (Live Network Dashboard)**, **PLS-02 (Gateway Admin Launcher)**, or **PLS-03 (Signal & Throughput Charts)**.

---

## 1. Executive Summary

This plan details the exact architectural, engine-level, and UI-level upgrades across **PLS-04 through PLS-13** to resolve crashes, UI lag, and inaccuracies while adhering to Enterweb Slinger's Dark Mode NOC aesthetic, Android 14–17 compliance (including Android 17 `ACCESS_LOCAL_NETWORK`), and strict security requirements.

---

## 2. Detailed Technical Plan for Each Fix

### 1. PLS-04 — Multi-Protocol LAN Scanner (Fix Probe Startup Crash)
* **Crash Vectors Targeted:**
  - Android 17 `ACCESS_LOCAL_NETWORK` / `SecurityException` / `ErrnoException (EPERM)` when opening sockets.
  - Subnet CIDR overruns (`/16`, `/8`) leading to Linux file descriptor (FD) exhaustion and OutOfMemoryError.
  - `NsdManager.discoverServices()` throwing `IllegalArgumentException: listener already registered` or failing unregistration.
* **Architecture Fixes:**
  - In `LanScannerViewModel.kt`, attach a `CoroutineExceptionHandler` to `viewModelScope.launch` to trap uncaught coroutine panics.
  - In `LanScannerEngine.kt`, cap parallel socket connections using `Semaphore(24)` on `Dispatchers.IO`.
  - Enforce subnet CIDR boundary: if prefix length < 22 (> 1,024 hosts), clamp the sweep to 1,024 addresses and display a warning banner: *"Subnet sweep capped at /22 (1,024 hosts max) to prevent memory & socket FD exhaustion"*.
  - In `MdnsProbe.kt`, guard listener registration state with an atomic tracking set; wrap `stopServiceDiscovery` in `runCatching { }`.
  - Validate `LocalNetworkGate.checkPermissionStatus()` before starting scans; surface actionable errors if denied.

---

### 2. PLS-05 — MAC Vendor Lookup (Advanced MAC Intelligence)
* **Target Improvements:**
  - Support any input format: `AA:BB:CC:DD:EE:FF`, `AA-BB-CC-DD-EE-FF`, `AABB.CCDD.EEFF`, raw 12 hex.
  - **IEEE Block Type:** Classify MA-L (24-bit OUI), MA-M (28-bit), MA-S (36-bit), IAB, and CID.
  - **Bit-Level Breakdown:** Show first octet binary (`b7..b0`), highlighting:
    - Bit 0 (I/G): `0` = Unicast, `1` = Multicast / Broadcast.
    - Bit 1 (U/L): `0` = Globally Unique (IEEE OUI), `1` = Locally Administered / OS Privacy Randomized MAC.
    - OS Randomization detection (second nibble `2`, `6`, `A`, `E`).
  - **Protocol & Addressing Conversions:**
    - Canonical formats (Colon, Hyphen, Cisco dot-notation, Bare Uppercase/Lowercase).
    - IPv6 EUI-64 Interface ID & Link-Local (`fe80::...`) with step-by-step U/L bit flip visualization.
    - IPv6 Solicited-Node Multicast (`ff02::1:ffXX:XXXX`) and Ethernet Multicast MAC mapping (`33:33:ff:XX:XX:XX`).
    - Special-Purpose MAC detection: VRRP (`00:00:5E:00:01:xx`), HSRP v1/v2 (`00:00:0C:07:AC:xx` / `00:00:0C:9F:F0:xx`), STP Multicast (`01:80:C2:...`), Cisco CDP/PVST+ (`01:00:0C:CC:CC:CC`), and Hypervisor virtual NICs (VMware, Hyper-V, KVM, VirtualBox, Docker).

---

### 3. PLS-06 — Interactive Network Topology Map (Strict Bounds Containment & Zero Overlap)
* **Target Improvements:**
  - Wrap the Topology Canvas in a dedicated `Box` with:
    `Modifier.fillMaxWidth().weight(1f).clipToBounds().clip(RoundedCornerShape(16.dp)).zIndex(0f)`
    guaranteeing that transformed nodes, edges, labels, or pan/zoom offsets never bleed outside the map viewport.
  - Clamp `zoomScale` strictly between `0.5f` and `3.0f`.
  - Clamp pan offsets (`panOffsetX`, `panOffsetY`) based on viewport `IntSize` so the graph remains reachable.
  - Add overlay controls in the map corner: **Fit to Screen**, **Zoom In (+)**, **Zoom Out (-)**, and **Lock / Unlock Pan** toggle to prevent drag gestures from fighting page scrolling.

---

### 4. PLS-07 — Internet Speed & Bufferbloat Test (Eliminate UI Lag)
* **Target Improvements:**
  - Offload all HTTP stream byte reading and concurrent RTT pings to `Dispatchers.IO`.
  - Pre-allocate a single 64 KB `ByteArray` per stream; zero byte-array allocations inside the read loop.
  - Throttle UI updates to **every 150ms** (`System.currentTimeMillis() - lastEmit >= 150`) instead of emitting on every socket chunk.
  - Pre-allocate a 60-point circular ring buffer for real-time speed and latency sparklines.
  - In `NocSparklineChart` and test graphs, reuse pre-allocated `Path` instances without creating objects inside `onDraw`.

---

### 5. PLS-08 — Wi-Fi Scanner & Channel Congestion (Responsive Clipped Graph + Zero Overlap)
* **Target Improvements:**
  - Wrap Channel Congestion Canvas in a strict `Modifier.fillMaxWidth().height(240.dp).clipToBounds()` container.
  - Dynamic channel spacing:
    - 2.4 GHz: Ch 1–14 fitted horizontally across `size.width`.
    - 5 GHz: Ch 36–165 with horizontal pan/zoom.
    - 6 GHz: Ch 1–233 with horizontal pan/zoom.
  - Interactive AP bell curves: tapping an AP curve highlights it with a crisp tooltip (SSID, BSSID, Ch, Width, RSSI, Security) and selects/scrolls to it in the AP list below.

---

### 6. PLS-09 — Wi-Fi Roaming Event Monitor (Stronger Detection Logic)
* **Target Improvements:**
  - Event-driven engine using `ConnectivityManager.NetworkCallback(NetworkCallback.FLAG_INCLUDE_LOCATION_INFO)` (`onCapabilitiesChanged`, `onLinkPropertiesChanged`, `onLost`), backed by a lightweight 500ms `WifiInfo` state machine on `Dispatchers.IO`.
  - Precise event classification:
    - **Inter-AP Roam:** BSSID change with same SSID (track old/new BSSID, band switch, RSSI delta, handoff ms).
    - **Channel / Width / Link-Speed Shift:** Same BSSID with PHY changes.
    - **Disconnect / Reconnect:** Outage duration tracking.
    - **Sticky-Client Warning:** RSSI < `-75 dBm` when a neighbor AP on the same SSID is > 10 dB stronger.
  - Persist roaming history to Room (`RoamingEventEntity`) and export via `UniversalReportExporterSheet`.

---

### 7. PLS-10 — Floorplan RF Heatmap & Survey (Higher Accuracy)
* **Target Improvements:**
  - **3-Sample 600ms Averaging:** Collect 3 rapid RSSI readings over ~600ms, discard outlier, average the remaining two.
  - Record exact `(xRatio, yRatio)`, BSSID, SSID, Band (`2.4 GHz`, `5 GHz`, `6 GHz`), Channel, Link Speed.
  - **Band & SSID Filter:** Toggle 2.4 GHz vs 5/6 GHz and specific SSIDs to prevent cross-band RF contamination.
  - **IDW with Distance Cutoff Radius:** Smooth fade to transparent alpha (`0`) outside surveyed areas.
  - **Scale Calibration Tool:** Two-point calibration line in meters/feet for accurate step-walk stride mapping.

---

### 8. PLS-11 — BLE, Cellular RF & IoT Telemetry (Fix Cellular Accuracy)
* **Target Improvements:**
  - **Sentinel Value Filtering:** Filter `CellInfo.UNAVAILABLE` (`Integer.MAX_VALUE` = 2147483647) and `CellInfo.UNAVAILABLE_LONG` across all metrics (`rsrp`, `rsrq`, `rssnr`, `cqi`, `timingAdvance`, `pci`, `earfcn`, `nrarfcn`, `tac`, `ci`, `nci`). Validate 3GPP bounds; render `"N/A"` for unmeasured fields.
  - **Serving vs. Neighbor Cells:** Separate `isRegistered == true` (Serving) from neighbors. Support Dual-SIM via `SubscriptionManager.activeSubscriptionInfoList` with a SIM 1 / SIM 2 selector tab.
  - **5G NSA Dual-Cell Display:** Display both LTE Anchor cell (PCI, EARFCN, Band, RSRP, eNB ID, Sector ID) and 5G NR secondary cell (PCI, NRARFCN, Band, SS-RSRP, SS-RSRQ, SS-SINR).
  - **3GPP Math:** Exact EARFCN to LTE Band + DL MHz, NRARFCN to 5G Band (n1, n3, n28, n40, n41, n77, n78) + DL MHz, and LTE `eNB ID` (`ci shr 8`) + `Sector ID` (`ci and 0xFF`).
  - Active refresh via `TelephonyManager.requestCellInfoUpdate` and `TelephonyCallback`.

---

### 9. PLS-12 — 24/7 LAN Intrusion & WAN Outage Monitor + External Status Providers
* **Target Improvements:**
  - Preserve working WAN Outage monitoring.
  - Add **External Status & Uptime Feeds** section supporting:
    1. **StatusGator (API v3):** Header `Authorization: Bearer <token>`, queries `/api/v3/boards`, `/monitors?status=affected`, `/history`.
    2. **Instatus:** Public status pages (`/v3/summary.json`, `/v3/components.json`) + private API (`/v1/pages`).
    3. **UptimeRobot:** REST API (`POST /v2/getMonitors` with `api_key`).
    4. **Uptime Kuma:** Public JSON endpoints (`/api/status-page/{slug}`, heartbeat) + Prometheus `/metrics`.
  - Secure API tokens via `CredentialVault`.
  - Background `WorkManager` alerting in `LanIntrusionWorker` when external services transition to down or degraded.

---

### 10. PLS-13 — Host Watcher / Uptime Monitor (Eliminate Lag)
* **Target Improvements:**
  - Run each host's probe loop concurrently on `Dispatchers.IO` bounded by a `Semaphore(12)`.
  - Use stable keys in `LazyColumn(items(state.targets, key = { it.id }))`.
  - Throttle UI list updates to 500ms batches.
  - Cap in-memory sparkline history per host to the last 60 points.
  - Mark UI models with `@Immutable` to prevent unnecessary recompositions.

---

## 3. Database Schema Migration (`SlingerDatabase`)

Bump database version to `5` (with `.fallbackToDestructiveMigration()`):
- Add `RoamingEventEntity` + `RoamingEventDao`.
- Add `ExternalStatusFeedEntity` + `ExternalStatusFeedDao`.

---

## 4. Test & Verification Plan

Run the complete Gradle verification suite:
```powershell
.\gradlew.bat assembleDebug testDebugUnitTest
```

### New Unit Test Suites:
1. `MacIntelligenceTest.kt`: Validates MA-L/M/S, I/G bit 0, U/L bit 1, EUI-64 link-local, Solicited-Node Multicast, and special MAC detection (VRRP, HSRP, hypervisor OUI).
2. `CellularCalculatorsTest.kt`: Validates `CellInfo.UNAVAILABLE` sentinel replacement, EARFCN/NRARFCN math, and eNB/Sector ID bit math.
3. `ExternalStatusProvidersTest.kt`: Validates JSON parsers for StatusGator v3, Instatus, UptimeRobot, and Uptime Kuma.
4. `WifiRoamingEngineTest.kt`: Validates Inter-AP roaming classification, handoff calculation, and sticky-client detection.
