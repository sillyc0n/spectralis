package com.photonlab.app

import androidx.annotation.StringRes
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.photonlab.app.lab.LabViewModel
import com.photonlab.optics.Vec2
import com.photonlab.storage.LoadedExperiment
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
        val storage = (rule.activity.application as PhotonLabApplication).storage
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

    @Test fun aLessonCanBePlayedToTheEndAndIsRemembered() {
        val app = rule.activity.application as PhotonLabApplication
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
        rule.onNodeWithText(app.lessons.hint(lesson, path)).assertExists()
        tap(app.lessons.option(lesson, path, 1))
        rule.onNodeWithText(text(R.string.next_step)).performClick()

        // The first guess misses; then turn the laser from 90° to 40°.
        rule.onNodeWithText(text(R.string.switch_on)).performClick()
        rule.onNodeWithText(app.lessons.missed(lesson, aim)).assertIsDisplayed()
        rule.onNodeWithText(text(R.string.try_again)).performClick()
        repeat(50) { rule.onNodeWithContentDescription(text(R.string.turn_by, "−1°")).performClick() }
        rule.onNodeWithText(text(R.string.switch_on)).performClick()
        rule.onNodeWithText(app.lessons.done(lesson, aim)).assertIsDisplayed()
        rule.onNodeWithText(text(R.string.finish)).performClick()

        rule.onNodeWithText(text(R.string.campaign)).assertIsDisplayed()
        rule.waitUntil(5_000) { lesson.id in runBlocking { app.storage.progress.progress.first() }.finishedLessons }
        val answered = runBlocking { app.storage.progress.progress.first() }.answers.filter { it.lessonId == lesson.id }
        assertEquals(setOf(path.id, aim.id), answered.map { it.stepId }.toSet())
    }
}
