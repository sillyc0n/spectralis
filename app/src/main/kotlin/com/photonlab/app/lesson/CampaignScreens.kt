package com.photonlab.app.lesson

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.photonlab.app.R
import com.photonlab.app.Section
import com.photonlab.app.ui.LabColours
import com.photonlab.app.ui.SectionPage
import com.photonlab.app.ui.glowingLine
import com.photonlab.app.ui.spectralColour
import com.photonlab.learning.Competency
import com.photonlab.learning.Lesson
import com.photonlab.learning.LessonCatalog
import com.photonlab.learning.shows
import com.photonlab.storage.Progress

/** Lessons in teaching order. None is locked: the glowing line only suggests where to go next. */
@Composable
fun CampaignScreen(catalog: LessonCatalog, progress: Progress?, onOpen: (Lesson) -> Unit, onBack: () -> Unit) =
    SectionPage(R.string.campaign, onBack) {
        if (progress == null) return@SectionPage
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
            ) { onOpen(lesson) }
            Spacer(Modifier.height(8.dp))
        }
    }

@Composable
private fun LessonRow(title: String, about: String, finished: Boolean, isNext: Boolean, onOpen: () -> Unit) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(LabColours.Panel)
        .clickable(role = Role.Button, onClick = onOpen).padding(vertical = 14.dp, horizontal = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    val done = stringResource(R.string.lesson_finished)
    Canvas(Modifier.size(28.dp, 44.dp).semantics { if (finished) contentDescription = done }) {
        if (finished) {
            val tick = Path().apply {
                moveTo(size.width * 0.18f, size.height * 0.52f)
                lineTo(size.width * 0.42f, size.height * 0.66f)
                lineTo(size.width * 0.82f, size.height * 0.36f)
            }
            drawPath(tick, LabColours.Quiet, style = Stroke(2.dp.toPx()))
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
    }
}

/** The three competencies side by side. Finishing lessons is shown apart, because it isn't the same thing. */
@Composable
fun ProgressScreen(catalog: LessonCatalog, progress: Progress?, onBack: () -> Unit) =
    SectionPage(R.string.progress, onBack) {
        if (progress == null) return@SectionPage
        val right = progress.answers.filter { it.firstTry }.map { it.lessonId to it.stepId }.toSet()
        for ((competency, name, about) in listOf(
            Triple(Competency.Observation, R.string.observation, R.string.observation_about),
            Triple(Competency.Explanation, R.string.explanation, R.string.explanation_about),
            Triple(Competency.Prediction, R.string.prediction, R.string.prediction_about),
        )) {
            val steps = catalog.lessons.flatMap { l -> l.steps.filter { it.shows == competency }.map { l.id to it.id } }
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
        Text(stringResource(R.string.lessons_finished, finished, catalog.lessons.size))
        Text(stringResource(R.string.progress_note), color = LabColours.Quiet)
    }
