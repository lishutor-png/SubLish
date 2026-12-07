package com.example.ui.batch

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Tune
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.saf.formatFileSizeReadable
import com.example.subtitle.editor.BatchFileStatus
import com.example.subtitle.editor.BatchItemState
import com.example.subtitle.editor.BatchOperationConfig
import com.example.subtitle.editor.SubtitleFormatConverter
import com.example.subtitle.model.SubtitleFormat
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BatchProcessingScreen(
  viewModel: BatchProcessingViewModel,
  onNavigateBack: () -> Unit,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }
  var editingItem by remember { mutableStateOf<BatchItemState?>(null) }
  var showAdvancedTools by remember { mutableStateOf(false) }

  val handleBack = {
    if (uiState.isRunning) {
      viewModel.cancelActiveOperation()
    } else {
      onNavigateBack()
    }
  }

  BackHandler(onBack = handleBack)

  LaunchedEffect(uiState.statusMessage) {
    val msg = uiState.statusMessage ?: return@LaunchedEffect
    snackbarHostState.showSnackbar(msg)
    viewModel.clearStatusMessage()
  }

  val multiFilePicker =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
      if (uris.isNotEmpty()) viewModel.addSelectedUris(uris)
    }

  val exportTreePicker =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri ->
      if (treeUri != null) viewModel.onExportTreeSelected(treeUri)
    }

  Scaffold(
    containerColor = DeepNavyBg,
    snackbarHost = { SnackbarHost(snackbarHostState) },
    contentWindowInsets = WindowInsets.safeDrawing,
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text(
              text = "Batch Processing Subtitle",
              style = MaterialTheme.typography.titleLarge,
              color = TextPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = "${uiState.items.size} file dipilih • Offline",
              style = MaterialTheme.typography.labelSmall,
              color = ElectricCyan,
            )
          }
        },
        navigationIcon = {
          IconButton(
            onClick = handleBack,
            modifier = Modifier.size(48.dp).testTag("batch_back_button"),
          ) {
            Icon(
              Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = if (uiState.isRunning) "Batalkan Proses" else "Kembali",
              tint = TextPrimary,
            )
          }
        },
        actions = {
          IconButton(
            onClick = viewModel::undoBatch,
            enabled = uiState.canUndo,
            modifier = Modifier.size(48.dp).testTag("batch_undo_button"),
          ) {
            Icon(
              Icons.AutoMirrored.Rounded.Undo,
              contentDescription = "Undo Batch",
              tint = if (uiState.canUndo) TextPrimary else TextMuted,
            )
          }
          IconButton(
            onClick = viewModel::redoBatch,
            enabled = uiState.canRedo,
            modifier = Modifier.size(48.dp).testTag("batch_redo_button"),
          ) {
            Icon(
              Icons.AutoMirrored.Rounded.Redo,
              contentDescription = "Redo Batch",
              tint = if (uiState.canRedo) TextPrimary else TextMuted,
            )
          }
          if (uiState.items.isNotEmpty()) {
            IconButton(
              onClick = viewModel::clearAllItems,
              enabled = !uiState.isRunning,
              modifier = Modifier.size(48.dp).testTag("batch_clear_button"),
            ) {
              Icon(
                Icons.Rounded.DeleteSweep,
                contentDescription = "Kosongkan Daftar",
                tint = TextSecondary,
              )
            }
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
              .padding(horizontal = 12.dp, vertical = 8.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = { multiFilePicker.launch(arrayOf("*/*")) },
            enabled = !uiState.isRunning,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricCyan),
            contentPadding = PaddingValues(horizontal = 8.dp),
            modifier = Modifier.weight(0.9f).height(48.dp).testTag("add_batch_files_button"),
          ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Pilih File", style = MaterialTheme.typography.labelMedium, maxLines = 1)
          }

          Button(
            onClick = viewModel::processAllEligibleFiles,
            enabled = uiState.items.isNotEmpty() && !uiState.isRunning,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = TextPrimary),
            contentPadding = PaddingValues(horizontal = 8.dp),
            modifier = Modifier.weight(1.05f).height(48.dp).testTag("run_batch_button"),
          ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("Proses", fontWeight = FontWeight.Bold, maxLines = 1)
          }

          Button(
            onClick = { exportTreePicker.launch(null) },
            enabled = uiState.hasExportableResults && !uiState.isRunning,
            shape = RoundedCornerShape(12.dp),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = CyanContainer,
                contentColor = ElectricCyan,
              ),
            contentPadding = PaddingValues(horizontal = 8.dp),
            modifier = Modifier.weight(1.05f).height(48.dp).testTag("export_batch_button"),
          ) {
            Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Ekspor", fontWeight = FontWeight.Bold, maxLines = 1)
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
        modifier = Modifier.fillMaxSize().widthIn(max = 680.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        if (uiState.isRunning && uiState.progressMessage != null) {
          item {
            Card(
              shape = RoundedCornerShape(14.dp),
              colors = CardDefaults.cardColors(containerColor = ElectricBlueContainer.copy(alpha = 0.45f)),
              border = BorderStroke(1.dp, ElectricCyan),
              modifier = Modifier.fillMaxWidth().testTag("batch_progress_card"),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = uiState.progressMessage.orEmpty(),
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                  )
                  Spacer(Modifier.width(8.dp))
                  TextButton(
                    onClick = viewModel::cancelActiveOperation,
                    colors = ButtonDefaults.textButtonColors(contentColor = ErrorCoral),
                    modifier = Modifier.height(40.dp).testTag("cancel_batch_button"),
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.Close,
                      contentDescription = null,
                      modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Batalkan", fontWeight = FontWeight.Bold)
                  }
                }
                val progress =
                  if (uiState.progressTotal > 0) {
                    (uiState.progressCurrent.toFloat() / uiState.progressTotal.toFloat()).coerceIn(0f, 1f)
                  } else 0f
                LinearProgressIndicator(
                  progress = { progress },
                  color = ElectricCyan,
                  trackColor = NavySurface,
                  modifier = Modifier.fillMaxWidth().height(6.dp),
                )
              }
            }
          }
        }

        if (uiState.items.isNotEmpty()) {
          item {
            BatchSummaryCard(uiState = uiState)
          }
        }

        item {
          BatchConfigurationCard(
            uiState = uiState,
            showAdvancedTools = showAdvancedTools,
            onToggleAdvancedTools = { showAdvancedTools = !showAdvancedTools },
            onToggleApplySameToAll = viewModel::setApplySameConfigToAll,
            onUpdateGlobalConfig = viewModel::updateGlobalConfig,
          )
        }

        if (uiState.items.isEmpty()) {
          item {
            BatchEmptyStateCard(
              onPickFiles = { multiFilePicker.launch(arrayOf("*/*")) }
            )
          }
        } else {
          items(uiState.items, key = { it.id }) { item ->
            BatchFileItemCard(
              item = item,
              allowPerFileOverride = !uiState.applySameConfigToAll,
              onConfirmFormat = { viewModel.openFormatConfirmation(item.id) },
              onPromptFps = { viewModel.openFpsPrompt(item.id) },
              onEditItemConfig = { editingItem = item },
              onRemove = { viewModel.removeItem(item.id) },
            )
          }
        }
      }
    }
  }

  uiState.pendingConfirmationItem?.let { item ->
    BatchFormatConfirmationDialog(
      item = item,
      onConfirm = { fmt -> viewModel.confirmItemFormat(item.id, fmt) },
      onDismiss = viewModel::dismissFormatConfirmation,
    )
  }

  uiState.pendingFpsItem?.let { item ->
    BatchMicroDvdFpsDialog(
      fileName = item.fileName,
      onConfirmFps = { fps -> viewModel.confirmItemMicroDvdFps(item.id, fps) },
      onDismiss = viewModel::dismissFpsPrompt,
    )
  }

  editingItem?.let { target ->
    val initialCfg = target.customConfig ?: uiState.globalConfig
    BatchPerFileConfigDialog(
      item = target,
      initialConfig = initialCfg,
      onDismiss = { editingItem = null },
      onSave = { useCustom, cfg, customName ->
        viewModel.updateItemCustomConfig(target.id, useCustom, cfg, customName)
        editingItem = null
      },
    )
  }

  if (uiState.pendingExportTreeUri != null) {
    BatchExportConfirmDialog(
      warnings = uiState.pendingExportLossWarnings,
      conflicts = uiState.conflictingExportFileNames,
      onConfirmOverwrite = { viewModel.confirmPendingBatchExport(overwriteExisting = true) },
      onConfirmRenameSafe = { viewModel.confirmPendingBatchExport(overwriteExisting = false) },
      onDismiss = viewModel::cancelPendingBatchExport,
    )
  }
}

