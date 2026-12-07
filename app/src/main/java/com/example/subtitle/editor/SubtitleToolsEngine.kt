package com.example.subtitle.editor

import com.example.subtitle.model.SubtitleCue
import com.example.subtitle.model.SubtitleDocument
import com.example.subtitle.model.SubtitleFormat
import com.example.subtitle.parser.SubtitlePreviewResolver
import com.example.subtitle.parser.TimestampFormatter
import java.util.UUID

data class FindOccurrenceMatch(
  val cueId: String,
  val rowNumber: Int,
  val text: String,
  val matchCount: Int,
)

data class LongCueDetail(
  val cueId: String,
  val rowNumber: Int,
  val maxLineLength: Int,
  val lineCount: Int,
  val totalChars: Int,
  val charsPerSecond: Double?,
  val reason: String,
  val textPreview: String,
)

data class LongSubtitleReport(
  val checkedCount: Int,
  val maxCharsPerLineLimit: Int,
  val maxLinesLimit: Int,
  val flaggedCues: List<LongCueDetail>,
)

data class ToolDiffRow(
  val rowNumber: Int,
  val changeKind: String,
  val beforeText: String,
  val afterText: String,
)

data class SubtitleToolPreview(
  val toolName: String,
  val summary: String,
  val originalDocument: SubtitleDocument,
  val updatedDocument: SubtitleDocument,
  val diffRows: List<ToolDiffRow>,
) {
  val hasChanges: Boolean
    get() =
      originalDocument.cues != updatedDocument.cues ||
        originalDocument.lrcThreeDigitMillis != updatedDocument.lrcThreeDigitMillis ||
        originalDocument.vttCompactTimestamps != updatedDocument.vttCompactTimestamps
}

/**
 * Kumpulan alat praktis pemrosesan teks & format subtitle SubLish (Phase 5).
 * Seluruh operasi bersifat immutable, mendukung pratinjau sebelum-sesudah,
 * Undo/Redo penuh, dan tidak mengubah metadata atau styling ASS/LRC/VTT yang tidak terkait.
 */
object SubtitleToolsEngine {

  private val ASS_TAG_REGEX = Regex("""\{[^}]*\}""")

  fun findOccurrences(
    document: SubtitleDocument,
    query: String,
    ignoreCase: Boolean,
  ): List<FindOccurrenceMatch> {
    if (query.isEmpty()) return emptyList()
    val matches = mutableListOf<FindOccurrenceMatch>()
    document.cues.forEachIndexed { idx, cue ->
      val count = countOccurrences(cue.text, query, ignoreCase)
      if (count > 0) {
        matches.add(
          FindOccurrenceMatch(
            cueId = cue.id,
            rowNumber = idx + 1,
            text = cue.text,
            matchCount = count,
          )
        )
      }
    }
    return matches
  }

  fun previewFindReplace(
    document: SubtitleDocument,
    findQuery: String,
    replacement: String,
    ignoreCase: Boolean,
    selectedCueIds: Set<String>? = null, // null = ganti seluruh kemunculan
  ): SubtitleToolPreview {
    if (findQuery.isEmpty()) {
      return SubtitleToolPreview(
        toolName = "Find & Replace",
        summary = "Kata kunci pencarian kosong.",
        originalDocument = document,
        updatedDocument = document,
        diffRows = emptyList(),
      )
    }
    var replacedRows = 0
    val diffs = mutableListOf<ToolDiffRow>()
    val updatedCues =
      document.cues.mapIndexed { idx, cue ->
        val allowed = selectedCueIds == null || selectedCueIds.contains(cue.id)
        if (allowed && cue.text.contains(findQuery, ignoreCase = ignoreCase)) {
          val newText = cue.text.replace(findQuery, replacement, ignoreCase = ignoreCase)
          if (newText != cue.text) {
            replacedRows++
            diffs.add(
              ToolDiffRow(
                rowNumber = idx + 1,
                changeKind = "DIGANTI",
                beforeText = cue.text,
                afterText = newText,
              )
            )
            cue.copy(
              text = newText,
              hasError = newText.isBlank(),
              errorMessage = if (newText.isBlank()) "Teks subtitle kosong." else null,
            )
          } else cue
        } else cue
      }

    val updated = document.copy(cues = updatedCues)
    val scopeLabel = if (selectedCueIds == null) "semua kemunculan" else "kemunculan terpilih"
    return SubtitleToolPreview(
      toolName = "Find & Replace ($scopeLabel)",
      summary = "$replacedRows baris diubah ('${findQuery}' → '${replacement}').",
      originalDocument = document,
      updatedDocument = updated,
      diffRows = diffs,
    )
  }

