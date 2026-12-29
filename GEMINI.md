# Enterweb Slinger — Android Studio Built-In Agent Rules

> **How to use in Android Studio:** Save this file at the **repository root** (`EnterwebSlinger/GEMINI.md`) and mention it in the built-in Agent chat with `@GEMINI.md` (alongside `@docs/PRD_Enterweb_Slinger.md`). You can also paste the rule block below into **Settings -> Tools -> Gemini -> Prompt Library / Custom Rules**.

---

## Project Identity
* **App Name:** Enterweb Slinger
* **Package / Application ID:** `in.enterweb.slinger`
* **Publisher:** Enterweb
* **Product Page:** https://enterweb.in/products/enterweb-slinger
* **Privacy Policy:** https://enterweb.in/app-privacy-policy
* **Target SDKs:** `minSdk = 34` (Android 14), `targetSdk = 37` (Android 17), `compileSdk = 37`
* **Active Test Device:** `Medium Phone API 37.0` (Android 17 Emulator)

---

## Mandatory Agent Engineering Rules

1. **Inspect Before Editing (`build-logic` Aware):**
   * Always inspect existing `settings.gradle.kts`, `gradle/libs.versions.toml`, and `build-logic/` convention plugins before creating or modifying Gradle files.
   * Reuse existing `build-logic` convention plugins wherever possible instead of duplicating `android {}` or `composeOptions {}` boilerplate across modules.

2. **Plan-First & Verify-After Loop (IDE Agent Discipline):**
   * Before large multi-file changes, outline a concise implementation plan (especially when invoked with `/plan`).
   * After writing or refactoring code, **always run Gradle verification** (`./gradlew assembleDebug` and relevant `./gradlew testDebugUnitTest`) via the IDE terminal/build tool and fix every compiler, KSP, Hilt, or resource error before declaring a step complete.

3. **Architecture & Stack Constraints:**
   * Native Kotlin 2.x, Jetpack Compose, Material 3, Material 3 Adaptive (`material3-adaptive-navigation-suite`, `windowSizeClass`), Hilt DI, Kotlin Coroutines/Flow, Kotlinx Serialization, Type-Safe Navigation Compose, Room (KSP), and Clean MVVM.
   * Unrooted Android 14–17 APIs only (`VpnService`, USB Host API, CameraX, ML Kit, BiometricPrompt, WorkManager, Glance, Android 17 `ACCESS_LOCAL_NETWORK`). Offload true root-only Linux/Layer-2 tasks strictly to the optional mTLS 1.3 Go Companion Agent (`companion-agent/`).
   * Maintain strict dependency direction: `:app` -> `:feature:*` -> `:core:*` (zero circular dependencies between `:feature:*` modules; cross-hub handoffs go exclusively through `:core:sessions` Entity Chaining).

4. **NOC Dark Mode Visual Standards:**
   * Base `#0B0F14`, Surface `#111822`, Elevated Card `#1A2332`, Hairline Border `#273449`, Primary Text `#F8FAFC`, Secondary Text `#94A3B8`.
   * Status Semantics: Cyan `#00E5FF` (Active Telemetry), Emerald `#10B981` (Healthy), Amber `#F59E0B` (Warning/Rate-Limited), Red `#EF4444` (Critical/Write-Gate).
   * Material Vector Icons only (never emojis in UI chrome). Tabular monospace typography (`JetBrains Mono` / `Roboto Mono`) for IPs, CIDRs, MACs, hex dumps, syslogs, packet tables, and terminals.
   * Preserve the 5-Hub Adaptive Shell (`Pulse`, `Probe`, `Operate`, `Defend`, `AIOps`): bottom nav bar on compact phones; side navigation rail + master-detail split-pane on tablets, foldables, and Samsung DeX.

5. **Non-Negotiable Security Guardrails:**
   * Zero hardcoded API keys, credentials, or certificates anywhere in source or resources.
   * All secrets encrypted via `CredentialVault` (`AndroidKeyStore` AES-256-GCM, StrongBox preferred with TEE fallback).
   * Apply `FLAG_SECURE` on Auth, Vault, AD LAPS/BitLocker, and PKI screens; zero decrypted `ByteArray`/`CharArray` buffers on session lock.
   * Route every state-mutating action (AI, Voice, Batch SSH, AD password resets, firewall edits, BMC power cycles, RADIUS CoA, Ansible runs) through `WriteGateController` requiring a visual diff + fresh `BiometricPrompt`.
   * Route 100% of outbound Cloud AI prompts through `PiiRedactionProxy` before network transmission.

6. **Code Completeness & Hygiene:**
   * Never leave `TODO`, `NotImplementedError`, or `"// ... rest of code"` placeholders in production logic.
   * Keep all I/O and crypto off `Dispatchers.Main`; ensure every socket, stream, and coroutine scope is cancellation-safe and properly closed (`use {}` / `Closeable`).
   * Keep `proguard-rules.pro` synchronized whenever reflection-heavy libraries (SNMP4J, UnboundID LDAP, SSHJ, BouncyCastle, gRPC) are added or updated.