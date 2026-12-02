package com.justread.core.model

/** Reading lifecycle state derived from [Book.currentPage] and [Book.totalPages]. */
enum class ReadingStatus {
  UNREAD,
  IN_PROGRESS,
  FINISHED,
}

/** Availability state of a book's underlying PDF source file. */
enum class FileAvailabilityStatus {
  AVAILABLE,
  UNAVAILABLE,
}

/** Background FTS text/TOC indexing lifecycle state for a [Book]. */
enum class BookIndexingStatus {
  PENDING,
  INDEXING,
  INDEXED,
  PROTECTED,
  FAILED,
}

/**
 * Domain model representing a PDF book in the user's local library.
 * Pure Kotlin JVM model with zero Android or Compose dependencies.
 */
data class Book(
  val id: String,
  val title: String,
  val author: String = DEFAULT_AUTHOR,
  val description: String = "",
  val fileUri: String,
  val fileAvailability: FileAvailabilityStatus = FileAvailabilityStatus.AVAILABLE,
  val totalPages: Int = 0,
  val currentPage: Int = 0,
  val dateAddedEpochMs: Long = 0L,
  val lastOpenedEpochMs: Long? = null,
  val isFavorite: Boolean = false,
  val collectionId: String? = null,
  val collectionName: String? = null,
  val tags: List<Tag> = emptyList(),
  val bookmarks: List<Bookmark> = emptyList(),
  val notes: String = "",
  val indexingStatus: BookIndexingStatus = BookIndexingStatus.PENDING,
  val indexedPageCount: Int = 0,
  val licenseAttribution: LicenseAttribution? = null,
) {
  init {
    require(id.isNotBlank()) { "Book id must not be blank" }
    require(title.isNotBlank()) { "Book title must not be blank" }
    require(totalPages >= 0) { "totalPages must be >= 0, was $totalPages" }
    require(currentPage >= 0) { "currentPage must be >= 0, was $currentPage" }
    if (totalPages > 0) {
      require(currentPage <= totalPages) {
        "currentPage ($currentPage) must be within 0..$totalPages"
      }
    }
    require(indexedPageCount >= 0) { "indexedPageCount must be >= 0, was $indexedPageCount" }
  }

  val readingStatus: ReadingStatus
    get() =
      when {
        currentPage <= 0 -> ReadingStatus.UNREAD
        totalPages > 0 && currentPage >= totalPages -> ReadingStatus.FINISHED
        else -> ReadingStatus.IN_PROGRESS
      }

  val progressText: String
    get() = if (currentPage <= 0) "New" else "$currentPage/$totalPages p."

  val progressFraction: Float
    get() =
      if (totalPages <= 0) 0f else (currentPage.toFloat() / totalPages.toFloat()).coerceIn(0f, 1f)

  val tagsText: String
    get() = tags.joinToString(", ") { it.name }

  /** Returns a copy with [page] clamped to valid bounds (`0..totalPages` when `totalPages > 0`). */
  fun withProgress(page: Int, openedAtEpochMs: Long? = lastOpenedEpochMs): Book =
    copy(
      currentPage = clampPage(page, totalPages),
      lastOpenedEpochMs = openedAtEpochMs,
    )

  companion object {
    const val DEFAULT_AUTHOR = "Unknown Author"

    fun clampPage(page: Int, totalPages: Int): Int {
      val safeTotal = totalPages.coerceAtLeast(0)
      return if (safeTotal > 0) page.coerceIn(0, safeTotal) else page.coerceAtLeast(0)
    }
  }
}

/** Outline entry for quick chapter jumping inside the reader. */
data class ChapterItem(
  val title: String,
  val pageNumber: Int,
) {
  init {
    require(title.isNotBlank()) { "Chapter title must not be blank" }
    require(pageNumber >= 1) { "Chapter pageNumber must be >= 1, was $pageNumber" }
  }
}
