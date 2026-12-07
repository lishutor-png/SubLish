package com.example

import com.example.subtitle.editor.ProgressiveAnchor
import com.example.subtitle.editor.ProgressiveSyncEngine
import com.example.subtitle.editor.RepairIssueType
import com.example.subtitle.editor.SubtitleAutoRepairEngine
import com.example.subtitle.editor.SubtitleOperations
import com.example.subtitle.model.SubtitleCue
import com.example.subtitle.model.SubtitleDocument
import com.example.subtitle.model.SubtitleFormat
import com.example.subtitle.parser.AssSsaParser
import com.example.subtitle.parser.AssSsaWriter
import com.example.subtitle.parser.MicroDvdParser
import com.example.subtitle.parser.MicroDvdWriter
import com.example.subtitle.parser.ParseOutcome
import com.example.subtitle.parser.SrtParser
import com.example.subtitle.parser.SrtWriter
import com.example.subtitle.parser.SubViewerParser
import com.example.subtitle.parser.SubViewerWriter
import com.example.subtitle.parser.SubtitleCodecRegistry
import com.example.subtitle.parser.SubtitleEncodingHelper
import com.example.subtitle.parser.SubtitleFormatDetector
import com.example.subtitle.parser.SubtitlePreviewResolver
import com.example.subtitle.parser.VttParser
import com.example.subtitle.parser.VttWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase4AutoRepairAndFormatsTest {

  @Test
  fun `auto repair engine detects all 10 issue categories without altering dialogue meaning`() {
    val brokenCues =
      listOf(
        // #1: timestamp terbalik
        SubtitleCue(
          id = "c1",
          originalIndex = 5,
          startTimeMs = 5_000L,
          endTimeMs = 3_000L,
          text = "Dialog pertama",
          hasError = true,
          errorMessage = "Waktu selesai lebih kecil dari waktu mulai.",
        ),
        // #2: timestamp negatif & tidak berurutan
        SubtitleCue(
          id = "c2",
          originalIndex = 2,
          startTimeMs = -500L,
          endTimeMs = 1_000L,
          text = "Dialog negatif",
        ),
        // #3: baris kosong
        SubtitleCue(
          id = "c3",
          originalIndex = 3,
          startTimeMs = 2_000L,
          endTimeMs = 3_500L,
          text = "   ",
        ),
        // #4: durasi terlalu pendek (200 ms) & overlap dengan #5
        SubtitleCue(
          id = "c4",
          originalIndex = 4,
          startTimeMs = 4_000L,
          endTimeMs = 4_200L,
          text = "Singkat sekali",
        ),
        // #5: duplikat awal (#4 start beda, buat duplikat identik di #6) + durasi > 10s
        SubtitleCue(
          id = "c5",
          originalIndex = 9,
          startTimeMs = 4_100L,
          endTimeMs = 18_000L,
          text = "CafÃ© rusak\u0007",
        ),
        // #6: duplikat identik dengan #5
        SubtitleCue(
          id = "c6",
          originalIndex = 10,
          startTimeMs = 4_100L,
          endTimeMs = 18_000L,
          text = "CafÃ© rusak\u0007",
        ),
        // #7: di luar durasi media (media = 20_000 ms)
        SubtitleCue(
          id = "c7",
          originalIndex = 11,
          startTimeMs = 22_000L,
          endTimeMs = 25_000L,
          text = "Setelah film selesai",
        ),
      )

    val doc = SubtitleDocument(format = SubtitleFormat.SRT, cues = brokenCues)
    val report = SubtitleAutoRepairEngine.inspect(doc, mediaDurationMs = 20_000L)

    val types = report.issues.map { it.type }.toSet()
    assertTrue(types.contains(RepairIssueType.INVALID_TIMESTAMP))
    assertTrue(types.contains(RepairIssueType.NEGATIVE_TIMESTAMP))
    assertTrue(types.contains(RepairIssueType.OUT_OF_ORDER))
    assertTrue(types.contains(RepairIssueType.EMPTY_TEXT))
    assertTrue(types.contains(RepairIssueType.DUPLICATE_CUE))
    assertTrue(types.contains(RepairIssueType.DURATION_TOO_SHORT))
    assertTrue(types.contains(RepairIssueType.DURATION_TOO_LONG))
    assertTrue(types.contains(RepairIssueType.OVERLAPPING_CUES))
    assertTrue(types.contains(RepairIssueType.OUT_OF_MEDIA_DURATION))
    assertTrue(types.contains(RepairIssueType.ENCODING_ISSUE))
    assertTrue(types.contains(RepairIssueType.SRT_SEQUENCE_INCONSISTENT))

    // Pratinjau TIDAK mengubah dokumen asli
    val preview =
      SubtitleAutoRepairEngine.previewRepair(
        document = doc,
        selectedIssueIds = report.autoFixableIssueIds,
        mediaDurationMs = 20_000L,
      )
    assertEquals(7, doc.cues.size)
    assertEquals("CafÃ© rusak\u0007", doc.cues[4].text)

    // Dokumen hasil perbaikan harus bersih, duplikat & kosong hilang, urutan benar, encoding pulih,
    // dan tidak melewati durasi media 20_000 ms
    val repaired = preview.repairedDocument
    assertEquals(5, repaired.cues.size)
    assertTrue(repaired.cues.none { it.text.isBlank() })
    assertTrue(repaired.cues.all { it.startTimeMs >= 0L && (it.endTimeMs ?: 0L) <= 20_000L })
    assertTrue(repaired.cues.any { it.text == "Café rusak" })
    assertFalse(preview.beforeAfterRows.isEmpty())

    // Penomoran SRT konsisten 1..N
    assertEquals((1..repaired.cues.size).toList(), repaired.cues.map { it.originalIndex })
    // Status pasca-perbaikan jauh lebih bersih (tidak ada invalid/negative/out-of-order/empty/duplicate/encoding/seq)
    val remainingTypes = preview.postRepairReport.issues.map { it.type }.toSet()
    assertFalse(remainingTypes.contains(RepairIssueType.INVALID_TIMESTAMP))
    assertFalse(remainingTypes.contains(RepairIssueType.NEGATIVE_TIMESTAMP))
    assertFalse(remainingTypes.contains(RepairIssueType.OUT_OF_ORDER))
    assertFalse(remainingTypes.contains(RepairIssueType.EMPTY_TEXT))
    assertFalse(remainingTypes.contains(RepairIssueType.DUPLICATE_CUE))
    assertFalse(remainingTypes.contains(RepairIssueType.ENCODING_ISSUE))
    assertFalse(remainingTypes.contains(RepairIssueType.SRT_SEQUENCE_INCONSISTENT))
  }

  @Test
  fun `auto repair allows selective single fix without applying unselected fixes`() {
    val srt =
      """
      10
      00:00:05,000 --> 00:00:08,000
      Dialog dua

      20
      00:00:01,000 --> 00:00:03,000
      
      """.trimIndent()
    val doc = SrtParser().parse(srt)
    val report = SubtitleAutoRepairEngine.inspect(doc)
    assertTrue(report.issues.any { it.type == RepairIssueType.EMPTY_TEXT })
    assertTrue(report.issues.any { it.type == RepairIssueType.SRT_SEQUENCE_INCONSISTENT })

    // Pilih hanya SRT_SEQUENCE_INCONSISTENT, biarkan EMPTY_TEXT & OUT_OF_ORDER tidak dipilih
    val repaired =
      SubtitleAutoRepairEngine.applyRepair(
        document = doc,
        selectedIssueIds = setOf(RepairIssueType.SRT_SEQUENCE_INCONSISTENT.name),
      )
    assertEquals(2, repaired.cues.size)
    assertEquals(listOf(1, 2), repaired.cues.map { it.originalIndex })
    // Urutan masih 5 detik lalu 1 detik karena OUT_OF_ORDER tidak dipilih
    assertEquals(5_000L, repaired.cues[0].startTimeMs)
    assertEquals(1_000L, repaired.cues[1].startTimeMs)
  }

  @Test
  fun `webvtt parser and writer preserve header metadata style region note settings and multiline`() {
    val rawVtt =
      """
      WEBVTT - Babak Pembuka
      Kind: captions
      Language: id

      STYLE
      ::cue {
        color: cyan;
      }

      NOTE Catatan internal editor

      REGION
      id:bawah width:80% lines:2

      intro-1
      00:01.250 --> 00:04.500 align:start line:88%
      Baris satu WebVTT
      Baris dua multiline

      00:00:05.000 --> 00:00:08.120 position:50%
      Baris kedua
      """.trimIndent()

    val outcome = SubtitleCodecRegistry.parseWithDetection("video.vtt", rawVtt.toByteArray())
    assertTrue(outcome is ParseOutcome.Success)
    val doc = (outcome as ParseOutcome.Success).document
    assertEquals(SubtitleFormat.VTT, doc.format)
    assertEquals(2, doc.cues.size)
    assertEquals("WEBVTT - Babak Pembuka", doc.vttHeaderLine)
    assertEquals(listOf("Kind: captions", "Language: id"), doc.vttHeaderMetadataLines)
    assertEquals(3, doc.vttExtraBlocks.size)
    assertEquals("intro-1", doc.cues[0].vttIdentifier)
    assertEquals("align:start line:88%", doc.cues[0].vttSettings)
    assertEquals(1_250L, doc.cues[0].startTimeMs)
    assertEquals(4_500L, doc.cues[0].endTimeMs)
    assertEquals("Baris satu WebVTT\nBaris dua multiline", doc.cues[0].text)

    // Geser Global +1000 ms dan tulis ulang -> seluruh header, style, note, cue settings tetap utuh!
    val shifted = SubtitleOperations.applyGlobalShift(doc, 1_000L)
    val written = VttWriter().write(shifted)
    assertTrue(written.startsWith("WEBVTT - Babak Pembuka"))
    assertTrue(written.contains("Kind: captions"))
    assertTrue(written.contains("color: cyan;"))
    assertTrue(written.contains("NOTE Catatan internal editor"))
    assertTrue(written.contains("intro-1\n00:00:02.250 --> 00:00:05.500 align:start line:88%"))
    assertTrue(written.contains("00:00:06.000 --> 00:00:09.120 position:50%"))

    // Uji deteksi file VTT rusak timestamp (tetap tidak crash)
    val malformedVtt = "WEBVTT\n\n00:99:00.000 --> 00:00:02.000\nRusak"
    val malformedDoc = VttParser().parse(malformedVtt)
    assertEquals(1, malformedDoc.cues.size)
    assertTrue(malformedDoc.cues[0].hasError)
  }

  @Test
  fun `ass and ssa parsers preserve styles script info overrides comments and never flatten text`() {
    val rawAss =
      """
      [Script Info]
      Title: Episode 01
      ScriptType: v4.00+
      PlayResX: 1280
      PlayResY: 720

      [V4+ Styles]
      Format: Name, Fontname, Fontsize, PrimaryColour, SecondaryColour, OutlineColour, BackColour, Bold, Italic, Underline, StrikeOut, ScaleX, ScaleY, Spacing, Angle, BorderStyle, Outline, Shadow, Alignment, MarginL, MarginR, MarginV, Encoding
      Style: Tanda,Roboto,36,&H0000FFFF,&H000000FF,&H00000000,&H64000000,-1,0,0,0,100,100,0,0,1,2,0,8,20,20,30,1

      [Events]
      Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
      Comment: 0,0:00:00.00,0:00:01.00,Default,,0,0,0,,Jangan hapus komentar ini
      Dialogue: 2,0:00:01.50,0:00:04.25,Tanda,Rani,10,15,25,Banner;10,{\pos(640,120)\c&H00E5FF&}Judul Lokasi\NBaris Kedua
      """.trimIndent()

    val assOutcome = SubtitleCodecRegistry.parseWithDetection("episode.ass", rawAss.toByteArray())
    assertTrue(assOutcome is ParseOutcome.Success)
    val assDoc = (assOutcome as ParseOutcome.Success).document
    assertEquals(SubtitleFormat.ASS, assDoc.format)
    assertEquals(1, assDoc.cues.size)
    val cue = assDoc.cues.first()
    assertEquals("Tanda", cue.assMeta?.style)
    assertEquals("2", cue.assMeta?.layerOrMarked)
    assertEquals("Banner;10", cue.assMeta?.effect)
    assertEquals("{\\pos(640,120)\\c&H00E5FF&}Judul Lokasi\\NBaris Kedua", cue.text)

    // Preview overlay di layar video menampilkan teks bersih, namun cue.text asli tetap menyimpan tag ASS!
    val overlayText = SubtitlePreviewResolver.formatTextForOverlay(SubtitleFormat.ASS, cue.text)
    assertEquals("Judul Lokasi\nBaris Kedua", overlayText)
    assertTrue(cue.text.contains("{\\pos(640,120)\\c&H00E5FF&}"))

    val exportedAss = AssSsaWriter(SubtitleFormat.ASS).write(assDoc)
    assertTrue(exportedAss.contains("PlayResX: 1280"))
    assertTrue(exportedAss.contains("Style: Tanda,Roboto,36"))
    assertTrue(exportedAss.contains("Comment: 0,0:00:00.00,0:00:01.00,Default,,0,0,0,,Jangan hapus komentar ini"))
    assertTrue(exportedAss.contains("Dialogue: 2,0:00:01.50,0:00:04.25,Tanda,Rani,10,15,25,Banner;10,{\\pos(640,120)\\c&H00E5FF&}Judul Lokasi\\NBaris Kedua"))

    // Uji SSA (.ssa) dengan [V4 Styles] dan Marked=0
    val rawSsa =
      """
      [Script Info]
      Title: Klasik
      ScriptType: v4.00

      [V4 Styles]
      Format: Name, Fontname, Fontsize, PrimaryColour, SecondaryColour, TertiaryColour, BackColour, Bold, Italic, BorderStyle, Outline, Shadow, Alignment, MarginL, MarginR, MarginV, AlphaLevel, Encoding
      Style: Default,Arial,20,16777215,65535,65535,0,0,0,1,2,2,2,10,10,10,0,1

      [Events]
      Format: Marked, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
      Dialogue: Marked=0,0:00:02.00,0:00:05.00,Default,Budi,0,0,0,,{\i1}Halo SSA{\i0}
      """.trimIndent()
    val ssaOutcome = SubtitleCodecRegistry.parseWithDetection("klasik.ssa", rawSsa.toByteArray())
    assertTrue(ssaOutcome is ParseOutcome.Success)
    val ssaDoc = (ssaOutcome as ParseOutcome.Success).document
    assertEquals(SubtitleFormat.SSA, ssaDoc.format)
    val exportedSsa = AssSsaWriter(SubtitleFormat.SSA).write(ssaDoc)
    assertTrue(exportedSsa.contains("[V4 Styles]"))
    assertTrue(exportedSsa.contains("Dialogue: Marked=0,0:00:02.00,0:00:05.00,Default,Budi,0,0,0,,{\\i1}Halo SSA{\\i0}"))

    // Uji ASS rusak tanpa timestamp valid
    val brokenAss = AssSsaParser(SubtitleFormat.ASS).parse("[Events]\nDialogue: 0,xx,yy,Default,,0,0,0,,Teks")
    assertTrue(brokenAss.cues.first().hasError)
  }

  @Test
  fun `microdvd requires explicit or user fps without guessing and converts frames accurately`() {
    val noFpsMicroDvd = "{25}{75}Baris 1|Baris 2\n{100}{150}Baris 3".toByteArray()

    // Tanpa FPS di file dan tanpa input pengguna -> HARUS meminta FPS (tidak boleh menebak!)
    val outcomeNoFps = SubtitleCodecRegistry.parseWithDetection("movie.sub", noFpsMicroDvd)
    assertTrue(outcomeNoFps is ParseOutcome.RequiresMicroDvdFps)
    val partial = (outcomeNoFps as ParseOutcome.RequiresMicroDvdFps).partialDocument
    assertNull(partial.microDvdFps)
    assertTrue(SubtitleAutoRepairEngine.computeExportLossWarnings(partial).isNotEmpty())

    // Setelah pengguna menentukan 25.0 FPS -> frame 25..75 = 1000ms..3000ms
    val withUserFps =
      SubtitleCodecRegistry.parseWithDetection(
        fileName = "movie.sub",
        bytes = noFpsMicroDvd,
        microDvdFps = 25.0,
      )
    assertTrue(withUserFps is ParseOutcome.Success)
    val doc25 = (withUserFps as ParseOutcome.Success).document
    assertEquals(25.0, doc25.microDvdFps!!, 0.001)
    assertEquals(1_000L, doc25.cues[0].startTimeMs)
    assertEquals(3_000L, doc25.cues[0].endTimeMs)
    assertEquals("Baris 1\nBaris 2", doc25.cues[0].text)

    // Jika file memiliki baris FPS eksplisit ({1}{1}23.976), parser membacanya otomatis
    val explicitFpsSub = "{1}{1}23.976\n{24}{72}Halo NTSC".toByteArray()
    val outcomeExplicit = SubtitleCodecRegistry.parseWithDetection("ntsc.sub", explicitFpsSub)
    assertTrue(outcomeExplicit is ParseOutcome.Success)
    val docNtsc = (outcomeExplicit as ParseOutcome.Success).document
    assertEquals(23.976, docNtsc.microDvdFps!!, 0.001)
    assertTrue(docNtsc.microDvdFpsFromFile)

    // Uji tulis ulang setelah geser +1000 ms pada 25 FPS -> frame 25..75 naik menjadi {50}{100}
    val shifted25 = SubtitleOperations.applyGlobalShift(doc25, 1_000L)
    val exportedMicro = MicroDvdWriter().write(shifted25)
    assertTrue(exportedMicro.contains("{50}{100}Baris 1|Baris 2"))

    // Uji MicroDVD rusak
    val brokenMicro = MicroDvdParser(25.0).parse("{100}{50}Frame terbalik\nBaris tanpa kurung")
    assertEquals(2, brokenMicro.cues.size)
    assertTrue(brokenMicro.cues.all { it.hasError })
  }

  @Test
  fun `subviewer format preserves metadata br tags and detects sub conflicts cleanly`() {
    val rawSubViewer =
      """
      [INFORMATION]
      [TITLE]Film Dokumenter
      [AUTHOR]Tim SubLish
      [END INFORMATION]
      [SUBTITLE]
      [COLF]&HFFFFFF,[STYLE]bd
      00:00:01.50,00:00:04.00
      Halo dunia[br]Dua baris

      00:00:05.00,00:00:07.25
      Selesai
      """.trimIndent()

    val outcome = SubtitleCodecRegistry.parseWithDetection("dokumenter.sub", rawSubViewer.toByteArray())
    assertTrue(outcome is ParseOutcome.Success)
    val doc = (outcome as ParseOutcome.Success).document
    assertEquals(SubtitleFormat.SUBVIEWER_SUB, doc.format)
    assertEquals(2, doc.cues.size)
    assertEquals(1_500L, doc.cues[0].startTimeMs)
    assertEquals(4_000L, doc.cues[0].endTimeMs)
    assertEquals("Halo dunia\nDua baris", doc.cues[0].text)

    val exported = SubViewerWriter().write(doc)
    assertTrue(exported.contains("[TITLE]Film Dokumenter"))
    assertTrue(exported.contains("[COLF]&HFFFFFF,[STYLE]bd"))
    assertTrue(exported.contains("00:00:01.50,00:00:04.00\nHalo dunia[br]Dua baris"))

    // File .sub tanpa struktur jelas -> ambigu, minta konfirmasi (tidak memaksa parser salah)
    val ambiguousSub = "Teks acak tanpa timestamp\nBaris kedua".toByteArray()
    val ambigOutcome = SubtitleCodecRegistry.parseWithDetection("aneh.sub", ambiguousSub)
    assertTrue(ambigOutcome is ParseOutcome.RequiresFormatConfirmation)

    // Konflik ekstensi (.srt berisi WEBVTT) -> minta konfirmasi, lalu berhasil jika confirmedFormat = VTT
    val disguisedVtt = "WEBVTT\n\n00:00:01.000 --> 00:00:03.000\nMenyamar".toByteArray()
    val conflictOutcome = SubtitleCodecRegistry.parseWithDetection("salah_ekstensi.srt", disguisedVtt)
    assertTrue(conflictOutcome is ParseOutcome.RequiresFormatConfirmation)
    val confirmedOutcome =
      SubtitleCodecRegistry.parseWithDetection(
        fileName = "salah_ekstensi.srt",
        bytes = disguisedVtt,
        confirmedFormat = SubtitleFormat.VTT,
      )
    assertTrue(confirmedOutcome is ParseOutcome.Success)
    assertEquals(SubtitleFormat.VTT, (confirmedOutcome as ParseOutcome.Success).document.format)
  }

  @Test
  fun `encoding helper decodes utf8 bom utf16 cp1252 and repairs mojibake`() {
    val cp1252Srt =
      "1\n00:00:01,000 --> 00:00:03,000\nCaf\u00E9 Nusantara\n".toByteArray(charset("windows-1252"))
    val decodedCp = SubtitleEncodingHelper.decodeBytes(cp1252Srt)
    assertTrue(decodedCp.hasEncodingIssue)
    assertTrue(decodedCp.detectedEncoding.contains("1252"))

    val utf16Bytes =
      byteArrayOf(0xFF.toByte(), 0xFE.toByte()) +
        "1\n00:00:01,000 --> 00:00:03,000\nHalo UTF16\n".toByteArray(Charsets.UTF_16LE)
    val utf16Outcome = SubtitleCodecRegistry.parseWithDetection("unicode.srt", utf16Bytes)
    assertTrue(utf16Outcome is ParseOutcome.Success)
    val utf16Doc = (utf16Outcome as ParseOutcome.Success).document
    assertEquals("UTF-16LE", utf16Doc.originalEncoding)
    assertEquals("Halo UTF16", utf16Doc.cues.first().text)
    assertTrue(SubtitleAutoRepairEngine.computeExportLossWarnings(utf16Doc).isNotEmpty())

    val (repairedText, count) = SubtitleEncodingHelper.repairTextEncoding("Donâ€™t stop\u0007\uFFFD")
    assertTrue(count >= 2)
    assertEquals("Don’t stop", repairedText)
  }

  @Test
  fun `progressive sync and range sync preserve formatting for vtt and ass`() {
    val assOutcome =
      SubtitleCodecRegistry.parseWithDetection(
        "sync.ass",
        (
          "[Script Info]\nScriptType: v4.00+\n[Events]\n" +
            "Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\n" +
            "Dialogue: 0,0:00:10.00,0:00:12.00,Default,,0,0,0,,{\\b1}Satu{\\b0}\n" +
            "Dialogue: 0,0:00:20.00,0:00:22.00,Default,,0,0,0,,Dua"
        ).toByteArray(),
      )
    val assDoc = (assOutcome as ParseOutcome.Success).document
    val synced =
      ProgressiveSyncEngine.applyProgressiveTransform(
          document = assDoc,
          anchor1 = ProgressiveAnchor(sourceTimeMs = 10_000L, targetTimeMs = 11_000L),
          anchor2 = ProgressiveAnchor(sourceTimeMs = 20_000L, targetTimeMs = 22_000L),
          startRowOneBased = 1,
          endRowOneBased = 2,
        )
        .getOrThrow()

    assertEquals(11_000L, synced.cues[0].startTimeMs)
    assertEquals(22_000L, synced.cues[1].startTimeMs)
    assertEquals("{\\b1}Satu{\\b0}", synced.cues[0].text)
  }
}
