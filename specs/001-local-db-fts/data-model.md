# Data Model: Local Database & Full-Text Search

**Feature**: `001-local-db-fts` | **Date**: 2026-11-29

This document defines the pure domain models (`:core:model`) and the Room relational + FTS4 schema (`:core:database`) supporting Phase 2.

---

## 1. Domain Models (`:core:model` — Pure Kotlin JVM)

All domain models reside in `com.justread.core.model` with **zero Android or Compose dependencies**.

### Core Entities

- **`Book`**
  - `id: String` (UUID or stable legacy ID such as `"sample-guide"`)
  - `title: String` (non-blank)
  - `author: String` (default `"Unknown Author"`)
  - `description: String` (default `""`)
  - `fileUri: String` (one of `content://...`, `asset:///...`, or legacy `filesDir` relative filename)
  - `fileAvailability: FileAvailabilityStatus` (`AVAILABLE`, `UNAVAILABLE`)
  - `totalPages: Int` (`>= 0`)
  - `currentPage: Int` (`0..totalPages`; `0` = unread)
  - `dateAddedEpochMs: Long`
  - `lastOpenedEpochMs: Long?` (`null` if never opened)
  - `isFavorite: Boolean` (default `false`)
  - `collectionId: String?` (optional single mutually exclusive `Collection` ID)
  - `collectionName: String?` (hydrated convenience field for UI display)
  - `tags: List<Tag>` (0..N tags; Phase 1 `genres` migrate here)
  - `bookmarks: List<Bookmark>` (ordered ascending by `pageNumber`)
  - `notes: String` (optional user notes, default `""`)
  - `indexingStatus: BookIndexingStatus` (`PENDING`, `INDEXING`, `INDEXED`, `PROTECTED`, `FAILED`)
  - `indexedPageCount: Int` (`0..totalPages`, enables resumable indexing)
  - `licenseAttribution: LicenseAttribution?` (populated for bundled/open-licensed books)
  - Derived properties: `readingStatus: ReadingStatus` (`UNREAD`, `IN_PROGRESS`, `FINISHED`), `progressFraction: Float`

- **`Bookmark`**
  - `id: Long`
  - `bookId: String`
  - `pageNumber: Int` (`>= 1`)
  - `label: String` (optional short note, default `""`)
  - `createdAtEpochMs: Long`

- **`Collection`**
  - `id: String` (UUID)
  - `name: String` (unique, trimmed, non-blank)
  - `createdAtEpochMs: Long`

- **`Tag`**
  - `id: String` (UUID)
  - `name: String` (unique case-insensitively, trimmed, non-blank)
  - `createdAtEpochMs: Long`

- **`LicenseAttribution`**
  - `creator: String`
  - `source: String`
  - `licenseName: String`
  - `licenseUrl: String?`
  - `isVerified: Boolean`

### Query & Search Models

- **`ReadingStatus`** (enum): `UNREAD`, `IN_PROGRESS`, `FINISHED`
- **`FileAvailabilityStatus`** (enum): `AVAILABLE`, `UNAVAILABLE`
- **`BookIndexingStatus`** (enum): `PENDING`, `INDEXING`, `INDEXED`, `PROTECTED`, `FAILED`
- **`LibraryFilter`** (data class):
  - `category: LibraryFilterCategory` (`ALL`, `FAVORITES`, `RECENTLY_READ`, `UNREAD`, `IN_PROGRESS`, `FINISHED`)
  - `collectionId: String? = null`
  - `tagId: String? = null`
- **`LibrarySort`** (enum): `TITLE_ASC`, `TITLE_DESC`, `AUTHOR_ASC`, `LAST_OPENED_DESC`, `DATE_ADDED_DESC`
- **`SearchMatchSource`** (enum): `METADATA`, `TOC`, `PAGE_BODY`
- **`SearchMatchSnippet`** (data class):
  - `contentId: Long`
  - `bookId: String`
  - `source: SearchMatchSource`
  - `pageNumber: Int?` (`null` for `METADATA`; 1-based page for `TOC` and `PAGE_BODY`)
  - `snippetText: String` (highlighted match context)
  - `rankScore: Double`
- **`SearchResultGroup`** (data class — grouped by book per Q3 clarification):
  - `book: Book`
  - `topMatches: List<SearchMatchSnippet>` (top 2–3 ranked matches shown by default)
  - `totalMatchCount: Int` (enables `"Show more matches"` expansion)
  - `bestRankScore: Double`

---

## 2. Relational & FTS4 Schema (`:core:database` — Room v1)

Schema JSON is exported to `core/database/schemas/com.justread.core.database.JustReadDatabase/1.json`.

### Entity Relationship Overview

```text
collections (1) ──< books (N) ──< bookmarks (N)
                       │  │
                       │  └──< book_tags (N:M) >── tags (N)
                       │
                       └──< book_content (N) ──(FTS4 external content)── book_content_fts
```

