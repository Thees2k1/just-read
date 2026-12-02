package com.justread.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "bookmarks",
  foreignKeys = [
    ForeignKey(
      entity = BookEntity::class,
      parentColumns = ["id"],
      childColumns = ["book_id"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [
    Index(value = ["book_id"]),
    Index(value = ["book_id", "page_number"], unique = true),
  ],
)
data class BookmarkEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "book_id") val bookId: String,
  @ColumnInfo(name = "page_number") val pageNumber: Int,
  @ColumnInfo(name = "label") val label: String,
  @ColumnInfo(name = "created_at") val createdAt: Long,
)
