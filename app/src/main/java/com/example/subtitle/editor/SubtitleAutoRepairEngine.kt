package com.example.subtitle.editor

import com.example.subtitle.model.SubtitleCue
import com.example.subtitle.model.SubtitleDocument
import com.example.subtitle.model.SubtitleFormat
import com.example.subtitle.parser.SubtitleEncodingHelper
import com.example.subtitle.parser.TimestampFormatter

enum class RepairIssueType(
  val title: String,
  val defaultRecommendation: String,
) {
  INVALID_TIMESTAMP(
    title = "Timestamp Tidak Valid / Terbalik",
    defaultRecommendation = "Perbaiki waktu selesai terbalik atau isi durasi standar 2 detik tanpa mengubah teks.",
  ),
  OUT_OF_ORDER(
    title = "Urutan Subtitle Tidak Kronologis",
    defaultRecommendation = "Urutkan kembali baris berdasarkan waktu mulai secara kronologis.",
  ),
  NEGATIVE_TIMESTAMP(
    title = "Timestamp Negatif",
    defaultRecommendation = "Jepit timestamp negatif ke 00:00:00,000.",
  ),
  EMPTY_TEXT(
    title = "Baris Subtitle Kosong",
    defaultRecommendation = "Hapus baris yang tidak memiliki teks dialog/lirik.",
  ),
  DUPLICATE_CUE(
    title = "Subtitle Duplikat",
    defaultRecommendation = "Hapus baris duplikat yang memiliki waktu dan teks identik.",
  ),
  DURATION_TOO_SHORT(
    title = "Durasi Terlalu Pendek (< 0.5 detik)",
    defaultRecommendation = "Perpanjang durasi minimal agar nyaman dibaca tanpa menabrak baris berikutnya.",
  ),
  DURATION_TOO_LONG(
    title = "Durasi Terlalu Panjang (> 10 detik)",
    defaultRecommendation = "Batasi durasi maksimal menjadi 7 detik.",
  ),
  OVERLAPPING_CUES(
    title = "Subtitle Saling Bertumpuk",
    defaultRecommendation = "Pangkas waktu selesai baris sebelumnya agar tidak tumpang tindih.",
  ),
  OUT_OF_MEDIA_DURATION(
    title = "Subtitle Di Luar Durasi Media",
    defaultRecommendation = "Sesuaikan timestamp agar berada di dalam durasi video/audio.",
  ),
  ENCODING_ISSUE(
    title = "Masalah Encoding Teks",
    defaultRecommendation = "Bersihkan karakter rusak/kontrol dan pulihkan mojibake UTF-8 tanpa mengubah makna teks.",
  ),
  SRT_SEQUENCE_INCONSISTENT(
    title = "Nomor Urut SRT Tidak Konsisten",
    defaultRecommendation = "Susun ulang penomoran blok SRT secara berurutan (1, 2, 3, ...).",
  ),
}

enum class IssueSeverity {
  ERROR,
  WARNING,
  INFO,
}

data class AutoRepairIssue(
  val id: String,
  val type: RepairIssueType,
  val severity: IssueSeverity,
  val title: String,
  val description: String,
  val affectedRowNumbers: List<Int>,
  val recommendation: String,
  val canAutoFix: Boolean,
  val fixActionLabel: String,
)

data class RepairDiffRow(
  val rowNumber: Int,
  val changeKind: String, // "DIPERBAIKI", "DIHAPUS", "DIURUTKAN"
  val beforeSummary: String,
  val afterSummary: String,
  val textPreview: String,
)

data class AutoRepairReport(
  val checkedCueCount: Int,
  val issues: List<AutoRepairIssue>,
  val exportLossWarnings: List<String> = emptyList(),
) {
  val totalIssueCount: Int
    get() = issues.size

  val totalAffectedRows: Int
    get() = issues.flatMap { it.affectedRowNumbers }.distinct().size

  val autoFixableIssueIds: Set<String>
    get() = issues.filter { it.canAutoFix }.map { it.id }.toSet()
}

