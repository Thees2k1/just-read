package com.justread.core.data.repository

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.justread.core.data.CoreDataTestDb
import com.justread.core.data.FakeDocumentSourceResolver
import com.justread.core.data.RecordingIndexingScheduler
import com.justread.core.data.migration.LegacyJsonLibraryMigrator
import com.justread.core.database.JustReadDatabase
import com.justread.core.model.BookIndexingStatus
import com.justread.core.model.FileAvailabilityStatus
import com.justread.core.model.LibraryFilter
import com.justread.core.model.LibraryFilterCategory
import com.justread.core.model.LibrarySort
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class RoomBookRepositoryTest {

  @get:Rule
  val tempFolder = TemporaryFolder()

  private lateinit var db: JustReadDatabase
  private lateinit var sourceResolver: FakeDocumentSourceResolver
  private lateinit var scheduler: RecordingIndexingScheduler
  private lateinit var bookRepository: RoomBookRepository
  private lateinit var collectionRepository: RoomCollectionRepository
  private lateinit var tagRepository: RoomTagRepository

  @Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    db = CoreDataTestDb.openInMemory(context)
    sourceResolver = FakeDocumentSourceResolver()
    scheduler = RecordingIndexingScheduler()
    val migrator =
      LegacyJsonLibraryMigrator(
        filesDir = tempFolder.root,
        migrationStateDao = db.migrationStateDao(),
        tagDao = db.tagDao(),
      )
    bookRepository =
      RoomBookRepository(
        bookDao = db.bookDao(),
        collectionDao = db.collectionDao(),
        tagDao = db.tagDao(),
        searchDao = db.searchDao(),
        documentSourceResolver = sourceResolver,
        migrator = migrator,
        indexingScheduler = scheduler,
        seedSampleBook = false,
      )
    collectionRepository =
      RoomCollectionRepository(
        collectionDao = db.collectionDao(),
        bookDao = db.bookDao(),
        searchDao = db.searchDao(),
      )
    tagRepository =
      RoomTagRepository(
        tagDao = db.tagDao(),
        bookDao = db.bookDao(),
        searchDao = db.searchDao(),
      )
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun importLinkedPdf_linksExternalUriDetectsDuplicatesAndSyncsMetadata() = runTest {
    val uri = "content://com.android.providers.downloads/document/42"
    sourceResolver.availableUris.add(uri)
    sourceResolver.pageCounts[uri] = 240

    val col = collectionRepository.createCollection("Engineering").getOrThrow()
    val tag = tagRepository.createOrGetTag("Architecture").getOrThrow()

    val imported =
      bookRepository.importLinkedPdf(
        fileUri = uri,
        title = "Designing Systems",
        author = "Alex Writer",
        description = "Offline manual",
        collectionId = col.id,
        tagIds = listOf(tag.id),
        notes = "Read chapter 3 carefully",
      ).getOrThrow()

    assertEquals(uri, imported.fileUri)
    assertEquals(240, imported.totalPages)
    assertEquals(0, tempFolder.root.listFiles()?.size ?: 0)
    assertTrue(scheduler.enqueuedBooks.contains(imported.id))

    // Duplicate URI detection for FR-017.
    val duplicate = bookRepository.findByFileUri(uri)
    assertEquals(imported.id, duplicate?.id)

    // Toggle favorite, bookmark, progress, and verify persistence.
    assertTrue(bookRepository.toggleFavorite(imported.id))
    bookRepository.updateProgress(imported.id, currentPage = 55, openedAtEpochMs = 5000L)
    val bookmarked = bookRepository.toggleBookmark(imported.id, pageNumber = 55, label = "Key")
    assertEquals(listOf(55), bookmarked?.bookmarks?.map { it.pageNumber })

    val favBooks =
      bookRepository.observeBooks(
        filter = LibraryFilter(category = LibraryFilterCategory.FAVORITES),
        sort = LibrarySort.TITLE_ASC,
      ).first()
    assertEquals(listOf(imported.id), favBooks.map { it.id })

    // Renaming collection/tag updates search index metadata.
    collectionRepository.renameCollection(col.id, "Systems Shelf").getOrThrow()
    val ftsHits = db.searchDao().findBookSearchHits(imported.id, "\"shelf*\"")
    assertEquals(1, ftsHits.size)
  }

  @Test
  fun relinkAndDelete_preserveProgressOnRelinkAndCleanUpSafelyOnDelete() = runTest {
    val oldUri = "content://docs/old.pdf"
    val newUri = "content://docs/moved.pdf"
    sourceResolver.availableUris.add(oldUri)
    sourceResolver.pageCounts[oldUri] = 100

    val book =
      bookRepository.importLinkedPdf(
        fileUri = oldUri,
        title = "Portable Book",
        author = "Author",
      ).getOrThrow()
    bookRepository.updateProgress(book.id, currentPage = 33, openedAtEpochMs = 2000L)
    bookRepository.toggleBookmark(book.id, 33)

    // File becomes unavailable.
    sourceResolver.availableUris.remove(oldUri)
    bookRepository.markFileUnavailable(book.id)
    val unavailable = bookRepository.getBookById(book.id)
    assertEquals(FileAvailabilityStatus.UNAVAILABLE, unavailable?.fileAvailability)
    assertEquals(33, unavailable?.currentPage)

    // Relink to new URI preserves progress and bookmarks and resets indexing.
    sourceResolver.availableUris.add(newUri)
    sourceResolver.pageCounts[newUri] = 105
    val relinked = bookRepository.relinkBookFile(book.id, newUri).getOrThrow()
    assertEquals(newUri, relinked.fileUri)
    assertEquals(FileAvailabilityStatus.AVAILABLE, relinked.fileAvailability)
    assertEquals(33, relinked.currentPage)
    assertEquals(listOf(33), relinked.bookmarks.map { it.pageNumber })
    assertEquals(BookIndexingStatus.PENDING, relinked.indexingStatus)

    // Delete removes DB record and FTS entries, and never deletes external content:// URIs.
    bookRepository.deleteBook(book.id)
    assertNull(bookRepository.getBookById(book.id))
    assertFalse(sourceResolver.deletedFiles.contains(newUri))
    assertTrue(scheduler.cancelledBooks.contains(book.id))
  }
}
