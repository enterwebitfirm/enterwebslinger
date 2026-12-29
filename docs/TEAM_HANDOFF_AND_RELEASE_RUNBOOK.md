# Team Handoff & Release Runbook — Enterweb Slinger

Operational guide for engineers onboarding onto **Enterweb Slinger** (`in.enterweb.slinger`), cutting signed releases, publishing to Google Play / `enterweb.in`, and tracking v1.1 backlog items.

---

## 1. Local Environment Setup

| Requirement | Verified Version / Setting |
| :--- | :--- |
| **JDK** | **Eclipse Temurin JDK 21** (required to run Gradle `9.9.1`; Kotlin/Java bytecode targets JVM 17) |
| **Gradle Wrapper** | `9.9.1` (pinned in `gradle/wrapper/gradle-wrapper.properties`) |
| **Android SDK** | `compileSdk = 37`, `targetSdk = 37`, `minSdk = 34` |
| **AGP / Kotlin / KSP** | `9.5.3` / `2.2.10` / `2.3.6` (in `gradle/libs.versions.toml`) |
| **Optional Go Daemon** | Go `1.22+` (only needed for `companion-agent/`) |

### `JAVA_HOME` & `gradle.properties` Cross-Platform Policy
Tracked [`gradle.properties`](../gradle.properties) intentionally **does not** hardcode `org.gradle.java.home`, because Windows paths (e.g. `C:\Program Files\Eclipse Adoptium\jdk-21...`) break Linux CI (`ubuntu-latest`) and macOS/Linux developer machines.

- **Option A (Recommended):** Set your OS `JAVA_HOME` environment variable to Temurin JDK 21.
- **Option B (Android Studio):** Select Temurin JDK 21 in *Settings → Build, Execution, Deployment → Build Tools → Gradle → Gradle JDK*.
- **Option C (Local override only):** Add `org.gradle.java.home=...` to your **user-global** `~/.gradle/gradle.properties` (never commit machine-specific paths into the repo).

### `local.properties`
Let Android Studio generate `local.properties` at the repo root, or create it manually with `sdk.dir=<path-to-android-sdk>`. It is gitignored.

---

## 2. Where to Bump Versions

Version metadata is centralized in a single file:

- [`build-logic/convention/src/main/kotlin/in/enterweb/slinger/buildlogic/AndroidApplicationConventionPlugin.kt`](../build-logic/convention/src/main/kotlin/in/enterweb/slinger/buildlogic/AndroidApplicationConventionPlugin.kt)

```kotlin
defaultConfig {
    applicationId = "in.enterweb.slinger"
    minSdk = 34
    targetSdk = 37
    versionCode = 1       // Increment strictly for every Play/APK upload
    versionName = "1.0.0" // Semantic version (also update CHANGELOG.md)
}
```

When cutting a release:
1. Create a `release/vX.Y.Z` branch.
2. Bump `versionCode` and `versionName` in `AndroidApplicationConventionPlugin.kt`.
3. Move entries from `[Unreleased]` to `[X.Y.Z] - YYYY-MM-DD` in [`CHANGELOG.md`](../CHANGELOG.md).
4. Verify docs (`docs/PRIVACY_POLICY.md`, `README.md`) if permissions, SDK targets, or branding changed.

---

## 3. Running Tests, Lint & Build Verification

### Pre-Merge / CI Gate
**Windows (PowerShell):**
```powershell
.\gradlew.bat testDebugUnitTest :app:lintRelease --console=plain
```

**macOS / Linux:**
```bash
./gradlew testDebugUnitTest :app:lintRelease --console=plain
```

- Verified baseline at `1.0.0`: **71 suites / 336 unit tests passing**, **0 release lint errors**.
- Unit tests run strictly on the debug variant (`testDebugUnitTest`); release lint runs via `:app:lintRelease`.
- Reports are written under `<module>/build/test-results/testDebugUnitTest/` and `app/build/reports/lint-results-release.html`.

### Debug APK Build
```powershell
.\gradlew.bat :app:assembleDebug
```
Output: `app/build/outputs/apk/debug/app-debug.apk` (uses `applicationIdSuffix = ".debug"`).

### Companion Agent Check (Optional)
```bash
cd companion-agent && go vet ./... && go test ./...
```

---

## 4. Signed Release Packaging (`.aab` & `.apk`)

`app/build.gradle.kts` enables V2 + V3 signing when **all four** credentials are supplied via either environment variables or a gitignored `keystore.properties` file (see `keystore.properties.template`). **Environment variables are preferred** for release shells and CI:

**Windows (PowerShell):**
```powershell
$env:SLINGER_STORE_FILE     = "D:\SecureVault\enterweb-slinger-upload.jks"
$env:SLINGER_KEY_ALIAS      = "enterweb-slinger-release"
$env:SLINGER_STORE_PASSWORD = "<from-password-manager>"
$env:SLINGER_KEY_PASSWORD   = "<from-password-manager>"

.\gradlew.bat :app:bundleRelease :app:assembleRelease --console=plain

# Clear secrets from current shell immediately after build
Remove-Item Env:SLINGER_STORE_FILE, Env:SLINGER_KEY_ALIAS, Env:SLINGER_STORE_PASSWORD, Env:SLINGER_KEY_PASSWORD
```

**macOS / Linux:**
```bash
export SLINGER_STORE_FILE="/secure/path/enterweb-slinger-upload.jks"
export SLINGER_KEY_ALIAS="enterweb-slinger-release"
export SLINGER_STORE_PASSWORD="<from-password-manager>"
export SLINGER_KEY_PASSWORD="<from-password-manager>"

./gradlew :app:bundleRelease :app:assembleRelease --console=plain

unset SLINGER_STORE_FILE SLINGER_KEY_ALIAS SLINGER_STORE_PASSWORD SLINGER_KEY_PASSWORD
```

