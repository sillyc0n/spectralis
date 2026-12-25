package com.photonlab.app

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.photonlab.app.lab.LabScreen
import com.photonlab.app.lab.LabViewModel
import com.photonlab.app.lesson.CampaignScreen
import com.photonlab.app.lesson.LessonScreen
import com.photonlab.app.lesson.LessonViewModel
import com.photonlab.app.lesson.ProgressScreen
import com.photonlab.app.ui.EmptySectionScreen
import com.photonlab.app.ui.MainMenuScreen
import com.photonlab.app.ui.SettingsScreen
import com.photonlab.optics.Wavelength
import com.photonlab.storage.LabSettings
import com.photonlab.storage.Progress
import kotlinx.coroutines.launch

/** The main sections. Each takes its colour from a visible helium emission line (wavelength in air). */
enum class Section(@StringRes val title: Int, @StringRes val about: Int, val line: Wavelength) {
    Campaign(R.string.campaign, R.string.campaign_about, Wavelength.ofNanometres(667.8)),
    Laboratory(R.string.laboratory, R.string.laboratory_about, Wavelength.ofNanometres(587.6)),
    Engineering(R.string.engineering, R.string.engineering_about, Wavelength.ofNanometres(501.6)),
    Progress(R.string.progress, R.string.progress_about, Wavelength.ofNanometres(471.3)),
    Settings(R.string.settings, R.string.settings_about, Wavelength.ofNanometres(447.1)),
}

private const val MENU = "Menu"
private const val LESSON = "Lesson"

@Composable
fun PhotonLabNavigation(app: PhotonLabApplication) {
    val nav = rememberNavController()
    val open: (Section) -> Unit = { nav.navigate(it.name) { launchSingleTop = true } }
    // Popping by name makes a double tap on Back harmless.
    val back: () -> Unit = { nav.popBackStack(MENU, inclusive = false) }

    NavHost(nav, startDestination = MENU) {
        composable(MENU) { MainMenuScreen(open) }
        composable(Section.Campaign.name) {
            val progress by app.storage.progress.progress.collectAsState(initial = null as Progress?)
            CampaignScreen(app.lessons, progress, { nav.navigate("$LESSON/${it.id}") { launchSingleTop = true } }, back)
        }
        composable("$LESSON/{id}") { entry ->
            val lesson = app.lessons[entry.arguments?.getString("id").orEmpty()] ?: return@composable
            val model = viewModel { LessonViewModel(lesson, app.storage.progress, app.scope) }
            LessonScreen(app.lessons, model) { nav.popBackStack(Section.Campaign.name, inclusive = false) }
        }
        composable(Section.Engineering.name) {
            EmptySectionScreen(Section.Engineering, R.string.engineering_empty, back) { open(Section.Laboratory) }
        }
        composable(Section.Progress.name) {
            val progress by app.storage.progress.progress.collectAsState(initial = null as Progress?)
            ProgressScreen(app.lessons, progress, back)
        }
        composable(Section.Laboratory.name) {
            val model = viewModel {
                LabViewModel(app.storage.experiments, app.storage.settings.settings, app.scope)
            }
            LabScreen(model, back)
        }
        composable(Section.Settings.name) {
            val settings by app.storage.settings.settings.collectAsState(initial = null as LabSettings?)
            val scope = rememberCoroutineScope()
            SettingsScreen(
                settings = settings,
                onSnap = { scope.launch { app.storage.settings.setSnapToHoles(it) } },
                onBack = back,
            )
        }
    }
}
