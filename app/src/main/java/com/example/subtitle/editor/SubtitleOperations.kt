package com.example.subtitle.editor

import com.example.subtitle.model.SubtitleCue
import com.example.subtitle.model.SubtitleDocument
import com.example.subtitle.model.SubtitleFormat
import java.util.UUID

data class SyncPreviewItem(
  val rowNumber: Int,
  val originalStartMs: Long,
  val originalEndMs: Long?,
  val newStartMs: Long,
  val newEndMs: Long?,
  val text: String,
  val wouldBecomeNegative: Boolean,
)

data class SyncPreviewSummary(
  val affectedCount: Int,
  val negativeCount: Int,
  val samples: List<SyncPreviewItem>,
)

data class ValidationReport(
  val invalidCueMessages: Map<String, String> = emptyMap(),
  val overlapCueMessages: Map<String, String> = emptyMap(),
) {
  val invalidCount: Int
    get() = invalidCueMessages.size

  val overlapCount: Int
    get() = overlapCueMessages.size

  val totalIssueCount: Int
    get() = (invalidCueMessages.keys + overlapCueMessages.keys).distinct().size
}

data class FindReplaceResult(
  val document: SubtitleDocument,
  val replacedCount: Int,
)

/**
 * Mesin operasi murni (immutable) untuk fitur editor dan sinkronisasi Phase 2.
 * Seluruh operasi mempertahankan metadata LRC dan tidak pernah mengubah teks saat sinkronisasi.
 */
object SubtitleOperations {

  fun validateDocument(document: SubtitleDocument): ValidationReport {
    val invalidMap = mutableMapOf<String, String>()
    val overlapMap = mutableMapOf<String, String>()

    document.cues.forEach { cue ->
      if (cue.hasError && !cue.errorMessage.isNullOrBlank()) {
        invalidMap[cue.id] = cue.errorMessage
      } else if (cue.startTimeMs < 0L) {
        invalidMap[cue.id] = "Timestamp tidak boleh negatif."
      } else if (document.format.usesIntervalTimestamps) {
        val end = cue.endTimeMs
        if (end == null || end < cue.startTimeMs) {
          invalidMap[cue.id] = "Waktu selesai lebih kecil dari waktu mulai."
        }
      }
    }

    // Deteksi overlap untuk seluruh format berbasis interval waktu (SRT, VTT, ASS, SSA, MicroDVD, SubViewer)
    if (document.format.usesIntervalTimestamps && document.cues.size >= 2) {
      val validSorted =
        document.cues
          .mapIndexed { idx, cue -> idx to cue }
          .filter { (_, cue) -> !invalidMap.containsKey(cue.id) && cue.endTimeMs != null }
          .sortedWith(compareBy<Pair<Int, SubtitleCue>> { it.second.startTimeMs }.thenBy { it.first })

      for (i in 0 until validSorted.lastIndex) {
        val (idxA, cueA) = validSorted[i]
        val (idxB, cueB) = validSorted[i + 1]
        val endA = cueA.endTimeMs ?: continue
        if (endA > cueB.startTimeMs) {
          val overlapMs = endA - cueB.startTimeMs
          overlapMap[cueA.id] =
            "Tumpang tindih ${overlapMs} ms dengan baris #${idxB + 1}."
          overlapMap.putIfAbsent(
            cueB.id,
            "Tumpang tindih ${overlapMs} ms dengan baris #${idxA + 1}.",
          )
        }
      }
    } else if (document.format == SubtitleFormat.LRC && document.cues.size >= 2) {
      // Pada LRC, deteksi timestamp identik yang bentrok jika teks berbeda
      val validCues = document.cues.filter { !invalidMap.containsKey(it.id) }
      for (i in 0 until validCues.lastIndex) {
        val a = validCues[i]
        val b = validCues[i + 1]
        if (a.startTimeMs == b.startTimeMs) {
          overlapMap[a.id] = "Timestamp LRC sama dengan baris berikutnya."
          overlapMap.putIfAbsent(b.id, "Timestamp LRC sama dengan baris sebelumnya.")
        }
      }
    }

    return ValidationReport(
      invalidCueMessages = invalidMap,
      overlapCueMessages = overlapMap,
    )
  }