@Composable
private fun BatchSummaryCard(uiState: BatchUiState) {
  val summary = uiState.summary
  Card(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = DarkSlateCard),
    border = BorderStroke(1.dp, SubtleBorderNavy),
    modifier = Modifier.fillMaxWidth().testTag("batch_summary_card"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      SummaryBadge("Total", "${summary.totalFiles}", ElectricCyan)
      SummaryBadge("Berhasil", "${summary.processedSuccessCount}", SuccessEmerald)
      SummaryBadge("Gagal", "${summary.processedFailedCount}", ErrorCoral)
      SummaryBadge("Tunda", "${summary.skippedUnconfirmedCount}", WarningAmber)
      SummaryBadge("Diekspor", "${summary.exportedSuccessCount}", ElectricBlue)
    }
  }
}

@Composable
private fun SummaryBadge(
  label: String,
  value: String,
  color: androidx.compose.ui.graphics.Color,
) {
  Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Text(
      text = value,
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.Bold,
      color = color,
    )
    Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BatchConfigurationCard(
  uiState: BatchUiState,
  showAdvancedTools: Boolean,
  onToggleAdvancedTools: () -> Unit,
  onToggleApplySameToAll: (Boolean) -> Unit,
  onUpdateGlobalConfig: ((BatchOperationConfig) -> BatchOperationConfig) -> Unit,
) {
  val cfg = uiState.globalConfig
  var shiftInput by remember(cfg.globalShiftMs) { mutableStateOf(cfg.globalShiftMs.toString()) }
  var maxCharsText by remember(cfg.wrapMaxCharsPerLine) {
    mutableStateOf(cfg.wrapMaxCharsPerLine?.toString().orEmpty())
  }
  var maxLinesText by remember(cfg.maxLinesPerCue) {
    mutableStateOf(cfg.maxLinesPerCue?.toString().orEmpty())
  }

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
        Text(
          text = "Pengaturan Proses Batch",
          style = MaterialTheme.typography.titleMedium,
          color = TextPrimary,
        )
        TextButton(onClick = onToggleAdvancedTools) {
          Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp), tint = ElectricCyan)
          Spacer(Modifier.width(4.dp))
          Text(if (showAdvancedTools) "Ringkas" else "Alat Tambahan", color = ElectricCyan)
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FilterChip(
          selected = uiState.applySameConfigToAll,
          onClick = { onToggleApplySameToAll(true) },
          label = { Text("Sama Semua File") },
          colors = batchChipColors(),
          modifier = Modifier.weight(1f),
        )
        FilterChip(
          selected = !uiState.applySameConfigToAll,
          onClick = { onToggleApplySameToAll(false) },
          label = { Text("Atur Per File") },
          colors = batchChipColors(),
          modifier = Modifier.weight(1f),
        )
      }

      // Global Shift ms
      OutlinedTextField(
        value = shiftInput,
        onValueChange = { raw ->
          shiftInput = raw
          val parsed = raw.trim().toLongOrNull()
          if (parsed != null) {
            onUpdateGlobalConfig { it.copy(globalShiftMs = parsed) }
          } else if (raw.isBlank()) {
            onUpdateGlobalConfig { it.copy(globalShiftMs = 0L) }
          }
        },
        label = { Text("Geser Waktu Global (milidetik, mis. +500 / -500)") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        colors = batchFieldColors(),
        modifier = Modifier.fillMaxWidth(),
      )

      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        listOf(-1000L, -500L, -100L, 0L, 100L, 500L, 1000L).forEach { delta ->
          val label = when {
            delta > 0 -> "+$delta ms"
            delta < 0 -> "$delta ms"
            else -> "0 ms"
          }
          FilterChip(
            selected = cfg.globalShiftMs == delta,
            onClick = {
              shiftInput = delta.toString()
              onUpdateGlobalConfig { it.copy(globalShiftMs = delta) }
            },
            label = { Text(label) },
            colors = batchChipColors(),
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Auto Repair Otomatis", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
          Text(
            "Perbaiki timestamp terbalik, negatif, urutan, duplikat, overlap, encoding, dan baris kosong.",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
          )
        }
        Switch(
          checked = cfg.applyAutoRepair,
          onCheckedChange = { checked -> onUpdateGlobalConfig { it.copy(applyAutoRepair = checked) } },
          colors =
            SwitchDefaults.colors(
              checkedThumbColor = DeepNavyBg,
              checkedTrackColor = ElectricCyan,
              uncheckedThumbColor = TextSecondary,
              uncheckedTrackColor = NavySurface,
            ),
        )
      }

      AnimatedVisibility(visible = showAdvancedTools) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          HorizontalDivider(color = SubtleBorderNavy)
          OutlinedTextField(
            value = cfg.findQuery,
            onValueChange = { q -> onUpdateGlobalConfig { it.copy(findQuery = q) } },
            label = { Text("Find & Replace (Cari Teks)") },
            singleLine = true,
            colors = batchFieldColors(),
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = cfg.replaceQuery,
            onValueChange = { r -> onUpdateGlobalConfig { it.copy(replaceQuery = r) } },
            label = { Text("Ganti Dengan") },
            singleLine = true,
            colors = batchFieldColors(),
            modifier = Modifier.fillMaxWidth(),
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = maxCharsText,
              onValueChange = { raw ->
                maxCharsText = raw
                onUpdateGlobalConfig { it.copy(wrapMaxCharsPerLine = raw.toIntOrNull()) }
              },
              label = { Text("Maks Kar/Baris") },
              singleLine = true,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              colors = batchFieldColors(),
              modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
              value = maxLinesText,
              onValueChange = { raw ->
                maxLinesText = raw
                onUpdateGlobalConfig { it.copy(maxLinesPerCue = raw.toIntOrNull()) }
              },
              label = { Text("Maks Baris") },
              singleLine = true,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              colors = batchFieldColors(),
              modifier = Modifier.weight(1f),
            )
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text("Hapus baris kosong berlebih", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
            Switch(
              checked = cfg.removeEmptyLines,
              onCheckedChange = { v -> onUpdateGlobalConfig { it.copy(removeEmptyLines = v) } },
              colors =
                SwitchDefaults.colors(
                  checkedThumbColor = DeepNavyBg,
                  checkedTrackColor = ElectricCyan,
                ),
            )
          }
        }
      }

      HorizontalDivider(color = SubtleBorderNavy)

      Text("Format Ekspor Target", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
      FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterChip(
          selected = cfg.targetExportFormat == null,
          onClick = { onUpdateGlobalConfig { it.copy(targetExportFormat = null) } },
          label = { Text("Pertahankan Asal") },
          colors = batchChipColors(),
        )
        SubtitleFormatConverter.supportedTargetFormats().forEach { fmt ->
          FilterChip(
            selected = cfg.targetExportFormat == fmt,
            onClick = { onUpdateGlobalConfig { it.copy(targetExportFormat = fmt) } },
            label = { Text(fmt.name) },
            colors = batchChipColors(),
          )
        }
      }

      OutlinedTextField(
        value = cfg.exportNameSuffix,
        onValueChange = { sfx -> onUpdateGlobalConfig { it.copy(exportNameSuffix = sfx) } },
        label = { Text("Akhiran Nama File Ekspor (mis. _sublish)") },
        singleLine = true,
        colors = batchFieldColors(),
        modifier = Modifier.fillMaxWidth(),
      )
    }
  }
}