Artifacts produced:
- **Play Store Bundle:** `app/build/outputs/bundle/release/app-release.aab`
- **Direct APK (`enterweb.in`):** `app/build/outputs/apk/release/app-release.apk`

> **Warning:** If any credential is missing or `storeFile` does not exist, Gradle prints a warning and outputs an **unsigned** release artifact. Verify signatures before distribution!

### Post-Build Verification (Signatures & 16 KB ELF64 Alignment)
1. **Verify APK signature:**
   ```bash
   apksigner verify --verbose --print-certs app/build/outputs/apk/release/app-release.apk
   ```
2. **Verify 16 KB page-size zip alignment (`useLegacyPackaging = false`):**
   ```bash
   zipalign -c -P 16 -v 4 app/build/outputs/apk/release/app-release.apk
   ```
3. **Verify ELF `LOAD` segment alignment (`>= 0x4000`)** for any `.so` libraries packaged inside the APK/AAB (via Android Studio APK Analyzer or `llvm-readelf -l <lib.so>`).
4. **Confirm R8 mapping archive:** Store `app/build/outputs/mapping/release/mapping.txt` alongside the release tag (outside git) for crash de-obfuscation and Play Console upload.

---

## 5. Google Play Console Release Checklist

Full copy-paste declarations live in [`docs/PLAY_CONSOLE_DECLARATIONS.md`](PLAY_CONSOLE_DECLARATIONS.md). Confirm each item before rolling out:

- [ ] **`VpnService` Declaration & Review Video (≤ 90s):** Demonstrate the in-app **VPN SERVICE DATA DISCLOSURE** modal appearing *before* `VpnService.prepare()`, showing affirmative **ACCEPT & CONTINUE** / **DECLINE** handling (no outside-tap dismiss, Back = Decline).
- [ ] **Foreground Service (`specialUse`):** Confirm `SlingerVpnService` subtype string `"Local Network Diagnostic and Enterprise VPN Tunnel Workbench"` matches Play Console form and that no `dataSync` FGS exists.
- [ ] **`ACCESS_LOCAL_NETWORK` (Android 17 / API 37+):** Include LAN-diagnostics-only justification and confirm runtime check via `LocalNetworkGateImpl`.
- [ ] **`ACCESS_FINE_LOCATION` (Foreground Only):** Confirm no `ACCESS_BACKGROUND_LOCATION` exists and explain Wi-Fi scan / cellular RF usage only.
- [ ] **Data Safety Form:** Match [`docs/PRIVACY_POLICY.md`](PRIVACY_POLICY.md) (`https://enterweb.in/app-privacy-policy`) — zero data collected by Enterweb; user-initiated external calls only; encrypted in transit and at rest.
- [ ] **App Access Instructions:** Explain first-run `VaultSetupScreen` (reviewer creates own temporary ≥ 8-character passphrase; zero hardcoded bypass credentials).
- [ ] **Play App Signing Key Alignment (`enterweb.in` Direct APK):** Ensure users know whether direct APKs distributed on `enterweb.in/products/enterweb-slinger` are signed with the **upload key** vs. Play App Signing key so cross-channel upgrades do not hit signature mismatch errors (either serve a Play-signed universal APK / separate channel notice, or match signing strategy explicitly).

---

## 6. Documented v1.1 Backlog

1. **Encrypted VPN TUN Data Planes:** Implement verified end-to-end encrypted TUN backends (e.g., WireGuard tunnel wiring, OpenVPN, IKEv2/IPsec) and enable only verified protocols in [`VpnGatewayProbesViewModel.VERIFIED_DATA_PLANE_PROTOCOLS`](../feature/defend/src/main/kotlin/in/enterweb/slinger/feature/defend/tools/VpnGatewayProbesViewModel.kt).
2. **`:feature:defend` Custom `X509TrustManager` Audit (4 sites):** Review the 4 custom `X509TrustManager` sites if flagged by Google Play static analysis:
   - `PortScannerEngine.kt` (line 179 — trust-all probe for banner/cert inspection)
   - `VpnGatewayProbeEngine.kt` (line 195 — trust-all probe for gateway reachability/cert capture)
   - `SslVpnProtocolEngine.kt` (lines 259 & 310 — `@SuppressLint("CustomX509TrustManager")` capturing/pinned verifiers wrapping `defaultTm`)
   Consider isolating explicit opt-in diagnostic cert inspection or scoping to certificate-capture flows with clear user prompts.
3. **Dependency & Toolchain Upgrades:** Track routine updates for Gradle, AGP, Kotlin, Compose BOM, OkHttp, Ktor, Room, Hilt, and security libraries (SSHJ, BouncyCastle, SNMP4J, UnboundID LDAP) in [`gradle/libs.versions.toml`](../gradle/libs.versions.toml), including eliminating deprecated Gradle flags (`android.usesSdkInManifest.disallowed=false`, `android.enableAppCompileTimeRClass=false`, etc.) before AGP 10.
4. **Deferred Screen Merges & Polish:** Continue consolidating overlapping hub/tool views and keeping `app/proguard-rules.pro` lean as libraries evolve.
5. **Companion Agent Automated Tests:** Add Go unit tests under `companion-agent/` (`*_test.go`) covering request validation, certificate loading, and error streaming.
6. **Optional Tracked `.kotlin/` Cleanup:** Note that 6 legacy `.kotlin/errors/*.log` files exist in git history even though `.kotlin/` is gitignored; consider removing them from tracking with `git rm -r --cached .kotlin/`.
