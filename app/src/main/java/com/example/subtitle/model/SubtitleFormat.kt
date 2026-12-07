package com.example.subtitle.model

/**
 * Format file subtitle dan lirik yang dikenal oleh arsitektur modular SubLish.
 * Phase 4 mendukung penuh SRT, LRC, WebVTT, ASS, SSA, MicroDVD, SubViewer,
 * serta deteksi VobSub (.sub + .idx) sebagai subtitle gambar (bitmap).
 */
enum class SubtitleFormat(
  val extension: String,
  val displayName: String,
  val isSupportedInPhase1: Boolean,
) {
  SRT(extension = "srt", displayName = "SubRip (SRT)", isSupportedInPhase1 = true),
  LRC(extension = "lrc", displayName = "LyRiCs (LRC)", isSupportedInPhase1 = true),
  ASS(extension = "ass", displayName = "Advanced SubStation Alpha (ASS)", isSupportedInPhase1 = false),
  SSA(extension = "ssa", displayName = "SubStation Alpha (SSA)", isSupportedInPhase1 = false),
  VTT(extension = "vtt", displayName = "WebVTT (VTT)", isSupportedInPhase1 = false),
  MICRODVD_SUB(extension = "sub", displayName = "MicroDVD (.sub)", isSupportedInPhase1 = false),
  SUBVIEWER_SUB(extension = "sub", displayName = "SubViewer (.sub)", isSupportedInPhase1 = false),
  VOBSUB(extension = "sub", displayName = "VobSub Bitmap (.sub/.idx)", isSupportedInPhase1 = false),
  UNKNOWN(extension = "", displayName = "Tidak Dikenal", isSupportedInPhase1 = false);

  /** Format teks yang dapat diedit di Editor Subtitle SubLish. */
  val isEditableFormat: Boolean
    get() = this != UNKNOWN && this != VOBSUB

  /** Format yang memiliki timestamp mulai & selesai (bukan point-timestamp seperti LRC). */
  val usesIntervalTimestamps: Boolean
    get() = isEditableFormat && this != LRC

  companion object {
    fun fromNameOrNull(name: String): SubtitleFormat? =
      entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
  }
}
