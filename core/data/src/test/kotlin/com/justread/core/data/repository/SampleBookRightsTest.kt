package com.justread.core.data.repository

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.justread.core.data.CoreDataTestDb
import com.justread.core.data.FakeDocumentSourceResolver
import com.justread.core.data.RecordingIndexingScheduler
import com.justread.core.data.migration.LegacyJsonLibraryMigrator
import com.justread.core.database.JustReadDatabase
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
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
class SampleBookRightsTest {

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
  fun bundledSampleBookHasVerifiedAttribution_whileUserImportedPdfHasNone() = runTest {
    val resolver = FakeDocumentSourceResolver()
    resolver.availableUris.add(LegacyJsonLibraryMigrator.SAMPLE_FILE_URI)
    resolver.pageCounts[LegacyJsonLibraryMigrator.SAMPLE_FILE_URI] = 8
    val userUri = "content://docs/private-book.pdf"
    resolver.availableUris.add(userUri)
    resolver.pageCounts[userUri] = 12

    val repo =
      RoomBookRepository(
        bookDao = db.bookDao(),
        collectionDao = db.collectionDao(),
        tagDao = db.tagDao(),
        searchDao = db.searchDao(),
        documentSourceResolver = resolver,
        migrator =
          LegacyJsonLibraryMigrator(
            filesDir = tempFolder.root,
            migrationStateDao = db.migrationStateDao(),
            tagDao = db.tagDao(),
          ),
        indexingScheduler = RecordingIndexingScheduler(),
        seedSampleBook = true,
      )

    repo.initialize()
    val sample = repo.getBookById(LegacyJsonLibraryMigrator.SAMPLE_BOOK_ID)
    assertNotNull(sample)
    val attribution = sample?.licenseAttribution
    assertNotNull(attribution)
    assertTrue(attribution!!.isVerified)
    assertTrue(attribution.creator.isNotBlank())
    assertTrue(attribution.source.isNotBlank())
    assertEquals("MIT License", attribution.licenseName)

    val userBook =
      repo.importLinkedPdf(
        fileUri = userUri,
        title = "Personal PDF",
        author = "Private Author",
      ).getOrThrow()
    assertNull(userBook.licenseAttribution)
  }
}
