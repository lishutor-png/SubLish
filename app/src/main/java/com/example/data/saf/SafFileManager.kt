package com.example.data.saf

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class MediaFileInfo(
  val uri: Uri,
  val fileName: String,
  val mimeType: String,
  val sizeBytes: Long,
  val durationMs: Long,
  val isVideo: Boolean,
)

data class SubtitleFileRaw(
  val uri: Uri,
  val fileName: String,
  val sizeBytes: Long,
  val bytes: ByteArray,
)

class SafFileManager(private val context: Context) {
  companion object {
    private const val MAX_SUBTITLE_BYTES = 10 * 1024 * 1024 // 10 MB batas aman teks subtitle
    private const val WORKING_DIR_NAME = "working_copies"
  }

  fun takePersistableReadPermission(uri: Uri) {
    runCatching {
      context.contentResolver.takePersistableUriPermission(
        uri,
        Intent.FLAG_GRANT_READ_URI_PERMISSION,
      )
    }
  }

  fun canReadUri(uri: Uri): Boolean {
    return runCatching {
      context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
    }.getOrElse {
      runCatching { context.contentResolver.openInputStream(uri)?.use { true } ?: false }
        .getOrDefault(false)
    }
  }

  suspend fun inspectMediaUri(uri: Uri): Result<MediaFileInfo> =
    withContext(Dispatchers.IO) {
      runCatching {
        takePersistableReadPermission(uri)
        val (name, size) = queryDisplayNameAndSize(uri)
        val mimeType = context.contentResolver.getType(uri) ?: guessMimeFromName(name)
        val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
        val isVideo =
          mimeType.startsWith("video/") ||
            ext in setOf("mp4", "mkv", "webm", "avi", "mov", "3gp", "m4v")
        val isAudio =
          mimeType.startsWith("audio/") ||
            ext in setOf("mp3", "wav", "m4a", "aac", "ogg", "flac", "opus")

        if (!isVideo && !isAudio) {
          error("File yang dipilih bukan file video atau audio yang didukung ($name).")
        }

        if (!canReadUri(uri)) {
          error("Izin akses file media ditolak atau file tidak ditemukan.")
        }

        val durationMs = extractDurationMs(uri)
        MediaFileInfo(
          uri = uri,
          fileName = name,
          mimeType = mimeType,
          sizeBytes = size,
          durationMs = durationMs,
          isVideo = isVideo,
        )
      }
    }

  suspend fun readSubtitleFile(uri: Uri): Result<SubtitleFileRaw> =
    withContext(Dispatchers.IO) {
      runCatching {
        takePersistableReadPermission(uri)
        val (name, reportedSize) = queryDisplayNameAndSize(uri)
        if (reportedSize > MAX_SUBTITLE_BYTES) {
          error("Ukuran file terlalu besar untuk file subtitle (>10 MB).")
        }

        val input =
          context.contentResolver.openInputStream(uri)
            ?: error("Tidak dapat membuka file subtitle. Periksa izin akses file.")

        val bytes =
          input.use { stream ->
            val buffer = ByteArray(8192)
            val output = ByteArrayOutputStream()
            var total = 0
            while (true) {
              val read = stream.read(buffer)
              if (read == -1) break
              total += read
              if (total > MAX_SUBTITLE_BYTES) {
                error("File subtitle melebihi batas aman 10 MB.")
              }
              output.write(buffer, 0, read)
            }
            output.toByteArray()
          }

        SubtitleFileRaw(
          uri = uri,
          fileName = name,
          sizeBytes = if (reportedSize > 0L) reportedSize else bytes.size.toLong(),
          bytes = bytes,
        )
      }
    }

