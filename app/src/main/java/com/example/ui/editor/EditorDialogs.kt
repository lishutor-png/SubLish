package com.example.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.ProjectEntity
import com.example.data.local.ProjectHistoryEntry
import com.example.subtitle.editor.SubtitleFormatConverter
import com.example.subtitle.model.SubtitleCue
import com.example.subtitle.model.SubtitleDocument
import com.example.subtitle.model.SubtitleFormat
import com.example.subtitle.parser.TimestampFormatter
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.DarkSlateCard
import com.example.ui.theme.DarkSlateElevated
import com.example.ui.theme.DeepNavyBg
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.NavySurface
import com.example.ui.theme.SubtleBorderNavy
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun EditCueDialog(
  cue: SubtitleCue,
  format: SubtitleFormat,
  onDismiss: () -> Unit,
  onSave: (startMs: Long, endMs: Long?, text: String) -> Unit,
) {
  var startInput by remember(cue.id) {
    mutableStateOf(
      if (format == SubtitleFormat.LRC) {
        TimestampFormatter.formatLrcTimestamp(cue.startTimeMs, threeDigitMillis = true)
          .removePrefix("[")
          .removeSuffix("]")
      } else {
        TimestampFormatter.formatTimestampForFormat(format, cue.startTimeMs)
      }
    )
  }
  var endInput by remember(cue.id) {
    mutableStateOf(
      TimestampFormatter.formatTimestampForFormat(
        format,
        cue.endTimeMs ?: (cue.startTimeMs + 2000L),
      )
    )
  }
  var textInput by remember(cue.id) { mutableStateOf(cue.text) }
  var validationError by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = DarkSlateElevated,
    titleContentColor = TextPrimary,
    textContentColor = TextSecondary,
    title = {
      Text(
        text = "Edit Baris #${cue.originalIndex}",
        style = MaterialTheme.typography.titleLarge,
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (format.usesIntervalTimestamps) {
          OutlinedTextField(
            value = startInput,
            onValueChange = {
              startInput = it
              validationError = null
            },
            label = { Text("Waktu Mulai (${format.name})") },
            singleLine = true,
            textStyle = MaterialTheme.typography.labelMedium.copy(color = TextPrimary),
            colors = editorFieldColors(),
            modifier = Modifier.fillMaxWidth().testTag("edit_start_input"),
          )
          OutlinedTextField(
            value = endInput,
            onValueChange = {
              endInput = it
              validationError = null
            },
            label = { Text("Waktu Selesai (${format.name})") },
            singleLine = true,
            textStyle = MaterialTheme.typography.labelMedium.copy(color = TextPrimary),
            colors = editorFieldColors(),
            modifier = Modifier.fillMaxWidth().testTag("edit_end_input"),
          )
        } else {
          OutlinedTextField(
            value = startInput,
            onValueChange = {
              startInput = it
              validationError = null
            },
            label = { Text("Timestamp LRC (mm:ss.xx / mm:ss.xxx)") },
            singleLine = true,
            textStyle = MaterialTheme.typography.labelMedium.copy(color = TextPrimary),
            colors = editorFieldColors(),
            modifier = Modifier.fillMaxWidth().testTag("edit_lrc_timestamp_input"),
          )
        }

        OutlinedTextField(
          value = textInput,
          onValueChange = {
            textInput = it
            validationError = null
          },
          label = { Text(if (format == SubtitleFormat.LRC) "Lirik" else "Teks Subtitle") },
          minLines = 2,
          maxLines = 5,
          textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextPrimary),
          colors = editorFieldColors(),
          modifier = Modifier.fillMaxWidth().testTag("edit_text_input"),
        )

        validationError?.let {
          Text(text = it, style = MaterialTheme.typography.bodyMedium, color = ErrorCoral)
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (format.usesIntervalTimestamps) {
            val s = TimestampFormatter.parseTimestampForFormat(format, startInput)
            val e = TimestampFormatter.parseTimestampForFormat(format, endInput)
            when {
              s == null -> validationError = "Format waktu mulai ${format.name} tidak valid."
              e == null -> validationError = "Format waktu selesai ${format.name} tidak valid."
              e < s -> validationError = "Waktu selesai tidak boleh lebih kecil dari waktu mulai."
              else -> onSave(s, e, textInput)
            }
          } else {
            val normalized = "[${startInput.trim().removePrefix("[").removeSuffix("]")}]"
            val ts = TimestampFormatter.parseLrcTimestampMs(normalized)
            if (ts == null) {
              validationError = "Format timestamp LRC tidak valid (contoh: 01:24.50)."
            } else {
              onSave(ts, null, textInput)
            }
          }
        },
        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = TextPrimary),
        modifier = Modifier.testTag("edit_save_button"),
      ) {
        Text("Terapkan")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Batal", color = TextSecondary)
      }
    },
  )
}

