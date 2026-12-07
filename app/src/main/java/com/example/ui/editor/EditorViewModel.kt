package com.example.ui.editor

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.ProjectEntity
import com.example.data.local.ProjectHistoryCodec
import com.example.data.local.ProjectHistoryEntry
import com.example.data.preferences.SettingsRepository
import com.example.data.preferences.SubLishSettings
import com.example.data.repository.ProjectRepository
import com.example.subtitle.editor.AutoRepairPreview
import com.example.subtitle.editor.AutoRepairReport
import com.example.subtitle.editor.LongSubtitleReport
import com.example.subtitle.editor.ProgressiveAnchor
import com.example.subtitle.editor.ProgressiveCalculationResult
import com.example.subtitle.editor.ProgressiveSyncEngine
import com.example.subtitle.editor.SubtitleAutoRepairEngine
import com.example.subtitle.editor.SubtitleFormatConverter
import com.example.subtitle.editor.SubtitleOperations
import com.example.subtitle.editor.SubtitleToolPreview
import com.example.subtitle.editor.SubtitleToolsEngine
import com.example.subtitle.editor.SyncPreviewSummary
import com.example.subtitle.editor.ValidationReport
import com.example.subtitle.model.SubtitleCue
import com.example.subtitle.model.SubtitleDocument
import com.example.subtitle.model.SubtitleFormat
import com.example.subtitle.parser.TimestampFormatter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface EditorLoadState {
  data object Loading : EditorLoadState

  data class Ready(val project: ProjectEntity) : EditorLoadState

  data class Error(val message: String) : EditorLoadState
}

data class UndoEntry(
  val document: SubtitleDocument,
  val actionLabel: String,
)

data class PendingSyncAction(
  val isGlobal: Boolean,
  val startRow: Int,
  val endRow: Int,
  val deltaMs: Long,
  val negativeCount: Int,
)

data class PendingProgressiveSyncAction(
  val anchor1: ProgressiveAnchor,
  val anchor2: ProgressiveAnchor,
  val startRow: Int,
  val endRow: Int,
  val negativeCount: Int,
)

data class EditorUiState(
  val loadState: EditorLoadState = EditorLoadState.Loading,
  val document: SubtitleDocument? = null,
  val validationReport: ValidationReport = ValidationReport(),
  val selectedCueId: String? = null,
  val undoStack: List<UndoEntry> = emptyList(),
  val redoStack: List<UndoEntry> = emptyList(),
  val hasUnsavedChanges: Boolean = false,
  val isMediaAccessible: Boolean = true,
  val isSubtitleSourceAccessible: Boolean = true,
  val playerError: String? = null,
  val statusMessage: String? = null,
  val pendingOverwriteUri: Uri? = null,
  val pendingNegativeSync: PendingSyncAction? = null,
  val pendingNegativeProgressiveSync: PendingProgressiveSyncAction? = null,
  val isSavingOrExporting: Boolean = false,
  // Pencarian & Find-Replace
  val isSearchVisible: Boolean = false,
  val searchQuery: String = "",
  val replaceQuery: String = "",
  val searchIgnoreCase: Boolean = true,
  val matchingCueIds: List<String> = emptyList(),
  val activeMatchIndex: Int = -1,
  // Auto Repair (Phase 4)
  val autoRepairReport: AutoRepairReport? = null,
  val autoRepairPreview: AutoRepairPreview? = null,
  val selectedRepairIssueIds: Set<String> = emptySet(),
  val pendingExportLossWarnings: List<String> = emptyList(),
  // Subtitle Tools & Pengelolaan Proyek (Phase 5)
  val activeToolPreview: SubtitleToolPreview? = null,
  val longSubtitleReport: LongSubtitleReport? = null,
  val syncHistory: List<ProjectHistoryEntry> = emptyList(),
  val repairHistory: List<ProjectHistoryEntry> = emptyList(),
  val lastWorkStatus: String = "Siap diedit",
  val exportTargetFormat: SubtitleFormat? = null,
  val exportTargetMicroDvdFps: Double? = null,
) {
  val canUndo: Boolean
    get() = undoStack.isNotEmpty()

  val canRedo: Boolean
    get() = redoStack.isNotEmpty()

  val selectedCue: SubtitleCue?
    get() = document?.cues?.firstOrNull { it.id == selectedCueId }

  val selectedCueIndex: Int
    get() = document?.cues?.indexOfFirst { it.id == selectedCueId } ?: -1

  val canMergeSelectedWithNext: Boolean
    get() {
      val doc = document ?: return false
      val idx = selectedCueIndex
      return idx >= 0 && idx < doc.cues.lastIndex
    }
}

