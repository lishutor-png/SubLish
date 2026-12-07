package com.example.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.subtitle.editor.SyncPreviewSummary
import com.example.subtitle.model.SubtitleCue
import com.example.subtitle.model.SubtitleFormat
import com.example.subtitle.parser.TimestampFormatter
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.DarkSlateCard
import com.example.ui.theme.DarkSlateElevated
import com.example.ui.theme.DeepNavyBg
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.NavySurface
import com.example.ui.theme.SubtleBorderNavy
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningContainerDark

@Composable
fun SynchronizationHubDialog(
  selectedCue: SubtitleCue?,
  selectedCueNumber: Int,
  totalCues: Int,
  format: SubtitleFormat,
  currentPlayerPositionMs: Long,
  onComputePreview: (deltaMs: Long, startRow: Int, endRow: Int) -> SyncPreviewSummary,
  onSnapSingleCueToPosition: () -> Unit,
  onNudgeSingleCueMs: (Long) -> Unit,
  onApplyGlobalSync: (deltaMs: Long) -> Unit,
  onApplyRangeSync: (startRow: Int, endRow: Int, deltaMs: Long) -> Unit,
  onOpenProgressiveSync: () -> Unit,
  onDismiss: () -> Unit,
) {
  var activeTab by remember { mutableIntStateOf(if (selectedCue != null) 0 else 1) }

  // State Global & Range Sync
  var globalDeltaMs by remember { mutableLongStateOf(0L) }
  var globalInputText by remember { mutableStateOf("0") }

  val initialRow = selectedCueNumber.coerceIn(1, totalCues.coerceAtLeast(1))
  var rangeStartText by remember { mutableStateOf(initialRow.toString()) }
  var rangeEndText by remember { mutableStateOf(totalCues.coerceAtLeast(1).toString()) }
  var rangeDeltaMs by remember { mutableLongStateOf(0L) }
  var rangeInputText by remember { mutableStateOf("0") }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = DarkSlateElevated,
    titleContentColor = TextPrimary,
    textContentColor = TextSecondary,
    title = {
      Text(
        text = "Sinkronisasi Subtitle",
        style = MaterialTheme.typography.titleLarge,
      )
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        PrimaryTabRow(
          selectedTabIndex = activeTab,
          containerColor = NavySurface,
          contentColor = ElectricCyan,
        ) {
          Tab(
            selected = activeTab == 0,
            onClick = { activeTab = 0 },
            enabled = selectedCue != null,
            text = { Text("Baris Ini", maxLines = 1) },
            modifier = Modifier.testTag("sync_tab_single"),
          )
          Tab(
            selected = activeTab == 1,
            onClick = { activeTab = 1 },
            text = { Text("Global", maxLines = 1) },
            modifier = Modifier.testTag("sync_tab_global"),
          )
          Tab(
            selected = activeTab == 2,
            onClick = { activeTab = 2 },
            text = { Text("Rentang", maxLines = 1) },
            modifier = Modifier.testTag("sync_tab_range"),
          )
        }

        when (activeTab) {
          0 -> {
            if (selectedCue != null) {
              SingleCueTabContent(
                cue = selectedCue,
                format = format,
                currentPlayerPositionMs = currentPlayerPositionMs,
                onSnapToCurrentPosition = {
                  onSnapSingleCueToPosition()
                  onDismiss()
                },
                onNudgeMs = onNudgeSingleCueMs,
              )
            }
          }

          1 -> {
            val preview =
              remember(globalDeltaMs, totalCues) {
                onComputePreview(globalDeltaMs, 1, totalCues.coerceAtLeast(1))
              }
            ShiftSyncTabContent(
              description =
                if (format.usesIntervalTimestamps) {
                  "Geser seluruh baris ${format.name} maju atau mundur. Waktu mulai & selesai digeser bersamaan agar durasi tiap baris tetap sama."
                } else {
                  "Geser seluruh timestamp lirik LRC. Metadata LRC dan teks lirik tetap dipertahankan."
                },
              deltaMs = globalDeltaMs,
              inputText = globalInputText,
              onInputTextChange = { text ->
                globalInputText = text
                text.toLongOrNull()?.let { globalDeltaMs = it }
              },
              onDeltaAdjust = { add ->
                globalDeltaMs += add
                globalInputText = globalDeltaMs.toString()
              },
              onResetDelta = {
                globalDeltaMs = 0L
                globalInputText = "0"
              },
              format = format,
              preview = preview,
              applyLabel = "Terapkan Global Sync",
              applyTestTag = "apply_global_sync_button",
              onApply = {
                onApplyGlobalSync(globalDeltaMs)
                onDismiss()
              },
            )
          }

          2 -> {
            val startRow = (rangeStartText.toIntOrNull() ?: 1).coerceIn(1, totalCues.coerceAtLeast(1))
            val endRow = (rangeEndText.toIntOrNull() ?: totalCues).coerceIn(startRow, totalCues.coerceAtLeast(1))
            val preview =
              remember(rangeDeltaMs, startRow, endRow, totalCues) {
                onComputePreview(rangeDeltaMs, startRow, endRow)
              }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedTextField(
                value = rangeStartText,
                onValueChange = { rangeStartText = it.filter { ch -> ch.isDigit() } },
                label = { Text("Baris Awal") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = syncFieldColors(),
                modifier = Modifier.weight(1f).testTag("range_start_input"),
              )
              OutlinedTextField(
                value = rangeEndText,
                onValueChange = { rangeEndText = it.filter { ch -> ch.isDigit() } },
                label = { Text("Baris Akhir (maks $totalCues)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = syncFieldColors(),
                modifier = Modifier.weight(1f).testTag("range_end_input"),
              )
            }

            ShiftSyncTabContent(
              description =
                "Hanya baris #$startRow sampai #$endRow yang berubah. Baris di luar rentang tidak ikut berubah.",
              deltaMs = rangeDeltaMs,
              inputText = rangeInputText,
              onInputTextChange = { text ->
                rangeInputText = text
                text.toLongOrNull()?.let { rangeDeltaMs = it }
              },
              onDeltaAdjust = { add ->
                rangeDeltaMs += add
                rangeInputText = rangeDeltaMs.toString()
              },
              onResetDelta = {
                rangeDeltaMs = 0L
                rangeInputText = "0"
              },
              format = format,
              preview = preview,
              applyLabel = "Terapkan Rentang (#$startRow–#$endRow)",
              applyTestTag = "apply_range_sync_button",
              onApply = {
                onApplyRangeSync(startRow, endRow, rangeDeltaMs)
                onDismiss()
              },
            )
          }
        }

        HorizontalDivider(color = SubtleBorderNavy)

        OutlinedButton(
          onClick = {
            onDismiss()
            onOpenProgressiveSync()
          },
          enabled = totalCues >= 2,
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.55f)),
          colors =
            ButtonDefaults.outlinedButtonColors(
              containerColor = CyanContainer.copy(alpha = 0.35f),
              contentColor = ElectricCyan,
            ),
          modifier =
            Modifier.fillMaxWidth()
              .height(48.dp)
              .testTag("open_progressive_from_sync_hub"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Timeline,
            contentDescription = null,
          )
          Spacer(Modifier.width(8.dp))
          Text(
            text = "Progressive Sync (2 Titik Acuan)",
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) {
        Text("Tutup", color = ElectricCyan)
      }
    },
  )
}

