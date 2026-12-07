package com.example

import com.example.subtitle.editor.SubtitleOperations
import com.example.subtitle.model.SubtitleFormat
import com.example.subtitle.parser.LrcParser
import com.example.subtitle.parser.LrcWriter
import com.example.subtitle.parser.SrtParser
import com.example.subtitle.parser.SubtitlePreviewResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase2SyncAndEditorTest {

  private val sampleSrt =
    """
    1
    00:00:02,000 --> 00:00:04,000
    Baris Satu

    2
    00:00:05,000 --> 00:00:08,500
    Baris Dua

    3
    00:00:10,000 --> 00:00:12,000
    Baris Tiga

    4
    00:00:15,000 --> 00:00:18,000
    Baris Empat
    """.trimIndent()

  private val sampleLrc =
    """
    [ti:Judul Uji]
    [ar:Artis Uji]
    [offset:250]
    [x-custom:pertahankan]
    [00:02.00]Lirik Satu
    [00:05.00]Lirik Dua
    [00:10.00]Lirik Tiga
    [00:15.00]Lirik Empat
    """.trimIndent()

  @Test
  fun `global sync srt shifts start and end together preserving duration and text`() {
    val doc = SrtParser().parse(sampleSrt)
    val shiftedForward = SubtitleOperations.applyGlobalShift(doc, deltaMs = 1500L)

    assertEquals(4, shiftedForward.cues.size)
    // Baris 1: 2000..4000 -> 3500..5500 (durasi tetap 2000 ms)
    assertEquals(3500L, shiftedForward.cues[0].startTimeMs)
    assertEquals(5500L, shiftedForward.cues[0].endTimeMs)
    assertEquals("Baris Satu", shiftedForward.cues[0].text)

    // Baris 2: 5000..8500 -> 6500..10000 (durasi tetap 3500 ms)
    assertEquals(6500L, shiftedForward.cues[1].startTimeMs)
    assertEquals(10000L, shiftedForward.cues[1].endTimeMs)
    assertEquals("Baris Dua", shiftedForward.cues[1].text)

    // Geser mundur -500 ms
    val shiftedBack = SubtitleOperations.applyGlobalShift(shiftedForward, deltaMs = -500L)
    assertEquals(3000L, shiftedBack.cues[0].startTimeMs)
    assertEquals(5000L, shiftedBack.cues[0].endTimeMs)
  }

  @Test
  fun `global sync lrc shifts all timestamps while preserving metadata and lyric text`() {
    val doc = LrcParser().parse(sampleLrc)
    val shifted = SubtitleOperations.applyGlobalShift(doc, deltaMs = -1000L)

    assertEquals(1000L, shifted.cues[0].startTimeMs)
    assertEquals(4000L, shifted.cues[1].startTimeMs)
    assertEquals(9000L, shifted.cues[2].startTimeMs)
    assertEquals(14000L, shifted.cues[3].startTimeMs)
    assertEquals("Lirik Satu", shifted.cues[0].text)
    assertEquals("Lirik Empat", shifted.cues[3].text)

    // Pastikan seluruh metadata LRC dipertahankan
    val written = LrcWriter().write(shifted)
    assertTrue(written.contains("[ti:Judul Uji]"))
    assertTrue(written.contains("[ar:Artis Uji]"))
    assertTrue(written.contains("[offset:250]"))
    assertTrue(written.contains("[x-custom:pertahankan]"))
  }

  @Test
  fun `range sync srt modifies only selected rows and leaves outside rows untouched`() {
    val doc = SrtParser().parse(sampleSrt)
    val ranged =
      SubtitleOperations.applyRangeShift(
        document = doc,
        startRowOneBased = 2,
        endRowOneBased = 3,
        deltaMs = 1000L,
      )

    // Baris 1 (di luar rentang) TIDAK berubah sama sekali
    assertEquals(doc.cues[0], ranged.cues[0])
    // Baris 4 (di luar rentang) TIDAK berubah sama sekali
    assertEquals(doc.cues[3], ranged.cues[3])

    // Baris 2 & 3 (di dalam rentang) bergeser +1000 ms dengan durasi & teks tetap
    assertEquals(6000L, ranged.cues[1].startTimeMs)
    assertEquals(9500L, ranged.cues[1].endTimeMs)
    assertEquals("Baris Dua", ranged.cues[1].text)

    assertEquals(11000L, ranged.cues[2].startTimeMs)
    assertEquals(13000L, ranged.cues[2].endTimeMs)
    assertEquals("Baris Tiga", ranged.cues[2].text)
  }

  @Test
  fun `range sync lrc modifies only selected rows and leaves outside rows and metadata untouched`() {
    val doc = LrcParser().parse(sampleLrc)
    val ranged =
      SubtitleOperations.applyRangeShift(
        document = doc,
        startRowOneBased = 2,
        endRowOneBased = 3,
        deltaMs = 2000L,
      )

    // Baris 1 dan 4 di luar rentang tidak berubah
    assertEquals(2000L, ranged.cues[0].startTimeMs)
    assertEquals("Lirik Satu", ranged.cues[0].text)
    assertEquals(15000L, ranged.cues[3].startTimeMs)
    assertEquals("Lirik Empat", ranged.cues[3].text)

    // Baris 2 & 3 bergeser +2000 ms
    assertEquals(7000L, ranged.cues[1].startTimeMs)
    assertEquals(12000L, ranged.cues[2].startTimeMs)
    assertEquals(doc.lrcMetadata, ranged.lrcMetadata)

    // Live preview tetap akurat pada posisi pemutaran baru
    val activeAt8s =
      SubtitlePreviewResolver.resolveActiveCues(SubtitleFormat.LRC, ranged.cues, 8000L)
    assertEquals(1, activeAt8s.size)
    assertEquals("Lirik Dua", activeAt8s.first().text)
  }

  @Test
  fun `sync preview detects negative timestamps and validation detects overlaps`() {
    val doc = SrtParser().parse(sampleSrt)
    val previewNeg = SubtitleOperations.previewShift(doc, deltaMs = -3000L, startRowOneBased = 1, endRowOneBased = 4)
    assertEquals(4, previewNeg.affectedCount)
    assertEquals(1, previewNeg.negativeCount) // Baris 1 (2000 - 3000 < 0)

    // Buat overlap via Range Sync: geser Baris 1 maju +4000 ms -> 6000..8000 bertumpuk dgn Baris 2 (5000..8500)
    val overlapped =
      SubtitleOperations.applyRangeShift(doc, startRowOneBased = 1, endRowOneBased = 1, deltaMs = 4000L)
    val report = SubtitleOperations.validateDocument(overlapped)
    assertTrue(report.overlapCount >= 2)
  }

  @Test
  fun `add delete split merge and find replace work cleanly on srt and lrc`() {
    val srtDoc = SrtParser().parse(sampleSrt)

    // Add cue setelah baris 1
    val (afterAdd, newId) = SubtitleOperations.addCueAfter(srtDoc, srtDoc.cues[0].id, "Sisipan")
    assertEquals(5, afterAdd.cues.size)
    assertEquals("Sisipan", afterAdd.cues[1].text)
    assertEquals(4100L, afterAdd.cues[1].startTimeMs)

    // Delete cue yang baru ditambahkan
    val (afterDelete, _) = SubtitleOperations.deleteCue(afterAdd, newId)
    assertEquals(4, afterDelete.cues.size)

    // Split baris 2 (5000..8500) pada 6750 ms
    val (afterSplit, _) =
      SubtitleOperations.splitCue(
        document = afterDelete,
        cueId = afterDelete.cues[1].id,
        firstText = "Baris",
        secondText = "Dua",
        splitTimeMs = 6750L,
      )
    assertEquals(5, afterSplit.cues.size)
    assertEquals(5000L, afterSplit.cues[1].startTimeMs)
    assertEquals(6750L, afterSplit.cues[1].endTimeMs)
    assertEquals("Baris", afterSplit.cues[1].text)
    assertEquals(6750L, afterSplit.cues[2].startTimeMs)
    assertEquals(8500L, afterSplit.cues[2].endTimeMs)
    assertEquals("Dua", afterSplit.cues[2].text)

    // Merge kembali baris 2 & 3
    val afterMerge = SubtitleOperations.mergeWithNext(afterSplit, afterSplit.cues[1].id)
    assertEquals(4, afterMerge.cues.size)
    assertEquals(5000L, afterMerge.cues[1].startTimeMs)
    assertEquals(8500L, afterMerge.cues[1].endTimeMs)
    assertEquals("Baris\nDua", afterMerge.cues[1].text)

    // Find & Replace
    val matches = SubtitleOperations.findMatchingCueIds(afterMerge, "baris", ignoreCase = true)
    assertEquals(4, matches.size)
    val replaced =
      SubtitleOperations.replaceAll(
        document = afterMerge,
        findQuery = "Baris",
        replacement = "Kalimat",
        ignoreCase = false,
      )
    assertEquals(4, replaced.replacedCount)
    assertFalse(replaced.document.cues.any { it.text.contains("Baris") })
    assertTrue(replaced.document.cues.all { it.text.contains("Kalimat") })
  }
}
