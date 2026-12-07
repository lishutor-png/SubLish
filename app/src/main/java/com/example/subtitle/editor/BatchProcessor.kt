package com.example.subtitle.editor

import com.example.subtitle.model.SubtitleDocument
import com.example.subtitle.model.SubtitleFormat
import com.example.subtitle.parser.ParseOutcome
import com.example.subtitle.parser.SubtitleCodecRegistry
import com.example.subtitle.parser.SubtitleFormatDetector
import java.util.Locale

enum class BatchFileStatus(val label: String) {
  READY("Siap Diproses"),
  NEEDS_FORMAT_CONFIRMATION("Perlu Konfirmasi Format"),
  NEEDS_MICRODVD_FPS("Perlu FPS MicroDVD"),
  UNSUPPORTED_VOBSUB("VobSub Tidak Didukung"),
  READ_ERROR("Gagal Dibaca"),
  PROCESSED_OK("Berhasil Diproses"),
  PROCESSED_FAILED("Gagal Diproses"),
  EXPORTED_OK("Berhasil Diekspor"),
  EXPORTED_FAILED("Gagal Ekspor"),
}

data class BatchOperationConfig(
  val globalShiftMs: Long = 0L,
  val applyAutoRepair: Boolean = true,
  val selectedRepairTypes: Set<RepairIssueType> = DEFAULT_SAFE_REPAIRS,
  val removeEmptyLines: Boolean = false,
  val wrapMaxCharsPerLine: Int? = null,
  val maxLinesPerCue: Int? = null,
  val findQuery: String = "",
  val replaceQuery: String = "",
  val replaceIgnoreCase: Boolean = true,
  val targetExportFormat: SubtitleFormat? = null, // null = pertahankan format asal
  val targetMicroDvdFps: Double? = null,
  val exportNameSuffix: String = "_sublish",
) {
  companion object {
    val DEFAULT_SAFE_REPAIRS: Set<RepairIssueType> =
      setOf(
        RepairIssueType.INVALID_TIMESTAMP,
        RepairIssueType.NEGATIVE_TIMESTAMP,
        RepairIssueType.OUT_OF_ORDER,
        RepairIssueType.EMPTY_TEXT,
        RepairIssueType.DUPLICATE_CUE,
        RepairIssueType.OVERLAPPING_CUES,
        RepairIssueType.ENCODING_ISSUE,
        RepairIssueType.SRT_SEQUENCE_INCONSISTENT,
      )
  }
}

data class BatchItemState(
  val id: String,
  val sourceUriString: String,
  val fileName: String,
  val sizeBytes: Long,
  val status: BatchFileStatus,
  val detectedFormat: SubtitleFormat,
  val candidateFormats: List<SubtitleFormat> = emptyList(),
  val confirmedFormat: SubtitleFormat? = null,
  val microDvdFps: Double? = null,
  val document: SubtitleDocument? = null,
  val processedDocument: SubtitleDocument? = null,
  val useCustomConfig: Boolean = false,
  val customConfig: BatchOperationConfig? = null,
  val exportFileName: String = "",
  val statusDetail: String = "",
  val warnings: List<String> = emptyList(),
  val fixedIssuesCount: Int = 0,
  val replacedCount: Int = 0,
) {
  val canBeProcessed: Boolean
    get() =
      document != null &&
        status != BatchFileStatus.NEEDS_FORMAT_CONFIRMATION &&
        status != BatchFileStatus.NEEDS_MICRODVD_FPS &&
        status != BatchFileStatus.UNSUPPORTED_VOBSUB &&
        status != BatchFileStatus.READ_ERROR

  val activeDocumentForExport: SubtitleDocument?
    get() = processedDocument ?: document
}

data class BatchRunSummary(
  val totalFiles: Int,
  val processedSuccessCount: Int,
  val processedFailedCount: Int,
  val skippedUnconfirmedCount: Int,
  val exportedSuccessCount: Int = 0,
  val exportedFailedCount: Int = 0,
)

/**
 * Mesin pemrosesan banyak file subtitle secara offline dan aman memori (Phase 5).
 * Kegagalan pada satu file tidak menghentikan pemrosesan file lainnya.
 * File yang formatnya belum dikenali / membutuhkan FPS tidak pernah dipaksa diproses tanpa konfirmasi.
 */
