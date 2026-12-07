package com.example.ui.batch

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.saf.SafFileManager
import com.example.subtitle.editor.BatchFileStatus
import com.example.subtitle.editor.BatchItemState
import com.example.subtitle.editor.BatchOperationConfig
import com.example.subtitle.editor.BatchProcessor
import com.example.subtitle.editor.BatchRunSummary
import com.example.subtitle.model.SubtitleFormat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class BatchUiState(
  val items: List<BatchItemState> = emptyList(),
  val applySameConfigToAll: Boolean = true,
  val globalConfig: BatchOperationConfig = BatchOperationConfig(),
  val isRunning: Boolean = false,
  val progressCurrent: Int = 0,
  val progressTotal: Int = 0,
  val progressMessage: String? = null,
  val statusMessage: String? = null,
  val undoStack: List<List<BatchItemState>> = emptyList(),
  val redoStack: List<List<BatchItemState>> = emptyList(),
  val pendingConfirmationItemId: String? = null,
  val pendingFpsItemId: String? = null,
  val pendingExportTreeUri: Uri? = null,
  val pendingExportLossWarnings: List<String> = emptyList(),
  val conflictingExportFileNames: List<String> = emptyList(),
) {
  val summary: BatchRunSummary
    get() = BatchProcessor.summarize(items)

  val canUndo: Boolean
    get() = undoStack.isNotEmpty() && !isRunning

  val canRedo: Boolean
    get() = redoStack.isNotEmpty() && !isRunning

  val pendingConfirmationItem: BatchItemState?
    get() = items.firstOrNull { it.id == pendingConfirmationItemId }

  val pendingFpsItem: BatchItemState?
    get() = items.firstOrNull { it.id == pendingFpsItemId }

  val hasExportableResults: Boolean
    get() = items.any { it.activeDocumentForExport != null && it.canBeProcessed }
}

