package com.example.ui.editor

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.material.icons.automirrored.rounded.MergeType
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Forward5
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay5
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.compose.ContentFrame
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import com.example.R
import com.example.data.local.ProjectEntity
import com.example.data.preferences.SubLishSettings
import com.example.subtitle.editor.ValidationReport
import com.example.subtitle.model.SubtitleCue
import com.example.subtitle.model.SubtitleDocument
import com.example.subtitle.model.SubtitleFormat
import com.example.subtitle.parser.SubtitlePreviewResolver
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
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningContainerDark
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
  viewModel: EditorViewModel,
  onNavigateBack: () -> Unit,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val settings by viewModel.settings.collectAsStateWithLifecycle()

  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()

  var showEditDialog by remember { mutableStateOf(false) }
  var showSplitDialog by remember { mutableStateOf(false) }
  var showSyncDialog by remember { mutableStateOf(false) }
  var showExportFilenameDialog by remember { mutableStateOf(false) }
  var showUnsavedExitDialog by remember { mutableStateOf(false) }
  var showProjectInfoDialog by remember { mutableStateOf(false) }

  val triggerExportFlow = {
    showExportFilenameDialog = true
  }

  val handleBack = {
    if (uiState.hasUnsavedChanges) {
      showUnsavedExitDialog = true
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

  val relinkMediaLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) viewModel.relinkMedia(uri)
    }

  val relinkSubtitleLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) viewModel.relinkSubtitleSource(uri)
    }

  val exportDocumentLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
      if (uri != null) {
        viewModel.onExportUriChosen(uri)
      }
    }

  when (val load = uiState.loadState) {
    EditorLoadState.Loading -> {
      Scaffold(containerColor = DeepNavyBg, contentWindowInsets = WindowInsets.safeDrawing) { pad ->
        Box(
          modifier = Modifier.fillMaxSize().padding(pad),
          contentAlignment = Alignment.Center,
        ) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            CircularProgressIndicator(color = ElectricCyan)
            Text("Memuat proyek subtitle...", color = TextSecondary)
          }
        }
      }
    }

    is EditorLoadState.Error -> {
      Scaffold(
        containerColor = DeepNavyBg,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
          TopAppBar(
            title = { Text("Editor Subtitle", color = TextPrimary) },
            navigationIcon = {
              IconButton(onClick = onNavigateBack, modifier = Modifier.size(48.dp)) {
                Icon(
                  Icons.AutoMirrored.Rounded.ArrowBack,
                  contentDescription = "Kembali",
                  tint = TextPrimary,
                )
              }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = NavySurface),
          )
        },
      ) { pad ->
        Box(
          modifier = Modifier.fillMaxSize().padding(pad).padding(20.dp),
          contentAlignment = Alignment.Center,
        ) {
          Card(
            colors = CardDefaults.cardColors(containerColor = ErrorContainerDark),
            border = BorderStroke(1.dp, ErrorCoral),
            shape = RoundedCornerShape(16.dp),
          ) {
            Column(
              modifier = Modifier.padding(18.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Icon(
                Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = ErrorCoral,
                modifier = Modifier.size(36.dp),
              )
              Text(
                text = load.message,
                style = MaterialTheme.typography.bodyLarge,
                color = TextPrimary,
                textAlign = TextAlign.Center,
              )
              Button(
                onClick = onNavigateBack,
                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
              ) {
                Text("Kembali ke Dashboard")
              }
            }
          }
        }
      }
    }

    is EditorLoadState.Ready -> {
      val project = load.project
      val document = uiState.document ?: return

      val player = remember(project.id) { ExoPlayer.Builder(context).build() }
      var isPlaying by remember { mutableStateOf(false) }
      var currentPositionMs by remember { mutableLongStateOf(0L) }
      var durationMs by remember(project.id) { mutableLongStateOf(project.mediaDurationMs) }
      var playbackSpeed by remember(settings.defaultPlaybackSpeed) {
        mutableFloatStateOf(settings.defaultPlaybackSpeed)
      }
      var isUserSeeking by remember { mutableStateOf(false) }
      var seekPreviewMs by remember { mutableLongStateOf(0L) }

      LaunchedEffect(project.mediaUri) {
        runCatching {
          player.setMediaItem(MediaItem.fromUri(Uri.parse(project.mediaUri)))
          player.prepare()
          player.setPlaybackSpeed(playbackSpeed)
        }.onFailure { err ->
          viewModel.onPlayerError(err.message ?: "Gagal menyiapkan pemutar media.")
        }
      }

      LaunchedEffect(playbackSpeed) {
        runCatching { player.setPlaybackSpeed(playbackSpeed) }
      }

      DisposableEffect(player, lifecycleOwner) {
        val listener =
          object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
              isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
              if (playbackState == Player.STATE_READY && player.duration > 0L) {
                durationMs = player.duration
              }
            }

            override fun onPlayerError(error: PlaybackException) {
              viewModel.onPlayerError(
                "Media tidak dapat diputar (${error.errorCodeName}). Pastikan file tersedia dan format didukung."
              )
            }
          }

        val lifecycleObserver = LifecycleEventObserver { _, event ->
          if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
            player.pause()
          }
        }

        player.addListener(listener)
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)

        onDispose {
          lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
          player.removeListener(listener)
          player.release()
        }
      }

      LaunchedEffect(player, isPlaying) {
        while (true) {
          if (!isUserSeeking) {
            currentPositionMs = player.currentPosition.coerceAtLeast(0L)
            if (player.duration > 0L) {
              durationMs = player.duration
            }
          }
          delay(if (isPlaying) 75L else 250L)
        }
      }

      val effectivePositionMs = if (isUserSeeking) seekPreviewMs else currentPositionMs
      val activeCues =
        remember(document.format, document.cues, effectivePositionMs) {
          SubtitlePreviewResolver.resolveActiveCues(
            format = document.format,
            cues = document.cues,
            positionMs = effectivePositionMs,
          )
        }
      val activeCueIndex =
        remember(document.format, document.cues, activeCues) {
          val firstId = activeCues.firstOrNull()?.id ?: return@remember -1
          document.cues.indexOfFirst { it.id == firstId }
        }

      val listState = rememberLazyListState()
      var showProgressiveSyncPage by remember { mutableStateOf(false) }
      var showAutoRepairPage by remember { mutableStateOf(false) }
      var showToolsPage by remember { mutableStateOf(false) }

      if (showProgressiveSyncPage) {
        ProgressiveSyncScreen(
          document = document,
          currentPlayerPositionMs = currentPositionMs,
          durationMs = durationMs,
          isPlaying = isPlaying,
          onTogglePlayPause = {
            if (player.isPlaying) player.pause() else player.play()
          },
          onRewind5s = {
            val target = (player.currentPosition - 5000L).coerceAtLeast(0L)
            player.seekTo(target)
            currentPositionMs = target
          },
          onForward5s = {
            val max = if (durationMs > 0L) durationMs else Long.MAX_VALUE
            val target = (player.currentPosition + 5000L).coerceAtMost(max)
            player.seekTo(target)
            currentPositionMs = target
          },
          onSeekTo = { targetMs ->
            player.seekTo(targetMs)
            currentPositionMs = targetMs
          },
          onCalculatePreview = viewModel::calculateProgressivePreview,
          onApply = viewModel::requestProgressiveSync,
          onCancel = { showProgressiveSyncPage = false },
        )
      } else if (showAutoRepairPage) {
        AutoRepairScreen(
          document = document,
          report = uiState.autoRepairReport,
          preview = uiState.autoRepairPreview,
          selectedIssueIds = uiState.selectedRepairIssueIds,
          onInspect = { viewModel.inspectSubtitleForRepair(durationMs) },
          onToggleIssue = viewModel::toggleRepairIssueSelection,
          onSelectAllAutoFixable = viewModel::selectAllAutoFixableIssues,
          onClearSelections = viewModel::clearRepairSelections,
          onPreviewRepair = { viewModel.previewSelectedRepairs(durationMs) },
          onApplyRepair = { viewModel.applyPreviewedRepairs(durationMs) },
          onExportResult = triggerExportFlow,
          onUpdateMicroDvdFps = { fps -> viewModel.updateMicroDvdFps(fps, durationMs) },
          onCancel = {
            viewModel.clearAutoRepairSession()
            showAutoRepairPage = false
          },
        )
      } else if (showToolsPage) {
        SubtitleToolsScreen(
          document = document,
          activePreview = uiState.activeToolPreview,
          longReport = uiState.longSubtitleReport,
          canUndo = uiState.canUndo,
          canRedo = uiState.canRedo,
          onUndo = viewModel::undo,
          onRedo = viewModel::redo,
          onPreviewTool = viewModel::previewSubtitleTool,
          onApplyPreview = { viewModel.applySubtitleToolPreview() },
          onClearPreview = viewModel::clearSubtitleToolPreview,
          onInspectLongSubtitles = { maxChars, maxLines ->
            viewModel.inspectLongSubtitles(maxCharsPerLine = maxChars, maxLinesPerCue = maxLines)
          },
          onJumpToCue = { cueId ->
            viewModel.selectCue(cueId)
            showToolsPage = false
            val idx = document.cues.indexOfFirst { it.id == cueId }
            if (idx >= 0) {
              val cue = document.cues[idx]
              player.seekTo(cue.startTimeMs)
              currentPositionMs = cue.startTimeMs
              scope.launch { listState.animateScrollToItem(idx) }
            }
          },
          onCancel = {
            viewModel.clearSubtitleToolPreview()
            showToolsPage = false
          },
        )
      } else {
        Scaffold(
        containerColor = DeepNavyBg,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
          TopAppBar(
            title = {
              Column {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Text(
                    text = project.mediaFileName,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                  )
                  Surface(
                    shape = RoundedCornerShape(6.dp),
                    color =
                      if (document.format == SubtitleFormat.LRC) CyanContainer
                      else ElectricBlueContainer,
                  ) {
                    Text(
                      text = document.format.name,
                      style = MaterialTheme.typography.labelSmall,
                      color =
                        if (document.format == SubtitleFormat.LRC) ElectricCyan else TextPrimary,
                      modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                  }
                  if (uiState.hasUnsavedChanges) {
                    Box(
                      modifier = Modifier.size(8.dp).clip(CircleShape).background(WarningAmber)
                    )
                  }
                }
                Text(
                  text = "${project.projectName} • ${document.cues.size} baris",
                  style = MaterialTheme.typography.labelSmall,
                  color = TextSecondary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            },
            navigationIcon = {
              IconButton(
                onClick = handleBack,
                modifier = Modifier.size(48.dp).testTag("editor_back_button"),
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
                onClick = { showProjectInfoDialog = true },
                modifier = Modifier.size(48.dp).testTag("project_info_button"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Info,
                  contentDescription = "Info dan Riwayat Proyek",
                  tint = if (uiState.isSubtitleSourceAccessible) TextPrimary else WarningAmber,
                )
              }
              IconButton(
                onClick = viewModel::toggleSearchBar,
                modifier = Modifier.size(48.dp).testTag("toggle_search_button"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Search,
                  contentDescription = "Cari dan Ganti Teks",
                  tint = if (uiState.isSearchVisible) ElectricCyan else TextPrimary,
                )
              }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = NavySurface),
          )
        },
        bottomBar = {
          EditorBottomActionBar(
            hasSelection = uiState.selectedCue != null || document.cues.isNotEmpty(),
            hasEditableSelection = uiState.selectedCue != null,
            canUndo = uiState.canUndo,
            canRedo = uiState.canRedo,
            isBusy = uiState.isSavingOrExporting,
            onSyncClick = { showSyncDialog = true },
            onEditClick = { showEditDialog = true },
            onUndoClick = viewModel::undo,
            onRedoClick = viewModel::redo,
            onSaveClick = { viewModel.saveWorkingCopy() },
            onExportClick = triggerExportFlow,
          )
        },
      ) { innerPadding ->
        BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
          val isWide = maxWidth >= 720.dp
          val isCompactHeight = maxHeight < 700.dp

          if (isWide) {
            Row(modifier = Modifier.fillMaxSize()) {
              PlayerTopSection(
                project = project,
                player = player,
                isPlaying = isPlaying,
                currentPositionMs = effectivePositionMs,
                durationMs = durationMs,
                playbackSpeed = playbackSpeed,
                subtitleFormat = document.format,
                activeCues = activeCues,
                settings = settings,
                playerError = uiState.playerError,
                onSeekPreview = {
                  isUserSeeking = true
                  seekPreviewMs = it
                },
                onSeekCommit = { targetMs ->
                  isUserSeeking = false
                  player.seekTo(targetMs)
                  currentPositionMs = targetMs
                },
                onTogglePlayPause = {
                  if (player.isPlaying) player.pause() else player.play()
                },
                onRewind5s = {
                  val target = (player.currentPosition - 5000L).coerceAtLeast(0L)
                  player.seekTo(target)
                  currentPositionMs = target
                },
                onForward5s = {
                  val max = if (durationMs > 0L) durationMs else Long.MAX_VALUE
                  val target = (player.currentPosition + 5000L).coerceAtMost(max)
                  player.seekTo(target)
                  currentPositionMs = target
                },
                onChangeSpeed = { playbackSpeed = it },
                onRelinkMedia = {
                  relinkMediaLauncher.launch(
                    arrayOf(if (project.isVideo) "video/*" else "audio/*")
                  )
                },
                modifier = Modifier.weight(0.45f).fillMaxHeight().padding(10.dp),
              )

              Column(modifier = Modifier.weight(0.55f).fillMaxHeight()) {
                AnimatedVisibility(visible = !uiState.isSubtitleSourceAccessible) {
                  MissingSubtitleSourceBanner(
                    fileName = project.subtitleFileName,
                    onRelink = { relinkSubtitleLauncher.launch(arrayOf("*/*")) },
                  )
                }

                EditorCueToolbarAndSearch(
                  uiState = uiState,
                  onAddCue = { viewModel.addNewCueAfterSelection() },
                  onSplitCue = { showSplitDialog = true },
                  onMergeCue = viewModel::mergeSelectedWithNext,
                  onDeleteCue = viewModel::deleteSelectedCue,
                  onOpenProgressiveSync = { showProgressiveSyncPage = true },
                  onOpenAutoRepair = {
                    viewModel.inspectSubtitleForRepair(durationMs)
                    showAutoRepairPage = true
                  },
                  onOpenTools = { showToolsPage = true },
                  onSearchQueryChange = { q ->
                    val firstId = viewModel.updateSearchQuery(q)
                    if (firstId != null) {
                      val idx = document.cues.indexOfFirst { it.id == firstId }
                      if (idx >= 0) scope.launch { listState.animateScrollToItem(idx) }
                    }
                  },
                  onReplaceQueryChange = viewModel::updateReplaceQuery,
                  onToggleCase = viewModel::toggleSearchCaseSensitivity,
                  onPrevMatch = {
                    viewModel.navigateSearchMatch(-1)?.let { cue ->
                      val idx = document.cues.indexOfFirst { it.id == cue.id }
                      if (idx >= 0) scope.launch { listState.animateScrollToItem(idx) }
                    }
                  },
                  onNextMatch = {
                    viewModel.navigateSearchMatch(1)?.let { cue ->
                      val idx = document.cues.indexOfFirst { it.id == cue.id }
                      if (idx >= 0) scope.launch { listState.animateScrollToItem(idx) }
                    }
                  },
                  onReplaceOne = viewModel::replaceCurrentMatch,
                  onReplaceAll = viewModel::replaceAllMatches,
                  onCloseSearch = viewModel::toggleSearchBar,
                )

                SubtitleListSection(
                  document = document,
                  validationReport = uiState.validationReport,
                  matchingCueIds = uiState.matchingCueIds.toSet(),
                  selectedCueId = uiState.selectedCueId,
                  activeCueIndex = activeCueIndex,
                  settings = settings,
                  listState = listState,
                  onSelectCue = { cue ->
                    viewModel.selectCue(cue.id)
                    player.seekTo(cue.startTimeMs)
                    currentPositionMs = cue.startTimeMs
                  },
                  modifier = Modifier.weight(1f).fillMaxWidth(),
                )
              }
            }
          } else {
            Column(modifier = Modifier.fillMaxSize()) {
              PlayerTopSection(
                project = project,
                player = player,
                isPlaying = isPlaying,
                currentPositionMs = effectivePositionMs,
                durationMs = durationMs,
                playbackSpeed = playbackSpeed,
                subtitleFormat = document.format,
                activeCues = activeCues,
                settings = settings,
                playerError = uiState.playerError,
                onSeekPreview = {
                  isUserSeeking = true
                  seekPreviewMs = it
                },
                onSeekCommit = { targetMs ->
                  isUserSeeking = false
                  player.seekTo(targetMs)
                  currentPositionMs = targetMs
                },
                onTogglePlayPause = {
                  if (player.isPlaying) player.pause() else player.play()
                },
                onRewind5s = {
                  val target = (player.currentPosition - 5000L).coerceAtLeast(0L)
                  player.seekTo(target)
                  currentPositionMs = target
                },
                onForward5s = {
                  val max = if (durationMs > 0L) durationMs else Long.MAX_VALUE
                  val target = (player.currentPosition + 5000L).coerceAtMost(max)
                  player.seekTo(target)
                  currentPositionMs = target
                },
                onChangeSpeed = { playbackSpeed = it },
                onRelinkMedia = {
                  relinkMediaLauncher.launch(
                    arrayOf(if (project.isVideo) "video/*" else "audio/*")
                  )
                },
                isCompactHeight = isCompactHeight,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
              )

              AnimatedVisibility(visible = !uiState.isSubtitleSourceAccessible) {
                MissingSubtitleSourceBanner(
                  fileName = project.subtitleFileName,
                  onRelink = { relinkSubtitleLauncher.launch(arrayOf("*/*")) },
                )
              }

              EditorCueToolbarAndSearch(
                uiState = uiState,
                onAddCue = { viewModel.addNewCueAfterSelection() },
                onSplitCue = { showSplitDialog = true },
                onMergeCue = viewModel::mergeSelectedWithNext,
                onDeleteCue = viewModel::deleteSelectedCue,
                onOpenProgressiveSync = { showProgressiveSyncPage = true },
                onOpenAutoRepair = {
                  viewModel.inspectSubtitleForRepair(durationMs)
                  showAutoRepairPage = true
                },
                onOpenTools = { showToolsPage = true },
                onSearchQueryChange = { q ->
                  val firstId = viewModel.updateSearchQuery(q)
                  if (firstId != null) {
                    val idx = document.cues.indexOfFirst { it.id == firstId }
                    if (idx >= 0) scope.launch { listState.animateScrollToItem(idx) }
                  }
                },
                onReplaceQueryChange = viewModel::updateReplaceQuery,
                onToggleCase = viewModel::toggleSearchCaseSensitivity,
                onPrevMatch = {
                  viewModel.navigateSearchMatch(-1)?.let { cue ->
                    val idx = document.cues.indexOfFirst { it.id == cue.id }
                    if (idx >= 0) scope.launch { listState.animateScrollToItem(idx) }
                  }
                },
                onNextMatch = {
                  viewModel.navigateSearchMatch(1)?.let { cue ->
                    val idx = document.cues.indexOfFirst { it.id == cue.id }
                    if (idx >= 0) scope.launch { listState.animateScrollToItem(idx) }
                  }
                },
                onReplaceOne = viewModel::replaceCurrentMatch,
                onReplaceAll = viewModel::replaceAllMatches,
                onCloseSearch = viewModel::toggleSearchBar,
              )

              SubtitleListSection(
                document = document,
                validationReport = uiState.validationReport,
                matchingCueIds = uiState.matchingCueIds.toSet(),
                selectedCueId = uiState.selectedCueId,
                activeCueIndex = activeCueIndex,
                settings = settings,
                listState = listState,
                onSelectCue = { cue ->
                  viewModel.selectCue(cue.id)
                  player.seekTo(cue.startTimeMs)
                  currentPositionMs = cue.startTimeMs
                },
                modifier = Modifier.weight(1f).fillMaxWidth(),
              )
            }
          }
        }
      }
      }

      // Dialogs
      val selectedCue = uiState.selectedCue
      if (showEditDialog && selectedCue != null) {
        EditCueDialog(
          cue = selectedCue,
          format = document.format,
          onDismiss = { showEditDialog = false },
          onSave = { startMs, endMs, text ->
            viewModel.updateCue(selectedCue.id, startMs, endMs, text)
            showEditDialog = false
          },
        )
      }

      if (showSplitDialog && selectedCue != null) {
        SplitCueDialog(
          cue = selectedCue,
          format = document.format,
          onDismiss = { showSplitDialog = false },
          onConfirmSplit = { firstText, secondText, splitTimeMs ->
            viewModel.splitSelectedCue(firstText, secondText, splitTimeMs)
            showSplitDialog = false
          },
        )
      }

      if (showSyncDialog) {
        SynchronizationHubDialog(
          selectedCue = selectedCue,
          selectedCueNumber = (uiState.selectedCueIndex + 1).coerceAtLeast(1),
          totalCues = document.cues.size,
          format = document.format,
          currentPlayerPositionMs = currentPositionMs,
          onComputePreview = viewModel::previewShift,
          onSnapSingleCueToPosition = {
            viewModel.syncSelectedCueToPosition(currentPositionMs)
          },
          onNudgeSingleCueMs = { delta -> viewModel.nudgeSelectedCue(delta) },
          onApplyGlobalSync = { delta -> viewModel.requestGlobalSync(delta) },
          onApplyRangeSync = { startRow, endRow, delta ->
            viewModel.requestRangeSync(startRow, endRow, delta)
          },
          onOpenProgressiveSync = {
            showSyncDialog = false
            showProgressiveSyncPage = true
          },
          onDismiss = { showSyncDialog = false },
        )
      }

      uiState.pendingNegativeSync?.let { pending ->
        NegativeTimestampConfirmDialog(
          negativeCount = pending.negativeCount,
          onConfirm = viewModel::confirmNegativeSync,
          onDismiss = viewModel::cancelNegativeSync,
        )
      }

      uiState.pendingNegativeProgressiveSync?.let { pending ->
        NegativeTimestampConfirmDialog(
          negativeCount = pending.negativeCount,
          onConfirm = {
            viewModel.confirmNegativeProgressiveSync()
            showProgressiveSyncPage = false
          },
          onDismiss = viewModel::cancelNegativeProgressiveSync,
        )
      }

      if (showExportFilenameDialog) {
        val baseName = project.projectName.ifBlank { "sublish_export" }
        ExportFilenameDialog(
          baseName = baseName,
          document = document,
          onDismiss = { showExportFilenameDialog = false },
          onConfirmExportConfig = { chosenName, targetFormat, targetFps ->
            viewModel.setExportTarget(targetFormat, targetFps)
            showExportFilenameDialog = false
            exportDocumentLauncher.launch(chosenName)
          },
        )
      }

      if (showProjectInfoDialog) {
        ProjectInfoAndHistoryDialog(
          project = project,
          isMediaAccessible = uiState.isMediaAccessible,
          isSubtitleSourceAccessible = uiState.isSubtitleSourceAccessible,
          lastWorkStatus = uiState.lastWorkStatus,
          syncHistory = uiState.syncHistory,
          repairHistory = uiState.repairHistory,
          onRenameProject = viewModel::renameProject,
          onRelinkMedia = {
            relinkMediaLauncher.launch(arrayOf(if (project.isVideo) "video/*" else "audio/*"))
          },
          onRelinkSubtitleSource = {
            relinkSubtitleLauncher.launch(arrayOf("*/*"))
          },
          onDismiss = { showProjectInfoDialog = false },
        )
      }

      if (uiState.pendingOverwriteUri != null) {
        OverwriteConfirmDialog(
          onConfirm = viewModel::confirmOverwriteExport,
          onDismiss = viewModel::cancelOverwriteExport,
        )
      }

      if (showUnsavedExitDialog) {
        AlertDialog(
          onDismissRequest = { showUnsavedExitDialog = false },
          containerColor = DarkSlateElevated,
          titleContentColor = TextPrimary,
          textContentColor = TextSecondary,
          title = { Text("Simpan Perubahan?") },
          text = { Text("Ada perubahan yang belum disimpan ke salinan kerja proyek ini.") },
          confirmButton = {
            Button(
              onClick = {
                showUnsavedExitDialog = false
                viewModel.saveWorkingCopy { onNavigateBack() }
              },
              colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
            ) {
              Text("Simpan & Keluar")
            }
          },
          dismissButton = {
            Row {
              TextButton(
                onClick = {
                  showUnsavedExitDialog = false
                  onNavigateBack()
                }
              ) {
                Text("Buang", color = ErrorCoral)
              }
              TextButton(onClick = { showUnsavedExitDialog = false }) {
                Text("Batal", color = TextSecondary)
              }
            }
          },
        )
      }
    }
  }
}

