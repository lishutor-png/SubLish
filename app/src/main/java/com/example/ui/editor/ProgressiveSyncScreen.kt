package com.example.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Forward5
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Preview
import androidx.compose.material.icons.rounded.Replay5
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.subtitle.editor.ProgressiveAnchor
import com.example.subtitle.editor.ProgressiveCalculationResult
import com.example.subtitle.editor.ProgressivePreviewRow
import com.example.subtitle.editor.ProgressiveSyncMode
import com.example.subtitle.model.SubtitleCue
import com.example.subtitle.model.SubtitleDocument
import com.example.subtitle.model.SubtitleFormat
import com.example.subtitle.parser.TimestampFormatter
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.DarkSlateCard
import com.example.ui.theme.DarkSlateElevated
import com.example.ui.theme.DeepNavyBg
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ErrorContainerDark
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.NavySurface
import com.example.ui.theme.SubtleBorderNavy
import com.example.ui.theme.SuccessEmerald
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningContainerDark
import java.util.Locale
import kotlin.math.roundToLong
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProgressiveSyncScreen(
  document: SubtitleDocument,
  currentPlayerPositionMs: Long,
  durationMs: Long,
  isPlaying: Boolean,
  onTogglePlayPause: () -> Unit,
  onRewind5s: () -> Unit,
  onForward5s: () -> Unit,
  onSeekTo: (Long) -> Unit,
  onCalculatePreview: (
    anchor1: ProgressiveAnchor,
    anchor2: ProgressiveAnchor,
    startRow: Int,
    endRow: Int,
  ) -> ProgressiveCalculationResult,
  onApply: (
    anchor1: ProgressiveAnchor,
    anchor2: ProgressiveAnchor,
    startRow: Int,
    endRow: Int,
  ) -> Boolean,
  onCancel: () -> Unit,
) {
  BackHandler { onCancel() }

  val totalCues = document.cues.size
  val format = document.format
  val firstCue = document.cues.firstOrNull()
  val lastCue = document.cues.lastOrNull()

  fun formatForField(ms: Long): String {
    return if (format == SubtitleFormat.LRC) {
      TimestampFormatter.formatLrcTimestamp(ms, threeDigitMillis = true)
        .removePrefix("[")
        .removeSuffix("]")
    } else {
      TimestampFormatter.formatTimestampForFormat(format, ms)
    }
  }

  fun parseFromField(raw: String): Long? {
    return TimestampFormatter.parseTimestampForFormat(format, raw)
  }

  // Anchor 1 state
  var a1SourceText by remember(document) {
    mutableStateOf(formatForField(firstCue?.startTimeMs ?: 0L))
  }
  var a1TargetText by remember(document) {
    mutableStateOf(formatForField(firstCue?.startTimeMs ?: 0L))
  }
  var a1RowLabel by remember(document) {
    mutableStateOf(if (firstCue != null) "Baris #1" else null)
  }

  // Anchor 2 state
  var a2SourceText by remember(document) {
    mutableStateOf(formatForField(lastCue?.startTimeMs ?: 10_000L))
  }
  var a2TargetText by remember(document) {
    mutableStateOf(formatForField(lastCue?.startTimeMs ?: 10_000L))
  }
  var a2RowLabel by remember(document) {
    mutableStateOf(if (lastCue != null && totalCues >= 2) "Baris #$totalCues" else null)
  }

  // Mode & Range
  var syncMode by remember { mutableStateOf(ProgressiveSyncMode.FULL) }
  var rangeStartText by remember(totalCues) { mutableStateOf("1") }
  var rangeEndText by remember(totalCues) { mutableStateOf(totalCues.coerceAtLeast(1).toString()) }

  // Cue picker modal target (1 = Anchor 1, 2 = Anchor 2, null = closed)
  var cuePickerForAnchor by remember { mutableStateOf<Int?>(null) }
  var showPreviewRows by remember { mutableStateOf(false) }

  val listState = rememberLazyListState()
  val scope = rememberCoroutineScope()

  val startRow =
    if (syncMode == ProgressiveSyncMode.RANGE) {
      (rangeStartText.toIntOrNull() ?: 1).coerceIn(1, totalCues.coerceAtLeast(1))
    } else 1
  val endRow =
    if (syncMode == ProgressiveSyncMode.RANGE) {
      (rangeEndText.toIntOrNull() ?: totalCues).coerceIn(startRow, totalCues.coerceAtLeast(1))
    } else totalCues.coerceAtLeast(1)

  val a1SourceMs = parseFromField(a1SourceText)
  val a1TargetMs = parseFromField(a1TargetText)
  val a2SourceMs = parseFromField(a2SourceText)
  val a2TargetMs = parseFromField(a2TargetText)

  val calculation: ProgressiveCalculationResult =
    remember(a1SourceMs, a1TargetMs, a2SourceMs, a2TargetMs, startRow, endRow, document) {
      if (a1SourceMs == null || a1TargetMs == null || a2SourceMs == null || a2TargetMs == null) {
        ProgressiveCalculationResult.Invalid(
          "Format timestamp pada Anchor belum valid. Periksa penulisan waktu."
        )
      } else {
        onCalculatePreview(
          ProgressiveAnchor(a1SourceMs, a1TargetMs),
          ProgressiveAnchor(a2SourceMs, a2TargetMs),
          startRow,
          endRow,
        )
      }
    }

  Scaffold(
    containerColor = DeepNavyBg,
    contentWindowInsets = WindowInsets.safeDrawing,
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text(
              text = "Progressive Sync (2 Titik)",
              style = MaterialTheme.typography.titleLarge,
              color = TextPrimary,
            )
            Text(
              text = "Koreksi drift linear (${format.name} • $totalCues baris)",
              style = MaterialTheme.typography.labelSmall,
              color = ElectricCyan,
            )
          }
        },
        navigationIcon = {
          IconButton(
            onClick = onCancel,
            modifier = Modifier.size(48.dp).testTag("progressive_back_button"),
          ) {
            Icon(
              Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = "Batal",
              tint = TextPrimary,
            )
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = NavySurface),
      )
    },
    bottomBar = {
      Surface(
        color = NavySurface,
        border = BorderStroke(1.dp, SubtleBorderNavy),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .navigationBarsPadding()
              .padding(horizontal = 12.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedButton(
            onClick = onCancel,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, SubtleBorderNavy),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = TextSecondary),
            modifier = Modifier.weight(0.9f).height(48.dp).testTag("progressive_cancel_button"),
          ) {
            Text("Batal", maxLines = 1)
          }

          OutlinedButton(
            onClick = {
              showPreviewRows = true
              scope.launch { listState.animateScrollToItem(4) }
            },
            enabled = calculation is ProgressiveCalculationResult.Valid,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f)),
            colors =
              ButtonDefaults.outlinedButtonColors(
                containerColor = CyanContainer.copy(alpha = 0.35f),
                contentColor = ElectricCyan,
              ),
            modifier = Modifier.weight(1f).height(48.dp).testTag("progressive_preview_button"),
          ) {
            Icon(Icons.Rounded.Preview, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("Preview", maxLines = 1)
          }

          Button(
            onClick = {
              if (a1SourceMs != null && a1TargetMs != null && a2SourceMs != null && a2TargetMs != null) {
                val applied =
                  onApply(
                    ProgressiveAnchor(a1SourceMs, a1TargetMs),
                    ProgressiveAnchor(a2SourceMs, a2TargetMs),
                    startRow,
                    endRow,
                  )
                if (applied) {
                  onCancel()
                }
              }
            },
            enabled =
              syncMode != ProgressiveSyncMode.PREVIEW_ONLY &&
                calculation is ProgressiveCalculationResult.Valid &&
                totalCues > 0,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = TextPrimary),
            modifier = Modifier.weight(1.1f).height(48.dp).testTag("progressive_apply_button"),
          ) {
            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("Terapkan", fontWeight = FontWeight.Bold, maxLines = 1)
          }
        }
      }
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().widthIn(max = 660.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        // 0. Mini Media Scrubber agar pengguna dapat mengambil posisi aktual pemutar
        item {
          MiniMediaScrubberCard(
            currentPositionMs = currentPlayerPositionMs,
            durationMs = durationMs,
            format = format,
            isPlaying = isPlaying,
            onTogglePlayPause = onTogglePlayPause,
            onRewind5s = onRewind5s,
            onForward5s = onForward5s,
            onSeekTo = onSeekTo,
          )
        }

        // 1. Kartu Anchor Point 1
        item {
          AnchorPointCard(
            title = "Anchor Point 1 (Titik Awal)",
            subtitleHint = a1RowLabel,
            sourceText = a1SourceText,
            targetText = a1TargetText,
            format = format,
            currentPlayerPositionMs = currentPlayerPositionMs,
            onSourceChange = {
              a1SourceText = it
              a1RowLabel = null
            },
            onTargetChange = { a1TargetText = it },
            onPickCueRow = { cuePickerForAnchor = 1 },
            onGrabPlayerToTarget = { a1TargetText = formatForField(currentPlayerPositionMs) },
            onGrabPlayerToSource = {
              a1SourceText = formatForField(currentPlayerPositionMs)
              a1RowLabel = "Dari Pemutar"
            },
            testTagPrefix = "anchor1",
          )
        }

        // 2. Kartu Anchor Point 2
        item {
          AnchorPointCard(
            title = "Anchor Point 2 (Titik Akhir)",
            subtitleHint = a2RowLabel,
            sourceText = a2SourceText,
            targetText = a2TargetText,
            format = format,
            currentPlayerPositionMs = currentPlayerPositionMs,
            onSourceChange = {
              a2SourceText = it
              a2RowLabel = null
            },
            onTargetChange = { a2TargetText = it },
            onPickCueRow = { cuePickerForAnchor = 2 },
            onGrabPlayerToTarget = { a2TargetText = formatForField(currentPlayerPositionMs) },
            onGrabPlayerToSource = {
              a2SourceText = formatForField(currentPlayerPositionMs)
              a2RowLabel = "Dari Pemutar"
            },
            testTagPrefix = "anchor2",
          )
        }

        // 3. Mode & Rentang Baris
        item {
          Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = DarkSlateCard),
            border = BorderStroke(1.dp, SubtleBorderNavy),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Text(
                text = "Mode & Rentang Sinkronisasi",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
              )

              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                FilterChip(
                  selected = syncMode == ProgressiveSyncMode.FULL,
                  onClick = { syncMode = ProgressiveSyncMode.FULL },
                  label = { Text("Seluruh Subtitle") },
                  colors = modeChipColors(),
                  modifier = Modifier.testTag("mode_full_chip"),
                )
                FilterChip(
                  selected = syncMode == ProgressiveSyncMode.RANGE,
                  onClick = { syncMode = ProgressiveSyncMode.RANGE },
                  label = { Text("Rentang Baris") },
                  colors = modeChipColors(),
                  modifier = Modifier.testTag("mode_range_chip"),
                )
                FilterChip(
                  selected = syncMode == ProgressiveSyncMode.PREVIEW_ONLY,
                  onClick = {
                    syncMode = ProgressiveSyncMode.PREVIEW_ONLY
                    showPreviewRows = true
                  },
                  label = { Text("Preview Saja") },
                  colors = modeChipColors(),
                  modifier = Modifier.testTag("mode_preview_only_chip"),
                )
              }

              if (syncMode == ProgressiveSyncMode.RANGE) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  OutlinedTextField(
                    value = rangeStartText,
                    onValueChange = { rangeStartText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Baris Awal") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = anchorFieldColors(),
                    modifier = Modifier.weight(1f).testTag("prog_range_start"),
                  )
                  OutlinedTextField(
                    value = rangeEndText,
                    onValueChange = { rangeEndText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Baris Akhir (maks $totalCues)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = anchorFieldColors(),
                    modifier = Modifier.weight(1f).testTag("prog_range_end"),
                  )
                }
                Text(
                  text = "Hanya baris #$startRow hingga #$endRow yang ditransformasikan; baris di luar rentang tidak berubah.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = ElectricCyan,
                )
              }
            }
          }
        }

        // 4. Kartu Hasil Perhitungan Skala & Offset
        item {
          CalculationSummaryCard(
            calculation = calculation,
            mode = syncMode,
          )
        }

        // 5. Perbandingan Sebelum & Sesudah (Preview)
        if (calculation is ProgressiveCalculationResult.Valid) {
          item {
            Row(
              modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "Perbandingan Sebelum & Sesudah (${calculation.previewRows.size} baris)",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
              )
              TextButton(onClick = { showPreviewRows = !showPreviewRows }) {
                Text(
                  text = if (showPreviewRows) "Ringkas" else "Tampilkan Semua",
                  color = ElectricCyan,
                )
              }
            }
          }

          val rowsToDisplay =
            if (showPreviewRows) calculation.previewRows
            else calculation.previewRows.take(6)

          items(rowsToDisplay, key = { it.rowNumber }) { row ->
            ProgressiveComparisonRowCard(row = row, format = format)
          }
        }
      }
    }
  }

  // Modal pemilih baris subtitle untuk Anchor 1 / Anchor 2
  cuePickerForAnchor?.let { anchorIdx ->
    CueAnchorPickerDialog(
      cues = document.cues,
      format = format,
      onSelectCue = { rowNumber, cue ->
        val formatted = formatForField(cue.startTimeMs)
        if (anchorIdx == 1) {
          a1SourceText = formatted
          a1RowLabel = "Baris #$rowNumber"
        } else {
          a2SourceText = formatted
          a2RowLabel = "Baris #$rowNumber"
        }
        onSeekTo(cue.startTimeMs)
        cuePickerForAnchor = null
      },
      onDismiss = { cuePickerForAnchor = null },
    )
  }
}

