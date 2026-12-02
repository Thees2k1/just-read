# Phase 0 Research: Local Database & Full-Text Search

**Feature**: `001-local-db-fts` | **Date**: 2026-11-29

This document records the technical decisions, rationale, and evaluated alternatives for Phase 2 of Just Read.

---

## 1. Local Database Engine & Full-Text Search (Room + KSP + SQLite FTS4)

- **Decision**: Use **AndroidX Room `2.8.5`** with **KSP `2.3.x`** (e.g., `2.3.12`, using independent KSP2 versioning compatible with Kotlin `2.3.20`), the **Room Gradle plugin** for automatic schema JSON export (`core/database/schemas/`), **`@Fts4`** virtual tables using the **`unicode61`** tokenizer, and **`androidx.sqlite:sqlite-bundled`** (`BundledSQLiteDriver`).
- **Rationale**:
  - **Cross-API FTS consistency (`minSdk = 24` through `targetSdk = 37`)**: Platform SQLite on older Android APIs (24–29) lacks consistent FTS5 availability and does not support `remove_diacritics=2` (which requires SQLite 3.27.0+ / Android 11+). Using `BundledSQLiteDriver` ships a consistent modern SQLite engine across all API levels, enabling full diacritic folding (essential for Vietnamese `en`/`vi` readiness) and uniform FTS behavior.
  - **16 KB page-size compliance (Android 17 / API 37)**: Official AndroidX `sqlite-bundled` native libraries are built with 16 KB ELF segment alignment, satisfying Constitution Principle III.
  - **Fast JVM unit testing in CI without Robolectric**: `BundledSQLiteDriver` executes real SQLite + FTS4 queries and Room schema migrations directly on the host JVM (Windows and Linux) during `./gradlew testDebugUnitTest` without requiring an emulator or Robolectric's host-binary fragility.
  - **Why `@Fts4` over raw `@Fts5`**: Room has first-class compile-time annotation support for `@Fts4` (`contentEntity`, `tokenizer`, `tokenizerArgs`, `matchinfo()`, `snippet()`), minimizing brittle raw SQL while delivering sub-300 ms queries over 50,000+ indexed pages.
- **Alternatives Considered**:
  - *Framework `SQLiteOpenHelper` + Robolectric*: Rejected due to inconsistent SQLite versions across API 24–29 (breaks `remove_diacritics=2`) and Robolectric native-binary maintenance overhead in Windows/Linux CI.
  - *Raw FTS5 via `SupportSQLiteDatabase`*: Rejected because Room does not natively validate FTS5 virtual table entities at compile time, increasing schema drift risk during migrations.
  - *SQLDelight*: Rejected because the roadmap and constitution align with Jetpack / Now in Android Room + KSP conventions.

---

## 2. PDF Text & Table-of-Contents Extraction (Low-RAM & 16 KB Compliant)

- **Decision**: Use **`com.tom-roush:pdfbox-android:2.0.27.0`** for background text extraction (`PDFTextStripper`) and outline/TOC extraction (`PDDocumentOutline`), configured with **`MemoryUsageSetting.setupMixed(2 * 1024 * 1024)`** (2 MB RAM cap spilling to app cache temp files) and page-by-page extraction. Retain Android's built-in **`PdfRenderer`** in `PdfDocumentManager` for page bitmap rendering.
- **Rationale**:
  - **Zero native `.so` libraries**: `pdfbox-android` is pure Java/Kotlin bytecode, making it inherently 100% 16 KB memory page-size compliant on Android 17 (API 37) with zero ABI bloat.
  - **Low-RAM safety (~2–3 GB RAM devices)**: Opening PDFs with `MemoryUsageSetting.setupMixed(2 MB)` (or `setupTempFileOnly()` on low-memory devices via `ActivityManager.isLowRamDevice`) and extracting one page at a time (`stripper.startPage = p; stripper.endPage = p`) avoids loading whole 300+ page PDFs into heap memory.
  - **Fault isolation**: Explicitly distinguishes `InvalidPasswordException` (records `IndexingStatus.PROTECTED`) from `IOException` / malformed PDFs (records `IndexingStatus.FAILED`) and image-only PDFs (0 extracted text characters → `IndexingStatus.INDEXED` with metadata still searchable).
  - **Table of Contents**: `PDDocumentOutline` + `PDOutlineItem.findDestinationPage(document)` maps embedded PDF chapters directly to 1-based page numbers for FTS indexing and direct page jump.