@Composable
fun SplitCueDialog(
  cue: SubtitleCue,
  format: SubtitleFormat,
  onDismiss: () -> Unit,
  onConfirmSplit: (firstText: String, secondText: String, splitTimeMs: Long) -> Unit,
) {
  val lines = remember(cue.id) { cue.text.lines() }
  val initialPair =
    remember(cue.id) {
      if (lines.size >= 2) {
        val midLine = lines.size / 2
        lines.take(midLine).joinToString("\n") to lines.drop(midLine).joinToString("\n")
      } else {
        val words = cue.text.trim().split(Regex("""\s+""")).filter { it.isNotEmpty() }
        if (words.size >= 2) {
          val midWord = words.size / 2
          words.take(midWord).joinToString(" ") to words.drop(midWord).joinToString(" ")
        } else {
          cue.text to ""
        }
      }
    }

  var firstText by remember(cue.id) { mutableStateOf(initialPair.first) }
  var secondText by remember(cue.id) { mutableStateOf(initialPair.second) }

  val minSplit = cue.startTimeMs
  val maxSplit =
    if (format.usesIntervalTimestamps) {
      (cue.endTimeMs ?: (cue.startTimeMs + 2000L)).coerceAtLeast(minSplit + 100L)
    } else {
      minSplit + 4000L
    }
  var splitTimeMs by remember(cue.id) {
    mutableLongStateOf((minSplit + maxSplit) / 2L)
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = DarkSlateElevated,
    titleContentColor = TextPrimary,
    textContentColor = TextSecondary,
    title = { Text("Pecah Baris #${cue.originalIndex}") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = NavySurface,
          border = BorderStroke(1.dp, SubtleBorderNavy),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
              text = "Titik Pemecahan Waktu: ${
                TimestampFormatter.formatTimestampForFormat(format, splitTimeMs)
              }",
              style = MaterialTheme.typography.labelMedium,
              color = ElectricCyan,
            )
            Slider(
              value = splitTimeMs.toFloat(),
              onValueChange = { splitTimeMs = it.toLong() },
              valueRange = minSplit.toFloat()..maxSplit.toFloat(),
              colors =
                SliderDefaults.colors(
                  thumbColor = ElectricCyan,
                  activeTrackColor = ElectricBlue,
                  inactiveTrackColor = SubtleBorderNavy,
                ),
            )
          }
        }

        OutlinedTextField(
          value = firstText,
          onValueChange = { firstText = it },
          label = { Text("Teks Bagian 1") },
          minLines = 2,
          colors = editorFieldColors(),
          modifier = Modifier.fillMaxWidth().testTag("split_part1_input"),
        )
        OutlinedTextField(
          value = secondText,
          onValueChange = { secondText = it },
          label = { Text("Teks Bagian 2") },
          minLines = 2,
          colors = editorFieldColors(),
          modifier = Modifier.fillMaxWidth().testTag("split_part2_input"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirmSplit(firstText, secondText, splitTimeMs) },
        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = TextPrimary),
        modifier = Modifier.testTag("confirm_split_button"),
      ) {
        Text("Pecah Subtitle")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Batal", color = TextSecondary)
      }
    },
  )
}

