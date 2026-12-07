package com.example.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.ProjectEntity
import com.example.data.repository.ProjectRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DashboardUiState(
  val latestProject: ProjectEntity? = null,
  val projectHistory: List<ProjectEntity> = emptyList(),
)

class DashboardViewModel(
  private val projectRepository: ProjectRepository,
) : ViewModel() {

  val uiState: StateFlow<DashboardUiState> =
    combine(
        projectRepository.latestProject,
        projectRepository.allProjects,
      ) { latest, all ->
        DashboardUiState(
          latestProject = latest,
          projectHistory = all,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = DashboardUiState(),
      )

  fun deleteProject(project: ProjectEntity) {
    viewModelScope.launch { projectRepository.deleteProject(project) }
  }

  class Factory(private val repository: ProjectRepository) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return DashboardViewModel(repository) as T
    }
  }
}