- **Alternatives Considered**:
  - *MuPDF / PDFium native wrappers*: Rejected because third-party native `.so` wrappers add significant APK size, GPL/AGPL licensing complications, and ongoing 16 KB page-size alignment maintenance risk.
  - *Android `PdfRenderer` alone*: Rejected because `PdfRenderer` only renders page bitmaps and provides no text extraction or outline/TOC APIs on `minSdk = 24`.

---

## 3. Background Indexing Orchestration & Foreground Priority

- **Decision**: Use **AndroidX WorkManager (`androidx.work:work-runtime-ktx`)** with a unique sequential work chain (`ExistingWorkPolicy.APPEND_OR_REPLACE`) running a `CoroutineWorker` on `Dispatchers.IO`, paired with a lightweight **foreground-reading yield gate** (`IndexingThrottleController`) that pauses between page chunks while the user is actively scrolling/rendering pages.
- **Rationale**:
  - **Resumable across restarts (`FR-011`)**: WorkManager persists queued indexing jobs in its own SQLite backing store and automatically resumes unfinished books (`IndexingStatus.PENDING` / `INDEXING`) after app process death or device reboot.
  - **Chunked atomic commits**: Pages are extracted and written to Room in small batches (e.g., 15 pages per transaction) while updating `indexedPageCount` on `BookEntity`. If interrupted mid-book, resumption starts at `indexedPageCount + 1` with zero duplicate FTS rows.
  - **Zero UI blocking (`SC-005`)**: Running at background thread priority and pausing briefly while `ReaderViewModel` signals active rendering keeps scrolling smooth on 2–3 GB RAM devices.
- **Alternatives Considered**:
  - *Raw `CoroutineScope` in `Application`*: Rejected because in-memory coroutines are lost on process death and require manual retry/persistence bookkeeping.
  - *Foreground Service*: Rejected as unnecessarily intrusive (persistent notification) for quiet library indexing.

---

## 4. External File Linking, Persistable SAF Permissions & Phase 1 Compatibility

- **Decision**: Support three URI/path schemes cleanly through a unified `DocumentSource` resolver in `:core:data`:
  1. `content://...` — External PDFs imported via Android's Storage Access Framework (`ACTION_OPEN_DOCUMENT`), taking persistable read permission (`takePersistableUriPermission(uri, FLAG_GRANT_READ_URI_PERMISSION)`) without copying the PDF.
  2. `asset:///...` — Bundled sample PDFs (e.g., `asset:///sample.pdf`), cached on demand for `PdfRenderer` / `PDFBox` and paired with verified `LicenseAttribution` metadata.
  3. Relative filenames (e.g., `book_<uuid>.pdf`) — Migrated Phase 1 app-private copies stored in `context.filesDir`, preserved as-is without moving or re-copying.
- **Rationale**:
  - Satisfies Q1 clarification (link external files by default, preserve Phase 1 copies as-is, never duplicate multi-hundred-MB PDFs).
  - `PdfDocumentManager` extends `open(sourcePath)` to open `content://` URIs directly via `context.contentResolver.openFileDescriptor(uri, "r")`, avoiding temporary full-file copies during reading.
  - On `SecurityException` or `FileNotFoundException`, `BookEntity.fileAvailability` transitions to `UNAVAILABLE`, preserving all metadata, progress, bookmarks, Collection, Tags, and notes while surfacing "Relink PDF" / "Remove" actions (`FR-013`).
- **Alternatives Considered**:
  - *Copying all PDFs into `filesDir`*: Rejected per Q1 clarification to avoid doubling device storage usage.

---

## 5. Phase 1 (`books.json`) Atomic Idempotent Migration

