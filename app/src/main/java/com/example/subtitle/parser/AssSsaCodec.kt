package com.example.subtitle.parser

import com.example.subtitle.model.AssDialogueMeta
import com.example.subtitle.model.AssDocumentMeta
import com.example.subtitle.model.SubtitleCue
import com.example.subtitle.model.SubtitleDocument
import com.example.subtitle.model.SubtitleFormat

/**
 * Parser dan Writer modular untuk format Advanced SubStation Alpha (.ass) dan SubStation Alpha (.ssa).
 * Mempertahankan [Script Info], [V4+ Styles] / [V4 Styles], [Fonts], [Graphics], tag override {\...},
 * posisi teks, warna, efek, Margin, Layer/Marked, serta baris Comment: tanpa mereduksi menjadi teks polos.
 */
class AssSsaParser(
  override val format: SubtitleFormat = SubtitleFormat.ASS,
) : SubtitleParser {

  companion object {
    private val DEFAULT_ASS_COLUMNS =
      listOf("Layer", "Start", "End", "Style", "Name", "MarginL", "MarginR", "MarginV", "Effect", "Text")
    private val DEFAULT_SSA_COLUMNS =
      listOf("Marked", "Start", "End", "Style", "Name", "MarginL", "MarginR", "MarginV", "Effect", "Text")
  }

  override fun parse(rawContent: String): SubtitleDocument {
    val hasBom = rawContent.startsWith("\uFEFF")
    val normalized =
      rawContent
        .removePrefix("\uFEFF")
        .replace("\r\n", "\n")
        .replace("\r", "\n")

    val lines = normalized.split("\n")
    val sectionOrder = mutableListOf<String>()
    val rawSections = linkedMapOf<String, MutableList<String>>()
    val eventsLines = mutableListOf<String>()

    var currentSection: String? = null
    for (line in lines) {
      val trimmed = line.trim()
      if (trimmed.startsWith("[") && trimmed.endsWith("]") && trimmed.length >= 3) {
        currentSection = trimmed
        if (!sectionOrder.contains(trimmed)) {
          sectionOrder.add(trimmed)
        }
        rawSections.getOrPut(trimmed) { mutableListOf() }
      } else {
        if (currentSection == null) {
          val preambleKey = "__PREAMBLE__"
          if (!sectionOrder.contains(preambleKey)) {
            sectionOrder.add(preambleKey)
          }
          rawSections.getOrPut(preambleKey) { mutableListOf() }.add(line)
        } else if (currentSection.equals("[Events]", ignoreCase = true)) {
          eventsLines.add(line)
        } else {
          rawSections.getOrPut(currentSection) { mutableListOf() }.add(line)
        }
      }
    }

    val detectedIsAss =
      when {
        format == SubtitleFormat.SSA &&
          sectionOrder.none { it.equals("[V4+ Styles]", ignoreCase = true) } -> false
        sectionOrder.any { it.equals("[V4+ Styles]", ignoreCase = true) } -> true
        sectionOrder.any { it.equals("[V4 Styles]", ignoreCase = true) } -> false
        else -> format == SubtitleFormat.ASS
      }

    var formatColumns =
      if (detectedIsAss) DEFAULT_ASS_COLUMNS else DEFAULT_SSA_COLUMNS
    val eventComments = mutableListOf<String>()
    val cues = mutableListOf<SubtitleCue>()
    val warnings = mutableListOf<String>()

    var cueCounter = 0
    eventsLines.forEachIndexed { idx, rawLine ->
      val trimmed = rawLine.trim()
      if (trimmed.isEmpty()) return@forEachIndexed

      when {
        trimmed.startsWith("Format:", ignoreCase = true) -> {
          val colsRaw = trimmed.substringAfter(":").trim()
          val parsedCols = colsRaw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
          if (parsedCols.isNotEmpty()) {
            formatColumns = parsedCols
          }
        }
        trimmed.startsWith("Comment:", ignoreCase = true) || trimmed.startsWith(";") -> {
          eventComments.add(rawLine)
        }
        trimmed.startsWith("Dialogue:", ignoreCase = true) -> {
          cueCounter++
          val payload = rawLine.substringAfter(":").trimStart()
          val values = payload.split(",", limit = formatColumns.size)
          val colMap = linkedMapOf<String, String>()
          formatColumns.forEachIndexed { colIdx, colName ->
            colMap[colName.lowercase()] = values.getOrNull(colIdx)?.trim() ?: ""
          }

          val startRaw = colMap["start"].orEmpty()
          val endRaw = colMap["end"].orEmpty()
          val startMs = TimestampFormatter.parseAssTimestampMs(startRaw)
          val endMs = TimestampFormatter.parseAssTimestampMs(endRaw)
          // Pertahankan nilai Text secara persis (tidak melakukan trim agar spasi/tag tetap utuh)
          val textColIndex =
            formatColumns.indexOfFirst { it.equals("Text", ignoreCase = true) }
              .takeIf { it >= 0 } ?: (formatColumns.size - 1)
          val rawText = values.getOrElse(textColIndex) { "" }

          val errorMsg =
            when {
              values.size < 4 -> "Struktur kolom Dialogue ASS/SSA tidak lengkap."
              startMs == null || endMs == null ->
                "Timestamp ASS/SSA tidak valid ($startRaw -> $endRaw)."
              endMs < startMs -> "Waktu selesai lebih kecil dari waktu mulai."
              rawText.isBlank() -> "Teks subtitle kosong."
              else -> null
            }

          if (errorMsg != null) {
            warnings.add("Baris #$cueCounter: $errorMsg")
          }

          val layerOrMarked =
            colMap["layer"] ?: colMap["marked"] ?: if (detectedIsAss) "0" else "Marked=0"
          val knownKeys =
            setOf("layer", "marked", "start", "end", "style", "name", "actor", "marginl", "marginr", "marginv", "effect", "text")
          val extra = colMap.filterKeys { !knownKeys.contains(it) }

          cues.add(
            SubtitleCue(
              id = "ass_${idx}_$cueCounter",
              originalIndex = cueCounter,
              startTimeMs = startMs ?: 0L,
              endTimeMs = endMs ?: (startMs ?: 0L),
              text = rawText,
              rawSource = rawLine,
              hasError = errorMsg != null,
              errorMessage = errorMsg,
              assMeta =
                AssDialogueMeta(
                  eventKind = "Dialogue",
                  layerOrMarked = layerOrMarked,
                  style = colMap["style"].orEmpty().ifBlank { "Default" },
                  name = colMap["name"] ?: colMap["actor"].orEmpty(),
                  marginL = colMap["marginl"].orEmpty().ifBlank { "0" },
                  marginR = colMap["marginr"].orEmpty().ifBlank { "0" },
                  marginV = colMap["marginv"].orEmpty().ifBlank { "0" },
                  effect = colMap["effect"].orEmpty(),
                  extraFields = extra,
                ),
            )
          )
        }
        else -> {
          // Pertahankan baris lain (mis. Picture:, Sound:, Movie:) dalam eventComments agar tidak hilang
          eventComments.add(rawLine)
        }
      }
    }

    val resolvedFormat =
      if (format == SubtitleFormat.SSA || (!detectedIsAss && format != SubtitleFormat.ASS)) {
        SubtitleFormat.SSA
      } else {
        SubtitleFormat.ASS
      }

    if (sectionOrder.none { it.equals("[Script Info]", ignoreCase = true) }) {
      warnings.add("Bagian [Script Info] tidak ditemukan; metadata standar akan ditambahkan saat ekspor.")
    }

    val assDocMeta =
      AssDocumentMeta(
        sectionOrder = sectionOrder,
        rawSections = rawSections.mapValues { it.value.toList() },
        eventsFormatColumns = formatColumns,
        eventsComments = eventComments,
      )

    return SubtitleDocument(
      format = resolvedFormat,
      cues = cues,
      warnings = warnings,
      hasUtf8Bom = hasBom,
      assMeta = assDocMeta,
    )
  }
}