  fun previewWrapLines(
    document: SubtitleDocument,
    maxCharsPerLine: Int,
  ): SubtitleToolPreview {
    val limit = maxCharsPerLine.coerceIn(16, 120)
    val lineSep =
      if (document.format == SubtitleFormat.ASS || document.format == SubtitleFormat.SSA) "\\N"
      else "\n"
    val diffs = mutableListOf<ToolDiffRow>()

    val updatedCues =
      document.cues.mapIndexed { idx, cue ->
        if (document.format == SubtitleFormat.LRC) {
          cue
        } else {
          val wrapped = wrapCueText(cue.text, limit, document.format, lineSep)
          if (wrapped != cue.text) {
            diffs.add(
              ToolDiffRow(
                rowNumber = idx + 1,
                changeKind = "WRAP $limit KAR",
                beforeText = cue.text,
                afterText = wrapped,
              )
            )
            cue.copy(text = wrapped)
          } else cue
        }
      }

    val updated = document.copy(cues = updatedCues)
    return SubtitleToolPreview(
      toolName = "Atur Maks $limit Karakter/Baris",
      summary =
        if (document.format == SubtitleFormat.LRC) {
          "Format LRC menggunakan 1 baris lirik per timestamp; tidak ada pembungkusan multi-baris."
        } else {
          "${diffs.size} baris dibungkus ulang agar maksimal $limit karakter per baris."
        },
      originalDocument = document,
      updatedDocument = updated,
      diffRows = diffs,
    )
  }

  fun previewEnforceMaxLines(
    document: SubtitleDocument,
    maxLinesPerCue: Int,
  ): SubtitleToolPreview {
    val maxLines = maxLinesPerCue.coerceIn(1, 6)
    val isAss = document.format == SubtitleFormat.ASS || document.format == SubtitleFormat.SSA
    val sep = if (isAss) "\\N" else "\n"
    val diffs = mutableListOf<ToolDiffRow>()

    val updatedCues =
      document.cues.mapIndexed { idx, cue ->
        val rawLines =
          if (isAss) cue.text.replace("\\n", "\\N").split("\\N")
          else cue.text.replace("\r\n", "\n").split("\n")
        if (rawLines.size > maxLines) {
          val head = rawLines.take(maxLines - 1)
          val tailMerged = rawLines.drop(maxLines - 1).joinToString(" ").replace(Regex("""\s{2,}"""), " ").trim()
          val rebuilt = (head + tailMerged).filter { it.isNotEmpty() }.joinToString(sep)
          if (rebuilt != cue.text) {
            diffs.add(
              ToolDiffRow(
                rowNumber = idx + 1,
                changeKind = "MAKS $maxLines BARIS",
                beforeText = cue.text,
                afterText = rebuilt,
              )
            )
            cue.copy(text = rebuilt)
          } else cue
        } else cue
      }

    val updated = document.copy(cues = updatedCues)
    return SubtitleToolPreview(
      toolName = "Batasi Maksimal $maxLines Baris",
      summary = "${diffs.size} subtitle disesuaikan agar maksimal $maxLines baris.",
      originalDocument = document,
      updatedDocument = updated,
      diffRows = diffs,
    )
  }

