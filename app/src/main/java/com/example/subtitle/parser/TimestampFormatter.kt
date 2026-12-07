package com.example.subtitle.parser

import com.example.subtitle.model.SubtitleFormat
import java.util.Locale
import kotlin.math.roundToLong

/**
 * Utilitas pemformatan dan parsing timestamp yang akurat untuk SRT, LRC, VTT, ASS/SSA, MicroDVD, dan SubViewer.
 */
object TimestampFormatter {
  private val SRT_REGEX =
    Regex("""^\s*(\d{1,3}):(\d{1,2}):(\d{1,2})([,.](\d{1,3}))?\s*$""")
  private val VTT_LONG_REGEX =
    Regex("""^\s*(\d{1,3}):(\d{2}):(\d{2})\.(\d{1,3})\s*$""")
  private val VTT_SHORT_REGEX =
    Regex("""^\s*(\d{1,3}):(\d{2})\.(\d{1,3})\s*$""")
  private val ASS_REGEX =
    Regex("""^\s*(\d{1,2}):(\d{2}):(\d{2})[.:](\d{1,3})\s*$""")
  private val SUBVIEWER_REGEX =
    Regex("""^\s*(\d{1,2}):(\d{2}):(\d{2})[.,:](\d{1,3})\s*$""")
  private val LRC_TAG_REGEX =
    Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")

  fun parseSrtTimestampMs(raw: String): Long? {
    val match = SRT_REGEX.matchEntire(raw.trim()) ?: return null
    val hours = match.groupValues[1].toLongOrNull() ?: return null
    val minutes = match.groupValues[2].toLongOrNull() ?: return null
    val seconds = match.groupValues[3].toLongOrNull() ?: return null
    if (minutes !in 0..59 || seconds !in 0..59) return null

    val millis = parseFractionToMillis(match.groupValues[5])
    return ((hours * 3600L) + (minutes * 60L) + seconds) * 1000L + millis
  }

