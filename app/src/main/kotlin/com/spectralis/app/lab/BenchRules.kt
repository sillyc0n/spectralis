package com.spectralis.app.lab

import com.spectralis.learning.Project
import com.spectralis.learning.ProjectPart
import com.spectralis.optics.Bench
import com.spectralis.optics.OpticalComponent
import com.spectralis.optics.PlaneMirror

/** What may be done on a bench, and where it is saved. The laboratory allows everything. */
class BenchRules(
    val experiment: String,
    val start: Bench,
    private val fixed: Set<String> = emptySet(),
    private val supply: Map<PartKind, Int>? = null,
    private val mirrorReflectance: Double = 1.0,
) {
    val kinds: List<PartKind> = supply?.keys?.toList() ?: PartKind.entries

    fun isFixed(id: String) = id in fixed

    /** How many more parts of this kind may be added; null if there is no limit. */
    fun left(kind: PartKind, bench: Bench): Int? =
        supply?.let { (it[kind] ?: 0) - bench.components.count { c -> !isFixed(c.id) && c.kind == kind } }

    fun newPart(kind: PartKind, id: String): OpticalComponent =
        com.spectralis.app.lab.newPart(kind, id).let { if (it is PlaneMirror) it.copy(reflectance = mirrorReflectance) else it }

    /** False for a saved bench whose equipment no longer matches, as after an update of the app. */
    fun accepts(bench: Bench) = fixed.all { bench[it] == start[it] }

    companion object {
        val Laboratory = BenchRules(LabViewModel.EXPERIMENT, LabViewModel.startingBench())

        fun of(project: Project) = BenchRules(
            "project/${project.id}", project.scene, project.scene.components.map { it.id }.toSet(),
            project.parts.mapKeys { it.key.kind }, project.mirrorReflectance,
        )
    }
}

private val ProjectPart.kind: PartKind
    get() = when (this) {
        ProjectPart.Mirror -> PartKind.Mirror
        ProjectPart.DarkBlock -> PartKind.Block
        ProjectPart.ClearBlock -> PartKind.ClearBlock
        ProjectPart.Prism -> PartKind.Prism
    }