  fun previewFlattenMultiline(document: SubtitleDocument): SubtitleToolPreview {
    val isAss = document.format == SubtitleFormat.ASS || document.format == SubtitleFormat.SSA
    val diffs = mutableListOf<ToolDiffRow>()

    val updatedCues =
      document.cues.mapIndexed { idx, cue ->
        val flattened =
          if (isAss) {
            cue.text.replace("\\N", " ").replace("\\n", " ").replace(Regex("""\s{2,}"""), " ").trim()
          } else {
            cue.text.replace("\r\n", " ").replace("\n", " ").replace(Regex("""\s{2,}"""), " ").trim()
          }
        if (flattened != cue.text) {
          diffs.add(
            ToolDiffRow(
              rowNumber = idx + 1,
              changeKind = "GABUNG BARIS",
              beforeText = cue.text,
              afterText = flattened,
            )
          )
          cue.copy(text = flattened)
        } else cue
      }

    return SubtitleToolPreview(
      toolName = "Gabungkan Baris Multiline",
      summary = "${diffs.size} subtitle multi-baris digabung menjadi 1 baris.",
      originalDocument = document,
      updatedDocument = document.copy(cues = updatedCues),
      diffRows = diffs,
    )
  }

  fun previewMergeShortAdjacentCues(
    document: SubtitleDocument,
    maxGapMs: Long = 300L,
    maxCombinedChars: Int = 72,
  ): SubtitleToolPreview {
    if (document.cues.size < 2) {
      return SubtitleToolPreview(
        toolName = "Gabung Cue Berdekatan",
        summary = "Minimal dibutuhkan 2 baris subtitle.",
        originalDocument = document,
        updatedDocument = document,
        diffRows = emptyList(),
      )
    }

    val isAss = document.format == SubtitleFormat.ASS || document.format == SubtitleFormat.SSA
    val joiner = if (isAss) "\\N" else if (document.format.usesIntervalTimestamps) "\n" else " "
    val result = mutableListOf<SubtitleCue>()
    val diffs = mutableListOf<ToolDiffRow>()

    var i = 0
    while (i < document.cues.size) {
      val current = document.cues[i]
      val next = document.cues.getOrNull(i + 1)
      val curEnd = current.endTimeMs ?: current.startTimeMs
      val gap = if (next != null) next.startTimeMs - curEnd else Long.MAX_VALUE
      val combinedVisibleLen =
        visibleLength(current.text, document.format) + 1 + visibleLength(next?.text.orEmpty(), document.format)

      if (
        next != null &&
          !current.hasError &&
          !next.hasError &&
          document.format.usesIntervalTimestamps &&
          gap in 0L..maxGapMs &&
          combinedVisibleLen <= maxCombinedChars
      ) {
        val mergedText = listOf(current.text.trim(), next.text.trim()).filter { it.isNotEmpty() }.joinToString(joiner)
        val mergedCue =
          current.copy(
            endTimeMs = maxOf(curEnd, next.endTimeMs ?: next.startTimeMs),
            text = mergedText,
          )
        diffs.add(
          ToolDiffRow(
            rowNumber = i + 1,
            changeKind = "GABUNG #${i + 1}+#${i + 2}",
            beforeText = "${current.text} | ${next.text}",
            afterText = mergedText,
          )
        )
        result.add(mergedCue)
        i += 2
      } else {
        result.add(current)
        i++
      }
    }

    val reindexed = result.mapIndexed { idx, cue -> cue.copy(originalIndex = idx + 1) }
    return SubtitleToolPreview(
      toolName = "Gabungkan Baris Berdekatan",
      summary = "${diffs.size} pasangan baris digabung (jumlah baris ${document.cues.size} → ${reindexed.size}).",
      originalDocument = document,
      updatedDocument = document.copy(cues = reindexed),
      diffRows = diffs,
    )
  }

