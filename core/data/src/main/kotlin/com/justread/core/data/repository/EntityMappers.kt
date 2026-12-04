package com.justread.core.data.repository

import com.justread.core.data.search.TextNormalizer
import com.justread.core.database.dao.SearchDao
import com.justread.core.database.entity.BookContentEntity
import com.justread.core.database.entity.BookEntity
import com.justread.core.database.entity.BookWithDetails
import com.justread.core.database.entity.BookmarkEntity
import com.justread.core.database.entity.CollectionEntity
import com.justread.core.database.entity.LicenseAttributionEmbeddable
import com.justread.core.database.entity.TagEntity
import com.justread.core.model.Book
import com.justread.core.model.BookIndexingStatus
import com.justread.core.model.Bookmark
import com.justread.core.model.Collection
import com.justread.core.model.FileAvailabilityStatus
import com.justread.core.model.LicenseAttribution
import com.justread.core.model.Tag

internal fun CollectionEntity.toDomain(): Collection =
  Collection.normalized(id = id, rawName = name, createdAtEpochMs = createdAt)

internal fun TagEntity.toDomain(): Tag =
  Tag.normalized(id = id, rawName = name, createdAtEpochMs = createdAt)

internal fun BookmarkEntity.toDomain(): Bookmark =
  Bookmark(
    id = id,
    bookId = bookId,
    pageNumber = pageNumber.coerceAtLeast(1),
    label = label,
    createdAtEpochMs = createdAt,
  )

internal fun LicenseAttributionEmbeddable.toDomain(): LicenseAttribution =
  LicenseAttribution(
    creator = creator,
    source = source,
    licenseName = name,
    licenseUrl = url,
    isVerified = verified,
  )

internal fun LicenseAttribution.toEmbeddable(): LicenseAttributionEmbeddable =
  LicenseAttributionEmbeddable(
    creator = creator,
    source = source,
    name = licenseName,
    url = licenseUrl,
    verified = isVerified,
  )

internal fun BookWithDetails.toDomain(): Book {
  val totalPages = book.totalPages.coerceAtLeast(0)
  val safeCurrentPage = Book.clampPage(book.currentPage, totalPages)
  return Book(
    id = book.id,
    title = book.title.trim().ifEmpty { "Untitled Book" },
    author = book.author.trim().ifEmpty { Book.DEFAULT_AUTHOR },
    description = book.description,
    fileUri = book.fileUri,
    fileAvailability = parseAvailability(book.fileAvailability),
    totalPages = totalPages,
    currentPage = safeCurrentPage,
    dateAddedEpochMs = book.dateAdded,
    lastOpenedEpochMs = book.lastOpened,
    isFavorite = book.isFavorite,
    collectionId = collection?.id ?: book.collectionId,
    collectionName = collection?.name,
    tags = tags.sortedBy { it.name.lowercase() }.map { it.toDomain() },
    bookmarks = bookmarks.sortedBy { it.pageNumber }.map { it.toDomain() },
    notes = book.notes,
    indexingStatus = parseIndexingStatus(book.indexingStatus),
    indexedPageCount = book.indexedPageCount.coerceAtLeast(0),
    licenseAttribution = book.licenseAttribution?.toDomain(),
  )
}

internal fun BookEntity.toMetadataContent(
  collectionName: String?,
  tagNames: List<String>,
): BookContentEntity {
  val rawText =
    listOfNotNull(
      title.trim().takeIf { it.isNotEmpty() },
      author.trim().takeIf { it.isNotEmpty() },
      collectionName?.trim()?.takeIf { it.isNotEmpty() },
      tagNames.map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ").takeIf { it.isNotEmpty() },
      description.trim().takeIf { it.isNotEmpty() },
      notes.trim().takeIf { it.isNotEmpty() },
    ).joinToString(separator = " • ")

  return BookContentEntity(
    bookId = id,
    sourceType = SearchDao.SOURCE_METADATA,
    pageNumber = null,
    rawText = rawText,
    normalizedText = TextNormalizer.normalize(rawText),
  )
}

internal fun parseAvailability(raw: String): FileAvailabilityStatus =
  runCatching { FileAvailabilityStatus.valueOf(raw) }.getOrDefault(FileAvailabilityStatus.AVAILABLE)

internal fun parseIndexingStatus(raw: String): BookIndexingStatus =
  runCatching { BookIndexingStatus.valueOf(raw) }.getOrDefault(BookIndexingStatus.PENDING)
