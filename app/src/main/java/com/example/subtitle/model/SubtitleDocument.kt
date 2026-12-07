package com.example.subtitle.model

/**
 * Metadata khusus per-baris ASS/SSA agar Style, Layer, Margin, Effect, dan tag override
 * tidak pernah hilang ketika teks atau timing diedit.
 */
data class AssDialogueMeta(
  val eventKind: String = "Dialogue", // "Dialogue" atau "Comment"
  val layerOrMarked: String = "0",
  val style: String = "Default",
  val name: String = "",
  val marginL: String = "0",
  val marginR: String = "0",
  val marginV: String = "0",
  val effect: String = "",
  val extraFields: Map<String, String> = emptyMap(),
)

/**
 * Metadata tingkat dokumen untuk ASS/SSA ([Script Info], [V4+ Styles], [Events] Format, dll).
 */
data class AssDocumentMeta(
  val sectionOrder: List<String>,
  val rawSections: Map<String, List<String>>,
  val eventsFormatColumns: List<String>,
  val eventsComments: List<String> = emptyList(),
)

/**
 * Blok tambahan WebVTT (STYLE, REGION, NOTE) yang harus dipertahankan saat ekspor.
 */
data class VttMetadataBlock(
  val kind: String, // "STYLE", "REGION", "NOTE", "HEADER_META"
  val rawBlock: String,
)

/**
 * Representasi satu baris subtitle/lirik untuk seluruh format teks SubLish.
 */
data class SubtitleCue(
  val id: String,
  val originalIndex: Int,
  val startTimeMs: Long,
  val endTimeMs: Long? = null,
  val text: String,
  val rawSource: String? = null,
  val rawTimestampTag: String? = null,
  val hasError: Boolean = false,
  val errorMessage: String? = null,
  // Metadata format lanjutan Phase 4 (opsional, null pada SRT/LRC standar)
  val vttIdentifier: String? = null,
  val vttSettings: String? = null,
  val startFrame: Long? = null,
  val endFrame: Long? = null,
  val assMeta: AssDialogueMeta? = null,
) {
  /** Alias semantik untuk format LRC. */
  val timestampMs: Long
    get() = startTimeMs
}

data class LrcMetadataEntry(
  val tag: String,
  val value: String,
  val rawLine: String,
  val isKnownTag: Boolean,
)

data class UnparsedLine(
  val lineNumber: Int,
  val rawText: String,
  val reason: String,
)

data class SubtitleDocument(
  val format: SubtitleFormat,
  val cues: List<SubtitleCue>,
  val lrcMetadata: List<LrcMetadataEntry> = emptyList(),
  val unparsedLines: List<UnparsedLine> = emptyList(),
  val warnings: List<String> = emptyList(),
  val hasUtf8Bom: Boolean = false,
  // Metadata dokumen Phase 4
  val originalEncoding: String = "UTF-8",
  val hasEncodingIssue: Boolean = false,
  val encodingIssueDetail: String? = null,
  val vttHeaderLine: String = "WEBVTT",
  val vttHeaderMetadataLines: List<String> = emptyList(),
  val vttExtraBlocks: List<VttMetadataBlock> = emptyList(),
  val assMeta: AssDocumentMeta? = null,
  val microDvdFps: Double? = null,
  val microDvdFpsFromFile: Boolean = false,
  val microDvdHeaderLine: String? = null,
  val subViewerHeaderLines: List<String> = emptyList(),
  val formatLossWarnings: List<String> = emptyList(),
  // Opsi format timestamp (Phase 5)
  val lrcThreeDigitMillis: Boolean? = null,
  val vttCompactTimestamps: Boolean = false,
) {
  val errorCueCount: Int
    get() = cues.count { it.hasError }

  val totalIssueCount: Int
    get() = errorCueCount + unparsedLines.size
}
