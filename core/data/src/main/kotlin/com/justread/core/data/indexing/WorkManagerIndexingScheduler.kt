package com.justread.core.data.indexing

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.justread.core.data.repository.LibraryIndexingScheduler

class WorkManagerIndexingScheduler(
  context: Context,
) : LibraryIndexingScheduler {

  private val workManager = WorkManager.getInstance(context.applicationContext)

  override fun enqueueBookIndexing(bookId: String) {
    val request =
      OneTimeWorkRequestBuilder<PdfIndexingWorker>()
        .setInputData(workDataOf(PdfIndexingWorker.KEY_BOOK_ID to bookId))
        .addTag(bookTag(bookId))
        .build()

    workManager.enqueueUniqueWork(
      bookWorkName(bookId),
      ExistingWorkPolicy.REPLACE,
      request,
    )
  }

  override fun enqueuePendingBooks() {
    val request =
      OneTimeWorkRequestBuilder<PdfIndexingWorker>()
        .addTag(TAG_PENDING_SWEEP)
        .build()

    workManager.enqueueUniqueWork(
      PENDING_SWEEP_WORK_NAME,
      ExistingWorkPolicy.KEEP,
      request,
    )
  }

  override fun cancelBookIndexing(bookId: String) {
    workManager.cancelUniqueWork(bookWorkName(bookId))
    workManager.cancelAllWorkByTag(bookTag(bookId))
  }

  companion object {
    private const val PENDING_SWEEP_WORK_NAME = "justread_pending_indexing_sweep"
    private const val TAG_PENDING_SWEEP = "justread_pending_indexing"

    private fun bookWorkName(bookId: String): String = "justread_index_$bookId"

    private fun bookTag(bookId: String): String = "justread_tag_$bookId"
  }
}
