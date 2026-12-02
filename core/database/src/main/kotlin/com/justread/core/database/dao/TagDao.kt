package com.justread.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.justread.core.database.entity.TagEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TagDao {

  @Query("SELECT * FROM tags ORDER BY name COLLATE NOCASE ASC")
  fun observeAll(): Flow<List<TagEntity>>

  @Query("SELECT * FROM tags WHERE id = :id LIMIT 1")
  suspend fun getById(id: String): TagEntity?

  @Query("SELECT * FROM tags WHERE name = :name LIMIT 1")
  suspend fun findByName(name: String): TagEntity?

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertIgnore(tag: TagEntity)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insert(tag: TagEntity)

  @Query("UPDATE tags SET name = :newName WHERE id = :id")
  suspend fun rename(id: String, newName: String)

  @Query("DELETE FROM tags WHERE id = :id")
  suspend fun deleteById(id: String)
}
