package com.example

import android.app.Application
import com.example.data.local.SubLishDatabase
import com.example.data.preferences.SettingsRepository
import com.example.data.repository.ProjectRepository
import com.example.data.saf.SafFileManager

class AppContainer(application: Application) {
  private val database by lazy { SubLishDatabase.getInstance(application) }
  val safFileManager by lazy { SafFileManager(application) }
  val projectRepository by lazy {
    ProjectRepository(
      projectDao = database.projectDao(),
      safFileManager = safFileManager,
    )
  }
  val settingsRepository by lazy { SettingsRepository(application) }
}

class SubLishApplication : Application() {
  lateinit var container: AppContainer
    private set

  override fun onCreate() {
    super.onCreate()
    container = AppContainer(this)
  }
}
