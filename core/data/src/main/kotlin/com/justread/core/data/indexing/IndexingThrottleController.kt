package com.justread.core.data.indexing

import com.justread.core.data.repository.IndexingThrottleController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.yield

/**
 * Coordinates background PDF indexing so page extraction yields immediately
 * whenever the user is actively reading or scrolling in the foreground reader.
 */
class DefaultIndexingThrottleController : IndexingThrottleController {

  private val foregroundReadingActive = MutableStateFlow(false)

  override fun setForegroundReadingActive(active: Boolean) {
    foregroundReadingActive.value = active
  }

  override suspend fun awaitSafeToProcessChunk() {
    if (foregroundReadingActive.value) {
      foregroundReadingActive.first { !it }
    }
    yield()
  }
}
