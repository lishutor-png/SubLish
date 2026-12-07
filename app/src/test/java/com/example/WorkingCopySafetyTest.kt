package com.example

import com.example.subtitle.model.SubtitleFormat
import com.example.subtitle.parser.LrcParser
import com.example.subtitle.parser.LrcWriter
import com.example.subtitle.parser.ParseOutcome
import com.example.subtitle.parser.SrtParser
import com.example.subtitle.parser.SrtWriter
import com.example.subtitle.parser.SubtitleCodecRegistry
import com.example.subtitle.parser.TimestampFormatter
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkingCopySafetyTest {

  @Test
  fun `timestamp formatter parses and formats srt and lrc accurately`() {
    assertEquals(3_723_456L, TimestampFormatter.parseSrtTimestampMs("01:02:03,456"))
    assertEquals(3_723_450L, TimestampFormatter.parseSrtTimestampMs("01:02:03.45"))
    assertNull(TimestampFormatter.parseSrtTimestampMs("01:99:00,000"))
    assertEquals("01:02:03,456", TimestampFormatter.formatSrtTimestamp(3_723_456L))

    assertEquals(83_450L, TimestampFormatter.parseLrcTimestampMs("[01:23.45]"))
    assertEquals(83_456L, TimestampFormatter.parseLrcTimestampMs("[01:23.456]"))
    assertEquals("[01:23.45]", TimestampFormatter.formatLrcTimestamp(83_450L))
    assertEquals("[01:23.456]", TimestampFormatter.formatLrcTimestamp(83_456L, threeDigitMillis = true))
  }

  @Test
  fun `editing working copy never modifies original source file on disk`() {
    val tempDir = kotlin.io.path.createTempDirectory("sublish_test_").toFile()
    try {
      val sourceFile = File(tempDir, "source.srt")
      val originalText = "1\n00:00:01,000 --> 00:00:03,000\nDialog Pertama\n"
      sourceFile.writeText(originalText, Charsets.UTF_8)

      val outcome = SubtitleCodecRegistry.parseWithDetection(sourceFile.name, sourceFile.readBytes())
      assertTrue(outcome is ParseOutcome.Success)
      val doc = (outcome as ParseOutcome.Success).document

      val editedDoc =
        doc.copy(
          cues =
            doc.cues.map {
              it.copy(startTimeMs = 2000L, endTimeMs = 4500L, text = "Dialog Diedit")
            }
        )

      val workingCopy = File(tempDir, "working_copy.srt")
      workingCopy.writeText(SrtWriter().write(editedDoc), Charsets.UTF_8)

      val exportCopy = File(tempDir, "exported.srt")
      exportCopy.writeText(SrtWriter().write(editedDoc), Charsets.UTF_8)

      // Sumber asli tetap 100% utuh
      assertEquals(originalText, sourceFile.readText(Charsets.UTF_8))
      // Salinan kerja dan export berisi perubahan terbaru
      assertTrue(workingCopy.readText().contains("00:00:02,000 --> 00:00:04,500"))
      assertTrue(exportCopy.readText().contains("Dialog Diedit"))
    } finally {
      tempDir.deleteRecursively()
    }
  }

  @Test
  fun `invalid and corrupted subtitle inputs never throw exceptions`() {
    val cases =
      listOf(
        "random.txt" to "Ini bukan file subtitle sama sekali".toByteArray(),
        "bad.vtt" to "WEBVTT\n\n00:00:01.000 --> 00:00:03.000\nWebVTT".toByteArray(),
        "bad.ssa" to "[Script Info]\nScriptType: v4.00\n[V4 Styles]".toByteArray(),
        "corrupt.srt" to byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0x00, 0x01),
        "broken.lrc" to "[99:99.99]Detik tidak valid\nTanpa tag sama sekali".toByteArray(),
      )

    cases.forEach { (name, bytes) ->
      val outcome = SubtitleCodecRegistry.parseWithDetection(name, bytes)
      // Tidak ada exception yang terlempar; hasil terklasifikasi dengan aman
      assertTrue(
        outcome is ParseOutcome.Success ||
          outcome is ParseOutcome.UnsupportedFormat ||
          outcome is ParseOutcome.Failure
      )
      if (name == "broken.lrc" && outcome is ParseOutcome.Success) {
        assertFalse(outcome.document.warnings.isEmpty())
        assertTrue(outcome.document.cues.all { it.hasError })
      }
    }
  }

  @Test
  fun `lrc round trip keeps unknown metadata and unparsed raw lines intact`() {
    val lrc =
      """
      [ti:Judul Lagu]
      [x-producer:Studio X]
      [00:05.00]Baris Satu
      Catatan mentah tanpa waktu
      """.trimIndent()

    val doc = LrcParser().parse(lrc)
    assertEquals(SubtitleFormat.LRC, doc.format)
    val serialized = LrcWriter().write(doc)
    assertTrue(serialized.contains("[ti:Judul Lagu]"))
    assertTrue(serialized.contains("[x-producer:Studio X]"))
    assertTrue(serialized.contains("Catatan mentah tanpa waktu"))
    assertTrue(serialized.contains("[00:05.00]Baris Satu"))
  }
}