class EditorViewModel(
  private val projectId: Long,
  private val projectRepository: ProjectRepository,
  settingsRepository: SettingsRepository,
) : ViewModel() {

  companion object {
    private const val DEFAULT_MAX_HISTORY = 60
    private const val LARGE_FILE_MAX_HISTORY = 15
    private const val LARGE_FILE_CUE_THRESHOLD = 2000
  }

  private fun maxHistoryFor(document: SubtitleDocument): Int =
    if (document.cues.size >= LARGE_FILE_CUE_THRESHOLD) LARGE_FILE_MAX_HISTORY
    else DEFAULT_MAX_HISTORY

  private val _uiState = MutableStateFlow(EditorUiState())
  val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

  val settings: StateFlow<SubLishSettings> =
    settingsRepository.settingsFlow.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = SubLishSettings(),
    )

  init {
    loadProject()
  }

  fun loadProject() {
    viewModelScope.launch {
      _uiState.update { it.copy(loadState = EditorLoadState.Loading, playerError = null) }
      val result = projectRepository.loadProjectSession(projectId)
      result.fold(
        onSuccess = { session ->
          val report = SubtitleOperations.validateDocument(session.document)
          val syncHist = ProjectHistoryCodec.parse(session.project.syncHistoryJson)
          val repairHist = ProjectHistoryCodec.parse(session.project.repairHistoryJson)
          _uiState.update {
            it.copy(
              loadState = EditorLoadState.Ready(session.project),
              document = session.document,
              validationReport = report,
              selectedCueId = session.document.cues.firstOrNull()?.id,
              undoStack = emptyList(),
              redoStack = emptyList(),
              hasUnsavedChanges = false,
              isMediaAccessible = session.isMediaAccessible,
              isSubtitleSourceAccessible = session.isSubtitleSourceAccessible,
              syncHistory = syncHist,
              repairHistory = repairHist,
              lastWorkStatus = session.project.lastWorkStatus,
              exportTargetFormat = session.document.format,
              exportTargetMicroDvdFps = session.document.microDvdFps,
              playerError =
                if (!session.isMediaAccessible) {
                  "Izin akses media dicabut atau file tidak ditemukan. Pilih ulang file media untuk memutar."
                } else null,
            )
          }
        },
        onFailure = { error ->
          _uiState.update {
            it.copy(
              loadState =
                EditorLoadState.Error(
                  error.message ?: "Gagal membuka proyek subtitle."
                )
            )
          }
        },
      )
    }
  }

  fun selectCue(cueId: String) {
    _uiState.update { it.copy(selectedCueId = cueId) }
  }

  fun onPlayerError(message: String) {
    _uiState.update { it.copy(playerError = message) }
  }

  fun clearStatusMessage() {
    _uiState.update { it.copy(statusMessage = null) }
  }

  fun relinkMedia(uri: Uri) {
    val project = (_uiState.value.loadState as? EditorLoadState.Ready)?.project ?: return
    viewModelScope.launch {
      projectRepository
        .relinkMediaUri(project, uri)
        .fold(
          onSuccess = { updated ->
            _uiState.update {
              it.copy(
                loadState = EditorLoadState.Ready(updated),
                isMediaAccessible = true,
                playerError = null,
                statusMessage = "File media berhasil ditautkan ulang.",
              )
            }
          },
          onFailure = { err ->
            _uiState.update {
              it.copy(playerError = err.message ?: "Gagal menautkan ulang media.")
            }
          },
        )
    }
  }

  fun relinkSubtitleSource(uri: Uri) {
    val project = (_uiState.value.loadState as? EditorLoadState.Ready)?.project ?: return
    viewModelScope.launch {
      projectRepository
        .relinkSubtitleSourceUri(project, uri)
        .fold(
          onSuccess = { updated ->
            _uiState.update {
              it.copy(
                loadState = EditorLoadState.Ready(updated),
                isSubtitleSourceAccessible = true,
                statusMessage = "File sumber subtitle berhasil ditautkan ulang.",
              )
            }
          },
          onFailure = { err ->
            _uiState.update {
              it.copy(statusMessage = err.message ?: "Gagal menautkan ulang file subtitle.")
            }
          },
        )
    }
  }

  fun renameProject(newName: String) {
    val project = (_uiState.value.loadState as? EditorLoadState.Ready)?.project ?: return
    viewModelScope.launch {
      projectRepository
        .renameProject(project, newName)
        .fold(
          onSuccess = { updated ->
            _uiState.update {
              it.copy(
                loadState = EditorLoadState.Ready(updated),
                statusMessage = "Nama proyek diperbarui menjadi \"${updated.projectName}\".",
              )
            }
          },
          onFailure = { err ->
            _uiState.update {
              it.copy(statusMessage = err.message ?: "Gagal mengganti nama proyek.")
            }
          },
        )
    }
  }

  fun updateCue(
    cueId: String,
    newStartMs: Long,
    newEndMs: Long?,
    newText: String,
  ) {
    val currentDoc = _uiState.value.document ?: return
    val oldCue = currentDoc.cues.firstOrNull { it.id == cueId } ?: return

    val updatedCues =
      currentDoc.cues.map { cue ->
        if (cue.id == cueId) {
          val safeStart = newStartMs.coerceAtLeast(0L)
          val safeEnd =
            if (currentDoc.format.usesIntervalTimestamps) {
              (newEndMs ?: (safeStart + 1000L)).coerceAtLeast(safeStart)
            } else null

          val stillHasError = newText.isBlank()
          cue.copy(
            startTimeMs = safeStart,
            endTimeMs = safeEnd,
            text = newText,
            rawTimestampTag =
              if (currentDoc.format == SubtitleFormat.LRC) {
                cue.rawTimestampTag ?: "[edited]"
              } else cue.rawTimestampTag,
            hasError = stillHasError,
            errorMessage = if (stillHasError) "Teks subtitle kosong." else null,
          )
        } else {
          cue
        }
      }

    val finalCues =
      if (currentDoc.format == SubtitleFormat.LRC) {
        updatedCues
          .sortedWith(compareBy<SubtitleCue> { it.startTimeMs }.thenBy { it.originalIndex })
          .mapIndexed { idx, cue -> cue.copy(originalIndex = idx + 1) }
      } else {
        updatedCues
      }

    val timeChanged = oldCue.startTimeMs != newStartMs || oldCue.endTimeMs != newEndMs
    val textChanged = oldCue.text != newText
    val label =
      when {
        textChanged && timeChanged -> "Edit Teks & Waktu"
        timeChanged -> "Edit Timestamp"
        else -> "Edit Teks"
      }
    commitDocumentChange(
      newDoc = currentDoc.copy(cues = finalCues),
      actionLabel = label,
      workStatus = "Diedit ($label)",
    )
  }

  // --- Operasi Editor Phase 2: Tambah, Hapus, Pecah, Gabung ---

  fun addNewCueAfterSelection(): String? {
    val state = _uiState.value
    val doc = state.document ?: return null
    val (newDoc, newId) = SubtitleOperations.addCueAfter(doc, state.selectedCueId)
    commitDocumentChange(
      newDoc = newDoc,
      actionLabel = "Tambah Baris",
      newSelectedCueId = newId,
      workStatus = "Baris baru ditambahkan",
    )
    _uiState.update { it.copy(statusMessage = "Baris baru ditambahkan.") }
    return newId
  }

  fun deleteSelectedCue() {
    val state = _uiState.value
    val doc = state.document ?: return
    val targetId = state.selectedCueId ?: return
    val (newDoc, nextId) = SubtitleOperations.deleteCue(doc, targetId)
    commitDocumentChange(
      newDoc = newDoc,
      actionLabel = "Hapus Baris",
      newSelectedCueId = nextId,
      workStatus = "Baris dihapus",
    )
    _uiState.update { it.copy(statusMessage = "Baris dihapus.") }
  }

  fun splitSelectedCue(firstText: String, secondText: String, splitTimeMs: Long) {
    val state = _uiState.value
    val doc = state.document ?: return
    val targetId = state.selectedCueId ?: return
    val (newDoc, focusId) =
      SubtitleOperations.splitCue(
        document = doc,
        cueId = targetId,
        firstText = firstText,
        secondText = secondText,
        splitTimeMs = splitTimeMs,
      )
    commitDocumentChange(
      newDoc = newDoc,
      actionLabel = "Pecah Baris",
      newSelectedCueId = focusId,
      workStatus = "Baris dipecah",
    )
    _uiState.update { it.copy(statusMessage = "Baris subtitle berhasil dipecah menjadi dua.") }
  }

  fun mergeSelectedWithNext() {
    val state = _uiState.value
    val doc = state.document ?: return
    val targetId = state.selectedCueId ?: return
    if (!state.canMergeSelectedWithNext) return
    val newDoc = SubtitleOperations.mergeWithNext(doc, targetId)
    commitDocumentChange(
      newDoc = newDoc,
      actionLabel = "Gabung Baris",
      workStatus = "Dua baris digabungkan",
    )
    _uiState.update { it.copy(statusMessage = "Dua baris berhasil digabungkan.") }
  }

  // --- Pencarian & Find & Replace ---

  fun toggleSearchBar() {
    _uiState.update { state ->
      val nextVisible = !state.isSearchVisible
      if (!nextVisible) {
        state.copy(
          isSearchVisible = false,
          matchingCueIds = emptyList(),
          activeMatchIndex = -1,
        )
      } else {
        val matches =
          state.document?.let {
            SubtitleOperations.findMatchingCueIds(it, state.searchQuery, state.searchIgnoreCase)
          } ?: emptyList()
        state.copy(
          isSearchVisible = true,
          matchingCueIds = matches,
          activeMatchIndex = if (matches.isNotEmpty()) 0 else -1,
        )
      }
    }
  }

  fun updateSearchQuery(query: String): String? {
    val doc = _uiState.value.document
    val ignoreCase = _uiState.value.searchIgnoreCase
    val matches =
      if (doc != null) SubtitleOperations.findMatchingCueIds(doc, query, ignoreCase)
      else emptyList()
    val firstMatchId = matches.firstOrNull()
    _uiState.update {
      it.copy(
        searchQuery = query,
        matchingCueIds = matches,
        activeMatchIndex = if (matches.isNotEmpty()) 0 else -1,
        selectedCueId = firstMatchId ?: it.selectedCueId,
      )
    }
    return firstMatchId
  }

  fun updateReplaceQuery(query: String) {
    _uiState.update { it.copy(replaceQuery = query) }
  }

  fun toggleSearchCaseSensitivity() {
    val nextIgnoreCase = !_uiState.value.searchIgnoreCase
    val doc = _uiState.value.document
    val query = _uiState.value.searchQuery
    val matches =
      if (doc != null) SubtitleOperations.findMatchingCueIds(doc, query, nextIgnoreCase)
      else emptyList()
    _uiState.update {
      it.copy(
        searchIgnoreCase = nextIgnoreCase,
        matchingCueIds = matches,
        activeMatchIndex = if (matches.isNotEmpty()) 0 else -1,
      )
    }
  }

  fun navigateSearchMatch(step: Int): SubtitleCue? {
    val state = _uiState.value
    if (state.matchingCueIds.isEmpty()) return null
    val size = state.matchingCueIds.size
    val nextIdx =
      if (state.activeMatchIndex < 0) 0
      else ((state.activeMatchIndex + step) % size + size) % size
    val targetId = state.matchingCueIds[nextIdx]
    _uiState.update { it.copy(activeMatchIndex = nextIdx, selectedCueId = targetId) }
    return state.document?.cues?.firstOrNull { it.id == targetId }
  }

  fun replaceCurrentMatch() {
    val state = _uiState.value
    val doc = state.document ?: return
    val targetId =
      state.matchingCueIds.getOrNull(state.activeMatchIndex) ?: state.selectedCueId ?: return
    if (state.searchQuery.isEmpty()) return
    val res =
      SubtitleOperations.replaceInCue(
        document = doc,
        cueId = targetId,
        findQuery = state.searchQuery,
        replacement = state.replaceQuery,
        ignoreCase = state.searchIgnoreCase,
      )
    if (res.replacedCount > 0) {
      commitDocumentChange(
        newDoc = res.document,
        actionLabel = "Find & Replace",
        workStatus = "Find & Replace (1 baris)",
      )
      _uiState.update { it.copy(statusMessage = "Teks diganti pada baris terpilih.") }
    }
  }

  fun replaceAllMatches() {
    val state = _uiState.value
    val doc = state.document ?: return
    if (state.searchQuery.isEmpty()) return
    val res =
      SubtitleOperations.replaceAll(
        document = doc,
        findQuery = state.searchQuery,
        replacement = state.replaceQuery,
        ignoreCase = state.searchIgnoreCase,
      )
    if (res.replacedCount > 0) {
      commitDocumentChange(
        newDoc = res.document,
        actionLabel = "Find & Replace Semua",
        workStatus = "Find & Replace (${res.replacedCount} baris)",
      )
      _uiState.update {
        it.copy(statusMessage = "${res.replacedCount} baris berhasil diganti.")
      }
    } else {
      _uiState.update { it.copy(statusMessage = "Tidak ada teks cocok untuk diganti.") }
    }
  }

  // --- Sinkronisasi Single-Cue, Global, dan Range ---

  fun syncSelectedCueToPosition(positionMs: Long) {
    val state = _uiState.value
    val doc = state.document ?: return
    val cue = state.selectedCue ?: return
    val safePos = positionMs.coerceAtLeast(0L)
    val newEnd =
      if (doc.format.usesIntervalTimestamps) {
        val duration =
          ((cue.endTimeMs ?: (cue.startTimeMs + 2000L)) - cue.startTimeMs).coerceAtLeast(500L)
        safePos + duration
      } else {
        null
      }
    updateCue(
      cueId = cue.id,
      newStartMs = safePos,
      newEndMs = newEnd,
      newText = cue.text,
    )
    appendSyncHistory(
      action = "Snap Baris #${cue.originalIndex}",
      detail = "Disinkronkan ke ${TimestampFormatter.formatDisplayClock(safePos)}",
    )
    _uiState.update {
      it.copy(
        lastWorkStatus = "Disinkronkan",
        statusMessage = "Timestamp baris #${cue.originalIndex} disinkronkan.",
      )
    }
  }

  fun nudgeSelectedCue(deltaMs: Long) {
    val state = _uiState.value
    val doc = state.document ?: return
    val cue = state.selectedCue ?: return
    val rawStart = cue.startTimeMs + deltaMs
    if (rawStart < 0L) {
      val idx = doc.cues.indexOfFirst { it.id == cue.id } + 1
      _uiState.update {
        it.copy(
          pendingNegativeSync =
            PendingSyncAction(
              isGlobal = false,
              startRow = idx,
              endRow = idx,
              deltaMs = deltaMs,
              negativeCount = 1,
            )
        )
      }
      return
    }
    val newEnd =
      if (doc.format.usesIntervalTimestamps) {
        val duration =
          ((cue.endTimeMs ?: (cue.startTimeMs + 2000L)) - cue.startTimeMs).coerceAtLeast(500L)
        rawStart + duration
      } else {
        null
      }
    updateCue(cueId = cue.id, newStartMs = rawStart, newEndMs = newEnd, newText = cue.text)
    val sign = if (deltaMs > 0) "+$deltaMs" else "$deltaMs"
    appendSyncHistory(
      action = "Geser Baris #${cue.originalIndex}",
      detail = "Pergeseran $sign ms",
    )
  }

  fun previewShift(deltaMs: Long, startRow: Int, endRow: Int): SyncPreviewSummary {
    val doc = _uiState.value.document
      ?: return SyncPreviewSummary(0, 0, emptyList())
    return SubtitleOperations.previewShift(doc, deltaMs, startRow, endRow)
  }

  fun requestGlobalSync(deltaMs: Long): Boolean {
    val doc = _uiState.value.document ?: return false
    if (deltaMs == 0L || doc.cues.isEmpty()) return false
    val preview = SubtitleOperations.previewShift(doc, deltaMs, 1, doc.cues.size)
    if (preview.negativeCount > 0) {
      _uiState.update {
        it.copy(
          pendingNegativeSync =
            PendingSyncAction(
              isGlobal = true,
              startRow = 1,
              endRow = doc.cues.size,
              deltaMs = deltaMs,
              negativeCount = preview.negativeCount,
            )
        )
      }
      return false
    }
    applyGlobalSyncInternal(deltaMs)
    return true
  }

  fun requestRangeSync(startRow: Int, endRow: Int, deltaMs: Long): Boolean {
    val doc = _uiState.value.document ?: return false
    if (deltaMs == 0L || doc.cues.isEmpty()) return false
    val safeStart = startRow.coerceIn(1, doc.cues.size)
    val safeEnd = endRow.coerceIn(safeStart, doc.cues.size)
    val preview = SubtitleOperations.previewShift(doc, deltaMs, safeStart, safeEnd)
    if (preview.negativeCount > 0) {
      _uiState.update {
        it.copy(
          pendingNegativeSync =
            PendingSyncAction(
              isGlobal = false,
              startRow = safeStart,
              endRow = safeEnd,
              deltaMs = deltaMs,
              negativeCount = preview.negativeCount,
            )
        )
      }
      return false
    }
    applyRangeSyncInternal(safeStart, safeEnd, deltaMs)
    return true
  }

  fun confirmNegativeSync() {
    val pending = _uiState.value.pendingNegativeSync ?: return
    _uiState.update { it.copy(pendingNegativeSync = null) }
    if (pending.isGlobal) {
      applyGlobalSyncInternal(pending.deltaMs)
    } else {
      applyRangeSyncInternal(pending.startRow, pending.endRow, pending.deltaMs)
    }
  }

  fun cancelNegativeSync() {
    _uiState.update { it.copy(pendingNegativeSync = null) }
  }

  private fun applyGlobalSyncInternal(deltaMs: Long) {
    val doc = _uiState.value.document ?: return
    val newDoc = SubtitleOperations.applyGlobalShift(doc, deltaMs, clampNegativeToZero = true)
    val sign = if (deltaMs > 0) "+$deltaMs" else "$deltaMs"
    commitDocumentChange(
      newDoc = newDoc,
      actionLabel = "Global Sync ($sign ms)",
      workStatus = "Disinkronkan (Global $sign ms)",
    )
    appendSyncHistory(
      action = "Global Sync",
      detail = "$sign ms ke ${newDoc.cues.size} baris",
    )
    _uiState.update {
      it.copy(statusMessage = "Global Sync ($sign ms) diterapkan ke ${newDoc.cues.size} baris.")
    }
  }

  private fun applyRangeSyncInternal(startRow: Int, endRow: Int, deltaMs: Long) {
    val doc = _uiState.value.document ?: return
    val newDoc =
      SubtitleOperations.applyRangeShift(
        document = doc,
        startRowOneBased = startRow,
        endRowOneBased = endRow,
        deltaMs = deltaMs,
        clampNegativeToZero = true,
      )
    val sign = if (deltaMs > 0) "+$deltaMs" else "$deltaMs"
    commitDocumentChange(
      newDoc = newDoc,
      actionLabel = "Range Sync ($sign ms)",
      workStatus = "Disinkronkan (Range #$startRow–#$endRow)",
    )
    appendSyncHistory(
      action = "Range Sync",
      detail = "$sign ms pada baris #$startRow–#$endRow",
    )
    _uiState.update {
      it.copy(statusMessage = "Range Sync ($sign ms) diterapkan pada baris #$startRow–#$endRow.")
    }
  }

  // --- Progressive Synchronization (2 Titik Acuan) ---

  fun calculateProgressivePreview(
    anchor1: ProgressiveAnchor,
    anchor2: ProgressiveAnchor,
    startRow: Int,
    endRow: Int,
  ): ProgressiveCalculationResult {
    val doc =
      _uiState.value.document
        ?: return ProgressiveCalculationResult.Invalid("Dokumen subtitle belum dimuat.")
    return ProgressiveSyncEngine.calculateAndPreview(
      document = doc,
      anchor1 = anchor1,
      anchor2 = anchor2,
      startRowOneBased = startRow,
      endRowOneBased = endRow,
    )
  }

  fun requestProgressiveSync(
    anchor1: ProgressiveAnchor,
    anchor2: ProgressiveAnchor,
    startRow: Int,
    endRow: Int,
  ): Boolean {
    val doc = _uiState.value.document ?: return false
    if (doc.cues.isEmpty()) return false
    val safeStart = startRow.coerceIn(1, doc.cues.size)
    val safeEnd = endRow.coerceIn(safeStart, doc.cues.size)

    return when (
      val calc =
        ProgressiveSyncEngine.calculateAndPreview(
          document = doc,
          anchor1 = anchor1,
          anchor2 = anchor2,
          startRowOneBased = safeStart,
          endRowOneBased = safeEnd,
        )
    ) {
      is ProgressiveCalculationResult.Invalid -> {
        _uiState.update { it.copy(statusMessage = calc.message) }
        false
      }

      is ProgressiveCalculationResult.Valid -> {
        if (calc.negativeCount > 0) {
          _uiState.update {
            it.copy(
              pendingNegativeProgressiveSync =
                PendingProgressiveSyncAction(
                  anchor1 = anchor1,
                  anchor2 = anchor2,
                  startRow = safeStart,
                  endRow = safeEnd,
                  negativeCount = calc.negativeCount,
                )
            )
          }
          false
        } else {
          applyProgressiveSyncInternal(anchor1, anchor2, safeStart, safeEnd)
          true
        }
      }
    }
  }

  fun confirmNegativeProgressiveSync() {
    val pending = _uiState.value.pendingNegativeProgressiveSync ?: return
    _uiState.update { it.copy(pendingNegativeProgressiveSync = null) }
    applyProgressiveSyncInternal(
      anchor1 = pending.anchor1,
      anchor2 = pending.anchor2,
      startRow = pending.startRow,
      endRow = pending.endRow,
    )
  }

  fun cancelNegativeProgressiveSync() {
    _uiState.update { it.copy(pendingNegativeProgressiveSync = null) }
  }

  private fun applyProgressiveSyncInternal(
    anchor1: ProgressiveAnchor,
    anchor2: ProgressiveAnchor,
    startRow: Int,
    endRow: Int,
  ) {
    val doc = _uiState.value.document ?: return
    val calc =
      ProgressiveSyncEngine.calculateAndPreview(
        document = doc,
        anchor1 = anchor1,
        anchor2 = anchor2,
        startRowOneBased = startRow,
        endRowOneBased = endRow,
      )
    ProgressiveSyncEngine.applyProgressiveTransform(
        document = doc,
        anchor1 = anchor1,
        anchor2 = anchor2,
        startRowOneBased = startRow,
        endRowOneBased = endRow,
        clampNegativeToZero = true,
      )
      .fold(
        onSuccess = { newDoc ->
          commitDocumentChange(
            newDoc = newDoc,
            actionLabel = "Progressive Sync",
            workStatus = "Progressive Sync (#$startRow–#$endRow)",
          )
          val detail =
            if (calc is ProgressiveCalculationResult.Valid) {
              String.format(
                java.util.Locale.US,
                "Skala %.4fx, offset %+d ms (#%d–#%d)",
                calc.scale,
                calc.offsetMs,
                startRow,
                endRow,
              )
            } else {
              "Baris #$startRow–#$endRow"
            }
          appendSyncHistory(action = "Progressive Sync", detail = detail)
          _uiState.update {
            it.copy(
              statusMessage =
                "Progressive Sync diterapkan pada baris #$startRow–#$endRow."
            )
          }
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(statusMessage = err.message ?: "Gagal menerapkan Progressive Sync.")
          }
        },
      )
  }

  // --- Auto Repair & Format Lanjutan (Phase 4) ---

  fun inspectSubtitleForRepair(mediaDurationMs: Long = 0L) {
    val doc = _uiState.value.document ?: return
    val report = SubtitleAutoRepairEngine.inspect(doc, mediaDurationMs)
    _uiState.update {
      it.copy(
        autoRepairReport = report,
        autoRepairPreview = null,
        selectedRepairIssueIds = report.autoFixableIssueIds,
      )
    }
  }

  fun toggleRepairIssueSelection(issueId: String) {
    _uiState.update { state ->
      val next =
        if (state.selectedRepairIssueIds.contains(issueId)) {
          state.selectedRepairIssueIds - issueId
        } else {
          state.selectedRepairIssueIds + issueId
        }
      state.copy(
        selectedRepairIssueIds = next,
        autoRepairPreview = null,
      )
    }
  }

  fun selectAllAutoFixableIssues() {
    _uiState.update { state ->
      val allIds = state.autoRepairReport?.autoFixableIssueIds ?: emptySet()
      state.copy(selectedRepairIssueIds = allIds, autoRepairPreview = null)
    }
  }

  fun clearRepairSelections() {
    _uiState.update { it.copy(selectedRepairIssueIds = emptySet(), autoRepairPreview = null) }
  }

  fun previewSelectedRepairs(mediaDurationMs: Long = 0L) {
    val state = _uiState.value
    val doc = state.document ?: return
    if (state.selectedRepairIssueIds.isEmpty()) {
      _uiState.update { it.copy(statusMessage = "Pilih minimal satu masalah untuk dipratinjau.") }
      return
    }
    val preview =
      SubtitleAutoRepairEngine.previewRepair(
        document = doc,
        selectedIssueIds = state.selectedRepairIssueIds,
        mediaDurationMs = mediaDurationMs,
      )
    _uiState.update { it.copy(autoRepairPreview = preview) }
  }

  fun applyPreviewedRepairs(mediaDurationMs: Long = 0L): Boolean {
    val state = _uiState.value
    val preview = state.autoRepairPreview ?: return false
    commitDocumentChange(
      newDoc = preview.repairedDocument,
      actionLabel = "Auto Repair",
      workStatus = "Diperbaiki (${preview.beforeAfterRows.size} perubahan)",
    )
    appendRepairHistory(
      action = "Auto Repair",
      detail = "${preview.beforeAfterRows.size} perubahan (${preview.appliedIssueTitles.take(2).joinToString(", ")})",
    )
    val refreshedReport = SubtitleAutoRepairEngine.inspect(preview.repairedDocument, mediaDurationMs)
    _uiState.update {
      it.copy(
        autoRepairReport = refreshedReport,
        autoRepairPreview = null,
        selectedRepairIssueIds = refreshedReport.autoFixableIssueIds,
        statusMessage =
          "Perbaikan otomatis diterapkan (${preview.beforeAfterRows.size} perubahan). Dapat dibatalkan via Undo.",
      )
    }
    return true
  }

  fun clearAutoRepairSession() {
    _uiState.update { it.copy(autoRepairPreview = null) }
  }

  fun updateMicroDvdFps(newFps: Double, mediaDurationMs: Long = 0L) {
    if (newFps <= 0.0) return
    val doc = _uiState.value.document ?: return
    if (doc.format != SubtitleFormat.MICRODVD_SUB) return
    val updatedCues =
      doc.cues.map { cue ->
        val sf = cue.startFrame
        val ef = cue.endFrame
        if (sf != null) {
          val sMs = TimestampFormatter.frameToMs(sf, newFps)
          val eMs = ef?.let { TimestampFormatter.frameToMs(it, newFps).coerceAtLeast(sMs) } ?: (sMs + 2000L)
          cue.copy(startTimeMs = sMs, endTimeMs = eMs)
        } else {
          cue
        }
      }
    val newDoc =
      doc.copy(
        cues = updatedCues,
        microDvdFps = newFps,
        formatLossWarnings =
          doc.formatLossWarnings.filterNot { it.contains("FPS MicroDVD", ignoreCase = true) },
        warnings = doc.warnings.filterNot { it.contains("FPS MicroDVD", ignoreCase = true) },
      )
    commitDocumentChange(
      newDoc = newDoc,
      actionLabel = "Ubah FPS MicroDVD ($newFps)",
      workStatus = "FPS diperbarui ($newFps)",
    )
    appendRepairHistory(action = "FPS MicroDVD", detail = "Diubah ke $newFps FPS")
    val refreshed = SubtitleAutoRepairEngine.inspect(newDoc, mediaDurationMs)
    _uiState.update {
      it.copy(
        autoRepairReport = refreshed,
        autoRepairPreview = null,
        statusMessage = "FPS MicroDVD diperbarui menjadi $newFps FPS.",
      )
    }
  }

  // --- Alat Praktis Subtitle Tools (Phase 5) ---

  fun previewSubtitleTool(preview: SubtitleToolPreview) {
    _uiState.update { it.copy(activeToolPreview = preview) }
  }

  fun clearSubtitleToolPreview() {
    _uiState.update { it.copy(activeToolPreview = null) }
  }

  fun applySubtitleToolPreview(): Boolean {
    val preview = _uiState.value.activeToolPreview ?: return false
    if (!preview.hasChanges) {
      _uiState.update { it.copy(statusMessage = preview.summary) }
      return false
    }
    commitDocumentChange(
      newDoc = preview.updatedDocument,
      actionLabel = preview.toolName,
      workStatus = "Alat: ${preview.toolName}",
    )
    appendRepairHistory(action = preview.toolName, detail = preview.summary)
    _uiState.update {
      it.copy(
        activeToolPreview = null,
        statusMessage = "${preview.toolName} diterapkan (${preview.diffRows.size} perubahan).",
      )
    }
    return true
  }

  fun inspectLongSubtitles(
    maxCharsPerLine: Int = 42,
    maxLinesPerCue: Int = 2,
    maxCharsPerSecond: Double = 25.0,
  ) {
    val doc = _uiState.value.document ?: return
    val report =
      SubtitleToolsEngine.inspectLongSubtitles(
        document = doc,
        maxCharsPerLine = maxCharsPerLine,
        maxLinesPerCue = maxLinesPerCue,
        maxCharsPerSecond = maxCharsPerSecond,
      )
    _uiState.update { it.copy(longSubtitleReport = report) }
  }

  // --- Ekspor & Konversi Format ---

  fun computeExportLossWarnings(
    targetFormat: SubtitleFormat? = null,
    targetMicroDvdFps: Double? = null,
  ): List<String> {
    val doc = _uiState.value.document ?: return emptyList()
    val effectiveFormat = targetFormat ?: doc.format
    val effectiveFps = targetMicroDvdFps ?: doc.microDvdFps
    return SubtitleFormatConverter.computeConversionAndExportWarnings(
      source = doc,
      targetFormat = effectiveFormat,
      targetMicroDvdFps = effectiveFps,
    )
  }

  fun setExportTarget(targetFormat: SubtitleFormat, targetMicroDvdFps: Double?) {
    _uiState.update {
      it.copy(
        exportTargetFormat = targetFormat,
        exportTargetMicroDvdFps = targetMicroDvdFps,
      )
    }
  }

  // --- Undo / Redo / Simpan / Export ---

  fun undo() {
    _uiState.update { state ->
      val currentDoc = state.document ?: return@update state
      val previousEntry = state.undoStack.lastOrNull() ?: return@update state
      val report = SubtitleOperations.validateDocument(previousEntry.document)
      val matches =
        if (state.isSearchVisible && state.searchQuery.isNotBlank()) {
          SubtitleOperations.findMatchingCueIds(
            previousEntry.document,
            state.searchQuery,
            state.searchIgnoreCase,
          )
        } else emptyList()
      state.copy(
        document = previousEntry.document,
        validationReport = report,
        undoStack = state.undoStack.dropLast(1),
        redoStack =
          (state.redoStack + UndoEntry(currentDoc, previousEntry.actionLabel))
            .takeLast(maxHistoryFor(currentDoc)),
        hasUnsavedChanges = true,
        matchingCueIds = matches,
        activeToolPreview = null,
        lastWorkStatus = "Undo: ${previousEntry.actionLabel}",
        statusMessage = "Dibatalkan (Undo): ${previousEntry.actionLabel}.",
      )
    }
  }

  fun redo() {
    _uiState.update { state ->
      val currentDoc = state.document ?: return@update state
      val nextEntry = state.redoStack.lastOrNull() ?: return@update state
      val report = SubtitleOperations.validateDocument(nextEntry.document)
      val matches =
        if (state.isSearchVisible && state.searchQuery.isNotBlank()) {
          SubtitleOperations.findMatchingCueIds(
            nextEntry.document,
            state.searchQuery,
            state.searchIgnoreCase,
          )
        } else emptyList()
      state.copy(
        document = nextEntry.document,
        validationReport = report,
        undoStack =
          (state.undoStack + UndoEntry(currentDoc, nextEntry.actionLabel))
            .takeLast(maxHistoryFor(currentDoc)),
        redoStack = state.redoStack.dropLast(1),
        hasUnsavedChanges = true,
        matchingCueIds = matches,
        activeToolPreview = null,
        lastWorkStatus = "Redo: ${nextEntry.actionLabel}",
        statusMessage = "Dipulihkan (Redo): ${nextEntry.actionLabel}.",
      )
    }
  }

  fun saveWorkingCopy(onSaved: (() -> Unit)? = null) {
    val state = _uiState.value
    val project = (state.loadState as? EditorLoadState.Ready)?.project ?: return
    val doc = state.document ?: return

    viewModelScope.launch {
      _uiState.update { it.copy(isSavingOrExporting = true) }
      projectRepository
        .saveWorkingCopy(
          project = project,
          document = doc,
          syncHistoryJson = ProjectHistoryCodec.encode(state.syncHistory),
          repairHistoryJson = ProjectHistoryCodec.encode(state.repairHistory),
          lastWorkStatus = state.lastWorkStatus,
        )
        .fold(
          onSuccess = { updated ->
            _uiState.update {
              it.copy(
                loadState = EditorLoadState.Ready(updated),
                hasUnsavedChanges = false,
                isSavingOrExporting = false,
                statusMessage = "Disimpan aman ke salinan kerja proyek.",
              )
            }
            onSaved?.invoke()
          },
          onFailure = { err ->
            _uiState.update {
              it.copy(
                isSavingOrExporting = false,
                statusMessage = err.message ?: "Gagal menyimpan salinan kerja.",
              )
            }
          },
        )
    }
  }

  fun onExportUriChosen(uri: Uri) {
    val state = _uiState.value
    val project = (state.loadState as? EditorLoadState.Ready)?.project ?: return
    viewModelScope.launch {
      val hasExistingContent = projectRepository.checkExportDestinationExists(uri)
      val isSamePreviousExport = project.lastExportUri == uri.toString()
      if (hasExistingContent || isSamePreviousExport) {
        _uiState.update { it.copy(pendingOverwriteUri = uri) }
      } else {
        performExport(uri)
      }
    }
  }

  fun confirmOverwriteExport() {
    val uri = _uiState.value.pendingOverwriteUri ?: return
    _uiState.update { it.copy(pendingOverwriteUri = null) }
    performExport(uri)
  }

  fun cancelOverwriteExport() {
    _uiState.update { it.copy(pendingOverwriteUri = null) }
  }

  private fun performExport(uri: Uri) {
    val state = _uiState.value
    val project = (state.loadState as? EditorLoadState.Ready)?.project ?: return
    val doc = state.document ?: return
    val targetFormat = state.exportTargetFormat ?: doc.format
    val targetFps = state.exportTargetMicroDvdFps ?: doc.microDvdFps

    viewModelScope.launch {
      _uiState.update { it.copy(isSavingOrExporting = true) }
      val savedProject =
        projectRepository
          .saveWorkingCopy(
            project = project,
            document = doc,
            syncHistoryJson = ProjectHistoryCodec.encode(state.syncHistory),
            repairHistoryJson = ProjectHistoryCodec.encode(state.repairHistory),
            lastWorkStatus = "Diekspor (${targetFormat.name})",
          )
          .getOrDefault(project)

      projectRepository
        .exportDocumentToUri(
          project = savedProject,
          document = doc,
          destinationUri = uri,
          targetFormat = targetFormat,
          targetMicroDvdFps = targetFps,
        )
        .fold(
          onSuccess = { updated ->
            _uiState.update {
              it.copy(
                loadState = EditorLoadState.Ready(updated),
                hasUnsavedChanges = false,
                isSavingOrExporting = false,
                lastWorkStatus = updated.lastWorkStatus,
                statusMessage =
                  "Berhasil diekspor sebagai ${targetFormat.displayName} tanpa mengubah file sumber asli.",
              )
            }
          },
          onFailure = { err ->
            _uiState.update {
              it.copy(
                isSavingOrExporting = false,
                statusMessage = err.message ?: "Gagal mengekspor file subtitle.",
              )
            }
          },
        )
    }
  }

  private fun commitDocumentChange(
    newDoc: SubtitleDocument,
    actionLabel: String,
    newSelectedCueId: String? = null,
    workStatus: String = "Diedit",
  ) {
    _uiState.update { state ->
      val currentDoc = state.document ?: return@update state
      val report = SubtitleOperations.validateDocument(newDoc)
      val matches =
        if (state.isSearchVisible && state.searchQuery.isNotBlank()) {
          SubtitleOperations.findMatchingCueIds(newDoc, state.searchQuery, state.searchIgnoreCase)
        } else emptyList()
      state.copy(
        document = newDoc,
        validationReport = report,
        selectedCueId = newSelectedCueId ?: state.selectedCueId,
        undoStack =
          (state.undoStack + UndoEntry(currentDoc, actionLabel))
            .takeLast(maxHistoryFor(newDoc)),
        redoStack = emptyList(),
        hasUnsavedChanges = true,
        matchingCueIds = matches,
        lastWorkStatus = workStatus,
        activeMatchIndex =
          if (matches.isEmpty()) -1
          else state.activeMatchIndex.coerceIn(0, matches.lastIndex),
      )
    }
  }

  private fun appendSyncHistory(action: String, detail: String) {
    _uiState.update { state ->
      val next =
        (listOf(ProjectHistoryEntry(System.currentTimeMillis(), action, detail)) + state.syncHistory)
          .take(50)
      state.copy(syncHistory = next)
    }
  }

  private fun appendRepairHistory(action: String, detail: String) {
    _uiState.update { state ->
      val next =
        (listOf(ProjectHistoryEntry(System.currentTimeMillis(), action, detail)) +
            state.repairHistory)
          .take(50)
      state.copy(repairHistory = next)
    }
  }

  class Factory(
    private val projectId: Long,
    private val projectRepository: ProjectRepository,
    private val settingsRepository: SettingsRepository,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return EditorViewModel(projectId, projectRepository, settingsRepository) as T
    }
  }
}