data class AutoRepairPreview(
  val originalDocument: SubtitleDocument,
  val repairedDocument: SubtitleDocument,
  val beforeAfterRows: List<RepairDiffRow>,
  val postRepairReport: AutoRepairReport,
  val appliedIssueTitles: List<String>,
  val lossWarnings: List<String>,
)

/**
 * Mesin pemeriksaan dan perbaikan otomatis offline SubLish (Phase 4).
 * Tidak pernah mengubah isi dialog, makna terjemahan, tag ASS/SSA, atau metadata LRC.
 */
object SubtitleAutoRepairEngine {

  private const val MIN_DURATION_MS = 500L
  private const val TARGET_MIN_DURATION_MS = 1_500L
  private const val MAX_DURATION_MS = 10_000L
  private const val TARGET_MAX_DURATION_MS = 7_000L

  fun inspect(
    document: SubtitleDocument,
    mediaDurationMs: Long = 0L,
  ): AutoRepairReport {
    val issues = mutableListOf<AutoRepairIssue>()
    val cues = document.cues
    val isInterval = document.format.usesIntervalTimestamps

    // 1. Timestamp tidak valid atau salah format
    val invalidRows = mutableListOf<Int>()
    var hasFixableInvalid = false
    cues.forEachIndexed { idx, cue ->
      val isSeqOnlyErr =
        cue.hasError && cue.errorMessage?.contains("Nomor urut", ignoreCase = true) == true
      val isEmptyOnlyErr =
        cue.hasError && cue.errorMessage?.contains("kosong", ignoreCase = true) == true
      val invalidEnd = isInterval && (cue.endTimeMs == null || cue.endTimeMs < cue.startTimeMs)
      val nonSeqError = cue.hasError && !isSeqOnlyErr && !isEmptyOnlyErr
      if (nonSeqError || invalidEnd) {
        invalidRows.add(idx + 1)
        if (invalidEnd || (cue.startTimeMs > 0L || (cue.endTimeMs ?: 0L) > 0L)) {
          hasFixableInvalid = true
        }
      }
    }
    if (invalidRows.isNotEmpty()) {
      issues.add(
        AutoRepairIssue(
          id = RepairIssueType.INVALID_TIMESTAMP.name,
          type = RepairIssueType.INVALID_TIMESTAMP,
          severity = IssueSeverity.ERROR,
          title = RepairIssueType.INVALID_TIMESTAMP.title,
          description = "${invalidRows.size} baris memiliki format timestamp rusak atau waktu selesai lebih kecil dari waktu mulai.",
          affectedRowNumbers = invalidRows,
          recommendation =
            if (hasFixableInvalid) {
              "Perbaiki waktu terbalik/hilang secara otomatis; baris rusak total tetap ditandai untuk edit manual."
            } else {
              "Timestamp mentah tidak dapat dipulihkan otomatis. Edit timestamp baris terkait secara manual di editor."
            },
          canAutoFix = hasFixableInvalid,
          fixActionLabel = "Perbaiki Waktu Terbalik",
        )
      )
    }

    // 2. Timestamp negatif
    val negativeRows = mutableListOf<Int>()
    cues.forEachIndexed { idx, cue ->
      val negTime = cue.startTimeMs < 0L || (cue.endTimeMs != null && cue.endTimeMs < 0L)
      val negFrame = (cue.startFrame ?: 0L) < 0L || (cue.endFrame ?: 0L) < 0L
      if (negTime || negFrame) {
        negativeRows.add(idx + 1)
      }
    }
    if (negativeRows.isNotEmpty()) {
      issues.add(
        AutoRepairIssue(
          id = RepairIssueType.NEGATIVE_TIMESTAMP.name,
          type = RepairIssueType.NEGATIVE_TIMESTAMP,
          severity = IssueSeverity.ERROR,
          title = RepairIssueType.NEGATIVE_TIMESTAMP.title,
          description = "${negativeRows.size} baris memiliki timestamp bernilai negatif.",
          affectedRowNumbers = negativeRows,
          recommendation = RepairIssueType.NEGATIVE_TIMESTAMP.defaultRecommendation,
          canAutoFix = true,
          fixActionLabel = "Jepit ke 00:00",
        )
      )
    }

    // 3. Subtitle tidak berurutan
    val outOfOrderRows = mutableListOf<Int>()
    var maxSeenStart = Long.MIN_VALUE
    cues.forEachIndexed { idx, cue ->
      if (!isUnparsedTimeError(cue)) {
        if (cue.startTimeMs < maxSeenStart) {
          outOfOrderRows.add(idx + 1)
        } else {
          maxSeenStart = cue.startTimeMs
        }
      }
    }
    if (outOfOrderRows.isNotEmpty()) {
      issues.add(
        AutoRepairIssue(
          id = RepairIssueType.OUT_OF_ORDER.name,
          type = RepairIssueType.OUT_OF_ORDER,
          severity = IssueSeverity.WARNING,
          title = RepairIssueType.OUT_OF_ORDER.title,
          description = "${outOfOrderRows.size} baris muncul lebih awal dari baris sebelumnya (urutan waktu terbalik).",
          affectedRowNumbers = outOfOrderRows,
          recommendation = RepairIssueType.OUT_OF_ORDER.defaultRecommendation,
          canAutoFix = true,
          fixActionLabel = "Urutkan Kronologis",
        )
      )
    }

    // 4. Baris subtitle kosong
    val emptyRows =
      cues.mapIndexedNotNull { idx, cue ->
        if (cue.text.isBlank()) idx + 1 else null
      }
    if (emptyRows.isNotEmpty()) {
      issues.add(
        AutoRepairIssue(
          id = RepairIssueType.EMPTY_TEXT.name,
          type = RepairIssueType.EMPTY_TEXT,
          severity = IssueSeverity.WARNING,
          title = RepairIssueType.EMPTY_TEXT.title,
          description = "Ditemukan ${emptyRows.size} baris tanpa teks dialog atau lirik.",
          affectedRowNumbers = emptyRows,
          recommendation = RepairIssueType.EMPTY_TEXT.defaultRecommendation,
          canAutoFix = true,
          fixActionLabel = "Hapus Baris Kosong",
        )
      )
    }

    // 5. Subtitle duplikat
    val seenKeys = mutableSetOf<Triple<Long, Long?, String>>()
    val duplicateRows = mutableListOf<Int>()
    cues.forEachIndexed { idx, cue ->
      val key = Triple(cue.startTimeMs, cue.endTimeMs, cue.text.trim())
      if (cue.text.isNotBlank() && !seenKeys.add(key)) {
        duplicateRows.add(idx + 1)
      }
    }
    if (duplicateRows.isNotEmpty()) {
      issues.add(
        AutoRepairIssue(
          id = RepairIssueType.DUPLICATE_CUE.name,
          type = RepairIssueType.DUPLICATE_CUE,
          severity = IssueSeverity.WARNING,
          title = RepairIssueType.DUPLICATE_CUE.title,
          description = "Ditemukan ${duplicateRows.size} baris duplikat dengan waktu dan teks identik.",
          affectedRowNumbers = duplicateRows,
          recommendation = RepairIssueType.DUPLICATE_CUE.defaultRecommendation,
          canAutoFix = true,
          fixActionLabel = "Hapus Duplikat",
        )
      )
    }

    // 6. Durasi terlalu pendek atau terlalu panjang (untuk format berinterval waktu)
    if (isInterval) {
      val needsFpsSkip =
        document.format == SubtitleFormat.MICRODVD_SUB && document.microDvdFps == null
      if (!needsFpsSkip) {
        val shortRows = mutableListOf<Int>()
        val longRows = mutableListOf<Int>()
        cues.forEachIndexed { idx, cue ->
          val end = cue.endTimeMs ?: return@forEachIndexed
          if (!cue.hasError && end >= cue.startTimeMs) {
            val dur = end - cue.startTimeMs
            if (dur < MIN_DURATION_MS) shortRows.add(idx + 1)
            if (dur > MAX_DURATION_MS) longRows.add(idx + 1)
          }
        }
        if (shortRows.isNotEmpty()) {
          issues.add(
            AutoRepairIssue(
              id = RepairIssueType.DURATION_TOO_SHORT.name,
              type = RepairIssueType.DURATION_TOO_SHORT,
              severity = IssueSeverity.INFO,
              title = RepairIssueType.DURATION_TOO_SHORT.title,
              description = "${shortRows.size} baris tampil kurang dari 500 ms sehingga sulit terbaca.",
              affectedRowNumbers = shortRows,
              recommendation = RepairIssueType.DURATION_TOO_SHORT.defaultRecommendation,
              canAutoFix = true,
              fixActionLabel = "Perpanjang Durasi",
            )
          )
        }
        if (longRows.isNotEmpty()) {
          issues.add(
            AutoRepairIssue(
              id = RepairIssueType.DURATION_TOO_LONG.name,
              type = RepairIssueType.DURATION_TOO_LONG,
              severity = IssueSeverity.INFO,
              title = RepairIssueType.DURATION_TOO_LONG.title,
              description = "${longRows.size} baris tampil lebih dari 10 detik.",
              affectedRowNumbers = longRows,
              recommendation = RepairIssueType.DURATION_TOO_LONG.defaultRecommendation,
              canAutoFix = true,
              fixActionLabel = "Batasi ke 7 Detik",
            )
          )
        }
      }
    }

    // 7. Subtitle saling bertumpuk
    val validation = SubtitleOperations.validateDocument(document)
    if (validation.overlapCueMessages.isNotEmpty()) {
      val overlapRows =
        cues.mapIndexedNotNull { idx, cue ->
          if (validation.overlapCueMessages.containsKey(cue.id)) idx + 1 else null
        }
      if (overlapRows.isNotEmpty()) {
        issues.add(
          AutoRepairIssue(
            id = RepairIssueType.OVERLAPPING_CUES.name,
            type = RepairIssueType.OVERLAPPING_CUES,
            severity = IssueSeverity.WARNING,
            title = RepairIssueType.OVERLAPPING_CUES.title,
            description = "${overlapRows.size} baris mengalami tumpang tindih waktu dengan baris berdekatan.",
            affectedRowNumbers = overlapRows,
            recommendation = RepairIssueType.OVERLAPPING_CUES.defaultRecommendation,
            canAutoFix = true,
            fixActionLabel = "Rapikan Overlap",
          )
        )
      }
    }

    // 8. Subtitle di luar durasi media
    if (mediaDurationMs > 0L) {
      val outOfMediaRows = mutableListOf<Int>()
      cues.forEachIndexed { idx, cue ->
        val end = cue.endTimeMs ?: cue.startTimeMs
        if (cue.startTimeMs >= mediaDurationMs || end > mediaDurationMs) {
          outOfMediaRows.add(idx + 1)
        }
      }
      if (outOfMediaRows.isNotEmpty()) {
        issues.add(
          AutoRepairIssue(
            id = RepairIssueType.OUT_OF_MEDIA_DURATION.name,
            type = RepairIssueType.OUT_OF_MEDIA_DURATION,
            severity = IssueSeverity.WARNING,
            title = RepairIssueType.OUT_OF_MEDIA_DURATION.title,
            description =
              "${outOfMediaRows.size} baris melewati durasi media (${TimestampFormatter.formatDisplayClock(mediaDurationMs)}).",
            affectedRowNumbers = outOfMediaRows,
            recommendation = RepairIssueType.OUT_OF_MEDIA_DURATION.defaultRecommendation,
            canAutoFix = true,
            fixActionLabel = "Sesuaikan ke Durasi Media",
          )
        )
      }
    }

    // 9. Encoding teks bermasalah
    val encodingRows = mutableListOf<Int>()
    cues.forEachIndexed { idx, cue ->
      if (SubtitleEncodingHelper.detectTextEncodingIssue(cue.text) != null) {
        encodingRows.add(idx + 1)
      }
    }
    if (document.hasEncodingIssue || encodingRows.isNotEmpty()) {
      val desc =
        document.encodingIssueDetail
          ?: "Terdeteksi karakter bermasalah atau mojibake pada ${encodingRows.size} baris teks."
      issues.add(
        AutoRepairIssue(
          id = RepairIssueType.ENCODING_ISSUE.name,
          type = RepairIssueType.ENCODING_ISSUE,
          severity = IssueSeverity.WARNING,
          title = RepairIssueType.ENCODING_ISSUE.title,
          description = desc,
          affectedRowNumbers = encodingRows.ifEmpty { listOf(1) },
          recommendation = RepairIssueType.ENCODING_ISSUE.defaultRecommendation,
          canAutoFix = true,
          fixActionLabel = "Pulihkan Encoding UTF-8",
        )
      )
    }

    // 10. Nomor urut SRT tidak konsisten
    if (document.format == SubtitleFormat.SRT) {
      val badSeqRows = mutableListOf<Int>()
      cues.forEachIndexed { idx, cue ->
        val seqMsg = cue.errorMessage?.contains("Nomor urut", ignoreCase = true) == true
        if (cue.originalIndex != idx + 1 || seqMsg) {
          badSeqRows.add(idx + 1)
        }
      }
      if (badSeqRows.isNotEmpty()) {
        issues.add(
          AutoRepairIssue(
            id = RepairIssueType.SRT_SEQUENCE_INCONSISTENT.name,
            type = RepairIssueType.SRT_SEQUENCE_INCONSISTENT,
            severity = IssueSeverity.INFO,
            title = RepairIssueType.SRT_SEQUENCE_INCONSISTENT.title,
            description = "${badSeqRows.size} blok SRT memiliki nomor urut tidak berurutan atau hilang.",
            affectedRowNumbers = badSeqRows,
            recommendation = RepairIssueType.SRT_SEQUENCE_INCONSISTENT.defaultRecommendation,
            canAutoFix = true,
            fixActionLabel = "Urutkan Nomor SRT",
          )
        )
      }
    }

    val exportWarnings = computeExportLossWarnings(document)
    return AutoRepairReport(
      checkedCueCount = cues.size,
      issues = issues,
      exportLossWarnings = exportWarnings,
    )
  }

