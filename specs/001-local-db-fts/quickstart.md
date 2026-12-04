# Quickstart & Validation Guide: Local Database & Full-Text Search

**Feature**: `001-local-db-fts` | **Date**: 2026-11-29

This guide describes how to build, run, and validate Phase 2 end-to-end on Windows or Ubuntu/Linux once implementation tasks are complete.

---

## 1. Prerequisites

1. Verify your local Android toolchain using the project doctor:
   - **Windows (PowerShell)**: `.\.script\android-doctor.ps1` (or `ammo android doctor --json`)
   - **Linux / macOS**: `./.script/android-doctor.sh` (or `ammo android doctor --json`)
2. Ensure JDK 17 (`jvmToolchain(17)`) and Android SDK 37.1 (`compileSdk = 37.1`, `targetSdk = 37`) are available.
3. Always invoke Gradle via the wrapper (`.\gradlew.bat` on Windows, `./gradlew` on Linux/macOS).

---

## 2. Automated Verification Commands

### Fast JVM Unit Tests (All Modules — Runs in CI)

```powershell
# Windows (PowerShell)
.\gradlew.bat testDebugUnitTest :core:model:test
```

```bash
# Linux / macOS
./gradlew testDebugUnitTest :core:model:test
```

**Expected outcomes**:
- `:core:model:test` passes with zero Android/Compose dependencies.
- `:core:database:testDebugUnitTest` executes real SQLite + FTS4 queries (including Vietnamese diacritics, punctuation sanitization, book-grouped ranking, and cascade deletion) and Room schema/migration verification via `BundledSQLiteDriver`.
- `:core:data:testDebugUnitTest` verifies idempotent/atomic Phase 1 `books.json` → Room migration (preserving books, progress, bookmarks, and `genres` → `Tags`), duplicate URI detection, and fault isolation for corrupted/password-protected/missing PDFs.
- `:app:testDebugUnitTest` verifies library filter/sort, grouped search expansion, and direct search-to-page navigation state in ViewModels.

### Debug APK Build & 16 KB Page-Size Check

```powershell
.\gradlew.bat assembleDebug
```

Confirm any native `.so` libraries packaged in `app/build/outputs/apk/debug/app-debug.apk` (specifically `androidx.sqlite:sqlite-bundled`) are 16 KB ELF-aligned (Android Studio APK Analyzer / `zipalign` / `readelf -l` check on Linux/WSL).

### Instrumented Compose UI Tests (Emulator / Device)

```powershell
.\gradlew.bat connectedDebugAndroidTest
```

Verifies end-to-end library filtering, sorting, offline FTS search, `"Show more matches"` expansion, and direct page jump in `ReaderScreen`.

---

## 3. Manual End-to-End Validation Scenarios

1. **Upgrade Preservation (`SC-001`)**:
   - Install a Phase 1 debug build, import 2 PDFs, advance reading progress, add page bookmarks, and add genres.
   - Install the Phase 2 build over it without clearing app data and enable **Airplane Mode**.
   - Launch the app → confirm all books, reading positions, bookmarks, and migrated Tags appear intact with zero duplicates after multiple restarts.
2. **External Link Import & Duplicate Warning (`FR-001`, `FR-017`)**:
   - Import a local PDF via the system file picker → confirm it opens without duplicating the file into `filesDir`.
   - Re-select the same PDF → confirm the duplicate warning offers **"Open existing"** or **"Import as separate copy"**.
3. **Collection, Tags, Filtering & Sorting (`SC-002`)**:
   - Assign books to mutually exclusive Collections and multi-label Tags, toggle Favorites, and switch across all filters (`All`, `Favorites`, `Recently Read`, `Unread`, `In Progress`, `Finished`, Collection, Tag) and sorts (`Title`, `Author`, `Last Opened`, `Date Added`).
4. **Offline FTS & Direct Page Jump (`SC-003`, `SC-004`)**:
   - With Airplane Mode enabled, search for a book title, a Vietnamese/diacritic term, and a phrase from a deep interior page.
   - Verify results are grouped by book with top 2–3 highlighted snippets and `"Show more matches"`, and tapping a page snippet opens `ReaderScreen` directly at that exact page.
5. **Fault Resilience & Low-RAM Indexing (`SC-005`, `SC-006`)**:
   - Import a 300+ page PDF and immediately open and scroll another book → confirm smooth reading with zero freezes or OOMs.
   - Test a corrupted PDF, a password-protected PDF, and moving/renaming a linked PDF → confirm zero crashes, clear status badges, and working **"Relink PDF"** / **"Remove"** actions.
6. **Rights & Privacy Audit (`SC-007`)**:
   - Open details for the bundled sample book (`Just Read Quick Guide`) → confirm verified license & attribution metadata is displayed.
   - Confirm no user-imported or non-licensed PDFs are present in `app/src/main/assets/` or tracked by Git.
