package com.spectralis.app

import kotlin.math.abs
import com.spectralis.optics.Angles
import com.spectralis.optics.Lens
import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.spectralis.app.lab.BenchRules
import com.spectralis.app.lab.LabViewModel
import com.spectralis.app.project.progressId
import com.spectralis.learning.Step
import com.spectralis.learning.RayProject
import com.spectralis.learning.WaveProject
import com.spectralis.optics.Pose
import com.spectralis.optics.Prism
import com.spectralis.optics.Vec2
import com.spectralis.optics.Wavelength
import com.spectralis.waves.WaveSetup
import com.spectralis.storage.LoadedExperiment
import com.spectralis.storage.QuestionMemory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun text(@StringRes id: Int, vararg args: Any) = rule.activity.getString(id, *args)
    private fun open(@StringRes id: Int) = rule.onNodeWithText(text(id)).performScrollTo().performClick()

    private fun savedBlock(): Vec2? = runBlocking {
        val storage = (rule.activity.application as SpectralisApplication).storage
        val saved = storage.experiments.load(LabViewModel.EXPERIMENT) as? LoadedExperiment.Found
        saved?.bench?.get("block-1")?.pose?.position
    }

    @Test fun everySectionOpensAndReturnsToTheMenu() {
        for (section in Section.entries) {
            open(section.title)
            rule.waitForIdle()
            rule.onNodeWithContentDescription(text(R.string.back)).performClick()
            rule.onNodeWithText(text(R.string.tagline)).assertIsDisplayed()
        }
    }

    @Test fun aPartCanBeAddedDraggedAndRemovedAndSurvivesRecreation() {
        open(R.string.laboratory)
        val bench = { rule.onNodeWithContentDescription("Optical bench", substring = true) }
        rule.waitUntil(5_000) { runCatching { bench().assertExists() }.isSuccess }
        rule.onNodeWithContentDescription(text(R.string.more)).performClick()
        rule.onNodeWithText(text(R.string.reset)).performClick()

        // The new block lands on the bench centre, then moves up and right by a few holes.
        rule.onNodeWithContentDescription(text(R.string.add_part)).performClick()
        rule.onNodeWithText(text(R.string.block)).performClick()
        rule.waitUntil(5_000) { savedBlock() == Vec2.Zero }
        bench().performTouchInput { swipe(center, center + percentOffset(0.2f, -0.1f), 300) }
        rule.waitUntil(5_000) { savedBlock()?.let { it.x > 0 && it.y > 0 } == true }

        rule.activityRule.scenario.recreate()
        rule.onNodeWithContentDescription(text(R.string.part_selected, text(R.string.block)), substring = true)
            .assertExists()
        rule.onNodeWithText(text(R.string.remove)).performClick()
        rule.onNodeWithText(text(R.string.removed, text(R.string.block))).assertIsDisplayed()
    }

    @Test fun buttonsAdjustAPartByOneAndRepeatWhileHeld() {
        val app = rule.activity.application as SpectralisApplication
        fun saved() = (runBlocking { app.storage.experiments.load("laboratory") } as? LoadedExperiment.Found)
            ?.bench?.components?.filterIsInstance<Lens>()?.singleOrNull()
        fun button(label: String) = rule.onNodeWithContentDescription(label).performScrollTo()
        runBlocking { app.storage.experiments.save("laboratory", LabViewModel.startingBench()) }
        open(R.string.laboratory)
        rule.waitUntil(5_000) { runCatching { rule.onNodeWithContentDescription("Optical bench", substring = true).assertExists() }.isSuccess }
        rule.onNodeWithContentDescription(text(R.string.add_part)).performClick()
        rule.onNodeWithText(text(R.string.lens)).performClick()

        button(text(R.string.more_of, text(R.string.size))).performClick()
        button(text(R.string.less, text(R.string.curve))).performClick()
        button(text(R.string.turn_by, "+1°")).performClick()
        rule.waitUntil(5_000) {
            saved()?.let { abs(it.height - 0.081) < 1e-9 && abs(it.radius - 0.149) < 1e-9 && abs(Angles.toDegrees(it.pose.rotation) - 1) < 1e-9 } == true
        }
        val more = button(text(R.string.more_of, text(R.string.curve)))
        more.performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(1_500)
        more.performTouchInput { up() }
        rule.waitUntil(5_000) { (saved()?.radius ?: 0.0) >= 0.155 }
        runBlocking { app.storage.experiments.save("laboratory", LabViewModel.startingBench()) }
    }

    @Test fun aDesignThatMeetsItsSpecificationIsRecorded() {
        val app = rule.activity.application as SpectralisApplication
        val project = app.lessons.projects.first { it.id == "without-a-mirror" } as RayProject
        val saved = BenchRules.of(project).experiment
        val prism = Prism("prism-1", Pose(Vec2(0.0, 0.05)))
        runBlocking { app.storage.experiments.save(saved, project.scene.plus(prism)) }
        open(R.string.engineering)
        rule.waitUntil(5_000) { runCatching { rule.onNodeWithText(app.lessons.title(project)).assertExists() }.isSuccess }
        rule.onNodeWithText(app.lessons.title(project)).performScrollTo().performClick()
        rule.waitUntil(5_000) { runCatching { rule.onNodeWithContentDescription(text(R.string.not_met)).assertExists() }.isSuccess }
        rule.onNodeWithText(app.lessons.task(project)).assertExists()

        // Leaving and coming back finds the saved design; this one works.
        rule.onNodeWithContentDescription(text(R.string.back)).performClick()
        rule.waitForIdle()
        runBlocking { app.storage.experiments.save(saved, project.scene.plus(prism.withPose(Pose(Vec2(0.0, -0.05))))) }
        rule.onNodeWithText(app.lessons.title(project)).performScrollTo().performClick()
        rule.waitUntil(5_000) { runCatching { rule.onNodeWithContentDescription(text(R.string.met)).assertExists() }.isSuccess }
        rule.onNodeWithText(app.lessons.done(project)).assertExists()
        rule.waitUntil(5_000) { project.progressId in runBlocking { app.storage.progress.progress.first() }.finishedLessons }
    }

    @Test fun theWaveBenchMeasuresItsPattern() {
        val pair = WaveSetup(Wavelength.ofNanometres(600.0), 2, 1e-6, 4e-6)
        runBlocking { (rule.activity.application as SpectralisApplication).storage.waves.save("lab", pair) }
        open(R.string.laboratory)
        rule.onNodeWithText(text(R.string.waves)).performClick()
        fun lines(setup: WaveSetup) = rule.activity.getString(R.string.lines_apart, setup.lineSpacing!! * 1000)
        rule.waitUntil(5_000) { runCatching { rule.onNodeWithText(lines(pair)).assertExists() }.isSuccess }
        rule.onNodeWithText("1").performScrollTo().performClick()
        rule.onNodeWithText(text(R.string.band_wider)).assertExists()
        rule.onNodeWithText("5").performScrollTo().performClick()
        rule.onNodeWithText(lines(pair)).assertExists()
        rule.onNodeWithText(text(R.string.pause)).performScrollTo().performClick()
        rule.onNodeWithText(text(R.string.run)).assertExists()
    }

    @Test fun hintsStayInReachWhileAPartIsSelected() {
        val app = rule.activity.application as SpectralisApplication
        val project = app.lessons.projects.first { it.id == "watch-the-beam" } as RayProject
        val hints = app.lessons.hints(project)
        // An earlier run may have left its block on the bench.
        runBlocking { app.storage.experiments.save(BenchRules.of(project).experiment, project.scene) }
        open(R.string.engineering)
        rule.waitUntil(5_000) { runCatching { rule.onNodeWithText(app.lessons.title(project)).assertExists() }.isSuccess }
        rule.onNodeWithText(app.lessons.title(project)).performScrollTo().performClick()
        rule.waitUntil(5_000) { runCatching { rule.onNodeWithText(app.lessons.task(project)).assertExists() }.isSuccess }
        rule.onNodeWithContentDescription(text(R.string.add_part)).performClick()
        rule.onNodeWithText(rule.activity.getString(R.string.parts_left, text(R.string.clear_block), 1)).performClick()
        rule.onNodeWithText(text(R.string.hint)).performClick()
        rule.onNodeWithText(hints[0]).assertExists()
        for (hint in hints.drop(1)) {
            rule.onNodeWithText(text(R.string.more_help)).performScrollTo().performClick()
            rule.onNodeWithText(hint).assertExists()
        }
        rule.onNodeWithText(text(R.string.more_help)).assertDoesNotExist()
    }

    @Test fun aWaveProjectSavesItsDesignAndIsRecorded() {
        val app = rule.activity.application as SpectralisApplication
        val project = app.lessons.projects.first { it is WaveProject } as WaveProject
        val nearly = project.start.copy(spacing = 5e-6)
        runBlocking { app.storage.waves.save(project.progressId, nearly) }
        open(R.string.engineering)
        rule.waitUntil(5_000) { runCatching { rule.onNodeWithText(app.lessons.title(project)).assertExists() }.isSuccess }
        rule.onNodeWithText(app.lessons.title(project)).performScrollTo().performClick()
        rule.waitUntil(5_000) { runCatching { rule.onNodeWithText(app.lessons.task(project)).assertExists() }.isSuccess }
        // Notches are half a micrometre and start at 1.5, so this is 3 µm.
        rule.onNodeWithContentDescription(text(R.string.slit_spacing)).performSemanticsAction(SemanticsActions.SetProgress) { it(3f) }
        rule.waitUntil(5_000) { runCatching { rule.onNodeWithText(app.lessons.done(project)).assertExists() }.isSuccess }
        rule.waitUntil(5_000) { project.progressId in runBlocking { app.storage.progress.progress.first() }.finishedLessons }
        rule.waitUntil(5_000) { runBlocking { app.storage.waves.load(project.progressId) }?.let(project::isMet) == true }
        rule.onNodeWithText(text(R.string.project_complete)).assertExists()
        // Changing the design afterwards doesn't take the completion away.
        rule.onNodeWithContentDescription(text(R.string.slit_spacing)).performSemanticsAction(SemanticsActions.SetProgress) { it(7f) }
        rule.waitUntil(5_000) { runCatching { rule.onNodeWithText("✓ " + text(R.string.completed_before)).assertExists() }.isSuccess }
        rule.onNodeWithText(text(R.string.project_complete)).assertDoesNotExist()
        rule.onNodeWithContentDescription(text(R.string.back)).performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithText(text(R.string.complete), substring = true).fetchSemanticsNodes().size >= 2 }
    }

    @Test fun aReviewQuestionIsAskedLaterAndItsAnswerRemembered() {
        val app = rule.activity.application as SpectralisApplication
        val question = app.lessons.questions.first { it.lessonId == "steer-the-beam" }
        val step = question.step as Step.Ask
        val review = app.lessons.review(listOf(question))
        val day = 24 * 60 * 60 * 1000L
        runBlocking {
            app.storage.progress.finishLesson(question.lessonId, System.currentTimeMillis() - 9 * day)
            app.storage.progress.remember(QuestionMemory(step.id, 1, 1))
        }
        open(R.string.campaign)
        rule.waitUntil(5_000) { runCatching { rule.onNodeWithText(text(R.string.review)).assertExists() }.isSuccess }
        rule.onNodeWithText(text(R.string.review)).performClick()
        rule.waitUntil(5_000) { runCatching { rule.onNodeWithText(app.lessons.task(review, step)).assertExists() }.isSuccess }
        rule.onNodeWithText(app.lessons.option(review, step, step.correct)).performScrollTo().performClick()
        rule.onNodeWithText(app.lessons.done(review, step)).assertIsDisplayed()
        rule.waitUntil(5_000) {
            val memory = runBlocking { app.storage.progress.progress.first() }.memories.first { it.questionId == step.id }
            memory.streak == 2 && memory.dueAtMillis > System.currentTimeMillis() + 6 * day
        }
    }

    @Test fun aLessonCanBePlayedToTheEndAndIsRemembered() {
        val app = rule.activity.application as SpectralisApplication
        val lesson = app.lessons.lessons.first()
        val (clear, path, aim) = lesson.steps
        val tap = { label: String -> rule.onNodeWithText(label).performScrollTo().performClick() }
        open(R.string.campaign)
        tap(app.lessons.title(lesson))

        rule.onNodeWithText(app.lessons.task(lesson, clear)).assertIsDisplayed()
        rule.onNodeWithContentDescription("Optical bench", substring = true)
            .performTouchInput { swipe(center, center + percentOffset(0f, -0.3f), 300) }
        rule.onNodeWithText(app.lessons.done(lesson, clear)).assertIsDisplayed()
        rule.onNodeWithText(text(R.string.next_step)).performClick()

        tap(app.lessons.option(lesson, path, 0))
        rule.onNodeWithText(app.lessons.wrong(lesson, path, 0)).assertExists()
        tap(app.lessons.option(lesson, path, 1))
        rule.onNodeWithText(text(R.string.next_step)).performClick()

        // The first guess misses. The light stays on, and turning the laser from 90° to the receiver solves it.
        rule.onNodeWithText(text(R.string.switch_on)).performClick()
        rule.onNodeWithText(app.lessons.missed(lesson, aim)).assertIsDisplayed()
        repeat(50) {
            val less = rule.onAllNodesWithContentDescription(text(R.string.turn_by, "−1°"))
            if (less.fetchSemanticsNodes().isNotEmpty()) less[0].performClick()
        }
        rule.onNodeWithText(app.lessons.done(lesson, aim)).assertIsDisplayed()
        rule.onNodeWithText(text(R.string.finish)).performClick()

        rule.onNodeWithText(text(R.string.campaign)).assertIsDisplayed()
        rule.waitUntil(5_000) { lesson.id in runBlocking { app.storage.progress.progress.first() }.finishedLessons }
        val answered = runBlocking { app.storage.progress.progress.first() }.answers.filter { it.lessonId == lesson.id }
        assertEquals(setOf(path.id, aim.id), answered.map { it.stepId }.toSet())
    }
}