class AssSsaWriter(
  override val format: SubtitleFormat = SubtitleFormat.ASS,
) : SubtitleWriter {

  override fun write(document: SubtitleDocument): String {
    val meta = document.assMeta
    val isSsa = document.format == SubtitleFormat.SSA || format == SubtitleFormat.SSA
    val sb = StringBuilder()

    val defaultColumns =
      if (isSsa) {
        listOf("Marked", "Start", "End", "Style", "Name", "MarginL", "MarginR", "MarginV", "Effect", "Text")
      } else {
        listOf("Layer", "Start", "End", "Style", "Name", "MarginL", "MarginR", "MarginV", "Effect", "Text")
      }
    val columns = meta?.eventsFormatColumns?.takeIf { it.isNotEmpty() } ?: defaultColumns

    if (meta != null && meta.sectionOrder.isNotEmpty()) {
      var eventsWritten = false
      meta.sectionOrder.forEach { sectionName ->
        if (sectionName == "__PREAMBLE__") {
          meta.rawSections[sectionName]?.forEach { line -> sb.append(line).append('\n') }
        } else if (sectionName.equals("[Events]", ignoreCase = true)) {
          eventsWritten = true
          appendEventsSection(sb, columns, meta.eventsComments, document.cues, isSsa)
        } else {
          sb.append(sectionName).append('\n')
          meta.rawSections[sectionName]?.forEach { line -> sb.append(line).append('\n') }
          if (meta.rawSections[sectionName]?.lastOrNull()?.isNotBlank() == true) {
            sb.append('\n')
          }
        }
      }
      if (!eventsWritten) {
        appendEventsSection(sb, columns, meta.eventsComments, document.cues, isSsa)
      }
    } else {
      // Fallback minimal jika dokumen dibuat dari awal tanpa header ASS/SSA
      sb.append("[Script Info]\n")
      sb.append("ScriptType: ").append(if (isSsa) "v4.00" else "v4.00+").append('\n')
      sb.append("WrapStyle: 0\n\n")
      if (isSsa) {
        sb.append("[V4 Styles]\n")
        sb.append("Format: Name, Fontname, Fontsize, PrimaryColour, SecondaryColour, TertiaryColour, BackColour, Bold, Italic, BorderStyle, Outline, Shadow, Alignment, MarginL, MarginR, MarginV, AlphaLevel, Encoding\n")
        sb.append("Style: Default,Arial,20,16777215,65535,65535,0,0,0,1,2,2,2,10,10,10,0,1\n\n")
      } else {
        sb.append("[V4+ Styles]\n")
        sb.append("Format: Name, Fontname, Fontsize, PrimaryColour, SecondaryColour, OutlineColour, BackColour, Bold, Italic, Underline, StrikeOut, ScaleX, ScaleY, Spacing, Angle, BorderStyle, Outline, Shadow, Alignment, MarginL, MarginR, MarginV, Encoding\n")
        sb.append("Style: Default,Arial,20,&H00FFFFFF,&H000000FF,&H00000000,&H00000000,0,0,0,0,100,100,0,0,1,2,2,2,10,10,10,1\n\n")
      }
      appendEventsSection(sb, columns, emptyList(), document.cues, isSsa)
    }

    return sb.toString()
  }

  private fun appendEventsSection(
    sb: StringBuilder,
    columns: List<String>,
    comments: List<String>,
    cues: List<SubtitleCue>,
    isSsa: Boolean,
  ) {
    sb.append("[Events]\n")
    sb.append("Format: ").append(columns.joinToString(", ")).append('\n')
    comments.forEach { commentLine ->
      sb.append(commentLine).append('\n')
    }
    cues.forEach { cue ->
      if (
        cue.hasError &&
          !cue.rawSource.isNullOrBlank() &&
          cue.startTimeMs == 0L &&
          (cue.endTimeMs ?: 0L) == 0L
      ) {
        sb.append(cue.rawSource.trimEnd()).append('\n')
      } else {
        val m = cue.assMeta
        val startStr = TimestampFormatter.formatAssTimestamp(cue.startTimeMs)
        val endStr = TimestampFormatter.formatAssTimestamp(cue.endTimeMs ?: (cue.startTimeMs + 2000L))
        val renderedCols =
          columns.map { col ->
            when (col.lowercase()) {
              "layer" -> m?.layerOrMarked ?: "0"
              "marked" -> m?.layerOrMarked ?: if (isSsa) "Marked=0" else "0"
              "start" -> startStr
              "end" -> endStr
              "style" -> m?.style ?: "Default"
              "name", "actor" -> m?.name ?: ""
              "marginl" -> m?.marginL ?: "0"
              "marginr" -> m?.marginR ?: "0"
              "marginv" -> m?.marginV ?: "0"
              "effect" -> m?.effect ?: ""
              "text" -> cue.text
              else -> m?.extraFields?.get(col.lowercase()).orEmpty()
            }
          }
        sb.append(m?.eventKind ?: "Dialogue").append(": ").append(renderedCols.joinToString(",")).append('\n')
      }
    }
  }
}