@Composable
private fun MissingSubtitleSourceBanner(
  fileName: String,
  onRelink: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = WarningContainerDark,
    border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.65f)),
    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = "File sumber \"$fileName\" dipindah / izin dicabut. Salinan kerja tetap aman.",
        style = MaterialTheme.typography.labelSmall,
        color = WarningAmber,
        modifier = Modifier.weight(1f).padding(end = 8.dp),
      )
      TextButton(onClick = onRelink, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
        Text("Taut Ulang", color = ElectricCyan, style = MaterialTheme.typography.labelMedium)
      }
    }
  }
}

@Composable
private fun EditorCueToolbarAndSearch(
  uiState: EditorUiState,
  onAddCue: () -> Unit,
  onSplitCue: () -> Unit,
  onMergeCue: () -> Unit,
  onDeleteCue: () -> Unit,
  onOpenProgressiveSync: () -> Unit,
  onOpenAutoRepair: () -> Unit,
  onOpenTools: () -> Unit,
  onSearchQueryChange: (String) -> Unit,
  onReplaceQueryChange: (String) -> Unit,
  onToggleCase: () -> Unit,
  onPrevMatch: () -> Unit,
  onNextMatch: () -> Unit,
  onReplaceOne: () -> Unit,
  onReplaceAll: () -> Unit,
  onCloseSearch: () -> Unit,
) {
  Column(modifier = Modifier.fillMaxWidth()) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 10.dp, vertical = 4.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      CueToolChip(
        icon = Icons.Rounded.Add,
        label = "Tambah",
        enabled = true,
        accent = ElectricCyan,
        testTag = "add_cue_button",
        onClick = onAddCue,
      )
      CueToolChip(
        icon = Icons.AutoMirrored.Rounded.CallSplit,
        label = "Pecah",
        enabled = uiState.selectedCue != null,
        accent = ElectricBlue,
        testTag = "split_cue_button",
        onClick = onSplitCue,
      )
      CueToolChip(
        icon = Icons.AutoMirrored.Rounded.MergeType,
        label = "Gabung",
        enabled = uiState.canMergeSelectedWithNext,
        accent = ElectricCyan,
        testTag = "merge_cue_button",
        onClick = onMergeCue,
      )
      CueToolChip(
        icon = Icons.Rounded.Timeline,
        label = "Progresif",
        enabled = (uiState.document?.cues?.size ?: 0) >= 2,
        accent = ElectricCyan,
        testTag = "open_progressive_sync_chip",
        onClick = onOpenProgressiveSync,
      )
      CueToolChip(
        icon = Icons.Rounded.Build,
        label = "Perbaiki",
        enabled = true,
        accent = WarningAmber,
        testTag = "open_auto_repair_chip",
        onClick = onOpenAutoRepair,
      )
      CueToolChip(
        icon = Icons.Rounded.AutoFixHigh,
        label = "Alat",
        enabled = true,
        accent = ElectricCyan,
        testTag = "open_subtitle_tools_chip",
        onClick = onOpenTools,
      )
      CueToolChip(
        icon = Icons.Rounded.DeleteOutline,
        label = "Hapus",
        enabled = uiState.selectedCue != null,
        accent = ErrorCoral,
        testTag = "delete_cue_button",
        onClick = onDeleteCue,
      )
    }

    AnimatedVisibility(visible = uiState.isSearchVisible) {
      SearchReplaceBar(
        searchQuery = uiState.searchQuery,
        replaceQuery = uiState.replaceQuery,
        ignoreCase = uiState.searchIgnoreCase,
        matchCount = uiState.matchingCueIds.size,
        activeMatchIndex = uiState.activeMatchIndex,
        onSearchQueryChange = onSearchQueryChange,
        onReplaceQueryChange = onReplaceQueryChange,
        onToggleCaseSensitivity = onToggleCase,
        onPreviousMatch = onPrevMatch,
        onNextMatch = onNextMatch,
        onReplaceOne = onReplaceOne,
        onReplaceAll = onReplaceAll,
        onClose = onCloseSearch,
      )
    }
  }
}

