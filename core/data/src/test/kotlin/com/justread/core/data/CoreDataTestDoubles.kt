package com.justread.core.data

import android.content.Context
import com.justread.core.data.file.DocumentSourceResolver
import com.justread.core.data.repository.LibraryIndexingScheduler
import com.justread.core.database.JustReadDatabase
import com.justread.core.model.FileAvailabilityStatus
import java.io.ByteArrayInputStream
import java.io.FileNotFoundException
import java.io.InputStream
import android.os.ParcelFileDescriptor

internal object CoreDataTestDb {
  fun openInMemory(context: Context): JustReadDatabase =
    JustReadDatabase.createInMemory(context = context, useBundledDriver = true)
}

internal class FakeDocumentSourceResolver(
  val availableUris: MutableSet<String> = mutableSetOf(),
  val pageCounts: MutableMap<String, Int> = mutableMapOf(),
) : DocumentSourceResolver {

  val deletedFiles = mutableListOf<String>()

  override suspend fun probeAvailability(fileUri: String): FileAvailabilityStatus =
    if (fileUri in availableUris) FileAvailabilityStatus.AVAILABLE else FileAvailabilityStatus.UNAVAILABLE

  override suspend fun openInputStream(fileUri: String): InputStream {
    if (fileUri !in availableUris) throw FileNotFoundException(fileUri)
    return ByteArrayInputStream("%PDF-1.4".toByteArray())
  }

  override suspend fun openFileDescriptor(fileUri: String): ParcelFileDescriptor {
    throw UnsupportedOperationException("Not used in JVM unit tests")
  }

  override suspend fun countPagesOrZero(fileUri: String): Int = pageCounts[fileUri] ?: 0

  override suspend fun deleteAppManagedCopyIfApplicable(fileUri: String) {
    if (!fileUri.startsWith("content://") && !fileUri.startsWith("asset:///")) {
      deletedFiles.add(fileUri)
    }
  }
}

internal class RecordingIndexingScheduler : LibraryIndexingScheduler {
  val enqueuedBooks = mutableListOf<String>()
  var pendingSweepCalls = 0
  val cancelledBooks = mutableListOf<String>()

  override fun enqueueBookIndexing(bookId: String) {
    enqueuedBooks.add(bookId)
  }

  override fun enqueuePendingBooks() {
    pendingSweepCalls++
  }

  override fun cancelBookIndexing(bookId: String) {
    cancelledBooks.add(bookId)
  }
}
