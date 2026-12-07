package com.example.subtitle.parser

import com.example.subtitle.model.SubtitleCue
import com.example.subtitle.model.SubtitleDocument
import com.example.subtitle.model.SubtitleFormat

/**
 * Parser dan Writer modular untuk format SubViewer (.sub):
 *   [INFORMATION]
 *   [TITLE]...
 *   [SUBTITLE]
 *   [COLF]...
 *   00:00:01.00,00:00:04.00
 *   Teks baris 1[br]Teks baris 2
 */
class SubViewerParser : SubtitleParser {
  override val format: SubtitleFormat = SubtitleFormat.SUBVIEWER_SUB

  private val timingLineRegex = Regex("""^\s*(\d{1,2}:\d{2}:\d{2}[.,:]\d{1,3})\s*,\s*(\d{1,2}:\d{2}:\d{2}[.,:]\d{1,3})\s*$""")
  private val headerTagRegex = Regex("""^\s*\[[A-Z0-9_\- ]+].*$""")

  override fun parse(rawContent: String): SubtitleDocument {
    val hasBom = rawContent.startsWith("\uFEFF")
    val normalized =
      rawContent
        .removePrefix("\uFEFF")
        .replace("\r\n", "\n")
        .replace("\r", "\n")

    if (normalized.isBlank()) {
      return SubtitleDocument(
        format = SubtitleFormat.SUBVIEWER_SUB,
        cues = emptyList(),
        warnings = listOf("File SubViewer kosong."),
        hasUtf8Bom = hasBom,
      )
    }

    val lines = normalized.split("\n")
    val headerLines = mutableListOf<String>()
    val bodyLines = mutableListOf<String>()

    var seenSubtitleBody = false
    for (line in lines) {
      val trimmed = line.trim()
      if (!seenSubtitleBody) {
        if (timingLineRegex.matches(trimmed)) {
          seenSubtitleBody = true
          bodyLines.add(line)
        } else if (
          trimmed.isEmpty() ||
            headerTagRegex.matches(trimmed) ||
            trimmed.startsWith("[", ignoreCase = true)
        ) {
          headerLines.add(line)
        } else {
          // Bisa jadi header lanjutan sebelum [END INFORMATION] atau teks yatim
          val inInfoBlock =
            headerLines.any { it.trim().equals("[INFORMATION]", ignoreCase = true) } &&
              headerLines.none { it.trim().equals("[END INFORMATION]", ignoreCase = true) }
          if (inInfoBlock) {
            headerLines.add(line)
          } else {
            seenSubtitleBody = true
            bodyLines.add(line)
          }
        }
      } else {
        bodyLines.add(line)
      }
    }

    val blocks = splitBlocks(bodyLines)
    val cues = mutableListOf<SubtitleCue>()
    val warnings = mutableListOf<String>()

    blocks.forEachIndexed { idx, block ->
      val num = idx + 1
      val rawBlock = block.joinToString("\n")
      val timingLine = block.firstOrNull()?.trim().orEmpty()
      val match = timingLineRegex.matchEntire(timingLine)
      if (match == null) {
        val msg = "Timestamp SubViewer tidak valid atau tidak ditemukan."
        warnings.add("Baris #$num: $msg")
        cues.add(
          SubtitleCue(
            id = "subv_err_$num",
            originalIndex = num,
            startTimeMs = 0L,
            endTimeMs = 0L,
            text = rawBlock,
            rawSource = rawBlock,
            hasError = true,
            errorMessage = msg,
          )
        )
      } else {
        val startMs = TimestampFormatter.parseSubViewerTimestampMs(match.groupValues[1])
        val endMs = TimestampFormatter.parseSubViewerTimestampMs(match.groupValues[2])
        val rawBody = block.drop(1).joinToString("\n")
        val normalizedText = rawBody.replace("[br]", "\n", ignoreCase = true)

        val err =
          when {
            startMs == null || endMs == null -> "Format waktu SubViewer tidak valid ($timingLine)."
            endMs < startMs -> "Waktu selesai lebih kecil dari waktu mulai."
            normalizedText.isBlank() -> "Teks subtitle kosong."
            else -> null
          }
        if (err != null) warnings.add("Baris #$num: $err")

        cues.add(
          SubtitleCue(
            id = "subv_${idx}_$num",
            originalIndex = num,
            startTimeMs = startMs ?: 0L,
            endTimeMs = endMs ?: (startMs ?: 0L),
            text = normalizedText,
            rawSource = rawBlock,
            hasError = err != null,
            errorMessage = err,
          )
        )
      }
    }

    return SubtitleDocument(
      format = SubtitleFormat.SUBVIEWER_SUB,
      cues = cues,
      warnings = warnings,
      hasUtf8Bom = hasBom,
      subViewerHeaderLines = headerLines,
    )
  }

  private fun splitBlocks(lines: List<String>): List<List<String>> {
    val result = mutableListOf<List<String>>()
    val current = mutableListOf<String>()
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
}

class SubViewerWriter : SubtitleWriter {
  override val format: SubtitleFormat = SubtitleFormat.SUBVIEWER_SUB

  override fun write(document: SubtitleDocument): String {
    val sb = StringBuilder()
    if (document.subViewerHeaderLines.isNotEmpty()) {
      document.subViewerHeaderLines.forEach { headerLine ->
        sb.append(headerLine).append('\n')
      }
      if (document.subViewerHeaderLines.lastOrNull()?.isNotBlank() == true) {
        sb.append('\n')
      }
    } else {
      sb.append("[INFORMATION]\n[END INFORMATION]\n[SUBTITLE]\n")
    }

    document.cues.forEachIndexed { idx, cue ->
      if (idx > 0) sb.append("\n\n")
      if (
        cue.hasError &&
          !cue.rawSource.isNullOrBlank() &&
          cue.startTimeMs == 0L &&
          (cue.endTimeMs ?: 0L) == 0L
      ) {
        sb.append(cue.rawSource.trimEnd())
      } else {
        val start = TimestampFormatter.formatSubViewerTimestamp(cue.startTimeMs)
        val end = TimestampFormatter.formatSubViewerTimestamp(cue.endTimeMs ?: (cue.startTimeMs + 2000L))
        val text = cue.text.replace("\r\n", "\n").replace("\n", "[br]")
        sb.append(start).append(',').append(end).append('\n').append(text)
      }
    }
    sb.append('\n')
    return sb.toString()
  }
}