@Composable
private fun CueToolChip(
  icon: ImageVector,
  label: String,
  enabled: Boolean,
  accent: Color,
  testTag: String,
  onClick: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = if (enabled) DarkSlateCard else DarkSlateCard.copy(alpha = 0.5f),
    border =
      BorderStroke(
        1.dp,
        if (enabled) accent.copy(alpha = 0.45f) else SubtleBorderNavy.copy(alpha = 0.5f),
      ),
    modifier =
      Modifier.height(38.dp)
        .clip(RoundedCornerShape(10.dp))
        .clickable(enabled = enabled, onClick = onClick)
        .testTag(testTag),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = label,
        tint = if (enabled) accent else TextMuted,
        modifier = Modifier.size(16.dp),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = if (enabled) TextPrimary else TextMuted,
      )
    }
  }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun PlayerTopSection(
  project: ProjectEntity,
  player: Player,
  isPlaying: Boolean,
  currentPositionMs: Long,
  durationMs: Long,
  playbackSpeed: Float,
  subtitleFormat: SubtitleFormat,
  activeCues: List<SubtitleCue>,
  settings: SubLishSettings,
  playerError: String?,
  onSeekPreview: (Long) -> Unit,
  onSeekCommit: (Long) -> Unit,
  onTogglePlayPause: () -> Unit,
  onRewind5s: () -> Unit,
  onForward5s: () -> Unit,
  onChangeSpeed: (Float) -> Unit,
  onRelinkMedia: () -> Unit,
  isCompactHeight: Boolean = false,
  modifier: Modifier = Modifier,
) {
  var speedMenuExpanded by remember { mutableStateOf(false) }

  Card(
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = DarkSlateCard),
    border = BorderStroke(1.dp, SubtleBorderNavy),
    modifier = modifier,
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .then(
              if (project.isVideo) {
                Modifier.aspectRatio(16f / 9f).heightIn(max = if (isCompactHeight) 168.dp else 205.dp)
              } else {
                Modifier.height(if (isCompactHeight) 110.dp else 136.dp)
              }
            )
            .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
            .background(Color.Black),
        contentAlignment = Alignment.Center,
      ) {
        if (project.isVideo) {
          ContentFrame(
            player = player,
            modifier = Modifier.fillMaxSize(),
            surfaceType = SURFACE_TYPE_TEXTURE_VIEW,
            contentScale = ContentScale.Fit,
          )
        } else {
          AudioStudioBackdrop(fileName = project.mediaFileName, isPlaying = isPlaying)
        }

        if (activeCues.isNotEmpty() && playerError == null) {
          Box(
            modifier =
              Modifier.align(Alignment.BottomCenter)
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(DeepNavyBg.copy(alpha = 0.84f))
                .padding(horizontal = 12.dp, vertical = 6.dp),
          ) {
            Text(
              text =
                activeCues.joinToString("\n") {
                  SubtitlePreviewResolver.formatTextForOverlay(subtitleFormat, it.text)
                },
              fontSize = settings.previewFontSizeSp.sp,
              lineHeight = (settings.previewFontSizeSp + 5f).sp,
              color = TextPrimary,
              fontWeight = FontWeight.SemiBold,
              textAlign = TextAlign.Center,
              modifier = Modifier.testTag("active_subtitle_overlay"),
            )
          }
        }

        if (playerError != null) {
          Box(
            modifier =
              Modifier.fillMaxSize()
                .background(DeepNavyBg.copy(alpha = 0.92f))
                .padding(14.dp),
            contentAlignment = Alignment.Center,
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = ErrorCoral,
                modifier = Modifier.size(28.dp),
              )
              Text(
                text = playerError,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
                textAlign = TextAlign.Center,
              )
              Button(
                onClick = onRelinkMedia,
                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
              ) {
                Text("Pilih Ulang Media", style = MaterialTheme.typography.labelLarge)
              }
            }
          }
        }
      }

      val safeDuration = durationMs.coerceAtLeast(1L)
      Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
      ) {
        Slider(
          value = currentPositionMs.coerceIn(0L, safeDuration).toFloat(),
          onValueChange = { onSeekPreview(it.toLong()) },
          onValueChangeFinished = { onSeekCommit(currentPositionMs) },
          valueRange = 0f..safeDuration.toFloat(),
          colors =
            SliderDefaults.colors(
              thumbColor = ElectricCyan,
              activeTrackColor = ElectricCyan,
              inactiveTrackColor = SubtleBorderNavy,
            ),
          modifier = Modifier.fillMaxWidth().height(26.dp).testTag("player_seek_bar"),
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = TimestampFormatter.formatDisplayClock(currentPositionMs),
            style = MaterialTheme.typography.labelSmall,
            color = ElectricCyan,
          )
          Text(
            text = TimestampFormatter.formatDisplayClock(durationMs),
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 2.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            IconButton(
              onClick = onRewind5s,
              modifier = Modifier.size(48.dp).testTag("rewind_5s_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Replay5,
                contentDescription = "Mundur 5 detik",
                tint = TextPrimary,
              )
            }

            Surface(shape = CircleShape, color = ElectricBlue, modifier = Modifier.size(46.dp)) {
              IconButton(
                onClick = onTogglePlayPause,
                modifier = Modifier.fillMaxSize().testTag("play_pause_button"),
              ) {
                Icon(
                  imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                  contentDescription = if (isPlaying) "Jeda" else "Putar",
                  tint = TextPrimary,
                )
              }
            }

            IconButton(
              onClick = onForward5s,
              modifier = Modifier.size(48.dp).testTag("forward_5s_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Forward5,
                contentDescription = "Maju 5 detik",
                tint = TextPrimary,
              )
            }
          }

          Box {
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = NavySurface,
              border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f)),
              modifier =
                Modifier.height(38.dp)
                  .clip(RoundedCornerShape(10.dp))
                  .clickable { speedMenuExpanded = true }
                  .testTag("speed_selector_button"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Speed,
                  contentDescription = "Kecepatan pemutaran",
                  tint = ElectricCyan,
                  modifier = Modifier.size(16.dp),
                )
                Text(
                  text = "${playbackSpeed}x",
                  style = MaterialTheme.typography.labelMedium,
                  color = TextPrimary,
                )
              }
            }

            DropdownMenu(
              expanded = speedMenuExpanded,
              onDismissRequest = { speedMenuExpanded = false },
              containerColor = DarkSlateElevated,
            ) {
              listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { speed ->
                DropdownMenuItem(
                  text = {
                    Text(
                      text = "${speed}x",
                      color = if (speed == playbackSpeed) ElectricCyan else TextPrimary,
                    )
                  },
                  onClick = {
                    onChangeSpeed(speed)
                    speedMenuExpanded = false
                  },
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun AudioStudioBackdrop(fileName: String, isPlaying: Boolean) {
  val infiniteTransition = rememberInfiniteTransition(label = "eq")
  val pulse by
    infiniteTransition.animateFloat(
      initialValue = 0.35f,
      targetValue = 1.0f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 650, easing = LinearEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "pulse",
    )

  Box(modifier = Modifier.fillMaxSize()) {
    Image(
      painter = painterResource(id = R.drawable.img_audio_backdrop_1796550007408),
      contentDescription = "Latar Audio Studio",
      contentScale = ContentScale.Crop,
      modifier = Modifier.fillMaxSize(),
    )
    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(
            Brush.verticalGradient(
              colors = listOf(DeepNavyBg.copy(alpha = 0.55f), DeepNavyBg.copy(alpha = 0.85f))
            )
          )
    )
    Row(
      modifier = Modifier.align(Alignment.TopStart).padding(12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Surface(shape = CircleShape, color = CyanContainer) {
        Icon(
          imageVector = Icons.Rounded.Audiotrack,
          contentDescription = null,
          tint = ElectricCyan,
          modifier = Modifier.padding(6.dp).size(16.dp),
        )
      }
      Text(
        text = fileName,
        style = MaterialTheme.typography.labelLarge,
        color = TextPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f, fill = false),
      )
      Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.height(18.dp),
      ) {
        listOf(0.5f, 1.0f, 0.7f, 0.9f).forEachIndexed { idx, base ->
          val factor = if (isPlaying) ((pulse + idx * 0.2f) % 1.0f).coerceIn(0.3f, 1f) else 0.3f
          Box(
            modifier =
              Modifier.width(3.dp)
                .height((16 * base * factor).dp)
                .clip(RoundedCornerShape(2.dp))
                .background(ElectricCyan)
          )
        }
      }
    }
  }
}

@Composable
private fun SubtitleListSection(
  document: SubtitleDocument,
  validationReport: ValidationReport,
  matchingCueIds: Set<String>,
  selectedCueId: String?,
  activeCueIndex: Int,
  settings: SubLishSettings,
  listState: androidx.compose.foundation.lazy.LazyListState,
  onSelectCue: (SubtitleCue) -> Unit,
  modifier: Modifier = Modifier,
) {
  LaunchedEffect(activeCueIndex, settings.autoScrollToActiveCue) {
    if (settings.autoScrollToActiveCue && activeCueIndex >= 0) {
      val visible = listState.layoutInfo.visibleItemsInfo.any { it.index == activeCueIndex }
      if (!visible) {
        listState.animateScrollToItem(activeCueIndex)
      }
    }
  }

  Column(modifier = modifier) {
    AnimatedVisibility(
      visible =
        document.lrcMetadata.isNotEmpty() ||
          validationReport.invalidCount > 0 ||
          validationReport.overlapCount > 0
    ) {
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (document.lrcMetadata.isNotEmpty()) {
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = CyanContainer.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.35f)),
          ) {
            val summaryText =
              document.lrcMetadata.take(3).joinToString(" • ") { "[${it.tag}:${it.value}]" }
            Text(
              text = summaryText,
              style = MaterialTheme.typography.labelSmall,
              color = ElectricCyan,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
        }
        if (validationReport.invalidCount > 0) {
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = ErrorContainerDark,
            border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.6f)),
          ) {
            Text(
              text = "${validationReport.invalidCount} tidak valid",
              style = MaterialTheme.typography.labelSmall,
              color = ErrorCoral,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
        }
        if (validationReport.overlapCount > 0) {
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = WarningContainerDark,
            border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.6f)),
          ) {
            Text(
              text = "${validationReport.overlapCount} tumpang tindih",
              style = MaterialTheme.typography.labelSmall,
              color = WarningAmber,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
        }
      }
    }

    LazyColumn(
      state = listState,
      contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.fillMaxSize().testTag("subtitle_cue_list"),
    ) {
      itemsIndexed(document.cues, key = { _, cue -> cue.id }) { index, cue ->
        val isActive = index == activeCueIndex
        val isSelected = cue.id == selectedCueId
        val isSearchMatch = matchingCueIds.contains(cue.id)
        val invalidMsg = validationReport.invalidCueMessages[cue.id]
        val overlapMsg = validationReport.overlapCueMessages[cue.id]
        SubtitleCueRowCard(
          cue = cue,
          displayNumber = index + 1,
          format = document.format,
          isActive = isActive,
          isSelected = isSelected,
          isSearchMatch = isSearchMatch,
          invalidMessage = invalidMsg,
          overlapMessage = overlapMsg,
          showErrors = settings.highlightCueErrors,
          onClick = { onSelectCue(cue) },
        )
      }
    }
  }
}

