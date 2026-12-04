---

description: "Actionable, dependency-ordered task list for Phase 2: Local Database & Full-Text Search"
---

# Tasks: Local Database & Full-Text Search

**Input**: Design documents from `specs/001-local-db-fts/`
**Prerequisites**: [plan.md](plan.md), [spec.md](spec.md), [research.md](research.md), [data-model.md](data-model.md), [contracts/repository-contracts.md](contracts/repository-contracts.md), [quickstart.md](quickstart.md)

**Tests**: Required per Constitution Principle IV (Verification & Test Discipline) and user plan direction (JVM unit tests across all modules + Room migration/FTS4 tests via `BundledSQLiteDriver` + targeted Compose UI instrumented tests).

**Organization**: Tasks are grouped by user story (`US1`–`US5`) to enable independent implementation, testing, and incremental delivery.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies on incomplete tasks)
- **[Story]**: User story label (`[US1]`–`[US5]`) — used only in User Story phases
- Exact repository-relative file paths are included in every task description

---

## Phase 1: Setup (Shared Infrastructure & `build-logic`)

**Purpose**: Configure Gradle version catalog, `build-logic` convention plugins, and multi-module scaffolding (`:core:model`, `:core:database`, `:core:data`, `:app`).

- [X] T001 Update `gradle/libs.versions.toml` with Room `2.8.5` (`room-runtime`, `room-ktx`, `room-compiler`, `room-testing`, `androidx.room` plugin), KSP `2.3.12` (`com.google.devtools.ksp`), `androidx.sqlite:sqlite-bundled`, `com.tom-roush:pdfbox-android:2.0.27.0`, AndroidX WorkManager (`androidx.work:work-runtime-ktx`, `androidx.work:work-testing`), `org.jetbrains.kotlin.jvm`, and `com.android.library` plugin entries
- [X] T002 Create `build-logic/settings.gradle.kts` and `build-logic/convention/build.gradle.kts` to compile and expose project convention plugins with access to the root `libs` version catalog
- [X] T003 [P] Implement `JvmLibraryConventionPlugin` (`justread.jvm.library`, applying `org.jetbrains.kotlin.jvm` and `jvmToolchain(17)`) in `build-logic/convention/src/main/kotlin/JvmLibraryConventionPlugin.kt`
- [X] T004 [P] Implement `AndroidLibraryConventionPlugin` (`justread.android.library`, applying AGP 9.2.1 `com.android.library`, `compileSdk 37.1`, `minSdk = 24`, `jvmToolchain(17)`) in `build-logic/convention/src/main/kotlin/AndroidLibraryConventionPlugin.kt`
- [X] T005 [P] Implement `AndroidRoomConventionPlugin` (`justread.android.room`, applying `androidx.room` and `com.google.devtools.ksp`, configuring `room { schemaDirectory("$projectDir/schemas") }`, and wiring `room-runtime`, `room-ktx`, `ksp(room-compiler)`, `room-testing`) in `build-logic/convention/src/main/kotlin/AndroidRoomConventionPlugin.kt`
- [X] T006 Wire `includeBuild("build-logic")` and `:core:model`, `:core:database`, `:core:data` in `settings.gradle.kts`, register new plugins in root `build.gradle.kts`, create `core/model/build.gradle.kts`, `core/database/build.gradle.kts`, `core/data/build.gradle.kts`, and add `:core:*` dependencies to `app/build.gradle.kts`

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Pure Kotlin JVM domain models, Room v1 relational + FTS4 database schema, file source resolution, and `:app` DI container.

**⚠️ CRITICAL**: No user story work can begin until this phase is complete.