  fun addCueAfter(
    document: SubtitleDocument,
    afterCueId: String?,
    defaultText: String = "Baris subtitle baru",
  ): Pair<SubtitleDocument, String> {
    val newId = "cue_${UUID.randomUUID().toString().take(8)}"
    val currentCues = document.cues
    val insertIndex =
      if (afterCueId == null) currentCues.size
      else {
        val found = currentCues.indexOfFirst { it.id == afterCueId }
        if (found >= 0) found + 1 else currentCues.size
      }

    val prevCue = currentCues.getOrNull(insertIndex - 1)
    val startMs =
      when {
        prevCue == null -> 0L
        document.format.usesIntervalTimestamps ->
          ((prevCue.endTimeMs ?: (prevCue.startTimeMs + 2000L)) + 100L).coerceAtLeast(0L)
        else -> (prevCue.startTimeMs + 2000L).coerceAtLeast(0L)
      }
    val endMs = if (document.format.usesIntervalTimestamps) startMs + 2000L else null

    val newCue =
      SubtitleCue(
        id = newId,
        originalIndex = insertIndex + 1,
        startTimeMs = startMs,
        endTimeMs = endMs,
        text = defaultText,
        rawTimestampTag = if (document.format == SubtitleFormat.LRC) "[new]" else null,
      )

    val mutable = currentCues.toMutableList()
    mutable.add(insertIndex, newCue)
    val finalCues = normalizeOrdering(document.format, mutable)
    return document.copy(cues = finalCues) to newId
  }

  fun deleteCue(document: SubtitleDocument, cueId: String): Pair<SubtitleDocument, String?> {
    val idx = document.cues.indexOfFirst { it.id == cueId }
    if (idx == -1) return document to null
    val remaining = document.cues.filterNot { it.id == cueId }
    val normalized = normalizeOrdering(document.format, remaining)
    val nextSelectedId =
      normalized.getOrNull(idx.coerceAtMost((normalized.size - 1).coerceAtLeast(0)))?.id
    return document.copy(cues = normalized) to nextSelectedId
  }

  fun splitCue(
    document: SubtitleDocument,
    cueId: String,
    firstText: String,
    secondText: String,
    splitTimeMs: Long,
  ): Pair<SubtitleDocument, String?> {
    val idx = document.cues.indexOfFirst { it.id == cueId }
    if (idx == -1) return document to null
    val target = document.cues[idx]

    val safeSplit = splitTimeMs.coerceAtLeast(target.startTimeMs)
    val firstCue: SubtitleCue
    val secondCueId = "cue_split_${UUID.randomUUID().toString().take(8)}"
    val secondCue: SubtitleCue

    if (document.format.usesIntervalTimestamps) {
      val origEnd = (target.endTimeMs ?: (target.startTimeMs + 2000L)).coerceAtLeast(target.startTimeMs)
      val clampedSplit = safeSplit.coerceIn(target.startTimeMs, origEnd)
      firstCue =
        target.copy(
          endTimeMs = clampedSplit,
          text = firstText.trim(),
          hasError = firstText.isBlank(),
          errorMessage = if (firstText.isBlank()) "Teks subtitle kosong." else null,
        )
      secondCue =
        SubtitleCue(
          id = secondCueId,
          originalIndex = idx + 2,
          startTimeMs = clampedSplit,
          endTimeMs = origEnd,
          text = secondText.trim(),
          hasError = secondText.isBlank(),
          errorMessage = if (secondText.isBlank()) "Teks subtitle kosong." else null,
        )
    } else {
      val lrcSplit =
        if (safeSplit <= target.startTimeMs) target.startTimeMs + 1000L else safeSplit
      firstCue =
        target.copy(
          text = firstText.trim(),
          rawTimestampTag = target.rawTimestampTag ?: "[split]",
          hasError = firstText.isBlank(),
          errorMessage = if (firstText.isBlank()) "Teks lirik kosong." else null,
        )
      secondCue =
        SubtitleCue(
          id = secondCueId,
          originalIndex = idx + 2,
          startTimeMs = lrcSplit,
          endTimeMs = null,
          text = secondText.trim(),
          rawTimestampTag = "[split]",
          hasError = secondText.isBlank(),
          errorMessage = if (secondText.isBlank()) "Teks lirik kosong." else null,
        )
    }

    val mutable = document.cues.toMutableList()
    mutable[idx] = firstCue
    mutable.add(idx + 1, secondCue)
    val normalized = normalizeOrdering(document.format, mutable)
    return document.copy(cues = normalized) to firstCue.id
  }

