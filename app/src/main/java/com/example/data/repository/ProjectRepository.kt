package com.example.data.repository

import android.net.Uri
import com.example.data.local.ProjectDao
import com.example.data.local.ProjectEntity
import com.example.data.saf.MediaFileInfo
import com.example.data.saf.SafFileManager
import com.example.data.saf.SubtitleFileRaw
import com.example.subtitle.editor.SubtitleFormatConverter
import com.example.subtitle.model.SubtitleDocument
import com.example.subtitle.model.SubtitleFormat
import com.example.subtitle.parser.FormatDetectionResult
import com.example.subtitle.parser.ParseOutcome
import com.example.subtitle.parser.SubtitleCodecRegistry
import com.example.subtitle.parser.SubtitleFormatDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

data class ValidatedSubtitleSummary(
  val uri: Uri,
  val fileName: String,
  val sizeBytes: Long,
  val format: SubtitleFormat,
  val document: SubtitleDocument,
)

sealed interface SubtitleInspectionResult {
  data class Ready(val summary: ValidatedSubtitleSummary) : SubtitleInspectionResult

  data class NeedsFormatConfirmation(
    val rawFile: SubtitleFileRaw,
    val detectedFormat: SubtitleFormat,
    val candidateFormats: List<SubtitleFormat>,
    val detection: FormatDetectionResult,
    val message: String,
  ) : SubtitleInspectionResult

  data class NeedsMicroDvdFps(
    val rawFile: SubtitleFileRaw,
    val partialDocument: SubtitleDocument,
    val message: String,
  ) : SubtitleInspectionResult

  data class UnsupportedVobSub(val message: String) : SubtitleInspectionResult

  data class Error(val message: String) : SubtitleInspectionResult
}

data class LoadedProjectSession(
  val project: ProjectEntity,
  val document: SubtitleDocument,
  val isMediaAccessible: Boolean,
  val isSubtitleSourceAccessible: Boolean = true,
)

