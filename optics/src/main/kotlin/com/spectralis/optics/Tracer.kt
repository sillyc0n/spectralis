package com.spectralis.optics

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sqrt

/** When to give up on a ray. Whatever power is dropped is reported in [TraceResult.cutOff]. */
public data class TraceLimits(
    /** Surfaces met one after another along one path. */
    val maxBounces: Int = 100,
    /** A ray is dropped once it carries less than this fraction of what its source emitted. */
    val minPowerFraction: Double = 1e-6,
    /** Straight pieces of path in the whole result. */
    val maxSegments: Int = 5_000,
) {
    init {
        require(maxBounces >= 0 && maxSegments >= 0 && minPowerFraction >= 0.0) { "Limits must not be negative" }
    }
}

public enum class HitKind {
    /** By a mirror. */
    Reflected,

    /** At a boundary between two media, with part of the light reflected. */
    Refracted,

    /** At a boundary, with none of the light getting through. */
    TotallyReflected,
    Detected,
    Absorbed,
}

/** Light meeting a surface. Angles are measured from the normal, in radians. */
public data class Hit(
    val componentId: String,
    val point: Vec2,
    /** Unit normal on the side the light came from. */
    val normal: Vec2,
    val kind: HitKind,
    val incidenceAngle: Double,
    /** Direction and angle of the reflected ray, measured from it rather than copied; null if none. */
    val outgoing: Vec2? = null,
    val reflectionAngle: Double? = null,
    /** Direction of the refracted ray and its angle from the normal on the far side; null if none. */
    val refracted: Vec2? = null,
    val refractionAngle: Double? = null,
)

/** A straight piece of a ray's path. [hit] is what it ran into, or null if it left the bench. */
public data class RaySegment(
    val sourceId: String,
    val start: Vec2,
    val end: Vec2,
    val direction: Vec2,
    val wavelength: Wavelength,
    val power: Double,
    val hit: Hit?,
)

/** Steady-state light on a bench. All powers are in watts and satisfy
 *  [emitted] = sum of [received] + [absorbed] + [escaped] + [cutOff]. */
public data class TraceResult(
    val segments: List<RaySegment>,
    /** Power entering each receiver, including those getting none. */
    val received: Map<String, Double>,
    val emitted: Double,
    val absorbed: Double,
    val escaped: Double,
    val cutOff: Double,
)

/**
 * Follows light from every source on [bench] until it is detected, absorbed or gone.
 * A pure function: the same bench always gives the same result.
 */
public fun trace(bench: Bench, limits: TraceLimits = TraceLimits()): TraceResult = Tracer(bench, limits).run()

private class Tracer(private val bench: Bench, private val limits: TraceLimits) {
    /** Light still to be followed. [ignoring] are surfaces it is leaving, which it can't meet at once. */
    private class Ray(
        val start: Vec2,
        val direction: Vec2,
        val power: Double,
        val bounces: Int,
        val ignoring: List<Surface>,
        /** Half of a beam that met a corner. It isn't halved again before it has met a surface. */
        val halved: Boolean = false,
    )

    private val surfaces = bench.components.flatMap { it.surfaces() }
    private val transparent = bench.components.filterIsInstance<TransparentComponent>()
    private val segments = mutableListOf<RaySegment>()
    private val received = bench.components.filterIsInstance<Receiver>().associateTo(linkedMapOf()) { it.id to 0.0 }
    private var absorbed = 0.0
    private var escaped = 0.0
    private var cutOff = 0.0

    fun run(): TraceResult {
        val sources = bench.components.filterIsInstance<LightSource>()
        for (source in sources) {
            val rays = source.rays
            for (light in source.emission) for (ray in rays) follow(source, light.copy(power = light.power / rays.size), ray)
        }
        return TraceResult(segments, received, sources.sumOf { s -> s.emission.sumOf { it.power } }, absorbed, escaped, cutOff)
    }

    private fun follow(source: LightSource, light: Emission, ray: SourceRay) {
        if (light.power == 0.0) return
        val origin = source.pose.toBench(ray.start)

        // A source pushed inside an opaque part can't shine out of it.
        if (bench.components.any { it !== source && it !is TransparentComponent && it.covers(it.pose.toLocal(origin)) }) {
            absorbed += light.power
            return
        }
        // First in, first out: the order of segments follows the light outwards from the source.
        val waiting = ArrayDeque<Ray>()
        waiting += Ray(origin, Vec2.fromAngle(source.pose.rotation + ray.angle), light.power, 0, surfaces.filter { it.owner === source })
        while (waiting.isNotEmpty()) {
            val ray = waiting.removeFirst()
            if (ray.bounces > limits.maxBounces || segments.size >= limits.maxSegments ||
                ray.power < light.power * limits.minPowerFraction
            ) {
                cutOff += ray.power
            } else {
                waiting += advance(ray, source.id, light.wavelength)
            }
        }
    }

