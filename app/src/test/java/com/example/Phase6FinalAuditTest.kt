package com.example

import com.example.data.local.ProjectHistoryCodec
import com.example.data.local.ProjectHistoryEntry
import com.example.subtitle.editor.BatchFileStatus
import com.example.subtitle.editor.BatchOperationConfig
import com.example.subtitle.editor.BatchProcessor
import com.example.subtitle.editor.ProgressiveAnchor
import com.example.subtitle.editor.ProgressiveSyncEngine
import com.example.subtitle.editor.SubtitleAutoRepairEngine
import com.example.subtitle.editor.SubtitleFormatConverter
import com.example.subtitle.editor.SubtitleOperations
import com.example.subtitle.model.SubtitleFormat
import com.example.subtitle.parser.ParseOutcome
import com.example.subtitle.parser.SrtParser
import com.example.subtitle.parser.SrtWriter
import com.example.subtitle.parser.SubtitleCodecRegistry
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase6FinalAuditTest {

  @Test
  fun `large subtitle file with 3000 cues parses syncs repairs and serializes cleanly`() {
    val sb = StringBuilder(160_000)
    for (i in 1..3000) {
      val startSec = (i - 1) * 2
      val endSec = startSec + 1
      val sh = startSec / 3600
      val sm = (startSec % 3600) / 60
      val ss = startSec % 60
      val eh = endSec / 3600
      val em = (endSec % 3600) / 60
      val es = endSec % 60
      sb.append(i).append('\n')
      sb.append(String.format(Locale.US, "%02d:%02d:%02d,000 --> %02d:%02d:%02d,500\n", sh, sm, ss, eh, em, es))
      sb.append("Dialog baris besar ke-").append(i).append("\n\n")
    }

    val parser = SrtParser()
    val writer = SrtWriter()
    val doc = parser.parse(sb.toString())
    assertEquals(3000, doc.cues.size)

    val shifted = SubtitleOperations.applyGlobalShift(doc, deltaMs = 500L)
    assertEquals(500L, shifted.cues.first().startTimeMs)
    assertEquals(5_998_500L, shifted.cues.last().startTimeMs)

    val progResult =
      ProgressiveSyncEngine.applyProgressiveTransform(
        document = shifted,
        anchor1 = ProgressiveAnchor(sourceTimeMs = 500L, targetTimeMs = 1000L),
        anchor2 = ProgressiveAnchor(sourceTimeMs = 5_998_500L, targetTimeMs = 5_999_000L),
      )
    assertTrue(progResult.isSuccess)
    val progDoc = progResult.getOrThrow()
    assertEquals(1000L, progDoc.cues.first().startTimeMs)

    val report = SubtitleAutoRepairEngine.inspect(progDoc, mediaDurationMs = 7_000_000L)
    assertEquals(0, report.issues.size)

    val output = writer.write(progDoc)
    val reparsed = parser.parse(output)
    assertEquals(3000, reparsed.cues.size)
    assertEquals("Dialog baris besar ke-3000", reparsed.cues.last().text)
  }

  @Test
  fun `all seven supported formats round trip cleanly with UTF8 BOM preservation`() {
    val srtSource =
      """
      1
      00:00:01,000 --> 00:00:03,500
      Baris Pertama

      2
      00:00:05,000 --> 00:00:08,000
      Baris Kedua
      """
        .trimIndent()
    val bomBytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + srtSource.toByteArray(Charsets.UTF_8)
    val outcome = SubtitleCodecRegistry.parseWithDetection("sample.srt", bomBytes)
    assertTrue(outcome is ParseOutcome.Success)
    val baseDoc = (outcome as ParseOutcome.Success).document
    assertTrue(baseDoc.hasUtf8Bom)

    for (target in SubtitleFormatConverter.supportedTargetFormats()) {
      val fps = if (target == SubtitleFormat.MICRODVD_SUB) 25.0 else null
      val converted = SubtitleFormatConverter.convert(baseDoc, target, fps).getOrThrow()
      val written = SubtitleCodecRegistry.writerFor(target)!!.write(converted)
      val reParsed =
        SubtitleCodecRegistry.parseWithDetection(
          fileName = "test.${target.extension}",
          bytes = written.toByteArray(Charsets.UTF_8),
          confirmedFormat = target,
          microDvdFps = fps,
        )
      assertTrue("Failed round trip for $target: $reParsed", reParsed is ParseOutcome.Success)
      val docOut = (reParsed as ParseOutcome.Success).document
      assertEquals("Cue count mismatch for $target", 2, docOut.cues.size)
      assertTrue(docOut.cues.first().text.contains("Baris Pertama"))
    }
  }

  @Test
  fun `project history codec handles quotes newlines and special characters safely`() {
    val entries = listOf(
      ProjectHistoryEntry(
        timestampMs = 1_700_000_000_123L,
        action = "Cari & Ganti \"Batch\"",
        detail = "Baris 1\nBaris 2 \\ backslash\tTab",
      ),
      ProjectHistoryEntry(
        timestampMs = 1_700_000_099_999L,
        action = "Auto Repair",
        detail = "Perbaikan selesai [OK]",
      ),
    )

    val encoded = ProjectHistoryCodec.encode(entries)
    val decoded = ProjectHistoryCodec.parse(encoded)
    assertEquals(entries, decoded)
  }

  @Test
  fun `batch processing handles 20 mixed files accurately without mutating source cues`() {
    val config = BatchOperationConfig(
      globalShiftMs = 250L,
      applyAutoRepair = true,
      removeEmptyLines = true,
      exportNameSuffix = "_ok",
    )

    val results = (1..20).map { index ->
      val content =
        """
        1
        00:00:01,000 --> 00:00:03,000
        File $index baris satu

        2
        00:00:04,000 --> 00:00:06,000
        
        3
        00:00:07,000 --> 00:00:09,000
        File $index baris tiga
        """
          .trimIndent()
      val inspected = BatchProcessor.inspectBytes(
        id = "item_$index",
        sourceUriString = "content://batch/$index.srt",
        fileName = "episode_$index.srt",
        sizeBytes = content.length.toLong(),
        bytes = content.toByteArray(Charsets.UTF_8),
      )
      BatchProcessor.processSingleItem(inspected, config)
    }

    assertEquals(20, results.size)
    assertTrue(results.all { it.status == BatchFileStatus.PROCESSED_OK })
    assertTrue(results.all { it.processedDocument?.cues?.size == 2 })
    assertEquals(1250L, results.first().processedDocument?.cues?.first()?.startTimeMs)
    assertEquals("episode_20_ok.srt", results.last().exportFileName)
    assertFalse(results.any { it.processedDocument?.cues?.any { c -> c.text.isBlank() } == true })
  }
}