class BatchProcessingViewModel(
  private val safFileManager: SafFileManager,
) : ViewModel() {

  companion object {
    private const val MAX_BATCH_HISTORY = 12
    private const val MAX_LARGE_BATCH_HISTORY = 4
  }

  private val _uiState = MutableStateFlow(BatchUiState())
  val uiState: StateFlow<BatchUiState> = _uiState.asStateFlow()

  private var activeJob: Job? = null

  fun cancelActiveOperation() {
    if (_uiState.value.isRunning) {
      activeJob?.cancel()
    }
  }

  fun addSelectedUris(uris: List<Uri>) {
    if (uris.isEmpty() || _uiState.value.isRunning) return
    activeJob =
      viewModelScope.launch {
        _uiState.update {
          it.copy(
            isRunning = true,
            progressCurrent = 0,
            progressTotal = uris.size,
            progressMessage = "Membaca file subtitle...",
          )
        }

        val existingUris = _uiState.value.items.map { it.sourceUriString }.toMutableSet()
        val newlyInspected = mutableListOf<BatchItemState>()

        try {
          uris.forEachIndexed { idx, uri ->
            ensureActive()
            val uriStr = uri.toString()
            _uiState.update {
              it.copy(
                progressCurrent = idx + 1,
                progressTotal = uris.size,
                progressMessage = "Memeriksa file ${idx + 1}/${uris.size}...",
              )
            }
            if (existingUris.contains(uriStr)) return@forEachIndexed
            existingUris.add(uriStr)

            // Baca satu per satu di IO dan parsing di Default agar UI tetap responsif serta hemat memori
            val suffix = _uiState.value.globalConfig.exportNameSuffix
            val inspected =
              safFileManager
                .readSubtitleFile(uri)
                .fold(
                  onSuccess = { raw ->
                    withContext(Dispatchers.Default) {
                      BatchProcessor.inspectBytes(
                        id = "batch_${System.nanoTime()}_$idx",
                        sourceUriString = uriStr,
                        fileName = raw.fileName,
                        sizeBytes = raw.sizeBytes,
                        bytes = raw.bytes,
                        defaultSuffix = suffix,
                      )
                    }
                  },
                  onFailure = { err ->
                    if (err is CancellationException) throw err
                    val (fallbackName, size) = safFileManager.queryDisplayNameAndSize(uri)
                    BatchItemState(
                      id = "batch_err_${System.nanoTime()}_$idx",
                      sourceUriString = uriStr,
                      fileName = fallbackName,
                      sizeBytes = size.coerceAtLeast(0L),
                      status = BatchFileStatus.READ_ERROR,
                      detectedFormat = SubtitleFormat.UNKNOWN,
                      exportFileName = fallbackName,
                      statusDetail = err.message ?: "Gagal membaca file dari penyimpanan.",
                    )
                  },
                )
            newlyInspected.add(inspected)
          }

          _uiState.update { state ->
            state.copy(
              items = state.items + newlyInspected,
              isRunning = false,
              progressMessage = null,
              statusMessage = "${newlyInspected.size} file ditambahkan ke daftar batch.",
            )
          }
        } catch (_: CancellationException) {
          _uiState.update { state ->
            state.copy(
              items = state.items + newlyInspected,
              isRunning = false,
              progressMessage = null,
              statusMessage =
                if (newlyInspected.isEmpty()) "Pembacaan file batch dibatalkan."
                else "Dibatalkan. ${newlyInspected.size} file yang sudah selesai tetap ditambahkan.",
            )
          }
        }
      }
  }

  fun removeItem(itemId: String) {
    if (_uiState.value.isRunning) return
    _uiState.update { state ->
      state.copy(items = state.items.filterNot { it.id == itemId })
    }
  }

  fun clearAllItems() {
    if (_uiState.value.isRunning) return
    _uiState.update {
      it.copy(
        items = emptyList(),
        undoStack = emptyList(),
        redoStack = emptyList(),
        statusMessage = "Daftar file batch dikosongkan.",
      )
    }
  }

  fun setApplySameConfigToAll(sameForAll: Boolean) {
    _uiState.update { it.copy(applySameConfigToAll = sameForAll) }
  }

  fun updateGlobalConfig(transform: (BatchOperationConfig) -> BatchOperationConfig) {
    _uiState.update { state ->
      val updatedConfig = transform(state.globalConfig)
      val refreshedItems =
        state.items.map { item ->
          if (state.applySameConfigToAll && !item.useCustomConfig && item.canBeProcessed) {
            val targetFmt = updatedConfig.targetExportFormat ?: item.detectedFormat
            item.copy(
              exportFileName =
                BatchProcessor.defaultExportFileName(
                  item.fileName,
                  targetFmt,
                  updatedConfig.exportNameSuffix,
                )
            )
          } else item
        }
      state.copy(globalConfig = updatedConfig, items = refreshedItems)
    }
  }

  fun updateItemCustomConfig(
    itemId: String,
    useCustom: Boolean,
    customConfig: BatchOperationConfig?,
    exportFileName: String? = null,
  ) {
    _uiState.update { state ->
      state.copy(
        items =
          state.items.map { item ->
            if (item.id == itemId) {
              val nextCfg = customConfig ?: item.customConfig ?: state.globalConfig
              item.copy(
                useCustomConfig = useCustom,
                customConfig = nextCfg,
                exportFileName = exportFileName?.takeIf { it.isNotBlank() } ?: item.exportFileName,
              )
            } else item
          }
      )
    }
  }

  fun openFormatConfirmation(itemId: String) {
    _uiState.update { it.copy(pendingConfirmationItemId = itemId) }
  }

  fun dismissFormatConfirmation() {
    _uiState.update { it.copy(pendingConfirmationItemId = null) }
  }

  fun confirmItemFormat(itemId: String, format: SubtitleFormat, microDvdFps: Double? = null) {
    val item = _uiState.value.items.firstOrNull { it.id == itemId } ?: return
    activeJob =
      viewModelScope.launch {
        _uiState.update {
          it.copy(
            pendingConfirmationItemId = null,
            isRunning = true,
            progressCurrent = 0,
            progressTotal = 1,
            progressMessage = "Memeriksa ulang ${item.fileName}...",
          )
        }
        try {
          val uri = Uri.parse(item.sourceUriString)
          val suffix = _uiState.value.globalConfig.exportNameSuffix
          val reEvaluated =
            safFileManager
              .readSubtitleFile(uri)
              .fold(
                onSuccess = { raw ->
                  withContext(Dispatchers.Default) {
                    BatchProcessor.inspectBytes(
                      id = item.id,
                      sourceUriString = item.sourceUriString,
                      fileName = raw.fileName,
                      sizeBytes = raw.sizeBytes,
                      bytes = raw.bytes,
                      confirmedFormat = format,
                      microDvdFps = microDvdFps ?: item.microDvdFps,
                      defaultSuffix = suffix,
                    ).copy(
                      useCustomConfig = item.useCustomConfig,
                      customConfig = item.customConfig,
                    )
                  }
                },
                onFailure = { err ->
                  item.copy(
                    status = BatchFileStatus.READ_ERROR,
                    statusDetail = err.message ?: "Gagal membaca ulang file.",
                  )
                },
              )

          _uiState.update { state ->
            state.copy(
              items = state.items.map { if (it.id == itemId) reEvaluated else it },
              isRunning = false,
              progressMessage = null,
            )
          }
        } catch (_: CancellationException) {
          _uiState.update { it.copy(isRunning = false, progressMessage = null) }
        }
      }
  }

  fun openFpsPrompt(itemId: String) {
    _uiState.update { it.copy(pendingFpsItemId = itemId) }
  }

  fun dismissFpsPrompt() {
    _uiState.update { it.copy(pendingFpsItemId = null) }
  }

  fun confirmItemMicroDvdFps(itemId: String, fps: Double) {
    val item = _uiState.value.items.firstOrNull { it.id == itemId } ?: return
    _uiState.update { it.copy(pendingFpsItemId = null) }
    confirmItemFormat(itemId, item.confirmedFormat ?: SubtitleFormat.MICRODVD_SUB, microDvdFps = fps)
  }

  fun processAllEligibleFiles() {
    val current = _uiState.value
    if (current.items.isEmpty() || current.isRunning) return

    activeJob =
      viewModelScope.launch {
        val snapshotBefore = current.items
        _uiState.update {
          it.copy(
            isRunning = true,
            progressCurrent = 0,
            progressTotal = current.items.size,
            progressMessage = "Memulai pemrosesan batch...",
          )
        }

        try {
          val results = mutableListOf<BatchItemState>()
          current.items.forEachIndexed { idx, item ->
            ensureActive()
            _uiState.update {
              it.copy(
                progressCurrent = idx + 1,
                progressTotal = current.items.size,
                progressMessage = "Memproses ${item.fileName} (${idx + 1}/${current.items.size})...",
              )
            }
            val effectiveConfig =
              BatchProcessor.resolveEffectiveConfig(
                item = item,
                applySameToAll = current.applySameConfigToAll,
                globalConfig = current.globalConfig,
              )
            val processedItem =
              withContext(Dispatchers.Default) {
                BatchProcessor.processSingleItem(item, effectiveConfig)
              }
            results.add(processedItem)
          }

          val totalCues = results.sumOf { it.activeDocumentForExport?.cues?.size ?: 0 }
          val historyCap = if (totalCues > 4000) MAX_LARGE_BATCH_HISTORY else MAX_BATCH_HISTORY
          val summary = BatchProcessor.summarize(results)
          _uiState.update { state ->
            state.copy(
              items = results,
              isRunning = false,
              progressMessage = null,
              undoStack = (state.undoStack + listOf(snapshotBefore)).takeLast(historyCap),
              redoStack = emptyList(),
              statusMessage =
                "Batch selesai: ${summary.processedSuccessCount} berhasil, ${summary.processedFailedCount} gagal, ${summary.skippedUnconfirmedCount} menunggu konfirmasi.",
            )
          }
        } catch (_: CancellationException) {
          // Batalkan dengan aman tanpa meninggalkan hasil setengah proses
          _uiState.update { state ->
            state.copy(
              items = snapshotBefore,
              isRunning = false,
              progressMessage = null,
              statusMessage = "Pemrosesan batch dibatalkan. Daftar dikembalikan seperti semula.",
            )
          }
        }
      }
  }

  fun undoBatch() {
    _uiState.update { state ->
      val prev = state.undoStack.lastOrNull() ?: return@update state
      state.copy(
        items = prev,
        undoStack = state.undoStack.dropLast(1),
        redoStack = (state.redoStack + listOf(state.items)).takeLast(MAX_BATCH_HISTORY),
        statusMessage = "Perubahan batch dibatalkan (Undo).",
      )
    }
  }

  fun redoBatch() {
    _uiState.update { state ->
      val next = state.redoStack.lastOrNull() ?: return@update state
      state.copy(
        items = next,
        undoStack = (state.undoStack + listOf(state.items)).takeLast(MAX_BATCH_HISTORY),
        redoStack = state.redoStack.dropLast(1),
        statusMessage = "Perubahan batch dipulihkan (Redo).",
      )
    }
  }

  fun onExportTreeSelected(treeUri: Uri) {
    viewModelScope.launch {
      val items = _uiState.value.items
      val exportable = items.filter { it.canBeProcessed && it.activeDocumentForExport != null }
      if (exportable.isEmpty()) {
        _uiState.update {
          it.copy(statusMessage = "Belum ada file valid yang siap diekspor.")
        }
        return@launch
      }

      val existingNames = safFileManager.listFileNamesInTree(treeUri)
      val conflicts = exportable.map { it.exportFileName }.filter { existingNames.containsKey(it) }
      val warnings = exportable.flatMap { it.warnings }.distinct()

      if (warnings.isNotEmpty() || conflicts.isNotEmpty()) {
        _uiState.update {
          it.copy(
            pendingExportTreeUri = treeUri,
            pendingExportLossWarnings = warnings,
            conflictingExportFileNames = conflicts,
          )
        }
      } else {
        executeBatchExport(treeUri, overwriteExisting = false)
      }
    }
  }

  fun confirmPendingBatchExport(overwriteExisting: Boolean) {
    val treeUri = _uiState.value.pendingExportTreeUri ?: return
    _uiState.update {
      it.copy(
        pendingExportTreeUri = null,
        pendingExportLossWarnings = emptyList(),
        conflictingExportFileNames = emptyList(),
      )
    }
    executeBatchExport(treeUri, overwriteExisting)
  }

  fun cancelPendingBatchExport() {
    _uiState.update {
      it.copy(
        pendingExportTreeUri = null,
        pendingExportLossWarnings = emptyList(),
        conflictingExportFileNames = emptyList(),
      )
    }
  }

  private fun executeBatchExport(treeUri: Uri, overwriteExisting: Boolean) {
    val currentItems = _uiState.value.items
    activeJob =
      viewModelScope.launch {
        val exportable = currentItems.filter { it.canBeProcessed && it.activeDocumentForExport != null }
        _uiState.update {
          it.copy(
            isRunning = true,
            progressCurrent = 0,
            progressTotal = exportable.size,
            progressMessage = "Menyiapkan ekspor batch...",
          )
        }

        val updatedItems = currentItems.toMutableList()
        var exportedCount = 0

        try {
          val existingFiles = safFileManager.listFileNamesInTree(treeUri).toMutableMap()
          var exportStep = 0

          for (i in updatedItems.indices) {
            ensureActive()
            val item = updatedItems[i]
            val doc = item.activeDocumentForExport
            if (!item.canBeProcessed || doc == null) continue

            exportStep++
            _uiState.update {
              it.copy(
                progressCurrent = exportStep,
                progressTotal = exportable.size,
                progressMessage = "Mengekspor ${item.exportFileName} ($exportStep/${exportable.size})...",
              )
            }

            val serialized =
              withContext(Dispatchers.Default) { BatchProcessor.serializeForExport(item) }
            val updatedItem =
              serialized.fold(
                onSuccess = { (content, includeBom) ->
                  safFileManager
                    .writeDocumentToTree(
                      treeUri = treeUri,
                      fileName = item.exportFileName,
                      mimeType = BatchProcessor.mimeTypeFor(doc.format),
                      content = content,
                      includeUtf8Bom = includeBom,
                      overwriteExisting = overwriteExisting,
                      existingFiles = existingFiles,
                    )
                    .fold(
                      onSuccess = { writtenName ->
                        exportedCount++
                        existingFiles.putIfAbsent(writtenName, treeUri)
                        item.copy(
                          status = BatchFileStatus.EXPORTED_OK,
                          exportFileName = writtenName,
                          statusDetail = "Diekspor sebagai $writtenName (${doc.format.name})",
                        )
                      },
                      onFailure = { err ->
                        if (err is CancellationException) throw err
                        item.copy(
                          status = BatchFileStatus.EXPORTED_FAILED,
                          statusDetail = err.message ?: "Gagal menulis file ekspor.",
                        )
                      },
                    )
                },
                onFailure = { err ->
                  if (err is CancellationException) throw err
                  item.copy(
                    status = BatchFileStatus.EXPORTED_FAILED,
                    statusDetail = err.message ?: "Gagal menserialisasi file.",
                  )
                },
              )
            updatedItems[i] = updatedItem
          }

          val failedExport = exportable.size - exportedCount
          _uiState.update {
            it.copy(
              items = updatedItems,
              isRunning = false,
              progressMessage = null,
              statusMessage =
                "Ekspor batch selesai: $exportedCount berhasil, $failedExport gagal.",
            )
          }
        } catch (_: CancellationException) {
          _uiState.update {
            it.copy(
              items = updatedItems,
              isRunning = false,
              progressMessage = null,
              statusMessage =
                "Ekspor batch dihentikan ($exportedCount file yang sudah selesai tersimpan utuh).",
            )
          }
        }
      }
  }

  fun clearStatusMessage() {
    _uiState.update { it.copy(statusMessage = null) }
  }

  class Factory(private val safFileManager: SafFileManager) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return BatchProcessingViewModel(safFileManager) as T
    }
  }
}
