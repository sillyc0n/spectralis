package com.spectralis.app

import androidx.annotation.StringRes
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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
import com.spectralis.app.lab.PartKind
import com.spectralis.app.lab.Projection
import com.spectralis.app.lab.Viewport
import com.spectralis.app.lab.label
import com.spectralis.app.project.progressId
import com.spectralis.learning.Project
import com.spectralis.learning.RayProject
import com.spectralis.learning.WaveControl
import com.spectralis.learning.WaveProject
import com.spectralis.optics.Angles
import com.spectralis.optics.Bench
import com.spectralis.optics.OpticalComponent
import com.spectralis.optics.Vec2
import com.spectralis.storage.LoadedExperiment
import com.spectralis.waves.WaveSetup
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.roundToInt

/** Builds a working design for every engineering project with the controls a player has. */
@RunWith(AndroidJUnit4::class)
class ProjectsOnDeviceTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val app get() = rule.activity.application as SpectralisApplication

    private class Part(val kind: PartKind, val x: Double, val y: Double, val degrees: Int, val mm: Int? = null, @param:StringRes val material: Int? = null, val radius: Int? = null)

    private val designs = mapOf(
        "over-the-wall" to listOf(Part(PartKind.Mirror, -0.1, -0.15, 120), Part(PartKind.Mirror, 0.1, 0.2, 263)),
        "two-rooms" to listOf(Part(PartKind.ClearBlock, 0.0, 0.0, 135, 20, R.string.diamond), Part(PartKind.Mirror, 0.0, 0.2, 315)),
        "sidestep" to listOf(Part(PartKind.ClearBlock, 0.0, 0.0, 137, 110, R.string.water)),
        "without-a-mirror" to listOf(Part(PartKind.Prism, 0.0, -0.05, 0)),
        "keyhole" to listOf(Part(PartKind.Lens, -0.175, 0.0, 0, radius = 240)),
        "searchlight" to listOf(Part(PartKind.Lens, -0.05, 0.0, 0, radius = 185)),
        "wider-beam" to listOf(Part(PartKind.DivergingLens, -0.1, 0.0, 0, radius = 100), Part(PartKind.Lens, 0.05, 0.0, 0, radius = 252)),
        "camera" to listOf(Part(PartKind.Lens, 0.05, 0.0, 0, radius = 112)),
        "light-pipe" to listOf(Part(PartKind.Mirror, -0.25, 0.0, 331)),
        "watch-the-beam" to listOf(Part(PartKind.ClearBlock, 0.0, 0.0, 133, 25)),
        "two-colours" to listOf(Part(PartKind.Prism, 0.0, 0.175, 55, 100, R.string.flint)),
        "only-green" to listOf(
            Part(PartKind.Prism, 0.0, 0.175, 55, 100, R.string.flint),
            Part(PartKind.Block, 0.1, -0.1, 0, 47), Part(PartKind.Block, 0.175, -0.1, 0, 42),
        ),
    )
    private val waveDesigns: Map<String, List<Pair<WaveControl, (WaveSetup) -> Boolean>>> = mapOf(
        "protect-the-sensor" to listOf(WaveControl.Spacing to { it.spacing isAbout 3e-6 }),
        "cancel-a-line" to listOf(WaveControl.Width to { it.width isAbout 2e-6 }, WaveControl.Spacing to { it.spacing isAbout 4e-6 }),
        "dark-edge" to listOf(WaveControl.Width to { it.width isAbout 1.5e-6 }, WaveControl.Colour to { it.wavelength.nanometres.roundToInt() == 620 }),
        "tell-colours-apart" to listOf(WaveControl.Slits to { it.count == 5 }, WaveControl.Spacing to { it.spacing isAbout 2.5e-6 }),
    )

    private infix fun Double.isAbout(other: Double) = kotlin.math.abs(this - other) < 1e-9
    private fun text(@StringRes id: Int, vararg args: Any) = rule.activity.getString(id, *args)
    private fun shows(text: String) = rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    private fun waitFor(what: String, instead: () -> Any? = { "" }, condition: () -> Boolean) = try {
        rule.waitUntil(5_000, condition)
    } catch (e: Throwable) {
        throw AssertionError("Waited for: $what ${instead()}", e)
    }

    @Test fun overTheWall() = solve("over-the-wall")
    @Test fun oneLaserTwoRooms() = solve("two-rooms")
    @Test fun sidestep() = solve("sidestep")
    @Test fun withoutAMirror() = solve("without-a-mirror")
    @Test fun lightPipe() = solve("light-pipe")
    @Test fun watchTheBeam() = solve("watch-the-beam")
    @Test fun twoColoursTwoPlaces() = solve("two-colours")
    @Test fun onlyGreen() = solve("only-green")
    @Test fun protectTheSensor() = solve("protect-the-sensor")
    @Test fun cancelALine() = solve("cancel-a-line")
    @Test fun tellColoursApart() = solve("tell-colours-apart")

    @Test fun throughTheKeyhole() = solve("keyhole")
    @Test fun searchlight() = solve("searchlight")
    @Test fun aWiderBeam() = solve("wider-beam")
    @Test fun buildACamera() = solve("camera")
    @Test fun evenLightDarkEdge() = solve("dark-edge")

    @Test fun noProjectIsLeftOut() = assertEquals(app.lessons.projects.map { it.id }.toSet(), designs.keys + waveDesigns.keys)

    private fun solve(id: String) {
        val project = app.lessons.projects.first { it.id == id }
        runBlocking {
            when (project) {
                is RayProject -> app.storage.experiments.save(project.progressId, project.scene)
                is WaveProject -> app.storage.waves.save(project.progressId, project.start)
            }
        }
        rule.onNodeWithText(text(R.string.engineering)).performScrollTo().performClick()
        waitFor("the list") { shows(app.lessons.title(project)) }
        rule.onNodeWithText(app.lessons.title(project)).performScrollTo().performClick()
        waitFor("the task") { shows(app.lessons.task(project)) }
        assertTrue("$id is complete at the start", !shows(text(R.string.project_complete)))
        readHints(project)

        when (project) {
            is RayProject -> designs.getValue(id).forEach { build(project, it) }
            is WaveProject -> set(project, waveDesigns.getValue(id))
        }
        waitFor("$id to be complete") { shows(text(R.string.project_complete)) }
        waitFor("$id to be recorded") { project.progressId in runBlocking { app.storage.progress.progress.first() }.finishedLessons }
    }

    private fun readHints(project: Project) {
        app.lessons.hints(project).forEachIndexed { i, hint ->
            rule.onNodeWithText(text(if (i == 0) R.string.hint else R.string.more_help)).performScrollTo().performClick()
            waitFor("hint $i") { shows(hint) }
        }
    }

    private fun saved(project: RayProject): Bench? =
        (runBlocking { app.storage.experiments.load(project.progressId) } as? LoadedExperiment.Found)?.bench

    private fun build(project: RayProject, part: Part) {
        val rules = BenchRules.of(project)
        val before = saved(project)!!.components.map { it.id }
        val left = rules.left(part.kind, saved(project)!!)!!
        rule.onNodeWithContentDescription(text(R.string.add_part)).performClick()
        rule.onNodeWithText(text(R.string.parts_left, text(part.kind.label), left)).performClick()
        fun now(): OpticalComponent? = saved(project)?.components?.firstOrNull { it.id !in before }
        waitFor("a new part") { now() != null }

        part.material?.let { rule.onNodeWithText(text(it)).performScrollTo().performClick() }
        part.mm?.let { mm ->
            rule.onNodeWithContentDescription(text(R.string.size)).performSemanticsAction(SemanticsActions.SetProgress) { it(mm.toFloat()) }
        }
        part.radius?.let { mm ->
            rule.onNodeWithContentDescription(text(R.string.curve)).performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) { it(mm.toFloat()) }
        }
        val bench = rule.onNodeWithContentDescription("Optical bench", substring = true)
        val turn = part.degrees - Angles.toDegrees(now()!!.pose.rotation).roundToInt()
        val label = text(if (turn > 0) R.string.turn_left else R.string.turn_right)
        repeat(kotlin.math.abs(turn)) {
            val action = bench.fetchSemanticsNode().config[SemanticsActions.CustomActions].first { it.label == label }
            rule.runOnUiThread { action.action() }
        }
        val from = now()!!.pose.position
        val to = Vec2(part.x, part.y)
        if (from.distanceTo(to) > 1e-6) bench.performTouchInput {
            val at = Projection(Viewport(), Size(width.toFloat(), height.toFloat()), project.scene)
            swipe(at.toScreen(from), at.toScreen(to), 500)
        }
        waitFor("${part.kind} at $to and ${part.degrees}°", { "from $from; saved ${now()?.pose}; turn left on screen: ${runCatching { rule.onNodeWithText(text(part.kind.label), substring = true).fetchSemanticsNode().config }}" }) {
            now()?.pose?.let { it.position.distanceTo(to) < 1e-6 && (Angles.toDegrees(it.rotation) - part.degrees).let { d -> kotlin.math.abs(d - 360 * (d / 360).roundToInt()) < 0.01 } } == true
        }
    }

    private fun set(project: WaveProject, steps: List<Pair<WaveControl, (WaveSetup) -> Boolean>>) {
        var now = project.start
        for ((control, wanted) in steps) {
            val choices = control.choices(now)
            val index = choices.indexOfFirst(wanted)
            now = choices[index]
            if (control == WaveControl.Slits) {
                rule.onNodeWithText(now.count.toString()).performClick()
            } else {
                val label = text(when (control) { WaveControl.Width -> R.string.slit_width; WaveControl.Colour -> R.string.colour; else -> R.string.slit_spacing })
                rule.onNodeWithContentDescription(label).performSemanticsAction(SemanticsActions.SetProgress) { it(index.toFloat()) }
            }
            waitFor("$control") { runBlocking { app.storage.waves.load(project.progressId) }?.let { control.isSame(it, now) } == true }
        }
    }
}
