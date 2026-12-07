package com.example.subtitle.parser

import com.example.subtitle.model.SubtitleCue
import com.example.subtitle.model.SubtitleDocument
import com.example.subtitle.model.SubtitleFormat

/**
 * Parser dan Writer modular untuk format MicroDVD (.sub) berbasis frame:
 *   {startFrame}{endFrame}Teks baris 1|Teks baris 2
 *
 * ATURAN PENTING: Jangan pernah menebak FPS secara otomatis tanpa dasar.
 * Jika file memiliki baris FPS eksplisit (misal {1}{1}23.976) atau pengguna sudah menentukan FPS,
 * barulah frame dikonversi menjadi waktu (ms). Jika tidak, microDvdFps bernilai null dan peringatan ditampilkan.
 */
class MicroDvdParser(
  private val configuredFps: Double? = null,
) : SubtitleParser {
  override val format: SubtitleFormat = SubtitleFormat.MICRODVD_SUB

  private val lineRegex = Regex("""^\s*\{(-?\d+)}\{(-?\d*)}(.*)$""")

  override fun parse(rawContent: String): SubtitleDocument {
    val hasBom = rawContent.startsWith("\uFEFF")
    val normalized =
      rawContent
        .removePrefix("\uFEFF")
        .replace("\r\n", "\n")
        .replace("\r", "\n")

    val lines = normalized.split("\n")
    var headerLine: String? = null
    var detectedFpsFromFile: Double? = null

    val rawEntries = mutableListOf<Triple<Long, Long?, String>>()
    val malformedLines = mutableListOf<Pair<Int, String>>()

    lines.forEachIndexed { lineIdx, rawLine ->
      val trimmed = rawLine.trim()
      if (trimmed.isEmpty()) return@forEachIndexed

      if (trimmed.startsWith("{DEFAULT}", ignoreCase = true)) {
        headerLine = rawLine.trimEnd()
        return@forEachIndexed
      }

      val match = lineRegex.matchEntire(rawLine)
      if (match != null) {
        val f1 = match.groupValues[1].toLongOrNull()
        val f2Raw = match.groupValues[2]
        val f2 = if (f2Raw.isBlank()) null else f2Raw.toLongOrNull()
        val textRaw = match.groupValues[3]

        // Cek baris konvensi FPS MicroDVD eksplisit di awal file ({1}{1}23.976 atau {0}{0}25.000)
        val numericFpsCandidate =
          textRaw.trim().replace(',', '.').toDoubleOrNull()
        if (
          rawEntries.isEmpty() &&
            (f1 == 0L || f1 == 1L) &&
            (f2 == null || f2 == f1) &&
            numericFpsCandidate != null &&
            numericFpsCandidate in 10.0..120.0
        ) {
          detectedFpsFromFile = numericFpsCandidate
          return@forEachIndexed
        }

        if (f1 != null) {
          rawEntries.add(Triple(f1, f2, textRaw))
        } else {
          malformedLines.add((lineIdx + 1) to rawLine)
        }
      } else {
        malformedLines.add((lineIdx + 1) to rawLine)
      }
    }

    val effectiveFps = configuredFps?.takeIf { it > 0.0 } ?: detectedFpsFromFile
    val cues = mutableListOf<SubtitleCue>()
    val warnings = mutableListOf<String>()

    if (effectiveFps == null) {
      warnings.add(
        "FPS MicroDVD tidak diketahui. Tentukan FPS terlebih dahulu agar konversi frame ke waktu akurat."
      )
    }

    var idxCounter = 0
    rawEntries.forEach { (startFrame, endFrame, textRaw) ->
      idxCounter++
      val convertedText = textRaw.replace("|", "\n")
      val startMs =
        if (effectiveFps != null) TimestampFormatter.frameToMs(startFrame, effectiveFps) else 0L
      val resolvedEndFrame = endFrame ?: (startFrame + 48L)
      val endMs =
        if (effectiveFps != null) TimestampFormatter.frameToMs(resolvedEndFrame, effectiveFps) else 0L

      val err =
        when {
          startFrame < 0L -> "Frame mulai negatif ($startFrame)."
          endFrame == null -> "Frame selesai tidak ditemukan."
          endFrame < startFrame -> "Frame selesai ($endFrame) lebih kecil dari frame mulai ($startFrame)."
          convertedText.isBlank() -> "Teks subtitle kosong."
          else -> null
        }

      if (err != null) {
        warnings.add("Baris #$idxCounter: $err")
      }

      cues.add(
        SubtitleCue(
          id = "mdvd_${idxCounter}_$startFrame",
          originalIndex = idxCounter,
          startTimeMs = startMs,
          endTimeMs = endMs,
          text = convertedText,
          rawSource = "{$startFrame}{${endFrame ?: ""}}$textRaw",
          hasError = err != null,
          errorMessage = err,
          startFrame = startFrame,
          endFrame = endFrame,
        )
      )
    }

    malformedLines.forEach { (lineNum, rawLine) ->
      idxCounter++
      val msg = "Baris MicroDVD tidak valid pada baris teks #$lineNum."
      warnings.add(msg)
      cues.add(
        SubtitleCue(
          id = "mdvd_err_${lineNum}_$idxCounter",
          originalIndex = idxCounter,
          startTimeMs = 0L,
          endTimeMs = 0L,
          text = rawLine.trim(),
          rawSource = rawLine,
          hasError = true,
          errorMessage = msg,
        )
      )
    }

    return SubtitleDocument(
      format = SubtitleFormat.MICRODVD_SUB,
      cues = cues,
      warnings = warnings,
      hasUtf8Bom = hasBom,
      microDvdFps = effectiveFps,
      microDvdFpsFromFile = detectedFpsFromFile != null,
      microDvdHeaderLine = headerLine,
      formatLossWarnings =
        if (effectiveFps == null) {
          listOf("FPS MicroDVD belum ditentukan; timing waktu tidak dikonversi dari frame.")
        } else emptyList(),
    )
  }
}

