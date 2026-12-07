package com.example.subtitle.parser

import com.example.subtitle.model.SubtitleFormat

data class FormatDetectionResult(
  val format: SubtitleFormat,
  val isBinaryOrCorrupted: Boolean = false,
  val isVobSub: Boolean = false,
  val isAmbiguous: Boolean = false,
  val candidateFormats: List<SubtitleFormat> = emptyList(),
  val detectedEncoding: String = "UTF-8",
  val hasUtf8Bom: Boolean = false,
  val hasEncodingIssue: Boolean = false,
  val encodingIssueDetail: String? = null,
  val reason: String? = null,
)

/**
 * Pendeteksi format subtitle berbasis konten & ekstensi file (Phase 4).
 * Membedakan SRT, LRC, WebVTT, ASS, SSA, MicroDVD (.sub), SubViewer (.sub), dan VobSub (.sub/.idx).
 * Jika format ambigu atau ekstensi bertentangan dengan isi, mengembalikan kandidat konfirmasi tanpa memaksakan parser.
 */
object SubtitleFormatDetector {
  private val SRT_ARROW_REGEX =
    Regex("""\d{1,3}:\d{2}:\d{2}[,.]\d{1,3}\s*-->\s*\d{1,3}:\d{2}:\d{2}[,.]\d{1,3}""")
  private val VTT_ARROW_REGEX =
    Regex("""(?:\d{1,3}:)?\d{2}:\d{2}\.\d{1,3}\s*-->\s*(?:\d{1,3}:)?\d{2}:\d{2}\.\d{1,3}""")
  private val LRC_TIME_REGEX = Regex("""\[\d{1,3}:\d{2}(?:[.:]\d{1,3})?]""")
  private val LRC_META_REGEX = Regex("""^\s*\[[a-zA-Z]{2,12}:[^]]*]\s*$""", RegexOption.MULTILINE)
  private val MICRODVD_REGEX = Regex("""^\s*\{\d+}\{\d*}.*""", RegexOption.MULTILINE)
  private val SUBVIEWER_REGEX =
    Regex("""^\s*\d{1,2}:\d{2}:\d{2}[.,]\d{2,3}\s*,\s*\d{1,2}:\d{2}:\d{2}[.,]\d{2,3}\s*$""", RegexOption.MULTILINE)
  private val VOBSUB_IDX_REGEX =
    Regex("""(?i)(#\s*VobSub index file|^id:\s*[a-z]{2,3}\s*,\s*index:\s*\d+)""", RegexOption.MULTILINE)

  fun decodeUtf8PreservingBomInfo(bytes: ByteArray): DecodedTextResult =
    SubtitleEncodingHelper.decodeBytes(bytes)

