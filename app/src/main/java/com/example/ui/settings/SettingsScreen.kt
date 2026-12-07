package com.example.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.data.preferences.SettingsRepository
import com.example.data.preferences.SubLishSettings
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.DarkSlateCard
import com.example.ui.theme.DeepNavyBg
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.NavySurface
import com.example.ui.theme.SubtleBorderNavy
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
  private val settingsRepository: SettingsRepository,
) : ViewModel() {
  val settings: StateFlow<SubLishSettings> =
    settingsRepository.settingsFlow.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = SubLishSettings(),
    )

  fun updateFontSize(sizeSp: Float) {
    viewModelScope.launch { settingsRepository.setPreviewFontSizeSp(sizeSp) }
  }

  fun updateDefaultSpeed(speed: Float) {
    viewModelScope.launch { settingsRepository.setDefaultPlaybackSpeed(speed) }
  }

  fun updateAutoScroll(enabled: Boolean) {
    viewModelScope.launch { settingsRepository.setAutoScrollToActiveCue(enabled) }
  }

  fun updateHighlightErrors(enabled: Boolean) {
    viewModelScope.launch { settingsRepository.setHighlightCueErrors(enabled) }
  }

  class Factory(private val repository: SettingsRepository) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return SettingsViewModel(repository) as T
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
  viewModel: SettingsViewModel,
  onNavigateBack: () -> Unit,
) {
  val settings by viewModel.settings.collectAsStateWithLifecycle()

  BackHandler { onNavigateBack() }

  Scaffold(
    containerColor = DeepNavyBg,
    contentWindowInsets = WindowInsets.safeDrawing,
    topBar = {
      TopAppBar(
        title = {
          Text(
            text = "Pengaturan",
            style = MaterialTheme.typography.titleLarge,
            color = TextPrimary,
          )
        },
        navigationIcon = {
          IconButton(
            onClick = onNavigateBack,
            modifier = Modifier.size(48.dp).testTag("settings_back_button"),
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
        // Ukuran teks preview subtitle
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = DarkSlateCard),
          border = BorderStroke(1.dp, SubtleBorderNavy),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = "Ukuran Teks Preview Subtitle",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
              )
              Text(
                text = "${settings.previewFontSizeSp.toInt()} sp",
                style = MaterialTheme.typography.labelMedium,
                color = ElectricCyan,
              )
            }

            Slider(
              value = settings.previewFontSizeSp,
              onValueChange = viewModel::updateFontSize,
              valueRange = 12f..24f,
              steps = 5,
              colors =
                SliderDefaults.colors(
                  thumbColor = ElectricCyan,
                  activeTrackColor = ElectricBlue,
                  inactiveTrackColor = SubtleBorderNavy,
                ),
            )

            Surface(
              shape = RoundedCornerShape(10.dp),
              color = DeepNavyBg.copy(alpha = 0.9f),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = "Contoh pratinjau subtitle SubLish",
                fontSize = settings.previewFontSizeSp.sp,
                color = TextPrimary,
                modifier = Modifier.padding(12.dp),
              )
            }
          }
        }

        // Kecepatan default
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = DarkSlateCard),
          border = BorderStroke(1.dp, SubtleBorderNavy),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = "Kecepatan Pemutaran Default",
              style = MaterialTheme.typography.titleMedium,
              color = TextPrimary,
            )
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f).forEach { speed ->
                val selected = settings.defaultPlaybackSpeed == speed
                FilterChip(
                  selected = selected,
                  onClick = { viewModel.updateDefaultSpeed(speed) },
                  label = { Text("${speed}x") },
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
        }

        // Preferensi Editor
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = DarkSlateCard),
          border = BorderStroke(1.dp, SubtleBorderNavy),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            SettingSwitchRow(
              title = "Auto-scroll Daftar Subtitle",
              subtitle = "Ikuti baris subtitle aktif secara otomatis saat pemutaran berjalan.",
              checked = settings.autoScrollToActiveCue,
              onCheckedChange = viewModel::updateAutoScroll,
            )
            SettingSwitchRow(
              title = "Tampilkan Indikator Kesalahan",
              subtitle = "Beri tanda peringatan pada baris dengan timestamp rusak atau kosong.",
              checked = settings.highlightCueErrors,
              onCheckedChange = viewModel::updateHighlightErrors,
            )
          }
        }

        // Info Aplikasi & Format
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = DarkSlateCard),
          border = BorderStroke(1.dp, SubtleBorderNavy),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = "SubLish — Offline Subtitle Studio",
              style = MaterialTheme.typography.titleMedium,
              color = ElectricCyan,
            )
            Text(
              text =
                "• Format penuh: SRT, LRC, WebVTT (.vtt), ASS (.ass), SSA (.ssa), MicroDVD (.sub), SubViewer (.sub)\n• Deteksi bitmap: VobSub (.sub + .idx)\n• Sinkronisasi & Perbaikan: Global Sync, Range Sync, Progressive Sync (2 titik), Auto Repair 10 pemeriksaan\n• Alat & Batch: Batch Processing multi-file, Find & Replace presisi, atur karakter/baris, konversi format & ekspor folder SAF\n• Keamanan file: File sumber asli tidak pernah ditimpa langsung; seluruh perubahan disimpan di salinan kerja internal.",
              style = MaterialTheme.typography.bodyMedium,
              color = TextSecondary,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun SettingSwitchRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
      Text(text = title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
      Text(text = subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      colors =
        SwitchDefaults.colors(
          checkedThumbColor = DeepNavyBg,
          checkedTrackColor = ElectricCyan,
          uncheckedThumbColor = TextSecondary,
          uncheckedTrackColor = NavySurface,
        ),
    )
  }
}