class ProjectRepository(
  private val projectDao: ProjectDao,
  private val safFileManager: SafFileManager,
) {
  val allProjects: Flow<List<ProjectEntity>> = projectDao.observeAllProjects()
  val latestProject: Flow<ProjectEntity?> = projectDao.observeLatestProject()

  suspend fun inspectMedia(uri: Uri): Result<MediaFileInfo> = safFileManager.inspectMediaUri(uri)

  suspend fun inspectSubtitleFile(
    uri: Uri,
    confirmedFormat: SubtitleFormat? = null,
    microDvdFps: Double? = null,
  ): SubtitleInspectionResult {
    val rawResult = safFileManager.readSubtitleFile(uri)
    val raw = rawResult.getOrElse {
      return SubtitleInspectionResult.Error(it.message ?: "Gagal membaca file subtitle.")
    }

    return withContext(Dispatchers.Default) {
      evaluateRawSubtitle(raw, confirmedFormat, microDvdFps)
    }
  }

  fun evaluateRawSubtitle(
    raw: SubtitleFileRaw,
    confirmedFormat: SubtitleFormat? = null,
    microDvdFps: Double? = null,
  ): SubtitleInspectionResult {
    return when (
      val outcome =
        SubtitleCodecRegistry.parseWithDetection(
          fileName = raw.fileName,
          bytes = raw.bytes,
          confirmedFormat = confirmedFormat,
          microDvdFps = microDvdFps,
        )
    ) {
      is ParseOutcome.Success ->
        SubtitleInspectionResult.Ready(
          ValidatedSubtitleSummary(
            uri = raw.uri,
            fileName = raw.fileName,
            sizeBytes = raw.sizeBytes,
            format = outcome.document.format,
            document = outcome.document,
          )
        )

      is ParseOutcome.RequiresFormatConfirmation ->
        SubtitleInspectionResult.NeedsFormatConfirmation(
          rawFile = raw,
          detectedFormat = outcome.detectedFormat,
          candidateFormats = outcome.candidateFormats,
          detection = outcome.detection,
          message = outcome.message,
        )

      is ParseOutcome.RequiresMicroDvdFps ->
        SubtitleInspectionResult.NeedsMicroDvdFps(
          rawFile = raw,
          partialDocument = outcome.partialDocument,
          message = outcome.message,
        )

      is ParseOutcome.UnsupportedFormat ->
        SubtitleInspectionResult.UnsupportedVobSub(outcome.message)

      is ParseOutcome.Failure ->
        SubtitleInspectionResult.Error(outcome.message)
    }
  }

  suspend fun inspectAndParseSubtitle(uri: Uri): Result<ValidatedSubtitleSummary> {
    return when (val res = inspectSubtitleFile(uri)) {
      is SubtitleInspectionResult.Ready -> Result.success(res.summary)
      is SubtitleInspectionResult.NeedsFormatConfirmation ->
        Result.failure(IllegalArgumentException(res.message))
      is SubtitleInspectionResult.NeedsMicroDvdFps ->
        Result.failure(IllegalArgumentException(res.message))
      is SubtitleInspectionResult.UnsupportedVobSub ->
        Result.failure(IllegalArgumentException(res.message))
      is SubtitleInspectionResult.Error ->
        Result.failure(IllegalArgumentException(res.message))
    }
  }

  suspend fun createAndSaveProject(
    projectName: String,
    media: MediaFileInfo,
    subtitle: ValidatedSubtitleSummary,
  ): Result<ProjectEntity> {
    val writer =
      SubtitleCodecRegistry.writerFor(subtitle.format)
        ?: return Result.failure(
          IllegalStateException("Writer tidak tersedia untuk ${subtitle.format.displayName}.")
        )

    val serialized = withContext(Dispatchers.Default) { writer.write(subtitle.document) }
    val workingPath =
      safFileManager.createWorkingCopyPath(
        uniqueKey = System.currentTimeMillis().toString(),
        extension = subtitle.format.extension,
      )
    safFileManager
      .saveWorkingCopy(
        workingCopyPath = workingPath,
        content = serialized,
        includeUtf8Bom = subtitle.document.hasUtf8Bom,
      )
      .getOrElse { return Result.failure(it) }

    val entity =
      ProjectEntity(
        projectName = projectName.ifBlank { subtitle.fileName.substringBeforeLast('.') },
        mediaUri = media.uri.toString(),
        mediaFileName = media.fileName,
        mediaMimeType = media.mimeType,
        mediaSizeBytes = media.sizeBytes,
        mediaDurationMs = media.durationMs,
        isVideo = media.isVideo,
        subtitleUri = subtitle.uri.toString(),
        subtitleFileName = subtitle.fileName,
        subtitleFormat = subtitle.format.name,
        subtitleSizeBytes = subtitle.sizeBytes,
        cueCount = subtitle.document.cues.size,
        warningCount = subtitle.document.totalIssueCount,
        workingCopyPath = workingPath,
        microDvdFps = subtitle.document.microDvdFps,
        lastEditedAt = System.currentTimeMillis(),
        lastWorkStatus = "Siap diedit (${subtitle.document.cues.size} baris)",
      )
    val insertedId = projectDao.insertProject(entity)
    return Result.success(entity.copy(id = insertedId))
  }

  suspend fun loadProjectSession(projectId: Long): Result<LoadedProjectSession> {
    val project =
      projectDao.getProjectById(projectId)
        ?: return Result.failure(IllegalStateException("Proyek tidak ditemukan di riwayat."))

    val format =
      SubtitleFormat.fromNameOrNull(project.subtitleFormat)
        ?: return Result.failure(IllegalStateException("Format subtitle proyek tidak valid."))

    val parser =
      SubtitleCodecRegistry.parserFor(format, project.microDvdFps)
        ?: return Result.failure(
          IllegalStateException("Parser tidak tersedia untuk ${format.displayName}.")
        )

    // Prioritaskan salinan kerja internal; jika hilang, baca ulang dari URI sumber asli tanpa mengubah aslinya
    val workingContent =
      safFileManager.readWorkingCopy(project.workingCopyPath).getOrElse {
        val fallbackUri = Uri.parse(project.subtitleUri)
        val raw =
          safFileManager.readSubtitleFile(fallbackUri).getOrElse {
            return Result.failure(
              IllegalStateException(
                "Salinan kerja dan file sumber subtitle tidak dapat diakses. Izin mungkin telah dicabut."
              )
            )
          }
        val decoded =
          withContext(Dispatchers.Default) {
            SubtitleFormatDetector.decodeUtf8PreservingBomInfo(raw.bytes)
          }
        safFileManager.saveWorkingCopy(
          workingCopyPath = project.workingCopyPath,
          content = decoded.text,
          includeUtf8Bom = decoded.hasUtf8Bom,
        )
        decoded.text
      }

    val document = withContext(Dispatchers.Default) { parser.parse(workingContent) }
    val mediaAccessible = safFileManager.canReadUri(Uri.parse(project.mediaUri))
    val subtitleSourceAccessible = safFileManager.canReadUri(Uri.parse(project.subtitleUri))

    return Result.success(
      LoadedProjectSession(
        project = project,
        document = document,
        isMediaAccessible = mediaAccessible,
        isSubtitleSourceAccessible = subtitleSourceAccessible,
      )
    )
  }

  suspend fun saveWorkingCopy(
    project: ProjectEntity,
    document: SubtitleDocument,
    syncHistoryJson: String = project.syncHistoryJson,
    repairHistoryJson: String = project.repairHistoryJson,
    lastWorkStatus: String = project.lastWorkStatus,
  ): Result<ProjectEntity> {
    val writer =
      SubtitleCodecRegistry.writerFor(document.format)
        ?: return Result.failure(IllegalStateException("Writer format tidak tersedia."))
    val content = withContext(Dispatchers.Default) { writer.write(document) }
    safFileManager
      .saveWorkingCopy(
        workingCopyPath = project.workingCopyPath,
        content = content,
        includeUtf8Bom = document.hasUtf8Bom,
      )
      .getOrElse { return Result.failure(it) }

    val updated =
      project.copy(
        cueCount = document.cues.size,
        warningCount = document.totalIssueCount,
        microDvdFps = document.microDvdFps ?: project.microDvdFps,
        lastEditedAt = System.currentTimeMillis(),
        syncHistoryJson = syncHistoryJson,
        repairHistoryJson = repairHistoryJson,
        lastWorkStatus = lastWorkStatus,
      )
    projectDao.updateProject(updated)
    return Result.success(updated)
  }

  suspend fun relinkMediaUri(project: ProjectEntity, newMediaUri: Uri): Result<ProjectEntity> {
    val info = inspectMedia(newMediaUri).getOrElse { return Result.failure(it) }
    val updated =
      project.copy(
        mediaUri = info.uri.toString(),
        mediaFileName = info.fileName,
        mediaMimeType = info.mimeType,
        mediaSizeBytes = info.sizeBytes,
        mediaDurationMs = info.durationMs,
        isVideo = info.isVideo,
        lastEditedAt = System.currentTimeMillis(),
      )
    projectDao.updateProject(updated)
    return Result.success(updated)
  }

  suspend fun relinkSubtitleSourceUri(
    project: ProjectEntity,
    newSubtitleUri: Uri,
  ): Result<ProjectEntity> {
    val raw = safFileManager.readSubtitleFile(newSubtitleUri).getOrElse { return Result.failure(it) }
    val updated =
      project.copy(
        subtitleUri = raw.uri.toString(),
        subtitleFileName = raw.fileName,
        subtitleSizeBytes = raw.sizeBytes,
        lastEditedAt = System.currentTimeMillis(),
      )
    projectDao.updateProject(updated)
    return Result.success(updated)
  }

  suspend fun renameProject(project: ProjectEntity, newName: String): Result<ProjectEntity> {
    val clean = newName.trim()
    if (clean.isEmpty()) return Result.failure(IllegalArgumentException("Nama proyek tidak boleh kosong."))
    val updated = project.copy(projectName = clean, lastEditedAt = System.currentTimeMillis())
    projectDao.updateProject(updated)
    return Result.success(updated)
  }

  suspend fun checkExportDestinationExists(uri: Uri): Boolean =
    safFileManager.isDestinationNonEmpty(uri)

  suspend fun exportDocumentToUri(
    project: ProjectEntity,
    document: SubtitleDocument,
    destinationUri: Uri,
    targetFormat: SubtitleFormat = document.format,
    targetMicroDvdFps: Double? = document.microDvdFps,
  ): Result<ProjectEntity> {
    val (docToExport, content) =
      withContext(Dispatchers.Default) {
        val converted =
          SubtitleFormatConverter.convert(
            source = document,
            targetFormat = targetFormat,
            targetMicroDvdFps = targetMicroDvdFps,
          ).getOrElse { return@withContext null to it.message }
        val writer =
          SubtitleCodecRegistry.writerFor(converted.format)
            ?: return@withContext null to "Writer format tidak tersedia."
        converted to writer.write(converted)
      }
    if (docToExport == null) {
      return Result.failure(IllegalStateException(content ?: "Gagal mengonversi format."))
    }
    safFileManager
      .writeExportToUri(destinationUri, content!!, includeUtf8Bom = docToExport.hasUtf8Bom)
      .getOrElse { return Result.failure(it) }

    val updated =
      project.copy(
        lastExportUri = destinationUri.toString(),
        microDvdFps = document.microDvdFps ?: project.microDvdFps,
        lastEditedAt = System.currentTimeMillis(),
        lastWorkStatus = "Diekspor (${docToExport.format.name})",
      )
    projectDao.updateProject(updated)
    return Result.success(updated)
  }

  suspend fun deleteProject(project: ProjectEntity) {
    safFileManager.deleteWorkingCopy(project.workingCopyPath)
    projectDao.deleteProjectById(project.id)
  }
}
