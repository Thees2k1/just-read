<!--
Sync Impact Report
==================
- Version change: template (unversioned) → 1.0.0 (initial ratification)
- Modified principles:
  - [PRINCIPLE_1_NAME] → I. Offline-First & User-Owned Library
  - [PRINCIPLE_2_NAME] → II. Incremental Clean Architecture (Now in Android Style)
  - [PRINCIPLE_3_NAME] → III. Modern Android & Material 3 Expressive
  - [PRINCIPLE_4_NAME] → IV. Verification & Test Discipline
  - [PRINCIPLE_5_NAME] → V. Pragmatic Spec-Kit & PR-First Workflow
  - (Added) → VI. Cross-OS & Public Repo Hygiene
- Added sections:
  - Technical Stack & Platform Constraints
  - Development Workflow & Quality Gates
  - Governance
- Removed sections: None
- Follow-up TODOs: None
- Note: Remove this HTML comment block before committing if desired.
-->

# Just Read Constitution

## Core Principles

### I. Offline-First & User-Owned Library

Core PDF reading, book metadata management, and full-text search MUST function
100% offline with zero mandatory cloud, account, or network dependency. Any
future network, cloud-sync (e.g., Firebase), open-catalog, or AI features MUST
remain strictly optional enhancements that degrade gracefully when offline.

Non-licensed or user-imported books and personal library data MUST remain
strictly local and private on the user's device. Copyrighted or non-licensed
book content MUST NEVER be republished, bundled as repository assets, or
committed to version control.

**Rationale**: Just Read is a personal reading tool; readers must retain full
ownership, privacy, and uninterrupted access to their library regardless of
connectivity or third-party service availability.

### II. Incremental Clean Architecture (Now in Android Style)

Application code MUST follow MVVM with unidirectional data flow (UDF) using
Kotlin Coroutines, `Flow`, and `StateFlow` exposed from `ViewModel`s to
stateless or minimally stateful Jetpack Compose UI.

Modularization MUST proceed incrementally by roadmap phase (`:app` →
`:feature:*` → `:core:*`) rather than premature over-splitting. Once modules
are introduced:
- Feature modules (`:feature:*`) MUST NEVER depend on other feature modules.
- `:core:model` MUST remain a pure Kotlin JVM module with zero Android SDK or
  Compose dependencies.
- Legacy UWP code in `archive/BookReaderApp/` MUST be treated strictly as a
  read-only behavioral reference and MUST NOT be modified.

**Rationale**: Incremental modularization keeps build times fast and
architectural boundaries enforceable without burying early delivery under
unnecessary Gradle boilerplate.

### III. Modern Android & Material 3 Expressive

Just Read MUST be built with native Kotlin and Jetpack Compose targeting the
project's standardized Compose BOM (`2026.11.01`) and Material 3 Expressive
design tokens with system-synced light/dark theming.

All UI surfaces MUST:
- Adapt responsively across compact, medium, expanded, and foldable window
  postures as well as supported Android versions (`minSdk = 24` through
  `targetSdk = 37`).
- Provide meaningful Compose `Semantics` for accessibility and keep all
  user-facing strings externalized and i18n-ready (supporting `en` and `vi` per
  the localization roadmap).
- Ensure any native (`.so`) library dependencies are 16 KB memory page-size
  compliant for modern Android devices.

**Rationale**: Adopting current Material 3, responsive layouts, accessibility,
and 16 KB page-size compliance from the start avoids costly retrofits and
ensures Play Store and modern hardware compatibility.

### IV. Verification & Test Discipline

Every feature addition, bug fix, and architectural refactor MUST ship with fast
JVM unit tests (`testDebugUnitTest`) covering business logic, state
transitions, and edge cases. Changes that alter UI behavior, navigation, or
accessibility semantics MUST also include targeted Compose UI / instrumented
tests (`connectedDebugAndroidTest`).

No pull request MAY be merged without passing `Android Unit Tests` and
`Website Build` CI checks.

**Rationale**: Automated verification is the primary safeguard against
regressions during the UWP-to-Android port and subsequent modularization
phases.

### V. Pragmatic Spec-Kit & PR-First Workflow

All work MUST follow a PR-first workflow on dedicated branches
(`git switch -c <type>/<slug>`), referencing the tracking issue
(`Closes #<num>`), and merging via squash once required CI checks pass.

Process ceremony MUST match change scope:
- `M`/`L` architectural phases (e.g., Room + FTS local database,
  `:core:designsystem` modularization, responsive multi-pane layouts,
  open-catalog or cloud-sync integrations) MUST use the full Spec-Kit workflow
  (`specify` → `plan` → `tasks` → `implement`).
- `XS`/`S` bug fixes, chores, and minor polish SHOULD use a lightweight GitHub
  Issue → PR flow without unnecessary specification overhead.

**Rationale**: Matching specification rigor to architectural risk maximizes
clarity on complex phases while preserving velocity on small fixes.

### VI. Cross-OS & Public Repo Hygiene