  fun previewSplitLongCues(
    document: SubtitleDocument,
    maxCharsPerCue: Int = 80,
  ): SubtitleToolPreview {
    val threshold = maxCharsPerCue.coerceIn(24, 240)
    val isAss = document.format == SubtitleFormat.ASS || document.format == SubtitleFormat.SSA
    val result = mutableListOf<SubtitleCue>()
    val diffs = mutableListOf<ToolDiffRow>()

    document.cues.forEachIndexed { idx, cue ->
      val visible = SubtitlePreviewResolver.formatTextForOverlay(document.format, cue.text)
      if (!cue.hasError && visible.length > threshold) {
        val parts = splitTextIntoTwoBalancedParts(cue.text, isAss)
        if (parts != null) {
          val (part1, part2) = parts
          val len1 = visibleLength(part1, document.format).coerceAtLeast(1)
          val len2 = visibleLength(part2, document.format).coerceAtLeast(1)
          val ratio = len1.toDouble() / (len1 + len2).toDouble()

          if (document.format.usesIntervalTimestamps) {
            val start = cue.startTimeMs
            val end = (cue.endTimeMs ?: (start + 3_000L)).coerceAtLeast(start + 200L)
            val splitMs = (start + ((end - start) * ratio).toLong()).coerceIn(start + 100L, end - 100L)
            result.add(cue.copy(endTimeMs = splitMs, text = part1))
            result.add(
              cue.copy(
                id = "split_${UUID.randomUUID().toString().take(8)}",
                startTimeMs = splitMs,
                endTimeMs = end,
                text = part2,
              )
            )
          } else {
            val splitMs = cue.startTimeMs + 1_500L
            result.add(cue.copy(text = part1))
            result.add(
              cue.copy(
                id = "split_${UUID.randomUUID().toString().take(8)}",
                startTimeMs = splitMs,
                endTimeMs = null,
                text = part2,
                rawTimestampTag = "[split]",
              )
            )
          }
          diffs.add(
            ToolDiffRow(
              rowNumber = idx + 1,
              changeKind = "PECAH BARIS",
              beforeText = cue.text,
              afterText = "$part1  ||  $part2",
            )
          )
        } else {
          result.add(cue)
        }
      } else {
        result.add(cue)
      }
    }

    val reindexed = result.mapIndexed { idx, cue -> cue.copy(originalIndex = idx + 1) }
    return SubtitleToolPreview(
      toolName = "Pecah Subtitle Panjang (> $threshold kar)",
      summary = "${diffs.size} subtitle dipecah menjadi 2 bagian seimbang.",
      originalDocument = document,
      updatedDocument = document.copy(cues = reindexed),
      diffRows = diffs,
    )
  }

  fun previewRemoveEmptyLinesAndCues(document: SubtitleDocument): SubtitleToolPreview {
    val isAss = document.format == SubtitleFormat.ASS || document.format == SubtitleFormat.SSA
    val diffs = mutableListOf<ToolDiffRow>()
    val kept = mutableListOf<SubtitleCue>()

    document.cues.forEachIndexed { idx, cue ->
      if (cue.text.isBlank()) {
        diffs.add(
          ToolDiffRow(
            rowNumber = idx + 1,
            changeKind = "HAPUS KOSONG",
            beforeText = "(Baris kosong)",
            afterText = "(Dihapus)",
          )
        )
      } else {
        val cleanedText =
          if (isAss) {
            cue.text.split("\\N").map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\\N")
          } else {
            cue.text.replace("\r\n", "\n").split("\n").map { it.trimEnd() }.filter { it.isNotBlank() }.joinToString("\n")
          }
        if (cleanedText != cue.text) {
          diffs.add(
            ToolDiffRow(
              rowNumber = idx + 1,
              changeKind = "RAPATKAN BARIS",
              beforeText = cue.text,
              afterText = cleanedText,
            )
          )
          kept.add(cue.copy(text = cleanedText))
        } else {
          kept.add(cue)
        }
      }
    }

    val reindexed = kept.mapIndexed { idx, cue -> cue.copy(originalIndex = idx + 1) }
    return SubtitleToolPreview(
      toolName = "Hapus Baris Kosong",
      summary = "${diffs.size} baris kosong / jeda baris berlebih dibersihkan.",
      originalDocument = document,
      updatedDocument = document.copy(cues = reindexed),
      diffRows = diffs,
    )
  }