@Composable
private fun MiniMediaScrubberCard(
  currentPositionMs: Long,
  durationMs: Long,
  format: SubtitleFormat,
  isPlaying: Boolean,
  onTogglePlayPause: () -> Unit,
  onRewind5s: () -> Unit,
  onForward5s: () -> Unit,
  onSeekTo: (Long) -> Unit,
) {
  Card(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = NavySurface),
    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.35f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "Pemutar Referensi",
          style = MaterialTheme.typography.labelLarge,
          color = ElectricCyan,
        )
        Text(
          text =
            if (format == SubtitleFormat.LRC) TimestampFormatter.formatLrcTimestamp(currentPositionMs, true)
            else TimestampFormatter.formatSrtTimestamp(currentPositionMs),
          style = MaterialTheme.typography.labelMedium,
          color = TextPrimary,
        )
      }

      val safeDuration = durationMs.coerceAtLeast(1L)
      Slider(
        value = currentPositionMs.coerceIn(0L, safeDuration).toFloat(),
        onValueChange = { onSeekTo(it.toLong()) },
        valueRange = 0f..safeDuration.toFloat(),
        colors =
          SliderDefaults.colors(
            thumbColor = ElectricCyan,
            activeTrackColor = ElectricCyan,
            inactiveTrackColor = SubtleBorderNavy,
          ),
        modifier = Modifier.fillMaxWidth().height(24.dp),
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(onClick = onRewind5s, modifier = Modifier.size(48.dp)) {
          Icon(Icons.Rounded.Replay5, contentDescription = "Mundur 5 detik", tint = TextPrimary)
        }
        Spacer(Modifier.width(8.dp))
        Surface(shape = CircleShape, color = ElectricBlue, modifier = Modifier.size(48.dp)) {
          IconButton(onClick = onTogglePlayPause, modifier = Modifier.fillMaxSize()) {
            Icon(
              imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
              contentDescription = if (isPlaying) "Jeda" else "Putar",
              tint = TextPrimary,
            )
          }
        }
        Spacer(Modifier.width(8.dp))
        IconButton(onClick = onForward5s, modifier = Modifier.size(48.dp)) {
          Icon(Icons.Rounded.Forward5, contentDescription = "Maju 5 detik", tint = TextPrimary)
        }
      }
    }
  }
}

