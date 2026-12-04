package com.justread.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Junction
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(tableName = "migration_state")
data class MigrationStateEntity(
  @PrimaryKey @ColumnInfo(name = "key") val key: String,
  @ColumnInfo(name = "completed_at") val completedAt: Long,
  @ColumnInfo(name = "migrated_count") val migratedCount: Int,
)

data class BookWithDetails(
  @Embedded val book: BookEntity,
  @Relation(
    parentColumn = "collection_id",
    entityColumn = "id",
  )
  val collection: CollectionEntity?,
  @Relation(
    parentColumn = "id",
    entityColumn = "id",
    associateBy = Junction(
      value = BookTagCrossRef::class,
      parentColumn = "book_id",
      entityColumn = "tag_id",
    ),
  )
  val tags: List<TagEntity>,
  @Relation(
    parentColumn = "id",
    entityColumn = "book_id",
  )
  val bookmarks: List<BookmarkEntity>,
)