  fun detect(fileName: String, bytes: ByteArray): FormatDetectionResult {
    if (bytes.isEmpty()) {
      return FormatDetectionResult(
        format = SubtitleFormat.UNKNOWN,
        isBinaryOrCorrupted = true,
        reason = "File kosong (0 byte).",
      )
    }

    val ext = fileName.substringAfterLast('.', "").lowercase()

    // 1. Deteksi VobSub biner (.sub MPEG-2 Program Stream 00 00 01 BA atau biner null-byte di .sub)
    val isMpegPsPack =
      bytes.size >= 4 &&
        bytes[0] == 0x00.toByte() &&
        bytes[1] == 0x00.toByte() &&
        bytes[2] == 0x01.toByte() &&
        bytes[3] == 0xBA.toByte()

    val isUtf16Bom =
      bytes.size >= 2 &&
        ((bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) ||
          (bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()))

    if (isMpegPsPack && ext == "sub") {
      return FormatDetectionResult(
        format = SubtitleFormat.VOBSUB,
        isBinaryOrCorrupted = true,
        isVobSub = true,
        reason =
          "File terdeteksi sebagai VobSub bitmap (.sub + .idx) berisi gambar subtitle DVD, bukan subtitle teks. Pengeditan teks belum didukung untuk format gambar.",
      )
    }

    // Cek byte biner (skip jika UTF-16 BOM valid karena UTF-16 memang punya byte 0x00)
    if (!isUtf16Bom) {
      val sampleSize = minOf(bytes.size, 2048)
      var controlCharCount = 0
      for (i in 0 until sampleSize) {
        val b = bytes[i].toInt() and 0xFF
        if (b == 0x00) {
          val vobSubHint = ext == "sub" || isMpegPsPack
          return FormatDetectionResult(
            format = if (vobSubHint) SubtitleFormat.VOBSUB else SubtitleFormat.UNKNOWN,
            isBinaryOrCorrupted = true,
            isVobSub = vobSubHint,
            reason =
              if (vobSubHint) {
                "File .sub terdeteksi sebagai data biner / VobSub bitmap (.sub + .idx), bukan subtitle teks."
              } else {
                "File berisi data biner (bukan file teks subtitle yang didukung)."
              },
          )
        }
        if (b < 0x09 || (b in 0x0E..0x1F && b != 0x1B)) {
          controlCharCount++
        }
      }
      if (controlCharCount > sampleSize / 10) {
        return FormatDetectionResult(
          format = SubtitleFormat.UNKNOWN,
          isBinaryOrCorrupted = true,
          reason = "Encoding file tidak valid atau file rusak.",
        )
      }
    }

    val decoded = SubtitleEncodingHelper.decodeBytes(bytes)
    val text = decoded.text
    val trimmed = text.trimStart()

    // 2. Deteksi VobSub Index (.idx)
    if (ext == "idx" || VOBSUB_IDX_REGEX.containsMatchIn(text)) {
      return FormatDetectionResult(
        format = SubtitleFormat.VOBSUB,
        isVobSub = true,
        detectedEncoding = decoded.detectedEncoding,
        hasUtf8Bom = decoded.hasUtf8Bom,
        reason =
          "File indeks VobSub (.idx + .sub) terdeteksi. VobSub adalah subtitle berbasis gambar (bitmap) dan saat ini belum didukung untuk diedit sebagai teks.",
      )
    }

    // 3. Deteksi konten utama berdasarkan struktur teks
    val contentFormat = detectContentFormat(ext, text, trimmed)
    val extFormat = extensionToFormatOrNull(ext)

    // Kasus .sub dengan struktur tidak jelas -> jangan memaksakan parser
    if (ext == "sub" && contentFormat == SubtitleFormat.UNKNOWN) {
      return FormatDetectionResult(
        format = SubtitleFormat.UNKNOWN,
        isAmbiguous = true,
        candidateFormats = listOf(SubtitleFormat.SUBVIEWER_SUB, SubtitleFormat.MICRODVD_SUB),
        detectedEncoding = decoded.detectedEncoding,
        hasUtf8Bom = decoded.hasUtf8Bom,
        hasEncodingIssue = decoded.hasEncodingIssue,
        encodingIssueDetail = decoded.encodingIssueDetail,
        reason =
          "Struktur file .sub belum dapat dipastikan secara otomatis (bukan MicroDVD, SubViewer, atau VobSub yang jelas).",
      )
    }

    if (contentFormat != SubtitleFormat.UNKNOWN) {
      // Cek apakah ekstensi file bertentangan dengan struktur isi (misal file .srt berisi WebVTT atau .txt berisi SRT)
      val conflictsWithExt =
        extFormat != null &&
          extFormat != contentFormat &&
          !(ext == "sub" &&
            (contentFormat == SubtitleFormat.MICRODVD_SUB ||
              contentFormat == SubtitleFormat.SUBVIEWER_SUB ||
              contentFormat == SubtitleFormat.SRT))

      val candidates =
        if (conflictsWithExt && extFormat != null) {
          listOf(contentFormat, extFormat).distinct()
        } else {
          emptyList()
        }

      return FormatDetectionResult(
        format = contentFormat,
        isAmbiguous = conflictsWithExt,
        candidateFormats = candidates,
        detectedEncoding = decoded.detectedEncoding,
        hasUtf8Bom = decoded.hasUtf8Bom,
        hasEncodingIssue = decoded.hasEncodingIssue,
        encodingIssueDetail = decoded.encodingIssueDetail,
        reason =
          if (conflictsWithExt) {
            "Ekstensi file (.$ext) berbeda dengan struktur isi yang terdeteksi sebagai ${contentFormat.displayName}. Mohon konfirmasi format."
          } else null,
      )
    }

    // 4. Fallback berdasarkan ekstensi jika konten rusak ringan dan tak punya header jelas
    return if (extFormat != null) {
      FormatDetectionResult(
        format = extFormat,
        isAmbiguous = ext == "txt",
        detectedEncoding = decoded.detectedEncoding,
        hasUtf8Bom = decoded.hasUtf8Bom,
        hasEncodingIssue = decoded.hasEncodingIssue,
        encodingIssueDetail = decoded.encodingIssueDetail,
      )
    } else {
      FormatDetectionResult(
        format = SubtitleFormat.UNKNOWN,
        detectedEncoding = decoded.detectedEncoding,
        hasUtf8Bom = decoded.hasUtf8Bom,
        hasEncodingIssue = decoded.hasEncodingIssue,
        encodingIssueDetail = decoded.encodingIssueDetail,
        reason =
          "Format tidak dikenali. Gunakan file .srt, .lrc, .vtt, .ass, .ssa, atau .sub teks.",
      )
    }
  }

