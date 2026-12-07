package com.example

import com.example.data.local.ProjectHistoryCodec
import com.example.subtitle.editor.BatchFileStatus
import com.example.subtitle.editor.BatchOperationConfig
import com.example.subtitle.editor.BatchProcessor
import com.example.subtitle.editor.SubtitleFormatConverter
import com.example.subtitle.editor.SubtitleToolsEngine
import com.example.subtitle.model.SubtitleDocument
import com.example.subtitle.model.SubtitleFormat
import com.example.subtitle.parser.AssSsaParser
import com.example.subtitle.parser.LrcParser
import com.example.subtitle.parser.LrcWriter
import com.example.subtitle.parser.SrtParser
import com.example.subtitle.parser.SrtWriter
import com.example.subtitle.parser.SubtitleCodecRegistry
import com.example.subtitle.parser.VttParser
import com.example.subtitle.parser.VttWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase5BatchAndToolsTest {

  @Test
  fun `batch processing handles mixed formats and isolates unconfirmed or VobSub files`() {
    val srtBytes =
      """
      1
      00:00:01,000 --> 00:00:03,000
      Halo Dunia

      2
      00:00:02,500 --> 00:00:05,000
      Baris bertumpuk
      """
        .trimIndent()
        .toByteArray(Charsets.UTF_8)

    val lrcBytes =
      """
      [ti:Lagu Test]
      [ar:Artis SubLish]
      [00:10.00]Baris pertama
      [00:14.50]Baris kedua
      """
        .trimIndent()
        .toByteArray(Charsets.UTF_8)

    val unknownBytes = "Ini teks acak tanpa format subtitle jelas".toByteArray(Charsets.UTF_8)
    val microDvdNeedsFpsBytes = "{24}{72}Dialog MicroDVD".toByteArray(Charsets.UTF_8)
    val vobSubHeaderBytes = "# VobSub index file, v7\nlangidx: 0".toByteArray(Charsets.UTF_8)

    val srtItem =
      BatchProcessor.inspectBytes(
        id = "1",
        sourceUriString = "content://sub/1.srt",
        fileName = "episode1.srt",
        sizeBytes = srtBytes.size.toLong(),
        bytes = srtBytes,
      )
    val lrcItem =
      BatchProcessor.inspectBytes(
        id = "2",
        sourceUriString = "content://sub/2.lrc",
        fileName = "song.lrc",
        sizeBytes = lrcBytes.size.toLong(),
        bytes = lrcBytes,
      )
    val unknownItem =
      BatchProcessor.inspectBytes(
        id = "3",
        sourceUriString = "content://sub/3.txt",
        fileName = "catatan.txt",
        sizeBytes = unknownBytes.size.toLong(),
        bytes = unknownBytes,
      )
    val fpsItem =
      BatchProcessor.inspectBytes(
        id = "4",
        sourceUriString = "content://sub/4.sub",
        fileName = "movie.sub",
        sizeBytes = microDvdNeedsFpsBytes.size.toLong(),
        bytes = microDvdNeedsFpsBytes,
      )
    val vobItem =
      BatchProcessor.inspectBytes(
        id = "5",
        sourceUriString = "content://sub/5.idx",
        fileName = "movie.idx",
        sizeBytes = vobSubHeaderBytes.size.toLong(),
        bytes = vobSubHeaderBytes,
      )

    assertEquals(BatchFileStatus.READY, srtItem.status)
    assertEquals(BatchFileStatus.READY, lrcItem.status)
    assertEquals(BatchFileStatus.NEEDS_FORMAT_CONFIRMATION, unknownItem.status)
    assertEquals(BatchFileStatus.NEEDS_MICRODVD_FPS, fpsItem.status)
    assertEquals(BatchFileStatus.UNSUPPORTED_VOBSUB, vobItem.status)

    val config =
      BatchOperationConfig(
        globalShiftMs = 1_000L,
        applyAutoRepair = true,
        findQuery = "Dunia",
        replaceQuery = "SubLish",
        exportNameSuffix = "_fixed",
      )

    val results =
      listOf(srtItem, lrcItem, unknownItem, fpsItem, vobItem).map {
        BatchProcessor.processSingleItem(it, config)
      }

    // File valid tetap berhasil diproses meski ada item bermasalah/belum dikonfirmasi
    assertEquals(BatchFileStatus.PROCESSED_OK, results[0].status)
    assertEquals(BatchFileStatus.PROCESSED_OK, results[1].status)
    // File belum dikonfirmasi / butuh FPS / VobSub tidak dipaksa diproses
    assertEquals(BatchFileStatus.NEEDS_FORMAT_CONFIRMATION, results[2].status)
    assertEquals(BatchFileStatus.NEEDS_MICRODVD_FPS, results[3].status)
    assertEquals(BatchFileStatus.UNSUPPORTED_VOBSUB, results[4].status)

    val processedSrt = results[0].processedDocument!!
    assertEquals(2_000L, processedSrt.cues[0].startTimeMs)
    assertEquals("Halo SubLish", processedSrt.cues[0].text)
    assertTrue(processedSrt.cues[1].startTimeMs >= processedSrt.cues[0].endTimeMs!!)
    assertEquals("episode1_fixed.srt", results[0].exportFileName)

    val processedLrc = results[1].processedDocument!!
    assertEquals(2, processedLrc.lrcMetadata.size)
    assertEquals(11_000L, processedLrc.cues[0].startTimeMs)
    assertEquals("song_fixed.lrc", results[1].exportFileName)

    val summary = BatchProcessor.summarize(results)
    assertEquals(5, summary.totalFiles)
    assertEquals(2, summary.processedSuccessCount)
    assertEquals(1, summary.processedFailedCount) // VobSub
    assertEquals(2, summary.skippedUnconfirmedCount) // unknown + microDvdFps

    val serializedSrt = BatchProcessor.serializeForExport(results[0]).getOrThrow()
    assertTrue(serializedSrt.first.contains("Halo SubLish"))
  }

  @Test
  fun `batch supports per-file custom config vs global config and conversion failure isolation`() {
    val srtA =
      """
      1
      00:00:01,000 --> 00:00:02,000
      Baris A
      """
        .trimIndent()
        .toByteArray()
    val srtB =
      """
      1
      00:00:05,000 --> 00:00:06,000
      Baris B
      """
        .trimIndent()
        .toByteArray()

    val itemA =
      BatchProcessor.inspectBytes("a", "u://a", "a.srt", srtA.size.toLong(), srtA)
    val itemB =
      BatchProcessor.inspectBytes("b", "u://b", "b.srt", srtB.size.toLong(), srtB).copy(
        useCustomConfig = true,
        exportFileName = "custom_b.vtt",
        customConfig =
          BatchOperationConfig(
            globalShiftMs = -2_000L,
            applyAutoRepair = false,
            targetExportFormat = SubtitleFormat.VTT,
          ),
      )
    // Item C sengaja minta konversi ke MicroDVD tanpa FPS -> gagal hanya pada C, A & B tetap sukses
    val itemC =
      BatchProcessor.inspectBytes("c", "u://c", "c.srt", srtB.size.toLong(), srtB).copy(
        useCustomConfig = true,
        customConfig =
          BatchOperationConfig(
            targetExportFormat = SubtitleFormat.MICRODVD_SUB,
            targetMicroDvdFps = null,
          ),
      )

    val globalCfg = BatchOperationConfig(globalShiftMs = 500L, exportNameSuffix = "_g")
    val out =
      listOf(itemA, itemB, itemC).map { item ->
        val cfg = BatchProcessor.resolveEffectiveConfig(item, applySameToAll = false, globalCfg)
        BatchProcessor.processSingleItem(item, cfg)
      }

    assertEquals(BatchFileStatus.PROCESSED_OK, out[0].status)
    assertEquals(1_500L, out[0].processedDocument!!.cues[0].startTimeMs)
    assertEquals("a_g.srt", out[0].exportFileName)

    assertEquals(BatchFileStatus.PROCESSED_OK, out[1].status)
    assertEquals(SubtitleFormat.VTT, out[1].processedDocument!!.format)
    assertEquals(3_000L, out[1].processedDocument!!.cues[0].startTimeMs)
    assertEquals("custom_b.vtt", out[1].exportFileName)

    assertEquals(BatchFileStatus.PROCESSED_FAILED, out[2].status)
  }

  @Test
  fun `batch processes large 5000-cue subtitle file cleanly and exports valid output`() {
    val sb = StringBuilder(5000 * 64)
    for (i in 1..5000) {
      val startSec = i * 2L
      val endSec = startSec + 1L
      sb.append(i).append('\n')
      sb.append(
        String.format(
          java.util.Locale.US,
          "%02d:%02d:%02d,000 --> %02d:%02d:%02d,500\n",
          startSec / 3600,
          (startSec % 3600) / 60,
          startSec % 60,
          endSec / 3600,
          (endSec % 3600) / 60,
          endSec % 60,
        )
      )
      sb.append("Dialog nomor ").append(i).append(" dengan teks panjang untuk uji batch.\n\n")
    }
    val bytes = sb.toString().toByteArray(Charsets.UTF_8)
    val item = BatchProcessor.inspectBytes("big", "u://big", "large_5000.srt", bytes.size.toLong(), bytes)
    assertEquals(BatchFileStatus.READY, item.status)
    assertEquals(5000, item.document?.cues?.size)

    val cfg =
      BatchOperationConfig(
        globalShiftMs = 250L,
        applyAutoRepair = false,
        wrapMaxCharsPerLine = 32,
        maxLinesPerCue = 2,
      )
    val processed = BatchProcessor.processSingleItem(item, cfg)
    assertEquals(BatchFileStatus.PROCESSED_OK, processed.status)
    assertEquals(2_250L, processed.processedDocument!!.cues.first().startTimeMs)

    val serialized = BatchProcessor.serializeForExport(processed).getOrThrow()
    assertTrue(serialized.first.contains("5000\n"))
  }

  @Test
  fun `subtitle tools handle case-sensitive selective replace, wrap preserving ASS tags, merge, split, empty removal, and long check`() {
    val srtDoc =
      SrtParser().parse(
        """
        1
        00:00:01,000 --> 00:00:03,000
        Saya suka Kopi dan kopi hangat

        2
        00:00:03,100 --> 00:00:04,500
        Pendek

        3
        00:00:05,000 --> 00:00:06,000
           

        4
        00:00:07,000 --> 00:00:09,000
        Kalimat ini sangat panjang sekali sehingga melebihi empat puluh dua karakter per baris dan perlu dipecah
        """
          .trimIndent()
      )

    // Find & Replace case-sensitive hanya pada baris #1
    val matches = SubtitleToolsEngine.findOccurrences(srtDoc, "Kopi", ignoreCase = false)
    assertEquals(1, matches.size)
    val selectiveReplace =
      SubtitleToolsEngine.previewFindReplace(
        document = srtDoc,
        findQuery = "Kopi",
        replacement = "Teh",
        ignoreCase = false,
        selectedCueIds = setOf(srtDoc.cues[0].id),
      )
    assertEquals("Saya suka Teh dan kopi hangat", selectiveReplace.updatedDocument.cues[0].text)

    // Remove empty cues
    val emptyRemoved = SubtitleToolsEngine.previewRemoveEmptyLinesAndCues(srtDoc)
    assertEquals(3, emptyRemoved.updatedDocument.cues.size)

    // Long subtitle checker
    val longReport = SubtitleToolsEngine.inspectLongSubtitles(emptyRemoved.updatedDocument, maxCharsPerLine = 42, maxLinesPerCue = 2)
    assertTrue(longReport.flaggedCues.any { it.rowNumber == 3 })

    // Split long cue
    val splitPreview = SubtitleToolsEngine.previewSplitLongCues(emptyRemoved.updatedDocument, maxCharsPerCue = 60)
    assertTrue(splitPreview.updatedDocument.cues.size > emptyRemoved.updatedDocument.cues.size)

    // Merge short adjacent cues (baris #1 dan #2 gap 100ms)
    val mergedPreview = SubtitleToolsEngine.previewMergeShortAdjacentCues(emptyRemoved.updatedDocument, maxGapMs = 200L)
    assertEquals(2, mergedPreview.updatedDocument.cues.size)

    // Enforce max lines & flatten multiline
    val wrapped = SubtitleToolsEngine.previewWrapLines(emptyRemoved.updatedDocument, maxCharsPerLine = 28)
    val maxTwoLines = SubtitleToolsEngine.previewEnforceMaxLines(wrapped.updatedDocument, maxLinesPerCue = 2)
    assertTrue(maxTwoLines.updatedDocument.cues.all { it.text.lines().size <= 2 })
    val flattened = SubtitleToolsEngine.previewFlattenMultiline(wrapped.updatedDocument)
    assertTrue(flattened.updatedDocument.cues.none { it.text.contains('\n') })

    // Wrap ASS preserving leading override tag & Script Info
    val assText =
      """
      [Script Info]
      Title: Test ASS

      [V4+ Styles]
      Format: Name, Fontname, Fontsize, PrimaryColour, SecondaryColour, OutlineColour, BackColour, Bold, Italic, Underline, StrikeOut, ScaleX, ScaleY, Spacing, Angle, BorderStyle, Outline, Shadow, Alignment, MarginL, MarginR, MarginV, Encoding
      Style: Default,Arial,20,&H00FFFFFF,&H000000FF,&H00000000,&H00000000,0,0,0,0,100,100,0,0,1,2,2,2,10,10,10,1

      [Events]
      Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
      Dialogue: 0,0:00:01.00,0:00:04.00,Default,,0,0,0,,{\i1}Ini teks ASS panjang yang harus dibungkus rapi tanpa merusak tag
      """
        .trimIndent()
    val assDoc = AssSsaParser(SubtitleFormat.ASS).parse(assText)
    val wrappedAss = SubtitleToolsEngine.previewWrapLines(assDoc, maxCharsPerLine = 24)
    val resultText = wrappedAss.updatedDocument.cues[0].text
    assertTrue(resultText.startsWith("{\\i1}"))
    assertTrue(resultText.contains("\\N"))
    assertNotNull(wrappedAss.updatedDocument.assMeta)
  }

  @Test
  fun `timestamp format tools control LRC precision and VTT compact output`() {
    val lrcDoc = LrcParser().parse("[ti:Judul]\n[00:12.34]Lirik pertama")
    val to3Digits = SubtitleToolsEngine.previewTimestampFormatChange(lrcDoc, lrcThreeDigitMillis = true)
    val written3 = LrcWriter().write(to3Digits.updatedDocument)
    assertTrue(written3.contains("[00:12.340]Lirik pertama"))
    assertTrue(written3.contains("[ti:Judul]"))

    val to2Digits = SubtitleToolsEngine.previewTimestampFormatChange(lrcDoc, lrcThreeDigitMillis = false)
    val written2 = LrcWriter().write(to2Digits.updatedDocument)
    assertTrue(written2.contains("[00:12.34]Lirik pertama"))

    val vttDoc =
      VttParser().parse(
        """
        WEBVTT

        00:01:05.250 --> 00:01:08.500
        Halo VTT
        """
          .trimIndent()
      )
    val vttCompact = SubtitleToolsEngine.previewTimestampFormatChange(vttDoc, vttCompactTimestamps = true)
    val writtenCompact = VttWriter().write(vttCompact.updatedDocument)
    assertTrue(writtenCompact.contains("01:05.250 --> 01:08.500"))
  }

  @Test
  fun `format conversion produces accurate loss warnings and preserves cues across formats`() {
    val assDoc =
      AssSsaParser(SubtitleFormat.ASS).parse(
        """
        [Script Info]
        Title: Styling Demo

        [Events]
        Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
        Dialogue: 0,0:00:01.00,0:00:03.00,Default,,0,0,0,,{\b1}Halo{\b0}\NDunia
        """
          .trimIndent()
      )

    val warnings = SubtitleFormatConverter.computeConversionAndExportWarnings(assDoc, SubtitleFormat.SRT)
    assertTrue(warnings.any { it.contains("Styles", ignoreCase = true) })

    val srtConverted = SubtitleFormatConverter.convert(assDoc, SubtitleFormat.SRT).getOrThrow()
    assertEquals(SubtitleFormat.SRT, srtConverted.format)
    assertEquals("Halo\nDunia", srtConverted.cues[0].text)
    val srtOut = SrtWriter().write(srtConverted)
    assertTrue(srtOut.contains("00:00:01,000 --> 00:00:03,000"))

    // Konversi ke MicroDVD tanpa FPS harus gagal dengan pesan jelas
    val microNoFps = SubtitleFormatConverter.convert(srtConverted, SubtitleFormat.MICRODVD_SUB, null)
    assertTrue(microNoFps.isFailure)

    val microWithFps = SubtitleFormatConverter.convert(srtConverted, SubtitleFormat.MICRODVD_SUB, 25.0).getOrThrow()
    assertEquals(25L, microWithFps.cues[0].startFrame)
    assertEquals(75L, microWithFps.cues[0].endFrame)
  }

  @Test
  fun `project history codec persists sync and repair history cleanly and sequential previews undo safely`() {
    var syncJson = "[]"
    syncJson = ProjectHistoryCodec.append(syncJson, "Global Sync", "+500 ms ke 20 baris \"intro\"", 1000L)
    syncJson = ProjectHistoryCodec.append(syncJson, "Progressive Sync", "Skala 1.0020x", 2000L)
    val parsedSync = ProjectHistoryCodec.parse(syncJson)
    assertEquals(2, parsedSync.size)
    assertEquals("Progressive Sync", parsedSync[0].action)
    assertEquals("Global Sync", parsedSync[1].action)
    assertEquals("+500 ms ke 20 baris \"intro\"", parsedSync[1].detail)

    // Simulasi Undo/Redo berurutan pada dokumen
    val initial = SrtParser().parse("1\n00:00:01,000 --> 00:00:02,000\nHalo dunia subtitle panjang")
    val undoStack = ArrayDeque<SubtitleDocument>()
    val redoStack = ArrayDeque<SubtitleDocument>()

    undoStack.addLast(initial)
    val afterReplace =
      SubtitleToolsEngine.previewFindReplace(initial, "dunia", "SubLish", ignoreCase = true).updatedDocument
    undoStack.addLast(afterReplace)
    val afterWrap =
      SubtitleToolsEngine.previewWrapLines(afterReplace, maxCharsPerLine = 18).updatedDocument

    var current = afterWrap
    assertTrue(current.cues[0].text.contains('\n'))

    // Undo step 1 -> kembali ke afterReplace
    redoStack.addLast(current)
    current = undoStack.removeLast()
    assertEquals("Halo SubLish subtitle panjang", current.cues[0].text)

    // Undo step 2 -> kembali ke initial
    redoStack.addLast(current)
    current = undoStack.removeLast()
    assertEquals("Halo dunia subtitle panjang", current.cues[0].text)

    // Redo -> kembali ke afterReplace lalu afterWrap
    undoStack.addLast(current)
    current = redoStack.removeLast()
    assertEquals("Halo SubLish subtitle panjang", current.cues[0].text)
    current = redoStack.removeLast()
    assertTrue(current.cues[0].text.contains('\n'))
  }
}