object BatchProcessor {

  fun defaultExportFileName(
    sourceFileName: String,
    targetFormat: SubtitleFormat,
    suffix: String = "_sublish",
  ): String {
    val base = sourceFileName.substringBeforeLast('.', sourceFileName).ifBlank { "subtitle" }
    val ext = targetFormat.extension.ifBlank { "txt" }
    val cleanSuffix = suffix.trim()
    return "$base$cleanSuffix.$ext"
  }

  fun inspectBytes(
    id: String,
    sourceUriString: String,
    fileName: String,
    sizeBytes: Long,
    bytes: ByteArray,
    confirmedFormat: SubtitleFormat? = null,
    microDvdFps: Double? = null,
    defaultSuffix: String = "_sublish",
  ): BatchItemState {
    return when (
      val outcome =
        SubtitleCodecRegistry.parseWithDetection(
          fileName = fileName,
          bytes = bytes,
          confirmedFormat = confirmedFormat,
          microDvdFps = microDvdFps,
        )
    ) {
      is ParseOutcome.Success -> {
        val doc = outcome.document
        val report = SubtitleAutoRepairEngine.inspect(doc)
        BatchItemState(
          id = id,
          sourceUriString = sourceUriString,
          fileName = fileName,
          sizeBytes = sizeBytes,
          status = BatchFileStatus.READY,
          detectedFormat = doc.format,
          confirmedFormat = confirmedFormat,
          microDvdFps = doc.microDvdFps,
          document = doc,
          exportFileName = defaultExportFileName(fileName, doc.format, defaultSuffix),
          statusDetail =
            "${doc.cues.size} baris • ${report.totalIssueCount} catatan pemeriksaan",
          warnings = doc.warnings,
        )
      }

      is ParseOutcome.RequiresFormatConfirmation ->
        BatchItemState(
          id = id,
          sourceUriString = sourceUriString,
          fileName = fileName,
          sizeBytes = sizeBytes,
          status = BatchFileStatus.NEEDS_FORMAT_CONFIRMATION,
          detectedFormat = outcome.detectedFormat,
          candidateFormats =
            outcome.candidateFormats.ifEmpty {
              listOf(
                SubtitleFormat.SRT,
                SubtitleFormat.VTT,
                SubtitleFormat.LRC,
                SubtitleFormat.ASS,
                SubtitleFormat.SSA,
                SubtitleFormat.SUBVIEWER_SUB,
                SubtitleFormat.MICRODVD_SUB,
              )
            },
          exportFileName = fileName,
          statusDetail = outcome.message,
        )

      is ParseOutcome.RequiresMicroDvdFps ->
        BatchItemState(
          id = id,
          sourceUriString = sourceUriString,
          fileName = fileName,
          sizeBytes = sizeBytes,
          status = BatchFileStatus.NEEDS_MICRODVD_FPS,
          detectedFormat = SubtitleFormat.MICRODVD_SUB,
          confirmedFormat = confirmedFormat,
          exportFileName = defaultExportFileName(fileName, SubtitleFormat.MICRODVD_SUB, defaultSuffix),
          statusDetail = outcome.message,
        )

      is ParseOutcome.UnsupportedFormat ->
        BatchItemState(
          id = id,
          sourceUriString = sourceUriString,
          fileName = fileName,
          sizeBytes = sizeBytes,
          status = BatchFileStatus.UNSUPPORTED_VOBSUB,
          detectedFormat = outcome.detectedFormat,
          exportFileName = fileName,
          statusDetail = outcome.message,
        )

      is ParseOutcome.Failure -> {
        val detection = SubtitleFormatDetector.detect(fileName, bytes)
        if (confirmedFormat == null && !detection.isBinaryOrCorrupted && !detection.isVobSub && bytes.isNotEmpty()) {
          BatchItemState(
            id = id,
            sourceUriString = sourceUriString,
            fileName = fileName,
            sizeBytes = sizeBytes,
            status = BatchFileStatus.NEEDS_FORMAT_CONFIRMATION,
            detectedFormat = detection.format,
            candidateFormats =
              detection.candidateFormats.ifEmpty {
                SubtitleFormatConverter.supportedTargetFormats()
              },
            exportFileName = fileName,
            statusDetail =
              "Format belum dikenali otomatis. Konfirmasikan format file secara manual sebelum memproses.",
          )
        } else {
          BatchItemState(
            id = id,
            sourceUriString = sourceUriString,
            fileName = fileName,
            sizeBytes = sizeBytes,
            status = BatchFileStatus.READ_ERROR,
            detectedFormat = SubtitleFormat.UNKNOWN,
            exportFileName = fileName,
            statusDetail = outcome.message,
          )
        }
      }
    }
  }