All builds, tests, and scripts MUST work identically on Windows and
Ubuntu/Linux using the checked-in Gradle wrapper (`./gradlew` /
`.\gradlew.bat`) rather than global `gradle` or `kotlinc` binaries, and MUST
NOT hardcode machine-specific SDK, JDK, ADB, or emulator paths.

Tracked files — including `notes/`, Test Environment Specs, scripts, and
configuration — MUST NEVER contain local OS usernames, absolute home-directory
paths, physical device ADB serial numbers, personal disk usage figures, or
signing keystores/passwords. Use sanitized placeholders (`~/.android/...`,
`C:\Users\<user>\...`, `<device-serial>`).

**Rationale**: The repository is public and developed across Windows and Linux;
portable builds and strict secret/PII hygiene prevent contributor breakage and
accidental data leaks.

## Technical Stack & Platform Constraints

- **Application ID & Namespace**: `com.justread.app`
- **Build Toolchain**: Gradle Wrapper `9.4.1-bin`, Android Gradle Plugin
  `9.2.1`, Kotlin `2.3.20`, JVM Toolchain `17` (`jvmToolchain(17)`).
- **UI & SDK Targets**: Jetpack Compose BOM `2026.11.01`, Material 3
  Expressive, `minSdk = 24`, `compileSdk = 37.1`, `targetSdk = 37`.
- **Environment Discovery**: Local toolchain checks MUST use
  `ammo android doctor --json` when available, falling back to
  `.\.script\android-doctor.ps1` (Windows) or `./.script/android-doctor.sh`
  (Linux/macOS).
- **Cross-OS Guardrails**:
  - `gradlew` MUST retain executable mode (`100755` in Git and `chmod +x` in
    Linux CI workflows) when committed from Windows.
  - `keystore.properties` MUST be parsed as raw UTF-8 `key=value` lines (never
    `java.util.Properties.load()`) without quoting values, so special
    characters and backslashes are preserved.
  - On Windows PowerShell, ADB screenshots MUST be captured via
    `adb shell screencap -p /sdcard/tmp.png`, `adb pull`, and `adb shell rm`
    rather than `adb exec-out` redirection.
- **Documentation & Asset Boundaries**:
  - Internal engineering, architecture, and QA docs (including TES specs under
    `notes/shared/test-env-specs/`) MUST reside in `notes/`.
  - Public product documentation MUST reside in `website/src/content/docs/` and
    MUST NOT include internal TES files, ADRs, or local AVD configs.
  - Public app screenshots MUST be stored in `website/public/screenshots/` as
    the single source of truth shared by the Astro site and `README.md`.

## Development Workflow & Quality Gates

- **Git CLI Conventions**: Contributors and agents MUST prefer `git switch` /
  `git switch -c` and `git restore` over `git checkout`. On Windows PowerShell,
  pass explicit directory paths to `git add` instead of trailing-slash globs.
- **Required Pre-Merge Checks**:
  1. Local or CI JVM unit tests pass (`./gradlew testDebugUnitTest` /
     `.\gradlew.bat testDebugUnitTest`).
  2. Targeted instrumented/Compose UI tests pass when UI behavior changes
     (`connectedDebugAndroidTest`).
  3. GitHub Actions `Android Unit Tests` and `Website Build` checks are green.
  4. Public repo hygiene verified (no leaked local paths, serials, credentials,
     or unlicensed books).
- **Roadmap Alignment**: Feature work progresses along the phases defined in
  `notes/roadmap-and-specs.md`:
  1. Reading Interface Migration (UWP parity + CI/CD)
  2. Local Database & Full-Text Search (with license verification)
  3. Accessibility & Localization (`en`, `vi`, Compose Semantics)
  4. Optional RESTful Open-Resource Integration (e.g., Internet Archive)
  5. Optional Firebase Integration (library sync + Crashlytics)
  6. Optional AI & Android App Functions Integration

## Governance

This constitution is the authoritative governance document for **Just Read**
and supersedes conflicting ad-hoc practices. Day-to-day operational and agent
instructions live in `AGENTS.md` and `.agents/rules/`, which MUST remain
consistent with this constitution.

- **Amendment Procedure**: Any change to this constitution MUST be proposed via
  a dedicated PR containing the updated `.specify/memory/constitution.md`, a
  semantic version bump with rationale, and review approval prior to squash
  merge.
- **Versioning Policy**: This constitution follows Semantic Versioning
  (`MAJOR.MINOR.PATCH`):
  - **MAJOR**: Backward-incompatible removal or redefinition of a core
    principle or non-negotiable constraint.
  - **MINOR**: Addition of a new principle/section or material expansion of
    governance rules.
  - **PATCH**: Clarifications, wording improvements, or version-table syncs
    that do not alter normative obligations.
- **Compliance Review**: Every PR review and every Spec-Kit `plan.md`
  Constitution Check MUST verify adherence to Principles I–VI. Any temporary or
  scoped deviation MUST be explicitly justified in the PR description or the
  plan's Complexity Tracking table before merge.

**Version**: 1.0.0 | **Ratified**: 2026-11-29 | **Last Amended**: 2026-11-29
