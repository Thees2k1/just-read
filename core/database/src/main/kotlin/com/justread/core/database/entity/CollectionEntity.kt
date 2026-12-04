package com.justread.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "collections",
  indices = [Index(value = ["name"], unique = true)],
)
data class CollectionEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "name", collate = ColumnInfo.NOCASE) val name: String,
  @ColumnInfo(name = "created_at") val createdAt: Long,
)