### Tables

1. **`collections`** (`CollectionEntity`)
   - `id: String` (PK)
   - `name: String` (`UNIQUE COLLATE NOCASE`)
   - `created_at: Long`

2. **`books`** (`BookEntity`)
   - `id: String` (PK)
   - `title: String` (indexed)
   - `author: String` (indexed)
   - `description: String`
   - `file_uri: String` (indexed — fast duplicate detection for `FR-017`)
   - `file_availability: String` (`AVAILABLE` | `UNAVAILABLE`)
   - `total_pages: Int`
   - `current_page: Int`
   - `date_added: Long` (indexed)
   - `last_opened: Long?` (indexed)
   - `is_favorite: Boolean` (indexed)
   - `collection_id: String?` (FK → `collections.id`, `ON DELETE SET NULL`, indexed)
   - `notes: String`
   - `indexing_status: String` (`PENDING` | `INDEXING` | `INDEXED` | `PROTECTED` | `FAILED`, indexed)
   - `indexed_page_count: Int`
   - Embedded optional `LicenseAttributionEmbeddable` (`license_creator`, `license_source`, `license_name`, `license_url`, `license_verified`)

3. **`bookmarks`** (`BookmarkEntity`)
   - `id: Long` (PK, autoGenerate)
   - `book_id: String` (FK → `books.id`, `ON DELETE CASCADE`, indexed)
   - `page_number: Int`
   - `label: String`
   - `created_at: Long`
   - Unique index on `(book_id, page_number)`

4. **`tags`** (`TagEntity`)
   - `id: String` (PK)
   - `name: String` (`UNIQUE COLLATE NOCASE`)
   - `created_at: Long`

5. **`book_tags`** (`BookTagCrossRef`)
   - `book_id: String` (FK → `books.id`, `ON DELETE CASCADE`)
   - `tag_id: String` (FK → `tags.id`, `ON DELETE CASCADE`)
   - Composite PK `(book_id, tag_id)`, secondary index on `tag_id`

6. **`book_content`** (`BookContentEntity` — source table for FTS4)
   - `rowid` / `id: Long` (PK, autoGenerate)
   - `book_id: String` (FK → `books.id`, `ON DELETE CASCADE`, indexed)
   - `source_type: String` (`METADATA` | `TOC` | `PAGE_BODY`)
   - `page_number: Int?` (`null` for `METADATA`; 1-based for `TOC` / `PAGE_BODY`)
   - `raw_text: String` (original text for display snippets)
   - `normalized_text: String` (Unicode + Vietnamese `đ`/`Đ` folded text for FTS matching)
   - Index on `(book_id, source_type, page_number)` for fast incremental updates & resumable chunk writes

7. **`book_content_fts`** (`BookContentFtsEntity` — `@Fts4(contentEntity = BookContentEntity::class, tokenizer = FtsOptions.TOKENIZER_UNICODE61, tokenizerArgs = ["remove_diacritics=2"])`)
   - `normalized_text: String`
   - Synchronized automatically with `book_content` via Room-generated SQLite FTS4 triggers; deleting a `BookEntity` cascades to `book_content`, which fires the delete trigger to purge `book_content_fts` (`FR-014`).

8. **`migration_state`** (`MigrationStateEntity`)
   - `key: String` (PK, e.g., `"legacy_books_json_v1"`)
   - `completed_at: Long`
   - `migrated_count: Int`
   - Ensures Phase 1 `books.json` migration runs atomically at most once (`FR-003`).

---

## 3. Validation Rules & State Transitions

### Validation Rules
- `Book.title` MUST be non-blank after trimming.
- `Book.currentPage` MUST be clamped to `0..totalPages` (when `totalPages > 0`).
- `Bookmark.pageNumber` MUST be `>= 1` and unique per `bookId`.
- `Collection.name` and `Tag.name` MUST be trimmed, non-blank, and unique case-insensitively.
- `ReadingStatus` derivation:
  - `currentPage <= 0` → `UNREAD`
  - `totalPages > 0 && currentPage >= totalPages` → `FINISHED`
  - otherwise → `IN_PROGRESS`

### Book Indexing Lifecycle (`BookIndexingStatus`)

```text
[Import / Migration]
        │
        ▼
     PENDING ────────► INDEXING ────────► INDEXED
                          │    ▲
                          │    └── (Resumed after restart from indexedPageCount + 1)
                          ├──► PROTECTED  (InvalidPasswordException; metadata stays searchable)
                          └──► FAILED     (Corrupted/unreadable PDF; metadata stays searchable)
```

### File Availability Lifecycle (`FileAvailabilityStatus`)

```text
  AVAILABLE ──(FileNotFound / SecurityException on open/index)──► UNAVAILABLE
      ▲                                                                │
      └────────────(User relinks valid PDF URI via SAF)────────────────┘
```
