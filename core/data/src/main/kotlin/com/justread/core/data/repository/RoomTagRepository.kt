package com.justread.core.data.repository

import com.justread.core.database.dao.BookDao
import com.justread.core.database.dao.SearchDao
import com.justread.core.database.dao.TagDao
import com.justread.core.database.entity.TagEntity
import com.justread.core.model.Tag
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class RoomTagRepository(
  private val tagDao: TagDao,
  private val bookDao: BookDao,
  private val searchDao: SearchDao,
  private val clockMs: () -> Long = System::currentTimeMillis,
) : TagRepository {

  override fun observeTags(): Flow<List<Tag>> =
    tagDao.observeAll().map { entities -> entities.map { it.toDomain() } }

  override suspend fun createOrGetTag(name: String): Result<Tag> =
    withContext(Dispatchers.IO) {
      runCatching {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "Tag name cannot be empty." }
        val existing = tagDao.findByName(trimmed)
        if (existing != null) {
          return@runCatching existing.toDomain()
        }
        val entity =
          TagEntity(
            id = UUID.randomUUID().toString(),
            name = trimmed,
            createdAt = clockMs(),
          )
        tagDao.insertIgnore(entity)
        (tagDao.findByName(trimmed) ?: entity).toDomain()
      }
    }

  override suspend fun renameTag(tagId: String, newName: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val trimmed = newName.trim()
        require(trimmed.isNotEmpty()) { "Tag name cannot be empty." }
        val conflict = tagDao.findByName(trimmed)
        require(conflict == null || conflict.id == tagId) {
          "A tag named \"$trimmed\" already exists."
        }
        tagDao.rename(tagId, trimmed)
        val affectedBookIds = bookDao.getBookIdsForTag(tagId)
        syncAffectedBooksMetadata(affectedBookIds)
      }
    }

  override suspend fun deleteTag(tagId: String) {
    withContext(Dispatchers.IO) {
      val affectedBookIds = bookDao.getBookIdsForTag(tagId)
      tagDao.deleteById(tagId)
      syncAffectedBooksMetadata(affectedBookIds)
    }
  }

  private suspend fun syncAffectedBooksMetadata(bookIds: List<String>) {
    for (bookId in bookIds) {
      val details = bookDao.getBookWithDetails(bookId) ?: continue
      val collectionName = details.collection?.name
      val tagNames = details.tags.map { it.name }
      searchDao.replaceMetadataContent(
        bookId = bookId,
        metadataContent = details.book.toMetadataContent(collectionName, tagNames),
      )
    }
  }
}