  fun mergeWithNext(
    document: SubtitleDocument,
    cueId: String,
    joinWithNewline: Boolean = document.format.usesIntervalTimestamps,
  ): SubtitleDocument {
    val idx = document.cues.indexOfFirst { it.id == cueId }
    if (idx == -1 || idx >= document.cues.lastIndex) return document

    val first = document.cues[idx]
    val second = document.cues[idx + 1]
    val separator =
      when {
        document.format == SubtitleFormat.ASS || document.format == SubtitleFormat.SSA -> "\\N"
        joinWithNewline -> "\n"
        else -> " "
      }
    val combinedText =
      listOf(first.text.trim(), second.text.trim())
        .filter { it.isNotEmpty() }
        .joinToString(separator)

    val mergedEndMs =
      if (document.format.usesIntervalTimestamps) {
        maxOf(
          first.endTimeMs ?: first.startTimeMs,
          second.endTimeMs ?: second.startTimeMs,
        )
      } else null

    val mergedCue =
      first.copy(
        startTimeMs = minOf(first.startTimeMs, second.startTimeMs),
        endTimeMs = mergedEndMs,
        text = combinedText,
        hasError = combinedText.isBlank(),
        errorMessage = if (combinedText.isBlank()) "Teks subtitle kosong." else null,
      )

    val mutable = document.cues.toMutableList()
    mutable[idx] = mergedCue
    mutable.removeAt(idx + 1)
    return document.copy(cues = normalizeOrdering(document.format, mutable))
  }

  fun findMatchingCueIds(
    document: SubtitleDocument,
    query: String,
    ignoreCase: Boolean = true,
  ): List<String> {
    if (query.isBlank()) return emptyList()
    return document.cues
      .filter { it.text.contains(query, ignoreCase = ignoreCase) }
      .map { it.id }
  }

  fun replaceInCue(
    document: SubtitleDocument,
    cueId: String,
    findQuery: String,
    replacement: String,
    ignoreCase: Boolean = true,
  ): FindReplaceResult {
    if (findQuery.isEmpty()) return FindReplaceResult(document, 0)
    var count = 0
    val updatedCues =
      document.cues.map { cue ->
        if (cue.id == cueId && cue.text.contains(findQuery, ignoreCase = ignoreCase)) {
          val newText = cue.text.replace(findQuery, replacement, ignoreCase = ignoreCase)
          if (newText != cue.text) count++
          cue.copy(
            text = newText,
            hasError = newText.isBlank(),
            errorMessage = if (newText.isBlank()) "Teks subtitle kosong." else null,
          )
        } else {
          cue
        }
      }
    return FindReplaceResult(document.copy(cues = updatedCues), count)
  }

  fun replaceAll(
    document: SubtitleDocument,
    findQuery: String,
    replacement: String,
    ignoreCase: Boolean = true,
  ): FindReplaceResult {
    if (findQuery.isEmpty()) return FindReplaceResult(document, 0)
    var count = 0
    val updatedCues =
      document.cues.map { cue ->
        if (cue.text.contains(findQuery, ignoreCase = ignoreCase)) {
          val newText = cue.text.replace(findQuery, replacement, ignoreCase = ignoreCase)
          if (newText != cue.text) count++
          cue.copy(
            text = newText,
            hasError = newText.isBlank(),
            errorMessage = if (newText.isBlank()) "Teks subtitle kosong." else null,
          )
        } else {
          cue
        }
      }
    return FindReplaceResult(document.copy(cues = updatedCues), count)
  }

