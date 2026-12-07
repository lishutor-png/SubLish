package com.example.subtitle.editor

import com.example.subtitle.model.SubtitleCue
import com.example.subtitle.model.SubtitleDocument
import com.example.subtitle.model.SubtitleFormat
import com.example.subtitle.parser.SubtitlePreviewResolver
import com.example.subtitle.parser.TimestampFormatter

/**
 * Konverter antar-format subtitle SubLish (Phase 5) beserta deteksi potensi hilangnya metadata/styling.
 * Tidak pernah mengubah dokumen sumber asli (seluruh operasi bersifat immutable).
 */
object SubtitleFormatConverter {

  fun supportedTargetFormats(): List<SubtitleFormat> =
    listOf(
      SubtitleFormat.SRT,
      SubtitleFormat.VTT,
      SubtitleFormat.LRC,
      SubtitleFormat.ASS,
      SubtitleFormat.SSA,
      SubtitleFormat.SUBVIEWER_SUB,
      SubtitleFormat.MICRODVD_SUB,
    )

  fun computeConversionAndExportWarnings(
    source: SubtitleDocument,
    targetFormat: SubtitleFormat,
    targetMicroDvdFps: Double? = source.microDvdFps,
  ): List<String> {
    if (targetFormat == source.format) {
      return SubtitleAutoRepairEngine.computeExportLossWarnings(source)
    }

    val warnings = mutableListOf<String>()
    warnings.addAll(SubtitleAutoRepairEngine.computeExportLossWarnings(source))

    val leavingAssSsa =
      (source.format == SubtitleFormat.ASS || source.format == SubtitleFormat.SSA) &&
        targetFormat != SubtitleFormat.ASS &&
        targetFormat != SubtitleFormat.SSA
    if (leavingAssSsa) {
      warnings.add(
        "Konversi dari ${source.format.displayName} ke ${targetFormat.displayName} akan menghilangkan [Script Info], Styles, font, warna, posisi, efek, baris Comment, dan tag override {\\...}."
      )
    }

    if (source.format == SubtitleFormat.VTT && targetFormat != SubtitleFormat.VTT) {
      if (
        source.vttExtraBlocks.isNotEmpty() ||
          source.vttHeaderMetadataLines.isNotEmpty() ||
          source.cues.any { !it.vttSettings.isNullOrBlank() || !it.vttIdentifier.isNullOrBlank() }
      ) {
        warnings.add(
          "Konversi dari WebVTT ke ${targetFormat.displayName} akan menghilangkan blok STYLE/REGION/NOTE, metadata header, dan pengaturan posisi cue."
        )
      }
    }

    if (source.format == SubtitleFormat.LRC && targetFormat.usesIntervalTimestamps) {
      if (source.lrcMetadata.isNotEmpty()) {
        warnings.add(
          "Konversi dari LRC ke ${targetFormat.displayName} tidak membawa tag metadata LRC ([ti:], [ar:], [offset:]); waktu selesai tiap baris akan dihitung otomatis."
        )
      } else {
        warnings.add(
          "Format LRC tidak memiliki waktu selesai; waktu selesai akan dibuat otomatis berdasarkan baris berikutnya."
        )
      }
    }

    if (source.format.usesIntervalTimestamps && targetFormat == SubtitleFormat.LRC) {
      warnings.add(
        "Konversi ke LRC hanya menyimpan timestamp mulai (durasi selesai akan hilang dan teks multi-baris digabung ke satu baris)."
      )
    }

    if (
      source.format == SubtitleFormat.SUBVIEWER_SUB &&
        targetFormat != SubtitleFormat.SUBVIEWER_SUB &&
        source.subViewerHeaderLines.isNotEmpty()
    ) {
      warnings.add(
        "Header informasi SubViewer ([INFORMATION]/[COLF]) tidak terbawa ke format ${targetFormat.displayName}."
      )
    }

    if (targetFormat == SubtitleFormat.MICRODVD_SUB && (targetMicroDvdFps == null || targetMicroDvdFps <= 0.0)) {
      warnings.add(
        "Format target MicroDVD (.sub) memerlukan nilai FPS untuk menghitung nomor frame."
      )
    }

    return warnings.distinct()
  }

