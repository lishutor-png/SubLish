package com.example

import com.example.subtitle.model.SubtitleFormat
import com.example.subtitle.parser.LrcParser
import com.example.subtitle.parser.LrcWriter
import com.example.subtitle.parser.ParseOutcome
import com.example.subtitle.parser.SrtParser
import com.example.subtitle.parser.SrtWriter
import com.example.subtitle.parser.SubtitleCodecRegistry
import com.example.subtitle.parser.SubtitleFormatDetector
import com.example.subtitle.parser.SubtitlePreviewResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleParserTest {

  @Test
  fun `srt parser handles bom crlf multiline and special characters`() {
    val rawSrt =
      "\uFEFF1\r\n00:00:01,250 --> 00:00:04,500\r\n<i>Halo dunia!</i>\r\nBaris kedua: café & musik 🎵\r\n\r\n2\r\n00:00:05,000 --> 00:00:07,100\r\nBaris ketiga"
    val doc = SrtParser().parse(rawSrt)

    assertEquals(SubtitleFormat.SRT, doc.format)
    assertTrue(doc.hasUtf8Bom)
    assertEquals(2, doc.cues.size)
    assertEquals(1250L, doc.cues[0].startTimeMs)
    assertEquals(4500L, doc.cues[0].endTimeMs)
    assertEquals("<i>Halo dunia!</i>\nBaris kedua: café & musik 🎵", doc.cues[0].text)
    assertFalse(doc.cues[0].hasError)

    val written = SrtWriter().write(doc)
    assertTrue(written.contains("00:00:01,250 --> 00:00:04,500"))
    assertTrue(written.contains("Baris kedua: café & musik 🎵"))
  }

  @Test
  fun `srt parser reports malformed blocks without crashing`() {
    val brokenSrt =
      """
      1
      00:00:10,000 --> 00:00:05,000
      Waktu terbalik

      2
      bukan_timestamp
      Teks tanpa arrow

      3
      00:00:12,000 --> 00:00:14,000
      Baris valid
      """.trimIndent()

    val doc = SrtParser().parse(brokenSrt)
    assertEquals(3, doc.cues.size)
    assertTrue(doc.cues[0].hasError)
    assertTrue(doc.cues[1].hasError)
    assertFalse(doc.cues[2].hasError)
    assertEquals(2, doc.errorCueCount)
  }

  @Test
  fun `lrc parser supports multi timestamp centis millis and preserves unknown metadata`() {
    val rawLrc =
      """
      [ti:Lagu Nusantara]
      [ar:Musisi Indie]
      [al:Album Pertama]
      [by:SubLish]
      [offset:500]
      [re:CustomEditor]
      [custom_tag:nilai_khusus]
      [00:12.34][01:05.678]Refrain bersama
      [00:20.00]Bait kedua
      Baris tanpa timestamp
      """.trimIndent()

    val doc = LrcParser().parse(rawLrc)
    assertEquals(SubtitleFormat.LRC, doc.format)
    assertEquals(7, doc.lrcMetadata.size)
    assertTrue(doc.lrcMetadata.any { it.tag == "re" && it.value == "CustomEditor" && !it.isKnownTag })
    assertTrue(doc.lrcMetadata.any { it.tag == "offset" && it.value == "500" && it.isKnownTag })
    // 2 cues dari multi-timestamp + 1 cue bait kedua + 1 cue baris tanpa timestamp
    assertEquals(4, doc.cues.size)
    assertTrue(doc.cues.any { it.startTimeMs == 12_340L && it.text == "Refrain bersama" })
    assertTrue(doc.cues.any { it.startTimeMs == 65_678L && it.text == "Refrain bersama" })
    assertTrue(doc.cues.any { it.hasError && it.rawSource == "Baris tanpa timestamp" })

    val exported = LrcWriter().write(doc)
    assertTrue(exported.contains("[re:CustomEditor]"))
    assertTrue(exported.contains("[custom_tag:nilai_khusus]"))
    assertTrue(exported.contains("[offset:500]"))
    assertTrue(exported.contains("[01:05.678]Refrain bersama"))
    assertTrue(exported.contains("Baris tanpa timestamp"))
  }

  @Test
  fun `format detector distinguishes sub variants and supports ass while rejecting vobsub`() {
    val microDvd = "{1}{1}25.0\n{100}{200}Halo MicroDVD".toByteArray()
    val subViewer = "[INFORMATION]\n00:00:01.00,00:00:04.00\nHalo SubViewer".toByteArray()
    val vobSubBinary = byteArrayOf(0x00, 0x00, 0x01, 0xBA.toByte(), 0x44, 0x00)
    val vobSubIdx = "# VobSub index file, v7\nid: en, index: 0".toByteArray()
    val assText =
      "[Script Info]\nScriptType: v4.00+\n[V4+ Styles]\n[Events]\nFormat: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\nDialogue: 0,0:00:01.00,0:00:03.00,Default,,0,0,0,,{\\pos(320,240)}Halo ASS"
        .toByteArray()

    assertEquals(
      SubtitleFormat.MICRODVD_SUB,
      SubtitleFormatDetector.detect("film.sub", microDvd).format,
    )
    assertEquals(
      SubtitleFormat.SUBVIEWER_SUB,
      SubtitleFormatDetector.detect("film.sub", subViewer).format,
    )
    assertTrue(SubtitleFormatDetector.detect("vob.sub", vobSubBinary).isBinaryOrCorrupted)
    assertTrue(
      SubtitleCodecRegistry.parseWithDetection("vob.sub", vobSubBinary) is ParseOutcome.UnsupportedFormat
    )
    assertTrue(
      SubtitleCodecRegistry.parseWithDetection("vob.idx", vobSubIdx) is ParseOutcome.UnsupportedFormat
    )
    val assOutcome = SubtitleCodecRegistry.parseWithDetection("anime.ass", assText)
    assertTrue(assOutcome is ParseOutcome.Success)
    assertEquals(SubtitleFormat.ASS, (assOutcome as ParseOutcome.Success).document.format)
    assertTrue(
      SubtitleCodecRegistry.parseWithDetection("empty.srt", ByteArray(0)) is ParseOutcome.Failure
    )
  }

  @Test
  fun `preview resolver returns active cue for srt and lrc at playback position`() {
    val srtDoc =
      SrtParser().parse(
        "1\n00:00:02,000 --> 00:00:05,000\nHalo SRT\n\n2\n00:00:06,000 --> 00:00:09,000\nKedua"
      )
    val activeSrt = SubtitlePreviewResolver.resolveActiveCues(SubtitleFormat.SRT, srtDoc.cues, 3_500L)
    assertEquals(1, activeSrt.size)
    assertEquals("Halo SRT", activeSrt.first().text)
    assertTrue(
      SubtitlePreviewResolver.resolveActiveCues(SubtitleFormat.SRT, srtDoc.cues, 5_500L).isEmpty()
    )

    val lrcDoc = LrcParser().parse("[00:02.00]Baris 1\n[00:06.00]Baris 2")
    val activeLrc = SubtitlePreviewResolver.resolveActiveCues(SubtitleFormat.LRC, lrcDoc.cues, 4_000L)
    assertEquals(1, activeLrc.size)
    assertEquals("Baris 1", activeLrc.first().text)
  }
}
