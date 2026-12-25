package com.spectralis.optics

/** What a surface does to light. Opaque parts act only on light arriving at their outer side. */
internal sealed interface SurfaceAction {
    data object Absorb : SurfaceAction
    data object Detect : SurfaceAction
    class Reflect(val reflectance: Double) : SurfaceAction

    /** A boundary between two media, crossed from either side. */
    data object Refract : SurfaceAction
}

/**
 * The surface from [a] to [b] in the bench frame. Flat, with [normal] a unit vector pointing outwards, or [arc]: then
 * [normal] is that of the chord.
 */
internal class Surface(
    val owner: OpticalComponent,
    val a: Vec2,
    val b: Vec2,
    val normal: Vec2,
    val action: SurfaceAction,
    val arc: Arc? = null,
) {
    /** The unit vector pointing outwards at [p], a point on the surface. */
    fun normalAt(p: Vec2): Vec2 {
        if (arc == null) return normal
        val out = p - arc.centre
        return out * ((if (arc.bulges) 1 else -1) / out.length)
    }
}

/** Part of a circle, less than half of it. It [bulges] out of its part or is hollow. */
internal class Arc(val centre: Vec2, val radius: Double, val bulges: Boolean)

private fun Lens.faces(): List<Surface> {
    val h = height / 2
    val rim = halfRim
    fun face(a: Vec2, b: Vec2, centreX: Double) = surface(a, b, SurfaceAction.Refract).let {
        Surface(it.owner, it.a, it.b, it.normal, it.action, Arc(pose.toBench(Vec2(centreX, 0.0)), kotlin.math.abs(radius), radius > 0))
    }
    return listOf(
        surface(Vec2(-rim, -h), Vec2(rim, -h), SurfaceAction.Refract),
        face(Vec2(rim, -h), Vec2(rim, h), centreX),
        surface(Vec2(rim, h), Vec2(-rim, h), SurfaceAction.Refract),
        face(Vec2(-rim, h), Vec2(-rim, -h), -centreX),
    )
}

/** Every outside surface of a component, including the parts of its housing that only block light. */
internal fun OpticalComponent.surfaces(): List<Surface> {
    if (this is Lens) return faces()
    val outline = housing.vertices // counter-clockwise, so the outward normal is to the right
    val edges = outline.indices.map { outline[it] to outline[(it + 1) % outline.size] }
    return edges.flatMap { (a, b) ->
        val isFront = a.x == 0.0 && b.x == 0.0
        when {
            this is TransparentComponent -> listOf(surface(a, b, SurfaceAction.Refract))
            isFront && this is PlaneMirror -> listOf(surface(a, b, SurfaceAction.Reflect(reflectance)))
            isFront && this is Receiver -> {
                val low = Vec2(0.0, -aperture / 2)
                val high = Vec2(0.0, aperture / 2)
                listOf(
                    surface(a, low, SurfaceAction.Absorb),
                    surface(low, high, SurfaceAction.Detect),
                    surface(high, b, SurfaceAction.Absorb),
                )
            }
            else -> listOf(surface(a, b, SurfaceAction.Absorb))
        }
    }
}

private fun OpticalComponent.surface(a: Vec2, b: Vec2, action: SurfaceAction): Surface {
    val along = b - a
    val outward = Vec2(along.y, -along.x) * (1 / along.length)
    return Surface(this, pose.toBench(a), pose.toBench(b), outward.rotated(pose.rotation), action)
}
