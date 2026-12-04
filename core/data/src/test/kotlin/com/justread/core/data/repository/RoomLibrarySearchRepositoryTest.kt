package com.justread.core.data.repository

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.justread.core.data.CoreDataTestDb
import com.justread.core.data.search.TextNormalizer
import com.justread.core.database.JustReadDatabase
import com.justread.core.database.dao.SearchDao
import com.justread.core.database.entity.BookContentEntity
import com.justread.core.database.entity.BookEntity
import com.justread.core.model.SearchMatchSource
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
class RoomLibrarySearchRepositoryTest {

  private lateinit var db: JustReadDatabase
  private lateinit var repository: RoomLibrarySearchRepository

  @Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    db = CoreDataTestDb.openInMemory(context)
    repository = RoomLibrarySearchRepository(db.searchDao(), db.bookDao())
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun searchGroupedAndGetAllMatchesForBook_rankGroupAndExpandEndToEnd() = runTest {
    db.bookDao().insertBooksIgnore(
      listOf(
        BookEntity(
          id = "book-meta",
          title = "Cẩm Nang Đọc Sách",
          author = "Nguyễn Văn A",
          description = "Hướng dẫn đọc sách sâu",
          fileUri = "meta.pdf",
          fileAvailability = "AVAILABLE",
          totalPages = 30,
          currentPage = 0,
          dateAdded = 100L,
          lastOpened = null,
          isFavorite = false,
          collectionId = null,
          notes = "",
          indexingStatus = "INDEXED",
          indexedPageCount = 30,
        ),
        BookEntity(
          id = "book-body",
          title = "Software Engineering",
          author = "Jane Dev",
          description = "General guide",
          fileUri = "body.pdf",
          fileAvailability = "AVAILABLE",
          totalPages = 100,
          currentPage = 10,
          dateAdded = 200L,
          lastOpened = 300L,
          isFavorite = true,
          collectionId = null,
          notes = "",
          indexingStatus = "INDEXED",
          indexedPageCount = 100,
        ),
      ),
    )

    val entries =
      listOf(
        contentRow("book-meta", SearchDao.SOURCE_METADATA, null, "Cẩm Nang Đọc Sách • Nguyễn Văn A"),
        contentRow("book-body", SearchDao.SOURCE_TOC, 4, "Chương 1: Phương pháp đọc sách kỹ thuật"),
        contentRow("book-body", SearchDao.SOURCE_PAGE_BODY, 11, "Trang 11 bàn về đọc sách có hệ thống."),
        contentRow("book-body", SearchDao.SOURCE_PAGE_BODY, 22, "Trang 22 nhắc lại kỹ năng đọc sách nhanh."),
        contentRow("book-body", SearchDao.SOURCE_PAGE_BODY, 33, "Trang 33 tổng kết việc đọc sách mỗi ngày."),
        contentRow("book-body", SearchDao.SOURCE_PAGE_BODY, 44, "Trang 44 chia sẻ ghi chú sau khi đọc sách."),
      )
    db.searchDao().insertContents(entries)

    val grouped = repository.searchGrouped(rawQuery = "doc sach", previewLimit = 3).first()
    assertEquals(listOf("book-meta", "book-body"), grouped.map { it.book.id })
    assertEquals(1, grouped[0].topMatches.size)
    assertEquals(SearchMatchSource.METADATA, grouped[0].topMatches.first().source)

    assertEquals(3, grouped[1].topMatches.size)
    assertEquals(5, grouped[1].totalMatchCount)
    assertEquals(SearchMatchSource.TOC, grouped[1].topMatches.first().source)
    assertEquals(4, grouped[1].topMatches.first().pageNumber)

    val expanded = repository.getAllMatchesForBook("book-body", "doc sach")
    assertEquals(5, expanded.size)
    assertEquals(SearchMatchSource.TOC, expanded.first().source)
    assertTrue(expanded.drop(1).all { it.source == SearchMatchSource.PAGE_BODY })

    // Punctuation-only and blank queries return empty cleanly.
    assertTrue(repository.searchGrouped("   ").first().isEmpty())
    assertTrue(repository.searchGrouped("***\"\"()").first().isEmpty())
  }

  private fun contentRow(
    bookId: String,
    sourceType: String,
    pageNumber: Int?,
    rawText: String,
  ): BookContentEntity =
    BookContentEntity(
      bookId = bookId,
      sourceType = sourceType,
      pageNumber = pageNumber,
      rawText = rawText,
      normalizedText = TextNormalizer.normalize(rawText),
    )
}