@Composable
private fun SingleCueTabContent(
  cue: SubtitleCue,
  format: SubtitleFormat,
  currentPlayerPositionMs: Long,
  onSnapToCurrentPosition: () -> Unit,
  onNudgeMs: (Long) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Surface(
      shape = RoundedCornerShape(10.dp),
      color = NavySurface,
      border = BorderStroke(1.dp, SubtleBorderNavy),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(
          text = "Posisi Pemutar: ${TimestampFormatter.formatTimestampForFormat(format, currentPlayerPositionMs)}",
          style = MaterialTheme.typography.labelMedium,
          color = ElectricCyan,
        )
        Text(
          text = "Baris #${cue.originalIndex}: ${TimestampFormatter.formatTimestampForFormat(format, cue.startTimeMs)}",
          style = MaterialTheme.typography.labelMedium,
          color = TextPrimary,
        )
      }
    }

    Button(
      onClick = onSnapToCurrentPosition,
      shape = RoundedCornerShape(12.dp),
      colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = TextPrimary),
      modifier = Modifier.fillMaxWidth().height(48.dp).testTag("sync_snap_button"),
    ) {
      Text("Atur ke Posisi Pemutar Saat Ini")
    }

    Text("Geser Halus Baris Terpilih:", style = MaterialTheme.typography.labelLarge, color = TextPrimary)

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      listOf(-500L to "-500", -100L to "-100", 100L to "+100", 500L to "+500").forEach { (delta, label) ->
        OutlinedButton(
          onClick = { onNudgeMs(delta) },
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f)),
          colors = ButtonDefaults.outlinedButtonColors(
            containerColor = CyanContainer.copy(alpha = 0.35f),
            contentColor = TextPrimary,
          ),
          contentPadding = PaddingValues(horizontal = 4.dp),
          modifier = Modifier.weight(1f).height(48.dp),
        ) {
          Text("$label ms", style = MaterialTheme.typography.labelSmall)
        }
      }
    }
  }
}

