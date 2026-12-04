package com.justread.core.data.migration

import com.justread.core.data.repository.toEmbeddable
import com.justread.core.data.repository.toMetadataContent
import com.justread.core.database.dao.MigrationStateDao
import com.justread.core.database.dao.TagDao
import com.justread.core.database.entity.BookContentEntity
import com.justread.core.database.entity.BookEntity
import com.justread.core.database.entity.BookTagCrossRef
import com.justread.core.database.entity.BookmarkEntity
import com.justread.core.database.entity.MigrationStateEntity
import com.justread.core.database.entity.TagEntity
import com.justread.core.model.Book
import com.justread.core.model.BookIndexingStatus
import com.justread.core.model.FileAvailabilityStatus
import com.justread.core.model.LicenseAttribution
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal data class LegacyBookRecord(
  val id: String,
  val name: String,
  val description: String = "",
  val totalPages: Int = 0,
  val currentPage: Int = 0,
  val authorName: String = Book.DEFAULT_AUTHOR,
  val genres: List<String> = emptyList(),
  val src: String,
  val bookmarks: List<Int> = emptyList(),
)

sealed interface MigrationResult {
  data object AlreadyCompleted : MigrationResult

  data class Migrated(val bookCount: Int) : MigrationResult

  data class Failed(val error: Throwable) : MigrationResult
}

/**
 * Atomically and idempotently migrates Phase 1 `books.json` into Room structured storage.
 * Preserves existing app-private file references (`src`), reading progress, bookmarks,
 * and maps legacy `genres` into deduplicated [TagEntity] records.
 */
class LegacyJsonLibraryMigrator(
  private val filesDir: File,
  private val migrationStateDao: MigrationStateDao,
  private val tagDao: TagDao,
  private val clockMs: () -> Long = System::currentTimeMillis,
) {

  private val json = Json {
    ignoreUnknownKeys = true
    isLenient = true
  }

  suspend fun migrateIfNeeded(): MigrationResult =
    withContext(Dispatchers.IO) {
      if (migrationStateDao.getState(MIGRATION_KEY) != null) {
        return@withContext MigrationResult.AlreadyCompleted
      }

      val legacyFile = File(filesDir, LEGACY_JSON_FILE)
      val now = clockMs()
      if (!legacyFile.exists()) {
        migrationStateDao.saveState(
          MigrationStateEntity(
            key = MIGRATION_KEY,
            completedAt = now,
            migratedCount = 0,
          ),
        )
        return@withContext MigrationResult.Migrated(0)
      }

      val parsedResult =
        runCatching {
          val rawText = legacyFile.readText(Charsets.UTF_8)
          if (rawText.isBlank()) emptyList() else json.decodeFromString<List<LegacyBookRecord>>(rawText)
        }

      val legacyBooks =
        parsedResult.getOrElse { err ->
          return@withContext MigrationResult.Failed(err)
        }

      val bookEntities = mutableListOf<BookEntity>()
      val bookmarkEntities = mutableListOf<BookmarkEntity>()
      val newTagsByLowerName = linkedMapOf<String, TagEntity>()
      val bookTags = mutableListOf<BookTagCrossRef>()
      val metadataContents = mutableListOf<BookContentEntity>()

      for ((index, legacy) in legacyBooks.withIndex()) {
        val safeId = legacy.id.trim().ifEmpty { UUID.randomUUID().toString() }
        val safeTitle = legacy.name.trim().ifEmpty { "Untitled Book" }
        val safeAuthor = legacy.authorName.trim().ifEmpty { Book.DEFAULT_AUTHOR }
        val safeTotalPages = legacy.totalPages.coerceAtLeast(0)
        val safeCurrentPage = Book.clampPage(legacy.currentPage, safeTotalPages)
        val isSampleAsset = safeId == SAMPLE_BOOK_ID || legacy.src == SAMPLE_FILE_URI

        val entity =
          BookEntity(
            id = safeId,
            title = safeTitle,
            author = safeAuthor,
            description = legacy.description.trim(),
            fileUri = legacy.src,
            fileAvailability = FileAvailabilityStatus.AVAILABLE.name,
            totalPages = safeTotalPages,
            currentPage = safeCurrentPage,
            dateAdded = now + index,
            lastOpened = if (safeCurrentPage > 0) now + index else null,
            isFavorite = false,
            collectionId = null,
            notes = "",
            indexingStatus = BookIndexingStatus.PENDING.name,
            indexedPageCount = 0,
            licenseAttribution = if (isSampleAsset) SAMPLE_LICENSE.toEmbeddable() else null,
          )
        bookEntities.add(entity)

        legacy.bookmarks
          .filter { it >= 1 }
          .distinct()
          .sorted()
          .forEach { page ->
            bookmarkEntities.add(
              BookmarkEntity(
                bookId = safeId,
                pageNumber = page,
                label = "",
                createdAt = now,
              ),
            )
          }

        val resolvedTagNames = mutableListOf<String>()
        for (rawGenre in legacy.genres) {
          val trimmed = rawGenre.trim()
          if (trimmed.isEmpty()) continue
          resolvedTagNames.add(trimmed)
          val key = trimmed.lowercase(Locale.ROOT)
          val tagEntity =
            newTagsByLowerName[key]
              ?: tagDao.findByName(trimmed)?.also { newTagsByLowerName[key] = it }
              ?: TagEntity(
                id = UUID.randomUUID().toString(),
                name = trimmed,
                createdAt = now,
              ).also { newTagsByLowerName[key] = it }
          bookTags.add(BookTagCrossRef(bookId = safeId, tagId = tagEntity.id))
        }

        metadataContents.add(
          entity.toMetadataContent(
            collectionName = null,
            tagNames = resolvedTagNames,
          ),
        )
      }

      val commitResult =
        runCatching {
          migrationStateDao.commitLegacyMigration(
            books = bookEntities,
            bookmarks = bookmarkEntities,
            tags = newTagsByLowerName.values.toList(),
            bookTags = bookTags.distinct(),
            metadataContents = metadataContents,
            state = MigrationStateEntity(
              key = MIGRATION_KEY,
              completedAt = now,
              migratedCount = bookEntities.size,
            ),
          )
        }

      commitResult.onFailure { err ->
        return@withContext MigrationResult.Failed(err)
      }

      runCatching {
        val backupFile = File(filesDir, BACKUP_JSON_FILE)
        if (backupFile.exists()) backupFile.delete()
        legacyFile.renameTo(backupFile)
      }

      MigrationResult.Migrated(bookEntities.size)
    }

  companion object {
    const val MIGRATION_KEY = "legacy_books_json_v1"
    const val LEGACY_JSON_FILE = "books.json"
    const val BACKUP_JSON_FILE = "books.json.migrated.bak"
    const val SAMPLE_BOOK_ID = "sample-guide"
    const val SAMPLE_FILE_URI = "asset:///sample.pdf"

    val SAMPLE_LICENSE =
      LicenseAttribution(
        creator = "Just Read Contributors",
        source = "Bundled App Sample ($SAMPLE_FILE_URI)",
        licenseName = "MIT License",
        licenseUrl = "https://github.com/just-read/just-read",
        isVerified = true,
      )
  }
}
