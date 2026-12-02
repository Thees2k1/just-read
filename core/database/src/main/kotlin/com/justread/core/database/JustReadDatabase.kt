package com.justread.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.justread.core.database.dao.BookDao
import com.justread.core.database.dao.CollectionDao
import com.justread.core.database.dao.MigrationStateDao
import com.justread.core.database.dao.SearchDao
import com.justread.core.database.dao.TagDao
import com.justread.core.database.entity.BookContentEntity
import com.justread.core.database.entity.BookContentFtsEntity
import com.justread.core.database.entity.BookEntity
import com.justread.core.database.entity.BookTagCrossRef
import com.justread.core.database.entity.BookmarkEntity
import com.justread.core.database.entity.CollectionEntity
import com.justread.core.database.entity.MigrationStateEntity
import com.justread.core.database.entity.TagEntity
import kotlinx.coroutines.Dispatchers

@Database(
  entities = [
    CollectionEntity::class,
    BookEntity::class,
    BookmarkEntity::class,
    TagEntity::class,
    BookTagCrossRef::class,
    BookContentEntity::class,
    BookContentFtsEntity::class,
    MigrationStateEntity::class,
  ],
  version = 1,
  exportSchema = true,
)
abstract class JustReadDatabase : RoomDatabase() {
  abstract fun bookDao(): BookDao

  abstract fun collectionDao(): CollectionDao

  abstract fun tagDao(): TagDao

  abstract fun searchDao(): SearchDao

  abstract fun migrationStateDao(): MigrationStateDao

  companion object {
    const val DATABASE_NAME = "justread.db"

    fun create(context: Context): JustReadDatabase =
      Room.databaseBuilder(
        context = context.applicationContext,
        klass = JustReadDatabase::class.java,
        name = DATABASE_NAME,
      )
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()

    fun createInMemory(
      context: Context,
      useBundledDriver: Boolean = true,
    ): JustReadDatabase =
      Room.inMemoryDatabaseBuilder(
        context = context.applicationContext,
        klass = JustReadDatabase::class.java,
      )
        .apply {
          if (useBundledDriver) {
            setDriver(BundledSQLiteDriver())
          }
          allowMainThreadQueries()
        }
        .build()
  }
}