- **Decision**: Implement `LegacyJsonLibraryMigrator` in `:core:data`, invoked once on repository initialization before exposing library streams.
- **Rationale**:
  - Reads legacy `filesDir/books.json` (if present and not yet marked migrated via a `migration_metadata` flag/sentinel in Room).
  - Runs inside a single Room `withTransaction { ... }` block:
    - Inserts every legacy `Book` preserving `id`, `name` → `title`, `authorName` → `author`, `description`, `totalPages`, `currentPage`, `src` → `fileUri`, and setting `dateAdded` / `lastOpened` sensible defaults (`lastOpened = null` if `currentPage == 0`).
    - Converts each `bookmarks: List<Int>` into `BookmarkEntity` rows.
    - Converts each `genres: List<String>` into deduplicated `TagEntity` + `BookTagCrossRef` rows (per Q2 clarification).
    - Seeds metadata FTS entries immediately and marks `indexingStatus = PENDING` so background indexing extracts PDF text afterwards.
    - Marks the migration sentinel complete inside the same transaction.
  - **Atomicity & Idempotency (`FR-003`, `SC-001`)**: If the app crashes mid-migration, the transaction rolls back completely and retries cleanly on next launch. After commit, `books.json` is renamed to `books.json.migrated.bak` (kept as a safe read-only fallback, never re-imported).
- **Alternatives Considered**:
  - *Deleting `books.json` before DB commit*: Rejected because a crash between delete and commit would cause permanent data loss.

---

## 6. Gradle Incremental Modularization (`build-logic` + AGP 9.2.1)

- **Decision**: Introduce an included build `build-logic/` with convention plugins (`justread.jvm.library`, `justread.android.library`, `justread.android.room`) and three core modules: `:core:model`, `:core:database`, `:core:data`, keeping UI screens and `ReaderTheme` in `:app`.
- **Rationale**:
  - Aligns directly with Constitution Principle II (phased `:app` → `:core:*` modularization; `:core:model` pure Kotlin JVM with zero Android/Compose deps; `:core:designsystem` deferred to Phase 3; `:feature:*` deferred to Phase 4).
  - **AGP 9.2.1 note**: AGP 9 includes built-in Kotlin support for Android modules (`com.android.application` and `com.android.library`), so Android convention plugins do **not** apply `org.jetbrains.kotlin.android` (matching the existing `app/build.gradle.kts`), while `:core:model` applies `org.jetbrains.kotlin.jvm`.
  - **No Hilt in Phase 2**: Keep a clean, testable manual dependency container (`AppContainer` in `:app`) for Phase 2 to avoid extra annotation-processing complexity; Hilt can be evaluated in Phase 3/4 when `:feature:*` modules are introduced.
- **Alternatives Considered**:
  - *Keeping everything in `:app`*: Rejected because Room/KSP + pure domain models benefit immediately from strict module boundaries and fast `:core:model` / `:core:database` JVM test cycles.
  - *Splitting `:feature:library` and `:feature:reader` now*: Rejected as premature over-splitting per user direction and Constitution Principle II.

---

## 7. Vietnamese Diacritics & Search Query Sanitization

- **Decision**: Implement `SearchQuerySanitizer` in `:core:data` to normalize user queries safely before issuing SQLite FTS4 `MATCH` queries, plus a light diacritic/character folding pass (handling Vietnamese `đ`/`Đ` → `d` alongside `unicode61 remove_diacritics=2`) when indexing and querying.
- **Rationale**:
  - SQLite FTS4 `MATCH` throws `SQLiteException` on unmatched quotes, stray operators (`*`, `-`, `^`, `:`, `(`, `)`), or reserved uppercase keywords (`AND`, `OR`, `NOT`, `NEAR`) used as bare tokens.
  - Sanitizing input into safe prefix-matched quoted tokens (e.g., `"word1"* "word2"*`) guarantees zero crashes on punctuation, extra whitespace, or special characters while supporting instant search-as-you-type (`SC-003`).
  - Folding `đ`/`Đ` ensures a Vietnamese reader typing `"doc sach"` matches `"đọc sách"` reliably (since Unicode NFD decomposition does not decompose `đ` into `d`).
- **Alternatives Considered**:
  - *Passing raw user input to `MATCH`*: Rejected due to guaranteed `SQLiteException` crashes on punctuation or unbalanced quotes.
