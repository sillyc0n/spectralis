package com.spectralis.app

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.spectralis.app.lab.BenchRules
import com.spectralis.app.lab.LabScreen
import com.spectralis.app.lab.LabViewModel
import com.spectralis.app.lesson.CampaignScreen
import com.spectralis.app.lesson.LessonScreen
import com.spectralis.app.lesson.LessonViewModel
import com.spectralis.app.lesson.ProgressScreen
import com.spectralis.app.lesson.due
import com.spectralis.app.lesson.memory
import com.spectralis.app.project.EngineeringScreen
import com.spectralis.app.project.ProjectScreen
import com.spectralis.app.project.progressId
import com.spectralis.app.ui.MainMenuScreen
import com.spectralis.app.ui.SettingsScreen
import com.spectralis.learning.ReviewSchedule
import com.spectralis.optics.Wavelength
import com.spectralis.storage.Answer
import com.spectralis.storage.LabSettings
import com.spectralis.storage.Progress
import com.spectralis.storage.QuestionMemory
import kotlinx.coroutines.flow.first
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
private const val REVIEW = "Review"
private const val PROJECT = "Project"

@Composable
fun SpectralisNavigation(app: SpectralisApplication) {
    val nav = rememberNavController()
    val open: (Section) -> Unit = { nav.navigate(it.name) { launchSingleTop = true } }
    // Popping by name makes a double tap on Back harmless.
    val back: () -> Unit = { nav.popBackStack(MENU, inclusive = false) }

    NavHost(nav, startDestination = MENU) {
        composable(MENU) { MainMenuScreen(open) }
        composable(Section.Campaign.name) {
            val progress by app.storage.progress.progress.collectAsState(initial = null as Progress?)
            CampaignScreen(
                app.lessons, progress,
                onOpen = { nav.navigate("$LESSON/${it.id}") { launchSingleTop = true } },
                onReview = { nav.navigate(REVIEW) { launchSingleTop = true } },
                onBack = back,
            )
        }
        composable("$LESSON/{id}") { entry ->
            val lesson = app.lessons[entry.arguments?.getString("id").orEmpty()] ?: return@composable
            val repository = app.storage.progress
            val model = viewModel {
                LessonViewModel(
                    lesson, app.scope,
                    onEvidence = { repository.recordAnswer(Answer(it.lessonId, it.stepId, it.firstTry)) },
                    onFinished = { repository.finishLesson(lesson.id) },
                )
            }
            LessonScreen(app.lessons, model) { nav.popBackStack(Section.Campaign.name, inclusive = false) }
        }
        composable(REVIEW) {
            val repository = app.storage.progress
            val progress by repository.progress.collectAsState(initial = null as Progress?)
            // The round is chosen once, when it opens; answering changes what is due.
            var round by rememberSaveable { mutableStateOf<List<String>?>(null) }
            LaunchedEffect(progress != null) {
                val now = progress ?: return@LaunchedEffect
                if (round == null) round = now.due(app.lessons, System.currentTimeMillis()).take(ReviewSchedule.ROUND).map { it.step.id }
            }
            val questions = round?.mapNotNull { id -> app.lessons.questions.find { it.step.id == id } }
            if (questions.isNullOrEmpty()) return@composable
            val model = viewModel {
                LessonViewModel(app.lessons.review(questions), app.scope, onEvidence = { evidence ->
                    val before = repository.progress.first().memory()[evidence.stepId]
                    val after = ReviewSchedule.after(before, evidence.firstTry, System.currentTimeMillis())
                    repository.remember(QuestionMemory(evidence.stepId, after.streak, after.dueAtMillis))
                })
            }
            LessonScreen(app.lessons, model) { nav.popBackStack(Section.Campaign.name, inclusive = false) }
        }
        composable(Section.Engineering.name) {
            val progress by app.storage.progress.progress.collectAsState(initial = null as Progress?)
            EngineeringScreen(app.lessons, progress, { nav.navigate("$PROJECT/${it.id}") { launchSingleTop = true } }, back)
        }
        composable("$PROJECT/{id}") { entry ->
            val id = entry.arguments?.getString("id")
            val project = app.lessons.projects.find { it.id == id } ?: return@composable
            val model = viewModel {
                LabViewModel(app.storage.experiments, app.storage.settings.settings, app.scope, BenchRules.of(project))
            }
            ProjectScreen(
                app.lessons, project, model,
                onMet = { app.scope.launch { app.storage.progress.finishLesson(project.progressId) } },
                onBack = { nav.popBackStack(Section.Engineering.name, inclusive = false) },
            )
        }
        composable(Section.Progress.name) {
            val progress by app.storage.progress.progress.collectAsState(initial = null as Progress?)
            ProgressScreen(app.lessons, progress, back)
        }
        composable(Section.Laboratory.name) {
            val model = viewModel {
                LabViewModel(app.storage.experiments, app.storage.settings.settings, app.scope)
            }
            LabScreen(model, stringResource(R.string.laboratory), back)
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
