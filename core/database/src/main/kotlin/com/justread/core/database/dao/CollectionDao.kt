package com.justread.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.justread.core.database.entity.CollectionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CollectionDao {

  @Query("SELECT * FROM collections ORDER BY name COLLATE NOCASE ASC")
  fun observeAll(): Flow<List<CollectionEntity>>

  @Query("SELECT * FROM collections WHERE id = :id LIMIT 1")
  suspend fun getById(id: String): CollectionEntity?

  @Query("SELECT * FROM collections WHERE name = :name LIMIT 1")
  suspend fun findByName(name: String): CollectionEntity?

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insert(collection: CollectionEntity)

  @Query("UPDATE collections SET name = :newName WHERE id = :id")
  suspend fun rename(id: String, newName: String)

  @Query("DELETE FROM collections WHERE id = :id")
  suspend fun deleteById(id: String)
}
