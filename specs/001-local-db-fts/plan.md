# Implementation Plan: Local Database & Full-Text Search

**Branch**: `001-local-db-fts` | **Date**: 2026-11-29 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/001-local-db-fts/spec.md`

## Summary

Replace Just Read's Phase 1 flat `books.json` storage with a durable, 100% offline Room + SQLite FTS4 local database and background PDF text/TOC indexer, while initiating incremental Now in Android-style modularization (`build-logic/`, `:core:model`, `:core:database`, `:core:data`, keeping UI in `:app`). Imported PDFs are linked directly via persistable SAF URIs (preserving migrated Phase 1 app-private copies as-is), organized with mutually exclusive Collections and multi-label Tags (migrating Phase 1 `genres`), queried with instant filter/sort, and searched via book-grouped ranked FTS4 results that jump directly to the matching page—all 16 KB page-size compliant on Android 17 (API 37) and safe on ~2–3 GB RAM devices.

## Technical Context

**Language/Version**: Kotlin `2.3.20`, JVM Toolchain `17`, Gradle `9.4.1-bin`, AGP `9.2.1`
**Primary Dependencies**:
- Jetpack Compose BOM `2026.11.01` (Material 3 Expressive), Navigation 3 (`1.0.1`), Lifecycle ViewModel (`2.10.0`)
- AndroidX Room `2.8.5` (`room-runtime`, `room-ktx`, `room-compiler`, `room-testing`) + Room Gradle plugin + KSP `2.3.12` (KSP2)
- `androidx.sqlite:sqlite-bundled` (`BundledSQLiteDriver` — uniform modern SQLite + FTS4 `unicode61 remove_diacritics=2`, 16 KB ELF-aligned)
- `com.tom-roush:pdfbox-android:2.0.27.0` (pure JVM/Android PDF text & `PDDocumentOutline` TOC extraction; zero native `.so` files)
- AndroidX WorkManager (`androidx.work:work-runtime-ktx`) for resumable chunked background indexing
- `kotlinx-coroutines` (`1.10.2`), `kotlinx-serialization-json` (`1.8.1`, used for Phase 1 `books.json` migration and Navigation 3 keys)
**Storage**: Local Room SQLite database (`JustReadDatabase`, schema exported to `core/database/schemas/`) with FTS4 external-content virtual table (`book_content_fts`) + persistent SAF `content://` URI references (plus legacy Phase 1 `filesDir` copies and `asset:///sample.pdf`)
**Testing**: JUnit 4 + `kotlinx-coroutines-test` across `:core:model`, `:core:database` (real SQLite FTS4 & Room migration tests on JVM via `BundledSQLiteDriver`), `:core:data` (migrator, extractor, sanitizer, repository), and `:app` (ViewModels), plus targeted Compose UI instrumented tests (`connectedDebugAndroidTest`)
**Target Platform**: Android (`minSdk = 24`, `compileSdk = 37.1`, `targetSdk = 37`, 16 KB memory page-size compliant)
**Project Type**: Native Android mobile application (multi-module Gradle build with `build-logic` convention plugins)
**Performance Goals**: Library filter/sort < 200 ms on 200 books (`SC-002`); offline FTS query < 300 ms p95 on 100 books / 50,000 pages (`SC-003`); uninterrupted 60 fps reading while background indexing runs (`SC-005`)
**Constraints**: 100% offline operation; ~2–3 GB RAM safe (2 MB PDFBox mixed memory cap + chunked 15-page transactions + foreground reading yield gate); zero mandatory cloud dependency; zero unlicensed/user PDFs in repo; cross-OS Windows/Linux Gradle wrapper parity
**Scale/Scope**: Single-user local library targeting hundreds of PDFs (up to ~50,000+ indexed pages); Phase 2 introduces `build-logic` + 3 `:core:*` modules while keeping all UI screens and `ReaderTheme` in `:app`

## Constitution Check

*GATE: Evaluated before Phase 0 research and re-verified after Phase 1 design.*

