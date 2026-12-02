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
      UNIQUE_INDEXING_QUEUE,
      ExistingWorkPolicy.APPEND_OR_REPLACE,
      request,
    )
  }

  override fun enqueuePendingBooks() {
    val request =
      OneTimeWorkRequestBuilder<PdfIndexingWorker>()
        .addTag(TAG_PENDING_SWEEP)
        .build()

    workManager.enqueueUniqueWork(
      UNIQUE_INDEXING_QUEUE,
      ExistingWorkPolicy.APPEND_OR_REPLACE,
      request,
    )
  }

  override fun cancelBookIndexing(bookId: String) {
    workManager.cancelAllWorkByTag(bookTag(bookId))
  }

  companion object {
    const val UNIQUE_INDEXING_QUEUE = "justread_pdf_indexing"
    const val TAG_PENDING_SWEEP = "justread_pending_indexing"

    fun bookTag(bookId: String): String = "justread_tag_$bookId"
  }
}
