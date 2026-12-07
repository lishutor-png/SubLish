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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.Schedule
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
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.subtitle.editor.LongSubtitleReport
import com.example.subtitle.editor.SubtitleToolPreview
import com.example.subtitle.editor.SubtitleToolsEngine
import com.example.subtitle.model.SubtitleDocument
import com.example.subtitle.model.SubtitleFormat
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.DarkSlateCard
import com.example.ui.theme.DarkSlateElevated
import com.example.ui.theme.DeepNavyBg
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.NavySurface
import com.example.ui.theme.SubtleBorderNavy
import com.example.ui.theme.SuccessEmerald
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SubtitleToolsScreen(
  document: SubtitleDocument,
  activePreview: SubtitleToolPreview?,
  longReport: LongSubtitleReport?,
  canUndo: Boolean,
  canRedo: Boolean,
  onUndo: () -> Unit,
  onRedo: () -> Unit,
  onPreviewTool: (SubtitleToolPreview) -> Unit,
  onApplyPreview: () -> Unit,
  onClearPreview: () -> Unit,
  onInspectLongSubtitles: (maxCharsPerLine: Int, maxLinesPerCue: Int) -> Unit,
  onJumpToCue: (cueId: String) -> Unit,
  onCancel: () -> Unit,
) {
  BackHandler { onCancel() }

  var selectedTab by remember { mutableIntStateOf(0) }
  var findQuery by remember { mutableStateOf("") }
  var replaceQuery by remember { mutableStateOf("") }
  var caseSensitive by remember { mutableStateOf(false) }
  var selectedMatchIds by remember(document.cues, findQuery, caseSensitive) {
    mutableStateOf(
      if (findQuery.isEmpty()) emptySet()
      else SubtitleToolsEngine.findOccurrences(document, findQuery, ignoreCase = !caseSensitive)
        .map { it.cueId }
        .toSet()
    )
  }

  var maxCharsPerLine by remember { mutableIntStateOf(42) }
  var maxLinesPerCue by remember { mutableIntStateOf(2) }
  var splitMaxChars by remember { mutableIntStateOf(80) }

  var lrcDigitMode by remember(document.lrcThreeDigitMillis) {
    mutableStateOf(document.lrcThreeDigitMillis)
  }
  var vttCompact by remember(document.vttCompactTimestamps) {
    mutableStateOf(document.vttCompactTimestamps)
  }

  val matches =
    remember(document.cues, findQuery, caseSensitive) {
      SubtitleToolsEngine.findOccurrences(document, findQuery, ignoreCase = !caseSensitive)
    }

  Scaffold(
    containerColor = DeepNavyBg,
    contentWindowInsets = WindowInsets.safeDrawing,
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text(
              text = "Alat Subtitle",
              style = MaterialTheme.typography.titleLarge,
              color = TextPrimary,
            )
            Text(
              text = "${document.format.displayName} • ${document.cues.size} baris",
              style = MaterialTheme.typography.labelSmall,
              color = ElectricCyan,
            )
          }
        },
        navigationIcon = {
          IconButton(
            onClick = onCancel,
            modifier = Modifier.size(48.dp).testTag("subtitle_tools_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = "Kembali ke Editor",
              tint = TextPrimary,
            )
          }
        },
        actions = {
          IconButton(
            onClick = onUndo,
            enabled = canUndo,
            modifier = Modifier.size(48.dp).testTag("tools_undo_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.Undo,
              contentDescription = "Undo",
              tint = if (canUndo) TextPrimary else TextMuted,
            )
          }
          IconButton(
            onClick = onRedo,
            enabled = canRedo,
            modifier = Modifier.size(48.dp).testTag("tools_redo_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.Redo,
              contentDescription = "Redo",
              tint = if (canRedo) TextPrimary else TextMuted,
            )
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = NavySurface),
      )
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(modifier = Modifier.fillMaxSize().widthIn(max = 680.dp)) {
        SecondaryTabRow(
          selectedTabIndex = selectedTab,
          containerColor = NavySurface,
          contentColor = ElectricCyan,
          indicator = {
            TabRowDefaults.SecondaryIndicator(
              modifier = Modifier.tabIndicatorOffset(selectedTab, matchContentSize = false),
              color = ElectricCyan,
            )
          },
        ) {
          Tab(
            selected = selectedTab == 0,
            onClick = { selectedTab = 0 },
            icon = { Icon(Icons.Rounded.FindReplace, contentDescription = null, modifier = Modifier.size(18.dp)) },
            text = { Text("Cari & Ganti", maxLines = 1) },
            modifier = Modifier.testTag("tools_tab_find_replace"),
          )
          Tab(
            selected = selectedTab == 1,
            onClick = { selectedTab = 1 },
            icon = { Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp)) },
            text = { Text("Format Baris", maxLines = 1) },
            modifier = Modifier.testTag("tools_tab_format_lines"),
          )
          Tab(
            selected = selectedTab == 2,
            onClick = { selectedTab = 2 },
            icon = { Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(18.dp)) },
            text = { Text("Timestamp", maxLines = 1) },
            modifier = Modifier.testTag("tools_tab_timestamp"),
          )
        }

        LazyColumn(
          modifier = Modifier.weight(1f).fillMaxWidth(),
          contentPadding = PaddingValues(14.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          if (activePreview != null) {
            item {
              ToolPreviewResultCard(
                preview = activePreview,
                onApply = onApplyPreview,
                onDiscard = onClearPreview,
              )
            }
          }

          when (selectedTab) {
            0 -> {
              item {
                Card(
                  shape = RoundedCornerShape(14.dp),
                  colors = CardDefaults.cardColors(containerColor = DarkSlateCard),
                  border = BorderStroke(1.dp, SubtleBorderNavy),
                ) {
                  Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    Text(
                      text = "Find & Replace Presisi",
                      style = MaterialTheme.typography.titleMedium,
                      color = TextPrimary,
                    )
                    OutlinedTextField(
                      value = findQuery,
                      onValueChange = { findQuery = it },
                      label = { Text("Teks / Kata yang Dicari") },
                      singleLine = true,
                      colors = toolsFieldColors(),
                      modifier = Modifier.fillMaxWidth().testTag("tools_find_input"),
                    )
                    OutlinedTextField(
                      value = replaceQuery,
                      onValueChange = { replaceQuery = it },
                      label = { Text("Ganti Dengan") },
                      singleLine = true,
                      colors = toolsFieldColors(),
                      modifier = Modifier.fillMaxWidth().testTag("tools_replace_input"),
                    )
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                      Column(modifier = Modifier.weight(1f)) {
                        Text(
                          text = "Perhatikan Huruf Besar/Kecil",
                          style = MaterialTheme.typography.bodyLarge,
                          color = TextPrimary,
                        )
                        Text(
                          text = if (caseSensitive) "Case-sensitive aktif" else "Abaikan huruf besar/kecil",
                          style = MaterialTheme.typography.labelSmall,
                          color = TextSecondary,
                        )
                      }
                      Switch(
                        checked = caseSensitive,
                        onCheckedChange = { caseSensitive = it },
                        colors =
                          SwitchDefaults.colors(
                            checkedThumbColor = DeepNavyBg,
                            checkedTrackColor = ElectricCyan,
                            uncheckedThumbColor = TextSecondary,
                            uncheckedTrackColor = NavySurface,
                          ),
                        modifier = Modifier.testTag("tools_case_sensitive_switch"),
                      )
                    }

                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      OutlinedButton(
                        onClick = {
                          onPreviewTool(
                            SubtitleToolsEngine.previewFindReplace(
                              document = document,
                              findQuery = findQuery,
                              replacement = replaceQuery,
                              ignoreCase = !caseSensitive,
                              selectedCueIds = selectedMatchIds,
                            )
                          )
                        },
                        enabled = findQuery.isNotEmpty() && selectedMatchIds.isNotEmpty(),
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f)),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("tools_preview_selected_replace"),
                      ) {
                        Text("Pratinjau Terpilih (${selectedMatchIds.size})", maxLines = 1, overflow = TextOverflow.Ellipsis)
                      }
                      Button(
                        onClick = {
                          onPreviewTool(
                            SubtitleToolsEngine.previewFindReplace(
                              document = document,
                              findQuery = findQuery,
                              replacement = replaceQuery,
                              ignoreCase = !caseSensitive,
                              selectedCueIds = null,
                            )
                          )
                        },
                        enabled = findQuery.isNotEmpty() && matches.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = TextPrimary),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("tools_preview_all_replace"),
                      ) {
                        Text("Pratinjau Semua (${matches.size})", maxLines = 1, overflow = TextOverflow.Ellipsis)
                      }
                    }
                  }
                }
              }

              if (findQuery.isNotEmpty()) {
                item {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(
                      text = "Kemunculan Cocok (${matches.size} baris)",
                      style = MaterialTheme.typography.titleMedium,
                      color = TextPrimary,
                    )
                    Row {
                      TextButton(onClick = { selectedMatchIds = matches.map { it.cueId }.toSet() }) {
                        Text("Pilih Semua", color = ElectricCyan)
                      }
                      TextButton(onClick = { selectedMatchIds = emptySet() }) {
                        Text("Kosongkan", color = TextSecondary)
                      }
                    }
                  }
                }

                if (matches.isEmpty()) {
                  item {
                    Card(
                      shape = RoundedCornerShape(12.dp),
                      colors = CardDefaults.cardColors(containerColor = DarkSlateCard),
                      border = BorderStroke(1.dp, SubtleBorderNavy),
                    ) {
                      Text(
                        text = "Tidak ditemukan baris yang cocok dengan \"$findQuery\".",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        modifier = Modifier.padding(14.dp),
                      )
                    }
                  }
                } else {
                  items(matches, key = { it.cueId }) { match ->
                    val checked = selectedMatchIds.contains(match.cueId)
                    Card(
                      shape = RoundedCornerShape(12.dp),
                      colors = CardDefaults.cardColors(containerColor = DarkSlateCard),
                      border =
                        BorderStroke(
                          1.dp,
                          if (checked) ElectricCyan.copy(alpha = 0.65f) else SubtleBorderNavy,
                        ),
                      modifier =
                        Modifier.fillMaxWidth()
                          .clip(RoundedCornerShape(12.dp))
                          .clickable {
                            selectedMatchIds =
                              if (checked) selectedMatchIds - match.cueId
                              else selectedMatchIds + match.cueId
                          },
                    ) {
                      Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                      ) {
                        Checkbox(
                          checked = checked,
                          onCheckedChange = { isChecked ->
                            selectedMatchIds =
                              if (isChecked) selectedMatchIds + match.cueId
                              else selectedMatchIds - match.cueId
                          },
                          colors =
                            CheckboxDefaults.colors(
                              checkedColor = ElectricCyan,
                              uncheckedColor = TextSecondary,
                              checkmarkColor = DeepNavyBg,
                            ),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                          Text(
                            text = "Baris #${match.rowNumber} • ${match.matchCount} kecocokan",
                            style = MaterialTheme.typography.labelMedium,
                            color = ElectricCyan,
                          )
                          Text(
                            text = match.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary,
                          )
                        }
                      }
                    }
                  }
                }
              }
            }

            1 -> {
              // Format Karakter & Jumlah Baris
              item {
                Card(
                  shape = RoundedCornerShape(14.dp),
                  colors = CardDefaults.cardColors(containerColor = DarkSlateCard),
                  border = BorderStroke(1.dp, SubtleBorderNavy),
                ) {
                  Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    Text(
                      text = "Batas Karakter & Jumlah Baris",
                      style = MaterialTheme.typography.titleMedium,
                      color = TextPrimary,
                    )
                    Text(
                      text = "Tag styling ASS ({...}) dan metadata tetap dijaga utuh.",
                      style = MaterialTheme.typography.labelSmall,
                      color = TextSecondary,
                    )

                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                      Text("Maks Karakter per Baris", color = TextPrimary, style = MaterialTheme.typography.bodyLarge)
                      Text("$maxCharsPerLine kar", color = ElectricCyan, style = MaterialTheme.typography.labelLarge)
                    }
                    Slider(
                      value = maxCharsPerLine.toFloat(),
                      onValueChange = { maxCharsPerLine = it.toInt() },
                      valueRange = 24f..72f,
                      colors =
                        SliderDefaults.colors(
                          thumbColor = ElectricCyan,
                          activeTrackColor = ElectricBlue,
                          inactiveTrackColor = SubtleBorderNavy,
                        ),
                    )
                    Button(
                      onClick = {
                        onPreviewTool(SubtitleToolsEngine.previewWrapLines(document, maxCharsPerLine))
                      },
                      colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = TextPrimary),
                      modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("tools_wrap_lines_button"),
                    ) {
                      Text("Pratinjau Atur Karakter/Baris ($maxCharsPerLine)")
                    }

                    HorizontalDivider(color = SubtleBorderNavy)

                    Text(
                      text = "Maksimal Baris per Subtitle: $maxLinesPerCue baris",
                      style = MaterialTheme.typography.bodyLarge,
                      color = TextPrimary,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                      listOf(1, 2, 3, 4).forEach { count ->
                        FilterChip(
                          selected = maxLinesPerCue == count,
                          onClick = { maxLinesPerCue = count },
                          label = { Text("$count baris") },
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
                    OutlinedButton(
                      onClick = {
                        onPreviewTool(SubtitleToolsEngine.previewEnforceMaxLines(document, maxLinesPerCue))
                      },
                      border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f)),
                      modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("tools_max_lines_button"),
                    ) {
                      Text("Pratinjau Batasi Maks $maxLinesPerCue Baris")
                    }
                  }
                }
              }

              // Gabung, Pecah & Hapus Baris Kosong
              item {
                Card(
                  shape = RoundedCornerShape(14.dp),
                  colors = CardDefaults.cardColors(containerColor = DarkSlateCard),
                  border = BorderStroke(1.dp, SubtleBorderNavy),
                ) {
                  Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    Text(
                      text = "Gabung, Pecah & Pembersihan Baris",
                      style = MaterialTheme.typography.titleMedium,
                      color = TextPrimary,
                    )

                    OutlinedButton(
                      onClick = {
                        onPreviewTool(SubtitleToolsEngine.previewFlattenMultiline(document))
                      },
                      border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f)),
                      modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("tools_flatten_multiline_button"),
                    ) {
                      Text("Gabungkan Baris Multiline ke 1 Baris")
                    }

                    OutlinedButton(
                      onClick = {
                        onPreviewTool(SubtitleToolsEngine.previewMergeShortAdjacentCues(document))
                      },
                      enabled = document.format.usesIntervalTimestamps,
                      border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f)),
                      modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("tools_merge_adjacent_button"),
                    ) {
                      Text("Gabungkan Cue Pendek Berdekatan")
                    }

                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.SpaceBetween,
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Text("Pecah Cue > $splitMaxChars karakter", color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
                      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(60, 80, 100).forEach { limit ->
                          FilterChip(
                            selected = splitMaxChars == limit,
                            onClick = { splitMaxChars = limit },
                            label = { Text("$limit") },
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
                    }

                    OutlinedButton(
                      onClick = {
                        onPreviewTool(SubtitleToolsEngine.previewSplitLongCues(document, splitMaxChars))
                      },
                      border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.7f)),
                      modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("tools_split_long_button"),
                    ) {
                      Text("Pratinjau Pemisahan Teks Panjang")
                    }

                    OutlinedButton(
                      onClick = {
                        onPreviewTool(SubtitleToolsEngine.previewRemoveEmptyLinesAndCues(document))
                      },
                      border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.6f)),
                      modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("tools_remove_empty_button"),
                    ) {
                      Text("Pratinjau Hapus Baris Kosong", color = WarningAmber)
                    }
                  }
                }
              }

              // Pemeriksaan Subtitle Terlalu Panjang
              item {
                Card(
                  shape = RoundedCornerShape(14.dp),
                  colors = CardDefaults.cardColors(containerColor = DarkSlateCard),
                  border = BorderStroke(1.dp, SubtleBorderNavy),
                ) {
                  Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    Text(
                      text = "Pemeriksa Subtitle Terlalu Panjang",
                      style = MaterialTheme.typography.titleMedium,
                      color = TextPrimary,
                    )
                    Text(
                      text = "Mendeteksi baris yang melebihi $maxCharsPerLine karakter/baris, lebih dari $maxLinesPerCue baris, atau kecepatan baca > 25 kar/dtk.",
                      style = MaterialTheme.typography.bodyMedium,
                      color = TextSecondary,
                    )
                    Button(
                      onClick = { onInspectLongSubtitles(maxCharsPerLine, maxLinesPerCue) },
                      colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = TextPrimary),
                      modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("tools_check_long_button"),
                    ) {
                      Text("Periksa Sekarang")
                    }

                    if (longReport != null) {
                      Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = NavySurface,
                        border =
                          BorderStroke(
                            1.dp,
                            if (longReport.flaggedCues.isEmpty()) SuccessEmerald else WarningAmber,
                          ),
                      ) {
                        Column(
                          modifier = Modifier.fillMaxWidth().padding(10.dp),
                          verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                          Text(
                            text =
                              if (longReport.flaggedCues.isEmpty()) {
                                "Semua ${longReport.checkedCount} baris memenuhi batas panjang yang nyaman dibaca."
                              } else {
                                "${longReport.flaggedCues.size} dari ${longReport.checkedCount} baris melebihi batas:"
                              },
                            style = MaterialTheme.typography.labelLarge,
                            color = if (longReport.flaggedCues.isEmpty()) SuccessEmerald else WarningAmber,
                          )

                          longReport.flaggedCues.take(25).forEach { detail ->
                            Row(
                              modifier = Modifier.fillMaxWidth(),
                              verticalAlignment = Alignment.CenterVertically,
                              horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                              Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                  text = "#${detail.rowNumber} • ${detail.reason}",
                                  style = MaterialTheme.typography.labelSmall,
                                  color = WarningAmber,
                                )
                                Text(
                                  text = detail.textPreview,
                                  style = MaterialTheme.typography.bodyMedium,
                                  color = TextPrimary,
                                  maxLines = 2,
                                  overflow = TextOverflow.Ellipsis,
                                )
                              }
                              TextButton(onClick = { onJumpToCue(detail.cueId) }) {
                                Text("Pilih", color = ElectricCyan)
                              }
                            }
                          }
                        }
                      }
                    }
                  }
                }
              }
            }

            2 -> {
              item {
                Card(
                  shape = RoundedCornerShape(14.dp),
                  colors = CardDefaults.cardColors(containerColor = DarkSlateCard),
                  border = BorderStroke(1.dp, SubtleBorderNavy),
                ) {
                  Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    Text(
                      text = "Pengaturan Format Timestamp (${document.format.displayName})",
                      style = MaterialTheme.typography.titleMedium,
                      color = TextPrimary,
                    )

                    when (document.format) {
                      SubtitleFormat.LRC -> {
                        Text(
                          text = "Format LRC mendukung presisi 2 digit sentidetik ([mm:ss.xx]) atau 3 digit milidetik ([mm:ss.xxx]).",
                          style = MaterialTheme.typography.bodyMedium,
                          color = TextSecondary,
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                          FilterChip(
                            selected = lrcDigitMode == null,
                            onClick = { lrcDigitMode = null },
                            label = { Text("Otomatis") },
                            colors = toolsChipColors(),
                          )
                          FilterChip(
                            selected = lrcDigitMode == false,
                            onClick = { lrcDigitMode = false },
                            label = { Text("2 Digit [mm:ss.xx]") },
                            colors = toolsChipColors(),
                          )
                          FilterChip(
                            selected = lrcDigitMode == true,
                            onClick = { lrcDigitMode = true },
                            label = { Text("3 Digit [mm:ss.xxx]") },
                            colors = toolsChipColors(),
                          )
                        }
                        Button(
                          onClick = {
                            onPreviewTool(
                              SubtitleToolsEngine.previewTimestampFormatChange(
                                document = document,
                                lrcThreeDigitMillis = lrcDigitMode,
                              )
                            )
                          },
                          colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = TextPrimary),
                          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) {
                          Text("Pratinjau Format Timestamp LRC")
                        }
                      }

                      SubtitleFormat.VTT -> {
                        Text(
                          text = "WebVTT mendukung format ringkas MM:SS.mmm untuk video di bawah 1 jam atau format lengkap HH:MM:SS.mmm.",
                          style = MaterialTheme.typography.bodyMedium,
                          color = TextSecondary,
                        )
                        Row(
                          modifier = Modifier.fillMaxWidth(),
                          horizontalArrangement = Arrangement.SpaceBetween,
                          verticalAlignment = Alignment.CenterVertically,
                        ) {
                          Text(
                            text = "Gunakan MM:SS.mmm jika < 1 jam",
                            style = MaterialTheme.typography.bodyLarge,
                            color = TextPrimary,
                            modifier = Modifier.weight(1f),
                          )
                          Switch(
                            checked = vttCompact,
                            onCheckedChange = { vttCompact = it },
                            colors =
                              SwitchDefaults.colors(
                                checkedThumbColor = DeepNavyBg,
                                checkedTrackColor = ElectricCyan,
                                uncheckedThumbColor = TextSecondary,
                                uncheckedTrackColor = NavySurface,
                              ),
                          )
                        }
                        Button(
                          onClick = {
                            onPreviewTool(
                              SubtitleToolsEngine.previewTimestampFormatChange(
                                document = document,
                                vttCompactTimestamps = vttCompact,
                              )
                            )
                          },
                          colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = TextPrimary),
                          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) {
                          Text("Pratinjau Format Timestamp WebVTT")
                        }
                      }

                      else -> {
                        Text(
                          text = "Format ${document.format.displayName} menggunakan spesifikasi timestamp baku tetap untuk menjaga kompatibilitas pemutar video. Jika ingin format timestamp berbeda, Anda dapat mengonversi format saat melakukan Export.",
                          style = MaterialTheme.typography.bodyMedium,
                          color = TextSecondary,
                        )
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ToolPreviewResultCard(
  preview: SubtitleToolPreview,
  onApply: () -> Unit,
  onDiscard: () -> Unit,
) {
  Card(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = DarkSlateElevated),
    border =
      BorderStroke(
        1.5.dp,
        if (preview.hasChanges) ElectricCyan else SubtleBorderNavy,
      ),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = if (preview.hasChanges) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
          contentDescription = null,
          tint = if (preview.hasChanges) ElectricCyan else WarningAmber,
          modifier = Modifier.size(20.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Pratinjau: ${preview.toolName}",
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
          )
          Text(
            text = preview.summary,
            style = MaterialTheme.typography.bodyMedium,
            color = if (preview.hasChanges) ElectricCyan else TextSecondary,
          )
        }
      }

      if (preview.diffRows.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          preview.diffRows.take(15).forEach { diff ->
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = DeepNavyBg,
              border = BorderStroke(1.dp, SubtleBorderNavy),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  text = "Baris #${diff.rowNumber} • ${diff.changeKind}",
                  style = MaterialTheme.typography.labelSmall,
                  color = ElectricCyan,
                )
                Text(
                  text = "Sebelum: ${diff.beforeText}",
                  style = MaterialTheme.typography.bodySmall,
                  color = ErrorCoral.copy(alpha = 0.9f),
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = "Sesudah: ${diff.afterText}",
                  style = MaterialTheme.typography.bodySmall,
                  color = SuccessEmerald,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
          if (preview.diffRows.size > 15) {
            Text(
              text = "...dan ${preview.diffRows.size - 15} perubahan lainnya.",
              style = MaterialTheme.typography.labelSmall,
              color = TextSecondary,
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = onDiscard,
          border = BorderStroke(1.dp, SubtleBorderNavy),
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("tools_discard_preview_button"),
        ) {
          Text("Batalkan", color = TextSecondary)
        }
        Button(
          onClick = onApply,
          enabled = preview.hasChanges,
          colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = TextPrimary),
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("tools_apply_preview_button"),
        ) {
          Text("Terapkan", fontWeight = FontWeight.Bold)
        }
      }
    }
  }
}

@Composable
private fun toolsFieldColors() =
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

@Composable
private fun toolsChipColors() =
  FilterChipDefaults.filterChipColors(
    selectedContainerColor = ElectricBlueContainer,
    selectedLabelColor = ElectricCyan,
    containerColor = NavySurface,
    labelColor = TextSecondary,
  )
