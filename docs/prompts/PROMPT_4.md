# Prompt 4: Authentication, Session Security & Biometric Write-Gates (Android Studio Agent)

> **How to run in Android Studio:** Paste this final prompt after Phase 3 passes `./gradlew assembleDebug testDebugUnitTest`. The Agent will implement the hardened authentication layer, wire all Write-Gates and target auth orchestrators, and validate both unit tests and instrumented tests on your `Medium Phone API 37.0` emulator.

---

~~~markdown
/plan @GEMINI.md @docs/PRD_Enterweb_Slinger.md

Complete **Enterweb Slinger** (`in.enterweb.slinger`) with **Phase 4 of 4: Authentication, Session Security, OIDC/RBAC & Biometric Write-Gates**.

Replace all Phase 1/3 authentication stubs (`AuthSessionManager`, `WriteGateController`, target auth handlers, and `:feature:auth` ViewModels) with hardened, production-grade Kotlin implementations wired seamlessly into the Phase 2 Auth UIs, Phase 3 `CredentialVault`, and all 5 Hub repositories.

### 1. First-Run Master Vault Setup & Key Hierarchy (`:feature:auth`, `:core:security`)
- **Two-Tier Key Wrapping Architecture:**
  - Generate a random 256-bit Data Encryption Key (DEK) wrapped by a hardware-backed `AndroidKeyStore` Key Encryption Key (KEK) configured with `PURPOSE_ENCRYPT | PURPOSE_DECRYPT`, `BLOCK_MODE_GCM`, `ENCRYPTION_PADDING_NONE`, `setUserAuthenticationRequired(true)`, and `setInvalidatedByBiometricEnrollment(true)` (StrongBox preferred with automatic TEE fallback).
  - Simultaneously derive a recovery wrapping key from the user's Master Passphrase using **Argon2id** (or PBKDF2WithHmacSHA256 >= 310,000 iterations + 32-byte random salt) so engineers can recover vault access safely without losing credentials.
- **`KeyPermanentlyInvalidatedException` Recovery:** Detect biometric enrollment changes automatically, notify the user cleanly, verify the Master Passphrase, regenerate the Keystore KEK, and re-wrap the DEK with zero secret loss.

### 2. App Unlock, `BiometricPrompt.CryptoObject` & Session Lifecycle (`:feature:auth`)
- **Cryptographic Biometric Unlock:** Bind `BiometricPrompt.CryptoObject(cipher)` directly to the Keystore KEK (`BIOMETRIC_STRONG`) rather than trusting an unbacked boolean callback. Support configurable Device Credential or Master Passphrase fallback.
- **Session Lock State Machine (`AuthSessionManagerImpl`):**
  - Sealed states: `Uninitialized`, `Locked`, `Unlocked(role, expiresAt)`, `Lockout(remainingSeconds)`.
  - **Lifecycle Auto-Lock:** Implement `DefaultLifecycleObserver` (`ProcessLifecycleOwner`) enforcing configurable background & idle timeouts (Immediate, 1 min, 5 min, 15 min, or Deferred while active USB-Serial/SSH session with visible badge).
  - **Brute-Force Protection:** Exponential backoff on failed passphrase attempts (5 failures -> 30s, 8 -> 5m, 10 -> optional configurable local vault wipe).
  - **Screen & Memory Hygiene:** Enforce `WindowManager.LayoutParams.FLAG_SECURE` on Auth, CredentialVault, AD LAPS/BitLocker, and PKI screens; show a solid NOC privacy shield in Android Recents; immediately zero decrypted key `ByteArray`/`CharArray` caches upon transitioning to `Locked`.