| Principle | Pre-Design Status | Post-Design Status | Verification Notes |
|-----------|-------------------|--------------------|--------------------|
| **I. Offline-First & User-Owned Library** | PASS | PASS | 100% offline Room + FTS4 + PDFBox-Android; zero network calls; `sample.pdf` carries verified `LicenseAttribution`; user PDFs linked locally via SAF and never bundled or uploaded. |
| **II. Incremental Clean Architecture (NiA)** | PASS | PASS | MVVM + UDF (`StateFlow`/`Flow`); incremental `:app` → `:core:data` → `:core:database` → `:core:model` + `build-logic`; `:core:model` is pure Kotlin JVM (zero Android/Compose deps; `ReaderTheme` remains in `:app`); `:core:designsystem` deferred to Phase 3 and `:feature:*` to Phase 4; `archive/BookReaderApp/` untouched. |
| **III. Modern Android & Material 3 Expressive** | PASS | PASS | Compose BOM `2026.11.01`, M3 Expressive filter chips/search bar/dialogs, Compose `Semantics` on search/filter controls, `pdfbox-android` has zero `.so` binaries and `sqlite-bundled` is 16 KB-aligned for Android 17 (API 37). |
| **IV. Verification & Test Discipline** | PASS | PASS | JVM unit tests across all 4 modules (including real SQLite FTS4 & Room migration tests via `BundledSQLiteDriver`) + targeted Compose UI tests; compatible with CI `Android Unit Tests` and `Website Build`. |
| **V. Pragmatic Spec-Kit & PR-First Workflow** | PASS | PASS | Full Spec-Kit (`specify` → `clarify` → `plan` → `tasks` → `implement`) for this `L` phase; dedicated branch & squash-merged PR. |
| **VI. Cross-OS & Public Repo Hygiene** | PASS | PASS | Windows & Linux Gradle wrapper (`9.4.1-bin`, AGP `9.2.1`, Kotlin `2.3.20`, JVM `17`); no hardcoded paths, usernames, serials, or keystores. |

## Project Structure

### Documentation (this feature)

```text
specs/001-local-db-fts/
├── plan.md                              # This file (/speckit-plan output)
├── research.md                          # Phase 0 technical decisions & rationale
├── data-model.md                        # Phase 1 domain models & Room/FTS4 schema
├── quickstart.md                        # Phase 1 build & validation guide
├── contracts/
│   └── repository-contracts.md          # Phase 1 :core:data & Navigation 3 contracts
├── checklists/
│   └── requirements.md                  # Spec quality checklist (16/16 passing)
└── tasks.md                             # Phase 2 output (/speckit-tasks — not created here)
```

### Source Code (repository root)