class MicroDvdWriter : SubtitleWriter {
  override val format: SubtitleFormat = SubtitleFormat.MICRODVD_SUB

  override fun write(document: SubtitleDocument): String {
    val sb = StringBuilder()
    val fps = document.microDvdFps?.takeIf { it > 0.0 }

    if (document.microDvdFpsFromFile && fps != null) {
      sb.append("{1}{1}").append(fps).append('\n')
    }
    if (!document.microDvdHeaderLine.isNullOrBlank()) {
      sb.append(document.microDvdHeaderLine.trimEnd()).append('\n')
    }

    document.cues.forEach { cue ->
      if (
        cue.hasError &&
          cue.startFrame == null &&
          !cue.rawSource.isNullOrBlank()
      ) {
        sb.append(cue.rawSource.trimEnd()).append('\n')
      } else {
        val startFrame: Long
        val endFrame: Long
        if (fps != null) {
          // Pertahankan frame asli jika waktu ms tidak berubah dari konversi awal, untuk round-trip presisi
          val origStart = cue.startFrame
          val origEnd = cue.endFrame
          startFrame =
            if (origStart != null && TimestampFormatter.frameToMs(origStart, fps) == cue.startTimeMs) {
              origStart
            } else {
              TimestampFormatter.msToFrame(cue.startTimeMs, fps)
            }
          val targetEndMs = cue.endTimeMs ?: (cue.startTimeMs + 2000L)
          endFrame =
            if (origEnd != null && TimestampFormatter.frameToMs(origEnd, fps) == targetEndMs) {
              origEnd
            } else {
              TimestampFormatter.msToFrame(targetEndMs, fps).coerceAtLeast(startFrame)
            }
        } else {
          startFrame = cue.startFrame ?: 0L
          endFrame = cue.endFrame ?: startFrame
        }
        val microText = cue.text.replace("\r\n", "\n").replace("\n", "|")
        sb.append('{').append(startFrame).append("}{").append(endFrame).append('}').append(microText).append('\n')
      }
    }

    return sb.toString()
  }
}
