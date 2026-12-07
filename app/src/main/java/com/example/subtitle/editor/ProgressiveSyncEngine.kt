package com.example.subtitle.editor

import com.example.subtitle.model.SubtitleCue
import com.example.subtitle.model.SubtitleDocument
import com.example.subtitle.model.SubtitleFormat
import kotlin.math.roundToLong

enum class ProgressiveSyncMode {
  FULL,
  RANGE,
  PREVIEW_ONLY,
}

data class ProgressiveAnchor(
  val sourceTimeMs: Long,
  val targetTimeMs: Long,
  val cueRowNumber: Int? = null,
)

data class ProgressivePreviewRow(
  val rowNumber: Int,
  val originalStartMs: Long,
  val originalEndMs: Long?,
  val newStartMs: Long,
  val newEndMs: Long?,
  val deltaMs: Long,
  val text: String,
  val wouldBecomeNegative: Boolean,
)

sealed class ProgressiveCalculationResult {
  data class Invalid(val message: String) : ProgressiveCalculationResult()

  data class Valid(
    val scale: Double,
    val offsetMs: Double,
    val affectedCount: Int,
    val negativeCount: Int,
    val collisionCount: Int,
    val previewRows: List<ProgressivePreviewRow>,
  ) : ProgressiveCalculationResult()
}

/**
 * Mesin sinkronisasi progresif dua titik (linear drift correction):
 *   scale = (target2 - target1) / (source2 - source1)
 *   offset = target1 - source1 * scale
 *   newTime = round(oldTime * scale + offset)
 */
object ProgressiveSyncEngine {

  fun transformTimeMs(oldTimeMs: Long, scale: Double, offsetMs: Double): Long {
    return (oldTimeMs.toDouble() * scale + offsetMs).roundToLong()
  }

  fun calculateAndPreview(
    document: SubtitleDocument,
    anchor1: ProgressiveAnchor,
    anchor2: ProgressiveAnchor,
    startRowOneBased: Int = 1,
    endRowOneBased: Int = document.cues.size,
  ): ProgressiveCalculationResult {
    val sourceDelta = anchor2.sourceTimeMs - anchor1.sourceTimeMs
    val targetDelta = anchor2.targetTimeMs - anchor1.targetTimeMs

    if (sourceDelta == 0L) {
      return ProgressiveCalculationResult.Invalid(
        "Waktu sumber Anchor 1 dan Anchor 2 tidak boleh sama (source2 - source1 = 0)."
      )
    }

    if (targetDelta == 0L) {
      return ProgressiveCalculationResult.Invalid(
        "Waktu target Anchor 1 dan Anchor 2 tidak boleh sama (skala menjadi 0)."
      )
    }

    val scale = targetDelta.toDouble() / sourceDelta.toDouble()
    if (!scale.isFinite() || scale <= 0.0) {
      return ProgressiveCalculationResult.Invalid(
        "Faktor skala tidak valid (${String.format("%.4f", scale)}). Urutan waktu target harus searah dengan waktu sumber."
      )
    }

    val offset = anchor1.targetTimeMs.toDouble() - (anchor1.sourceTimeMs.toDouble() * scale)

    if (document.cues.isEmpty()) {
      return ProgressiveCalculationResult.Valid(
        scale = scale,
        offsetMs = offset,
        affectedCount = 0,
        negativeCount = 0,
        collisionCount = 0,
        previewRows = emptyList(),
      )
    }

    val safeStart = startRowOneBased.coerceIn(1, document.cues.size)
    val safeEnd = endRowOneBased.coerceIn(safeStart, document.cues.size)

    var affectedCount = 0
    var negativeCount = 0
    val previewRows = mutableListOf<ProgressivePreviewRow>()

    // Simulasi dokumen hasil untuk deteksi tabrakan / overlap
    val simulatedCues =
      document.cues.mapIndexed { idx, cue ->
        val rowNum = idx + 1
        if (rowNum in safeStart..safeEnd && isTransformableCue(cue)) {
          affectedCount++
          val rawNewStart = transformTimeMs(cue.startTimeMs, scale, offset)
          val rawNewEnd = cue.endTimeMs?.let { transformTimeMs(it, scale, offset) }
          val isNegative = rawNewStart < 0L || (rawNewEnd != null && rawNewEnd < 0L)
          if (isNegative) negativeCount++

          val clampedStart = rawNewStart.coerceAtLeast(0L)
          val clampedEnd = rawNewEnd?.coerceAtLeast(clampedStart)
          val delta = clampedStart - cue.startTimeMs

          previewRows.add(
            ProgressivePreviewRow(
              rowNumber = rowNum,
              originalStartMs = cue.startTimeMs,
              originalEndMs = cue.endTimeMs,
              newStartMs = clampedStart,
              newEndMs = clampedEnd,
              deltaMs = delta,
              text = cue.text,
              wouldBecomeNegative = isNegative,
            )
          )

          cue.copy(startTimeMs = clampedStart, endTimeMs = clampedEnd)
        } else {
          cue
        }
      }

    val validationAfter =
      SubtitleOperations.validateDocument(document.copy(cues = simulatedCues))

    return ProgressiveCalculationResult.Valid(
      scale = scale,
      offsetMs = offset,
      affectedCount = affectedCount,
      negativeCount = negativeCount,
      collisionCount = validationAfter.overlapCount,
      previewRows = previewRows,
    )
  }