@Composable
fun NegativeTimestampConfirmDialog(
  negativeCount: Int,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = DarkSlateElevated,
    titleContentColor = TextPrimary,
    textContentColor = TextSecondary,
    title = { Text("Konfirmasi Timestamp Negatif", color = WarningAmber) },
    text = {
      Text(
        "Pergeseran waktu ini akan membuat $negativeCount baris memiliki timestamp di bawah 00:00:00,000. Jika dilanjutkan, timestamp negatif akan dijepit ke 00:00:00,000. Lanjutkan?"
      )
    },
    confirmButton = {
      Button(
        onClick = onConfirm,
        colors = ButtonDefaults.buttonColors(containerColor = WarningAmber, contentColor = DeepNavyBg),
        modifier = Modifier.testTag("confirm_negative_sync_button"),
      ) {
        Text("Ya, Lanjutkan")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Batal", color = TextSecondary)
      }
    },
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExportFilenameDialog(
  baseName: String,
  document: SubtitleDocument,
  onDismiss: () -> Unit,
  onConfirmExportConfig: (filename: String, targetFormat: SubtitleFormat, targetFps: Double?) -> Unit,
) {
  var selectedFormat by remember(document.format) { mutableStateOf(document.format) }
  var filenameBase by remember(baseName) { mutableStateOf("${baseName}_edited") }
  var fpsInput by remember(document.microDvdFps) {
    mutableStateOf((document.microDvdFps ?: 23.976).toString())
  }

  val parsedFps = fpsInput.toDoubleOrNull()?.takeIf { it > 0.0 }
  val liveWarnings =
    remember(document, selectedFormat, parsedFps) {
      SubtitleFormatConverter.computeConversionAndExportWarnings(
        source = document,
        targetFormat = selectedFormat,
        targetMicroDvdFps = parsedFps,
      )
    }
  val ext = selectedFormat.extension.ifBlank { "srt" }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = DarkSlateElevated,
    titleContentColor = TextPrimary,
    textContentColor = TextSecondary,
    title = { Text("Export & Konversi Subtitle") },
    text = {
      Column(
        modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = "File sumber asli tidak akan ditimpa. Anda dapat mengekspor ke format asal atau mengonversi ke format lain.",
          style = MaterialTheme.typography.bodyMedium,
        )

        OutlinedTextField(
          value = filenameBase,
          onValueChange = { filenameBase = it },
          label = { Text("Nama File (ekstensi .$ext ditambahkan otomatis)") },
          singleLine = true,
          colors = editorFieldColors(),
          modifier = Modifier.fillMaxWidth().testTag("export_filename_input"),
        )

        Text(
          text = "Format Ekspor Tujuan:",
          style = MaterialTheme.typography.labelLarge,
          color = TextPrimary,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          SubtitleFormatConverter.supportedTargetFormats().forEach { fmt ->
            val label =
              if (fmt == document.format) "${fmt.name} (Asal)"
              else fmt.name
            FilterChip(
              selected = selectedFormat == fmt,
              onClick = { selectedFormat = fmt },
              label = { Text(label) },
              colors =
                FilterChipDefaults.filterChipColors(
                  selectedContainerColor = CyanContainer,
                  selectedLabelColor = ElectricCyan,
                  containerColor = NavySurface,
                  labelColor = TextSecondary,
                ),
            )
          }
        }

        if (selectedFormat == SubtitleFormat.MICRODVD_SUB) {
          OutlinedTextField(
            value = fpsInput,
            onValueChange = { fpsInput = it },
            label = { Text("FPS MicroDVD (contoh: 23.976 / 25 / 29.97)") },
            singleLine = true,
            colors = editorFieldColors(),
            modifier = Modifier.fillMaxWidth(),
          )
        }

        if (liveWarnings.isNotEmpty()) {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = NavySurface,
            border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.6f)),
          ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text(
                text = "Peringatan Sebelum Ekspor:",
                style = MaterialTheme.typography.labelMedium,
                color = WarningAmber,
              )
              liveWarnings.forEach { w ->
                Text(text = "• $w", style = MaterialTheme.typography.bodySmall, color = WarningAmber)
              }
            }
          }
        }
      }
    },
    confirmButton = {
      val fpsValid = selectedFormat != SubtitleFormat.MICRODVD_SUB || parsedFps != null
      Button(
        onClick = {
          val clean = filenameBase.trim().ifBlank { "${baseName}_edited" }
          val withoutKnownExt =
            if (clean.endsWith(".$ext", ignoreCase = true)) clean
            else "$clean.$ext"
          onConfirmExportConfig(withoutKnownExt, selectedFormat, parsedFps)
        },
        enabled = fpsValid,
        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = TextPrimary),
        modifier = Modifier.testTag("export_choose_location_button"),
      ) {
        Text("Pilih Lokasi Simpan")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Batal", color = TextSecondary)
      }
    },
  )
}

