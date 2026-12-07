package com.example

import android.content.Context
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.SubLishDatabase
import com.example.data.preferences.SettingsRepository
import com.example.data.repository.ProjectRepository
import com.example.data.repository.ValidatedSubtitleSummary
import com.example.data.saf.MediaFileInfo
import com.example.data.saf.SafFileManager
import com.example.subtitle.model.SubtitleFormat
import com.example.subtitle.parser.SrtParser
import com.example.ui.dashboard.DashboardScreen
import com.example.ui.dashboard.DashboardViewModel
import com.example.ui.editor.EditorLoadState
import com.example.ui.editor.EditorViewModel
import com.example.ui.theme.SubLishTheme
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SubLishRobolectricTest {

  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var context: Context
  private lateinit var db: SubLishDatabase
  private lateinit var repository: ProjectRepository
  private lateinit var settingsRepository: SettingsRepository

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    db = Room.inMemoryDatabaseBuilder(context, SubLishDatabase::class.java).allowMainThreadQueries().build()
    repository = ProjectRepository(db.projectDao(), SafFileManager(context))
    settingsRepository = SettingsRepository(context)
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun `working copy save and export do not overwrite original source file`() = runTest {
    val sourceSub = File(context.cacheDir, "original_source.srt")
    val originalContent = "1\n00:00:01,000 --> 00:00:03,000\nTeks Asli\n"
    sourceSub.writeText(originalContent)

    val dummyVideo = File(context.cacheDir, "sample_video.mp4")
    dummyVideo.writeBytes(byteArrayOf(0x00, 0x01, 0x02))

    val parsedDoc = SrtParser().parse(originalContent)
    val mediaInfo =
      MediaFileInfo(
        uri = Uri.fromFile(dummyVideo),
        fileName = "sample_video.mp4",
        mimeType = "video/mp4",
        sizeBytes = 3L,
        durationMs = 15_000L,
        isVideo = true,
      )
    val subSummary =
      ValidatedSubtitleSummary(
        uri = Uri.fromFile(sourceSub),
        fileName = "original_source.srt",
        sizeBytes = originalContent.length.toLong(),
        format = SubtitleFormat.SRT,
        document = parsedDoc,
      )

    val created = repository.createAndSaveProject("Proyek Uji", mediaInfo, subSummary).getOrThrow()
    val vm = EditorViewModel(created.id, repository, settingsRepository)

    // Tunggu project termuat
    var attempts = 0
    while (vm.uiState.value.loadState !is EditorLoadState.Ready && attempts < 50) {
      kotlinx.coroutines.delay(20)
      attempts++
    }
    assertTrue(vm.uiState.value.loadState is EditorLoadState.Ready)

    val firstCue = vm.uiState.value.document!!.cues.first()
    vm.updateCue(firstCue.id, 2000L, 4500L, "Teks Diedit")
    assertTrue(vm.uiState.value.canUndo)

    vm.undo()
    assertEquals("Teks Asli", vm.uiState.value.document!!.cues.first().text)
    assertTrue(vm.uiState.value.canRedo)

    vm.redo()
    assertEquals("Teks Diedit", vm.uiState.value.document!!.cues.first().text)

    vm.saveWorkingCopy()
    attempts = 0
    while (vm.uiState.value.hasUnsavedChanges && attempts < 50) {
      kotlinx.coroutines.delay(20)
      attempts++
    }
    assertFalse(vm.uiState.value.hasUnsavedChanges)

    // Pastikan file sumber asli TIDAK berubah sama sekali!
    assertEquals(originalContent, sourceSub.readText())
    // Pastikan salinan kerja memuat perubahan terbaru
    val workingText = File(created.workingCopyPath).readText()
    assertTrue(workingText.contains("Teks Diedit"))
  }

  @Test
  fun `media3 exoplayer initializes cleanly for video and audio items`() {
    val player = ExoPlayer.Builder(context).build()
    try {
      val videoUri = Uri.fromFile(File(context.cacheDir, "test.mp4"))
      player.setMediaItem(MediaItem.fromUri(videoUri))
      player.setPlaybackSpeed(1.25f)
      assertEquals(1.25f, player.playbackParameters.speed, 0.01f)

      val audioUri = Uri.fromFile(File(context.cacheDir, "test.mp3"))
      player.setMediaItem(MediaItem.fromUri(audioUri))
      assertNotNull(player.currentMediaItem)
    } finally {
      player.release()
    }
  }

  @Test
  fun `dashboard screen renders Indonesian branding and action buttons`() {
    val vm = DashboardViewModel(repository)
    composeTestRule.setContent {
      SubLishTheme {
        DashboardScreen(
          viewModel = vm,
          onStartNewProject = {},
          onOpenProject = {},
          onOpenBatchProcessing = {},
          onOpenSettings = {},
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("SubLish").assertIsDisplayed()
    composeTestRule.onNodeWithTag("start_project_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("open_latest_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_button").assertIsDisplayed()
  }
}
