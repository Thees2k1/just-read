package com.justread.core.data.indexing

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.justread.core.data.CoreDataTestDb
import com.justread.core.data.FakeDocumentSourceResolver
import com.justread.core.database.JustReadDatabase
import com.justread.core.database.entity.BookEntity
import com.justread.core.model.BookIndexingStatus
import com.justread.core.model.ChapterItem
import com.justread.core.model.FileAvailabilityStatus
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class PdfIndexingCoordinatorTest {

  private lateinit var db: JustReadDatabase
  private lateinit var sourceResolver: FakeDocumentSourceResolver
  private lateinit var throttle: DefaultIndexingThrottleController

  @Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    db = CoreDataTestDb.openInMemory(context)
    sourceResolver = FakeDocumentSourceResolver()
    throttle = DefaultIndexingThrottleController()
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun indexBook_chunksPagesInBatchesAndResumesFromLastCheckpointWithoutDuplicates() = runTest {
    val uri = "content://docs/large.pdf"
    sourceResolver.availableUris.add(uri)
    insertBook(id = "large", fileUri = uri, totalPages = 35, indexedPageCount = 15, status = BookIndexingStatus.INDEXING)

    val extractedPages = mutableListOf<Int>()
    val fakeExtractor =
      FakePdfTextExtractor(
        sessions = mapOf(
          uri to
            PdfSessionResult.Opened(
              FakeSession(
                totalPages = 35,
                tocEntries = listOf(ChapterItem("Intro", 1)),
                pageTextProvider = { page ->
                  extractedPages.add(page)
                  "Body content for page $page"
                },
              ),
            ),
        ),
      )

    val coordinator =
      PdfIndexingCoordinator(
        bookDao = db.bookDao(),
        searchDao = db.searchDao(),
        documentSourceResolver = sourceResolver,
        pdfTextExtractor = fakeExtractor,
        throttleController = throttle,
        chunkSize = 15,
      )

    coordinator.indexBook("large")

    // Must resume strictly from page 16..35 without re-extracting pages 1..15.
    assertEquals((16..35).toList(), extractedPages)
    val book = db.bookDao().getBookWithDetails("large")?.book
    assertEquals(BookIndexingStatus.INDEXED.name, book?.indexingStatus)
    assertEquals(35, book?.indexedPageCount)
    assertEquals(20, db.searchDao().countEntriesForBook("large"))
  }

  @Test
  fun indexPendingBooks_isolatesProtectedCorruptedImageOnlyAndMissingFiles() = runTest {
    val protectedUri = "content://docs/locked.pdf"
    val corruptUri = "content://docs/corrupt.pdf"
    val scannedUri = "content://docs/scanned.pdf"
    val missingUri = "content://docs/missing.pdf"
    sourceResolver.availableUris.addAll(listOf(protectedUri, corruptUri, scannedUri))

    insertBook("locked", protectedUri, 20)
    insertBook("corrupt", corruptUri, 20)
    insertBook("scanned", scannedUri, 5)
    insertBook("missing", missingUri, 12)

    val fakeExtractor =
      FakePdfTextExtractor(
        sessions = mapOf(
          protectedUri to PdfSessionResult.PasswordProtected,
          corruptUri to PdfSessionResult.Failed(IllegalStateException("Bad PDF xref")),
          scannedUri to
            PdfSessionResult.Opened(
              FakeSession(
                totalPages = 5,
                tocEntries = emptyList(),
                pageTextProvider = { "   \n  " },
              ),
            ),
        ),
      )

    val coordinator =
      PdfIndexingCoordinator(
        bookDao = db.bookDao(),
        searchDao = db.searchDao(),
        documentSourceResolver = sourceResolver,
        pdfTextExtractor = fakeExtractor,
        throttleController = throttle,
      )

    coordinator.indexPendingBooks()

    assertEquals(BookIndexingStatus.PROTECTED.name, db.bookDao().getBookWithDetails("locked")?.book?.indexingStatus)
    assertEquals(BookIndexingStatus.FAILED.name, db.bookDao().getBookWithDetails("corrupt")?.book?.indexingStatus)
    assertEquals(BookIndexingStatus.INDEXED.name, db.bookDao().getBookWithDetails("scanned")?.book?.indexingStatus)
    assertEquals(FileAvailabilityStatus.UNAVAILABLE.name, db.bookDao().getBookWithDetails("missing")?.book?.fileAvailability)
  }

  @Test
  fun throttleController_pausesIndexingWhileForegroundReadingIsActive() = runTest {
    val uri = "content://docs/throttled.pdf"
    sourceResolver.availableUris.add(uri)
    insertBook("throttled", uri, 3)

    throttle.setForegroundReadingActive(true)
    val fakeExtractor =
      FakePdfTextExtractor(
        sessions = mapOf(
          uri to
            PdfSessionResult.Opened(
              FakeSession(totalPages = 3, tocEntries = emptyList(), pageTextProvider = { "Page $it" }),
            ),
        ),
      )

    val coordinator =
      PdfIndexingCoordinator(
        bookDao = db.bookDao(),
        searchDao = db.searchDao(),
        documentSourceResolver = sourceResolver,
        pdfTextExtractor = fakeExtractor,
        throttleController = throttle,
      )

    val job = async { coordinator.indexBook("throttled") }
    delay(40)
    assertFalse(job.isCompleted)
    assertEquals(0, db.searchDao().countEntriesForBook("throttled"))

    throttle.setForegroundReadingActive(false)
    job.await()

    assertEquals(BookIndexingStatus.INDEXED.name, db.bookDao().getBookWithDetails("throttled")?.book?.indexingStatus)
    assertTrue(db.searchDao().observeSearchHits("\"page*\"").first().size == 3)
  }

  private suspend fun insertBook(
    id: String,
    fileUri: String,
    totalPages: Int,
    indexedPageCount: Int = 0,
    status: BookIndexingStatus = BookIndexingStatus.PENDING,
  ) {
    db.bookDao().upsertBook(
      BookEntity(
        id = id,
        title = "Book $id",
        author = "Author",
        description = "",
        fileUri = fileUri,
        fileAvailability = FileAvailabilityStatus.AVAILABLE.name,
        totalPages = totalPages,
        currentPage = 0,
        dateAdded = 100L,
        lastOpened = null,
        isFavorite = false,
        collectionId = null,
        notes = "",
        indexingStatus = status.name,
        indexedPageCount = indexedPageCount,
      ),
    )
  }

  private class FakePdfTextExtractor(
    private val sessions: Map<String, PdfSessionResult>,
  ) : PdfTextExtractor {
    override suspend fun openSession(fileUri: String): PdfSessionResult =
      sessions[fileUri] ?: PdfSessionResult.FileUnavailable
  }

  private class FakeSession(
    override val totalPages: Int,
    override val tocEntries: List<ChapterItem>,
    private val pageTextProvider: (Int) -> String,
  ) : PdfExtractionSession {
    override suspend fun extractPageText(pageNumber: Int): String = pageTextProvider(pageNumber)
    override fun close() = Unit
  }
}
