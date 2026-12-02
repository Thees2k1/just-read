package com.justread.core.database

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.justread.core.database.entity.BookContentEntity
import com.justread.core.database.entity.BookEntity
import com.justread.core.database.entity.CollectionEntity
import com.justread.core.database.entity.MigrationStateEntity
import com.justread.core.database.entity.TagEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class JustReadDatabaseTest {

  private lateinit var db: JustReadDatabase

  @Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    db = TestDatabaseFactory.openInMemory(context)
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun crudAndCascadeConstraints_behaveAsSpecified() = runTest {
    val collectionDao = db.collectionDao()
    val tagDao = db.tagDao()
    val bookDao = db.bookDao()
    val searchDao = db.searchDao()

    collectionDao.insert(CollectionEntity(id = "c1", name = "Research", createdAt = 100L))
    tagDao.insert(TagEntity(id = "t1", name = "Kotlin", createdAt = 100L))
    tagDao.insert(TagEntity(id = "t2", name = "Android", createdAt = 100L))

    bookDao.upsertBook(
      BookEntity(
        id = "b1",
        title = "Clean Architecture",
        author = "Robert Martin",
        description = "Software design",
        fileUri = "content://docs/1",
        fileAvailability = "AVAILABLE",
        totalPages = 300,
        currentPage = 42,
        dateAdded = 200L,
        lastOpened = 300L,
        isFavorite = true,
        collectionId = "c1",
        notes = "Great chapters",
        indexingStatus = "PENDING",
        indexedPageCount = 0,
      ),
    )
    bookDao.replaceBookTags("b1", listOf("t1", "t2"))
    bookDao.toggleBookmark("b1", pageNumber = 42, label = "Key point", createdAt = 310L)
    searchDao.replaceMetadataContent(
      bookId = "b1",
      metadataContent =
        BookContentEntity(
          bookId = "b1",
          sourceType = "METADATA",
          pageNumber = null,
          rawText = "Clean Architecture Robert Martin",
          normalizedText = "clean architecture robert martin",
        ),
    )

    val loaded = bookDao.getBookWithDetails("b1")
    assertNotNull(loaded)
    assertEquals("Research", loaded?.collection?.name)
    assertEquals(2, loaded?.tags?.size)
    assertEquals(listOf(42), loaded?.bookmarks?.map { it.pageNumber })

    // Deleting collection must keep book and set collection_id = NULL (ON DELETE SET NULL).
    collectionDao.deleteById("c1")
    val afterCollectionDelete = bookDao.getBookWithDetails("b1")
    assertNotNull(afterCollectionDelete)
    assertNull(afterCollectionDelete?.book?.collectionId)

    // Deleting book must cascade bookmarks and book_content (and FTS4).
    bookDao.deleteBookById("b1")
    assertNull(bookDao.getBookWithDetails("b1"))
    assertEquals(0, searchDao.countEntriesForBook("b1"))
    assertEquals(emptyList<Any>(), searchDao.findBookSearchHits("b1", "\"clean*\""))
  }

  @Test
  fun migrationStateDao_persistsSentinelIdempotently() = runTest {
    val migrationDao = db.migrationStateDao()
    assertNull(migrationDao.getState("legacy_books_json_v1"))

    migrationDao.saveState(
      MigrationStateEntity(
        key = "legacy_books_json_v1",
        completedAt = 999L,
        migratedCount = 3,
      ),
    )

    val saved = migrationDao.getState("legacy_books_json_v1")
    assertNotNull(saved)
    assertEquals(3, saved?.migratedCount)
    assertEquals(0, db.collectionDao().observeAll().first().size)
  }
}