  fun computeExportLossWarnings(document: SubtitleDocument): List<String> {
    val warnings = mutableListOf<String>()
    if (
      document.originalEncoding.contains("UTF-16", ignoreCase = true) ||
        document.originalEncoding.contains("1252", ignoreCase = true)
    ) {
      warnings.add(
        "File sumber menggunakan encoding ${document.originalEncoding}; hasil ekspor akan disimpan dalam UTF-8 standar."
      )
    }
    if (document.format == SubtitleFormat.MICRODVD_SUB && document.microDvdFps == null) {
      warnings.add(
        "FPS MicroDVD belum diatur; frame asli dipertahankan, namun hasil sinkronisasi berbasis milidetik belum dapat dikonversi ke nomor frame."
      )
    }
    if (document.formatLossWarnings.isNotEmpty()) {
      warnings.addAll(document.formatLossWarnings)
    }
    return warnings.distinct()
  }

  fun previewRepair(
    document: SubtitleDocument,
    selectedIssueIds: Set<String>,
    mediaDurationMs: Long = 0L,
  ): AutoRepairPreview {
    val initialReport = inspect(document, mediaDurationMs)
    val selectedIssues =
      initialReport.issues.filter { selectedIssueIds.contains(it.id) && it.canAutoFix }
    val repairedDoc = applyRepair(document, selectedIssueIds, mediaDurationMs)
    val postReport = inspect(repairedDoc, mediaDurationMs)

    val beforeAfter = buildDiffRows(document, repairedDoc)
    return AutoRepairPreview(
      originalDocument = document,
      repairedDocument = repairedDoc,
      beforeAfterRows = beforeAfter,
      postRepairReport = postReport,
      appliedIssueTitles = selectedIssues.map { it.title },
      lossWarnings = computeExportLossWarnings(repairedDoc),
    )
  }

