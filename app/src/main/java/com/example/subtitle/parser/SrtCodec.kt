package com.example.subtitle.parser

import com.example.subtitle.model.SubtitleCue
import com.example.subtitle.model.SubtitleDocument
import com.example.subtitle.model.SubtitleFormat

/**
 * Parser dan Writer modular untuk format SubRip (.srt).
 * Tahan terhadap variasi newline, UTF-8 BOM, teks multiline, karakter khusus, serta blok rusak.
 */
class SrtParser : SubtitleParser {
  override val format: SubtitleFormat = SubtitleFormat.SRT

  override fun parse(rawContent: String): SubtitleDocument {
    val hasBom = rawContent.startsWith("\uFEFF")
    val normalized =
      rawContent
        .removePrefix("\uFEFF")
        .replace("\r\n", "\n")
        .replace("\r", "\n")

    if (normalized.isBlank()) {
      return SubtitleDocument(
        format = SubtitleFormat.SRT,
        cues = emptyList(),
        warnings = listOf("File SRT tidak berisi baris subtitle."),
        hasUtf8Bom = hasBom,
      )
    }

    val blocks = splitIntoBlocks(normalized)
    val cues = mutableListOf<SubtitleCue>()
    val warnings = mutableListOf<String>()

    blocks.forEachIndexed { blockIdx, blockLines ->
      val rawBlock = blockLines.joinToString("\n")
      val parsed = parseBlock(blockIdx, blockLines, rawBlock)
      cues.add(parsed)
      if (parsed.hasError && parsed.errorMessage != null) {
        warnings.add("Baris #${parsed.originalIndex}: ${parsed.errorMessage}")
      }
    }

    return SubtitleDocument(
      format = SubtitleFormat.SRT,
      cues = cues,
      warnings = warnings,
      hasUtf8Bom = hasBom,
    )
  }

  private fun splitIntoBlocks(normalized: String): List<List<String>> {
    val result = mutableListOf<List<String>>()
    val current = mutableListOf<String>()
    val lines = normalized.split("\n")

    for (line in lines) {
      if (line.isBlank()) {
        if (current.isNotEmpty()) {
          result.add(current.toList())
          current.clear()
        }
      } else {
        current.add(line)
      }
    }
    if (current.isNotEmpty()) {
      result.add(current.toList())
    }
    return result
  }

  private fun parseBlock(blockIdx: Int, lines: List<String>, rawBlock: String): SubtitleCue {
    val fallbackIndex = blockIdx + 1
    if (lines.isEmpty()) {
      return SubtitleCue(
        id = "srt_$fallbackIndex",
        originalIndex = fallbackIndex,
        startTimeMs = 0L,
        endTimeMs = 0L,
        text = "",
        rawSource = rawBlock,
        hasError = true,
        errorMessage = "Blok subtitle kosong.",
      )
    }

    // Cari baris yang mengandung '-->' (bisa baris ke-0 jika nomor urut hilang, atau baris ke-1)
    val arrowLineIdx = lines.indexOfFirst { it.contains("-->") }
    if (arrowLineIdx == -1) {
      val parsedIndex = lines.firstOrNull()?.trim()?.toIntOrNull() ?: fallbackIndex
      return SubtitleCue(
        id = "srt_${blockIdx}_$parsedIndex",
        originalIndex = parsedIndex,
        startTimeMs = 0L,
        endTimeMs = 0L,
        text = lines.joinToString("\n"),
        rawSource = rawBlock,
        hasError = true,
        errorMessage = "Timestamp SRT ('-->') tidak ditemukan.",
      )
    }

    val indexCandidate =
      if (arrowLineIdx > 0) lines[arrowLineIdx - 1].trim().toIntOrNull() else null
    val originalIndex = indexCandidate ?: fallbackIndex
    var warningError: String? = null
    if (arrowLineIdx == 0) {
      warningError = "Nomor urut subtitle tidak ditemukan."
    } else if (indexCandidate == null) {
      warningError = "Nomor urut '${lines[arrowLineIdx - 1].trim()}' tidak valid."
    }

    val timeParts = lines[arrowLineIdx].split("-->", limit = 2)
    val startRaw = timeParts.getOrNull(0)?.trim().orEmpty()
    // Timestamp akhir bisa diikuti koordinat posisi opsional (mis. X1:000) setelah spasi
    val endSection = timeParts.getOrNull(1)?.trim().orEmpty()
    val endToken = endSection.split(Regex("""\s+"""), limit = 2).firstOrNull().orEmpty()

    val startMs = TimestampFormatter.parseSrtTimestampMs(startRaw)
    val endMs = TimestampFormatter.parseSrtTimestampMs(endToken)
    val textLines = lines.drop(arrowLineIdx + 1)
    val text = textLines.joinToString("\n")

    if (startMs == null || endMs == null) {
      return SubtitleCue(
        id = "srt_${blockIdx}_$originalIndex",
        originalIndex = originalIndex,
        startTimeMs = startMs ?: 0L,
        endTimeMs = endMs ?: (startMs ?: 0L),
        text = text.ifEmpty { rawBlock },
        rawSource = rawBlock,
        hasError = true,
        errorMessage = "Format timestamp tidak valid (${lines[arrowLineIdx].trim()}).",
      )
    }

    if (endMs < startMs) {
      return SubtitleCue(
        id = "srt_${blockIdx}_$originalIndex",
        originalIndex = originalIndex,
        startTimeMs = startMs,
        endTimeMs = endMs,
        text = text,
        rawSource = rawBlock,
        hasError = true,
        errorMessage = "Waktu selesai lebih kecil dari waktu mulai.",
      )
    }

    if (text.isBlank()) {
      return SubtitleCue(
        id = "srt_${blockIdx}_$originalIndex",
        originalIndex = originalIndex,
        startTimeMs = startMs,
        endTimeMs = endMs,
        text = text,
        rawSource = rawBlock,
        hasError = true,
        errorMessage = "Teks subtitle kosong.",
      )
    }

    return SubtitleCue(
      id = "srt_${blockIdx}_$originalIndex",
      originalIndex = originalIndex,
      startTimeMs = startMs,
      endTimeMs = endMs,
      text = text,
      rawSource = rawBlock,
      hasError = warningError != null,
      errorMessage = warningError,
    )
  }
}

class SrtWriter : SubtitleWriter {
  override val format: SubtitleFormat = SubtitleFormat.SRT

  override fun write(document: SubtitleDocument): String {
    if (document.cues.isEmpty()) return ""
    val sb = StringBuilder()
    document.cues.forEachIndexed { idx, cue ->
      if (idx > 0) sb.append("\n\n")
      // Jika baris punya error timestamp yang tidak pernah diperbaiki dan rawSource tersedia,
      // pertahankan rawSource agar data tidak hilang diam-diam.
      if (cue.hasError && !cue.rawSource.isNullOrBlank() && cue.startTimeMs == 0L && (cue.endTimeMs ?: 0L) == 0L) {
        sb.append(cue.rawSource.trimEnd())
      } else {
        val number = idx + 1
        val start = TimestampFormatter.formatSrtTimestamp(cue.startTimeMs)
        val end = TimestampFormatter.formatSrtTimestamp(cue.endTimeMs ?: (cue.startTimeMs + 2000L))
        sb.append(number).append('\n')
        sb.append(start).append(" --> ").append(end).append('\n')
        sb.append(cue.text)
      }
    }
    sb.append('\n')
    return sb.toString()
  }
}