@Composable
private fun BatchEmptyStateCard(onPickFiles: () -> Unit) {
  Card(
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = DarkSlateCard),
    border = BorderStroke(1.dp, SubtleBorderNavy),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(22.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(36.dp))
      Text("Belum Ada File Dipilih", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
      Text(
        text = "Pilih beberapa file SRT, LRC, VTT, ASS, SSA, atau SUB sekaligus untuk disinkronkan, diperbaiki, dan diekspor tanpa mengubah file asli.",
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary,
      )
      Button(
        onClick = onPickFiles,
        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
        modifier = Modifier.height(48.dp),
      ) {
        Text("Pilih Beberapa File Subtitle")
      }
    }
  }
}

@Composable
private fun BatchFileItemCard(
  item: BatchItemState,
  allowPerFileOverride: Boolean,
  onConfirmFormat: () -> Unit,
  onPromptFps: () -> Unit,
  onEditItemConfig: () -> Unit,
  onRemove: () -> Unit,
) {
  val statusColor =
    when (item.status) {
      BatchFileStatus.READY,
      BatchFileStatus.PROCESSED_OK,
      BatchFileStatus.EXPORTED_OK -> SuccessEmerald
      BatchFileStatus.NEEDS_FORMAT_CONFIRMATION,
      BatchFileStatus.NEEDS_MICRODVD_FPS -> WarningAmber
      BatchFileStatus.UNSUPPORTED_VOBSUB,
      BatchFileStatus.READ_ERROR,
      BatchFileStatus.PROCESSED_FAILED,
      BatchFileStatus.EXPORTED_FAILED -> ErrorCoral
    }

  Card(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = DarkSlateCard),
    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.55f)),
    modifier = Modifier.fillMaxWidth().testTag("batch_item_${item.fileName}"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector =
            when (item.status) {
              BatchFileStatus.PROCESSED_OK,
              BatchFileStatus.EXPORTED_OK,
              BatchFileStatus.READY -> Icons.Rounded.CheckCircle
              BatchFileStatus.NEEDS_FORMAT_CONFIRMATION,
              BatchFileStatus.NEEDS_MICRODVD_FPS -> Icons.Rounded.WarningAmber
              else -> Icons.Rounded.ErrorOutline
            },
          contentDescription = item.status.label,
          tint = statusColor,
          modifier = Modifier.size(18.dp),
        )

        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = item.fileName,
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "${item.detectedFormat.name} • ${formatFileSizeReadable(item.sizeBytes)} • Ekspor: ${item.exportFileName}",
            style = MaterialTheme.typography.labelSmall,
            color = ElectricCyan,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        Surface(shape = RoundedCornerShape(6.dp), color = NavySurface) {
          Text(
            text = item.status.label,
            style = MaterialTheme.typography.labelSmall,
            color = statusColor,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
          )
        }

        IconButton(onClick = onRemove, modifier = Modifier.size(36.dp)) {
          Icon(Icons.Rounded.Close, contentDescription = "Hapus dari batch", tint = TextMuted, modifier = Modifier.size(18.dp))
        }
      }

      Text(text = item.statusDetail, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)

      if (item.warnings.isNotEmpty()) {
        Text(
          text = "Catatan: ${item.warnings.first()}",
          style = MaterialTheme.typography.labelSmall,
          color = WarningAmber,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (item.status == BatchFileStatus.NEEDS_FORMAT_CONFIRMATION) {
          Button(
            onClick = onConfirmFormat,
            colors = ButtonDefaults.buttonColors(containerColor = WarningAmber, contentColor = DeepNavyBg),
            modifier = Modifier.height(40.dp),
          ) {
            Text("Konfirmasi Format")
          }
        }
        if (item.status == BatchFileStatus.NEEDS_MICRODVD_FPS) {
          Button(
            onClick = onPromptFps,
            colors = ButtonDefaults.buttonColors(containerColor = WarningAmber, contentColor = DeepNavyBg),
            modifier = Modifier.height(40.dp),
          ) {
            Text("Atur FPS")
          }
        }
        if (allowPerFileOverride && item.canBeProcessed) {
          OutlinedButton(
            onClick = onEditItemConfig,
            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricCyan),
            modifier = Modifier.height(40.dp),
          ) {
            Text(if (item.useCustomConfig) "Ubah Pengaturan Khusus" else "Atur Khusus File Ini")
          }
        }
      }
    }
  }
}

