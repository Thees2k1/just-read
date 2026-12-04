package com.justread.core.data.repository

import com.justread.core.database.dao.BookDao
import com.justread.core.database.dao.CollectionDao
import com.justread.core.database.dao.SearchDao
import com.justread.core.database.entity.CollectionEntity
import com.justread.core.model.Collection
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class RoomCollectionRepository(
  private val collectionDao: CollectionDao,
  private val bookDao: BookDao,
  private val searchDao: SearchDao,
  private val clockMs: () -> Long = System::currentTimeMillis,
) : CollectionRepository {

  override fun observeCollections(): Flow<List<Collection>> =
    collectionDao.observeAll().map { entities -> entities.map { it.toDomain() } }

  override suspend fun createCollection(name: String): Result<Collection> =
    withContext(Dispatchers.IO) {
      runCatching {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "Collection name cannot be empty." }
        val existing = collectionDao.findByName(trimmed)
        if (existing != null) {
          return@runCatching existing.toDomain()
        }
        val entity =
          CollectionEntity(
            id = UUID.randomUUID().toString(),
            name = trimmed,
            createdAt = clockMs(),
          )
        collectionDao.insert(entity)
        entity.toDomain()
      }
    }

  override suspend fun renameCollection(collectionId: String, newName: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val trimmed = newName.trim()
        require(trimmed.isNotEmpty()) { "Collection name cannot be empty." }
        val conflict = collectionDao.findByName(trimmed)
        require(conflict == null || conflict.id == collectionId) {
          "A collection named \"$trimmed\" already exists."
        }
        collectionDao.rename(collectionId, trimmed)
        val affectedBookIds = bookDao.getBookIdsForCollection(collectionId)
        syncAffectedBooksMetadata(affectedBookIds)
      }
    }

  override suspend fun deleteCollection(collectionId: String) {
    withContext(Dispatchers.IO) {
      val affectedBookIds = bookDao.getBookIdsForCollection(collectionId)
      collectionDao.deleteById(collectionId)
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
