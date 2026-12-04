package com.justread.core.data.repository

import com.justread.core.data.file.DocumentSourceResolver
import com.justread.core.data.migration.LegacyJsonLibraryMigrator
import com.justread.core.database.dao.BookDao
import com.justread.core.database.dao.CollectionDao
import com.justread.core.database.dao.SearchDao
import com.justread.core.database.dao.TagDao
import com.justread.core.database.entity.BookEntity
import com.justread.core.database.entity.TagEntity
import com.justread.core.model.Book
import com.justread.core.model.BookIndexingStatus
import com.justread.core.model.FileAvailabilityStatus
import com.justread.core.model.LibraryFilter
import com.justread.core.model.LibrarySort
import java.io.FileNotFoundException
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class RoomBookRepository(
  private val bookDao: BookDao,
  private val collectionDao: CollectionDao,
  private val tagDao: TagDao,
  private val searchDao: SearchDao,
  private val documentSourceResolver: DocumentSourceResolver,
  private val migrator: LegacyJsonLibraryMigrator,
  private val indexingScheduler: LibraryIndexingScheduler,
  private val seedSampleBook: Boolean = true,
  private val clockMs: () -> Long = System::currentTimeMillis,
) : BookRepository {

  private val initMutex = Mutex()
  private var initialized = false

  override suspend fun initialize() {
    withContext(Dispatchers.IO) {
      initMutex.withLock {
        if (initialized) return@withLock
        migrator.migrateIfNeeded()
        if (seedSampleBook && bookDao.countBooks() == 0) {
          seedSampleBookIfAvailable()
        }
        indexingScheduler.enqueuePendingBooks()
        initialized = true
      }
    }
  }

  override fun observeBooks(filter: LibraryFilter, sort: LibrarySort): Flow<List<Book>> =
    bookDao
      .observeBooksFilteredAndSorted(
        category = filter.category.name,
        collectionId = filter.collectionId,
        tagId = filter.tagId,
        sortBy = sort.name,
      )
      .map { rows -> rows.map { it.toDomain() } }

  override fun observeHasPendingIndexing(): Flow<Boolean> =
    bookDao.observePendingIndexingCount().map { count -> count > 0 }

  override fun observeBook(bookId: String): Flow<Book?> =
    bookDao.observeBookWithDetails(bookId).map { it?.toDomain() }

  override suspend fun getBookById(bookId: String): Book? {
    initialize()
    return bookDao.getBookWithDetails(bookId)?.toDomain()
  }

  override suspend fun findByFileUri(fileUri: String): Book? {
    initialize()
    return bookDao.findByFileUri(fileUri)?.toDomain()
  }

  override suspend fun importLinkedPdf(
    fileUri: String,
    title: String,
    author: String,
    description: String,
    collectionId: String?,
    tagIds: List<String>,
    notes: String,
  ): Result<Book> =
    withContext(Dispatchers.IO) {
      runCatching {
        initialize()
        val trimmedTitle = title.trim()
        require(trimmedTitle.isNotEmpty()) { "Title is required." }

        val availability = documentSourceResolver.probeAvailability(fileUri)
        if (availability != FileAvailabilityStatus.AVAILABLE) {
          throw FileNotFoundException("Selected PDF file cannot be opened.")
        }

        val pageCount = documentSourceResolver.countPagesOrZero(fileUri)
        val now = clockMs()
        val bookId = UUID.randomUUID().toString()
        val entity =
          BookEntity(
            id = bookId,
            title = trimmedTitle,
            author = author.trim().ifEmpty { Book.DEFAULT_AUTHOR },
            description = description.trim(),
            fileUri = fileUri,
            fileAvailability = FileAvailabilityStatus.AVAILABLE.name,
            totalPages = pageCount,
            currentPage = 0,
            dateAdded = now,
            lastOpened = null,
            isFavorite = false,
            collectionId = collectionId,
            notes = notes.trim(),
            indexingStatus = BookIndexingStatus.PENDING.name,
            indexedPageCount = 0,
            licenseAttribution = null,
          )

        bookDao.upsertBook(entity)
        bookDao.replaceBookTags(bookId, tagIds)
        syncMetadataFts(bookId)
        indexingScheduler.enqueueBookIndexing(bookId)
        bookDao.getBookWithDetails(bookId)?.toDomain()
          ?: error("Failed to reload imported book.")
      }
    }

  override suspend fun updateBookMetadata(
    bookId: String,
    title: String,
    author: String,
    description: String,
    notes: String,
    collectionId: String?,
    tagIds: List<String>,
  ): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val trimmedTitle = title.trim()
        require(trimmedTitle.isNotEmpty()) { "Title is required." }
        bookDao.updateBookFields(
          bookId = bookId,
          title = trimmedTitle,
          author = author.trim().ifEmpty { Book.DEFAULT_AUTHOR },
          description = description.trim(),
          notes = notes.trim(),
          collectionId = collectionId,
        )
        bookDao.replaceBookTags(bookId, tagIds)
        syncMetadataFts(bookId)
      }
    }

  override suspend fun updateProgress(bookId: String, currentPage: Int, openedAtEpochMs: Long) {
    withContext(Dispatchers.IO) {
      val existing = bookDao.getBookWithDetails(bookId)?.book ?: return@withContext
      val clamped = Book.clampPage(currentPage, existing.totalPages)
      bookDao.updateProgress(bookId, clamped, openedAtEpochMs)
    }
  }

  override suspend fun toggleFavorite(bookId: String): Boolean =
    withContext(Dispatchers.IO) {
      bookDao.toggleFavorite(bookId)
      bookDao.isFavorite(bookId) ?: false
    }

  override suspend fun toggleBookmark(bookId: String, pageNumber: Int, label: String): Book? =
    withContext(Dispatchers.IO) {
      if (pageNumber < 1) return@withContext bookDao.getBookWithDetails(bookId)?.toDomain()
      bookDao.toggleBookmark(
        bookId = bookId,
        pageNumber = pageNumber,
        label = label.trim(),
        createdAt = clockMs(),
      )?.toDomain()
    }

  override suspend fun markFileUnavailable(bookId: String) {
    withContext(Dispatchers.IO) {
      bookDao.updateFileAvailability(bookId, FileAvailabilityStatus.UNAVAILABLE.name)
    }
  }

  override suspend fun relinkBookFile(bookId: String, newFileUri: String): Result<Book> =
    withContext(Dispatchers.IO) {
      runCatching {
        val availability = documentSourceResolver.probeAvailability(newFileUri)
        if (availability != FileAvailabilityStatus.AVAILABLE) {
          throw FileNotFoundException("Selected PDF file cannot be accessed.")
        }
        val pageCount = documentSourceResolver.countPagesOrZero(newFileUri)
        bookDao.relinkFile(bookId, newFileUri, pageCount)
        searchDao.clearExtractedContentAndReset(bookId)
        indexingScheduler.enqueueBookIndexing(bookId)
        bookDao.getBookWithDetails(bookId)?.toDomain()
          ?: error("Book not found after relinking.")
      }
    }

  override suspend fun deleteBook(bookId: String) {
    withContext(Dispatchers.IO) {
      indexingScheduler.cancelBookIndexing(bookId)
      val existingUri = bookDao.getBookWithDetails(bookId)?.book?.fileUri
      bookDao.deleteBookById(bookId)
      if (existingUri != null) {
        documentSourceResolver.deleteAppManagedCopyIfApplicable(existingUri)
      }
    }
  }

  internal suspend fun syncMetadataFts(bookId: String) {
    val details = bookDao.getBookWithDetails(bookId) ?: return
    val collectionName =
      details.collection?.name
        ?: details.book.collectionId?.let { collectionDao.getById(it)?.name }
    val tagNames = details.tags.map { it.name }
    searchDao.replaceMetadataContent(
      bookId = bookId,
      metadataContent = details.book.toMetadataContent(collectionName, tagNames),
    )
  }

  private suspend fun seedSampleBookIfAvailable() {
    val availability = documentSourceResolver.probeAvailability(LegacyJsonLibraryMigrator.SAMPLE_FILE_URI)
    if (availability != FileAvailabilityStatus.AVAILABLE) return

    val totalPages = documentSourceResolver.countPagesOrZero(LegacyJsonLibraryMigrator.SAMPLE_FILE_URI).coerceAtLeast(1)
    val now = clockMs()
    val sampleBook =
      BookEntity(
        id = LegacyJsonLibraryMigrator.SAMPLE_BOOK_ID,
        title = "Just Read Quick Guide",
        author = "Just Read",
        description = "An 8-page sample PDF showcasing infinite scroll, Dragonite themes, and dual zoom.",
        fileUri = LegacyJsonLibraryMigrator.SAMPLE_FILE_URI,
        fileAvailability = FileAvailabilityStatus.AVAILABLE.name,
        totalPages = totalPages,
        currentPage = 0,
        dateAdded = now,
        lastOpened = null,
        isFavorite = false,
        collectionId = null,
        notes = "",
        indexingStatus = BookIndexingStatus.PENDING.name,
        indexedPageCount = 0,
        licenseAttribution = LegacyJsonLibraryMigrator.SAMPLE_LICENSE.toEmbeddable(),
      )

    bookDao.upsertBook(sampleBook)
    val seedTagIds =
      listOf("Guide", "Sample").map { tagName ->
        val existing = tagDao.findByName(tagName)
        if (existing != null) {
          existing.id
        } else {
          val id = UUID.randomUUID().toString()
          tagDao.insertIgnore(TagEntity(id = id, name = tagName, createdAt = now))
          tagDao.findByName(tagName)?.id ?: id
        }
      }
    bookDao.replaceBookTags(sampleBook.id, seedTagIds)
    syncMetadataFts(sampleBook.id)
  }
}