@Composable
private fun BatchFormatConfirmationDialog(
  item: BatchItemState,
  onConfirm: (SubtitleFormat) -> Unit,
  onDismiss: () -> Unit,
) {
  val candidates =
    item.candidateFormats.ifEmpty {
      listOf(
        SubtitleFormat.SRT,
        SubtitleFormat.VTT,
        SubtitleFormat.LRC,
        SubtitleFormat.ASS,
        SubtitleFormat.SSA,
        SubtitleFormat.SUBVIEWER_SUB,
        SubtitleFormat.MICRODVD_SUB,
      )
    }
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = DarkSlateElevated,
    titleContentColor = TextPrimary,
    textContentColor = TextSecondary,
    title = { Text("Konfirmasi Format (${item.fileName})", color = WarningAmber) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = item.statusDetail.ifBlank { "Pilih format parser yang sesuai untuk file ini:" },
          style = MaterialTheme.typography.bodyMedium,
        )
        candidates.forEach { fmt ->
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = DarkSlateCard,
            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onConfirm(fmt) },
          ) {
            Text(
              text = fmt.displayName,
              style = MaterialTheme.typography.labelLarge,
              color = ElectricCyan,
              modifier = Modifier.padding(12.dp),
            )
          }
        }
      }
    },
    confirmButton = {},
    dismissButton = { TextButton(onClick = onDismiss) { Text("Batal", color = TextSecondary) } },
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BatchMicroDvdFpsDialog(
  fileName: String,
  onConfirmFps: (Double) -> Unit,
  onDismiss: () -> Unit,
) {
  var fpsInput by remember { mutableStateOf("") }
  val parsed = fpsInput.trim().replace(',', '.').toDoubleOrNull()
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = DarkSlateElevated,
    titleContentColor = TextPrimary,
    textContentColor = TextSecondary,
    title = { Text("Tentukan FPS ($fileName)", color = WarningAmber) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("MicroDVD (.sub) berbasis frame membutuhkan FPS yang tepat:", style = MaterialTheme.typography.bodyMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf("23.976", "24.0", "25.0", "29.97", "30.0").forEach { preset ->
            FilterChip(
              selected = fpsInput == preset,
              onClick = { fpsInput = preset },
              label = { Text("$preset FPS") },
              colors = batchChipColors(),
            )
          }
        }
        OutlinedTextField(
          value = fpsInput,
          onValueChange = { fpsInput = it },
          label = { Text("FPS Video") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          colors = batchFieldColors(),
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { if (parsed != null && parsed > 0.0) onConfirmFps(parsed) },
        enabled = parsed != null && parsed > 0.0,
        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
      ) {
        Text("Terapkan FPS")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Batal", color = TextSecondary) } },
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BatchPerFileConfigDialog(
  item: BatchItemState,
  initialConfig: BatchOperationConfig,
  onDismiss: () -> Unit,
  onSave: (Boolean, BatchOperationConfig, String) -> Unit,
) {
  var shiftInput by remember { mutableStateOf(initialConfig.globalShiftMs.toString()) }
  var applyRepair by remember { mutableStateOf(initialConfig.applyAutoRepair) }
  var targetFormat by remember { mutableStateOf(initialConfig.targetExportFormat) }
  var exportName by remember { mutableStateOf(item.exportFileName) }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = DarkSlateElevated,
    titleContentColor = TextPrimary,
    textContentColor = TextSecondary,
    title = { Text("Pengaturan: ${item.fileName}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = shiftInput,
          onValueChange = { shiftInput = it },
          label = { Text("Geser Waktu (ms)") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          colors = batchFieldColors(),
          modifier = Modifier.fillMaxWidth(),
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("Auto Repair", color = TextPrimary)
          Switch(checked = applyRepair, onCheckedChange = { applyRepair = it })
        }
        Text("Format Ekspor:", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          FilterChip(
            selected = targetFormat == null,
            onClick = { targetFormat = null },
            label = { Text("Asal (${item.detectedFormat.name})") },
            colors = batchChipColors(),
          )
          SubtitleFormatConverter.supportedTargetFormats().forEach { fmt ->
            FilterChip(
              selected = targetFormat == fmt,
              onClick = { targetFormat = fmt },
              label = { Text(fmt.name) },
              colors = batchChipColors(),
            )
          }
        }
        OutlinedTextField(
          value = exportName,
          onValueChange = { exportName = it },
          label = { Text("Nama File Ekspor") },
          singleLine = true,
          colors = batchFieldColors(),
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val nextCfg =
            initialConfig.copy(
              globalShiftMs = shiftInput.trim().toLongOrNull() ?: 0L,
              applyAutoRepair = applyRepair,
              targetExportFormat = targetFormat,
            )
          onSave(true, nextCfg, exportName.trim())
        },
        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
      ) {
        Text("Simpan Pengaturan")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Batal", color = TextSecondary) } },
  )
}

@Composable
private fun BatchExportConfirmDialog(
  warnings: List<String>,
  conflicts: List<String>,
  onConfirmOverwrite: () -> Unit,
  onConfirmRenameSafe: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = DarkSlateElevated,
    titleContentColor = TextPrimary,
    textContentColor = TextSecondary,
    title = { Text("Konfirmasi Ekspor Batch", color = WarningAmber) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (warnings.isNotEmpty()) {
          Text("Peringatan konversi/encoding:", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
          warnings.take(4).forEach { w ->
            Text("• $w", style = MaterialTheme.typography.bodyMedium, color = WarningAmber)
          }
        }
        if (conflicts.isNotEmpty()) {
          Text(
            "Ditemukan ${conflicts.size} file dengan nama sama di folder tujuan (${conflicts.take(3).joinToString(", ")}). Pilih 'Buat Nama Baru' untuk menyimpan aman tanpa menimpa file tujuan.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextPrimary,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = onConfirmRenameSafe,
        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
      ) {
        Text(if (conflicts.isNotEmpty()) "Buat Nama Baru Aman" else "Lanjut Ekspor")
      }
    },
    dismissButton = {
      Row {
        if (conflicts.isNotEmpty()) {
          TextButton(onClick = onConfirmOverwrite) {
            Text("Timpa di Tujuan", color = ErrorCoral)
          }
        }
        TextButton(onClick = onDismiss) {
          Text("Batal", color = TextSecondary)
        }
      }
    },
  )
}

@Composable
private fun batchChipColors() =
  FilterChipDefaults.filterChipColors(
    selectedContainerColor = CyanContainer,
    selectedLabelColor = ElectricCyan,
    containerColor = NavySurface,
    labelColor = TextSecondary,
  )

@Composable
private fun batchFieldColors() =
  OutlinedTextFieldDefaults.colors(
    focusedBorderColor = ElectricCyan,
    unfocusedBorderColor = SubtleBorderNavy,
    focusedLabelColor = ElectricCyan,
    unfocusedLabelColor = TextSecondary,
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
  )
