package com.justread.core.data.indexing

import android.app.ActivityManager
import android.content.Context
import com.justread.core.data.file.DocumentSourceResolver
import com.justread.core.model.ChapterItem
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.FileNotFoundException
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

interface PdfExtractionSession : AutoCloseable {
  val totalPages: Int
  val tocEntries: List<ChapterItem>

  suspend fun extractPageText(pageNumber: Int): String
}

sealed interface PdfSessionResult {
  data class Opened(val session: PdfExtractionSession) : PdfSessionResult

  data object PasswordProtected : PdfSessionResult

  data object FileUnavailable : PdfSessionResult

  data class Failed(val cause: Throwable) : PdfSessionResult
}

interface PdfTextExtractor {
  suspend fun openSession(fileUri: String): PdfSessionResult
}

/**
 * Memory-bounded PDFBox-Android text and outline extractor.
 * Uses temp-file spilling (`setupTempFileOnly` on low-RAM devices, `2 MB` mixed cap otherwise)
 * and extracts one page at a time to protect ~2-3 GB RAM devices during indexing.
 */
class PdfBoxTextExtractor(
  private val context: Context,
  private val documentSourceResolver: DocumentSourceResolver,
) : PdfTextExtractor {

  private val appContext = context.applicationContext

  override suspend fun openSession(fileUri: String): PdfSessionResult =
    withContext(Dispatchers.IO) {
      val stream: InputStream =
        try {
          documentSourceResolver.openInputStream(fileUri)
        } catch (_: FileNotFoundException) {
          return@withContext PdfSessionResult.FileUnavailable
        } catch (_: SecurityException) {
          return@withContext PdfSessionResult.FileUnavailable
        } catch (t: Throwable) {
          return@withContext PdfSessionResult.Failed(t)
        }

      try {
        val memorySetting = createMemoryUsageSetting()
        val document = PDDocument.load(stream, memorySetting)
        if (document.isEncrypted) {
          runCatching {
            // Confirm whether an empty user password unlocks read access; otherwise treat as protected.
            if (!document.currentAccessPermission.canExtractContent()) {
              document.close()
              stream.close()
              return@withContext PdfSessionResult.PasswordProtected
            }
          }
        }
        val toc = extractOutlineEntries(document)
        PdfSessionResult.Opened(
          PdfBoxExtractionSession(
            document = document,
            stream = stream,
            totalPages = document.numberOfPages.coerceAtLeast(0),
            tocEntries = toc,
          ),
        )
      } catch (_: InvalidPasswordException) {
        runCatching { stream.close() }
        PdfSessionResult.PasswordProtected
      } catch (t: Throwable) {
        runCatching { stream.close() }
        PdfSessionResult.Failed(t)
      }
    }

  private fun createMemoryUsageSetting(): MemoryUsageSetting {
    val activityManager = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    val isLowRam = activityManager?.isLowRamDevice == true
    val setting =
      if (isLowRam) {
        MemoryUsageSetting.setupTempFileOnly()
      } else {
        MemoryUsageSetting.setupMixed(MIXED_MEMORY_BUDGET_BYTES)
      }
    return setting.setTempDir(appContext.cacheDir)
  }

  private fun extractOutlineEntries(document: PDDocument): List<ChapterItem> {
    val outline = document.documentCatalog?.documentOutline ?: return emptyList()
    val entries = mutableListOf<ChapterItem>()
    collectOutlineItems(outline.firstChild, document, entries, depth = 0)
    return entries
  }

  private fun collectOutlineItems(
    first: PDOutlineItem?,
    document: PDDocument,
    out: MutableList<ChapterItem>,
    depth: Int,
  ) {
    if (depth > MAX_OUTLINE_DEPTH || out.size >= MAX_OUTLINE_ITEMS) return
    var current = first
    while (current != null && out.size < MAX_OUTLINE_ITEMS) {
      val title = current.title?.trim().orEmpty()
      if (title.isNotEmpty()) {
        val page = runCatching { current.findDestinationPage(document) }.getOrNull()
        if (page != null) {
          val index = document.pages.indexOf(page)
          if (index >= 0) {
            out.add(ChapterItem(title = title, pageNumber = index + 1))
          }
        }
      }
      current.firstChild?.let { child ->
        collectOutlineItems(child, document, out, depth + 1)
      }
      current = current.nextSibling
    }
  }

  private class PdfBoxExtractionSession(
    private val document: PDDocument,
    private val stream: InputStream,
    override val totalPages: Int,
    override val tocEntries: List<ChapterItem>,
  ) : PdfExtractionSession {

    private val stripper = PDFTextStripper().apply { sortByPosition = true }

    override suspend fun extractPageText(pageNumber: Int): String =
      withContext(Dispatchers.IO) {
        if (pageNumber < 1 || pageNumber > totalPages) return@withContext ""
        stripper.startPage = pageNumber
        stripper.endPage = pageNumber
        stripper.getText(document).orEmpty()
      }

    override fun close() {
      runCatching { document.close() }
      runCatching { stream.close() }
    }
  }

  companion object {
    private const val MIXED_MEMORY_BUDGET_BYTES = 2L * 1024L * 1024L
    private const val MAX_OUTLINE_DEPTH = 6
    private const val MAX_OUTLINE_ITEMS = 500
  }
}
