package com.example.ui.newproject

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.repository.ProjectRepository
import com.example.data.repository.SubtitleInspectionResult
import com.example.data.repository.ValidatedSubtitleSummary
import com.example.data.saf.MediaFileInfo
import com.example.data.saf.SubtitleFileRaw
import com.example.subtitle.model.SubtitleFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PendingFormatConfirmation(
  val rawFile: SubtitleFileRaw,
  val detectedFormat: SubtitleFormat,
  val candidateFormats: List<SubtitleFormat>,
  val message: String,
)

data class PendingMicroDvdFps(
  val rawFile: SubtitleFileRaw,
  val cueCount: Int,
  val message: String,
)

data class NewProjectUiState(
  val currentStep: Int = 1,
  val isLoadingMedia: Boolean = false,
  val isLoadingSubtitle: Boolean = false,
  val isCreatingProject: Boolean = false,
  val selectedMedia: MediaFileInfo? = null,
  val mediaError: String? = null,
  val selectedSubtitle: ValidatedSubtitleSummary? = null,
  val subtitleError: String? = null,
  val vobSubInfoMessage: String? = null,
  val pendingFormatConfirmation: PendingFormatConfirmation? = null,
  val pendingMicroDvdFps: PendingMicroDvdFps? = null,
  val projectName: String = "",
  val creationError: String? = null,
)

class NewProjectViewModel(
  private val projectRepository: ProjectRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(NewProjectUiState())
  val uiState: StateFlow<NewProjectUiState> = _uiState.asStateFlow()

  fun onMediaSelected(uri: Uri) {
    viewModelScope.launch {
      _uiState.update { it.copy(isLoadingMedia = true, mediaError = null, creationError = null) }
      val result = projectRepository.inspectMedia(uri)
      result.fold(
        onSuccess = { info ->
          _uiState.update { state ->
            val defaultName =
              state.projectName.ifBlank { info.fileName.substringBeforeLast('.') }
            state.copy(
              isLoadingMedia = false,
              selectedMedia = info,
              mediaError = null,
              projectName = defaultName,
              currentStep = maxOf(state.currentStep, 2),
            )
          }
        },
        onFailure = { error ->
          _uiState.update {
            it.copy(
              isLoadingMedia = false,
              selectedMedia = null,
              mediaError = error.message ?: "Gagal membaca file media.",
            )
          }
        },
      )
    }
  }

  fun onSubtitleSelected(uri: Uri) {
    viewModelScope.launch {
      _uiState.update {
        it.copy(
          isLoadingSubtitle = true,
          subtitleError = null,
          vobSubInfoMessage = null,
          pendingFormatConfirmation = null,
          pendingMicroDvdFps = null,
          creationError = null,
        )
      }
      val outcome = projectRepository.inspectSubtitleFile(uri)
      applyInspectionOutcome(outcome)
    }
  }

  fun confirmAmbiguousFormat(chosenFormat: SubtitleFormat) {
    val pending = _uiState.value.pendingFormatConfirmation ?: return
    _uiState.update { it.copy(pendingFormatConfirmation = null, isLoadingSubtitle = true) }
    viewModelScope.launch {
      val outcome =
        withContext(Dispatchers.Default) {
          projectRepository.evaluateRawSubtitle(
            raw = pending.rawFile,
            confirmedFormat = chosenFormat,
          )
        }
      applyInspectionOutcome(outcome)
    }
  }

  fun dismissFormatConfirmation() {
    _uiState.update { it.copy(pendingFormatConfirmation = null) }
  }

  fun confirmMicroDvdFps(fps: Double) {
    val pending = _uiState.value.pendingMicroDvdFps ?: return
    if (fps <= 0.0) {
      _uiState.update {
        it.copy(subtitleError = "Nilai FPS harus lebih besar dari 0 (misal 23.976 atau 25).")
      }
      return
    }
    _uiState.update { it.copy(pendingMicroDvdFps = null, isLoadingSubtitle = true) }
    viewModelScope.launch {
      val outcome =
        withContext(Dispatchers.Default) {
          projectRepository.evaluateRawSubtitle(
            raw = pending.rawFile,
            confirmedFormat = SubtitleFormat.MICRODVD_SUB,
            microDvdFps = fps,
          )
        }
      applyInspectionOutcome(outcome)
    }
  }

  fun dismissMicroDvdFps() {
    _uiState.update { it.copy(pendingMicroDvdFps = null) }
  }

  private fun applyInspectionOutcome(outcome: SubtitleInspectionResult) {
    when (outcome) {
      is SubtitleInspectionResult.Ready -> {
        _uiState.update { state ->
          val suggestedName =
            if (state.projectName.isBlank()) {
              outcome.summary.fileName.substringBeforeLast('.')
            } else {
              state.projectName
            }
          state.copy(
            isLoadingSubtitle = false,
            selectedSubtitle = outcome.summary,
            subtitleError = null,
            vobSubInfoMessage = null,
            pendingFormatConfirmation = null,
            pendingMicroDvdFps = null,
            projectName = suggestedName,
            currentStep = 3,
          )
        }
      }

      is SubtitleInspectionResult.NeedsFormatConfirmation -> {
        _uiState.update {
          it.copy(
            isLoadingSubtitle = false,
            selectedSubtitle = null,
            pendingFormatConfirmation =
              PendingFormatConfirmation(
                rawFile = outcome.rawFile,
                detectedFormat = outcome.detectedFormat,
                candidateFormats = outcome.candidateFormats,
                message = outcome.message,
              ),
          )
        }
      }

      is SubtitleInspectionResult.NeedsMicroDvdFps -> {
        _uiState.update {
          it.copy(
            isLoadingSubtitle = false,
            selectedSubtitle = null,
            pendingMicroDvdFps =
              PendingMicroDvdFps(
                rawFile = outcome.rawFile,
                cueCount = outcome.partialDocument.cues.size,
                message = outcome.message,
              ),
          )
        }
      }

      is SubtitleInspectionResult.UnsupportedVobSub -> {
        _uiState.update {
          it.copy(
            isLoadingSubtitle = false,
            selectedSubtitle = null,
            vobSubInfoMessage = outcome.message,
          )
        }
      }

      is SubtitleInspectionResult.Error -> {
        _uiState.update {
          it.copy(
            isLoadingSubtitle = false,
            selectedSubtitle = null,
            subtitleError = outcome.message,
          )
        }
      }
    }
  }

  fun updateProjectName(name: String) {
    _uiState.update { it.copy(projectName = name) }
  }

  fun createProjectAndOpen(onCreated: (Long) -> Unit) {
    val state = _uiState.value
    val media = state.selectedMedia ?: return
    val subtitle = state.selectedSubtitle ?: return

    viewModelScope.launch {
      _uiState.update { it.copy(isCreatingProject = true, creationError = null) }
      val result =
        projectRepository.createAndSaveProject(
          projectName = state.projectName.trim(),
          media = media,
          subtitle = subtitle,
        )
      result.fold(
        onSuccess = { entity ->
          _uiState.update { it.copy(isCreatingProject = false) }
          onCreated(entity.id)
        },
        onFailure = { error ->
          _uiState.update {
            it.copy(
              isCreatingProject = false,
              creationError = error.message ?: "Gagal membuat salinan kerja proyek.",
            )
          }
        },
      )
    }
  }

  class Factory(private val repository: ProjectRepository) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return NewProjectViewModel(repository) as T
    }
  }
}