  fun inspectLongSubtitles(
    document: SubtitleDocument,
    maxCharsPerLine: Int = 42,
    maxLinesPerCue: Int = 2,
    maxCharsPerSecond: Double = 25.0,
  ): LongSubtitleReport {
    val flagged = mutableListOf<LongCueDetail>()
    document.cues.forEachIndexed { idx, cue ->
      val visible = SubtitlePreviewResolver.formatTextForOverlay(document.format, cue.text)
      val lines = visible.split("\n")
      val maxLineLen = lines.maxOfOrNull { it.length } ?: 0
      val totalChars = visible.replace("\n", "").length
      val durationSec =
        if (document.format.usesIntervalTimestamps && cue.endTimeMs != null && cue.endTimeMs > cue.startTimeMs) {
          (cue.endTimeMs - cue.startTimeMs) / 1000.0
        } else null
      val cps = if (durationSec != null && durationSec > 0.0) totalChars / durationSec else null

      val reasons = mutableListOf<String>()
      if (maxLineLen > maxCharsPerLine) {
        reasons.add("$maxLineLen kar/baris (> $maxCharsPerLine)")
      }
      if (lines.size > maxLinesPerCue) {
        reasons.add("${lines.size} baris (> $maxLinesPerCue)")
      }
      if (cps != null && cps > maxCharsPerSecond && totalChars > 10) {
        reasons.add(String.format(java.util.Locale.US, "%.1f kar/dtk (> %.0f)", cps, maxCharsPerSecond))
      }

      if (reasons.isNotEmpty()) {
        flagged.add(
          LongCueDetail(
            cueId = cue.id,
            rowNumber = idx + 1,
            maxLineLength = maxLineLen,
            lineCount = lines.size,
            totalChars = totalChars,
            charsPerSecond = cps,
            reason = reasons.joinToString(" • "),
            textPreview = visible.replace("\n", " / "),
          )
        )
      }
    }

    return LongSubtitleReport(
      checkedCount = document.cues.size,
      maxCharsPerLineLimit = maxCharsPerLine,
      maxLinesLimit = maxLinesPerCue,
      flaggedCues = flagged,
    )
  }

  fun supportsTimestampFormatOption(format: SubtitleFormat): Boolean =
    format == SubtitleFormat.LRC || format == SubtitleFormat.VTT

  fun previewTimestampFormatChange(
    document: SubtitleDocument,
    lrcThreeDigitMillis: Boolean? = document.lrcThreeDigitMillis,
    vttCompactTimestamps: Boolean = document.vttCompactTimestamps,
  ): SubtitleToolPreview {
    if (!supportsTimestampFormatOption(document.format)) {
      return SubtitleToolPreview(
        toolName = "Format Timestamp",
        summary = "${document.format.displayName} sudah menggunakan format timestamp baku standar.",
        originalDocument = document,
        updatedDocument = document,
        diffRows = emptyList(),
      )
    }

    val updated =
      document.copy(
        lrcThreeDigitMillis = if (document.format == SubtitleFormat.LRC) lrcThreeDigitMillis else null,
        vttCompactTimestamps = if (document.format == SubtitleFormat.VTT) vttCompactTimestamps else false,
      )

    val diffs =
      document.cues.take(5).mapIndexed { idx, cue ->
        val beforeTs =
          when (document.format) {
            SubtitleFormat.LRC ->
              TimestampFormatter.formatLrcTimestamp(
                cue.startTimeMs,
                threeDigitMillis = document.lrcThreeDigitMillis ?: (cue.startTimeMs % 10L != 0L),
              )
            SubtitleFormat.VTT ->
              TimestampFormatter.formatVttTimestamp(cue.startTimeMs, compact = document.vttCompactTimestamps)
            else -> ""
          }
        val afterTs =
          when (document.format) {
            SubtitleFormat.LRC ->
              TimestampFormatter.formatLrcTimestamp(
                cue.startTimeMs,
                threeDigitMillis = lrcThreeDigitMillis ?: (cue.startTimeMs % 10L != 0L),
              )
            SubtitleFormat.VTT ->
              TimestampFormatter.formatVttTimestamp(cue.startTimeMs, compact = vttCompactTimestamps)
            else -> ""
          }
        ToolDiffRow(
          rowNumber = idx + 1,
          changeKind = "FORMAT WAKTU",
          beforeText = "$beforeTs ${cue.text.take(32)}",
          afterText = "$afterTs ${cue.text.take(32)}",
        )
      }

    val summary =
      when (document.format) {
        SubtitleFormat.LRC ->
          when (lrcThreeDigitMillis) {
            true -> "Format LRC diatur ke presisi 3 digit milidetik ([mm:ss.xxx])."
            false -> "Format LRC diatur ke standar 2 digit sentidetik ([mm:ss.xx])."
            null -> "Format LRC dikembalikan ke deteksi otomatis."
          }
        SubtitleFormat.VTT ->
          if (vttCompactTimestamps) "Format VTT menggunakan MM:SS.mmm untuk durasi di bawah 1 jam."
          else "Format VTT menggunakan HH:MM:SS.mmm lengkap."
        else -> "Format timestamp diperbarui."
      }

    return SubtitleToolPreview(
      toolName = "Pengaturan Format Timestamp",
      summary = summary,
      originalDocument = document,
      updatedDocument = updated,
      diffRows = diffs,
    )
  }