@Composable
private fun ShiftSyncTabContent(
  description: String,
  deltaMs: Long,
  inputText: String,
  onInputTextChange: (String) -> Unit,
  onDeltaAdjust: (Long) -> Unit,
  onResetDelta: () -> Unit,
  format: SubtitleFormat,
  preview: SyncPreviewSummary,
  applyLabel: String,
  applyTestTag: String,
  onApply: () -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Text(text = description, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      OutlinedTextField(
        value = inputText,
        onValueChange = { raw ->
          val filtered = raw.filterIndexed { idx, ch -> ch.isDigit() || (idx == 0 && (ch == '-' || ch == '+')) }
          onInputTextChange(filtered)
        },
        label = { Text("Pergeseran (ms, - mundur / + maju)") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        colors = syncFieldColors(),
        modifier = Modifier.weight(1f).testTag("sync_ms_input"),
      )
      TextButton(onClick = onResetDelta) {
        Text("Reset", color = TextSecondary)
      }
    }

    // Tombol Maju (+)
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      listOf(100L, 500L, 1000L).forEach { ms ->
        OutlinedButton(
          onClick = { onDeltaAdjust(ms) },
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.55f)),
          colors = ButtonDefaults.outlinedButtonColors(
            containerColor = CyanContainer.copy(alpha = 0.35f),
            contentColor = ElectricCyan,
          ),
          contentPadding = PaddingValues(horizontal = 6.dp),
          modifier = Modifier.weight(1f).height(44.dp).testTag("shift_plus_${ms}"),
        ) {
          Text("+${ms} ms", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        }
      }
    }

    // Tombol Mundur (-)
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      listOf(-100L, -500L, -1000L).forEach { ms ->
        OutlinedButton(
          onClick = { onDeltaAdjust(ms) },
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.55f)),
          colors = ButtonDefaults.outlinedButtonColors(
            containerColor = DarkSlateCard,
            contentColor = TextPrimary,
          ),
          contentPadding = PaddingValues(horizontal = 6.dp),
          modifier = Modifier.weight(1f).height(44.dp).testTag("shift_minus_${-ms}"),
        ) {
          Text("$ms ms", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        }
      }
    }

    // Preview perubahan sebelum diterapkan
    Surface(
      shape = RoundedCornerShape(12.dp),
      color = NavySurface,
      border = BorderStroke(1.dp, SubtleBorderNavy),
      modifier = Modifier.fillMaxWidth().heightIn(max = 175.dp),
    ) {
      Column(
        modifier = Modifier.padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "Preview (${preview.affectedCount} baris terdampak)",
            style = MaterialTheme.typography.labelLarge,
            color = ElectricCyan,
          )
          val signLabel = if (deltaMs > 0) "+$deltaMs ms" else "$deltaMs ms"
          Text(
            text = signLabel,
            style = MaterialTheme.typography.labelMedium,
            color = TextPrimary,
          )
        }
        HorizontalDivider(color = SubtleBorderNavy)
        if (preview.samples.isEmpty()) {
          Text(
            text = "Tidak ada baris dalam rentang.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
          )
        } else {
          preview.samples.take(4).forEach { item ->
            val oldTime = TimestampFormatter.formatTimestampForFormat(format, item.originalStartMs)
            val newTime = TimestampFormatter.formatTimestampForFormat(format, item.newStartMs)
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "#${item.rowNumber}",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                modifier = Modifier.width(30.dp),
              )
              Text(
                text = "$oldTime → $newTime",
                style = MaterialTheme.typography.labelSmall,
                color = if (item.wouldBecomeNegative) WarningAmber else ElectricCyan,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }
    }

    if (preview.negativeCount > 0) {
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = WarningContainerDark,
        border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = "Peringatan: ${preview.negativeCount} baris akan menghasilkan timestamp < 0 ms. Konfirmasi akan diminta sebelum diterapkan.",
          style = MaterialTheme.typography.bodyMedium,
          color = WarningAmber,
          modifier = Modifier.padding(10.dp),
        )
      }
    }

    Button(
      onClick = onApply,
      enabled = deltaMs != 0L && preview.affectedCount > 0,
      shape = RoundedCornerShape(12.dp),
      colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = TextPrimary),
      modifier = Modifier.fillMaxWidth().height(48.dp).testTag(applyTestTag),
    ) {
      Text(applyLabel, fontWeight = FontWeight.Bold)
    }
  }
}

@Composable
private fun syncFieldColors() =
  OutlinedTextFieldDefaults.colors(
    focusedBorderColor = ElectricCyan,
    unfocusedBorderColor = SubtleBorderNavy,
    focusedLabelColor = ElectricCyan,
    unfocusedLabelColor = TextSecondary,
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    focusedContainerColor = DeepNavyBg.copy(alpha = 0.5f),
    unfocusedContainerColor = DarkSlateCard.copy(alpha = 0.5f),
  )
