package com.example.subtitle.parser

import com.example.subtitle.model.SubtitleDocument
import com.example.subtitle.model.SubtitleFormat

sealed class ParseOutcome {
  data class Success(val document: SubtitleDocument) : ParseOutcome()

  data class RequiresFormatConfirmation(
    val detectedFormat: SubtitleFormat,
    val candidateFormats: List<SubtitleFormat>,
    val message: String,
    val detection: FormatDetectionResult,
  ) : ParseOutcome()

  data class RequiresMicroDvdFps(
    val partialDocument: SubtitleDocument,
    val message: String,
  ) : ParseOutcome()

  data class UnsupportedFormat(
    val detectedFormat: SubtitleFormat,
    val message: String,
  ) : ParseOutcome()

  data class Failure(val message: String) : ParseOutcome()
}

interface SubtitleParser {
  val format: SubtitleFormat

  fun parse(rawContent: String): SubtitleDocument
}

interface SubtitleWriter {
  val format: SubtitleFormat

  fun write(document: SubtitleDocument): String
}

object SubtitleCodecRegistry {
  private val parsers: Map<SubtitleFormat, SubtitleParser> =
    mapOf(
      SubtitleFormat.SRT to SrtParser(),
      SubtitleFormat.LRC to LrcParser(),
      SubtitleFormat.VTT to VttParser(),
      SubtitleFormat.ASS to AssSsaParser(SubtitleFormat.ASS),
      SubtitleFormat.SSA to AssSsaParser(SubtitleFormat.SSA),
      SubtitleFormat.MICRODVD_SUB to MicroDvdParser(configuredFps = null),
      SubtitleFormat.SUBVIEWER_SUB to SubViewerParser(),
    )

  private val writers: Map<SubtitleFormat, SubtitleWriter> =
    mapOf(
      SubtitleFormat.SRT to SrtWriter(),
      SubtitleFormat.LRC to LrcWriter(),
      SubtitleFormat.VTT to VttWriter(),
      SubtitleFormat.ASS to AssSsaWriter(SubtitleFormat.ASS),
      SubtitleFormat.SSA to AssSsaWriter(SubtitleFormat.SSA),
      SubtitleFormat.MICRODVD_SUB to MicroDvdWriter(),
      SubtitleFormat.SUBVIEWER_SUB to SubViewerWriter(),
    )

  fun parserFor(format: SubtitleFormat, microDvdFps: Double? = null): SubtitleParser? {
    return if (format == SubtitleFormat.MICRODVD_SUB) {
      MicroDvdParser(configuredFps = microDvdFps)
    } else {
      parsers[format]
    }
  }

  fun writerFor(format: SubtitleFormat): SubtitleWriter? = writers[format]

  fun parseWithDetection(
    fileName: String,
    bytes: ByteArray,
    confirmedFormat: SubtitleFormat? = null,
    microDvdFps: Double? = null,
  ): ParseOutcome {
    if (bytes.isEmpty()) {
      return ParseOutcome.Failure("File subtitle kosong dan tidak memiliki konten.")
    }

    val detection = SubtitleFormatDetector.detect(fileName, bytes)

    // VobSub (.sub/.idx) selalu dilaporkan sebagai format gambar yang belum didukung untuk pengeditan teks
    if (detection.isVobSub || detection.format == SubtitleFormat.VOBSUB) {
      return ParseOutcome.UnsupportedFormat(
        detectedFormat = SubtitleFormat.VOBSUB,
        message =
          detection.reason
            ?: "File terdeteksi sebagai VobSub bitmap (.sub + .idx). Format subtitle gambar belum didukung untuk diedit.",
      )
    }

    if (detection.isBinaryOrCorrupted) {
      return ParseOutcome.Failure(
        detection.reason
          ?: "File terdeteksi sebagai data biner atau rusak dan tidak dapat dibaca sebagai teks subtitle."
      )
    }

    // Jika format ambigu dan pengguna belum memberi konfirmasi, jangan memaksakan parser
    if (confirmedFormat == null && detection.isAmbiguous) {
      return ParseOutcome.RequiresFormatConfirmation(
        detectedFormat = detection.format,
        candidateFormats = detection.candidateFormats,
        message =
          detection.reason
            ?: "Format subtitle ambigu atau tidak cocok dengan ekstensi. Konfirmasikan format sebelum melanjutkan.",
        detection = detection,
      )
    }

    val targetFormat = confirmedFormat ?: detection.format
    if (targetFormat == SubtitleFormat.UNKNOWN) {
      return ParseOutcome.Failure(
        detection.reason
          ?: "Format file tidak dapat dipastikan. Gunakan file .srt, .lrc, .vtt, .ass, .ssa, atau .sub teks yang valid."
      )
    }

    if (targetFormat == SubtitleFormat.VOBSUB) {
      return ParseOutcome.UnsupportedFormat(
        detectedFormat = SubtitleFormat.VOBSUB,
        message = "VobSub adalah format subtitle bitmap (.sub + .idx) dan belum dapat diedit sebagai teks.",
      )
    }

    val decoded = SubtitleEncodingHelper.decodeBytes(bytes)
    val parser = parserFor(targetFormat, microDvdFps)
      ?: return ParseOutcome.Failure("Parser untuk ${targetFormat.displayName} belum tersedia.")

    val rawDoc = parser.parse(decoded.text)
    val doc =
      rawDoc.copy(
        hasUtf8Bom = decoded.hasUtf8Bom || rawDoc.hasUtf8Bom,
        originalEncoding = decoded.detectedEncoding,
        hasEncodingIssue = decoded.hasEncodingIssue || rawDoc.hasEncodingIssue,
        encodingIssueDetail = decoded.encodingIssueDetail ?: rawDoc.encodingIssueDetail,
      )

    if (doc.cues.isEmpty() && doc.lrcMetadata.isEmpty() && doc.unparsedLines.isEmpty()) {
      return ParseOutcome.Failure("Tidak ditemukan baris subtitle atau lirik yang valid di dalam file.")
    }

    // MicroDVD tanpa FPS yang diketahui (baik dari file maupun input pengguna) -> minta pengguna menentukan FPS
    if (doc.format == SubtitleFormat.MICRODVD_SUB && doc.microDvdFps == null) {
      return ParseOutcome.RequiresMicroDvdFps(
        partialDocument = doc,
        message =
          "MicroDVD (.sub) menggunakan timestamp berbasis frame dan nilai FPS tidak ditemukan di dalam file. Tentukan FPS video agar timing akurat.",
      )
    }

    return ParseOutcome.Success(doc)
  }
}