- [X] T007 [P] Create pure Kotlin JVM models `Book`, `ReadingStatus` (`UNREAD` when `currentPage <= 0`, `FINISHED` when `totalPages > 0 && currentPage >= totalPages`, else `IN_PROGRESS`), `FileAvailabilityStatus` (`AVAILABLE`, `UNAVAILABLE`), `BookIndexingStatus` (`PENDING`, `INDEXING`, `INDEXED`, `PROTECTED`, `FAILED`), and `ChapterItem` (enforcing `title` non-blank, `totalPages >= 0`, `currentPage` clamped to `0..totalPages`) in `core/model/src/main/kotlin/com/justread/core/model/Book.kt`
- [X] T008 [P] Create pure Kotlin JVM models `Bookmark` (`pageNumber >= 1`), `Collection` (`name` trimmed and non-blank), `Tag` (`name` trimmed and non-blank), and `LicenseAttribution` (`creator`, `source`, `licenseName`, `licenseUrl`, `isVerified`) in `core/model/src/main/kotlin/com/justread/core/model/LibraryModels.kt`
- [X] T009 [P] Create pure Kotlin JVM query and search models `LibraryFilter`, `LibraryFilterCategory` (`ALL`, `FAVORITES`, `RECENTLY_READ`, `UNREAD`, `IN_PROGRESS`, `FINISHED`), `LibrarySort` (`TITLE_ASC`, `TITLE_DESC`, `AUTHOR_ASC`, `LAST_OPENED_DESC`, `DATE_ADDED_DESC`), `SearchMatchSource` (`METADATA`, `TOC`, `PAGE_BODY`), `SearchMatchSnippet`, and `SearchResultGroup` in `core/model/src/main/kotlin/com/justread/core/model/LibraryQueryModels.kt`
- [X] T010 [P] Create Room entities (`CollectionEntity` with `UNIQUE COLLATE NOCASE` name, `BookEntity` with `LicenseAttributionEmbeddable` and FK `collection_id ON DELETE SET NULL`, `BookmarkEntity` with unique index `(book_id, page_number)` and `ON DELETE CASCADE`, `TagEntity` with `UNIQUE COLLATE NOCASE` name, `BookTagCrossRef`, `BookContentEntity` with index `(book_id, source_type, page_number)`, `BookContentFtsEntity` with `@Fts4(contentEntity = BookContentEntity::class, tokenizer = FtsOptions.TOKENIZER_UNICODE61, tokenizerArgs = ["remove_diacritics=2"])`, `MigrationStateEntity`, and `BookWithDetails` relation) in `core/database/src/main/kotlin/com/justread/core/database/entity/`
- [X] T011 Create `JustReadDatabase` (version 1, `exportSchema = true`, `BundledSQLiteDriver` builder helper) and DAO skeletons (`BookDao`, `CollectionDao`, `TagDao`, `SearchDao`, `MigrationStateDao`) in `core/database/src/main/kotlin/com/justread/core/database/`
- [X] T012 [P] Implement `DocumentSourceResolver` supporting `content://` SAF persistent URIs, `asset:///` bundled samples, and legacy Phase 1 `filesDir` relative filenames (with availability probe and stream/descriptor opening) in `core/data/src/main/kotlin/com/justread/core/data/file/DocumentSourceResolver.kt`
- [X] T013 [P] Move Compose-dependent `ReaderTheme` from `app/src/main/kotlin/com/justread/app/data/model/Book.kt` into `app/src/main/kotlin/com/justread/app/ui/theme/ReaderTheme.kt` and update `:app` references to import `com.justread.core.model.*`
- [X] T014 Create `AppContainer` (`app/src/main/kotlin/com/justread/app/AppContainer.kt`) and `JustReadApplication` (`app/src/main/kotlin/com/justread/app/JustReadApplication.kt`, initializing `PDFBoxResourceConfig.init(applicationContext)` and `AppContainer`), and register `android:name=".JustReadApplication"` in `app/src/main/AndroidManifest.xml`
- [X] T015 [P] Add pure JVM unit tests verifying `Book` validation, progress clamping, and `ReadingStatus` derivation in `core/model/src/test/kotlin/com/justread/core/model/BookModelTest.kt`

**Checkpoint**: Foundation ready — `build-logic`, `:core:model`, `:core:database`, `:core:data`, and `:app` compile cleanly and user story implementation can begin.

---

## Phase 3: User Story 1 - Durable Local Library & Seamless Upgrade (Priority: P1) 🎯 MVP

**Goal**: Persist all book metadata, linked external PDFs, reading progress, timestamps, favorites, page bookmarks, Collection, Tags, and notes in Room, and atomically migrate existing Phase 1 `books.json` data with zero loss.

