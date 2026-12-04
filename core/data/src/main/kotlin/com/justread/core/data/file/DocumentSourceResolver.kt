package com.justread.core.data.file

import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.justread.core.model.FileAvailabilityStatus
import java.io.File
import java.io.FileNotFoundException
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Resolves local PDF sources across persistent SAF `content://` URIs,
 * bundled `asset:///` samples, and legacy Phase 1 `filesDir` filenames.
 */
interface DocumentSourceResolver {
  suspend fun probeAvailability(fileUri: String): FileAvailabilityStatus

  suspend fun openInputStream(fileUri: String): InputStream

  suspend fun openFileDescriptor(fileUri: String): ParcelFileDescriptor

  suspend fun countPagesOrZero(fileUri: String): Int

  suspend fun deleteAppManagedCopyIfApplicable(fileUri: String)

  companion object {
    const val ASSET_PREFIX = "asset:///"
    const val CONTENT_PREFIX = "content://"
  }
}

class AndroidDocumentSourceResolver(
  private val context: Context,
  private val filesDir: File = context.filesDir,
) : DocumentSourceResolver {

  private val appContext = context.applicationContext

  override suspend fun probeAvailability(fileUri: String): FileAvailabilityStatus =
    withContext(Dispatchers.IO) {
      val available =
        runCatching {
          when {
            fileUri.startsWith(DocumentSourceResolver.CONTENT_PREFIX) -> {
              appContext.contentResolver.openAssetFileDescriptor(Uri.parse(fileUri), "r")?.use {
                true
              } ?: false
            }

            fileUri.startsWith(DocumentSourceResolver.ASSET_PREFIX) -> {
              ensureAssetCached(fileUri).exists()
            }

            else -> {
              val file = resolveLocalFile(fileUri)
              file.exists() && file.canRead()
            }
          }
        }.getOrDefault(false)

      if (available) FileAvailabilityStatus.AVAILABLE else FileAvailabilityStatus.UNAVAILABLE
    }

  override suspend fun openInputStream(fileUri: String): InputStream =
    withContext(Dispatchers.IO) {
      when {
        fileUri.startsWith(DocumentSourceResolver.CONTENT_PREFIX) -> {
          appContext.contentResolver.openInputStream(Uri.parse(fileUri))
            ?: throw FileNotFoundException("Unable to open content URI: $fileUri")
        }

        fileUri.startsWith(DocumentSourceResolver.ASSET_PREFIX) -> {
          ensureAssetCached(fileUri).inputStream()
        }

        else -> {
          val file = resolveLocalFile(fileUri)
          if (!file.exists()) throw FileNotFoundException("Missing local PDF: ${file.name}")
          file.inputStream()
        }
      }
    }

  override suspend fun openFileDescriptor(fileUri: String): ParcelFileDescriptor =
    withContext(Dispatchers.IO) {
      when {
        fileUri.startsWith(DocumentSourceResolver.CONTENT_PREFIX) -> {
          appContext.contentResolver.openFileDescriptor(Uri.parse(fileUri), "r")
            ?: throw FileNotFoundException("Unable to open PDF descriptor: $fileUri")
        }

        fileUri.startsWith(DocumentSourceResolver.ASSET_PREFIX) -> {
          val file = ensureAssetCached(fileUri)
          ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        }

        else -> {
          val file = resolveLocalFile(fileUri)
          if (!file.exists()) throw FileNotFoundException("Missing local PDF: ${file.name}")
          ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        }
      }
    }

  override suspend fun countPagesOrZero(fileUri: String): Int =
    withContext(Dispatchers.IO) {
      runCatching {
        openFileDescriptor(fileUri).use { pfd ->
          PdfRenderer(pfd).use { renderer -> renderer.pageCount }
        }
      }.getOrDefault(0).coerceAtLeast(0)
    }

  override suspend fun deleteAppManagedCopyIfApplicable(fileUri: String) {
    withContext(Dispatchers.IO) {
      if (
        fileUri.startsWith(DocumentSourceResolver.CONTENT_PREFIX) ||
          fileUri.startsWith(DocumentSourceResolver.ASSET_PREFIX)
      ) {
        return@withContext
      }
      val candidate = resolveLocalFile(fileUri)
      val baseCanonical = runCatching { filesDir.canonicalPath }.getOrNull() ?: return@withContext
      val targetCanonical = runCatching { candidate.canonicalPath }.getOrNull() ?: return@withContext
      if (targetCanonical.startsWith(baseCanonical) && candidate.exists()) {
        candidate.delete()
      }
    }
  }

  private fun ensureAssetCached(assetUri: String): File {
    val assetName = assetUri.removePrefix(DocumentSourceResolver.ASSET_PREFIX)
    val sanitized = assetName.replace('/', '_')
    val cached = File(filesDir, "asset_$sanitized")
    if (!cached.exists()) {
      filesDir.mkdirs()
      appContext.assets.open(assetName).use { input ->
        cached.outputStream().use { output -> input.copyTo(output) }
      }
    }
    return cached
  }

  private fun resolveLocalFile(pathOrName: String): File {
    val direct = File(pathOrName)
    return if (direct.isAbsolute) direct else File(filesDir, pathOrName)
  }
}