  fun convert(
    source: SubtitleDocument,
    targetFormat: SubtitleFormat,
    targetMicroDvdFps: Double? = source.microDvdFps,
  ): Result<SubtitleDocument> {
    if (!source.format.isEditableFormat || !targetFormat.isEditableFormat) {
      return Result.failure(
        IllegalArgumentException(
          "Konversi dari ${source.format.displayName} ke ${targetFormat.displayName} tidak didukung."
        )
      )
    }
    if (targetFormat == source.format) {
      return Result.success(source)
    }
    if (targetFormat == SubtitleFormat.MICRODVD_SUB && (targetMicroDvdFps == null || targetMicroDvdFps <= 0.0)) {
      return Result.failure(
        IllegalStateException("Tentukan FPS MicroDVD terlebih dahulu sebelum mengonversi ke format .sub MicroDVD.")
      )
    }

    val fromAss = source.format == SubtitleFormat.ASS || source.format == SubtitleFormat.SSA
    val toAss = targetFormat == SubtitleFormat.ASS || targetFormat == SubtitleFormat.SSA

    val convertedCues =
      source.cues.mapIndexed { idx, cue ->
        val plainOrAssText =
          when {
            fromAss && !toAss -> SubtitlePreviewResolver.formatTextForOverlay(source.format, cue.text)
            !fromAss && toAss -> cue.text.replace("\r\n", "\n").replace("\n", "\\N")
            else -> cue.text
          }

        val finalText =
          if (targetFormat == SubtitleFormat.LRC) {
            plainOrAssText.replace("\r\n", " ").replace("\n", " ").replace(Regex("""\s{2,}"""), " ").trim()
          } else {
            plainOrAssText
          }

        val startMs = cue.startTimeMs.coerceAtLeast(0L)
        val endMs: Long? =
          if (!targetFormat.usesIntervalTimestamps) {
            null
          } else if (cue.endTimeMs != null && cue.endTimeMs >= startMs) {
            cue.endTimeMs
          } else {
            val nextStart = source.cues.getOrNull(idx + 1)?.startTimeMs
            if (nextStart != null && nextStart > startMs + 500L) {
              nextStart - 50L
            } else {
              startMs + 3_000L
            }
          }

        val startFrame =
          if (targetFormat == SubtitleFormat.MICRODVD_SUB && targetMicroDvdFps != null) {
            TimestampFormatter.msToFrame(startMs, targetMicroDvdFps)
          } else null
        val endFrame =
          if (targetFormat == SubtitleFormat.MICRODVD_SUB && targetMicroDvdFps != null && endMs != null) {
            TimestampFormatter.msToFrame(endMs, targetMicroDvdFps).coerceAtLeast(startFrame ?: 0L)
          } else null

        SubtitleCue(
          id = cue.id,
          originalIndex = idx + 1,
          startTimeMs = startMs,
          endTimeMs = endMs,
          text = finalText,
          rawTimestampTag = if (targetFormat == SubtitleFormat.LRC) "[converted]" else null,
          hasError = finalText.isBlank(),
          errorMessage = if (finalText.isBlank()) "Teks subtitle kosong." else null,
          startFrame = startFrame,
          endFrame = endFrame,
          assMeta = if (toAss) cue.assMeta else null,
        )
      }

    val warnings = computeConversionAndExportWarnings(source, targetFormat, targetMicroDvdFps)
    return Result.success(
      SubtitleDocument(
        format = targetFormat,
        cues = convertedCues,
        lrcMetadata = if (targetFormat == SubtitleFormat.LRC) source.lrcMetadata else emptyList(),
        warnings = warnings,
        hasUtf8Bom = source.hasUtf8Bom,
        originalEncoding = source.originalEncoding,
        assMeta = if (toAss) source.assMeta else null,
        microDvdFps = if (targetFormat == SubtitleFormat.MICRODVD_SUB) targetMicroDvdFps else null,
        microDvdFpsFromFile = targetFormat == SubtitleFormat.MICRODVD_SUB && targetMicroDvdFps != null,
        formatLossWarnings = warnings,
        lrcThreeDigitMillis = if (targetFormat == SubtitleFormat.LRC) source.lrcThreeDigitMillis else null,
        vttCompactTimestamps = targetFormat == SubtitleFormat.VTT && source.vttCompactTimestamps,
      )
    )
  }
}
