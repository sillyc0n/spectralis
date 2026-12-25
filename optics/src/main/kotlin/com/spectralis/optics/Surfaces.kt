package com.spectralis.optics

/** What a flat surface does to light. Opaque parts act only on light arriving at their outer side. */
internal sealed interface SurfaceAction {
    data object Absorb : SurfaceAction
    data object Detect : SurfaceAction
    class Reflect(val reflectance: Double) : SurfaceAction

    /** A boundary between two media, crossed from either side. */
    data object Refract : SurfaceAction
}

/** The flat segment from [a] to [b] in the bench frame. [normal] is a unit vector pointing outwards. */
internal class Surface(
    val owner: OpticalComponent,
    val a: Vec2,
    val b: Vec2,
    val normal: Vec2,
    val action: SurfaceAction,
)

/** Every outside surface of a component, including the parts of its housing that only block light. */
internal fun OpticalComponent.surfaces(): List<Surface> {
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
