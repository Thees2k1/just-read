package com.justread.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.justread.core.database.entity.BookContentEntity
import com.justread.core.database.entity.BookEntity
import com.justread.core.database.entity.BookTagCrossRef
import com.justread.core.database.entity.BookmarkEntity
import com.justread.core.database.entity.MigrationStateEntity
import com.justread.core.database.entity.TagEntity

@Dao
interface MigrationStateDao {

  @Query("SELECT * FROM migration_state WHERE key = :key LIMIT 1")
  suspend fun getState(key: String): MigrationStateEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun saveState(state: MigrationStateEntity)

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertBooksIgnore(books: List<BookEntity>)

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertBookmarksIgnore(bookmarks: List<BookmarkEntity>)

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertTagsIgnore(tags: List<TagEntity>)

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertBookTagsIgnore(refs: List<BookTagCrossRef>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertContents(contents: List<BookContentEntity>)

  @Transaction
  suspend fun commitLegacyMigration(
    books: List<BookEntity>,
    bookmarks: List<BookmarkEntity>,
    tags: List<TagEntity>,
    bookTags: List<BookTagCrossRef>,
    metadataContents: List<BookContentEntity>,
    state: MigrationStateEntity,
  ) {
    if (tags.isNotEmpty()) insertTagsIgnore(tags)
    if (books.isNotEmpty()) insertBooksIgnore(books)
    if (bookmarks.isNotEmpty()) insertBookmarksIgnore(bookmarks)
    if (bookTags.isNotEmpty()) insertBookTagsIgnore(bookTags)
    if (metadataContents.isNotEmpty()) insertContents(metadataContents)
    saveState(state)
  }
}