  private fun wrapCueText(
    rawText: String,
    maxCharsPerLine: Int,
    format: SubtitleFormat,
    lineSep: String,
  ): String {
    val isAss = format == SubtitleFormat.ASS || format == SubtitleFormat.SSA
    // Pertahankan tag override ASS di awal teks tanpa memecahnya
    val leadingTags =
      if (isAss) {
        Regex("""^(\{[^}]*\})+""").find(rawText)?.value.orEmpty()
      } else ""
    val body = rawText.removePrefix(leadingTags)
    val singleLine =
      if (isAss) body.replace("\\N", " ").replace("\\n", " ")
      else body.replace("\r\n", " ").replace("\n", " ")
    val words = singleLine.trim().split(Regex("""\s+""")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return rawText

    val lines = mutableListOf<String>()
    val current = StringBuilder()
    for (word in words) {
      val wordVisibleLen = visibleLength(word, format)
      val curVisibleLen = visibleLength(current.toString(), format)
      if (current.isEmpty()) {
        current.append(word)
      } else if (curVisibleLen + 1 + wordVisibleLen <= maxCharsPerLine) {
        current.append(' ').append(word)
      } else {
        lines.add(current.toString())
        current.clear()
        current.append(word)
      }
    }
    if (current.isNotEmpty()) {
      lines.add(current.toString())
    }
    return leadingTags + lines.joinToString(lineSep)
  }

  private fun splitTextIntoTwoBalancedParts(
    rawText: String,
    isAss: Boolean,
  ): Pair<String, String>? {
    val sep = if (isAss) "\\N" else "\n"
    val existingLines =
      if (isAss) rawText.replace("\\n", "\\N").split("\\N")
      else rawText.replace("\r\n", "\n").split("\n")

    if (existingLines.size >= 2) {
      val mid = existingLines.size / 2
      val first = existingLines.take(mid).joinToString(sep).trim()
      val second = existingLines.drop(mid).joinToString(sep).trim()
      if (first.isNotEmpty() && second.isNotEmpty()) return first to second
    }

    val leadingTags =
      if (isAss) Regex("""^(\{[^}]*\})+""").find(rawText)?.value.orEmpty() else ""
    val words = rawText.removePrefix(leadingTags).trim().split(Regex("""\s+""")).filter { it.isNotEmpty() }
    if (words.size < 2) return null

    val totalChars = words.sumOf { it.length + 1 }
    var running = 0
    var splitIdx = 1
    var bestDiff = Int.MAX_VALUE
    for (i in 1 until words.size) {
      running += words[i - 1].length + 1
      val diff = kotlin.math.abs((totalChars / 2) - running)
      if (diff < bestDiff) {
        bestDiff = diff
        splitIdx = i
      }
    }
    val part1 = leadingTags + words.take(splitIdx).joinToString(" ")
    val part2 = leadingTags + words.drop(splitIdx).joinToString(" ")
    return if (part1.isNotBlank() && part2.isNotBlank()) part1 to part2 else null
  }

  private fun visibleLength(text: String, format: SubtitleFormat): Int {
    val stripped =
      if (format == SubtitleFormat.ASS || format == SubtitleFormat.SSA) {
        ASS_TAG_REGEX.replace(text, "")
      } else text
    return stripped.length
  }

  private fun countOccurrences(haystack: String, needle: String, ignoreCase: Boolean): Int {
    if (needle.isEmpty()) return 0
    var count = 0
    var index = 0
    while (true) {
      val found = haystack.indexOf(needle, startIndex = index, ignoreCase = ignoreCase)
      if (found < 0) break
      count++
      index = found + needle.length
    }
    return count
  }
}
