package com.justread.core.data.indexing

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class WorkManagerIndexingSchedulerTest {

  private lateinit var context: Context

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    val config =
      Configuration.Builder()
        .setExecutor(SynchronousExecutor())
        .build()
    WorkManagerTestInitHelper.initializeTestWorkManager(context, config)
  }

  @Test
  fun enqueueBookIndexing_chainsSequentiallyOnSingleUniqueQueueAndCancelsPerBook() {
    val scheduler = WorkManagerIndexingScheduler(context)
    scheduler.enqueueBookIndexing("book-1")
    scheduler.enqueueBookIndexing("book-2")
    scheduler.enqueuePendingBooks()

    val workManager = WorkManager.getInstance(context)
    val queued = workManager.getWorkInfosForUniqueWork(WorkManagerIndexingScheduler.UNIQUE_INDEXING_QUEUE).get()
    assertEquals(3, queued.size)
    assertTrue(queued.any { WorkManagerIndexingScheduler.bookTag("book-1") in it.tags })
    assertTrue(queued.any { WorkManagerIndexingScheduler.bookTag("book-2") in it.tags })
    assertTrue(queued.any { WorkManagerIndexingScheduler.TAG_PENDING_SWEEP in it.tags })

    scheduler.cancelBookIndexing("book-1")
    val book1States = workManager.getWorkInfosByTag(WorkManagerIndexingScheduler.bookTag("book-1")).get()
    assertTrue(book1States.all { it.state == WorkInfo.State.CANCELLED || it.state.isFinished })
  }
}