    /** Takes [ray] to the next surface and returns what leaves it. */
    private fun advance(ray: Ray, sourceId: String, wavelength: Wavelength): List<Ray> {
        val direction = ray.direction
        val struck = nearest(ray)
        if (struck == null) {
            val end = ray.start + direction * (2 * hypot(bench.width, bench.height))
            segments += RaySegment(sourceId, ray.start, end, direction, wavelength, ray.power, null)
            escaped += ray.power
            return emptyList()
        }

        if (struck.atCorner && !ray.halved) {
            val aside = Vec2(-direction.y, direction.x) * HALF_BEAM
            return listOf(aside, -aside).map { Ray(ray.start + it, direction, ray.power / 2, ray.bounces, ray.ignoring, halved = true) }
        }

        val surface = struck.surface
        val point = ray.start + direction * struck.distance
        val outward = surface.normalAt(point)
        val arrivesOutside = direction dot outward < 0
        val normal = if (arrivesOutside) outward else -outward
        val incidence = angleBetween(-direction, normal)
        fun record(kind: HitKind, reflected: Vec2? = null, refracted: Vec2? = null) {
            val hit = Hit(
                surface.owner.id, point, normal, kind, incidence,
                reflected, reflected?.let { angleBetween(it, normal) },
                refracted, refracted?.let { angleBetween(it, -normal) },
            )
            segments += RaySegment(sourceId, ray.start, point, direction, wavelength, ray.power, hit)
        }
        fun onward(towards: Vec2, power: Double, ignoring: List<Surface>) =
            Ray(point, towards, power, ray.bounces + 1, ignoring)

        val action = surface.action
        // Light reaching an opaque face from inside the part has nowhere to go.
        if (action == SurfaceAction.Absorb || (action != SurfaceAction.Refract && !arrivesOutside)) {
            record(HitKind.Absorbed)
            absorbed += ray.power
            return emptyList()
        }
        return when (action) {
            SurfaceAction.Absorb -> emptyList() // handled above
            SurfaceAction.Detect -> {
                record(HitKind.Detected)
                received.merge(surface.owner.id, ray.power, Double::plus)
                emptyList()
            }
            is SurfaceAction.Reflect -> {
                val outgoing = reflect(direction, normal)
                val kept = ray.power * action.reflectance
                record(HitKind.Reflected, outgoing.takeIf { kept > 0.0 })
                absorbed += ray.power - kept
                // Housings are convex, so light leaving an opaque part can't meet any of it again.
                if (kept == 0.0) emptyList() else listOf(onward(outgoing, kept, surfaces.filter { it.owner === surface.owner }))
            }
            SurfaceAction.Refract -> {
                val before = indexAt(point + normal * BESIDE, wavelength)
                val after = indexAt(point - normal * BESIDE, wavelength)
                val outgoing = reflect(direction, normal)
                val through = refract(direction, normal, before, after)
                if (through == null) {
                    record(HitKind.TotallyReflected, outgoing)
                    listOf(onward(outgoing, ray.power, struck.tied))
                } else {
                    val mirrored = ray.power * fresnelReflectance(before, after, incidence, angleBetween(through, -normal))
                    record(HitKind.Refracted, outgoing.takeIf { mirrored > 0.0 }, through)
                    listOfNotNull(
                        onward(through, ray.power - mirrored, struck.tied),
                        if (mirrored > 0.0) onward(outgoing, mirrored, struck.tied) else null,
                    )
                }
            }
        }
    }

    /** Where transparent parts overlap, the one added last counts. */
    private fun indexAt(p: Vec2, wavelength: Wavelength): Double =
        transparent.lastOrNull { it.covers(it.pose.toLocal(p)) }?.material?.refractiveIndex(wavelength) ?: AIR_INDEX

    private class Struck(val surface: Surface, val distance: Double, val tied: List<Surface>, val atCorner: Boolean)

    /**
     * The first surface ahead. A ray can't meet a flat surface it is leaving again before it has met another.
     * Skipping that one by identity makes self-hits impossible without a tolerance. It can cross to the far side
     * of a curved one, though, so there only the place it starts from is skipped.
     *
     * Where surfaces coincide, as at a corner or between touching parts, they act as one: a surface that
     * ends the ray beats a mirror, and a mirror beats a boundary.
     *
     * At the corner of a transparent part no single face can decide. A real beam has width, and each half of
     * it meets the face on its own side.
     */
    private fun nearest(ray: Ray): Struck? {
        val ahead = surfaces.mapNotNull { surface ->
            val leaving = surface in ray.ignoring
            val arc = surface.arc
            if (leaving && arc == null) return@mapNotNull null
            val distance = if (arc == null) distanceTo(surface, ray.start, ray.direction) else distanceTo(surface, arc, ray.start, ray.direction, leaving)
            distance?.let { surface to it }
        }
        val closest = ahead.minOfOrNull { it.second } ?: return null
        val tied = ahead.filter { it.second <= closest + COINCIDENT }
        val (surface, distance) = tied.minBy { (surface, _) ->
            when (surface.action) {
                SurfaceAction.Absorb, SurfaceAction.Detect -> 0
                is SurfaceAction.Reflect -> 1
                SurfaceAction.Refract -> 2
            }
        }
        val point = ray.start + ray.direction * distance
        val atCorner = surface.action == SurfaceAction.Refract &&
            tied.any { (s, _) -> minOf(s.a.distanceTo(point), s.b.distanceTo(point)) <= 2 * COINCIDENT }
        return Struck(surface, distance, tied.map { it.first }, atCorner)
    }