  /**
   * Pratinjau perubahan Global Sync atau Range Sync (1-based inclusive [startRow..endRow]).
   */
  fun previewShift(
    document: SubtitleDocument,
    deltaMs: Long,
    startRowOneBased: Int = 1,
    endRowOneBased: Int = document.cues.size,
  ): SyncPreviewSummary {
    if (document.cues.isEmpty()) {
      return SyncPreviewSummary(affectedCount = 0, negativeCount = 0, samples = emptyList())
    }
    val safeStart = startRowOneBased.coerceIn(1, document.cues.size)
    val safeEnd = endRowOneBased.coerceIn(safeStart, document.cues.size)

    var affected = 0
    var negative = 0
    val previewItems = mutableListOf<SyncPreviewItem>()

    for (row in safeStart..safeEnd) {
      val cue = document.cues[row - 1]
      if (!isShiftableCue(cue)) continue
      affected++
      val rawNewStart = cue.startTimeMs + deltaMs
      val rawNewEnd = cue.endTimeMs?.let { it + deltaMs }
      val isNeg = rawNewStart < 0L || (rawNewEnd != null && rawNewEnd < 0L)
      if (isNeg) negative++
      if (previewItems.size < 6) {
        previewItems.add(
          SyncPreviewItem(
            rowNumber = row,
            originalStartMs = cue.startTimeMs,
            originalEndMs = cue.endTimeMs,
            newStartMs = rawNewStart.coerceAtLeast(0L),
            newEndMs = rawNewEnd?.coerceAtLeast(rawNewStart.coerceAtLeast(0L)),
            text = cue.text,
            wouldBecomeNegative = isNeg,
          )
        )
      }
    }

    return SyncPreviewSummary(
      affectedCount = affected,
      negativeCount = negative,
      samples = previewItems,
    )
  }

  fun applyGlobalShift(
    document: SubtitleDocument,
    deltaMs: Long,
    clampNegativeToZero: Boolean = true,
  ): SubtitleDocument {
    if (document.cues.isEmpty() || deltaMs == 0L) return document
    return applyRangeShift(
      document = document,
      startRowOneBased = 1,
      endRowOneBased = document.cues.size,
      deltaMs = deltaMs,
      clampNegativeToZero = clampNegativeToZero,
    )
  }

  /**
   * Menggeser waktu hanya pada rentang baris [startRowOneBased..endRowOneBased] (inklusif).
   * Baris di luar rentang dijamin 100% tidak berubah, dan teks subtitle tidak pernah disentuh.
   */
  fun applyRangeShift(
    document: SubtitleDocument,
    startRowOneBased: Int,
    endRowOneBased: Int,
    deltaMs: Long,
    clampNegativeToZero: Boolean = true,
  ): SubtitleDocument {
    if (document.cues.isEmpty() || deltaMs == 0L) return document
    val safeStart = startRowOneBased.coerceIn(1, document.cues.size)
    val safeEnd = endRowOneBased.coerceIn(safeStart, document.cues.size)

    val updatedCues =
      document.cues.mapIndexed { idx, cue ->
        val rowNum = idx + 1
        if (rowNum in safeStart..safeEnd && isShiftableCue(cue)) {
          val shiftedStart = cue.startTimeMs + deltaMs
          val newStart = if (clampNegativeToZero) shiftedStart.coerceAtLeast(0L) else shiftedStart

          val newEnd =
            if (document.format.usesIntervalTimestamps) {
              val duration =
                ((cue.endTimeMs ?: (cue.startTimeMs + 2000L)) - cue.startTimeMs).coerceAtLeast(0L)
              if (shiftedStart < 0L && clampNegativeToZero) {
                // Pertahankan akhir agar tetap valid jika mulai dijepit ke 0, atau geser konsisten
                ((cue.endTimeMs ?: (cue.startTimeMs + duration)) + deltaMs).coerceAtLeast(newStart)
              } else {
                newStart + duration
              }
            } else {
              null
            }

          // Penting: Jangan pernah mengubah cue.text ketika sinkronisasi!
          cue.copy(
            startTimeMs = newStart,
            endTimeMs = newEnd,
          )
        } else {
          cue
        }
      }

    // Untuk Range Sync, pertahankan posisi baris agar baris luar rentang tidak bergeser indeksnya;
    // untuk LRC hanya re-index tanpa mengubah posisi baris luar rentang jika masih terurut.
    return document.copy(cues = updatedCues)
  }

  private fun isShiftableCue(cue: SubtitleCue): Boolean {
    // Jangan menggeser baris LRC yang memang tidak memiliki timestamp asli
    if (cue.hasError && cue.rawTimestampTag == null && cue.endTimeMs == null && cue.startTimeMs == 0L && cue.rawSource != null) {
      return false
    }
    return true
  }

  private fun normalizeOrdering(
    format: SubtitleFormat,
    cues: List<SubtitleCue>,
  ): List<SubtitleCue> {
    val ordered =
      if (format == SubtitleFormat.LRC) {
        cues.sortedWith(compareBy<SubtitleCue> { it.startTimeMs }.thenBy { it.originalIndex })
      } else {
        cues
      }
    return ordered.mapIndexed { idx, cue -> cue.copy(originalIndex = idx + 1) }
  }
}
