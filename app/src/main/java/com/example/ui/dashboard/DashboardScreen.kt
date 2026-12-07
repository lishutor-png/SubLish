package com.example.ui.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DynamicFeed
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.ProjectEntity
import com.example.subtitle.parser.TimestampFormatter
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.DarkSlateCard
import com.example.ui.theme.DarkSlateElevated
import com.example.ui.theme.DeepNavyBg
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.SubtleBorderNavy
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DashboardScreen(
  viewModel: DashboardViewModel,
  onStartNewProject: () -> Unit,
  onOpenProject: (Long) -> Unit,
  onOpenBatchProcessing: () -> Unit,
  onOpenSettings: () -> Unit,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  var projectToDelete by remember { mutableStateOf<ProjectEntity?>(null) }

  Scaffold(
    containerColor = DeepNavyBg,
    contentWindowInsets = WindowInsets.safeDrawing,
  ) { innerPadding ->
    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(
            Brush.verticalGradient(
              colors = listOf(DeepNavyBg, ColorGradientMid, DeepNavyBg),
            )
          )
          .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 640.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        // Header: Logo, nama SubLish, dan tombol Pengaturan
        item {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Surface(
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f)),
                color = DarkSlateCard,
                modifier = Modifier.size(48.dp),
              ) {
                Image(
                  painter = painterResource(id = R.drawable.ic_sublish_icon_1796550007151),
                  contentDescription = "Logo SubLish",
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)),
                )
              }
              Column {
                Text(
                  text = stringResource(R.string.app_name),
                  style = MaterialTheme.typography.headlineMedium,
                  color = TextPrimary,
                )
                Text(
                  text = stringResource(R.string.app_tagline),
                  style = MaterialTheme.typography.bodyMedium,
                  color = ElectricCyan,
                )
              }
            }

            IconButton(
              onClick = onOpenSettings,
              modifier = Modifier.size(48.dp).testTag("settings_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Settings,
                contentDescription = stringResource(R.string.btn_settings),
                tint = TextSecondary,
              )
            }
          }
        }

        // Aksi Utama: Mulai Proyek & Buka Proyek Terakhir
        item {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
              onClick = onStartNewProject,
              shape = RoundedCornerShape(14.dp),
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = ElectricBlue,
                  contentColor = TextPrimary,
                ),
              contentPadding = PaddingValues(vertical = 15.dp, horizontal = 18.dp),
              modifier = Modifier.fillMaxWidth().height(54.dp).testTag("start_project_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
              )
              Spacer(Modifier.width(8.dp))
              Text(
                text = stringResource(R.string.btn_start_project),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
              )
            }

            val latest = uiState.latestProject
            OutlinedButton(
              onClick = { if (latest != null) onOpenProject(latest.id) },
              enabled = latest != null,
              shape = RoundedCornerShape(14.dp),
              border =
                BorderStroke(
                  1.dp,
                  if (latest != null) ElectricCyan.copy(alpha = 0.5f) else SubtleBorderNavy,
                ),
              colors =
                ButtonDefaults.outlinedButtonColors(
                  containerColor = DarkSlateCard,
                  contentColor = TextPrimary,
                  disabledContainerColor = DarkSlateCard.copy(alpha = 0.55f),
                  disabledContentColor = TextMuted,
                ),
              contentPadding = PaddingValues(vertical = 12.dp, horizontal = 16.dp),
              modifier = Modifier.fillMaxWidth().testTag("open_latest_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = if (latest != null) ElectricCyan else TextMuted,
                modifier = Modifier.size(20.dp),
              )
              Spacer(Modifier.width(10.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = stringResource(R.string.btn_open_latest),
                  style = MaterialTheme.typography.labelLarge,
                )
                Text(
                  text =
                    if (latest != null) {
                      "${latest.projectName} • ${latest.subtitleFormat} • ${latest.cueCount} baris"
                    } else {
                      "Belum ada proyek tersimpan"
                    },
                  style = MaterialTheme.typography.bodyMedium,
                  color = if (latest != null) TextSecondary else TextMuted,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }

            OutlinedButton(
              onClick = onOpenBatchProcessing,
              shape = RoundedCornerShape(14.dp),
              border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.55f)),
              colors =
                ButtonDefaults.outlinedButtonColors(
                  containerColor = DarkSlateCard,
                  contentColor = TextPrimary,
                ),
              contentPadding = PaddingValues(vertical = 12.dp, horizontal = 16.dp),
              modifier = Modifier.fillMaxWidth().testTag("open_batch_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.DynamicFeed,
                contentDescription = null,
                tint = ElectricCyan,
                modifier = Modifier.size(20.dp),
              )
              Spacer(Modifier.width(10.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = stringResource(R.string.btn_batch_processing),
                  style = MaterialTheme.typography.labelLarge,
                )
                Text(
                  text = "Sinkronkan, perbaiki & ekspor banyak file subtitle sekaligus",
                  style = MaterialTheme.typography.bodyMedium,
                  color = TextSecondary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }

        // Judul Riwayat Proyek
        item {
          Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.History,
                contentDescription = null,
                tint = ElectricCyan,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = stringResource(R.string.label_project_history),
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary,
              )
            }
            if (uiState.projectHistory.isNotEmpty()) {
              Text(
                text = "${uiState.projectHistory.size} proyek",
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary,
              )
            }
          }
        }

        if (uiState.projectHistory.isEmpty()) {
          item {
            Card(
              shape = RoundedCornerShape(16.dp),
              colors = CardDefaults.cardColors(containerColor = DarkSlateCard),
              border = BorderStroke(1.dp, SubtleBorderNavy),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Box(
                  modifier =
                    Modifier.size(48.dp)
                      .clip(CircleShape)
                      .background(ElectricBlueContainer.copy(alpha = 0.6f)),
                  contentAlignment = Alignment.Center,
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Subtitles,
                    contentDescription = null,
                    tint = ElectricCyan,
                    modifier = Modifier.size(24.dp),
                  )
                }
                Text(
                  text = stringResource(R.string.empty_history_title),
                  style = MaterialTheme.typography.titleMedium,
                  color = TextPrimary,
                )
                Text(
                  text = stringResource(R.string.empty_history_subtitle),
                  style = MaterialTheme.typography.bodyMedium,
                  color = TextSecondary,
                )
              }
            }
          }
        } else {
          items(uiState.projectHistory, key = { it.id }) { project ->
            ProjectHistoryCard(
              project = project,
              onClick = { onOpenProject(project.id) },
              onDeleteClick = { projectToDelete = project },
            )
          }
        }
      }
    }
  }

  projectToDelete?.let { target ->
    AlertDialog(
      onDismissRequest = { projectToDelete = null },
      containerColor = DarkSlateElevated,
      titleContentColor = TextPrimary,
      textContentColor = TextSecondary,
      title = { Text("Hapus Proyek?") },
      text = {
        Text(
          "Proyek \"${target.projectName}\" akan dihapus dari riwayat. File media dan subtitle asli Anda tetap aman dan tidak disentuh."
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            viewModel.deleteProject(target)
            projectToDelete = null
          }
        ) {
          Text("Hapus", color = ErrorCoral)
        }
      },
      dismissButton = {
        TextButton(onClick = { projectToDelete = null }) {
          Text("Batal", color = TextSecondary)
        }
      },
    )
  }
}

