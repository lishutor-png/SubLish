package com.example.subtitle.parser

import com.example.subtitle.model.SubtitleCue
import com.example.subtitle.model.SubtitleDocument
import com.example.subtitle.model.SubtitleFormat
import com.example.subtitle.model.VttMetadataBlock

/**
 * Parser dan Writer modular untuk format WebVTT (.vtt).
 * Mempertahankan header WEBVTT, metadata header, blok STYLE/REGION/NOTE, cue identifier,
 * cue settings (align/line/position/size), dan teks multiline.
 */
class VttParser : SubtitleParser {
  override val format: SubtitleFormat = SubtitleFormat.VTT

  override fun parse(rawContent: String): SubtitleDocument {
    val hasBom = rawContent.startsWith("\uFEFF")
    val normalized =
      rawContent
        .removePrefix("\uFEFF")
        .replace("\r\n", "\n")
        .replace("\r", "\n")

    if (normalized.isBlank()) {
      return SubtitleDocument(
        format = SubtitleFormat.VTT,
        cues = emptyList(),
        warnings = listOf("File WebVTT kosong."),
        hasUtf8Bom = hasBom,
      )
    }

    val blocks = splitBlocks(normalized)
    if (blocks.isEmpty()) {
      return SubtitleDocument(
        format = SubtitleFormat.VTT,
        cues = emptyList(),
        warnings = listOf("Header WEBVTT atau blok subtitle tidak ditemukan."),
        hasUtf8Bom = hasBom,
      )
    }

    var headerLine = "WEBVTT"
    val headerMeta = mutableListOf<String>()
    val extraBlocks = mutableListOf<VttMetadataBlock>()
    val cues = mutableListOf<SubtitleCue>()
    val warnings = mutableListOf<String>()

    var startIndex = 0
    val firstBlock = blocks.first()
    if (firstBlock.first().trimStart().startsWith("WEBVTT")) {
      headerLine = firstBlock.first().trimEnd()
      headerMeta.addAll(firstBlock.drop(1))
      startIndex = 1
    } else {
      warnings.add("Header 'WEBVTT' tidak ditemukan di awal file.")
    }

    var cueCounter = 0
    for (i in startIndex until blocks.size) {
      val block = blocks[i]
      val rawBlock = block.joinToString("\n")
      val firstTrimmed = block.first().trim()

      when {
        firstTrimmed.startsWith("STYLE") -> {
          extraBlocks.add(VttMetadataBlock(kind = "STYLE", rawBlock = rawBlock))
        }
        firstTrimmed.startsWith("REGION") -> {
          extraBlocks.add(VttMetadataBlock(kind = "REGION", rawBlock = rawBlock))
        }
        firstTrimmed.startsWith("NOTE") -> {
          extraBlocks.add(VttMetadataBlock(kind = "NOTE", rawBlock = rawBlock))
        }
        else -> {
          val arrowIdx = block.indexOfFirst { it.contains("-->") }
          if (arrowIdx == -1) {
            cueCounter++
            val cue =
              SubtitleCue(
                id = "vtt_err_$cueCounter",
                originalIndex = cueCounter,
                startTimeMs = 0L,
                endTimeMs = 0L,
                text = rawBlock,
                rawSource = rawBlock,
                hasError = true,
                errorMessage = "Timestamp WebVTT ('-->') tidak ditemukan.",
              )
            cues.add(cue)
            warnings.add("Baris #$cueCounter: Timestamp WebVTT tidak ditemukan.")
          } else {
            cueCounter++
            val identifier =
              if (arrowIdx > 0) block.take(arrowIdx).joinToString("\n").trim() else null
            val timingLine = block[arrowIdx]
            val parts = timingLine.split("-->", limit = 2)
            val startRaw = parts.getOrNull(0)?.trim().orEmpty()
            val rightTokens =
              parts.getOrNull(1)?.trim().orEmpty().split(Regex("""\s+"""), limit = 2)
            val endRaw = rightTokens.getOrNull(0).orEmpty()
            val settings = rightTokens.getOrNull(1)?.trim()?.ifBlank { null }

            val startMs = TimestampFormatter.parseVttTimestampMs(startRaw)
            val endMs = TimestampFormatter.parseVttTimestampMs(endRaw)
            val text = block.drop(arrowIdx + 1).joinToString("\n")

            val errorMsg =
              when {
                startMs == null || endMs == null ->
                  "Format timestamp WebVTT tidak valid (${timingLine.trim()})."
                endMs < startMs -> "Waktu selesai lebih kecil dari waktu mulai."
                text.isBlank() -> "Teks subtitle kosong."
                else -> null
              }

            if (errorMsg != null) {
              warnings.add("Baris #$cueCounter: $errorMsg")
            }

            cues.add(
              SubtitleCue(
                id = "vtt_${i}_$cueCounter",
                originalIndex = cueCounter,
                startTimeMs = startMs ?: 0L,
                endTimeMs = endMs ?: (startMs ?: 0L),
                text = text,
                rawSource = rawBlock,
                hasError = errorMsg != null,
                errorMessage = errorMsg,
                vttIdentifier = identifier,
                vttSettings = settings,
              )
            )
          }
        }
      }
    }

    return SubtitleDocument(
      format = SubtitleFormat.VTT,
      cues = cues,
      warnings = warnings,
      hasUtf8Bom = hasBom,
      vttHeaderLine = headerLine,
      vttHeaderMetadataLines = headerMeta,
      vttExtraBlocks = extraBlocks,
    )
  }

  private fun splitBlocks(normalized: String): List<List<String>> {
    val result = mutableListOf<List<String>>()
    val current = mutableListOf<String>()
    for (line in normalized.split("\n")) {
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

class VttWriter : SubtitleWriter {
  override val format: SubtitleFormat = SubtitleFormat.VTT

  override fun write(document: SubtitleDocument): String {
    val sb = StringBuilder()
    sb.append(document.vttHeaderLine.ifBlank { "WEBVTT" }).append('\n')
    document.vttHeaderMetadataLines.forEach { metaLine ->
      sb.append(metaLine).append('\n')
    }
    sb.append('\n')

    document.vttExtraBlocks.forEach { block ->
      sb.append(block.rawBlock.trimEnd()).append("\n\n")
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
        if (!cue.vttIdentifier.isNullOrBlank()) {
          sb.append(cue.vttIdentifier).append('\n')
        }
        val start = TimestampFormatter.formatVttTimestamp(cue.startTimeMs, compact = document.vttCompactTimestamps)
        val end = TimestampFormatter.formatVttTimestamp(cue.endTimeMs ?: (cue.startTimeMs + 2000L), compact = document.vttCompactTimestamps)
        sb.append(start).append(" --> ").append(end)
        if (!cue.vttSettings.isNullOrBlank()) {
          sb.append(' ').append(cue.vttSettings.trim())
        }
        sb.append('\n')
        sb.append(cue.text)
      }
    }
    sb.append('\n')
    return sb.toString()
  }
}