@Composable
fun ProjectInfoAndHistoryDialog(
  project: ProjectEntity,
  isMediaAccessible: Boolean,
  isSubtitleSourceAccessible: Boolean,
  lastWorkStatus: String,
  syncHistory: List<ProjectHistoryEntry>,
  repairHistory: List<ProjectHistoryEntry>,
  onRenameProject: (String) -> Unit,
  onRelinkMedia: () -> Unit,
  onRelinkSubtitleSource: () -> Unit,
  onDismiss: () -> Unit,
) {
  var nameInput by remember(project.projectName) { mutableStateOf(project.projectName) }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = DarkSlateElevated,
    titleContentColor = TextPrimary,
    textContentColor = TextSecondary,
    title = { Text("Info & Riwayat Proyek") },
    text = {
      Column(
        modifier = Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedTextField(
          value = nameInput,
          onValueChange = { nameInput = it },
          label = { Text("Nama Proyek") },
          singleLine = true,
          colors = editorFieldColors(),
          modifier = Modifier.fillMaxWidth().testTag("project_rename_input"),
        )
        if (nameInput.trim().isNotEmpty() && nameInput.trim() != project.projectName) {
          Button(
            onClick = { onRenameProject(nameInput.trim()) },
            colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = TextPrimary),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text("Simpan Nama Baru")
          }
        }

        Surface(
          shape = RoundedCornerShape(10.dp),
          color = NavySurface,
          border = BorderStroke(1.dp, SubtleBorderNavy),
        ) {
          Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Status Terakhir: $lastWorkStatus", style = MaterialTheme.typography.labelLarge, color = ElectricCyan)
            Text("Media: ${project.mediaFileName}", style = MaterialTheme.typography.bodySmall, color = TextPrimary)
            Text(
              "Akses Media: ${if (isMediaAccessible) "Tersedia" else "Terputus / Dipindahkan"}",
              style = MaterialTheme.typography.labelSmall,
              color = if (isMediaAccessible) ElectricCyan else ErrorCoral,
            )
            Text("Subtitle Sumber: ${project.subtitleFileName} (${project.subtitleFormat})", style = MaterialTheme.typography.bodySmall, color = TextPrimary)
            Text(
              "Akses Subtitle Sumber: ${if (isSubtitleSourceAccessible) "Tersedia" else "Tidak dapat diakses"}",
              style = MaterialTheme.typography.labelSmall,
              color = if (isSubtitleSourceAccessible) ElectricCyan else WarningAmber,
            )
            project.microDvdFps?.let {
              Text("FPS MicroDVD: $it", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            }
          }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(
            onClick = onRelinkMedia,
            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f)),
            modifier = Modifier.weight(1f),
          ) {
            Text("Taut Ulang Media", maxLines = 1)
          }
          OutlinedButton(
            onClick = onRelinkSubtitleSource,
            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f)),
            modifier = Modifier.weight(1f),
          ) {
            Text("Taut Ulang Sub", maxLines = 1)
          }
        }

        HorizontalDivider(color = SubtleBorderNavy)

        Text(
          text = "Riwayat Sinkronisasi (${syncHistory.size})",
          style = MaterialTheme.typography.titleSmall,
          color = TextPrimary,
        )
        if (syncHistory.isEmpty()) {
          Text("Belum ada riwayat sinkronisasi.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        } else {
          syncHistory.take(8).forEach { entry ->
            HistoryEntryRow(entry)
          }
        }

        HorizontalDivider(color = SubtleBorderNavy)

        Text(
          text = "Riwayat Perbaikan & Alat (${repairHistory.size})",
          style = MaterialTheme.typography.titleSmall,
          color = TextPrimary,
        )
        if (repairHistory.isEmpty()) {
          Text("Belum ada riwayat perbaikan.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        } else {
          repairHistory.take(8).forEach { entry ->
            HistoryEntryRow(entry)
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = onDismiss,
        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = TextPrimary),
      ) {
        Text("Tutup")
      }
    },
  )
}

@Composable
private fun HistoryEntryRow(entry: ProjectHistoryEntry) {
  val fmt = remember { SimpleDateFormat("dd MMM HH:mm", Locale.forLanguageTag("id-ID")) }
  Surface(
    shape = RoundedCornerShape(8.dp),
    color = DarkSlateCard,
    border = BorderStroke(1.dp, SubtleBorderNavy),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(8.dp)) {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(entry.action, style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
        Text(fmt.format(Date(entry.timestampMs)), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
      }
      if (entry.detail.isNotBlank()) {
        Text(entry.detail, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
      }
    }
  }
}

@Composable
fun OverwriteConfirmDialog(
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = DarkSlateElevated,
    titleContentColor = TextPrimary,
    textContentColor = TextSecondary,
    title = { Text("Konfirmasi Timpa File", color = WarningAmber) },
    text = {
      Text(
        "File tujuan sudah ada dan berisi data. Apakah Anda yakin ingin menimpa file tersebut dengan hasil export terbaru?"
      )
    },
    confirmButton = {
      Button(
        onClick = onConfirm,
        colors = ButtonDefaults.buttonColors(containerColor = ErrorCoral, contentColor = TextPrimary),
        modifier = Modifier.testTag("confirm_overwrite_button"),
      ) {
        Text("Ya, Timpa File")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Batal", color = TextSecondary)
      }
    },
  )
}

@Composable
private fun editorFieldColors() =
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