@Composable
private fun ProjectHistoryCard(
  project: ProjectEntity,
  onClick: () -> Unit,
  onDeleteClick: () -> Unit,
) {
  val isLrc = project.subtitleFormat.equals("LRC", ignoreCase = true)
  Card(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = DarkSlateCard),
    border = BorderStroke(1.dp, SubtleBorderNavy),
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(14.dp))
        .clickable(onClick = onClick)
        .testTag("history_project_${project.id}"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier =
          Modifier.size(42.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(if (isLrc) CyanContainer else ElectricBlueContainer),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = if (project.isVideo) Icons.Rounded.Movie else Icons.Rounded.Audiotrack,
          contentDescription = if (project.isVideo) "Video" else "Audio",
          tint = if (isLrc) ElectricCyan else ElectricBlue,
          modifier = Modifier.size(22.dp),
        )
      }

      Spacer(Modifier.width(12.dp))

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = project.projectName,
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
          )
          Surface(
            color = if (isLrc) CyanContainer else ElectricBlueContainer,
            shape = RoundedCornerShape(6.dp),
          ) {
            Text(
              text = project.subtitleFormat,
              style = MaterialTheme.typography.labelSmall,
              color = if (isLrc) ElectricCyan else TextPrimary,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }
          if (project.warningCount > 0) {
            Icon(
              imageVector = Icons.Rounded.WarningAmber,
              contentDescription = "${project.warningCount} peringatan",
              tint = WarningAmber,
              modifier = Modifier.size(16.dp),
            )
          }
        }

        Text(
          text = project.mediaFileName,
          style = MaterialTheme.typography.bodyMedium,
          color = TextSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )

        Row(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "${project.cueCount} baris",
            style = MaterialTheme.typography.labelSmall,
            color = ElectricCyan,
          )
          project.microDvdFps?.let { fps ->
            Text(
              text = "${fps}fps",
              style = MaterialTheme.typography.labelSmall,
              color = TextSecondary,
            )
          }
          if (project.mediaDurationMs > 0L) {
            Text(
              text = TimestampFormatter.formatDisplayClock(project.mediaDurationMs),
              style = MaterialTheme.typography.labelSmall,
              color = TextMuted,
            )
          }
          Text(
            text = formatTimestampShort(project.lastEditedAt),
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
          )
        }
        if (project.lastWorkStatus.isNotBlank()) {
          Text(
            text = project.lastWorkStatus,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      IconButton(
        onClick = onDeleteClick,
        modifier = Modifier.size(48.dp).testTag("delete_project_${project.id}"),
      ) {
        Icon(
          imageVector = Icons.Rounded.DeleteOutline,
          contentDescription = "Hapus proyek",
          tint = TextMuted,
        )
      }
    }
  }
}

private val ColorGradientMid = androidx.compose.ui.graphics.Color(0xFF0A1226)

private fun formatTimestampShort(epochMs: Long): String {
  val diff = System.currentTimeMillis() - epochMs
  return when {
    diff < 60_000L -> "Baru saja"
    diff < 3_600_000L -> "${diff / 60_000L} mnt lalu"
    diff < 86_400_000L -> "${diff / 3_600_000L} jam lalu"
    else -> SimpleDateFormat("dd MMM", Locale.forLanguageTag("id-ID")).format(Date(epochMs))
  }
}
