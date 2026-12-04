package com.justread.core.database

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.justread.core.database.entity.BookContentEntity
import com.justread.core.database.entity.BookEntity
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
class BookContentFtsTest {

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
  fun fts4_matchesMetadataTocAndPageBody_includingVietnameseDiacritics() = runTest {
    val bookDao = db.bookDao()
    val searchDao = db.searchDao()

    bookDao.upsertBook(
      BookEntity(
        id = "vn-book",
        title = "Cẩm Nang Đọc Sách",
        author = "Nguyễn Văn A",
        description = "Kỹ năng đọc hiểu",
        fileUri = "vn.pdf",
        fileAvailability = "AVAILABLE",
        totalPages = 50,
        currentPage = 1,
        dateAdded = 100L,
        lastOpened = 200L,
        isFavorite = false,
        collectionId = null,
        notes = "",
        indexingStatus = "INDEXED",
        indexedPageCount = 50,
      ),
    )

    searchDao.replaceMetadataContent(
      bookId = "vn-book",
      metadataContent =
        BookContentEntity(
          bookId = "vn-book",
          sourceType = "METADATA",
          pageNumber = null,
          rawText = "Cẩm Nang Đọc Sách • Nguyễn Văn A",
          normalizedText = "cam nang doc sach nguyen van a",
        ),
    )
    searchDao.replaceTocContents(
      bookId = "vn-book",
      tocContents =
        listOf(
          BookContentEntity(
            bookId = "vn-book",
            sourceType = "TOC",
            pageNumber = 12,
            rawText = "Chương 2: Phương pháp ghi chú",
            normalizedText = "chuong 2 phuong phap ghi chu",
          ),
        ),
    )
    searchDao.upsertPageChunkAndProgress(
      bookId = "vn-book",
      pageContents =
        listOf(
          BookContentEntity(
            bookId = "vn-book",
            sourceType = "PAGE_BODY",
            pageNumber = 42,
            rawText = "Đọc sách sâu giúp rèn luyện tư duy phản biện.",
            normalizedText = "doc sach sau giup ren luyen tu duy phan bien",
          ),
        ),
      status = "INDEXED",
      indexedPageCount = 50,
    )

    val hits = searchDao.observeSearchHits("\"doc*\" \"sach*\"").first()
    assertEquals(2, hits.size)
    assertTrue(hits.any { it.sourceType == "METADATA" && it.pageNumber == null })
    assertTrue(hits.any { it.sourceType == "PAGE_BODY" && it.pageNumber == 42 })

    val tocHits = searchDao.findBookSearchHits("vn-book", "\"phuong*\" \"phap*\"")
    assertEquals(1, tocHits.size)
    assertEquals(12, tocHits.first().pageNumber)

    // Deleting the book purges its FTS index rows via cascade + trigger.
    bookDao.deleteBookById("vn-book")
    assertEquals(0, searchDao.observeSearchHits("\"doc*\" \"sach*\"").first().size)
  }

  @Test
  fun fts4_searchesAcrossScaledPagesUnderLatencyBudget() = runTest {
    val bookDao = db.bookDao()
    val searchDao = db.searchDao()

    val bookCount = 20
    val pagesPerBook = 50
    val books =
      (1..bookCount).map { b ->
        BookEntity(
          id = "b-$b",
          title = "Reference Book $b",
          author = "Author $b",
          description = "Technical manual $b",
          fileUri = "b-$b.pdf",
          fileAvailability = "AVAILABLE",
          totalPages = pagesPerBook,
          currentPage = 0,
          dateAdded = b.toLong(),
          lastOpened = null,
          isFavorite = false,
          collectionId = null,
          notes = "",
          indexingStatus = "INDEXED",
          indexedPageCount = pagesPerBook,
        )
      }
    bookDao.insertBooksIgnore(books)

    val allContent =
      (1..bookCount).flatMap { b ->
        (1..pagesPerBook).map { p ->
          val keyword = if (b == 14 && p == 37) "dragonite offline fts benchmark" else "standard page content chapter $p"
          BookContentEntity(
            bookId = "b-$b",
            sourceType = "PAGE_BODY",
            pageNumber = p,
            rawText = "Book $b page $p contains $keyword for reader indexing.",
            normalizedText = "book $b page $p contains $keyword for reader indexing",
          )
        }
      }
    searchDao.insertContents(allContent)

    val startNs = System.nanoTime()
    val results = searchDao.observeSearchHits("\"dragonite*\" \"benchmark*\"").first()
    val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0

    assertEquals(1, results.size)
    assertEquals("b-14", results.first().bookId)
    assertEquals(37, results.first().pageNumber)
    assertTrue("Expected FTS4 search < 300 ms, got $elapsedMs ms", elapsedMs < 300.0)
  }
}
