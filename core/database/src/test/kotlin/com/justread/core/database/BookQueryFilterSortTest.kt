package com.justread.core.database

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.justread.core.database.entity.BookEntity
import com.justread.core.database.entity.CollectionEntity
import com.justread.core.database.entity.TagEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class BookQueryFilterSortTest {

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
  fun filtersAndSorts_returnExactSubsetsAndOrdering() = runTest {
    val bookDao = db.bookDao()
    db.collectionDao().insert(CollectionEntity(id = "col-tech", name = "Tech", createdAt = 1L))
    db.tagDao().insert(TagEntity(id = "tag-compose", name = "Compose", createdAt = 1L))

    val seed =
      listOf(
        BookEntity(
          id = "unread",
          title = "Beta Unread",
          author = "Zed Author",
          description = "",
          fileUri = "u.pdf",
          fileAvailability = "AVAILABLE",
          totalPages = 50,
          currentPage = 0,
          dateAdded = 100L,
          lastOpened = null,
          isFavorite = false,
          collectionId = "col-tech",
          notes = "",
          indexingStatus = "INDEXED",
          indexedPageCount = 50,
        ),
        BookEntity(
          id = "in-progress",
          title = "Alpha Reading",
          author = "Alice Author",
          description = "",
          fileUri = "p.pdf",
          fileAvailability = "AVAILABLE",
          totalPages = 50,
          currentPage = 20,
          dateAdded = 200L,
          lastOpened = 500L,
          isFavorite = true,
          collectionId = "col-tech",
          notes = "",
          indexingStatus = "INDEXED",
          indexedPageCount = 50,
        ),
        BookEntity(
          id = "finished",
          title = "Gamma Done",
          author = "Bob Author",
          description = "",
          fileUri = "f.pdf",
          fileAvailability = "AVAILABLE",
          totalPages = 50,
          currentPage = 50,
          dateAdded = 300L,
          lastOpened = 900L,
          isFavorite = true,
          collectionId = null,
          notes = "",
          indexingStatus = "INDEXED",
          indexedPageCount = 50,
        ),
      )
    bookDao.insertBooksIgnore(seed)
    bookDao.replaceBookTags("in-progress", listOf("tag-compose"))

    assertEquals(listOf("in-progress", "finished"), bookDao.observeBooksFilteredAndSorted("FAVORITES", null, null, "DATE_ADDED_DESC").first().map { it.book.id }.sortedBy { if (it == "in-progress") 0 else 1 })
    assertEquals(listOf("finished", "in-progress"), bookDao.observeBooksFilteredAndSorted("FAVORITES", null, null, "DATE_ADDED_DESC").first().map { it.book.id })
    assertEquals(listOf("unread"), bookDao.observeBooksFilteredAndSorted("UNREAD", null, null, "TITLE_ASC").first().map { it.book.id })
    assertEquals(listOf("in-progress"), bookDao.observeBooksFilteredAndSorted("IN_PROGRESS", null, null, "TITLE_ASC").first().map { it.book.id })
    assertEquals(listOf("finished"), bookDao.observeBooksFilteredAndSorted("FINISHED", null, null, "TITLE_ASC").first().map { it.book.id })
    assertEquals(listOf("finished", "in-progress"), bookDao.observeBooksFilteredAndSorted("RECENTLY_READ", null, null, "LAST_OPENED_DESC").first().map { it.book.id })

    // LAST_OPENED_DESC must keep never-opened books (unread) after opened books.
    assertEquals(
      listOf("finished", "in-progress", "unread"),
      bookDao.observeBooksFilteredAndSorted("ALL", null, null, "LAST_OPENED_DESC").first().map { it.book.id },
    )
    assertEquals(
      listOf("in-progress", "finished", "unread"),
      bookDao.observeBooksFilteredAndSorted("ALL", null, null, "AUTHOR_ASC").first().map { it.book.id },
    )
    assertEquals(
      listOf("in-progress", "unread"),
      bookDao.observeBooksFilteredAndSorted("ALL", "col-tech", null, "TITLE_ASC").first().map { it.book.id },
    )
    assertEquals(
      listOf("in-progress"),
      bookDao.observeBooksFilteredAndSorted("ALL", null, "tag-compose", "TITLE_ASC").first().map { it.book.id },
    )
  }

  @Test
  fun query200Books_completesWellWithinLatencyBudget() = runTest {
    val bookDao = db.bookDao()
    val books =
      (1..200).map { idx ->
        BookEntity(
          id = "book-$idx",
          title = "Book Number ${200 - idx}",
          author = "Author ${idx % 15}",
          description = "Description $idx",
          fileUri = "file-$idx.pdf",
          fileAvailability = "AVAILABLE",
          totalPages = 100,
          currentPage = idx % 101,
          dateAdded = idx.toLong(),
          lastOpened = if (idx % 3 == 0) idx * 10L else null,
          isFavorite = idx % 4 == 0,
          collectionId = null,
          notes = "",
          indexingStatus = "INDEXED",
          indexedPageCount = 100,
        )
      }
    bookDao.insertBooksIgnore(books)

    val startNs = System.nanoTime()
    val favorites = bookDao.observeBooksFilteredAndSorted("FAVORITES", null, null, "TITLE_ASC").first()
    val recent = bookDao.observeBooksFilteredAndSorted("RECENTLY_READ", null, null, "LAST_OPENED_DESC").first()
    val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0

    assertEquals(50, favorites.size)
    assertEquals(66, recent.size)
    assertTrue("Expected < 200 ms for 200-book query, got $elapsedMs ms", elapsedMs < 200.0)
  }
}