**Independent Test**: Seed a Phase 1 `books.json` with books, progress, bookmarks, and genres; run `initialize()` offline; verify all records migrate atomically with zero duplicates across restarts, external SAF PDFs link without copying, duplicate imports warn the user, and updates persist across restarts.

### Tests for User Story 1

- [X] T016 [P] [US1] Write JVM database tests via `BundledSQLiteDriver` verifying Room v1 schema creation, Book/Bookmark/Collection/Tag CRUD, `ON DELETE CASCADE` / `SET NULL` constraints, and `MigrationStateDao` sentinel persistence in `core/database/src/test/kotlin/com/justread/core/database/JustReadDatabaseTest.kt`
- [X] T017 [P] [US1] Write JVM unit tests for `LegacyJsonLibraryMigrator` covering zero-loss migration of books, progress, bookmarks, app-private `src` preservation, `genres` → `Tags` deduplication, idempotent repeated runs, and rollback safety on malformed input in `core/data/src/test/kotlin/com/justread/core/data/migration/LegacyJsonLibraryMigratorTest.kt`
- [X] T018 [P] [US1] Write JVM unit tests for `RoomBookRepository` covering external URI linking without copy, `findByFileUri` duplicate detection, favorite/bookmark/notes persistence, and book deletion in `core/data/src/test/kotlin/com/justread/core/data/repository/RoomBookRepositoryTest.kt`

### Implementation for User Story 1

- [X] T019 [US1] Define `BookRepository`, `CollectionRepository`, and `TagRepository` contracts (matching `contracts/repository-contracts.md`) in `core/data/src/main/kotlin/com/justread/core/data/repository/RepositoryContracts.kt`
- [X] T020 [US1] Implement atomic, idempotent `LegacyJsonLibraryMigrator` (reading `filesDir/books.json`, migrating inside a single Room transaction, converting `genres` → `Tags`, recording `MigrationStateEntity`, and renaming to `books.json.migrated.bak`) in `core/data/src/main/kotlin/com/justread/core/data/migration/LegacyJsonLibraryMigrator.kt`
- [X] T021 [US1] Implement `RoomBookRepository`, `RoomCollectionRepository`, and `RoomTagRepository` with entity-to-domain mappers in `core/data/src/main/kotlin/com/justread/core/data/repository/`
- [X] T022 [US1] Update `PdfDocumentManager` to open `content://` SAF URIs directly via `ContentResolver.openFileDescriptor(uri, "r")` alongside `asset:///` and migrated `filesDir` files (and expose `countPages(fileUri: String)`) in `app/src/main/kotlin/com/justread/app/data/pdf/PdfDocumentManager.kt`
- [X] T023 [US1] Update `CreateBookViewModel` and `CreateBookScreen` to request persistable SAF read permission (`ACTION_OPEN_DOCUMENT` + `takePersistableUriPermission`), check `findByFileUri`, and show the duplicate-import warning dialog ("Open existing" vs. "Import as separate copy") in `app/src/main/kotlin/com/justread/app/ui/create/`
- [X] T024 [US1] Wire `AppContainer` repositories into `Navigation.kt`, `MainScreenViewModel`, and `ReaderViewModel` (persisting `lastOpenedEpochMs`, `currentPage`, favorite toggle, bookmarks, Collection, Tags, and notes), and remove legacy `app/src/main/kotlin/com/justread/app/data/DataRepository.kt`

**Checkpoint**: User Story 1 (MVP) is fully functional and testable offline with zero-loss upgrade from Phase 1.

---

## Phase 4: User Story 2 - Fast Library Filtering & Sorting (Priority: P2)

**Goal**: Enable fast (<200 ms) offline filtering (All, Favorites, Recently Read, Unread, In Progress, Finished, Collection, Tag) and sorting (Title A–Z/Z–A, Author, Last Opened, Date Added) on the library screen.

**Independent Test**: Populate Room with books across all reading states, favorites, Collections, Tags, and timestamps; apply each filter and sort independently and in combination; verify exact ordering and subset membership.

### Tests for User Story 2