  fun resolveEffectiveConfig(
    item: BatchItemState,
    applySameToAll: Boolean,
    globalConfig: BatchOperationConfig,
  ): BatchOperationConfig {
    return if (!applySameToAll && item.useCustomConfig && item.customConfig != null) {
      item.customConfig
    } else {
      globalConfig
    }
  }

  fun processSingleItem(
    item: BatchItemState,
    config: BatchOperationConfig,
  ): BatchItemState {
    // Jangan pernah memaksa memproses file yang formatnya belum dikonfirmasi / belum ber-FPS / VobSub / gagal baca
    if (!item.canBeProcessed || item.document == null) {
      val reason =
        when (item.status) {
          BatchFileStatus.NEEDS_FORMAT_CONFIRMATION ->
            "Dilewati: Konfirmasikan format file sebelum diproses."
          BatchFileStatus.NEEDS_MICRODVD_FPS ->
            "Dilewati: Tentukan FPS MicroDVD sebelum diproses."
          BatchFileStatus.UNSUPPORTED_VOBSUB ->
            "Gagal: Format bitmap VobSub belum mendukung pengeditan teks."
          else -> item.statusDetail.ifBlank { "File belum siap diproses." }
        }
      return item.copy(statusDetail = reason)
    }

    return runCatching {
      var working = item.document
      val notes = mutableListOf<String>()
      var fixedCount = 0
      var replacedCount = 0

      // 1. Global Shift
      if (config.globalShiftMs != 0L) {
        working = SubtitleOperations.applyGlobalShift(working, config.globalShiftMs, clampNegativeToZero = true)
        val sign = if (config.globalShiftMs > 0) "+${config.globalShiftMs}" else "${config.globalShiftMs}"
        notes.add("Geser $sign ms")
      }

      // 2. Auto Repair
      if (config.applyAutoRepair && config.selectedRepairTypes.isNotEmpty()) {
        val report = SubtitleAutoRepairEngine.inspect(working)
        val matchingIds =
          report.issues
            .filter { it.canAutoFix && config.selectedRepairTypes.contains(it.type) }
            .map { it.id }
            .toSet()
        if (matchingIds.isNotEmpty()) {
          val preview = SubtitleAutoRepairEngine.previewRepair(working, matchingIds)
          working = preview.repairedDocument
          fixedCount = preview.beforeAfterRows.size
          if (fixedCount > 0) notes.add("$fixedCount perbaikan")
        }
      }

      // 3. Find & Replace
      if (config.findQuery.isNotEmpty()) {
        val fr =
          SubtitleOperations.replaceAll(
            document = working,
            findQuery = config.findQuery,
            replacement = config.replaceQuery,
            ignoreCase = config.replaceIgnoreCase,
          )
        working = fr.document
        replacedCount = fr.replacedCount
        if (replacedCount > 0) notes.add("$replacedCount ganti teks")
      }

      // 4. Subtitle Tools (Hapus kosong, Wrap karakter, Maks baris)
      if (config.removeEmptyLines) {
        val emptyPreview = SubtitleToolsEngine.previewRemoveEmptyLinesAndCues(working)
        if (emptyPreview.hasChanges) {
          working = emptyPreview.updatedDocument
          notes.add("hapus kosong")
        }
      }
      val maxChars = config.wrapMaxCharsPerLine
      if (maxChars != null && maxChars >= 16) {
        val wrapPreview = SubtitleToolsEngine.previewWrapLines(working, maxChars)
        if (wrapPreview.hasChanges) {
          working = wrapPreview.updatedDocument
          notes.add("wrap $maxChars kar")
        }
      }
      val maxLines = config.maxLinesPerCue
      if (maxLines != null && maxLines >= 1) {
        val linePreview = SubtitleToolsEngine.previewEnforceMaxLines(working, maxLines)
        if (linePreview.hasChanges) {
          working = linePreview.updatedDocument
          notes.add("maks $maxLines baris")
        }
      }

      // 5. Konversi format jika diminta
      val targetFormat = config.targetExportFormat ?: working.format
      val exportWarnings =
        SubtitleFormatConverter.computeConversionAndExportWarnings(
          source = working,
          targetFormat = targetFormat,
          targetMicroDvdFps = config.targetMicroDvdFps ?: working.microDvdFps,
        )
      if (targetFormat != working.format) {
        working =
          SubtitleFormatConverter.convert(
            source = working,
            targetFormat = targetFormat,
            targetMicroDvdFps = config.targetMicroDvdFps ?: working.microDvdFps,
          ).getOrThrow()
        notes.add("konversi → ${targetFormat.name}")
      }

      val resolvedName =
        if (item.useCustomConfig && item.exportFileName.isNotBlank()) {
          ensureExtension(item.exportFileName, working.format)
        } else {
          defaultExportFileName(item.fileName, working.format, config.exportNameSuffix)
        }

      item.copy(
        status = BatchFileStatus.PROCESSED_OK,
        processedDocument = working,
        exportFileName = resolvedName,
        warnings = exportWarnings,
        fixedIssuesCount = fixedCount,
        replacedCount = replacedCount,
        statusDetail =
          if (notes.isEmpty()) "Diproses (${working.cues.size} baris, tanpa perubahan)"
          else "Berhasil: ${notes.joinToString(" • ")} (${working.cues.size} baris)",
      )
    }.getOrElse { err ->
      item.copy(
        status = BatchFileStatus.PROCESSED_FAILED,
        statusDetail = err.message ?: "Terjadi kesalahan saat memproses file.",
      )
    }
  }