  fun formatSrtTimestamp(ms: Long): String {
    val safeMs = ms.coerceAtLeast(0L)
    val totalSeconds = safeMs / 1000L
    val millis = safeMs % 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.US, "%02d:%02d:%02d,%03d", hours, minutes, seconds, millis)
  }

  fun parseVttTimestampMs(raw: String): Long? {
    val trimmed = raw.trim()
    VTT_LONG_REGEX.matchEntire(trimmed)?.let { m ->
      val hours = m.groupValues[1].toLongOrNull() ?: return null
      val minutes = m.groupValues[2].toLongOrNull() ?: return null
      val seconds = m.groupValues[3].toLongOrNull() ?: return null
      if (minutes !in 0..59 || seconds !in 0..59) return null
      val millis = parseFractionToMillis(m.groupValues[4])
      return ((hours * 3600L) + (minutes * 60L) + seconds) * 1000L + millis
    }
    VTT_SHORT_REGEX.matchEntire(trimmed)?.let { m ->
      val minutes = m.groupValues[1].toLongOrNull() ?: return null
      val seconds = m.groupValues[2].toLongOrNull() ?: return null
      if (minutes !in 0..59 || seconds !in 0..59) return null
      val millis = parseFractionToMillis(m.groupValues[3])
      return ((minutes * 60L) + seconds) * 1000L + millis
    }
    return null
  }

  fun formatVttTimestamp(ms: Long, compact: Boolean = false): String {
    val safeMs = ms.coerceAtLeast(0L)
    val totalSeconds = safeMs / 1000L
    val millis = safeMs % 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (compact && hours == 0L) {
      String.format(Locale.US, "%02d:%02d.%03d", minutes, seconds, millis)
    } else {
      String.format(Locale.US, "%02d:%02d:%02d.%03d", hours, minutes, seconds, millis)
    }
  }

  fun parseAssTimestampMs(raw: String): Long? {
    val match = ASS_REGEX.matchEntire(raw.trim()) ?: return null
    val hours = match.groupValues[1].toLongOrNull() ?: return null
    val minutes = match.groupValues[2].toLongOrNull() ?: return null
    val seconds = match.groupValues[3].toLongOrNull() ?: return null
    if (minutes !in 0..59 || seconds !in 0..59) return null
    val millis = parseFractionToMillis(match.groupValues[4])
    return ((hours * 3600L) + (minutes * 60L) + seconds) * 1000L + millis
  }

  fun formatAssTimestamp(ms: Long): String {
    val safeMs = ms.coerceAtLeast(0L)
    val totalCentis = (safeMs / 10L)
    val centis = totalCentis % 100L
    val totalSeconds = totalCentis / 100L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.US, "%d:%02d:%02d.%02d", hours, minutes, seconds, centis)
  }

  fun parseSubViewerTimestampMs(raw: String): Long? {
    val match = SUBVIEWER_REGEX.matchEntire(raw.trim()) ?: return null
    val hours = match.groupValues[1].toLongOrNull() ?: return null
    val minutes = match.groupValues[2].toLongOrNull() ?: return null
    val seconds = match.groupValues[3].toLongOrNull() ?: return null
    if (minutes !in 0..59 || seconds !in 0..59) return null
    val millis = parseFractionToMillis(match.groupValues[4])
    return ((hours * 3600L) + (minutes * 60L) + seconds) * 1000L + millis
  }

  fun formatSubViewerTimestamp(ms: Long): String {
    val safeMs = ms.coerceAtLeast(0L)
    val totalCentis = (safeMs / 10L)
    val centis = totalCentis % 100L
    val totalSeconds = totalCentis / 100L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.US, "%02d:%02d:%02d.%02d", hours, minutes, seconds, centis)
  }

  fun frameToMs(frame: Long, fps: Double): Long {
    if (fps <= 0.0) return 0L
    return ((frame.toDouble() * 1000.0) / fps).roundToLong().coerceAtLeast(0L)
  }

  fun msToFrame(ms: Long, fps: Double): Long {
    if (fps <= 0.0) return 0L
    return ((ms.coerceAtLeast(0L).toDouble() * fps) / 1000.0).roundToLong().coerceAtLeast(0L)
  }

  fun parseLrcTagContentMs(minutesStr: String, secondsStr: String, fractionStr: String): Long? {
    val minutes = minutesStr.toLongOrNull() ?: return null
    val seconds = secondsStr.toLongOrNull() ?: return null
    if (seconds !in 0..59) return null
    val millis = parseFractionToMillis(fractionStr)
    return ((minutes * 60L) + seconds) * 1000L + millis
  }

  fun parseLrcTimestampMs(tag: String): Long? {
    val match = LRC_TAG_REGEX.matchEntire(tag.trim()) ?: return null
    return parseLrcTagContentMs(
      match.groupValues[1],
      match.groupValues[2],
      match.groupValues[3],
    )
  }

  fun formatLrcTimestamp(ms: Long, threeDigitMillis: Boolean = false): String {
    val safeMs = ms.coerceAtLeast(0L)
    val totalSeconds = safeMs / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    val millis = safeMs % 1000L
    return if (threeDigitMillis) {
      String.format(Locale.US, "[%02d:%02d.%03d]", minutes, seconds, millis)
    } else {
      val centis = (millis / 10L).coerceIn(0L, 99L)
      String.format(Locale.US, "[%02d:%02d.%02d]", minutes, seconds, centis)
    }
  }

  fun formatTimestampForFormat(format: SubtitleFormat, ms: Long): String =
    when (format) {
      SubtitleFormat.LRC -> formatLrcTimestamp(ms)
      SubtitleFormat.VTT -> formatVttTimestamp(ms)
      SubtitleFormat.ASS,
      SubtitleFormat.SSA -> formatAssTimestamp(ms)
      SubtitleFormat.SUBVIEWER_SUB -> formatSubViewerTimestamp(ms)
      else -> formatSrtTimestamp(ms)
    }

  fun parseTimestampForFormat(format: SubtitleFormat, raw: String): Long? =
    when (format) {
      SubtitleFormat.LRC -> {
        val cleaned = "[${raw.trim().removePrefix("[").removeSuffix("]")}]"
        parseLrcTimestampMs(cleaned)
      }
      SubtitleFormat.VTT -> parseVttTimestampMs(raw) ?: parseSrtTimestampMs(raw)
      SubtitleFormat.ASS,
      SubtitleFormat.SSA -> parseAssTimestampMs(raw) ?: parseSrtTimestampMs(raw)
      SubtitleFormat.SUBVIEWER_SUB -> parseSubViewerTimestampMs(raw) ?: parseSrtTimestampMs(raw)
      else -> parseSrtTimestampMs(raw)
    }

  fun formatDisplayClock(ms: Long): String {
    val safeMs = ms.coerceAtLeast(0L)
    val totalSeconds = safeMs / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0) {
      String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    } else {
      String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
  }

  private fun parseFractionToMillis(fractionRaw: String): Long {
    return when (fractionRaw.length) {
      0 -> 0L
      1 -> fractionRaw.toLong() * 100L
      2 -> fractionRaw.toLong() * 10L
      else -> fractionRaw.take(3).toLong()
    }
  }
}
