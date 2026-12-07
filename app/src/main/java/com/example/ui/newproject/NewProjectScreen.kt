package com.example.ui.newproject

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.saf.formatFileSizeReadable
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NewProjectScreen(
  viewModel: NewProjectViewModel,
  onNavigateBack: () -> Unit,
  onOpenEditor: (Long) -> Unit,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()

  BackHandler { onNavigateBack() }

  val videoPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) viewModel.onMediaSelected(uri)
    }

  val audioPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) viewModel.onMediaSelected(uri)
    }

  val subtitlePicker =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) viewModel.onSubtitleSelected(uri)
    }

  Scaffold(
    containerColor = DeepNavyBg,
    contentWindowInsets = WindowInsets.safeDrawing,
    topBar = {
      TopAppBar(
        title = {
          Text(
            text = "Buat Proyek Baru",
            style = MaterialTheme.typography.titleLarge,
            color = TextPrimary,
          )
        },
        navigationIcon = {
          IconButton(
            onClick = onNavigateBack,
            modifier = Modifier.size(48.dp).testTag("new_project_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = "Kembali",
              tint = TextPrimary,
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
      Column(
        modifier =
          Modifier.fillMaxSize()
            .widthIn(max = 640.dp)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        // Step Indicator
        StepProgressStrip(
          step1Done = uiState.selectedMedia != null,
          step2Done = uiState.selectedSubtitle != null,
          activeStep = uiState.currentStep,
        )

        // LANGKAH 1: PILIH MEDIA
        WizardSectionCard(
          stepNumber = 1,
          title = stringResource(R.string.step_1_title),
          subtitle = "Pilih file Video atau Audio lokal melalui pemilih file sistem.",
          isCompleted = uiState.selectedMedia != null,
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            OutlinedButton(
              onClick = { videoPicker.launch(arrayOf("video/*")) },
              shape = RoundedCornerShape(12.dp),
              border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.6f)),
              colors =
                ButtonDefaults.outlinedButtonColors(
                  containerColor = ElectricBlueContainer.copy(alpha = 0.45f),
                  contentColor = TextPrimary,
                ),
              contentPadding = PaddingValues(vertical = 12.dp),
              modifier = Modifier.weight(1f).height(48.dp).testTag("pick_video_button"),
            ) {
              Icon(Icons.Rounded.Movie, contentDescription = null, tint = ElectricCyan)
              Spacer(Modifier.width(8.dp))
              Text("Video", style = MaterialTheme.typography.labelLarge)
            }

            OutlinedButton(
              onClick = { audioPicker.launch(arrayOf("audio/*")) },
              shape = RoundedCornerShape(12.dp),
              border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f)),
              colors =
                ButtonDefaults.outlinedButtonColors(
                  containerColor = CyanContainer.copy(alpha = 0.45f),
                  contentColor = TextPrimary,
                ),
              contentPadding = PaddingValues(vertical = 12.dp),
              modifier = Modifier.weight(1f).height(48.dp).testTag("pick_audio_button"),
            ) {
              Icon(Icons.Rounded.Audiotrack, contentDescription = null, tint = ElectricCyan)
              Spacer(Modifier.width(8.dp))
              Text("Audio", style = MaterialTheme.typography.labelLarge)
            }
          }

          if (uiState.isLoadingMedia) {
            LoadingRow("Memeriksa file media...")
          }

          uiState.mediaError?.let { ErrorBanner(it) }

          uiState.selectedMedia?.let { media ->
            SelectedFileBadge(
              title = media.fileName,
              detail =
                "${if (media.isVideo) "Video" else "Audio"} • ${formatFileSizeReadable(media.sizeBytes)} • ${
                  if (media.durationMs > 0L) TimestampFormatter.formatDisplayClock(media.durationMs)
                  else "Durasi terdeteksi saat diputar"
                }",
            )
          }
        }

        // LANGKAH 2: PILIH SUBTITLE
        WizardSectionCard(
          stepNumber = 2,
          title = stringResource(R.string.step_2_title),
          subtitle = "Mendukung SRT, LRC, WebVTT, ASS, SSA, MicroDVD (.sub), SubViewer (.sub), serta deteksi VobSub.",
          isCompleted = uiState.selectedSubtitle != null,
        ) {
          Button(
            onClick = { subtitlePicker.launch(arrayOf("*/*")) },
            shape = RoundedCornerShape(12.dp),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = DarkSlateCard,
                contentColor = ElectricCyan,
              ),
            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.55f)),
            contentPadding = PaddingValues(vertical = 12.dp, horizontal = 16.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pick_subtitle_button"),
          ) {
            Icon(Icons.Rounded.Description, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(
              text = "Pilih File Subtitle (.srt / .lrc / .vtt / .ass / .sub)",
              style = MaterialTheme.typography.labelLarge,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }

          if (uiState.isLoadingSubtitle) {
            LoadingRow("Mendeteksi format, encoding, dan membaca subtitle...")
          }

          uiState.vobSubInfoMessage?.let { vobMsg ->
            VobSubInfoBanner(vobMsg)
          }

          uiState.subtitleError?.let { ErrorBanner(it) }

          uiState.selectedSubtitle?.let { sub ->
            val fpsTag = sub.document.microDvdFps?.let { " • ${it} FPS" } ?: ""
            SelectedFileBadge(
              title = sub.fileName,
              detail =
                "${sub.format.displayName}$fpsTag • ${sub.document.originalEncoding} • ${formatFileSizeReadable(sub.sizeBytes)} • ${sub.document.cues.size} baris",
            )
          }
        }

        // LANGKAH 3: VALIDASI & RINGKASAN FILE
        val media = uiState.selectedMedia
        val sub = uiState.selectedSubtitle
        if (media != null && sub != null) {
          WizardSectionCard(
            stepNumber = 3,
            title = stringResource(R.string.step_3_title),
            subtitle = "Periksa ringkasan file sebelum membuka Editor Subtitle.",
            isCompleted = true,
          ) {
            OutlinedTextField(
              value = uiState.projectName,
              onValueChange = viewModel::updateProjectName,
              label = { Text("Nama Proyek") },
              singleLine = true,
              colors =
                OutlinedTextFieldDefaults.colors(
                  focusedBorderColor = ElectricCyan,
                  unfocusedBorderColor = SubtleBorderNavy,
                  focusedLabelColor = ElectricCyan,
                  unfocusedLabelColor = TextSecondary,
                  focusedTextColor = TextPrimary,
                  unfocusedTextColor = TextPrimary,
                ),
              modifier = Modifier.fillMaxWidth().testTag("project_name_input"),
            )

            Surface(
              shape = RoundedCornerShape(12.dp),
              color = NavySurface,
              border = BorderStroke(1.dp, SubtleBorderNavy),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                ValidationInfoRow("File Media", media.fileName)
                ValidationInfoRow(
                  "Ukuran & Durasi",
                  "${formatFileSizeReadable(media.sizeBytes)} • ${
                    if (media.durationMs > 0L) TimestampFormatter.formatDisplayClock(media.durationMs)
                    else "-"
                  }",
                )
                HorizontalDivider(color = SubtleBorderNavy)
                ValidationInfoRow("File Subtitle", sub.fileName)
                ValidationInfoRow("Format Subtitle", sub.format.displayName)
                ValidationInfoRow("Ukuran Subtitle", formatFileSizeReadable(sub.sizeBytes))
                ValidationInfoRow("Jumlah Baris", "${sub.document.cues.size} baris")
                if (sub.document.lrcMetadata.isNotEmpty()) {
                  ValidationInfoRow(
                    "Metadata LRC",
                    "${sub.document.lrcMetadata.size} tag dipertahankan",
                  )
                }
              }
            }

            if (sub.document.totalIssueCount > 0) {
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = WarningContainerDark,
                border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.padding(10.dp),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = WarningAmber,
                    modifier = Modifier.size(18.dp),
                  )
                  Text(
                    text =
                      "Ditemukan ${sub.document.totalIssueCount} baris dengan peringatan format. Data mentah tetap dipertahankan dan akan ditandai di editor.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary,
                  )
                }
              }
            }

            uiState.creationError?.let { ErrorBanner(it) }

            Button(
              onClick = { viewModel.createProjectAndOpen(onOpenEditor) },
              enabled = !uiState.isCreatingProject,
              shape = RoundedCornerShape(14.dp),
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = ElectricBlue,
                  contentColor = TextPrimary,
                ),
              modifier = Modifier.fillMaxWidth().height(52.dp).testTag("open_editor_button"),
            ) {
              if (uiState.isCreatingProject) {
                CircularProgressIndicator(
                  color = TextPrimary,
                  strokeWidth = 2.dp,
                  modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text("Menyiapkan Salinan Kerja...")
              } else {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                  text = stringResource(R.string.btn_open_editor),
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                )
              }
            }
          }
        }
      }
    }
  }

  // Dialog konfirmasi jika format subtitle ambigu atau ekstensi bertentangan dengan struktur isi
  uiState.pendingFormatConfirmation?.let { pending ->
    FormatConfirmationDialog(
      pending = pending,
      onConfirmFormat = viewModel::confirmAmbiguousFormat,
      onDismiss = viewModel::dismissFormatConfirmation,
    )
  }

  // Dialog penentuan FPS wajib jika MicroDVD (.sub) tidak menyertakan FPS di file
  uiState.pendingMicroDvdFps?.let { pending ->
    MicroDvdFpsPromptDialog(
      pending = pending,
      onConfirmFps = viewModel::confirmMicroDvdFps,
      onDismiss = viewModel::dismissMicroDvdFps,
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FormatConfirmationDialog(
  pending: PendingFormatConfirmation,
  onConfirmFormat: (SubtitleFormat) -> Unit,
  onDismiss: () -> Unit,
) {
  val choices =
    remember(pending) {
      val list = pending.candidateFormats.ifEmpty {
        listOf(
          SubtitleFormat.SRT,
          SubtitleFormat.VTT,
          SubtitleFormat.ASS,
          SubtitleFormat.SSA,
          SubtitleFormat.LRC,
          SubtitleFormat.SUBVIEWER_SUB,
          SubtitleFormat.MICRODVD_SUB,
        )
      }
      list.filter { it.isEditableFormat }.distinct()
    }
  var selected by remember(pending) {
    mutableStateOf(
      pending.detectedFormat.takeIf { it.isEditableFormat } ?: choices.firstOrNull() ?: SubtitleFormat.SRT
    )
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = DarkSlateElevated,
    titleContentColor = TextPrimary,
    textContentColor = TextSecondary,
    title = { Text("Konfirmasi Format Subtitle") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = pending.message,
          style = MaterialTheme.typography.bodyMedium,
          color = TextPrimary,
        )
        Text(
          text = "Pilih format yang sesuai agar parser yang tepat digunakan:",
          style = MaterialTheme.typography.labelMedium,
          color = ElectricCyan,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          choices.forEach { fmt ->
            FilterChip(
              selected = selected == fmt,
              onClick = { selected = fmt },
              label = { Text(fmt.displayName) },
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
    },
    confirmButton = {
      Button(
        onClick = { onConfirmFormat(selected) },
        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = TextPrimary),
        modifier = Modifier.testTag("confirm_ambiguous_format_button"),
      ) {
        Text("Gunakan ${selected.name}")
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
private fun MicroDvdFpsPromptDialog(
  pending: PendingMicroDvdFps,
  onConfirmFps: (Double) -> Unit,
  onDismiss: () -> Unit,
) {
  var fpsInput by remember(pending) { mutableStateOf("") }
  val presets = listOf("23.976", "24.0", "25.0", "29.97", "30.0")

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = DarkSlateElevated,
    titleContentColor = TextPrimary,
    textContentColor = TextSecondary,
    title = { Text("Tentukan FPS MicroDVD (.sub)", color = WarningAmber) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "${pending.message} (${pending.cueCount} baris frame terdeteksi).",
          style = MaterialTheme.typography.bodyMedium,
          color = TextPrimary,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          presets.forEach { preset ->
            FilterChip(
              selected = fpsInput == preset,
              onClick = { fpsInput = preset },
              label = { Text("$preset FPS") },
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
        OutlinedTextField(
          value = fpsInput,
          onValueChange = { fpsInput = it },
          label = { Text("FPS Video (contoh: 23.976 atau 25)") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedBorderColor = ElectricCyan,
              unfocusedBorderColor = SubtleBorderNavy,
              focusedLabelColor = ElectricCyan,
              unfocusedLabelColor = TextSecondary,
              focusedTextColor = TextPrimary,
              unfocusedTextColor = TextPrimary,
            ),
          modifier = Modifier.fillMaxWidth().testTag("microdvd_fps_input"),
        )
      }
    },
    confirmButton = {
      val parsed = fpsInput.trim().replace(',', '.').toDoubleOrNull()
      Button(
        onClick = { if (parsed != null && parsed > 0.0) onConfirmFps(parsed) },
        enabled = parsed != null && parsed > 0.0,
        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = TextPrimary),
        modifier = Modifier.testTag("confirm_microdvd_fps_button"),
      ) {
        Text("Terapkan FPS")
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
private fun VobSubInfoBanner(message: String) {
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = WarningContainerDark,
    border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.65f)),
    modifier = Modifier.fillMaxWidth().testTag("vobsub_info_banner"),
  ) {
    Row(
      modifier = Modifier.padding(10.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = Icons.Rounded.Image,
        contentDescription = "Subtitle Bitmap VobSub",
        tint = WarningAmber,
        modifier = Modifier.size(20.dp),
      )
      Text(text = message, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
    }
  }
}

@Composable
private fun StepProgressStrip(step1Done: Boolean, step2Done: Boolean, activeStep: Int) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    StepPill("1. Media", done = step1Done, active = activeStep == 1, modifier = Modifier.weight(1f))
    StepPill(
      "2. Subtitle",
      done = step2Done,
      active = activeStep == 2,
      modifier = Modifier.weight(1f),
    )
    StepPill(
      "3. Validasi",
      done = step1Done && step2Done,
      active = activeStep == 3,
      modifier = Modifier.weight(1f),
    )
  }
}

@Composable
private fun StepPill(
  label: String,
  done: Boolean,
  active: Boolean,
  modifier: Modifier = Modifier,
) {
  val bg =
    when {
      done -> CyanContainer
      active -> ElectricBlueContainer
      else -> DarkSlateCard
    }
  val border =
    when {
      done -> ElectricCyan.copy(alpha = 0.7f)
      active -> ElectricBlue
      else -> SubtleBorderNavy
    }
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = bg,
    border = BorderStroke(1.dp, border),
    modifier = modifier,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = if (done || active) TextPrimary else TextMuted,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
    )
  }
}

@Composable
private fun WizardSectionCard(
  stepNumber: Int,
  title: String,
  subtitle: String,
  isCompleted: Boolean,
  content: @Composable () -> Unit,
) {
  Card(
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = DarkSlateCard),
    border =
      BorderStroke(
        1.dp,
        if (isCompleted) ElectricCyan.copy(alpha = 0.45f) else SubtleBorderNavy,
      ),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Box(
          modifier =
            Modifier.size(28.dp)
              .clip(CircleShape)
              .background(if (isCompleted) SuccessEmerald else ElectricBlue),
          contentAlignment = Alignment.Center,
        ) {
          if (isCompleted) {
            Icon(
              Icons.Rounded.CheckCircle,
              contentDescription = "Selesai",
              tint = DeepNavyBg,
              modifier = Modifier.size(18.dp),
            )
          } else {
            Text(
              text = stepNumber.toString(),
              style = MaterialTheme.typography.labelLarge,
              color = TextPrimary,
            )
          }
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(text = title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
          Text(text = subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
      }
      content()
    }
  }
}

@Composable
private fun SelectedFileBadge(title: String, detail: String) {
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = NavySurface,
    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.35f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = Icons.Rounded.CheckCircle,
        contentDescription = null,
        tint = SuccessEmerald,
        modifier = Modifier.size(20.dp),
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          style = MaterialTheme.typography.labelLarge,
          color = TextPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = detail,
          style = MaterialTheme.typography.labelSmall,
          color = ElectricCyan,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
private fun ValidationInfoRow(label: String, value: String) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(text = label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
    Spacer(Modifier.width(12.dp))
    Text(
      text = value,
      style = MaterialTheme.typography.labelMedium,
      color = TextPrimary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f, fill = false),
    )
  }
}

@Composable
private fun LoadingRow(message: String) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    CircularProgressIndicator(
      color = ElectricCyan,
      strokeWidth = 2.dp,
      modifier = Modifier.size(18.dp),
    )
    Text(text = message, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
  }
}

@Composable
private fun ErrorBanner(message: String) {
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = ErrorContainerDark,
    border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.6f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(10.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = Icons.Rounded.ErrorOutline,
        contentDescription = "Kesalahan",
        tint = ErrorCoral,
        modifier = Modifier.size(18.dp),
      )
      Text(text = message, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
    }
  }
}
