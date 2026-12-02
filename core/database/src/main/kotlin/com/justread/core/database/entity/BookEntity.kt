package com.justread.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

data class LicenseAttributionEmbeddable(
  @ColumnInfo(name = "creator") val creator: String,
  @ColumnInfo(name = "source") val source: String,
  @ColumnInfo(name = "name") val name: String,
  @ColumnInfo(name = "url") val url: String?,
  @ColumnInfo(name = "verified") val verified: Boolean,
)

@Entity(
  tableName = "books",
  foreignKeys = [
    ForeignKey(
      entity = CollectionEntity::class,
      parentColumns = ["id"],
      childColumns = ["collection_id"],
      onDelete = ForeignKey.SET_NULL,
    ),
  ],
  indices = [
    Index(value = ["title"]),
    Index(value = ["author"]),
    Index(value = ["file_uri"]),
    Index(value = ["date_added"]),
    Index(value = ["last_opened"]),
    Index(value = ["is_favorite"]),
    Index(value = ["collection_id"]),
    Index(value = ["indexing_status"]),
  ],
)
data class BookEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "title") val title: String,
  @ColumnInfo(name = "author") val author: String,
  @ColumnInfo(name = "description") val description: String,
  @ColumnInfo(name = "file_uri") val fileUri: String,
  @ColumnInfo(name = "file_availability") val fileAvailability: String,
  @ColumnInfo(name = "total_pages") val totalPages: Int,
  @ColumnInfo(name = "current_page") val currentPage: Int,
  @ColumnInfo(name = "date_added") val dateAdded: Long,
  @ColumnInfo(name = "last_opened") val lastOpened: Long?,
  @ColumnInfo(name = "is_favorite") val isFavorite: Boolean,
  @ColumnInfo(name = "collection_id") val collectionId: String?,
  @ColumnInfo(name = "notes") val notes: String,
  @ColumnInfo(name = "indexing_status") val indexingStatus: String,
  @ColumnInfo(name = "indexed_page_count") val indexedPageCount: Int,
  @Embedded(prefix = "license_") val licenseAttribution: LicenseAttributionEmbeddable? = null,
)