  fun serializeForExport(item: BatchItemState): Result<Pair<String, Boolean>> {
    val doc =
      item.activeDocumentForExport
        ?: return Result.failure(IllegalStateException("File '${item.fileName}' belum memiliki dokumen hasil untuk diekspor."))
    val writer =
      SubtitleCodecRegistry.writerFor(doc.format)
        ?: return Result.failure(IllegalStateException("Writer tidak tersedia untuk ${doc.format.displayName}."))
    return runCatching {
      writer.write(doc) to doc.hasUtf8Bom
    }
  }

  fun summarize(items: List<BatchItemState>): BatchRunSummary {
    return BatchRunSummary(
      totalFiles = items.size,
      processedSuccessCount =
        items.count {
          it.status == BatchFileStatus.PROCESSED_OK || it.status == BatchFileStatus.EXPORTED_OK
        },
      processedFailedCount =
        items.count {
          it.status == BatchFileStatus.PROCESSED_FAILED ||
            it.status == BatchFileStatus.READ_ERROR ||
            it.status == BatchFileStatus.UNSUPPORTED_VOBSUB
        },
      skippedUnconfirmedCount =
        items.count {
          it.status == BatchFileStatus.NEEDS_FORMAT_CONFIRMATION ||
            it.status == BatchFileStatus.NEEDS_MICRODVD_FPS
        },
      exportedSuccessCount = items.count { it.status == BatchFileStatus.EXPORTED_OK },
      exportedFailedCount = items.count { it.status == BatchFileStatus.EXPORTED_FAILED },
    )
  }

  fun mimeTypeFor(format: SubtitleFormat): String =
    when (format) {
      SubtitleFormat.SRT -> "application/x-subrip"
      SubtitleFormat.VTT -> "text/vtt"
      else -> "text/plain"
    }

  private fun ensureExtension(name: String, format: SubtitleFormat): String {
    val ext = format.extension.ifBlank { return name }
    val trimmed = name.trim()
    val currentExt = trimmed.substringAfterLast('.', "").lowercase(Locale.US)
    return if (currentExt == ext) trimmed
    else if (trimmed.contains('.')) "${trimmed.substringBeforeLast('.')}.$ext"
    else "$trimmed.$ext"
  }
}