- [X] T025 [P] [US2] Write JVM Room query tests via `BundledSQLiteDriver` covering all `LibraryFilterCategory` values, `collectionId`, `tagId`, and all `LibrarySort` options (including `LAST_OPENED_DESC` placing never-opened books last) in `core/database/src/test/kotlin/com/justread/core/database/BookQueryFilterSortTest.kt`
- [X] T026 [P] [US2] Write JVM unit tests for `MainScreenViewModel` filter/sort state combinations and Collection/Tag CRUD actions in `app/src/test/kotlin/com/justread/app/ui/main/MainScreenViewModelTest.kt`

### Implementation for User Story 2

- [X] T027 [US2] Implement indexed filter and sort queries in `core/database/src/main/kotlin/com/justread/core/database/dao/BookDao.kt` and connect reactive `observeBooks(filter, sort)` in `core/data/src/main/kotlin/com/justread/core/data/repository/RoomBookRepository.kt`
- [X] T028 [US2] Add Material 3 Expressive filter chips (All, Favorites, Recently Read, Unread, In Progress, Finished, Collection picker, Tag picker), sort menu (Title, Author, Last Opened, Date Added), Collection/Tag management dialogs, and Compose `Semantics` in `app/src/main/kotlin/com/justread/app/ui/main/MainScreenViewModel.kt` and `app/src/main/kotlin/com/justread/app/ui/main/MainScreen.kt`

**Checkpoint**: User Stories 1 and 2 work independently with fast local querying and full Collection/Tag organization.

---

## Phase 5: User Story 3 - Instant Full-Text Search with Direct Page Jump (Priority: P3)

**Goal**: Deliver instant (<300 ms) offline ranked FTS4 search across book titles, authors, descriptions, Collection, Tags, notes, TOC headings, and extracted page text—grouped by book (top 2–3 snippets + `"Show more matches"`) with direct jump to the matching page.

**Independent Test**: Index books with distinct metadata, Vietnamese diacritics, TOC entries, and multi-page body text; run offline queries; verify ranked book-grouped results, `"Show more matches"` expansion, and direct jump to the exact page in `ReaderScreen`.

### Tests for User Story 3

- [X] T029 [P] [US3] Write JVM unit tests for `TextNormalizer` (Unicode + Vietnamese `đ`/`Đ` folding) and `SearchQuerySanitizer` (punctuation, unbalanced quotes, `*`, `-`, reserved FTS keywords) in `core/data/src/test/kotlin/com/justread/core/data/search/SearchQuerySanitizerTest.kt`
- [X] T030 [P] [US3] Write JVM FTS4 tests via `BundledSQLiteDriver` covering metadata/TOC/page-body matching, Vietnamese diacritic insensitivity, snippet generation, relevance ranking, book grouping (`previewLimit = 3`), and cascade FTS purge on book deletion in `core/database/src/test/kotlin/com/justread/core/database/BookContentFtsTest.kt`

### Implementation for User Story 3

- [X] T031 [P] [US3] Implement `TextNormalizer`, `SearchQuerySanitizer`, and `SearchRanker` (prioritizing `METADATA` > `TOC` > `PAGE_BODY`, grouping by `bookId` with top 2–3 snippets and `totalMatchCount`) in `core/data/src/main/kotlin/com/justread/core/data/search/`
- [X] T032 [US3] Implement `SearchDao` FTS4 `MATCH` + `snippet()` queries in `core/database/src/main/kotlin/com/justread/core/database/dao/SearchDao.kt`, define `LibrarySearchRepository` in `core/data/src/main/kotlin/com/justread/core/data/repository/RepositoryContracts.kt`, and implement `RoomLibrarySearchRepository` (`searchGrouped`, `getAllMatchesForBook`) in `core/data/src/main/kotlin/com/justread/core/data/repository/RoomLibrarySearchRepository.kt`
- [X] T033 [US3] Synchronize `METADATA` `BookContentEntity` rows (title, author, description, Collection name, Tag names, user notes) automatically on book import, metadata edit, Collection/Tag rename, and Phase 1 migration in `core/data/src/main/kotlin/com/justread/core/data/repository/RoomBookRepository.kt`
- [X] T034 [US3] Extend `Reader(bookId: String, initialPage: Int? = null)` in `app/src/main/kotlin/com/justread/app/NavigationKeys.kt`, `app/src/main/kotlin/com/justread/app/Navigation.kt`, and `app/src/main/kotlin/com/justread/app/ui/reader/ReaderViewModel.kt` so page/TOC search results open directly to the matching 1-based page while metadata-only results resume saved `currentPage`
- [X] T035 [US3] Add offline library search bar, book-grouped ranked results UI (top 2–3 highlighted snippets, `"Show more matches"` expansion, indexing-in-progress empty-state hint), and Compose `Semantics` in `app/src/main/kotlin/com/justread/app/ui/main/MainScreenViewModel.kt` and `app/src/main/kotlin/com/justread/app/ui/main/MainScreen.kt`

