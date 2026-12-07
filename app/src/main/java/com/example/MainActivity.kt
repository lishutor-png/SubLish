package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ui.batch.BatchProcessingScreen
import com.example.ui.batch.BatchProcessingViewModel
import com.example.ui.dashboard.DashboardScreen
import com.example.ui.dashboard.DashboardViewModel
import com.example.ui.editor.EditorScreen
import com.example.ui.editor.EditorViewModel
import com.example.ui.newproject.NewProjectScreen
import com.example.ui.newproject.NewProjectViewModel
import com.example.ui.settings.SettingsScreen
import com.example.ui.settings.SettingsViewModel
import com.example.ui.theme.SubLishTheme

object SubLishRoutes {
  const val ROUTE_DASHBOARD = "dashboard"
  const val ROUTE_NEW_PROJECT = "new_project"
  const val ROUTE_BATCH = "batch"
  const val ROUTE_SETTINGS = "settings"
  const val ROUTE_EDITOR_PATTERN = "editor/{projectId}"

  fun editorRoute(projectId: Long): String = "editor/$projectId"
}

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    val container = (application as SubLishApplication).container

    setContent {
      SubLishTheme {
        SubLishNavGraph(container = container)
      }
    }
  }
}

@Composable
fun SubLishNavGraph(container: AppContainer) {
  val navController = rememberNavController()

  NavHost(
    navController = navController,
    startDestination = SubLishRoutes.ROUTE_DASHBOARD,
  ) {
    composable(SubLishRoutes.ROUTE_DASHBOARD) {
      val vm: DashboardViewModel =
        viewModel(factory = DashboardViewModel.Factory(container.projectRepository))
      DashboardScreen(
        viewModel = vm,
        onStartNewProject = { navController.navigate(SubLishRoutes.ROUTE_NEW_PROJECT) },
        onOpenProject = { projectId ->
          navController.navigate(SubLishRoutes.editorRoute(projectId))
        },
        onOpenBatchProcessing = { navController.navigate(SubLishRoutes.ROUTE_BATCH) },
        onOpenSettings = { navController.navigate(SubLishRoutes.ROUTE_SETTINGS) },
      )
    }

    composable(SubLishRoutes.ROUTE_BATCH) {
      val vm: BatchProcessingViewModel =
        viewModel(factory = BatchProcessingViewModel.Factory(container.safFileManager))
      BatchProcessingScreen(
        viewModel = vm,
        onNavigateBack = { navController.popBackStack() },
      )
    }

    composable(SubLishRoutes.ROUTE_NEW_PROJECT) {
      val vm: NewProjectViewModel =
        viewModel(factory = NewProjectViewModel.Factory(container.projectRepository))
      NewProjectScreen(
        viewModel = vm,
        onNavigateBack = { navController.popBackStack() },
        onOpenEditor = { projectId ->
          navController.navigate(SubLishRoutes.editorRoute(projectId)) {
            popUpTo(SubLishRoutes.ROUTE_DASHBOARD)
          }
        },
      )
    }

    composable(SubLishRoutes.ROUTE_SETTINGS) {
      val vm: SettingsViewModel =
        viewModel(factory = SettingsViewModel.Factory(container.settingsRepository))
      SettingsScreen(
        viewModel = vm,
        onNavigateBack = { navController.popBackStack() },
      )
    }

    composable(
      route = SubLishRoutes.ROUTE_EDITOR_PATTERN,
      arguments = listOf(navArgument("projectId") { type = NavType.LongType }),
    ) { backStackEntry ->
      val projectId = backStackEntry.arguments?.getLong("projectId") ?: 0L
      val vm: EditorViewModel =
        viewModel(
          factory =
            EditorViewModel.Factory(
              projectId = projectId,
              projectRepository = container.projectRepository,
              settingsRepository = container.settingsRepository,
            )
        )
      EditorScreen(
        viewModel = vm,
        onNavigateBack = { navController.popBackStack() },
      )
    }
  }
}
