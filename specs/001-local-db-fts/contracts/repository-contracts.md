# Module & Repository Contracts: Local Database & Full-Text Search

**Feature**: `001-local-db-fts` | **Date**: 2026-11-29

This document defines the public Kotlin interfaces exposed by `:core:data` and the updated `:app` navigation route contract for direct search-to-page jumping.

---

## 1. `:core:data` Repository Interfaces (`com.justread.core.data.repository`)

### `BookRepository`

Replaces the Phase 1 monolithic `DataRepository` (`LocalJsonBookRepository`).

```kotlin
interface BookRepository {
  /** Ensures one-time Phase 1 migration & sample book seeding have completed. */
  suspend fun initialize()

  /** Reactive stream of books matching the active filter and sort order. */
  fun observeBooks(
    filter: LibraryFilter = LibraryFilter(),
    sort: LibrarySort = LibrarySort.LAST_OPENED_DESC,
  ): Flow<List<Book>>

  /** Reactive stream of a single book (including Collection, Tags, Bookmarks). */
  fun observeBook(bookId: String): Flow<Book?>

  suspend fun getBookById(bookId: String): Book?

  /** Returns an existing book if [fileUri] is already in the library (FR-017 duplicate check). */
  suspend fun findByFileUri(fileUri: String): Book?

  /**
   * Imports a PDF by linking its persistent SAF URI without copying (Q1).
   * Persists metadata FTS immediately and schedules background page/TOC indexing.
   */
  suspend fun importLinkedPdf(
    fileUri: String,
    title: String,
    author: String,
    description: String = "",
    collectionId: String? = null,
    tagIds: List<String> = emptyList(),
    notes: String = "",
  ): Result<Book>

  suspend fun updateBookMetadata(
    bookId: String,
    title: String,
    author: String,
    description: String,
    notes: String,
    collectionId: String?,
    tagIds: List<String>,
  ): Result<Unit>

  suspend fun updateProgress(bookId: String, currentPage: Int, openedAtEpochMs: Long)

  suspend fun toggleFavorite(bookId: String): Boolean

  suspend fun toggleBookmark(bookId: String, pageNumber: Int, label: String = ""): Book?

  /** Marks a book's file as unavailable without losing metadata/progress/bookmarks (FR-013). */
  suspend fun markFileUnavailable(bookId: String)

  /** Relinks an unavailable book to a new persistent PDF URI and re-queues indexing (FR-013). */
  suspend fun relinkBookFile(bookId: String, newFileUri: String): Result<Book>

  /** Deletes the library record, bookmarks, tag links, and FTS entries (never deletes external files). */
  suspend fun deleteBook(bookId: String)
}
```

### `CollectionRepository`

Manages mutually exclusive folders (`0..1` per book, Q2).

```kotlin
interface CollectionRepository {
  fun observeCollections(): Flow<List<Collection>>
  suspend fun createCollection(name: String): Result<Collection>
  suspend fun renameCollection(collectionId: String, newName: String): Result<Unit>
  suspend fun deleteCollection(collectionId: String) // Books in collection become uncollected (SET NULL)
}
```

### `TagRepository`

Manages multi-label keyword tags (`0..N` per book, Q2).

```kotlin
interface TagRepository {
  fun observeTags(): Flow<List<Tag>>
  suspend fun createOrGetTag(name: String): Result<Tag>
  suspend fun renameTag(tagId: String, newName: String): Result<Unit>
  suspend fun deleteTag(tagId: String)
}
```

### `LibrarySearchRepository`

Executes offline ranked full-text search grouped by book (Q3).

```kotlin
interface LibrarySearchRepository {
  /**
   * Searches metadata, Collection, Tags, notes, TOC, and extracted page text.
   * Returns book-grouped results in ranked order with top [previewLimit] (default 3) snippets.
   */
  fun searchGrouped(
    rawQuery: String,
    previewLimit: Int = 3,
  ): Flow<List<SearchResultGroup>>

  /** Returns all ranked matching snippets for a single book ("Show more matches" expansion). */
  suspend fun getAllMatchesForBook(
    bookId: String,
    rawQuery: String,
  ): List<SearchMatchSnippet>
}
```

---

## 2. Background Indexing & Foreground Yield Contract (`:core:data`)

### `LibraryIndexingScheduler`

```kotlin
interface LibraryIndexingScheduler {
  fun enqueueBookIndexing(bookId: String)
  fun enqueuePendingBooks()
  fun cancelBookIndexing(bookId: String)
}
```

### `IndexingThrottleController`

Allows `ReaderViewModel` to signal active page rendering/scrolling so background indexing yields between page chunks on ~2–3 GB RAM devices (`FR-010`, `SC-005`).

```kotlin
interface IndexingThrottleController {
  fun setForegroundReadingActive(active: Boolean)
  suspend fun awaitSafeToProcessChunk()
}
```

---

## 3. `:app` Navigation Route Contract (`NavigationKeys.kt`)

Extend the `Reader` Navigation 3 key to support direct page jumps from FTS search results (`FR-009`, `SC-004`):

```kotlin
@Serializable
data class Reader(
  val bookId: String,
  val initialPage: Int? = null, // null = resume saved currentPage; 1-based page = direct jump
) : NavKey
```