  private fun detectContentFormat(ext: String, text: String, trimmed: String): SubtitleFormat {
    // WebVTT: header WEBVTT atau ekstensi vtt dengan timestamp titik
    if (trimmed.startsWith("WEBVTT", ignoreCase = false)) {
      return SubtitleFormat.VTT
    }

    // ASS / SSA
    if (
      trimmed.contains("[Script Info]", ignoreCase = true) ||
        trimmed.contains("[V4+ Styles]", ignoreCase = true) ||
        trimmed.contains("[V4 Styles]", ignoreCase = true) ||
        Regex("""(?m)^\s*Dialogue:\s""").containsMatchIn(text)
    ) {
      val isAss =
        trimmed.contains("[V4+ Styles]", ignoreCase = true) ||
          trimmed.contains("ScriptType: v4.00+", ignoreCase = true) ||
          (ext == "ass" && !trimmed.contains("ScriptType: v4.00\n", ignoreCase = true))
      return if (isAss) SubtitleFormat.ASS else SubtitleFormat.SSA
    }

    // SubViewer (.sub)
    if (
      SUBVIEWER_REGEX.containsMatchIn(text) ||
        text.contains("[INFORMATION]", ignoreCase = true) ||
        text.contains("[SUBTITLE]", ignoreCase = true)
    ) {
      return SubtitleFormat.SUBVIEWER_SUB
    }

    // MicroDVD (.sub)
    if (MICRODVD_REGEX.containsMatchIn(text)) {
      return SubtitleFormat.MICRODVD_SUB
    }

    // SRT vs VTT arrow
    if (SRT_ARROW_REGEX.containsMatchIn(text)) {
      // Jika ekstensi .vtt dan menggunakan titik tanpa koma, prioritaskan VTT
      return if (ext == "vtt" && VTT_ARROW_REGEX.containsMatchIn(text) && !text.contains(",")) {
        SubtitleFormat.VTT
      } else {
        SubtitleFormat.SRT
      }
    }

    if (VTT_ARROW_REGEX.containsMatchIn(text) && !text.contains(",")) {
      return SubtitleFormat.VTT
    }

    // LRC
    if (LRC_TIME_REGEX.containsMatchIn(text) || LRC_META_REGEX.containsMatchIn(text)) {
      return SubtitleFormat.LRC
    }

    return SubtitleFormat.UNKNOWN
  }

  private fun extensionToFormatOrNull(ext: String): SubtitleFormat? =
    when (ext) {
      "srt" -> SubtitleFormat.SRT
      "lrc" -> SubtitleFormat.LRC
      "ass" -> SubtitleFormat.ASS
      "ssa" -> SubtitleFormat.SSA
      "vtt" -> SubtitleFormat.VTT
      else -> null
    }
}