### 3. Deterministic Biometric Write-Gate Engine (`:core:security`, `:app`)
- Implement `WriteGateControllerImpl` as a mandatory coroutine suspension barrier guarding **every state-mutating operation** in Enterweb Slinger:
  - AIOps ReAct Agent or Voice Rack Mode proposed changes
  - Concurrent SSH Batch pushes
  - Active Directory account unlocks & UTF-16LE password resets
  - Firewall policy edits & ACL pushes
  - Data Center BMC power cycles / PXE boot changes
  - RADIUS CoA / Disconnect packets (UDP 3799)
  - Tier-4 Go Companion Agent `ansible-playbook` runs
- **Execution Flow:**
  1. Intercepts `MutatingActionRequest(target, vendor, commandDiff, blastRadiusLevel, rollbackCommand)`.
  2. Emits the pending gate request to the global UI overlay (Phase 2's Biometric Write-Gate Diff Modal).
  3. Suspends execution until the engineer inspects the diff and completes a fresh, single-use `BiometricPrompt` challenge.
  4. Writes an immutable local audit trail entry (timestamp, target, role, action SHA-256 hash, approved/rejected) into Room, exportable via the Universal Report Exporter.

### 4. Optional Enterprise Identity (OIDC/PKCE SSO) & Offline RBAC (`:feature:auth`)
- **Opt-In Enterprise Mode:** Preserve 100% local-only operation by default. When enabled by an enterprise team, implement OAuth2/OIDC with PKCE (AppAuth-Android) supporting Microsoft Entra ID, Google Workspace, and Okta.
- **Token Security & Offline RBAC:** Store OIDC refresh/ID tokens inside `CredentialVault`, validate JWT signatures & claims offline within a configurable field grace period, and enforce `SlingerRole` capabilities across UI and repositories:
  - `READ_ONLY_AUDITOR`: Pulse, Probe, and read-only AIOps only; all mutating Operate & Defend actions disabled.
  - `FIELD_OPERATOR`: Full diagnostics + Write-Gated field operations (SSH, Serial, AD unlock, Staging).
  - `NETWORK_ADMIN`: Full access including Batch SSH, Firewall pushes, Vault backup/export, and Companion Agent admin.

### 5. Target-System Authentication Orchestrators (`:core:network`, `:core:security`)
Implement unified, reusable target auth bridges connecting `CredentialVault` to Hub 1–5 clients:
1. **SSHv2 Interactive Auth Handler:** Ed25519/RSA key + passphrase, SSH certificates, password auth, live UI prompts for `keyboard-interactive` / TOTP 2FA challenges, and TOFU host-key fingerprint verification.
2. **Active Directory & Enterprise Bind Manager:** LDAPS (636) / StartTLS / Global Catalog binds, SASL/Kerberos ticket verification, and custom CA / certificate pinning trust stores.
3. **mTLS 1.3 Pairing & Certificate Manager:** Automated client keypair/CSR generation, QR fingerprint verification, and Keystore-backed `X509KeyManager`/`X509TrustManager` for the Tier-4 Go Companion Agent.
4. **OkHttp Dynamic API Authenticator:** Thread-safe interceptor injecting Vault-stored Bearer tokens, API keys, Basic Auth, or OAuth2 auto-refreshed tokens into SIEM, NMS, Cloud Controller, Firewall, NetBox, Git, and ITSM clients while redacting `Authorization` and secret headers from all logs.

### 6. Automated Security & Android 17 Verification
1. Write JUnit & Coroutine unit tests covering Vault encrypt/decrypt & memory wiping, Master Passphrase derivation & `KeyPermanentlyInvalidatedException` recovery, session timeout/lockout/RBAC state machine, Write-Gate rejection/approval enforcement, and PII Redaction Proxy zero-leakage guarantees.
2. Add an `androidTest` instrumented suite verifying AuthGate navigation, `FLAG_SECURE` application, and Android 17 `ACCESS_LOCAL_NETWORK` permission gate handling.
3. Run `./gradlew assembleDebug testDebugUnitTest` (and `connectedDebugAndroidTest` if `Medium Phone API 37.0` is booted) and fix every failure until all builds and tests are green.
~~~