package com.spectralis.app.lesson

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.spectralis.app.R
import com.spectralis.app.Section
import com.spectralis.app.project.progressId
import com.spectralis.app.ui.LabColours
import com.spectralis.app.ui.SectionPage
import com.spectralis.app.ui.glowingLine
import com.spectralis.app.ui.spectralColour
import com.spectralis.learning.Competency
import com.spectralis.learning.Lesson
import com.spectralis.learning.LessonCatalog
import com.spectralis.learning.Memory
import com.spectralis.learning.ReviewQuestion
import com.spectralis.learning.ReviewSchedule
import com.spectralis.learning.shows
import com.spectralis.storage.Progress

/** Lessons in teaching order. None is locked: the glowing line only suggests where to go next. */
@Composable
fun CampaignScreen(
    catalog: LessonCatalog, progress: Progress?, onOpen: (Lesson) -> Unit, onReview: () -> Unit, onBack: () -> Unit,
) =
    SectionPage(R.string.campaign, onBack, ready = progress != null) {
        if (progress == null) return@SectionPage
        // Looked up again on return to the app: a question may have come due meanwhile.
        var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { now = System.currentTimeMillis() }
        val due = progress.due(catalog, now).size.coerceAtMost(ReviewSchedule.ROUND)
        if (due > 0) {
            ReviewCard(due, onReview)
            Spacer(Modifier.height(24.dp))
        }
        val memory = progress.memory()
        val next = catalog.lessons.firstOrNull { it.id !in progress.finishedLessons }
        catalog.lessons.forEachIndexed { i, lesson ->
            if (lesson.chapter != catalog.lessons.getOrNull(i - 1)?.chapter) {
                if (i > 0) Spacer(Modifier.height(20.dp))
                Text(
                    catalog.chapterTitle(lesson.chapter),
                    Modifier.padding(bottom = 8.dp).semantics { heading() }, color = LabColours.Quiet,
                )
            }
            LessonRow(
                catalog.title(lesson), catalog.about(lesson),
                finished = lesson.id in progress.finishedLessons, isNext = lesson == next,
                note = if (ReviewSchedule.isMastered(lesson.id, catalog.questions, memory)) stringResource(R.string.remembered) else null,
            ) { onOpen(lesson) }
            Spacer(Modifier.height(8.dp))
        }
    }

@Composable
fun LessonRow(
    title: String, about: String, finished: Boolean, isNext: Boolean, note: String?, onOpen: () -> Unit,
) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(LabColours.Panel)
        .clickable(role = Role.Button, onClick = onOpen).padding(vertical = 14.dp, horizontal = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    val done = stringResource(R.string.lesson_finished)
    Canvas(Modifier.size(28.dp, 44.dp).semantics { if (finished) contentDescription = done }) {
        if (finished) {
            val r = 12.dp.toPx()
            val tick = Path().apply {
                moveTo(center.x - r * 0.45f, center.y + r * 0.02f)
                lineTo(center.x - r * 0.12f, center.y + r * 0.36f)
                lineTo(center.x + r * 0.48f, center.y - r * 0.34f)
            }
            drawCircle(LabColours.Text, r)
            drawPath(tick, LabColours.Ground, style = Stroke(2.5.dp.toPx()))
        } else if (isNext) {
            glowingLine(
                spectralColour(Section.Campaign.line), Offset(center.x, 0f), Offset(center.x, size.height), 1f, 10.dp,
            )
        } else {
            drawLine(LabColours.Line, Offset(center.x, 0f), Offset(center.x, size.height), 2.dp.toPx())
        }
    }
    Spacer(Modifier.width(12.dp))
    Column {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(about, style = MaterialTheme.typography.bodyMedium, color = LabColours.Quiet)
        if (note != null) Text(note, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ReviewCard(count: Int, onReview: () -> Unit) = Column(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(LabColours.Text)
        .clickable(role = Role.Button, onClick = onReview).padding(16.dp),
) {
    Text(stringResource(R.string.review), style = MaterialTheme.typography.titleLarge, color = LabColours.Ground)
    Text(pluralStringResource(R.plurals.review_about, count, count), color = LabColours.Ground)
}

fun Progress.memory(): Map<String, Memory> = memories.associate { it.questionId to Memory(it.streak, it.dueAtMillis) }

fun Progress.due(catalog: LessonCatalog, now: Long): List<ReviewQuestion> =
    ReviewSchedule.due(catalog.questions, finishedLessons, memory(), now)

/**
 * The three competencies side by side, from lessons and reviews alike. A forgotten review answer lowers them
 * again. Finishing lessons is shown apart, because it isn't the same thing.
 */
@Composable
fun ProgressScreen(catalog: LessonCatalog, progress: Progress?, onBack: () -> Unit) =
    SectionPage(R.string.progress, onBack) {
        if (progress == null) return@SectionPage
        val right = progress.answers.filter { it.firstTry }.map { it.lessonId to it.stepId }.toSet() +
            progress.memories.filter { it.streak > 0 }.map { LessonCatalog.REVIEW to it.questionId }
        for ((competency, name, about) in listOf(
            Triple(Competency.Observation, R.string.observation, R.string.observation_about),
            Triple(Competency.Explanation, R.string.explanation, R.string.explanation_about),
            Triple(Competency.Prediction, R.string.prediction, R.string.prediction_about),
        )) {
            val steps = catalog.lessons.flatMap { l -> l.steps.filter { it.shows == competency }.map { l.id to it.id } } +
                catalog.questions.filter { it.step.shows == competency }.map { LessonCatalog.REVIEW to it.step.id }
            val count = steps.count { it in right }
            Text(stringResource(name), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(about), color = LabColours.Quiet)
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                { if (steps.isEmpty()) 0f else count.toFloat() / steps.size },
                Modifier.fillMaxWidth(), color = LabColours.Text, trackColor = LabColours.Line, drawStopIndicator = {},
            )
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.right_first_time, count, steps.size), color = LabColours.Quiet)
            Spacer(Modifier.height(28.dp))
        }
        val finished = catalog.lessons.count { it.id in progress.finishedLessons }
        val memory = progress.memory()
        val mastered = catalog.lessons.count { ReviewSchedule.isMastered(it.id, catalog.questions, memory) }
        Text(stringResource(R.string.lessons_finished, finished, catalog.lessons.size))
        Text(stringResource(R.string.lessons_remembered, mastered, catalog.lessons.size))
        val built = catalog.projects.count { it.progressId in progress.finishedLessons }
        Text(stringResource(R.string.projects_finished, built, catalog.projects.size))
        Text(stringResource(R.string.progress_note), color = LabColours.Quiet)
    }
