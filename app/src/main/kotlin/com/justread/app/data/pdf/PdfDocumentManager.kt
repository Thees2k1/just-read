package com.justread.app.data.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.justread.core.data.file.AndroidDocumentSourceResolver
import com.justread.core.data.file.DocumentSourceResolver
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Thread-safe wrapper around Android's [PdfRenderer].
 *
 * Android's [PdfRenderer] allows only a single [PdfRenderer.Page] open at a time;
 * [renderMutex] serializes all open/render/close operations.
 */
class PdfDocumentManager(
  private val documentSourceResolver: DocumentSourceResolver,
) {

  constructor(context: Context) : this(AndroidDocumentSourceResolver(context))

  private val renderMutex = Mutex()
  private var fileDescriptor: ParcelFileDescriptor? = null
  private var renderer: PdfRenderer? = null

  /** Opens a PDF from `content://`, `asset:///...`, or a legacy `filesDir` file and returns page count. */
  suspend fun open(sourcePath: String): Int =
    withContext(Dispatchers.IO) {
      renderMutex.withLock {
        closeInternal()
        val pfd = documentSourceResolver.openFileDescriptor(sourcePath)
        try {
          val pdfRenderer = PdfRenderer(pfd)
          fileDescriptor = pfd
          renderer = pdfRenderer
          pdfRenderer.pageCount
        } catch (t: Throwable) {
          runCatching { pfd.close() }
          throw t
        }
      }
    }

  /** Renders [pageIndex] into an [ImageBitmap] scaled to [targetWidthPx] on a white page sheet. */
  suspend fun renderPage(pageIndex: Int, targetWidthPx: Int): ImageBitmap? =
    withContext(Dispatchers.IO) {
      renderMutex.withLock {
        val pdfRenderer = renderer ?: return@withLock null
        if (pageIndex < 0 || pageIndex >= pdfRenderer.pageCount) return@withLock null

        pdfRenderer.openPage(pageIndex).use { page ->
          val clampedWidth = targetWidthPx.coerceIn(MIN_RENDER_WIDTH_PX, MAX_RENDER_WIDTH_PX)
          val aspectRatio = page.height.toFloat() / page.width.coerceAtLeast(1).toFloat()
          val targetHeight = (clampedWidth * aspectRatio).roundToInt().coerceAtLeast(1)

          val bitmap = Bitmap.createBitmap(clampedWidth, targetHeight, Bitmap.Config.ARGB_8888)
          Canvas(bitmap).drawColor(Color.WHITE)
          page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
          bitmap.asImageBitmap()
        }
      }
    }

  /** Releases the active [PdfRenderer] and underlying file descriptor. */
  suspend fun close() {
    withContext(Dispatchers.IO) {
      renderMutex.withLock { closeInternal() }
    }
  }

  private fun closeInternal() {
    runCatching { renderer?.close() }
    renderer = null
    runCatching { fileDescriptor?.close() }
    fileDescriptor = null
  }

  companion object {
    const val ASSET_PREFIX = DocumentSourceResolver.ASSET_PREFIX
    private const val MIN_RENDER_WIDTH_PX = 360
    private const val MAX_RENDER_WIDTH_PX = 2048
  }
}
