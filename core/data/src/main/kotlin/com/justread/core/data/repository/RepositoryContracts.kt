package com.justread.core.data.repository

import com.justread.core.model.Book
import com.justread.core.model.Collection
import com.justread.core.model.LibraryFilter
import com.justread.core.model.LibrarySort
import com.justread.core.model.SearchMatchSnippet
import com.justread.core.model.SearchResultGroup
import com.justread.core.model.Tag
import kotlinx.coroutines.flow.Flow

interface BookRepository {
  /** Ensures one-time Phase 1 migration & sample book seeding have completed. */
  suspend fun initialize()

  /** Reactive stream of books matching the active filter and sort order. */
  fun observeBooks(
    filter: LibraryFilter = LibraryFilter(),
    sort: LibrarySort = LibrarySort.LAST_OPENED_DESC,
  ): Flow<List<Book>>

  /** Emits true whenever any book in the library (unfiltered) is pending or actively indexing. */
  fun observeHasPendingIndexing(): Flow<Boolean>

  /** Reactive stream of a single book (including Collection, Tags, Bookmarks). */
  fun observeBook(bookId: String): Flow<Book?>

  suspend fun getBookById(bookId: String): Book?

  /** Returns an existing book if [fileUri] is already in the library (FR-017 duplicate check). */
  suspend fun findByFileUri(fileUri: String): Book?

  /**
   * Imports a PDF by linking its persistent SAF URI without copying.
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

  /** Marks a book's file as unavailable without losing metadata/progress/bookmarks. */
  suspend fun markFileUnavailable(bookId: String)

  /** Relinks an unavailable book to a new persistent PDF URI and re-queues indexing. */
  suspend fun relinkBookFile(bookId: String, newFileUri: String): Result<Book>

  /** Deletes the library record, bookmarks, tag links, and FTS entries. */
  suspend fun deleteBook(bookId: String)
}

interface CollectionRepository {
  fun observeCollections(): Flow<List<Collection>>

  suspend fun createCollection(name: String): Result<Collection>

  suspend fun renameCollection(collectionId: String, newName: String): Result<Unit>

  suspend fun deleteCollection(collectionId: String)
}

interface TagRepository {
  fun observeTags(): Flow<List<Tag>>

  suspend fun createOrGetTag(name: String): Result<Tag>

  suspend fun renameTag(tagId: String, newName: String): Result<Unit>

  suspend fun deleteTag(tagId: String)
}

interface LibrarySearchRepository {
  /**
   * Searches metadata, Collection, Tags, notes, TOC, and extracted page text.
   * Returns book-grouped results in ranked order with top [previewLimit] snippets.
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

interface LibraryIndexingScheduler {
  fun enqueueBookIndexing(bookId: String)

  fun enqueuePendingBooks()

  fun cancelBookIndexing(bookId: String)
}

interface IndexingThrottleController {
  fun setForegroundReadingActive(active: Boolean)

  suspend fun awaitSafeToProcessChunk()
}
