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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Preview
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.subtitle.editor.AutoRepairIssue
import com.example.subtitle.editor.AutoRepairPreview
import com.example.subtitle.editor.AutoRepairReport
import com.example.subtitle.editor.IssueSeverity
import com.example.subtitle.editor.RepairDiffRow
import com.example.subtitle.model.SubtitleDocument
import com.example.subtitle.model.SubtitleFormat
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.DarkSlateCard
import com.example.ui.theme.DeepNavyBg
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ErrorContainerDark
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.NavySurface
import com.example.ui.theme.SubtleBorderNavy
import com.example.ui.theme.SuccessEmerald
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningContainerDark

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AutoRepairScreen(
  document: SubtitleDocument,
  report: AutoRepairReport?,
  preview: AutoRepairPreview?,
  selectedIssueIds: Set<String>,
  onInspect: () -> Unit,
  onToggleIssue: (String) -> Unit,
  onSelectAllAutoFixable: () -> Unit,
  onClearSelections: () -> Unit,
  onPreviewRepair: () -> Unit,
  onApplyRepair: () -> Unit,
  onExportResult: () -> Unit,
  onUpdateMicroDvdFps: (Double) -> Unit,
  onCancel: () -> Unit,
) {
  BackHandler { onCancel() }

  LaunchedEffect(document) {
    if (report == null) {
      onInspect()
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
              text = "Auto Repair & Laporan Subtitle",
              style = MaterialTheme.typography.titleLarge,
              color = TextPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = "${document.format.displayName} • ${document.originalEncoding}",
              style = MaterialTheme.typography.labelSmall,
              color = ElectricCyan,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        },
        navigationIcon = {
          IconButton(
            onClick = onCancel,
            modifier = Modifier.size(48.dp).testTag("repair_back_button"),
          ) {
            Icon(
              Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = "Kembali",
              tint = TextPrimary,
            )
          }
        },
        actions = {
          IconButton(
            onClick = onExportResult,
            modifier = Modifier.size(48.dp).testTag("export_repair_button"),
          ) {
            Icon(
              Icons.Rounded.FileUpload,
              contentDescription = "Ekspor Hasil",
              tint = ElectricCyan,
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
        Column(
          modifier =
            Modifier.fillMaxWidth()
              .navigationBarsPadding()
              .padding(horizontal = 12.dp, vertical = 8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedButton(
              onClick = onInspect,
              shape = RoundedCornerShape(12.dp),
              border = BorderStroke(1.dp, SubtleBorderNavy),
              colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
              contentPadding = PaddingValues(horizontal = 8.dp),
              modifier = Modifier.weight(1f).height(48.dp).testTag("inspect_subtitle_button"),
            ) {
              Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Periksa Subtitle", style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }

            OutlinedButton(
              onClick = onPreviewRepair,
              enabled = selectedIssueIds.isNotEmpty(),
              shape = RoundedCornerShape(12.dp),
              border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f)),
              colors =
                ButtonDefaults.outlinedButtonColors(
                  containerColor = CyanContainer.copy(alpha = 0.35f),
                  contentColor = ElectricCyan,
                ),
              contentPadding = PaddingValues(horizontal = 8.dp),
              modifier = Modifier.weight(1f).height(48.dp).testTag("preview_repair_button"),
            ) {
              Icon(Icons.Rounded.Preview, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Pratinjau Perbaikan", style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedButton(
              onClick = onCancel,
              shape = RoundedCornerShape(12.dp),
              border = BorderStroke(1.dp, SubtleBorderNavy),
              colors = ButtonDefaults.outlinedButtonColors(contentColor = TextSecondary),
              modifier = Modifier.weight(0.8f).height(48.dp).testTag("cancel_repair_button"),
            ) {
              Text("Batalkan", maxLines = 1)
            }

            Button(
              onClick = onApplyRepair,
              enabled = preview != null,
              shape = RoundedCornerShape(12.dp),
              colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = TextPrimary),
              modifier = Modifier.weight(1.2f).height(48.dp).testTag("apply_repair_button"),
            ) {
              Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(4.dp))
              Text("Terapkan Perbaikan", fontWeight = FontWeight.Bold, maxLines = 1)
            }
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
        modifier = Modifier.fillMaxSize().widthIn(max = 660.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        if (document.format == SubtitleFormat.MICRODVD_SUB) {
          item {
            MicroDvdFpsEditorCard(
              currentFps = document.microDvdFps,
              onApplyFps = onUpdateMicroDvdFps,
            )
          }
        }

        if (report != null) {
          item {
            InspectionSummaryCard(
              report = report,
              preview = preview,
              onSelectAll = onSelectAllAutoFixable,
              onClearAll = onClearSelections,
              onExportResult = onExportResult,
            )
          }

          if (report.issues.isEmpty()) {
            item {
              CleanSubtitleBanner()
            }
          } else {
            items(report.issues, key = { it.id }) { issue ->
              RepairIssueCard(
                issue = issue,
                selected = selectedIssueIds.contains(issue.id),
                onToggle = { if (issue.canAutoFix) onToggleIssue(issue.id) },
              )
            }
          }
        }

        if (preview != null) {
          item {
            PostRepairStatusCard(preview = preview)
          }
          items(preview.beforeAfterRows, key = { "${it.rowNumber}_${it.changeKind}_${it.beforeSummary}" }) { diff ->
            RepairDiffCard(diff = diff)
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MicroDvdFpsEditorCard(
  currentFps: Double?,
  onApplyFps: (Double) -> Unit,
) {
  var fpsText by remember(currentFps) { mutableStateOf(currentFps?.toString().orEmpty()) }
  Card(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = if (currentFps == null) WarningContainerDark else DarkSlateCard),
    border = BorderStroke(1.dp, if (currentFps == null) WarningAmber else ElectricCyan.copy(alpha = 0.45f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        text = if (currentFps == null) "Peringatan: FPS MicroDVD Belum Ditentukan" else "Pengaturan FPS MicroDVD ($currentFps FPS)",
        style = MaterialTheme.typography.titleMedium,
        color = if (currentFps == null) WarningAmber else TextPrimary,
      )
      FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("23.976", "24.0", "25.0", "29.97", "30.0").forEach { preset ->
          FilterChip(
            selected = fpsText == preset,
            onClick = {
              fpsText = preset
              preset.toDoubleOrNull()?.let(onApplyFps)
            },
            label = { Text("$preset FPS") },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = CyanContainer,
              selectedLabelColor = ElectricCyan,
              containerColor = NavySurface,
              labelColor = TextSecondary,
            ),
          )
        }
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        OutlinedTextField(
          value = fpsText,
          onValueChange = { fpsText = it },
          label = { Text("FPS Kustom") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = ElectricCyan,
            unfocusedBorderColor = SubtleBorderNavy,
            focusedLabelColor = ElectricCyan,
            unfocusedLabelColor = TextSecondary,
            focusedTextColor = TextPrimary,
            unfocusedTextColor = TextPrimary,
          ),
          modifier = Modifier.weight(1f),
        )
        val parsed = fpsText.trim().replace(',', '.').toDoubleOrNull()
        Button(
          onClick = { if (parsed != null && parsed > 0.0) onApplyFps(parsed) },
          enabled = parsed != null && parsed > 0.0,
          colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
          modifier = Modifier.height(48.dp),
        ) {
          Text("Atur FPS")
        }
      }
    }
  }
}

@Composable
private fun InspectionSummaryCard(
  report: AutoRepairReport,
  preview: AutoRepairPreview?,
  onSelectAll: () -> Unit,
  onClearAll: () -> Unit,
  onExportResult: () -> Unit,
) {
  Card(
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = DarkSlateCard),
    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f)),
    modifier = Modifier.fillMaxWidth().testTag("repair_summary_card"),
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
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(Icons.Rounded.Build, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
          Text("Laporan Pemeriksaan", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        }
        TextButton(onClick = onExportResult) {
          Text("Ekspor Hasil", color = ElectricCyan)
        }
      }

      HorizontalDivider(color = SubtleBorderNavy)

      SummaryLine("Jumlah subtitle diperiksa", "${report.checkedCueCount} baris")
      SummaryLine("Jenis masalah ditemukan", "${report.totalIssueCount} kategori")
      SummaryLine("Total baris bermasalah", "${report.totalAffectedRows} baris")
      if (preview != null) {
        SummaryLine(
          "Status setelah perbaikan",
          "Tersisa ${preview.postRepairReport.totalIssueCount} masalah (${preview.beforeAfterRows.size} perubahan)",
          highlight = SuccessEmerald,
        )
      }

      if (report.issues.isNotEmpty()) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          TextButton(onClick = onSelectAll, modifier = Modifier.testTag("select_all_repairs_button")) {
            Text("Pilih Semua", color = ElectricCyan)
          }
          TextButton(onClick = onClearAll, modifier = Modifier.testTag("clear_repairs_button")) {
            Text("Kosongkan Pilihan", color = TextSecondary)
          }
        }
      }

      if (report.exportLossWarnings.isNotEmpty()) {
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = WarningContainerDark,
          border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.6f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            report.exportLossWarnings.forEach { warn ->
              Text(text = "• $warn", style = MaterialTheme.typography.labelSmall, color = WarningAmber)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun RepairIssueCard(
  issue: AutoRepairIssue,
  selected: Boolean,
  onToggle: () -> Unit,
) {
  val accentColor =
    when (issue.severity) {
      IssueSeverity.ERROR -> ErrorCoral
      IssueSeverity.WARNING -> WarningAmber
      IssueSeverity.INFO -> ElectricCyan
    }
  val containerBg =
    when (issue.severity) {
      IssueSeverity.ERROR -> ErrorContainerDark.copy(alpha = 0.45f)
      IssueSeverity.WARNING -> WarningContainerDark.copy(alpha = 0.35f)
      IssueSeverity.INFO -> DarkSlateCard
    }

  Card(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = containerBg),
    border = BorderStroke(1.dp, if (selected) ElectricCyan else accentColor.copy(alpha = 0.55f)),
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(14.dp))
        .clickable(enabled = issue.canAutoFix, onClick = onToggle)
        .testTag("repair_issue_${issue.id}"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalAlignment = Alignment.Top,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Checkbox(
        checked = selected,
        onCheckedChange = { if (issue.canAutoFix) onToggle() },
        enabled = issue.canAutoFix,
        colors =
          CheckboxDefaults.colors(
            checkedColor = ElectricCyan,
            checkmarkColor = DeepNavyBg,
            uncheckedColor = TextSecondary,
          ),
      )

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = issue.title,
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
            modifier = Modifier.weight(1f),
          )
          Surface(shape = RoundedCornerShape(6.dp), color = NavySurface) {
            Text(
              text = issue.fixActionLabel,
              style = MaterialTheme.typography.labelSmall,
              color = accentColor,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }
        }

        Text(text = issue.description, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)

        val rowsLabel =
          if (issue.affectedRowNumbers.size > 10) {
            issue.affectedRowNumbers.take(10).joinToString(", ") { "#$it" } +
              " (+${issue.affectedRowNumbers.size - 10} lainnya)"
          } else {
            issue.affectedRowNumbers.joinToString(", ") { "#$it" }
          }
        Text(
          text = "Baris bermasalah: $rowsLabel",
          style = MaterialTheme.typography.labelSmall,
          color = ElectricCyan,
        )
        Text(
          text = "Rekomendasi: ${issue.recommendation}",
          style = MaterialTheme.typography.bodyMedium,
          color = TextSecondary,
        )
      }
    }
  }
}

