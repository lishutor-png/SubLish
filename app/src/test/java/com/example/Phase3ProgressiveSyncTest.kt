package com.example

import com.example.subtitle.editor.ProgressiveAnchor
import com.example.subtitle.editor.ProgressiveCalculationResult
import com.example.subtitle.editor.ProgressiveSyncEngine
import com.example.subtitle.parser.LrcParser
import com.example.subtitle.parser.LrcWriter
import com.example.subtitle.parser.SrtParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase3ProgressiveSyncTest {

  private val sampleSrt =
    """
    1
    00:00:10,000 --> 00:00:12,000
    Dialog Satu

    2
    00:00:20,000 --> 00:00:22,500
    Dialog Dua

    3
    00:00:30,000 --> 00:00:32,000
    Dialog Tiga

    4
    00:00:40,000 --> 00:00:43,000
    Dialog Empat
    """.trimIndent()

  private val sampleLrc =
    """
    [ti:Lagu Drift]
    [ar:SubLish]
    [offset:150]
    [x-meta:utuh]
    [00:10.00]Baris Satu
    [00:20.00]Baris Dua
    [00:30.00]Baris Tiga
    [00:40.00]Baris Empat
    """.trimIndent()

  @Test
  fun `slowing drift full progressive sync srt scales start and end proportionally`() {
    val doc = SrtParser().parse(sampleSrt)
    // Anchor 1: 10s -> 11s (+1000 ms), Anchor 2: 40s -> 44s (+4000 ms)
    // scale = (44000 - 11000) / (40000 - 10000) = 33000 / 30000 = 1.1
    // offset = 11000 - 10000 * 1.1 = 0
    val a1 = ProgressiveAnchor(sourceTimeMs = 10_000L, targetTimeMs = 11_000L)
    val a2 = ProgressiveAnchor(sourceTimeMs = 40_000L, targetTimeMs = 44_000L)

    val preview = ProgressiveSyncEngine.calculateAndPreview(doc, a1, a2)
    assertTrue(preview is ProgressiveCalculationResult.Valid)
    val valid = preview as ProgressiveCalculationResult.Valid
    assertEquals(1.1, valid.scale, 1e-6)
    assertEquals(0.0, valid.offsetMs, 1e-4)
    assertEquals(4, valid.affectedCount)
    assertEquals(0, valid.negativeCount)
    assertEquals(0, valid.collisionCount)

    val applied = ProgressiveSyncEngine.applyProgressiveTransform(doc, a1, a2).getOrThrow()
    // Baris 1: 10000..12000 -> 11000..13200 (durasi relatif ikut diskalakan 2000 -> 2200)
    assertEquals(11_000L, applied.cues[0].startTimeMs)
    assertEquals(13_200L, applied.cues[0].endTimeMs)
    assertEquals("Dialog Satu", applied.cues[0].text)

    // Baris 2: 20000..22500 -> 22000..24750
    assertEquals(22_000L, applied.cues[1].startTimeMs)
    assertEquals(24_750L, applied.cues[1].endTimeMs)

    // Baris 4: 40000..43000 -> 44000..47300
    assertEquals(44_000L, applied.cues[3].startTimeMs)
    assertEquals(47_300L, applied.cues[3].endTimeMs)
    assertEquals("Dialog Empat", applied.cues[3].text)
  }

  @Test
  fun `speeding drift full progressive sync works on srt and lrc preserving metadata`() {
    val srtDoc = SrtParser().parse(sampleSrt)
    // Subtitle semakin cepat: 10s -> 10s, 40s -> 34s => scale = 24000 / 30000 = 0.8, offset = 2000
    val a1 = ProgressiveAnchor(sourceTimeMs = 10_000L, targetTimeMs = 10_000L)
    val a2 = ProgressiveAnchor(sourceTimeMs = 40_000L, targetTimeMs = 34_000L)

    val appliedSrt = ProgressiveSyncEngine.applyProgressiveTransform(srtDoc, a1, a2).getOrThrow()
    assertEquals(10_000L, appliedSrt.cues[0].startTimeMs)
    assertEquals(11_600L, appliedSrt.cues[0].endTimeMs) // 12000 * 0.8 + 2000 = 11600
    assertEquals(18_000L, appliedSrt.cues[1].startTimeMs) // 20000 * 0.8 + 2000 = 18000
    assertEquals(26_000L, appliedSrt.cues[2].startTimeMs)
    assertEquals(34_000L, appliedSrt.cues[3].startTimeMs)

    val lrcDoc = LrcParser().parse(sampleLrc)
    val appliedLrc = ProgressiveSyncEngine.applyProgressiveTransform(lrcDoc, a1, a2).getOrThrow()
    assertEquals(10_000L, appliedLrc.cues[0].startTimeMs)
    assertEquals(18_000L, appliedLrc.cues[1].startTimeMs)
    assertEquals(26_000L, appliedLrc.cues[2].startTimeMs)
    assertEquals(34_000L, appliedLrc.cues[3].startTimeMs)
    assertEquals("Baris Satu", appliedLrc.cues[0].text)
    assertEquals(lrcDoc.lrcMetadata, appliedLrc.lrcMetadata)

    val written = LrcWriter().write(appliedLrc)
    assertTrue(written.contains("[ti:Lagu Drift]"))
    assertTrue(written.contains("[offset:150]"))
    assertTrue(written.contains("[x-meta:utuh]"))
  }

  @Test
  fun `positive and negative time differences detect negative timestamps safely`() {
    val doc = SrtParser().parse(sampleSrt)
    // Anchor 1: 10s -> 2s (-8000 ms), Anchor 2: 40s -> 47s (+7000 ms)
    // scale = 45000 / 30000 = 1.5, offset = 2000 - 15000 = -13000 ms
    // Baris 1 (10s) -> 2000 (positif, delta -8000)
    // Uji baris awal lebih kecil: buat Anchor 1: 20s -> 5s, Anchor 2: 40s -> 35s
    // scale = 30000 / 20000 = 1.5, offset = 5000 - 30000 = -25000 ms
    // Baris 1 (10s) -> 10000 * 1.5 - 25000 = -10000 ms (negatif!)
    // Baris 4 (40s) -> 40000 * 1.5 - 25000 = 35000 ms (delta -5000 ms)
    val a1 = ProgressiveAnchor(sourceTimeMs = 20_000L, targetTimeMs = 5_000L)
    val a2 = ProgressiveAnchor(sourceTimeMs = 40_000L, targetTimeMs = 35_000L)

    val calc = ProgressiveSyncEngine.calculateAndPreview(doc, a1, a2) as ProgressiveCalculationResult.Valid
    assertEquals(1.5, calc.scale, 1e-6)
    assertEquals(-25_000.0, calc.offsetMs, 1e-4)
    assertEquals(1, calc.negativeCount)
    assertTrue(calc.previewRows[0].wouldBecomeNegative)
    assertEquals(0L, calc.previewRows[0].newStartMs) // clamped to 0 in preview
    // Baris 2 (20s -> 5s): delta negatif (-15000)
    assertEquals(-15_000L, calc.previewRows[1].deltaMs)

    // Jika delta positif + negatif: 10s -> 5s (-5000), 40s -> 50s (+10000) -> scale = 1.5, offset = -10000
    val mixCalc =
      ProgressiveSyncEngine.calculateAndPreview(
        doc,
        ProgressiveAnchor(10_000L, 5_000L),
        ProgressiveAnchor(40_000L, 50_000L),
      ) as ProgressiveCalculationResult.Valid
    assertEquals(-5_000L, mixCalc.previewRows[0].deltaMs)
    assertEquals(10_000L, mixCalc.previewRows[3].deltaMs)
  }

  @Test
  fun `range progressive sync leaves outside rows completely untouched on srt and lrc`() {
    val srtDoc = SrtParser().parse(sampleSrt)
    val a1 = ProgressiveAnchor(sourceTimeMs = 20_000L, targetTimeMs = 22_000L)
    val a2 = ProgressiveAnchor(sourceTimeMs = 30_000L, targetTimeMs = 34_000L)
    // scale = 12000 / 10000 = 1.2, offset = 22000 - 24000 = -2000

    val rangedSrt =
      ProgressiveSyncEngine.applyProgressiveTransform(
          document = srtDoc,
          anchor1 = a1,
          anchor2 = a2,
          startRowOneBased = 2,
          endRowOneBased = 3,
        )
        .getOrThrow()

    // Baris 1 & 4 tidak boleh berubah sama sekali
    assertEquals(srtDoc.cues[0], rangedSrt.cues[0])
    assertEquals(srtDoc.cues[3], rangedSrt.cues[3])
    // Baris 2: 20000..22500 -> 22000..25000
    assertEquals(22_000L, rangedSrt.cues[1].startTimeMs)
    assertEquals(25_000L, rangedSrt.cues[1].endTimeMs)
    // Baris 3: 30000..32000 -> 34000..36400
    assertEquals(34_000L, rangedSrt.cues[2].startTimeMs)
    assertEquals(36_400L, rangedSrt.cues[2].endTimeMs)

    val lrcDoc = LrcParser().parse(sampleLrc)
    val rangedLrc =
      ProgressiveSyncEngine.applyProgressiveTransform(
          document = lrcDoc,
          anchor1 = a1,
          anchor2 = a2,
          startRowOneBased = 2,
          endRowOneBased = 3,
        )
        .getOrThrow()
    assertEquals(lrcDoc.cues[0], rangedLrc.cues[0])
    assertEquals(lrcDoc.cues[3], rangedLrc.cues[3])
    assertEquals(22_000L, rangedLrc.cues[1].startTimeMs)
    assertEquals(34_000L, rangedLrc.cues[2].startTimeMs)
    assertEquals(lrcDoc.lrcMetadata, rangedLrc.lrcMetadata)
  }

  @Test
  fun `invalid or equal anchor times are rejected safely`() {
    val doc = SrtParser().parse(sampleSrt)

    // 1. source1 == source2
    val sameSource =
      ProgressiveSyncEngine.calculateAndPreview(
        doc,
        ProgressiveAnchor(10_000L, 11_000L),
        ProgressiveAnchor(10_000L, 22_000L),
      )
    assertTrue(sameSource is ProgressiveCalculationResult.Invalid)
    assertTrue(
      ProgressiveSyncEngine.applyProgressiveTransform(
          doc,
          ProgressiveAnchor(10_000L, 11_000L),
          ProgressiveAnchor(10_000L, 22_000L),
        )
        .isFailure
    )

    // 2. target1 == target2
    val sameTarget =
      ProgressiveSyncEngine.calculateAndPreview(
        doc,
        ProgressiveAnchor(10_000L, 15_000L),
        ProgressiveAnchor(30_000L, 15_000L),
      )
    assertTrue(sameTarget is ProgressiveCalculationResult.Invalid)

    // 3. Arah terbalik (scale < 0)
    val reversed =
      ProgressiveSyncEngine.calculateAndPreview(
        doc,
        ProgressiveAnchor(10_000L, 30_000L),
        ProgressiveAnchor(40_000L, 20_000L),
      )
    assertTrue(reversed is ProgressiveCalculationResult.Invalid)
  }

  @Test
  fun `millisecond rounding and collision detection work accurately`() {
    // 10000 * (1000 / 3000) + 0 = 3333.333... -> dibulatkan ke 3333
    val roundedDown = ProgressiveSyncEngine.transformTimeMs(10_000L, 1.0 / 3.0, 0.0)
    assertEquals(3333L, roundedDown)

    // 20000 * (1000 / 3000) + 0 = 6666.666... -> dibulatkan ke 6667
    val roundedUp = ProgressiveSyncEngine.transformTimeMs(20_000L, 1.0 / 3.0, 0.0)
    assertEquals(6667L, roundedUp)

    // Deteksi tabrakan saat hanya baris 1-2 digeser progresif melewati baris 3 (30000..32000)
    val doc = SrtParser().parse(sampleSrt)
    val calcCollision =
      ProgressiveSyncEngine.calculateAndPreview(
        document = doc,
        anchor1 = ProgressiveAnchor(10_000L, 25_000L),
        anchor2 = ProgressiveAnchor(20_000L, 35_000L),
        startRowOneBased = 1,
        endRowOneBased = 2,
      ) as ProgressiveCalculationResult.Valid

    // Baris 2 menjadi 35000..37500 yang melampaui/bertukar urutan dengan Baris 3 (30000..32000), atau
    // tabrakan pada baris 2: mari cek anchor yg pasti overlap dgn baris 3: 20000->29000..31500
    val overlapCalc =
      ProgressiveSyncEngine.calculateAndPreview(
        document = doc,
        anchor1 = ProgressiveAnchor(10_000L, 19_000L),
        anchor2 = ProgressiveAnchor(20_000L, 29_000L),
        startRowOneBased = 1,
        endRowOneBased = 2,
      ) as ProgressiveCalculationResult.Valid
    assertTrue(overlapCalc.collisionCount >= 2)
    assertEquals(4, doc.cues.size) // dokumen sumber tidak pernah dimutasi
    assertTrue(calcCollision.affectedCount == 2)
  }
}
