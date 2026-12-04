package com.justread.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.justread.core.database.entity.BookEntity
import com.justread.core.database.entity.BookTagCrossRef
import com.justread.core.database.entity.BookWithDetails
import com.justread.core.database.entity.BookmarkEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {

  @Transaction
  @Query(
    """
    SELECT * FROM books
    WHERE (:category = 'ALL'
      OR (:category = 'FAVORITES' AND is_favorite = 1)
      OR (:category = 'RECENTLY_READ' AND last_opened IS NOT NULL)
      OR (:category = 'UNREAD' AND current_page <= 0)
      OR (:category = 'IN_PROGRESS' AND current_page > 0 AND (total_pages <= 0 OR current_page < total_pages))
      OR (:category = 'FINISHED' AND total_pages > 0 AND current_page >= total_pages))
      AND (:collectionId IS NULL OR collection_id = :collectionId)
      AND (:tagId IS NULL OR EXISTS (
        SELECT 1 FROM book_tags bt WHERE bt.book_id = books.id AND bt.tag_id = :tagId
      ))
    ORDER BY
      CASE WHEN :sortBy = 'TITLE_ASC' THEN title END COLLATE NOCASE ASC,
      CASE WHEN :sortBy = 'TITLE_DESC' THEN title END COLLATE NOCASE DESC,
      CASE WHEN :sortBy = 'AUTHOR_ASC' THEN author END COLLATE NOCASE ASC,
      CASE WHEN :sortBy = 'LAST_OPENED_DESC' THEN CASE WHEN last_opened IS NULL THEN 1 ELSE 0 END END ASC,
      CASE WHEN :sortBy = 'LAST_OPENED_DESC' THEN last_opened END DESC,
      CASE WHEN :sortBy = 'DATE_ADDED_DESC' THEN date_added END DESC,
      title COLLATE NOCASE ASC
    """,
  )
  fun observeBooksFilteredAndSorted(
    category: String,
    collectionId: String?,
    tagId: String?,
    sortBy: String,
  ): Flow<List<BookWithDetails>>

  @Transaction
  @Query("SELECT * FROM books WHERE id = :bookId")
  fun observeBookWithDetails(bookId: String): Flow<BookWithDetails?>

  @Transaction
  @Query("SELECT * FROM books WHERE id = :bookId")
  suspend fun getBookWithDetails(bookId: String): BookWithDetails?

  @Transaction
  @Query("SELECT * FROM books WHERE id IN (:bookIds)")
  suspend fun getBooksWithDetailsByIds(bookIds: List<String>): List<BookWithDetails>

  @Transaction
  @Query("SELECT * FROM books WHERE file_uri = :fileUri LIMIT 1")
  suspend fun findByFileUri(fileUri: String): BookWithDetails?

  @Query("SELECT * FROM books WHERE indexing_status IN (:statuses) ORDER BY date_added ASC")
  suspend fun getBooksByIndexingStatuses(statuses: List<String>): List<BookEntity>

  @Query("SELECT COUNT(*) FROM books")
  suspend fun countBooks(): Int

  @Query("SELECT COUNT(*) FROM books WHERE indexing_status IN ('PENDING', 'INDEXING')")
  fun observePendingIndexingCount(): Flow<Int>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertBook(book: BookEntity)

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertBooksIgnore(books: List<BookEntity>)

  @Query(
    """
    UPDATE books
    SET title = :title,
        author = :author,
        description = :description,
        notes = :notes,
        collection_id = :collectionId
    WHERE id = :bookId
    """,
  )
  suspend fun updateBookFields(
    bookId: String,
    title: String,
    author: String,
    description: String,
    notes: String,
    collectionId: String?,
  )

  @Query("UPDATE books SET current_page = :currentPage, last_opened = :lastOpened WHERE id = :bookId")
  suspend fun updateProgress(bookId: String, currentPage: Int, lastOpened: Long)

  @Query("UPDATE books SET is_favorite = NOT is_favorite WHERE id = :bookId")
  suspend fun toggleFavorite(bookId: String)

  @Query("SELECT is_favorite FROM books WHERE id = :bookId")
  suspend fun isFavorite(bookId: String): Boolean?

  @Query("UPDATE books SET file_availability = :availability WHERE id = :bookId")
  suspend fun updateFileAvailability(bookId: String, availability: String)

  @Query("UPDATE books SET indexing_status = :status, indexed_page_count = :indexedPageCount WHERE id = :bookId")
  suspend fun updateIndexingProgress(bookId: String, status: String, indexedPageCount: Int)

  @Query("UPDATE books SET total_pages = :totalPages WHERE id = :bookId")
  suspend fun updateTotalPages(bookId: String, totalPages: Int)

  @Query(
    """
    UPDATE books
    SET file_uri = :newFileUri,
        file_availability = 'AVAILABLE',
        total_pages = :totalPages,
        indexing_status = 'PENDING',
        indexed_page_count = 0
    WHERE id = :bookId
    """,
  )
  suspend fun relinkFile(bookId: String, newFileUri: String, totalPages: Int)

  @Query("DELETE FROM books WHERE id = :bookId")
  suspend fun deleteBookById(bookId: String)

  @Query("SELECT * FROM bookmarks WHERE book_id = :bookId AND page_number = :pageNumber LIMIT 1")
  suspend fun findBookmark(bookId: String, pageNumber: Int): BookmarkEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertBookmark(bookmark: BookmarkEntity)

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertBookmarksIgnore(bookmarks: List<BookmarkEntity>)

  @Query("DELETE FROM bookmarks WHERE book_id = :bookId AND page_number = :pageNumber")
  suspend fun deleteBookmark(bookId: String, pageNumber: Int)

  @Query("DELETE FROM book_tags WHERE book_id = :bookId")
  suspend fun clearTagsForBook(bookId: String)

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertBookTags(refs: List<BookTagCrossRef>)

  @Query("SELECT DISTINCT book_id FROM book_tags WHERE tag_id = :tagId")
  suspend fun getBookIdsForTag(tagId: String): List<String>

  @Query("SELECT id FROM books WHERE collection_id = :collectionId")
  suspend fun getBookIdsForCollection(collectionId: String): List<String>

  @Transaction
  suspend fun replaceBookTags(bookId: String, tagIds: List<String>) {
    clearTagsForBook(bookId)
    val distinct = tagIds.distinct()
    if (distinct.isNotEmpty()) {
      insertBookTags(distinct.map { BookTagCrossRef(bookId = bookId, tagId = it) })
    }
  }

  @Transaction
  suspend fun toggleBookmark(
    bookId: String,
    pageNumber: Int,
    label: String,
    createdAt: Long,
  ): BookWithDetails? {
    val book = getBookWithDetails(bookId) ?: return null
    val existing = findBookmark(bookId, pageNumber)
    if (existing != null) {
      deleteBookmark(bookId, pageNumber)
    } else {
      insertBookmark(
        BookmarkEntity(
          bookId = bookId,
          pageNumber = pageNumber,
          label = label,
          createdAt = createdAt,
        ),
      )
    }
    return getBookWithDetails(bookId) ?: book
  }
}