@Composable
private fun PostRepairStatusCard(preview: AutoRepairPreview) {
  Card(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = ElectricBlueContainer.copy(alpha = 0.45f)),
    border = BorderStroke(1.dp, ElectricCyan),
    modifier = Modifier.fillMaxWidth().testTag("repair_preview_status_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(Icons.Rounded.Preview, contentDescription = null, tint = ElectricCyan)
        Text(
          text = "Pratinjau Perbaikan (Belum Diterapkan)",
          style = MaterialTheme.typography.titleMedium,
          color = TextPrimary,
        )
      }
      Text(
        text = "Perbaikan dipilih: ${preview.appliedIssueTitles.joinToString(", ")}",
        style = MaterialTheme.typography.bodyMedium,
        color = TextPrimary,
      )
      Text(
        text =
          "Status setelah perbaikan: ${preview.repairedDocument.cues.size} baris akhir • " +
            "${preview.postRepairReport.totalIssueCount} masalah tersisa • " +
            "${preview.beforeAfterRows.size} baris berubah.",
        style = MaterialTheme.typography.labelMedium,
        color = SuccessEmerald,
      )
      Text(
        text = "Periksa perubahan di bawah lalu tekan 'Terapkan Perbaikan' untuk menyetujui.",
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary,
      )
    }
  }
}