@Composable
private fun SubtitleCueRowCard(
  cue: SubtitleCue,
  displayNumber: Int,
  format: SubtitleFormat,
  isActive: Boolean,
  isSelected: Boolean,
  isSearchMatch: Boolean,
  invalidMessage: String?,
  overlapMessage: String?,
  showErrors: Boolean,
  onClick: () -> Unit,
) {
  val hasAnyIssue = (invalidMessage != null || overlapMessage != null) && showErrors
  val borderColor =
    when {
      isActive -> ElectricCyan
      isSelected -> ElectricBlue
      isSearchMatch -> ElectricCyan.copy(alpha = 0.8f)
      invalidMessage != null && showErrors -> ErrorCoral.copy(alpha = 0.8f)
      overlapMessage != null && showErrors -> WarningAmber.copy(alpha = 0.75f)
      else -> SubtleBorderNavy
    }
  val containerColor =
    when {
      isActive -> CyanContainer.copy(alpha = 0.45f)
      isSelected -> ElectricBlueContainer.copy(alpha = 0.45f)
      isSearchMatch -> CyanContainer.copy(alpha = 0.25f)
      else -> DarkSlateCard
    }

  Card(
    shape = RoundedCornerShape(12.dp),
    colors = CardDefaults.cardColors(containerColor = containerColor),
    border = BorderStroke(if (isActive || isSelected || isSearchMatch) 1.5.dp else 1.dp, borderColor),
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .clickable(onClick = onClick)
        .testTag("cue_row_$displayNumber"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(6.dp),
          color = if (isActive) ElectricCyan else NavySurface,
        ) {
          Text(
            text = "#$displayNumber",
            style = MaterialTheme.typography.labelSmall,
            color = if (isActive) DeepNavyBg else TextSecondary,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
          )
        }

        if (format.usesIntervalTimestamps) {
          val startLabel = TimestampFormatter.formatTimestampForFormat(format, cue.startTimeMs)
          val endLabel =
            TimestampFormatter.formatTimestampForFormat(format, cue.endTimeMs ?: cue.startTimeMs)
          val frameSuffix =
            if (format == SubtitleFormat.MICRODVD_SUB && cue.startFrame != null && cue.endFrame != null) {
              "  •  {${cue.startFrame}}{${cue.endFrame}}"
            } else ""
          val styleSuffix =
            if ((format == SubtitleFormat.ASS || format == SubtitleFormat.SSA) && cue.assMeta != null) {
              "  •  ${cue.assMeta.style}"
            } else ""
          Text(
            text = "$startLabel  |  $endLabel$frameSuffix$styleSuffix",
            style = MaterialTheme.typography.labelMedium,
            color = if (isActive) ElectricCyan else TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
        } else {
          Text(
            text =
              if (cue.hasError && cue.rawTimestampTag == null) "[Tanpa Timestamp]"
              else TimestampFormatter.formatLrcTimestamp(cue.startTimeMs),
            style = MaterialTheme.typography.labelMedium,
            color =
              if (cue.hasError && cue.rawTimestampTag == null) WarningAmber
              else if (isActive) ElectricCyan
              else TextSecondary,
            modifier = Modifier.weight(1f),
          )
        }

        if (hasAnyIssue) {
          Icon(
            imageVector = Icons.Rounded.WarningAmber,
            contentDescription = invalidMessage ?: overlapMessage ?: "Peringatan",
            tint = if (invalidMessage != null) ErrorCoral else WarningAmber,
            modifier = Modifier.size(18.dp),
          )
        }
      }

      Text(
        text = cue.text.ifBlank { "(Teks kosong)" },
        style = MaterialTheme.typography.bodyLarge,
        color = if (cue.text.isBlank()) TextMuted else TextPrimary,
      )

      if (showErrors && invalidMessage != null) {
        Text(
          text = invalidMessage,
          style = MaterialTheme.typography.labelSmall,
          color = ErrorCoral,
        )
      }
      if (showErrors && overlapMessage != null) {
        Text(
          text = overlapMessage,
          style = MaterialTheme.typography.labelSmall,
          color = WarningAmber,
        )
      }
    }
  }
}

