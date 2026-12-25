package com.spectralis.optics

import kotlin.math.round

/**
 * An immutable optical bench: a rectangle centred on the origin, holding components.
 * This is the scene that every mode (laboratory, campaign, engineering) shares.
 */
public data class Bench(
    val width: Double = 0.600,
    val height: Double = 0.600,
    val components: List<OpticalComponent> = emptyList(),
) {
    init {
        require(width.isFinite() && height.isFinite() && width > 0 && height > 0) { "Bench needs a size" }
        require(components.distinctBy { it.id }.size == components.size) { "Component ids must be unique" }
    }

    public operator fun get(id: String): OpticalComponent? = components.find { it.id == id }

    public fun plus(component: OpticalComponent): Bench = copy(components = components + component)

    public fun without(id: String): Bench = copy(components = components.filterNot { it.id == id })

    /** Replaces the component with the same id. Does nothing if there is none. */
    public fun replacing(component: OpticalComponent): Bench =
        copy(components = components.map { if (it.id == component.id) component else it })

    /** The nearest point to [p] that is on the bench. */
    public fun clamp(p: Vec2): Vec2 =
        Vec2(p.x.coerceIn(-width / 2, width / 2), p.y.coerceIn(-height / 2, height / 2))

    /** The component nearest to [p] whose housing is within [tolerance]; the topmost wins a tie. */
    public fun componentAt(p: Vec2, tolerance: Double = 0.0): OpticalComponent? =
        components.asReversed()
            .map { it to it.housing.distanceTo(it.pose.toLocal(p)) }
            .filter { it.second <= tolerance }
            .minByOrNull { it.second }
            ?.first

    /** An id such as "mirror-3" that no component uses. */
    public fun freeId(prefix: String): String =
        generateSequence(1) { it + 1 }.map { "$prefix-$it" }.first { this[it] == null }

    public companion object {
        /** Centre-to-centre spacing of the mounting holes, as on metric optical breadboards. */
        public const val HOLE_PITCH: Double = 0.025

        public fun nearestHole(p: Vec2): Vec2 =
            Vec2(round(p.x / HOLE_PITCH) * HOLE_PITCH, round(p.y / HOLE_PITCH) * HOLE_PITCH)
    }
}
