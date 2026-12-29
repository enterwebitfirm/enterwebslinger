# Contributing to Enterweb Slinger

Thank you for contributing to **Enterweb Slinger** (`in.enterweb.slinger`). This repository is maintained by **Enterweb** as a private multi-engineer codebase. Follow the workflow and quality standards below for all changes.

---

## 1. Branching & Pull Request Workflow

- **`main` is protected:** Direct pushes to `main` are disallowed. Every change lands via a pull request with passing CI checks and review.
- **Branch Naming:**
  - `feature/<scope>` — new capability (e.g., `feature/probe-dnssec-edns`)
  - `fix/<scope>` — bug fix (e.g., `fix/operate-ssh-resize`)
  - `chore/<scope>` — tooling, CI, docs, or dependency updates (e.g., `chore/ci-cache`)
  - `release/vX.Y.Z` — release stabilization and version bumps (e.g., `release/v1.1.0`)
- Keep PRs focused, small, and linked to an issue when applicable.

---

## 2. Commit Message Convention

Use [Conventional Commits](https://www.conventionalcommits.org/):

```text
<type>(<scope>): <imperative summary>
```

Common types: `feat`, `fix`, `refactor`, `perf`, `test`, `docs`, `build`, `ci`, `chore`, `security`.

Examples:
- `fix(defend): enforce fail-closed guard for unverified VPN backends`
- `feat(aiops): attach redacted diagnostic log tail to RAG context`
- `docs(repo): add architecture overview and release runbook`

---

## 3. Environment & Code Style

- **JDK:** Temurin JDK 21 via `JAVA_HOME` (or Android Studio Gradle JDK). Never hardcode a personal `org.gradle.java.home` path in tracked `gradle.properties`.
- **Formatting:** Follow [`.editorconfig`](.editorconfig) — UTF-8, LF line endings (`*.bat` CRLF), 4-space indentation for `.kt`/`.java`/`.xml`/`.kts`, 2-space indentation for `.yml`/`.yaml`/`.json`, trim trailing whitespace, trailing newline.
- **Architecture:** Respect `:app -> :feature:* -> :core:*`. Reuse `build-logic` convention plugins instead of duplicating `android {}` blocks. Cross-hub communication must go through `:core:sessions`.
- **Coroutines & I/O:** Run all network, database, file, and crypto work off `Dispatchers.Main`. Always rethrow `CancellationException` inside broad `catch` blocks. Always close sockets, streams, and cursors (`use {}`).
- **No Dead Placeholders:** Never introduce `TODO`, `NotImplementedError`, or stubbed handlers in production paths.

---

## 4. UI & Theme Parity Standards

- **Dual-Theme Parity (Dark & Light):** Every screen and component must consume **`LocalSlingerGlassColors.current`** from `:core:designsystem` — never hardcode dark-only or light-only hex colors. Verify **WCAG AA+ contrast** in both **NOC Dark** and **Daylight White** modes.
- **Icons & Typography:** Use **Material Vector Icons only** (never emojis in UI chrome). Use tabular monospace typography for IPs, CIDRs, MACs, hex dumps, syslogs, packet tables, and terminals.
- **Adaptive & Edge-to-Edge Layouts:** Verify compact phone (bottom bar), tablet/foldable/DeX (rail + split pane), status-bar/cutout insets, gesture navigation bar insets, and `imePadding()` on input forms.
- **Scoped `FLAG_SECURE`:** Call `SecureScreenEffect()` on screens that expose secrets, passphrases, backups, LAPS/BitLocker, or cryptographic key material.

---

## 5. Mandatory Local Verification Gate

Before opening or updating a pull request, run the verified test and lint gate locally:

Windows (PowerShell):
```powershell
.\gradlew.bat testDebugUnitTest :app:lintRelease
```

macOS / Linux:
```bash
./gradlew testDebugUnitTest :app:lintRelease
```

If modifying `companion-agent/`, also run:
```bash
cd companion-agent && go vet ./... && go test ./...
```

Ensure:
- **0 failing unit tests** (current baseline: 71 suites / 336 tests).
- **0 release lint errors.**
- **Zero secrets, credentials, or debug scratch artifacts** in `git diff`.
- `app/proguard-rules.pro` is updated if reflection-heavy libraries are added or bumped.
- New or modified code adheres to [`SECURITY.md`](SECURITY.md).