@Composable
private fun AnchorPointCard(
  title: String,
  subtitleHint: String?,
  sourceText: String,
  targetText: String,
  format: SubtitleFormat,
  currentPlayerPositionMs: Long,
  onSourceChange: (String) -> Unit,
  onTargetChange: (String) -> Unit,
  onPickCueRow: () -> Unit,
  onGrabPlayerToTarget: () -> Unit,
  onGrabPlayerToSource: () -> Unit,
  testTagPrefix: String,
) {
  Card(
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = DarkSlateCard),
    border = BorderStroke(1.dp, SubtleBorderNavy),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            Icons.Rounded.Timeline,
            contentDescription = null,
            tint = ElectricCyan,
            modifier = Modifier.size(18.dp),
          )
          Text(text = title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        }
        if (!subtitleHint.isNullOrBlank()) {
          Surface(shape = RoundedCornerShape(6.dp), color = ElectricBlueContainer) {
            Text(
              text = subtitleHint,
              style = MaterialTheme.typography.labelSmall,
              color = ElectricCyan,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            )
          }
        }
      }

      // Waktu subtitle saat ini (Source)
      OutlinedTextField(
        value = sourceText,
        onValueChange = onSourceChange,
        label = {
          Text(
            if (format == SubtitleFormat.LRC) "Waktu Subtitle Saat Ini (mm:ss.xxx)"
            else "Waktu Subtitle Saat Ini (JJ:MM:DD,mmm)"
          )
        },
        singleLine = true,
        textStyle = MaterialTheme.typography.labelMedium.copy(color = TextPrimary),
        colors = anchorFieldColors(),
        modifier = Modifier.fillMaxWidth().testTag("${testTagPrefix}_source_input"),
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = onPickCueRow,
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.6f)),
          colors =
            ButtonDefaults.outlinedButtonColors(
              containerColor = ElectricBlueContainer.copy(alpha = 0.35f),
              contentColor = TextPrimary,
            ),
          contentPadding = PaddingValues(horizontal = 10.dp),
          modifier = Modifier.weight(1f).height(48.dp).testTag("${testTagPrefix}_pick_row"),
        ) {
          Icon(
            Icons.Rounded.FormatListNumbered,
            contentDescription = null,
            tint = ElectricCyan,
            modifier = Modifier.size(16.dp),
          )
          Spacer(Modifier.width(6.dp))
          Text("Pilih Baris", style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }

        OutlinedButton(
          onClick = onGrabPlayerToSource,
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(1.dp, SubtleBorderNavy),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = TextSecondary),
          contentPadding = PaddingValues(horizontal = 10.dp),
          modifier = Modifier.weight(1f).height(48.dp),
        ) {
          Text("Pemutar → Saat Ini", style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
      }

      // Waktu yang seharusnya (Target)
      OutlinedTextField(
        value = targetText,
        onValueChange = onTargetChange,
        label = {
          Text(
            if (format == SubtitleFormat.LRC) "Waktu Seharusnya (mm:ss.xxx)"
            else "Waktu Seharusnya (JJ:MM:DD,mmm)"
          )
        },
        singleLine = true,
        textStyle = MaterialTheme.typography.labelMedium.copy(color = ElectricCyan),
        colors = anchorFieldColors(),
        modifier = Modifier.fillMaxWidth().testTag("${testTagPrefix}_target_input"),
      )

      OutlinedButton(
        onClick = onGrabPlayerToTarget,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.65f)),
        colors =
          ButtonDefaults.outlinedButtonColors(
            containerColor = CyanContainer.copy(alpha = 0.4f),
            contentColor = ElectricCyan,
          ),
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("${testTagPrefix}_grab_player"),
      ) {
        Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(
          text = "Ambil Posisi Pemutar (${TimestampFormatter.formatDisplayClock(currentPlayerPositionMs)})",
          style = MaterialTheme.typography.labelLarge,
        )
      }
    }
  }
}

