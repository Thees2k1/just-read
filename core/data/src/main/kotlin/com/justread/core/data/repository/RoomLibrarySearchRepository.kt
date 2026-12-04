package com.justread.core.data.repository

import com.justread.core.data.search.SearchQuerySanitizer
import com.justread.core.data.search.SearchRanker
import com.justread.core.database.dao.BookDao
import com.justread.core.database.dao.SearchDao
import com.justread.core.model.SearchMatchSnippet
import com.justread.core.model.SearchResultGroup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class RoomLibrarySearchRepository(
  private val searchDao: SearchDao,
  private val bookDao: BookDao,
) : LibrarySearchRepository {

  override fun searchGrouped(rawQuery: String, previewLimit: Int): Flow<List<SearchResultGroup>> {
    val ftsQuery = SearchQuerySanitizer.toFtsQuery(rawQuery) ?: return flowOf(emptyList())
    return searchDao.observeSearchHits(ftsQuery).map { hits ->
      if (hits.isEmpty()) return@map emptyList()
      val bookIds = hits.map { it.bookId }.distinct()
      val booksById = bookDao.getBooksWithDetailsByIds(bookIds).associate { it.book.id to it.toDomain() }
      SearchRanker.rankAndGroup(
        hits = hits,
        booksById = booksById,
        rawQuery = rawQuery,
        previewLimit = previewLimit,
      )
    }
  }

  override suspend fun getAllMatchesForBook(
    bookId: String,
    rawQuery: String,
  ): List<SearchMatchSnippet> =
    withContext(Dispatchers.IO) {
      val ftsQuery = SearchQuerySanitizer.toFtsQuery(rawQuery) ?: return@withContext emptyList()
      val book = bookDao.getBookWithDetails(bookId)?.toDomain() ?: return@withContext emptyList()
      val hits = searchDao.findBookSearchHits(bookId, ftsQuery)
      SearchRanker.rankForBook(
        hits = hits,
        book = book,
        rawQuery = rawQuery,
      )
    }
}
