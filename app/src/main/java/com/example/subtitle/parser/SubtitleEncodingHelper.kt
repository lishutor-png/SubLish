package com.example.subtitle.parser

import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

data class DecodedTextResult(
  val text: String,
  val hasUtf8Bom: Boolean,
  val detectedEncoding: String = if (hasUtf8Bom) "UTF-8-BOM" else "UTF-8",
  val hasEncodingIssue: Boolean = false,
  val encodingIssueDetail: String? = null,
)

/**
 * Utilitas deteksi dan perbaikan ringan encoding teks subtitle (UTF-8, UTF-8 BOM, UTF-16, fallback Latin-1/Win-1252).
 */
object SubtitleEncodingHelper {
  private val MOJIBAKE_REGEX =
    Regex("""(?:Ã[\u0080-\u00BF]|â€™|â€œ|â€\u009D|â€“|â€”|â€¦|Â[\u0080-\u00BF])""")
  private val STRAY_CONTROL_CHAR_REGEX = Regex("""[\u0000-\u0008\u000B\u000C\u000E-\u001F]""")
  private val CP1252_CHARSET: Charset = Charset.forName("windows-1252")

  fun decodeBytes(bytes: ByteArray): DecodedTextResult {
    if (bytes.isEmpty()) {
      return DecodedTextResult(text = "", hasUtf8Bom = false, detectedEncoding = "UTF-8")
    }

    // 1. Cek UTF-8 BOM (EF BB BF)
    val hasUtf8Bom =
      bytes.size >= 3 &&
        bytes[0] == 0xEF.toByte() &&
        bytes[1] == 0xBB.toByte() &&
        bytes[2] == 0xBF.toByte()

    if (hasUtf8Bom) {
      val payload = bytes.copyOfRange(3, bytes.size)
      return decodeUtf8WithFallback(payload, hasBom = true)
    }

    // 2. Cek UTF-16 LE BOM (FF FE) atau UTF-16 BE BOM (FE FF)
    if (bytes.size >= 2) {
      if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
        val text =
          bytes.copyOfRange(2, bytes.size).toString(Charsets.UTF_16LE).removePrefix("\uFEFF")
        return DecodedTextResult(
          text = text,
          hasUtf8Bom = false,
          detectedEncoding = "UTF-16LE",
          hasEncodingIssue = detectTextEncodingIssue(text) != null,
          encodingIssueDetail = detectTextEncodingIssue(text),
        )
      }
      if (bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
        val text =
          bytes.copyOfRange(2, bytes.size).toString(Charsets.UTF_16BE).removePrefix("\uFEFF")
        return DecodedTextResult(
          text = text,
          hasUtf8Bom = false,
          detectedEncoding = "UTF-16BE",
          hasEncodingIssue = detectTextEncodingIssue(text) != null,
          encodingIssueDetail = detectTextEncodingIssue(text),
        )
      }
    }

    return decodeUtf8WithFallback(bytes, hasBom = false)
  }

  private fun decodeUtf8WithFallback(bytes: ByteArray, hasBom: Boolean): DecodedTextResult {
    val strictDecoder =
      Charsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)

    return try {
      val decoded = strictDecoder.decode(ByteBuffer.wrap(bytes)).toString()
      val hasInlineBom = decoded.startsWith("\uFEFF")
      val cleaned = decoded.removePrefix("\uFEFF")
      val issue = detectTextEncodingIssue(cleaned)
      DecodedTextResult(
        text = cleaned,
        hasUtf8Bom = hasBom || hasInlineBom,
        detectedEncoding = if (hasBom || hasInlineBom) "UTF-8-BOM" else "UTF-8",
        hasEncodingIssue = issue != null,
        encodingIssueDetail = issue,
      )
    } catch (_: Exception) {
      // Byte bukan UTF-8 valid -> fallback ke Windows-1252 sambil menandai masalah encoding
      val cp1252Text = bytes.toString(CP1252_CHARSET).removePrefix("\uFEFF")
      DecodedTextResult(
        text = cp1252Text,
        hasUtf8Bom = hasBom,
        detectedEncoding = "Windows-1252 / Non-UTF-8",
        hasEncodingIssue = true,
        encodingIssueDetail =
          "File sumber bukan UTF-8 valid (terdeteksi byte Windows-1252/Latin-1).",
      )
    }
  }

  fun detectTextEncodingIssue(text: String): String? {
    if (text.contains('\uFFFD')) {
      return "Terdapat karakter rusak ('\uFFFD') akibat ketidakcocokan encoding."
    }
    if (STRAY_CONTROL_CHAR_REGEX.containsMatchIn(text)) {
      return "Terdapat karakter kontrol tersembunyi/tidak valid di dalam teks."
    }
    if (MOJIBAKE_REGEX.containsMatchIn(text)) {
      return "Terdeteksi pola mojibake (kesalahan dekode UTF-8/Latin-1 seperti 'Ã©' atau 'â€™')."
    }
    return null
  }

  /**
   * Memperbaiki masalah encoding teks secara aman (menghapus karakter kontrol liar & memulihkan mojibake UTF-8).
   * Mengembalikan pasangan (teksHasil, jumlahPerbaikan).
   */
  fun repairTextEncoding(text: String): Pair<String, Int> {
    var fixed = text
    var fixCount = 0

    // 1. Bersihkan karakter kontrol tidak valid (kecuali tab, CR, LF)
    val strippedControl = STRAY_CONTROL_CHAR_REGEX.replace(fixed, "")
    if (strippedControl != fixed) {
      fixed = strippedControl
      fixCount++
    }

    // 2. Bersihkan replacement character '\uFFFD' terlebih dahulu agar tidak dikonversi menjadi '?' oleh encoder CP1252
    if (fixed.contains('\uFFFD')) {
      fixed = fixed.replace("\uFFFD", "")
      fixCount++
    }

    // 3. Pulihkan mojibake UTF-8 yang salah terbaca sebagai Windows-1252/ISO-8859-1 (hanya jika aman di-encode CP1252)
    if (MOJIBAKE_REGEX.containsMatchIn(fixed) && CP1252_CHARSET.newEncoder().canEncode(fixed)) {
      val candidateBytes = fixed.toByteArray(CP1252_CHARSET)
      val strictDecoder =
        Charsets.UTF_8.newDecoder()
          .onMalformedInput(CodingErrorAction.REPORT)
          .onUnmappableCharacter(CodingErrorAction.REPORT)
      val restored =
        runCatching { strictDecoder.decode(ByteBuffer.wrap(candidateBytes)).toString() }.getOrNull()
      if (restored != null && !restored.contains('\uFFFD') && restored != fixed) {
        fixed = restored
        fixCount++
      }
    }

    return fixed to fixCount
  }
}