@Composable
private fun RepairDiffCard(diff: RepairDiffRow) {
  Card(
    shape = RoundedCornerShape(12.dp),
    colors = CardDefaults.cardColors(containerColor = DarkSlateCard),
    border = BorderStroke(1.dp, SubtleBorderNavy),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "Baris #${diff.rowNumber}",
          style = MaterialTheme.typography.labelSmall,
          color = ElectricCyan,
          fontWeight = FontWeight.Bold,
        )
        Surface(shape = RoundedCornerShape(6.dp), color = CyanContainer) {
          Text(
            text = diff.changeKind,
            style = MaterialTheme.typography.labelSmall,
            color = ElectricCyan,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
          )
        }
      }
      Text(text = "Sebelum: ${diff.beforeSummary}", style = MaterialTheme.typography.labelSmall, color = WarningAmber)
      Text(text = "Sesudah: ${diff.afterSummary}", style = MaterialTheme.typography.labelSmall, color = SuccessEmerald)
      Text(
        text = diff.textPreview,
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun CleanSubtitleBanner() {
  Card(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = DarkSlateCard),
    border = BorderStroke(1.dp, SuccessEmerald.copy(alpha = 0.6f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(14.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = SuccessEmerald)
      Text(
        text = "Tidak ditemukan masalah pada pemeriksaan saat ini. Subtitle sudah rapi dan siap diekspor.",
        style = MaterialTheme.typography.bodyMedium,
        color = TextPrimary,
      )
    }
  }
}

@Composable
private fun SummaryLine(
  label: String,
  value: String,
  highlight: androidx.compose.ui.graphics.Color = ElectricCyan,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(text = label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
    Text(text = value, style = MaterialTheme.typography.labelMedium, color = highlight)
  }
}
