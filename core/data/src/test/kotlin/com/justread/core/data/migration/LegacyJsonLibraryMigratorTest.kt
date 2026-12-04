package com.justread.core.data.migration

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.justread.core.data.CoreDataTestDb
import com.justread.core.database.JustReadDatabase
import com.justread.core.model.BookIndexingStatus
import java.io.File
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
class LegacyJsonLibraryMigratorTest {

  @get:Rule
  val tempFolder = TemporaryFolder()

  private lateinit var db: JustReadDatabase

  @Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    db = CoreDataTestDb.openInMemory(context)
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun migrateIfNeeded_preservesBooksProgressBookmarksTagsAndIsIdempotent() = runTest {
    val booksJson = File(tempFolder.root, LegacyJsonLibraryMigrator.LEGACY_JSON_FILE)
    booksJson.writeText(
      """
      [
        {
          "id": "sample-guide",
          "name": "Just Read Quick Guide",
          "description": "Sample guide",
          "totalPages": 8,
          "currentPage": 3,
          "authorName": "Just Read",
          "genres": ["Guide", "Sample"],
          "src": "asset:///sample.pdf",
          "bookmarks": [2, 6, 2]
        },
        {
          "id": "user-book-1",
          "name": "Clean Kotlin",
          "description": "Private copy",
          "totalPages": 120,
          "currentPage": 0,
          "authorName": "Jane Dev",
          "genres": ["guide", "Kotlin"],
          "src": "book_user-book-1.pdf",
          "bookmarks": []
        }
      ]
      """.trimIndent(),
    )

    val migrator =
      LegacyJsonLibraryMigrator(
        filesDir = tempFolder.root,
        migrationStateDao = db.migrationStateDao(),
        tagDao = db.tagDao(),
        clockMs = { 10_000L },
      )

    val firstResult = migrator.migrateIfNeeded()
    assertTrue(firstResult is MigrationResult.Migrated)
    assertEquals(2, (firstResult as MigrationResult.Migrated).bookCount)
    assertFalse(booksJson.exists())
    assertTrue(File(tempFolder.root, LegacyJsonLibraryMigrator.BACKUP_JSON_FILE).exists())

    val migratedSample = db.bookDao().getBookWithDetails("sample-guide")
    assertNotNull(migratedSample)
    assertEquals(3, migratedSample?.book?.currentPage)
    assertEquals("asset:///sample.pdf", migratedSample?.book?.fileUri)
    assertEquals(listOf(2, 6), migratedSample?.bookmarks?.map { it.pageNumber }?.sorted())
    assertEquals(true, migratedSample?.book?.licenseAttribution?.verified)
    assertEquals(BookIndexingStatus.PENDING.name, migratedSample?.book?.indexingStatus)

    val migratedUser = db.bookDao().getBookWithDetails("user-book-1")
    assertNotNull(migratedUser)
    assertEquals("book_user-book-1.pdf", migratedUser?.book?.fileUri)
    assertNull(migratedUser?.book?.lastOpened)
    assertNull(migratedUser?.book?.licenseAttribution)

    // Genres ("Guide", "Sample", "guide", "Kotlin") deduplicate case-insensitively into 3 Tags.
    val tags = db.tagDao().observeAll().first()
    assertEquals(3, tags.size)

    // Metadata FTS seeded immediately.
    val hits = db.searchDao().observeSearchHits("\"kotlin*\"").first()
    assertEquals(1, hits.size)
    assertEquals("user-book-1", hits.first().bookId)

    // Repeated runs must be strictly idempotent with zero duplicates.
    val secondResult = migrator.migrateIfNeeded()
    assertEquals(MigrationResult.AlreadyCompleted, secondResult)
    assertEquals(2, db.bookDao().countBooks())
  }

  @Test
  fun migrateIfNeeded_malformedJsonFailsSafelyWithoutMarkingMigratedOrDeletingFile() = runTest {
    val booksJson = File(tempFolder.root, LegacyJsonLibraryMigrator.LEGACY_JSON_FILE)
    booksJson.writeText("{not-valid-json")

    val migrator =
      LegacyJsonLibraryMigrator(
        filesDir = tempFolder.root,
        migrationStateDao = db.migrationStateDao(),
        tagDao = db.tagDao(),
      )

    val result = migrator.migrateIfNeeded()
    assertTrue(result is MigrationResult.Failed)
    assertTrue(booksJson.exists())
    assertNull(db.migrationStateDao().getState(LegacyJsonLibraryMigrator.MIGRATION_KEY))
  }
}