**Checkpoint**: Full-text search across metadata, TOC, and indexed pages works offline with ranked book grouping and direct page jump.

---

## Phase 6: User Story 4 - Non-Blocking Background Indexing & Fault Resilience (Priority: P4)

**Goal**: Run low-RAM chunked background PDF text & TOC indexing via WorkManager that yields to active reading, resumes cleanly after restarts, and gracefully isolates corrupted, password-protected, image-only, and missing/moved/revoked-permission PDFs.

**Independent Test**: Queue a large PDF alongside corrupted, password-protected, image-only, and missing-file PDFs; verify zero crashes, resumable chunked indexing from `indexedPageCount + 1`, active-reading yield, and working `"Relink PDF"` / `"Remove"` recovery preserving progress and bookmarks.

### Tests for User Story 4

- [X] T036 [P] [US4] Write JVM unit tests for `PdfIndexingCoordinator` and `IndexingThrottleController` covering 15-page chunked commits, resumable restart from `indexedPageCount + 1`, `InvalidPasswordException` → `PROTECTED`, malformed PDF → `FAILED`, image-only PDF → `INDEXED`, missing file → `UNAVAILABLE`, and foreground-reading pause/resume in `core/data/src/test/kotlin/com/justread/core/data/indexing/PdfIndexingCoordinatorTest.kt`

### Implementation for User Story 4

- [X] T037 [P] [US4] Implement `IndexingThrottleController` and `PdfTextExtractor` (PDFBox-Android using `MemoryUsageSetting.setupMixed(2 * 1024 * 1024)` or `setupTempFileOnly()` on low-RAM devices, page-by-page `PDFTextStripper`, `PDDocumentOutline` TOC extraction, and explicit `InvalidPasswordException` / `IOException` classification) in `core/data/src/main/kotlin/com/justread/core/data/indexing/`
- [X] T038 [US4] Implement `PdfIndexingCoordinator` (15-page transactional Room batches updating `indexedPageCount`), `PdfIndexingWorker` (WorkManager `CoroutineWorker`), and `WorkManagerIndexingScheduler` (`ExistingWorkPolicy.APPEND_OR_REPLACE`) in `core/data/src/main/kotlin/com/justread/core/data/indexing/`
- [X] T039 [US4] Connect `IndexingThrottleController.setForegroundReadingActive(...)` to `ReaderViewModel` lifecycle/scrolling in `app/src/main/kotlin/com/justread/app/ui/reader/ReaderViewModel.kt`, trigger `enqueueBookIndexing` on import/relink, and trigger `enqueuePendingBooks()` on app startup in `app/src/main/kotlin/com/justread/app/JustReadApplication.kt`
- [X] T040 [US4] Add non-intrusive indexing status badges (`Indexing`, `Protected`, `Unreadable`) and unavailable-file recovery UX (`"Relink PDF"` SAF picker preserving progress/bookmarks/notes + `"Remove"` action) in `app/src/main/kotlin/com/justread/app/ui/main/MainScreen.kt` and `app/src/main/kotlin/com/justread/app/ui/reader/ReaderScreen.kt`

**Checkpoint**: Background indexing is resumable, low-RAM safe, and completely fault-isolated for real-world PDF libraries.

---

## Phase 7: User Story 5 - Content Rights Verification & Strict Local Privacy (Priority: P5)