@Composable
private fun CalculationSummaryCard(
  calculation: ProgressiveCalculationResult,
  mode: ProgressiveSyncMode,
) {
  when (calculation) {
    is ProgressiveCalculationResult.Invalid -> {
      Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = ErrorContainerDark),
        border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(14.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = ErrorCoral)
          Text(
            text = calculation.message,
            style = MaterialTheme.typography.bodyMedium,
            color = TextPrimary,
          )
        }
      }
    }

    is ProgressiveCalculationResult.Valid -> {
      val driftPct = (calculation.scale - 1.0) * 100.0
      val driftDesc =
        when {
          driftPct > 0.001 ->
            String.format(Locale.US, "Melambat +%.3f%%", driftPct)
          driftPct < -0.001 ->
            String.format(Locale.US, "Mempercepat %.3f%%", driftPct)
          else -> "Tanpa perubahan kecepatan (1.000x)"
        }
      val offsetRounded = calculation.offsetMs.roundToLong()
      val offsetLabel = if (offsetRounded >= 0) "+$offsetRounded ms" else "$offsetRounded ms"

      Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = DarkSlateCard),
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth().testTag("progressive_calc_card"),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Hasil Perhitungan Transformasi",
              style = MaterialTheme.typography.titleMedium,
              color = TextPrimary,
            )
            if (mode == ProgressiveSyncMode.PREVIEW_ONLY) {
              Surface(shape = RoundedCornerShape(6.dp), color = CyanContainer) {
                Text(
                  text = "PREVIEW ONLY",
                  style = MaterialTheme.typography.labelSmall,
                  color = ElectricCyan,
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
              }
            }
          }

          HorizontalDivider(color = SubtleBorderNavy)

          InfoStatRow(
            label = "Faktor Skala (scale)",
            value = "${String.format(Locale.US, "%.6f", calculation.scale)} ($driftDesc)",
          )
          InfoStatRow(label = "Offset", value = offsetLabel)
          InfoStatRow(label = "Baris Terdampak", value = "${calculation.affectedCount} baris")

          if (calculation.negativeCount > 0) {
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = WarningContainerDark,
              border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.55f)),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(
                  Icons.Rounded.WarningAmber,
                  contentDescription = null,
                  tint = WarningAmber,
                  modifier = Modifier.size(16.dp),
                )
                Text(
                  text = "${calculation.negativeCount} baris menghasilkan waktu negatif (konfirmasi diperlukan saat Terapkan).",
                  style = MaterialTheme.typography.labelSmall,
                  color = WarningAmber,
                )
              }
            }
          }

          if (calculation.collisionCount > 0) {
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = WarningContainerDark,
              border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.55f)),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(
                  Icons.Rounded.WarningAmber,
                  contentDescription = null,
                  tint = WarningAmber,
                  modifier = Modifier.size(16.dp),
                )
                Text(
                  text = "Terdeteksi ${calculation.collisionCount} baris bertabrakan/tumpang tindih setelah transformasi.",
                  style = MaterialTheme.typography.labelSmall,
                  color = WarningAmber,
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ProgressiveComparisonRowCard(
  row: ProgressivePreviewRow,
  format: SubtitleFormat,
) {
  val oldStr =
    if (format == SubtitleFormat.LRC) TimestampFormatter.formatLrcTimestamp(row.originalStartMs, true)
    else TimestampFormatter.formatTimestampForFormat(format, row.originalStartMs)
  val newStr =
    if (format == SubtitleFormat.LRC) TimestampFormatter.formatLrcTimestamp(row.newStartMs, true)
    else TimestampFormatter.formatTimestampForFormat(format, row.newStartMs)
  val deltaStr = if (row.deltaMs >= 0) "+${row.deltaMs} ms" else "${row.deltaMs} ms"

  Card(
    shape = RoundedCornerShape(12.dp),
    colors = CardDefaults.cardColors(containerColor = DarkSlateCard),
    border =
      BorderStroke(
        1.dp,
        if (row.wouldBecomeNegative) WarningAmber.copy(alpha = 0.65f) else SubtleBorderNavy,
      ),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "#${row.rowNumber}",
          style = MaterialTheme.typography.labelSmall,
          color = ElectricCyan,
          fontWeight = FontWeight.Bold,
        )
        Text(
          text = "Selisih: $deltaStr",
          style = MaterialTheme.typography.labelSmall,
          color = if (row.wouldBecomeNegative) WarningAmber else SuccessEmerald,
        )
      }
      Text(
        text = "Asli: $oldStr  →  Koreksi: $newStr",
        style = MaterialTheme.typography.labelMedium,
        color = TextPrimary,
      )
      Text(
        text = row.text.ifBlank { "(Teks kosong)" },
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun CueAnchorPickerDialog(
  cues: List<SubtitleCue>,
  format: SubtitleFormat,
  onSelectCue: (rowNumber: Int, cue: SubtitleCue) -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = DarkSlateElevated,
    titleContentColor = TextPrimary,
    textContentColor = TextSecondary,
    title = { Text("Pilih Baris Subtitle") },
    text = {
      LazyColumn(
        modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        itemsIndexed(cues, key = { _, cue -> cue.id }) { idx, cue ->
          val rowNum = idx + 1
          val ts =
            if (format == SubtitleFormat.LRC) TimestampFormatter.formatLrcTimestamp(cue.startTimeMs, true)
            else TimestampFormatter.formatSrtTimestamp(cue.startTimeMs)
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = DarkSlateCard,
            border = BorderStroke(1.dp, SubtleBorderNavy),
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable { onSelectCue(rowNum, cue) },
          ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(text = "#$rowNum • $ts", style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
              Text(
                text = cue.text.ifBlank { "(Kosong)" },
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) {
        Text("Tutup", color = TextSecondary)
      }
    },
  )
}

@Composable
private fun InfoStatRow(label: String, value: String) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(text = label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
    Spacer(Modifier.width(8.dp))
    Text(
      text = value,
      style = MaterialTheme.typography.labelMedium,
      color = ElectricCyan,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun modeChipColors() =
  FilterChipDefaults.filterChipColors(
    selectedContainerColor = CyanContainer,
    selectedLabelColor = ElectricCyan,
    containerColor = NavySurface,
    labelColor = TextSecondary,
  )

@Composable
private fun anchorFieldColors() =
  OutlinedTextFieldDefaults.colors(
    focusedBorderColor = ElectricCyan,
    unfocusedBorderColor = SubtleBorderNavy,
    focusedLabelColor = ElectricCyan,
    unfocusedLabelColor = TextSecondary,
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    focusedContainerColor = DeepNavyBg.copy(alpha = 0.55f),
    unfocusedContainerColor = NavySurface.copy(alpha = 0.55f),
  )
