# Security Policy — Enterweb Slinger

Enterweb takes the security of **Enterweb Slinger** (`in.enterweb.slinger`) and the infrastructure it administers seriously. Because the app handles credentials, network topology, and administrative protocols, all contributors and security researchers are expected to follow the standards below.

---

## Supported Versions

| Version | Supported |
| :--- | :--- |
| `1.0.x` | Yes (security fixes and Play/direct APK updates) |
| `< 1.0.0` | No |

---

## Responsible Vulnerability Disclosure

**Do NOT open public or unredacted GitHub issues for security vulnerabilities.**

Please report suspected vulnerabilities privately via email:

- **Security Contact:** [privacy@enterweb.in](mailto:privacy@enterweb.in)
- **Subject Prefix:** `[SECURITY] Enterweb Slinger - <short summary>`
- **Publisher:** Enterweb, Baliyari, Nawada, Bihar -805103, IN

Please include:
1. Affected app version (`versionName` / `versionCode`), Android version / API level, and device model.
2. Affected module, screen, or protocol (e.g., `:core:security`, `SlingerVpnService`, `companion-agent/`).
3. Step-by-step reproduction instructions or minimal proof of concept.
4. Any relevant **redacted** log snippets (never send real credentials, API keys, or private keys).

### Response Expectations
- **Initial acknowledgment:** within 5 business days.
- **Triage & severity assessment:** within 10 business days.
- **Remediation & coordinated disclosure:** prioritized based on severity; we ask researchers to allow a reasonable remediation window before public disclosure.

---

## Non-Negotiable Engineering Security Rules

Every pull request and code review must uphold these invariants:

1. **Zero Hardcoded Secrets:** Never commit API keys (including `AQ.` or `AIza` prefixes), passwords, SNMP communities, private keys, signing keystores (`*.jks`, `*.keystore`, `*.p12`), or `keystore.properties`. CI runs automated secret-pattern scanning on tracked files.
2. **Coroutine Cancellation Safety:** Whenever catching broad `Exception` inside suspend functions, **always rethrow `kotlinx.coroutines.CancellationException`** (`catch (e: CancellationException) { throw e }`) so security timeouts, lockouts, and biometric cancellations propagate immediately.
3. **Hardware-Backed Secret Storage:** Store all credentials, tokens, and keys exclusively via `CredentialVault` (`AndroidKeyStore` AES-256-GCM, StrongBox preferred with TEE fallback). Zero decrypted `ByteArray`/`CharArray` buffers on lock.
4. **Scoped `FLAG_SECURE`:** Apply `SecureScreenEffect()` to every screen exposing passphrases, recovery keys, vault backups, AD LAPS/BitLocker secrets, or raw cryptographic keys, and keep `FLAG_SECURE` on sensitive modal dialogs (`BiometricWriteGateModal`, `ChangePassphraseSheet`).
5. **Deterministic Biometric Write-Gates:** Route all state-mutating operations (batch SSH, AD resets, firewall edits, BMC power cycles, RADIUS CoA, Ansible runs, AI-triggered writes) through `WriteGateController` with a visual diff and fresh `BiometricPrompt` verification bound to the diff SHA-256 hash.
6. **Redaction Before Logging or Cloud AI:**
   - Pass diagnostic messages through `SlingerLogger` / `PiiRedactor` (never call raw `android.util.Log` with credentials, headers, query parameters, or full payloads).
   - Pass 100% of outbound Cloud AI prompts (including injected diagnostic logs) through `PiiRedactionProxy` before transmission.
   - Never attach API keys as `?key=` query parameters.
7. **Network Security Config Integrity:** Keep `cleartextTrafficPermitted="false"` globally in `app/src/main/res/xml/network_security_config.xml`. Do not add new cleartext domains or user CA trust anchors to release config.
8. **Signing Keystore Custody:** Release signing uses environment variables (`SLINGER_STORE_FILE`, `SLINGER_KEY_ALIAS`, `SLINGER_STORE_PASSWORD`, `SLINGER_KEY_PASSWORD`) or an offline, gitignored `keystore.properties`. Production keys are rotated and stored strictly in secure offline/vault custody—never shared via chat, email, or CI logs.
9. **Resource & R8 Hygiene:** Close all sockets, streams, and file descriptors (`use {}` / `try-finally`). Keep `app/proguard-rules.pro` synchronized whenever reflection-heavy libraries are updated.