**Goal**: Attach and display verified license/attribution metadata for the bundled sample book and enforce the strict local-only privacy boundary for user-imported and non-licensed PDFs.

**Independent Test**: Inspect the seeded sample book's details sheet to confirm verified license/attribution metadata is stored and visible; confirm zero network permissions exist in the manifest and zero user/non-licensed PDFs exist in repository assets.

### Tests for User Story 5

- [X] T041 [P] [US5] Write JVM unit tests verifying seeded `sample.pdf` attaches verified `LicenseAttribution` (`isVerified = true`, non-blank `creator`, `source`, `licenseName`) while user-imported books default to `licenseAttribution = null` in `core/data/src/test/kotlin/com/justread/core/data/repository/SampleBookRightsTest.kt`

### Implementation for User Story 5

- [X] T042 [US5] Attach verified `LicenseAttribution` metadata to the bundled `sample.pdf` seed entry in `core/data/src/main/kotlin/com/justread/core/data/repository/RoomBookRepository.kt` and display book info / license & attribution details in `app/src/main/kotlin/com/justread/app/ui/main/MainScreen.kt`
- [X] T043 [US5] Verify `app/src/main/AndroidManifest.xml` declares zero network permissions and `app/src/main/assets/` contains only verified open/project-owned sample assets (no unlicensed or user PDFs)

**Checkpoint**: All 5 user stories are independently implemented, tested, and verified.

---

## Phase 8: Polish, Instrumented UI Tests & Cross-OS CI Verification

**Purpose**: End-to-end Compose UI validation, CI workflow updates for multi-module tests, 16 KB ELF alignment verification, and documentation sync.

- [X] T044 [P] Add targeted Compose UI instrumented tests verifying library filter chips, sort menu, offline grouped FTS search, `"Show more matches"` expansion, and direct search-to-page jump in `app/src/androidTest/kotlin/com/justread/app/LibrarySearchAndFilterTest.kt`
- [X] T045 [P] Update `.github/workflows/` so `Android Unit Tests` executes `./gradlew testDebugUnitTest :core:model:test` across all modules and retains executable bit on `gradlew`
- [X] T046 Run full local validation per `specs/001-local-db-fts/quickstart.md` (`.\gradlew.bat testDebugUnitTest :core:model:test assembleDebug`), verify 16 KB ELF alignment of packaged native `.so` libraries for Android 17 (API 37), and update `AGENTS.md` codebase map for `build-logic`, `:core:model`, `:core:database`, and `:core:data`

---

## Dependencies & Execution Order

### Phase Dependencies

- **Phase 1 (Setup)**: No dependencies — starts immediately.
- **Phase 2 (Foundational)**: Depends on Phase 1 completion — **blocks all user stories**.
- **Phase 3 (US1 — P1 MVP)**: Depends on Phase 2 — establishes Room persistence, Phase 1 migration, and SAF URI linking.
- **Phase 4 (US2 — P2)**: Depends on Phase 2 (and US1 `BookDao` / `RoomBookRepository` foundation).
- **Phase 5 (US3 — P3)**: Depends on Phase 2 (and US1 `RoomBookRepository` metadata sync).
- **Phase 6 (US4 — P4)**: Depends on Phase 2 (and US3 `BookContentEntity` FTS table + `TextNormalizer`).
- **Phase 7 (US5 — P5)**: Depends on Phase 2 (and US1 sample seeding in `RoomBookRepository`).
- **Phase 8 (Polish & CI)**: Depends on all desired user stories being complete.

### Within Each User Story

- Write JVM unit / Room FTS tests first (or alongside interfaces) so behavior is verified continuously.
- DAOs and domain helpers before repository implementations.
- Repository implementations before `:app` ViewModel and Compose UI wiring.
- Run `.\gradlew.bat testDebugUnitTest :core:model:test` at each story checkpoint.

### Parallel Opportunities