@Composable
private fun EditorBottomActionBar(
  hasSelection: Boolean,
  hasEditableSelection: Boolean,
  canUndo: Boolean,
  canRedo: Boolean,
  isBusy: Boolean,
  onSyncClick: () -> Unit,
  onEditClick: () -> Unit,
  onUndoClick: () -> Unit,
  onRedoClick: () -> Unit,
  onSaveClick: () -> Unit,
  onExportClick: () -> Unit,
) {
  Surface(
    color = NavySurface,
    border = BorderStroke(1.dp, SubtleBorderNavy),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 6.dp, vertical = 6.dp),
      horizontalArrangement = Arrangement.SpaceEvenly,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      BottomActionItem(
        icon = Icons.Rounded.Sync,
        label = stringResource(R.string.btn_sync),
        enabled = hasSelection && !isBusy,
        accent = ElectricCyan,
        testTag = "sync_button",
        onClick = onSyncClick,
      )
      BottomActionItem(
        icon = Icons.Rounded.Edit,
        label = stringResource(R.string.btn_edit),
        enabled = hasEditableSelection && !isBusy,
        accent = ElectricCyan,
        testTag = "edit_button",
        onClick = onEditClick,
      )
      BottomActionItem(
        icon = Icons.AutoMirrored.Rounded.Undo,
        label = stringResource(R.string.btn_undo),
        enabled = canUndo && !isBusy,
        accent = TextPrimary,
        testTag = "undo_button",
        onClick = onUndoClick,
      )
      BottomActionItem(
        icon = Icons.AutoMirrored.Rounded.Redo,
        label = stringResource(R.string.btn_redo),
        enabled = canRedo && !isBusy,
        accent = TextPrimary,
        testTag = "redo_button",
        onClick = onRedoClick,
      )
      BottomActionItem(
        icon = Icons.Rounded.Save,
        label = stringResource(R.string.btn_save),
        enabled = !isBusy,
        accent = ElectricBlue,
        testTag = "save_button",
        onClick = onSaveClick,
      )
      BottomActionItem(
        icon = Icons.Rounded.FileUpload,
        label = stringResource(R.string.btn_export),
        enabled = !isBusy,
        accent = ElectricCyan,
        testTag = "export_button",
        onClick = onExportClick,
      )
    }
  }
}

@Composable
private fun BottomActionItem(
  icon: ImageVector,
  label: String,
  enabled: Boolean,
  accent: Color,
  testTag: String,
  onClick: () -> Unit,
) {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
    modifier =
      Modifier.clip(RoundedCornerShape(10.dp))
        .clickable(enabled = enabled, onClick = onClick)
        .padding(horizontal = 6.dp, vertical = 6.dp)
        .heightIn(min = 48.dp)
        .testTag(testTag),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = label,
      tint = if (enabled) accent else TextMuted,
      modifier = Modifier.size(22.dp),
    )
    Spacer(Modifier.height(2.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = if (enabled) TextPrimary else TextMuted,
      maxLines = 1,
    )
  }
}