  fun applyRepair(
    document: SubtitleDocument,
    selectedIssueIds: Set<String>,
    mediaDurationMs: Long = 0L,
  ): SubtitleDocument {
    if (selectedIssueIds.isEmpty()) return document

    var workingCues = document.cues.toList()
    var hasEncodingIssue = document.hasEncodingIssue
    var encodingIssueDetail = document.encodingIssueDetail
    val isInterval = document.format.usesIntervalTimestamps

    // 1. Perbaikan encoding teks
    if (selectedIssueIds.contains(RepairIssueType.ENCODING_ISSUE.name)) {
      workingCues =
        workingCues.map { cue ->
          val (fixedText, changes) = SubtitleEncodingHelper.repairTextEncoding(cue.text)
          if (changes > 0) cue.copy(text = fixedText) else cue
        }
      hasEncodingIssue = false
      encodingIssueDetail = null
    }

    // 2. Perbaikan timestamp negatif (hanya menyentuh baris yang benar-benar negatif agar tidak menimpa cue terbalik sebelum ditukar)
    if (selectedIssueIds.contains(RepairIssueType.NEGATIVE_TIMESTAMP.name)) {
      workingCues =
        workingCues.map { cue ->
          val hasNegative =
            cue.startTimeMs < 0L ||
              (cue.endTimeMs != null && cue.endTimeMs < 0L) ||
              (cue.startFrame ?: 0L) < 0L ||
              (cue.endFrame ?: 0L) < 0L
          if (!hasNegative) {
            cue
          } else {
            val safeStart = cue.startTimeMs.coerceAtLeast(0L)
            val safeEnd = cue.endTimeMs?.coerceAtLeast(safeStart)
            val safeStartFrame = cue.startFrame?.coerceAtLeast(0L)
            val safeEndFrame = cue.endFrame?.coerceAtLeast(safeStartFrame ?: 0L)
            cue.copy(
              startTimeMs = safeStart,
              endTimeMs = safeEnd,
              startFrame = safeStartFrame,
              endFrame = safeEndFrame,
            )
          }
        }
    }

    // 3. Perbaikan timestamp tidak valid / terbalik
    if (selectedIssueIds.contains(RepairIssueType.INVALID_TIMESTAMP.name)) {
      workingCues =
        workingCues.map { cue ->
          if (isInterval) {
            val end = cue.endTimeMs
            when {
              end == null -> {
                cue.copy(
                  endTimeMs = cue.startTimeMs + 2_000L,
                  hasError = cue.text.isBlank(),
                  errorMessage = if (cue.text.isBlank()) "Teks subtitle kosong." else null,
                )
              }
              end < cue.startTimeMs -> {
                cue.copy(
                  startTimeMs = end.coerceAtLeast(0L),
                  endTimeMs = cue.startTimeMs.coerceAtLeast(end.coerceAtLeast(0L)),
                  hasError = cue.text.isBlank(),
                  errorMessage = if (cue.text.isBlank()) "Teks subtitle kosong." else null,
                )
              }
              else -> cue
            }
          } else {
            cue
          }
        }
    }

    // 4. Urutkan kronologis
    if (selectedIssueIds.contains(RepairIssueType.OUT_OF_ORDER.name)) {
      workingCues =
        workingCues.sortedWith(
          compareBy<SubtitleCue> { it.startTimeMs }.thenBy { it.originalIndex }
        )
    }

    // 5. Hapus baris subtitle kosong
    if (selectedIssueIds.contains(RepairIssueType.EMPTY_TEXT.name)) {
      workingCues = workingCues.filterNot { it.text.isBlank() }
    }

    // 6. Hapus duplikat
    if (selectedIssueIds.contains(RepairIssueType.DUPLICATE_CUE.name)) {
      val seen = mutableSetOf<Triple<Long, Long?, String>>()
      workingCues =
        workingCues.filter { cue ->
          if (cue.text.isBlank()) true
          else seen.add(Triple(cue.startTimeMs, cue.endTimeMs, cue.text.trim()))
        }
    }

    // 7. Perbaikan durasi terlalu pendek / panjang (hanya format interval)
    if (isInterval && selectedIssueIds.contains(RepairIssueType.DURATION_TOO_SHORT.name)) {
      workingCues =
        workingCues.mapIndexed { idx, cue ->
          val end = cue.endTimeMs
          if (end != null && !cue.hasError && end >= cue.startTimeMs && (end - cue.startTimeMs) < MIN_DURATION_MS) {
            val nextStart = workingCues.getOrNull(idx + 1)?.startTimeMs
            val desiredEnd = cue.startTimeMs + TARGET_MIN_DURATION_MS
            val clampedEnd =
              if (nextStart != null && nextStart > cue.startTimeMs + 100L) {
                minOf(desiredEnd, nextStart - 10L).coerceAtLeast(cue.startTimeMs + MIN_DURATION_MS.coerceAtMost(nextStart - cue.startTimeMs - 10L))
              } else {
                desiredEnd
              }
            cue.copy(endTimeMs = clampedEnd.coerceAtLeast(cue.startTimeMs + 100L))
          } else {
            cue
          }
        }
    }

    if (isInterval && selectedIssueIds.contains(RepairIssueType.DURATION_TOO_LONG.name)) {
      workingCues =
        workingCues.map { cue ->
          val end = cue.endTimeMs
          if (end != null && !cue.hasError && (end - cue.startTimeMs) > MAX_DURATION_MS) {
            cue.copy(endTimeMs = cue.startTimeMs + TARGET_MAX_DURATION_MS)
          } else {
            cue
          }
        }
    }

    // 8. Perbaikan tumpang tindih (overlap)
    if (selectedIssueIds.contains(RepairIssueType.OVERLAPPING_CUES.name) && workingCues.size >= 2) {
      val mutable = workingCues.toMutableList()
      if (isInterval) {
        for (i in 0 until mutable.lastIndex) {
          val cur = mutable[i]
          val next = mutable[i + 1]
          val curEnd = cur.endTimeMs ?: continue
          if (!cur.hasError && !next.hasError && curEnd > next.startTimeMs) {
            val trimmedEnd =
              if (next.startTimeMs > cur.startTimeMs + 200L) {
                next.startTimeMs - 10L
              } else {
                maxOf(cur.startTimeMs + 100L, next.startTimeMs)
              }
            mutable[i] = cur.copy(endTimeMs = trimmedEnd)
          }
        }
      } else if (document.format == SubtitleFormat.LRC) {
        for (i in 0 until mutable.lastIndex) {
          val cur = mutable[i]
          val next = mutable[i + 1]
          if (!cur.hasError && !next.hasError && cur.startTimeMs == next.startTimeMs) {
            mutable[i + 1] = next.copy(startTimeMs = next.startTimeMs + 10L)
          }
        }
      }
      workingCues = mutable
    }

    // 9. Perbaikan subtitle di luar durasi media
    if (mediaDurationMs > 0L && selectedIssueIds.contains(RepairIssueType.OUT_OF_MEDIA_DURATION.name)) {
      workingCues =
        workingCues.map { cue ->
          val end = cue.endTimeMs
          when {
            cue.startTimeMs >= mediaDurationMs -> {
              val newStart = (mediaDurationMs - 2_000L).coerceAtLeast(0L)
              val newEnd = if (isInterval) mediaDurationMs else null
              cue.copy(startTimeMs = newStart, endTimeMs = newEnd)
            }
            end != null && end > mediaDurationMs -> {
              cue.copy(endTimeMs = mediaDurationMs.coerceAtLeast(cue.startTimeMs))
            }
            else -> cue
          }
        }
    }

    // 10. Nomor urut SRT (atau normalisasi indeks bila ada baris yang dihapus / diurutkan)
    val shouldRenumber =
      selectedIssueIds.contains(RepairIssueType.SRT_SEQUENCE_INCONSISTENT.name) ||
        selectedIssueIds.contains(RepairIssueType.EMPTY_TEXT.name) ||
        selectedIssueIds.contains(RepairIssueType.DUPLICATE_CUE.name) ||
        selectedIssueIds.contains(RepairIssueType.OUT_OF_ORDER.name)

    if (shouldRenumber) {
      workingCues =
        workingCues.mapIndexed { idx, cue ->
          val seqCleared =
            cue.hasError && cue.errorMessage?.contains("Nomor urut", ignoreCase = true) == true
          cue.copy(
            originalIndex = idx + 1,
            hasError = if (seqCleared) false else cue.hasError,
            errorMessage = if (seqCleared) null else cue.errorMessage,
          )
        }
    }

    return document.copy(
      cues = workingCues,
      hasEncodingIssue = hasEncodingIssue,
      encodingIssueDetail = encodingIssueDetail,
      warnings =
        if (selectedIssueIds.contains(RepairIssueType.SRT_SEQUENCE_INCONSISTENT.name)) {
          document.warnings.filterNot { it.contains("Nomor urut", ignoreCase = true) }
        } else {
          document.warnings
        },
    )
  }

