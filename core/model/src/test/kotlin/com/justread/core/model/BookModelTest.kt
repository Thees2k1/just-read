package com.justread.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BookModelTest {

  @Test
  fun book_throwsOnBlankTitleOrInvalidCounts() {
    assertThrows(IllegalArgumentException::class.java) {
      Book(id = "1", title = "   ", fileUri = "asset:///sample.pdf")
    }
    assertThrows(IllegalArgumentException::class.java) {
      Book(id = "1", title = "Valid", fileUri = "a.pdf", totalPages = -1)
    }
    assertThrows(IllegalArgumentException::class.java) {
      Book(id = "1", title = "Valid", fileUri = "a.pdf", totalPages = 10, currentPage = -1)
    }
    assertThrows(IllegalArgumentException::class.java) {
      Book(id = "1", title = "Valid", fileUri = "a.pdf", totalPages = 10, currentPage = 11)
    }
  }

  @Test
  fun clampPage_andWithProgress_clampToValidRange() {
    assertEquals(0, Book.clampPage(-5, totalPages = 10))
    assertEquals(10, Book.clampPage(25, totalPages = 10))
    assertEquals(4, Book.clampPage(4, totalPages = 10))
    assertEquals(3, Book.clampPage(3, totalPages = 0))

    val initial = Book(id = "1", title = "Sample", fileUri = "a.pdf", totalPages = 8)
    val updated = initial.withProgress(page = 99, openedAtEpochMs = 1234L)
    assertEquals(8, updated.currentPage)
    assertEquals(1234L, updated.lastOpenedEpochMs)
    assertEquals(ReadingStatus.FINISHED, updated.readingStatus)
  }

  @Test
  fun readingStatus_derivesUnreadInProgressAndFinishedCorrectly() {
    val unread = Book(id = "1", title = "T", fileUri = "a.pdf", totalPages = 10, currentPage = 0)
    assertEquals(ReadingStatus.UNREAD, unread.readingStatus)
    assertEquals("New", unread.progressText)
    assertEquals(0f, unread.progressFraction, 0.0001f)

    val inProgress = unread.withProgress(4)
    assertEquals(ReadingStatus.IN_PROGRESS, inProgress.readingStatus)
    assertEquals("4/10 p.", inProgress.progressText)
    assertEquals(0.4f, inProgress.progressFraction, 0.0001f)

    val finished = unread.withProgress(10)
    assertEquals(ReadingStatus.FINISHED, finished.readingStatus)
    assertEquals("10/10 p.", finished.progressText)
    assertEquals(1f, finished.progressFraction, 0.0001f)
  }

  @Test
  fun zeroTotalPages_handlesProgressFractionSafely() {
    val book = Book(id = "1", title = "Uncounted", fileUri = "a.pdf", totalPages = 0, currentPage = 2)
    assertEquals(0f, book.progressFraction, 0.0001f)
    assertEquals(ReadingStatus.IN_PROGRESS, book.readingStatus)
  }

  @Test
  fun bookmarkCollectionAndTag_enforceValidationAndTrimming() {
    assertThrows(IllegalArgumentException::class.java) {
      Bookmark(bookId = "1", pageNumber = 0)
    }
    assertThrows(IllegalArgumentException::class.java) {
      Collection(id = "c1", name = "  Sci-Fi  ")
    }
    assertThrows(IllegalArgumentException::class.java) {
      Tag(id = "t1", name = "   ")
    }

    val collection = Collection.normalized("c1", "  Fiction  ", 10L)
    val tag = Tag.normalized("t1", "  Guide  ", 20L)
    assertEquals("Fiction", collection.name)
    assertEquals("Guide", tag.name)
  }
}
