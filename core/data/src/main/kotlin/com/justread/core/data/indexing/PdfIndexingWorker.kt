package com.justread.core.data.indexing

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException

/** Implemented by the host Application to supply [PdfIndexingCoordinator] to WorkManager. */
interface IndexingCoordinatorProvider {
  fun provideIndexingCoordinator(): PdfIndexingCoordinator
}

/**
 * WorkManager background worker executing resumable, low-RAM PDF indexing across app restarts.
 */
class PdfIndexingWorker(
  appContext: Context,
  workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

  override suspend fun doWork(): Result {
    val provider = applicationContext as? IndexingCoordinatorProvider ?: return Result.success()
    val coordinator = provider.provideIndexingCoordinator()
    return try {
      val bookId = inputData.getString(KEY_BOOK_ID)?.takeIf { it.isNotBlank() }
      if (bookId != null) {
        coordinator.indexBook(bookId)
      } else {
        coordinator.indexPendingBooks()
      }
      Result.success()
    } catch (cancel: CancellationException) {
      throw cancel
    } catch (_: Throwable) {
      Result.retry()
    }
  }

  companion object {
    const val KEY_BOOK_ID = "book_id"
  }
}