  private fun buildDiffRows(
    original: SubtitleDocument,
    repaired: SubtitleDocument,
  ): List<RepairDiffRow> {
    val diffs = mutableListOf<RepairDiffRow>()
    val repairedById = repaired.cues.associateBy { it.id }
    val repairedIndexById = repaired.cues.mapIndexed { idx, cue -> cue.id to (idx + 1) }.toMap()
    val format = original.format

    original.cues.forEachIndexed { idx, origCue ->
      val oldRow = idx + 1
      val newCue = repairedById[origCue.id]
      if (newCue == null) {
        diffs.add(
          RepairDiffRow(
            rowNumber = oldRow,
            changeKind = "DIHAPUS",
            beforeSummary = formatCueTiming(format, origCue),
            afterSummary = "(Baris dihapus)",
            textPreview = origCue.text.ifBlank { "(Baris kosong)" },
          )
        )
      } else {
        val newRow = repairedIndexById[origCue.id] ?: oldRow
        val timingChanged =
          origCue.startTimeMs != newCue.startTimeMs || origCue.endTimeMs != newCue.endTimeMs
        val textChanged = origCue.text != newCue.text
        val orderChanged = oldRow != newRow || origCue.originalIndex != newCue.originalIndex
        if (timingChanged || textChanged || orderChanged) {
          val kind =
            when {
              timingChanged -> "DIPERBAIKI"
              textChanged -> "ENCODING/TEKS"
              else -> "DIURUTKAN (#$oldRow → #$newRow)"
            }
          diffs.add(
            RepairDiffRow(
              rowNumber = oldRow,
              changeKind = kind,
              beforeSummary =
                if (textChanged && !timingChanged) origCue.text
                else "${formatCueTiming(format, origCue)} (#${origCue.originalIndex})",
              afterSummary =
                if (textChanged && !timingChanged) newCue.text
                else "${formatCueTiming(format, newCue)} (#${newCue.originalIndex})",
              textPreview = newCue.text.ifBlank { "(Kosong)" },
            )
          )
        }
      }
    }
    return diffs
  }

  private fun formatCueTiming(format: SubtitleFormat, cue: SubtitleCue): String {
    val start = TimestampFormatter.formatTimestampForFormat(format, cue.startTimeMs)
    return if (format.usesIntervalTimestamps) {
      val end = TimestampFormatter.formatTimestampForFormat(format, cue.endTimeMs ?: cue.startTimeMs)
      "$start → $end"
    } else {
      start
    }
  }

  private fun isUnparsedTimeError(cue: SubtitleCue): Boolean {
    return cue.hasError &&
      cue.rawTimestampTag == null &&
      cue.endTimeMs == null &&
      cue.startTimeMs == 0L &&
      cue.rawSource != null
  }
}
