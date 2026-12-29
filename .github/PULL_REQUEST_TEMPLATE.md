## Summary

<!-- Briefly describe what changed and why. -->

## Linked Issue

<!-- e.g., Closes #123 (or N/A) -->

## Affected Module(s)

- [ ] `:app`
- [ ] `:core:designsystem`
- [ ] `:core:security`
- [ ] `:core:network`
- [ ] `:core:data`
- [ ] `:core:sessions`
- [ ] `:feature:auth`
- [ ] `:feature:pulse`
- [ ] `:feature:probe`
- [ ] `:feature:operate`
- [ ] `:feature:defend`
- [ ] `:feature:aiops`
- [ ] `:build-logic:convention`
- [ ] `companion-agent/`
- [ ] Docs / CI / Governance

## Testing & Verification Performed

<!-- Include command output summary and any physical device / emulator tested (API level, form factor). -->

- Command: `.\gradlew.bat testDebugUnitTest :app:lintRelease` (or `./gradlew`)
- Result:

## QA & Security Checklist

- [ ] `testDebugUnitTest` passes with 0 failures.
- [ ] `:app:lintRelease` passes with 0 errors.
- [ ] **Dark & Light Theme Parity:** Verified UI with `LocalSlingerGlassColors` (WCAG contrast parity, Material vector icons only).
- [ ] **`CancellationException` Safety:** Any broad `catch` in suspend/coroutine code rethrows `CancellationException`.
- [ ] **Secrets & `PiiRedactor` Hygiene:** No hardcoded secrets, API keys (`AQ.` / `AIza`), keystores, or raw secret logging; outbound Cloud AI inputs pass through `PiiRedactionProxy`.
- [ ] **ProGuard / R8 Impact:** Verified `app/proguard-rules.pro` if reflection-heavy libraries or `@Serializable` models were added/updated.
- [ ] **Scoped `FLAG_SECURE` & `WriteGateController`:** Sensitive screens use `SecureScreenEffect()`, and state-mutating actions enforce `WriteGateController`.
- [ ] **Cross-Platform Hygiene:** No machine-specific paths (e.g., `org.gradle.java.home` or `local.properties`) added to tracked files.