  /**
   * Menerapkan transformasi progresif pada rentang [startRowOneBased..endRowOneBased].
   * Baris di luar rentang, teks subtitle/lirik, dan seluruh metadata LRC tidak pernah diubah.
   */
  fun applyProgressiveTransform(
    document: SubtitleDocument,
    anchor1: ProgressiveAnchor,
    anchor2: ProgressiveAnchor,
    startRowOneBased: Int = 1,
    endRowOneBased: Int = document.cues.size,
    clampNegativeToZero: Boolean = true,
  ): Result<SubtitleDocument> {
    val calc =
      calculateAndPreview(
        document = document,
        anchor1 = anchor1,
        anchor2 = anchor2,
        startRowOneBased = startRowOneBased,
        endRowOneBased = endRowOneBased,
      )

    if (calc is ProgressiveCalculationResult.Invalid) {
      return Result.failure(IllegalArgumentException(calc.message))
    }

    val valid = calc as ProgressiveCalculationResult.Valid
    if (document.cues.isEmpty()) return Result.success(document)

    val safeStart = startRowOneBased.coerceIn(1, document.cues.size)
    val safeEnd = endRowOneBased.coerceIn(safeStart, document.cues.size)

    val transformedCues =
      document.cues.mapIndexed { idx, cue ->
        val rowNum = idx + 1
        if (rowNum in safeStart..safeEnd && isTransformableCue(cue)) {
          val rawNewStart = transformTimeMs(cue.startTimeMs, valid.scale, valid.offsetMs)
          val newStart = if (clampNegativeToZero) rawNewStart.coerceAtLeast(0L) else rawNewStart

          val newEnd =
            if (document.format.usesIntervalTimestamps) {
              val oldEnd = cue.endTimeMs ?: (cue.startTimeMs + 2000L)
              val rawNewEnd = transformTimeMs(oldEnd, valid.scale, valid.offsetMs)
              if (clampNegativeToZero) rawNewEnd.coerceAtLeast(newStart) else rawNewEnd
            } else {
              null
            }

          // Pertahankan teks, metadata, dan urutan asli cue
          cue.copy(
            startTimeMs = newStart,
            endTimeMs = newEnd,
          )
        } else {
          cue
        }
      }

    return Result.success(document.copy(cues = transformedCues))
  }

  private fun isTransformableCue(cue: SubtitleCue): Boolean {
    if (
      cue.hasError &&
        cue.rawTimestampTag == null &&
        cue.endTimeMs == null &&
        cue.startTimeMs == 0L &&
        cue.rawSource != null
    ) {
      return false
    }
    return true
  }
}