    /** Distance along a unit [direction] to [surface], or null if the ray misses or runs parallel to it. */
    private fun distanceTo(surface: Surface, start: Vec2, direction: Vec2): Double? {
        val along = surface.b - surface.a
        val length = along.length
        val denominator = direction cross along
        if (abs(denominator) <= PARALLEL * length) return null
        val offset = surface.a - start
        val distance = (offset cross along) / denominator
        val position = (offset cross direction) / denominator * length
        if (position < -COINCIDENT || position > length + COINCIDENT) return null
        return when {
            distance > COINCIDENT -> distance
            // Touching parts: count a surface at the start only if the ray is heading into it.
            distance > -COINCIDENT && direction dot surface.normal < 0 -> maxOf(distance, 0.0)
            else -> null
        }
    }

    private fun distanceTo(surface: Surface, arc: Arc, start: Vec2, direction: Vec2, leaving: Boolean): Double? {
        val towards = arc.centre - start
        val along = towards dot direction
        val aside = towards cross direction
        val halfChordSquared = arc.radius * arc.radius - aside * aside
        if (halfChordSquared <= 0.0) return null
        val halfChord = sqrt(halfChordSquared)
        // The arc lies on one side of the chord from a to b: outside it if it bulges, inside if it is hollow.
        val side = if (arc.bulges) surface.normal else -surface.normal
        return listOf(along - halfChord, along + halfChord).firstNotNullOfOrNull { distance ->
            val point = start + direction * distance
            when {
                (point - surface.a) dot side < -COINCIDENT -> null
                distance > (if (leaving) LEAVING else COINCIDENT) -> distance
                !leaving && distance > -COINCIDENT && direction dot surface.normalAt(point) < 0 -> maxOf(distance, 0.0)
                else -> null
            }
        }
    }

    private companion object {
        /** Metres. Light leaving a curved surface can't meet it again closer than this. */
        const val LEAVING = 1e-6

        /** Metres. Far below a wavelength, far above rounding error on a bench-sized scene. */
        const val COINCIDENT = 1e-11

        /** Sine of the smallest angle at which a ray still counts as crossing a surface. */
        const val PARALLEL = 1e-12

        /** How far to either side of a boundary to look for the medium there, in metres. */
        const val BESIDE = 1e-8

        /** How far the halves of a beam that meets a corner run beside it, in metres. Too little to see. */
        const val HALF_BEAM = 1e-7
    }
}

/** The law of reflection in vector form, r = d − 2(d·n)n, for unit vectors. */
internal fun reflect(direction: Vec2, normal: Vec2): Vec2 {
    val r = direction - normal * (2 * (direction dot normal))
    return r * (1 / r.length)
}

/**
 * Snell's law in vector form: the unit direction after crossing from index [n1] into [n2], or null if
 * the light is totally reflected. [normal] points back towards the side the light came from.
 */
internal fun refract(direction: Vec2, normal: Vec2, n1: Double, n2: Double): Vec2? {
    val ratio = n1 / n2
    val cosIn = -(direction dot normal)
    val sinOutSquared = ratio * ratio * (1 - cosIn * cosIn)
    if (sinOutSquared >= 1.0) return null
    val t = direction * ratio + normal * (ratio * cosIn - sqrt(1 - sinOutSquared))
    return t * (1 / t.length)
}

/** The fraction of unpolarised light reflected at a boundary: the mean of both polarisations. */
internal fun fresnelReflectance(n1: Double, n2: Double, angleIn: Double, angleOut: Double): Double {
    if (n1 == n2) return 0.0
    val s = (n1 * cos(angleIn) - n2 * cos(angleOut)) / (n1 * cos(angleIn) + n2 * cos(angleOut))
    val p = (n1 * cos(angleOut) - n2 * cos(angleIn)) / (n1 * cos(angleOut) + n2 * cos(angleIn))
    return (s * s + p * p) / 2
}

/** Unsigned angle in [0, π]. Uses atan2 because acos loses precision near 0. */
internal fun angleBetween(a: Vec2, b: Vec2): Double = atan2(abs(a cross b), a dot b)
