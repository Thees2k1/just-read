package com.justread.core.model

/** Primary library shelf filter categories. */
enum class LibraryFilterCategory {
  ALL,
  FAVORITES,
  RECENTLY_READ,
  UNREAD,
  IN_PROGRESS,
  FINISHED,
}

/** Active filter combination for querying the local library. */
data class LibraryFilter(
  val category: LibraryFilterCategory = LibraryFilterCategory.ALL,
  val collectionId: String? = null,
  val tagId: String? = null,
)

/** Available library sort orders. */
enum class LibrarySort {
  TITLE_ASC,
  TITLE_DESC,
  AUTHOR_ASC,
  LAST_OPENED_DESC,
  DATE_ADDED_DESC,
}

/** Origin of a full-text search hit within an indexed book. */
enum class SearchMatchSource {
  METADATA,
  TOC,
  PAGE_BODY,
}

/** Single ranked snippet match inside a book for offline full-text search. */
data class SearchMatchSnippet(
  val contentId: Long,
  val bookId: String,
  val source: SearchMatchSource,
  val pageNumber: Int?,
  val snippetText: String,
  val rankScore: Double,
)

/** Book-grouped search result displaying top ranked snippets and total match count. */
data class SearchResultGroup(
  val book: Book,
  val topMatches: List<SearchMatchSnippet>,
  val totalMatchCount: Int,
  val bestRankScore: Double,
)
