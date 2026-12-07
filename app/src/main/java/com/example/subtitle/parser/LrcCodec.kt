package com.example.subtitle.parser

import com.example.subtitle.model.LrcMetadataEntry
import com.example.subtitle.model.SubtitleCue
import com.example.subtitle.model.SubtitleDocument
import com.example.subtitle.model.SubtitleFormat
import com.example.subtitle.model.UnparsedLine

/**
 * Parser dan Writer modular untuk format LRC (.lrc).
 * Mendukung [mm:ss.xx], [mm:ss.xxx], multi-timestamp per baris, metadata standar & tak dikenal,
 * serta mempertahankan baris tanpa timestamp tanpa menyebabkan crash.
 */
class LrcParser : SubtitleParser {
  override val format: SubtitleFormat = SubtitleFormat.LRC

  private val timeTagRegex = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
  private val metadataRegex = Regex("""^\s*\[([a-zA-Z0-9_\-]+):(.*)]\s*$""")
  private val knownTags = setOf("ti", "ar", "al", "by", "offset")

  override fun parse(rawContent: String): SubtitleDocument {
    val hasBom = rawContent.startsWith("\uFEFF")
    val normalized =
      rawContent
        .removePrefix("\uFEFF")
        .replace("\r\n", "\n")
        .replace("\r", "\n")

    val lines = normalized.split("\n")
    val metadataList = mutableListOf<LrcMetadataEntry>()
    val cues = mutableListOf<SubtitleCue>()
    val unparsedLines = mutableListOf<UnparsedLine>()
    val warnings = mutableListOf<String>()

    var cueCounter = 0
    var lastTimestampMs = 0L

    lines.forEachIndexed { lineIdx, rawLine ->
      val lineNumber = lineIdx + 1
      val trimmed = rawLine.trim()
      if (trimmed.isEmpty()) return@forEachIndexed

      val timeMatches = timeTagRegex.findAll(rawLine).toList()
      if (timeMatches.isNotEmpty()) {
        val lyricText = rawLine.replace(timeTagRegex, "").trim()
        val validMatches = mutableListOf<Pair<String, Long>>()
        var invalidTagFound: String? = null

        for (match in timeMatches) {
          val parsedMs =
            TimestampFormatter.parseLrcTagContentMs(
              match.groupValues[1],
              match.groupValues[2],
              match.groupValues[3],
            )
          if (parsedMs != null) {
            validMatches.add(match.value to parsedMs)
          } else {
            invalidTagFound = match.value
          }
        }

        if (validMatches.isEmpty()) {
          cueCounter++
          val msg = "Timestamp LRC tidak valid: ${invalidTagFound ?: trimmed}"
          warnings.add("Baris $lineNumber: $msg")
          cues.add(
            SubtitleCue(
              id = "lrc_err_${lineNumber}_$cueCounter",
              originalIndex = cueCounter,
              startTimeMs = lastTimestampMs,
              endTimeMs = null,
              text = trimmed,
              rawSource = rawLine,
              hasError = true,
              errorMessage = msg,
            )
          )
        } else {
          for ((tagText, ms) in validMatches) {
            cueCounter++
            lastTimestampMs = ms
            cues.add(
              SubtitleCue(
                id = "lrc_${lineNumber}_${cueCounter}_$ms",
                originalIndex = cueCounter,
                startTimeMs = ms,
                endTimeMs = null,
                text = lyricText,
                rawSource = if (invalidTagFound != null) rawLine else null,
                rawTimestampTag = tagText,
                hasError = invalidTagFound != null,
                errorMessage =
                  if (invalidTagFound != null) "Ada tag waktu rusak: $invalidTagFound" else null,
              )
            )
          }
        }
        return@forEachIndexed
      }

      // Cek apakah baris adalah metadata [key:value] (dikenal maupun tidak dikenal)
      val metaMatch = metadataRegex.matchEntire(rawLine)
      if (metaMatch != null) {
        val tag = metaMatch.groupValues[1].trim()
        val value = metaMatch.groupValues[2].trim()
        val isKnown = knownTags.contains(tag.lowercase())
        metadataList.add(
          LrcMetadataEntry(
            tag = tag,
            value = value,
            rawLine = rawLine.trimEnd(),
            isKnownTag = isKnown,
          )
        )
        return@forEachIndexed
      }

      // Baris tanpa timestamp dan bukan metadata: pertahankan data mentah & beri peringatan
      cueCounter++
      val msg = "Baris tanpa timestamp LRC."
      warnings.add("Baris $lineNumber: $msg")
      unparsedLines.add(
        UnparsedLine(
          lineNumber = lineNumber,
          rawText = rawLine,
          reason = msg,
        )
      )
      cues.add(
        SubtitleCue(
          id = "lrc_notime_${lineNumber}_$cueCounter",
          originalIndex = cueCounter,
          startTimeMs = lastTimestampMs,
          endTimeMs = null,
          text = trimmed,
          rawSource = rawLine,
          hasError = true,
          errorMessage = msg,
        )
      )
    }

    // Urutkan cue berdasarkan timestamp jika multi-timestamp membuat urutan kronologis lebih rapi,
    // namun pertahankan urutan relatif jika timestamp sama.
    val sortedCues =
      cues
        .sortedWith(compareBy<SubtitleCue> { it.startTimeMs }.thenBy { it.originalIndex })
        .mapIndexed { idx, cue -> cue.copy(originalIndex = idx + 1) }

    return SubtitleDocument(
      format = SubtitleFormat.LRC,
      cues = sortedCues,
      lrcMetadata = metadataList,
      unparsedLines = unparsedLines,
      warnings = warnings,
      hasUtf8Bom = hasBom,
    )
  }
}

class LrcWriter : SubtitleWriter {
  override val format: SubtitleFormat = SubtitleFormat.LRC

  override fun write(document: SubtitleDocument): String {
    val sb = StringBuilder()

    // Tulis seluruh metadata LRC (baik yang dikenal maupun tidak dikenal) tanpa menghilangkan apapun
    if (document.lrcMetadata.isNotEmpty()) {
      document.lrcMetadata.forEach { meta ->
        sb.append(meta.rawLine.ifBlank { "[${meta.tag}:${meta.value}]" }).append('\n')
      }
    }

    val sortedCues =
      document.cues.sortedWith(compareBy<SubtitleCue> { it.startTimeMs }.thenBy { it.originalIndex })

    sortedCues.forEach { cue ->
      // Jika baris asli tidak memiliki timestamp dan belum diperbaiki pengguna, pertahankan teks mentah
      if (cue.hasError && cue.rawTimestampTag == null && !cue.rawSource.isNullOrBlank()) {
        sb.append(cue.rawSource.trimEnd()).append('\n')
      } else {
        val fractionDigits =
          cue.rawTimestampTag
            ?.removeSuffix("]")
            ?.substringAfterLast('.', "")
            ?.substringAfterLast(':', "")
            ?.length ?: 0
        val useThreeDigits =
          document.lrcThreeDigitMillis
            ?: (fractionDigits >= 3 || (cue.startTimeMs % 10L != 0L))
        val tag = TimestampFormatter.formatLrcTimestamp(cue.startTimeMs, threeDigitMillis = useThreeDigits)
        sb.append(tag).append(cue.text).append('\n')
      }
    }

    return sb.toString()
  }
}