- **Phase 1**: `T003`, `T004`, `T005` (the three convention plugins) can be written in parallel.
- **Phase 2**: `T007`, `T008`, `T009` (`:core:model` files), `T010` (`:core:database` entities), `T012` (`DocumentSourceResolver`), `T013` (`ReaderTheme` move), and `T015` (`BookModelTest`) can run in parallel.
- **Phase 3 (US1)**: `T016`, `T017`, `T018` (all US1 test suites) can run in parallel.
- **Phase 4 (US2)** & **Phase 5 (US3)** & **Phase 7 (US5)**: After US1 lands, US2 (`BookQueryFilterSortTest` + filter/sort UI), US3 (`TextNormalizer`/`SearchQuerySanitizer` + FTS4), and US5 (sample license attribution) can progress in parallel.
- **Phase 8**: `T044` (Compose UI tests) and `T045` (CI workflow update) can run in parallel.

---

## Parallel Example: User Story 3 (Full-Text Search)

```text
# Launch tests and pure search utilities in parallel:
T029 [P] [US3] SearchQuerySanitizerTest in core/data/src/test/.../SearchQuerySanitizerTest.kt
T030 [P] [US3] BookContentFtsTest in core/database/src/test/.../BookContentFtsTest.kt
T031 [P] [US3] TextNormalizer, SearchQuerySanitizer, SearchRanker in core/data/src/main/.../search/

# Then wire DAO → Repository → Navigation → UI sequentially:
T032 [US3] SearchDao + RoomLibrarySearchRepository
T033 [US3] Metadata FTS sync in RoomBookRepository
T034 [US3] Reader(bookId, initialPage) direct page jump
T035 [US3] MainScreen search bar + book-grouped FTS results UI
```

---

## Implementation Strategy

### MVP First (User Story 1 Only)

1. Complete **Phase 1 (Setup)** + **Phase 2 (Foundational)** → Gradle multi-module build and Room v1 schema compile and pass `:core:model:test`.
2. Complete **Phase 3 (User Story 1)** → Durable Room persistence, SAF external URI linking, duplicate warning, and atomic Phase 1 `books.json` migration.
3. **STOP and VALIDATE**: Run `.\gradlew.bat testDebugUnitTest :core:model:test assembleDebug` and verify zero-loss Phase 1 upgrade offline.

### Incremental Delivery

1. **MVP (US1)**: Durable local DB + lossless Phase 1 migration + SAF linking.
2. **Increment 2 (US2)**: Instant library filtering (including Collection & Tags) and sorting.
3. **Increment 3 (US3)**: Instant offline FTS4 search with book-grouped ranked snippets and direct page jump.
4. **Increment 4 (US4)**: Low-RAM chunked WorkManager PDF text/TOC indexing + fault resilience & relink recovery.
5. **Increment 5 (US5 + Phase 8)**: Verified sample license metadata, privacy audit, Compose UI tests, 16 KB check, and CI green.


---

## Phase 9: Convergence

**Purpose**: Close remaining partial gaps identified by `/speckit-converge` against `spec.md`, `plan.md`, `tasks.md`, and `constitution.md`.

- [X] T047 Refactor `core/data/src/main/kotlin/com/justread/core/data/indexing/WorkManagerIndexingScheduler.kt` to enqueue all book and pending-sweep indexing jobs sequentially on a single unique WorkManager chain (`"justread_pdf_indexing"`) using `ExistingWorkPolicy.APPEND_OR_REPLACE` (preserving per-book cancellation tags) and add a WorkManager test in `core/data/src/test/kotlin/com/justread/core/data/indexing/WorkManagerIndexingSchedulerTest.kt` per FR-010, plan: research.md §3, T038 (partial)
- [X] T048 Add JVM integration tests for `RoomLibrarySearchRepository` (`searchGrouped` preview limit, source ranking, and `getAllMatchesForBook` expansion against Room FTS4 + `BundledSQLiteDriver`) in `core/data/src/test/kotlin/com/justread/core/data/repository/RoomLibrarySearchRepositoryTest.kt` per FR-008, T032, Constitution IV (partial)
- [X] T049 Compute `hasPendingIndexing` in `app/src/main/kotlin/com/justread/app/ui/main/MainScreenViewModel.kt` from an unfiltered `BookDao` pending/indexing count flow (instead of the filtered `library.books` list) and add a unit test case in `app/src/test/kotlin/com/justread/app/ui/main/MainScreenViewModelTest.kt` per US3/AC5, FR-008 (partial)