  suspend fun saveWorkingCopy(
    workingCopyPath: String,
    content: String,
    includeUtf8Bom: Boolean = false,
  ): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val file = File(workingCopyPath)
        file.parentFile?.mkdirs()
        val tmpFile = File(file.parentFile, "${file.name}.tmp")
        try {
          tmpFile.outputStream().use { stream ->
            if (includeUtf8Bom) {
              stream.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
            }
            stream.write(content.toByteArray(Charsets.UTF_8))
            stream.flush()
          }
          if (!tmpFile.renameTo(file)) {
            tmpFile.copyTo(file, overwrite = true)
            tmpFile.delete()
          }
        } catch (t: Throwable) {
          tmpFile.delete()
          throw t
        }
      }
    }

  suspend fun readWorkingCopy(workingCopyPath: String): Result<String> =
    withContext(Dispatchers.IO) {
      runCatching {
        val file = File(workingCopyPath)
        if (!file.exists()) {
          error("Salinan kerja proyek tidak ditemukan.")
        }
        file.readText(Charsets.UTF_8)
      }
    }

  fun createWorkingCopyPath(uniqueKey: String, extension: String): String {
    val dir = File(context.filesDir, WORKING_DIR_NAME).apply { mkdirs() }
    val safeExt = extension.ifBlank { "txt" }
    return File(dir, "work_${uniqueKey}.$safeExt").absolutePath
  }

  suspend fun deleteWorkingCopy(workingCopyPath: String) =
    withContext(Dispatchers.IO) {
      runCatching { File(workingCopyPath).delete() }
    }

  suspend fun isDestinationNonEmpty(uri: Uri): Boolean =
    withContext(Dispatchers.IO) {
      val (_, size) = queryDisplayNameAndSize(uri)
      if (size > 0L) return@withContext true
      runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
          stream.read() != -1
        } ?: false
      }.getOrDefault(false)
    }

  suspend fun writeExportToUri(
    uri: Uri,
    content: String,
    includeUtf8Bom: Boolean = false,
  ): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val out =
          runCatching { context.contentResolver.openOutputStream(uri, "wt") }.getOrNull()
            ?: context.contentResolver.openOutputStream(uri, "w")
            ?: error("Tidak dapat membuka lokasi tujuan untuk menulis file.")

        out.use { stream ->
          if (includeUtf8Bom) {
            stream.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
          }
          stream.write(content.toByteArray(Charsets.UTF_8))
          stream.flush()
        }
      }
    }

  suspend fun listFileNamesInTree(treeUri: Uri): Map<String, Uri> =
    withContext(Dispatchers.IO) {
      val result = linkedMapOf<String, Uri>()
      runCatching {
        val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
        context.contentResolver
          .query(
            childrenUri,
            arrayOf(
              DocumentsContract.Document.COLUMN_DOCUMENT_ID,
              DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            ),
            null,
            null,
            null,
          )
          ?.use { cursor ->
            val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            while (cursor.moveToNext()) {
              val docId = if (idIdx >= 0) cursor.getString(idIdx) else null
              val displayName = if (nameIdx >= 0) cursor.getString(nameIdx) else null
              if (!docId.isNullOrBlank() && !displayName.isNullOrBlank()) {
                result[displayName] = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
              }
            }
          }
      }
      result
    }

  suspend fun writeDocumentToTree(
    treeUri: Uri,
    fileName: String,
    mimeType: String,
    content: String,
    includeUtf8Bom: Boolean = false,
    overwriteExisting: Boolean = false,
    existingFiles: Map<String, Uri>? = null,
  ): Result<String> =
    withContext(Dispatchers.IO) {
      runCatching {
        val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
        val knownFiles = existingFiles ?: listFileNamesInTree(treeUri)

        val existingUri = knownFiles[fileName]
        var createdNewFile = false
        val (finalName, targetUri) =
          if (existingUri != null && overwriteExisting) {
            fileName to existingUri
          } else {
            val safeName =
              if (existingUri == null) fileName
              else deduplicateFileName(fileName, knownFiles.keys)
            val created =
              DocumentsContract.createDocument(
                context.contentResolver,
                parentDocUri,
                mimeType,
                safeName,
              ) ?: error("Gagal membuat file '$safeName' pada folder tujuan.")
            createdNewFile = true
            safeName to created
          }

        try {
          writeExportToUri(targetUri, content, includeUtf8Bom).getOrThrow()
          finalName
        } catch (t: Throwable) {
          if (createdNewFile) {
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, targetUri) }
          }
          throw t
        }
      }
    }

  private fun deduplicateFileName(fileName: String, existing: Set<String>): String {
    val dotIdx = fileName.lastIndexOf('.')
    val base = if (dotIdx > 0) fileName.substring(0, dotIdx) else fileName
    val ext = if (dotIdx > 0) fileName.substring(dotIdx) else ""
    var counter = 1
    while (true) {
      val candidate = "${base}_$counter$ext"
      if (!existing.contains(candidate)) return candidate
      counter++
    }
  }

  fun queryDisplayNameAndSize(uri: Uri): Pair<String, Long> {
    var name = uri.lastPathSegment?.substringAfterLast('/') ?: "file_tanpa_nama"
    var size = -1L
    runCatching {
      context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
          val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
          val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
          if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
            name = cursor.getString(nameIdx)
          }
          if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
            size = cursor.getLong(sizeIdx)
          }
        }
      }
    }
    return name to size
  }

  private fun extractDurationMs(uri: Uri): Long {
    val retriever = MediaMetadataRetriever()
    return try {
      retriever.setDataSource(context, uri)
      val raw = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
      raw?.toLongOrNull() ?: 0L
    } catch (_: Exception) {
      0L
    } finally {
      runCatching { retriever.release() }
    }
  }

  private fun guessMimeFromName(name: String): String {
    return when (name.substringAfterLast('.', "").lowercase(Locale.US)) {
      "mp4", "m4v" -> "video/mp4"
      "mkv" -> "video/x-matroska"
      "webm" -> "video/webm"
      "mp3" -> "audio/mpeg"
      "wav" -> "audio/wav"
      "m4a" -> "audio/mp4"
      "aac" -> "audio/aac"
      "ogg" -> "audio/ogg"
      "flac" -> "audio/flac"
      else -> "application/octet-stream"
    }
  }
}

fun formatFileSizeReadable(bytes: Long): String {
  if (bytes < 0L) return "Ukuran tidak diketahui"
  if (bytes < 1024L) return "$bytes B"
  val kb = bytes / 1024.0
  if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
  val mb = kb / 1024.0
  if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
  val gb = mb / 1024.0
  return String.format(Locale.US, "%.2f GB", gb)
}
