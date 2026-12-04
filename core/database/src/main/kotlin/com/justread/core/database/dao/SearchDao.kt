package com.justread.core.database.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.justread.core.database.entity.BookContentEntity
import kotlinx.coroutines.flow.Flow

data class SearchHitRow(
  @ColumnInfo(name = "rowid") val rowId: Long,
  @ColumnInfo(name = "book_id") val bookId: String,
  @ColumnInfo(name = "source_type") val sourceType: String,
  @ColumnInfo(name = "page_number") val pageNumber: Int?,
  @ColumnInfo(name = "raw_text") val rawText: String,
  @ColumnInfo(name = "snippet_text") val snippetText: String,
)

@Dao
interface SearchDao {

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertContent(content: BookContentEntity): Long

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertContents(contents: List<BookContentEntity>)

  @Query("DELETE FROM book_content WHERE book_id = :bookId AND source_type = :sourceType")
  suspend fun deleteByBookAndSource(bookId: String, sourceType: String)

  @Query("DELETE FROM book_content WHERE book_id = :bookId AND source_type IN (:sourceTypes)")
  suspend fun deleteByBookAndSources(bookId: String, sourceTypes: List<String>)

  @Query(
    """
    DELETE FROM book_content
    WHERE book_id = :bookId
      AND source_type = 'PAGE_BODY'
      AND page_number IN (:pageNumbers)
    """,
  )
  suspend fun deletePages(bookId: String, pageNumbers: List<Int>)

  @Query("UPDATE books SET indexing_status = :status, indexed_page_count = :indexedPageCount WHERE id = :bookId")
  suspend fun updateBookIndexingProgress(bookId: String, status: String, indexedPageCount: Int)

  @Query("SELECT COUNT(*) FROM book_content WHERE book_id = :bookId")
  suspend fun countEntriesForBook(bookId: String): Int

  @Transaction
  suspend fun replaceMetadataContent(bookId: String, metadataContent: BookContentEntity) {
    deleteByBookAndSource(bookId, SOURCE_METADATA)
    insertContent(metadataContent)
  }

  @Transaction
  suspend fun replaceTocContents(bookId: String, tocContents: List<BookContentEntity>) {
    deleteByBookAndSource(bookId, SOURCE_TOC)
    if (tocContents.isNotEmpty()) {
      insertContents(tocContents)
    }
  }

  @Transaction
  suspend fun upsertPageChunkAndProgress(
    bookId: String,
    pageContents: List<BookContentEntity>,
    status: String,
    indexedPageCount: Int,
  ) {
    val pageNumbers = pageContents.mapNotNull { it.pageNumber }.distinct()
    if (pageNumbers.isNotEmpty()) {
      deletePages(bookId, pageNumbers)
    }
    if (pageContents.isNotEmpty()) {
      insertContents(pageContents)
    }
    updateBookIndexingProgress(bookId, status, indexedPageCount)
  }

  @Transaction
  suspend fun clearExtractedContentAndReset(bookId: String) {
    deleteByBookAndSources(bookId, listOf(SOURCE_TOC, SOURCE_PAGE_BODY))
    updateBookIndexingProgress(bookId, "PENDING", 0)
  }

  @Query(
    """
    SELECT bc.rowid, bc.book_id, bc.source_type, bc.page_number, bc.raw_text,
           snippet(book_content_fts, '', '', '…', 0, 20) AS snippet_text
    FROM book_content bc
    JOIN book_content_fts ON bc.rowid = book_content_fts.docid
    WHERE book_content_fts MATCH :ftsQuery
    """,
  )
  fun observeSearchHits(ftsQuery: String): Flow<List<SearchHitRow>>

  @Query(
    """
    SELECT bc.rowid, bc.book_id, bc.source_type, bc.page_number, bc.raw_text,
           snippet(book_content_fts, '', '', '…', 0, 20) AS snippet_text
    FROM book_content bc
    JOIN book_content_fts ON bc.rowid = book_content_fts.docid
    WHERE bc.book_id = :bookId
      AND book_content_fts MATCH :ftsQuery
    """,
  )
  suspend fun findBookSearchHits(bookId: String, ftsQuery: String): List<SearchHitRow>

  companion object {
    const val SOURCE_METADATA = "METADATA"
    const val SOURCE_TOC = "TOC"
    const val SOURCE_PAGE_BODY = "PAGE_BODY"
  }
}
