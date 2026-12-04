package com.justread.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Fts4
import androidx.room.FtsOptions
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "book_content",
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
    Index(value = ["book_id", "source_type", "page_number"]),
  ],
)
data class BookContentEntity(
  @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "rowid") val rowId: Long = 0L,
  @ColumnInfo(name = "book_id") val bookId: String,
  @ColumnInfo(name = "source_type") val sourceType: String,
  @ColumnInfo(name = "page_number") val pageNumber: Int?,
  @ColumnInfo(name = "raw_text") val rawText: String,
  @ColumnInfo(name = "normalized_text") val normalizedText: String,
)

@Fts4(
  contentEntity = BookContentEntity::class,
  tokenizer = FtsOptions.TOKENIZER_UNICODE61,
  tokenizerArgs = ["remove_diacritics=2"],
)
@Entity(tableName = "book_content_fts")
data class BookContentFtsEntity(
  @ColumnInfo(name = "normalized_text") val normalizedText: String,
)
