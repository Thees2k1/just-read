package com.justread.core.data.indexing

import com.justread.core.data.file.DocumentSourceResolver
import com.justread.core.data.repository.IndexingThrottleController
import com.justread.core.data.search.TextNormalizer
import com.justread.core.database.dao.BookDao
import com.justread.core.database.dao.SearchDao
import com.justread.core.database.entity.BookContentEntity
import com.justread.core.model.BookIndexingStatus
import com.justread.core.model.FileAvailabilityStatus
import kotlinx.coroutines.CancellationException

/**
 * Coordinates resumable, fault-isolated, chunked PDF text & outline extraction into Room FTS4.
 */
class PdfIndexingCoordinator(
  private val bookDao: BookDao,
  private val searchDao: SearchDao,
  private val documentSourceResolver: DocumentSourceResolver,
  private val pdfTextExtractor: PdfTextExtractor,
  private val throttleController: IndexingThrottleController,
  private val chunkSize: Int = DEFAULT_CHUNK_SIZE,
) {

  suspend fun indexPendingBooks() {
    val pending =
      bookDao.getBooksByIndexingStatuses(
        listOf(BookIndexingStatus.PENDING.name, BookIndexingStatus.INDEXING.name),
      )
    for (book in pending) {
      indexBook(book.id)
    }
  }

  suspend fun indexBook(bookId: String) {
    val details = bookDao.getBookWithDetails(bookId) ?: return
    val book = details.book
    if (
      book.indexingStatus == BookIndexingStatus.INDEXED.name &&
        book.totalPages > 0 &&
        book.indexedPageCount >= book.totalPages
    ) {
      return
    }

    val availability = documentSourceResolver.probeAvailability(book.fileUri)
    if (availability != FileAvailabilityStatus.AVAILABLE) {
      bookDao.updateFileAvailability(bookId, FileAvailabilityStatus.UNAVAILABLE.name)
      return
    }

    bookDao.updateFileAvailability(bookId, FileAvailabilityStatus.AVAILABLE.name)
    bookDao.updateIndexingProgress(
      bookId = bookId,
      status = BookIndexingStatus.INDEXING.name,
      indexedPageCount = book.indexedPageCount,
    )

    when (val sessionResult = pdfTextExtractor.openSession(book.fileUri)) {
      PdfSessionResult.FileUnavailable -> {
        bookDao.updateFileAvailability(bookId, FileAvailabilityStatus.UNAVAILABLE.name)
      }

      PdfSessionResult.PasswordProtected -> {
        bookDao.updateIndexingProgress(
          bookId = bookId,
          status = BookIndexingStatus.PROTECTED.name,
          indexedPageCount = book.indexedPageCount,
        )
      }

      is PdfSessionResult.Failed -> {
        bookDao.updateIndexingProgress(
          bookId = bookId,
          status = BookIndexingStatus.FAILED.name,
          indexedPageCount = book.indexedPageCount,
        )
      }

      is PdfSessionResult.Opened -> {
        sessionResult.session.use { session ->
          processSession(
            bookId = bookId,
            initialTotalPages = book.totalPages,
            initialIndexedPageCount = book.indexedPageCount,
            session = session,
          )
        }
      }
    }
  }

  private suspend fun processSession(
    bookId: String,
    initialTotalPages: Int,
    initialIndexedPageCount: Int,
    session: PdfExtractionSession,
  ) {
    val totalPages = session.totalPages
    if (totalPages > 0 && initialTotalPages != totalPages) {
      bookDao.updateTotalPages(bookId, totalPages)
    }

    if (initialIndexedPageCount == 0 && session.tocEntries.isNotEmpty()) {
      val tocEntities =
        session.tocEntries.mapNotNull { entry ->
          val cleaned = entry.title.trim()
          val normalized = TextNormalizer.normalize(cleaned)
          if (normalized.isEmpty()) return@mapNotNull null
          BookContentEntity(
            bookId = bookId,
            sourceType = SearchDao.SOURCE_TOC,
            pageNumber = entry.pageNumber,
            rawText = cleaned,
            normalizedText = normalized,
          )
        }
      searchDao.replaceTocContents(bookId, tocEntities)
    }

    if (totalPages == 0 || initialIndexedPageCount >= totalPages) {
      bookDao.updateIndexingProgress(
        bookId = bookId,
        status = BookIndexingStatus.INDEXED.name,
        indexedPageCount = totalPages,
      )
      return
    }

    val startPage = (initialIndexedPageCount + 1).coerceAtLeast(1)
    var currentStart = startPage
    val step = chunkSize.coerceAtLeast(1)

    while (currentStart <= totalPages) {
      val currentEnd = (currentStart + step - 1).coerceAtMost(totalPages)
      val chunkEntities = mutableListOf<BookContentEntity>()

      for (pageNum in currentStart..currentEnd) {
        throttleController.awaitSafeToProcessChunk()
        val rawPageText =
          try {
            session.extractPageText(pageNum)
          } catch (cancel: CancellationException) {
            throw cancel
          } catch (_: Throwable) {
            bookDao.updateIndexingProgress(
              bookId = bookId,
              status = BookIndexingStatus.FAILED.name,
              indexedPageCount = (currentStart - 1).coerceAtLeast(initialIndexedPageCount),
            )
            return
          }

        val cleaned = rawPageText.replace(Regex("\\s+"), " ").trim()
        val normalized = TextNormalizer.normalize(cleaned)
        if (normalized.isNotEmpty()) {
          chunkEntities.add(
            BookContentEntity(
              bookId = bookId,
              sourceType = SearchDao.SOURCE_PAGE_BODY,
              pageNumber = pageNum,
              rawText = cleaned,
              normalizedText = normalized,
            ),
          )
        }
      }

      val status =
        if (currentEnd >= totalPages) {
          BookIndexingStatus.INDEXED.name
        } else {
          BookIndexingStatus.INDEXING.name
        }

      searchDao.upsertPageChunkAndProgress(
        bookId = bookId,
        pageContents = chunkEntities,
        status = status,
        indexedPageCount = currentEnd,
      )

      currentStart = currentEnd + 1
    }
  }

  companion object {
    const val DEFAULT_CHUNK_SIZE = 15
  }
}