```text
just-read/
├── settings.gradle.kts                  # includeBuild("build-logic"), :app, :core:model, :core:database, :core:data
├── gradle/
│   └── libs.versions.toml               # Add Room, KSP, sqlite-bundled, pdfbox-android, WorkManager
├── build-logic/
│   ├── settings.gradle.kts
│   └── convention/
│       ├── build.gradle.kts
│       └── src/main/kotlin/
│           ├── JvmLibraryConventionPlugin.kt      # justread.jvm.library
│           ├── AndroidLibraryConventionPlugin.kt  # justread.android.library (AGP 9 built-in Kotlin)
│           └── AndroidRoomConventionPlugin.kt     # justread.android.room (Room + KSP + schema export)
├── core/
│   ├── model/                           # Pure Kotlin JVM module (zero Android/Compose deps)
│   │   ├── build.gradle.kts
│   │   └── src/
│   │       ├── main/kotlin/com/justread/core/model/
│   │       │   ├── Book.kt              # Book, ReadingStatus, FileAvailabilityStatus, BookIndexingStatus
│   │       │   ├── Bookmark.kt
│   │       │   ├── Collection.kt
│   │       │   ├── Tag.kt
│   │       │   ├── LicenseAttribution.kt
│   │       │   ├── LibraryQuery.kt      # LibraryFilter, LibraryFilterCategory, LibrarySort
│   │       │   ├── SearchModels.kt      # SearchResultGroup, SearchMatchSnippet, SearchMatchSource
│   │       │   └── ChapterItem.kt
│   │       └── test/kotlin/com/justread/core/model/
│   ├── database/                        # Android library: Room + KSP + FTS4 + BundledSQLiteDriver
│   │   ├── build.gradle.kts
│   │   ├── schemas/                     # Exported Room JSON schemas (1.json, ...)
│   │   └── src/
│   │       ├── main/kotlin/com/justread/core/database/
│   │       │   ├── JustReadDatabase.kt
│   │       │   ├── entity/              # BookEntity, BookmarkEntity, CollectionEntity, TagEntity,
│   │       │   │                        # BookTagCrossRef, BookContentEntity, BookContentFtsEntity,
│   │       │   │                        # MigrationStateEntity
│   │       │   └── dao/                 # BookDao, CollectionDao, TagDao, SearchDao, MigrationStateDao
│   │       └── test/kotlin/com/justread/core/database/
│   │           ├── BookDaoFtsTest.kt    # Real SQLite FTS4 + diacritics + ranking JVM tests
│   │           └── DatabaseMigrationTest.kt
│   └── data/                            # Android library: repositories, Phase 1 migrator, PDFBox, WorkManager
│       ├── build.gradle.kts
│       └── src/
│           ├── main/kotlin/com/justread/core/data/
│           │   ├── repository/          # Interfaces + Room-backed implementations
│           │   ├── migration/           # LegacyJsonLibraryMigrator (atomic books.json → Room)
│           │   ├── search/              # SearchQuerySanitizer, TextNormalizer, SearchRanker
│           │   ├── indexing/            # PdfTextExtractor (PDFBox-Android), PdfIndexingWorker,
│           │   │                        # LibraryIndexingScheduler, IndexingThrottleController
│           │   └── file/                # DocumentSourceResolver (content://, asset:///, filesDir)
│           └── test/kotlin/com/justread/core/data/
└── app/                                 # UI screens, ReaderTheme, PdfDocumentManager, AppContainer
    ├── build.gradle.kts                 # Depends on :core:model, :core:database, :core:data
    └── src/
        ├── main/kotlin/com/justread/app/
        │   ├── JustReadApplication.kt   # PDFBoxResourceConfig.init + AppContainer bootstrap
        │   ├── AppContainer.kt          # Manual DI graph wiring Room, repositories, WorkManager
        │   ├── Navigation.kt            # Passes repositories + Reader(bookId, initialPage)
        │   ├── NavigationKeys.kt        # Reader(bookId, initialPage: Int? = null)
        │   ├── data/pdf/PdfDocumentManager.kt  # Extended for content:// SAF URIs
        │   └── ui/
        │       ├── main/                # Library filter chips, sort menu, search bar, grouped FTS UI,
        │       │                        # Collection/Tag management, relink/unavailable badges, license info
        │       ├── create/              # SAF persistent URI linking + duplicate-import warning dialog
        │       ├── reader/              # Direct initialPage jump + foreground-reading yield signal
        │       └── theme/               # ReaderTheme stays in :app until Phase 3 :core:designsystem
        ├── test/kotlin/com/justread/app/
        └── androidTest/kotlin/com/justread/app/
```

**Structure Decision**: Incremental Now in Android-style multi-module architecture with `build-logic/` convention plugins and `:core:model` → `:core:database` → `:core:data` → `:app` (strictly acyclic dependency graph). UI screens and `ReaderTheme` remain in `:app` for Phase 2, keeping `:core:model` 100% pure Kotlin JVM and avoiding premature `:core:designsystem` (Phase 3) or `:feature:*` (Phase 4) splitting.

## Complexity Tracking

No constitution violations; all architectural choices comply with Principles I–VI without requiring exceptions.
