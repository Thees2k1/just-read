package com.justread.app

import android.content.Context
import com.justread.core.data.file.AndroidDocumentSourceResolver
import com.justread.core.data.file.DocumentSourceResolver
import com.justread.core.data.indexing.DefaultIndexingThrottleController
import com.justread.core.data.indexing.PdfBoxTextExtractor
import com.justread.core.data.indexing.PdfIndexingCoordinator
import com.justread.core.data.indexing.WorkManagerIndexingScheduler
import com.justread.core.data.migration.LegacyJsonLibraryMigrator
import com.justread.core.data.repository.BookRepository
import com.justread.core.data.repository.CollectionRepository
import com.justread.core.data.repository.IndexingThrottleController
import com.justread.core.data.repository.LibraryIndexingScheduler
import com.justread.core.data.repository.LibrarySearchRepository
import com.justread.core.data.repository.RoomBookRepository
import com.justread.core.data.repository.RoomCollectionRepository
import com.justread.core.data.repository.RoomLibrarySearchRepository
import com.justread.core.data.repository.RoomTagRepository
import com.justread.core.data.repository.TagRepository
import com.justread.core.database.JustReadDatabase

/** Manual dependency container for Phase 2 core repositories, FTS search, and background indexing. */
class AppContainer(context: Context) {

  private val appContext = context.applicationContext

  val database: JustReadDatabase = JustReadDatabase.create(appContext)

  val documentSourceResolver: DocumentSourceResolver = AndroidDocumentSourceResolver(appContext)

  val throttleController: IndexingThrottleController = DefaultIndexingThrottleController()

  val indexingScheduler: LibraryIndexingScheduler = WorkManagerIndexingScheduler(appContext)

  val indexingCoordinator: PdfIndexingCoordinator =
    PdfIndexingCoordinator(
      bookDao = database.bookDao(),
      searchDao = database.searchDao(),
      documentSourceResolver = documentSourceResolver,
      pdfTextExtractor = PdfBoxTextExtractor(appContext, documentSourceResolver),
      throttleController = throttleController,
    )

  private val legacyMigrator: LegacyJsonLibraryMigrator =
    LegacyJsonLibraryMigrator(
      filesDir = appContext.filesDir,
      migrationStateDao = database.migrationStateDao(),
      tagDao = database.tagDao(),
    )

  val bookRepository: BookRepository =
    RoomBookRepository(
      bookDao = database.bookDao(),
      collectionDao = database.collectionDao(),
      tagDao = database.tagDao(),
      searchDao = database.searchDao(),
      documentSourceResolver = documentSourceResolver,
      migrator = legacyMigrator,
      indexingScheduler = indexingScheduler,
    )

  val collectionRepository: CollectionRepository =
    RoomCollectionRepository(
      collectionDao = database.collectionDao(),
      bookDao = database.bookDao(),
      searchDao = database.searchDao(),
    )

  val tagRepository: TagRepository =
    RoomTagRepository(
      tagDao = database.tagDao(),
      bookDao = database.bookDao(),
      searchDao = database.searchDao(),
    )

  val searchRepository: LibrarySearchRepository =
    RoomLibrarySearchRepository(
      searchDao = database.searchDao(),
      bookDao = database.bookDao(),
    )
}
