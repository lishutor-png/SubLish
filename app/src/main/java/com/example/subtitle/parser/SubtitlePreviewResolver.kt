package com.example.subtitle.parser

import com.example.subtitle.model.SubtitleCue
import com.example.subtitle.model.SubtitleFormat

/**
 * Menghitung cue subtitle atau lirik yang aktif pada posisi pemutaran tertentu (ms),
 * serta membersihkan tag override ASS/SSA khusus untuk pratinjau layar tanpa mengubah data sumber.
 */
object SubtitlePreviewResolver {
  private val ASS_TAG_REGEX = Regex("""\{[^}]*}""")

  fun formatTextForOverlay(format: SubtitleFormat, rawText: String): String {
    return if (format == SubtitleFormat.ASS || format == SubtitleFormat.SSA) {
      rawText
        .replace(ASS_TAG_REGEX, "")
        .replace("\\N", "\n", ignoreCase = true)
        .replace("\\h", " ")
        .trim()
    } else {
      rawText
    }
  }

  fun resolveActiveCues(
    format: SubtitleFormat,
    cues: List<SubtitleCue>,
    positionMs: Long,
  ): List<SubtitleCue> {
    if (cues.isEmpty() || positionMs < 0L) return emptyList()

    return when (format) {
      SubtitleFormat.LRC -> {
        val validSorted =
          cues
            .filter { !(it.hasError && it.rawTimestampTag == null) }
            .sortedWith(compareBy<SubtitleCue> { it.startTimeMs }.thenBy { it.originalIndex })
        if (validSorted.isEmpty()) return emptyList()

        var activeIdx = -1
        for (i in validSorted.indices) {
          if (validSorted[i].startTimeMs <= positionMs) {
            activeIdx = i
          } else {
            break
          }
        }
        if (activeIdx == -1) {
          emptyList()
        } else {
          val active = validSorted[activeIdx]
          val nextCue = validSorted.getOrNull(activeIdx + 1)
          val windowEnd = nextCue?.startTimeMs ?: (active.startTimeMs + 6_000L)
          if (positionMs < windowEnd) listOf(active) else emptyList()
        }
      }

      else -> {
        // Format interval (SRT, VTT, ASS, SSA, MicroDVD, SubViewer): aktif bila startTimeMs <= positionMs <= endTimeMs
        cues.filter { cue ->
          val end = cue.endTimeMs ?: (cue.startTimeMs + 2_000L)
          !cue.hasError && positionMs in cue.startTimeMs..end
        }
      }
    }
  }

  fun resolveActiveCueIndex(
    format: SubtitleFormat,
    cues: List<SubtitleCue>,
    positionMs: Long,
  ): Int {
    val active = resolveActiveCues(format, cues, positionMs).firstOrNull() ?: return -1
    return cues.indexOfFirst { it.id == active.id }
  }
}
