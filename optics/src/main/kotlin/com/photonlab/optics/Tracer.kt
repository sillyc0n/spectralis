package com.photonlab.optics

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/** When to give up on a ray. Whatever power is dropped is reported in [TraceResult.cutOff]. */
public data class TraceLimits(
    /** Reflections followed along one ray. */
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

public enum class HitKind { Reflected, Detected, Absorbed }

/** Light meeting a surface. Angles are measured from [normal], in radians. */
public data class Hit(
    val componentId: String,
    val point: Vec2,
    val normal: Vec2,
    val kind: HitKind,
    val incidenceAngle: Double,
    /** Direction and angle of the outgoing ray, measured from it rather than copied; null if none. */
    val outgoing: Vec2? = null,
    val reflectionAngle: Double? = null,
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
    private val surfaces = bench.components.flatMap { it.surfaces() }
    private val segments = mutableListOf<RaySegment>()
    private val received = bench.components.filterIsInstance<Receiver>().associateTo(linkedMapOf()) { it.id to 0.0 }
    private var absorbed = 0.0
    private var escaped = 0.0
    private var cutOff = 0.0

    fun run(): TraceResult {
        val lasers = bench.components.filterIsInstance<LaserSource>()
        lasers.forEach(::follow)
        return TraceResult(segments, received, lasers.sumOf { it.power }, absorbed, escaped, cutOff)
    }

    private fun follow(laser: LaserSource) {
        var start = laser.pose.position
        var direction = laser.pose.forward
        var power = laser.power
        var leaving: OpticalComponent = laser
        var bounces = 0
        if (power == 0.0) return

        // A laser pushed inside another part can't shine out of it.
        if (bench.components.any { it !== laser && it.pose.toLocal(start) in it.housing }) {
            absorbed += power
            return
        }

        while (true) {
            if (bounces > limits.maxBounces || segments.size >= limits.maxSegments ||
                power < laser.power * limits.minPowerFraction
            ) {
                cutOff += power
                return
            }
            val struck = nearest(start, direction, leaving)
            if (struck == null) {
                val end = start + direction * (2 * hypot(bench.width, bench.height))
                segments += RaySegment(laser.id, start, end, direction, laser.wavelength, power, null)
                escaped += power
                return
            }

            val (surface, distance) = struck
            val point = start + direction * distance
            val normal = surface.normal
            // Light reaching a face from inside a part has nowhere to go.
            val action = if (direction dot normal < 0) surface.action else SurfaceAction.Absorb
            val incidence = angleBetween(-direction, normal)
            fun record(kind: HitKind, outgoing: Vec2? = null) {
                val hit = Hit(
                    surface.owner.id, point, normal, kind, incidence,
                    outgoing, outgoing?.let { angleBetween(it, normal) },
                )
                segments += RaySegment(laser.id, start, point, direction, laser.wavelength, power, hit)
            }
            when (action) {
                SurfaceAction.Absorb -> {
                    record(HitKind.Absorbed)
                    absorbed += power
                    return
                }
                SurfaceAction.Detect -> {
                    record(HitKind.Detected)
                    received.merge(surface.owner.id, power, Double::plus)
                    return
                }
                is SurfaceAction.Reflect -> {
                    val outgoing = reflect(direction, normal)
                    val kept = power * action.reflectance
                    record(HitKind.Reflected, outgoing.takeIf { kept > 0.0 })
                    absorbed += power - kept
                    if (kept == 0.0) return
                    start = point
                    direction = outgoing
                    power = kept
                    leaving = surface.owner
                    bounces++
                }
            }
        }
    }

    /**
     * The first surface ahead. [leaving] is skipped entirely: housings are convex with flat sides,
     * so a ray moving away from one can't meet it again. That makes self-hits impossible without
     * relying on a tolerance.
     *
     * Where surfaces coincide, as at a corner, one that ends the ray beats a mirror.
     */
    private fun nearest(start: Vec2, direction: Vec2, leaving: OpticalComponent): Pair<Surface, Double>? {
        val ahead = surfaces.mapNotNull { surface ->
            if (surface.owner === leaving) return@mapNotNull null
            distanceTo(surface, start, direction)?.let { surface to it }
        }
        val closest = ahead.minOfOrNull { it.second } ?: return null
        val tied = ahead.filter { it.second <= closest + COINCIDENT }
        return tied.firstOrNull { it.first.action !is SurfaceAction.Reflect } ?: tied.first()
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

    private companion object {
        /** Metres. Far below a wavelength, far above rounding error on a bench-sized scene. */
        const val COINCIDENT = 1e-11

        /** Sine of the smallest angle at which a ray still counts as crossing a surface. */
        const val PARALLEL = 1e-12
    }
}

/** The law of reflection in vector form, r = d − 2(d·n)n, for unit vectors. */
internal fun reflect(direction: Vec2, normal: Vec2): Vec2 {
    val r = direction - normal * (2 * (direction dot normal))
    return r * (1 / r.length)
}

/** Unsigned angle in [0, π]. Uses atan2 because acos loses precision near 0. */
internal fun angleBetween(a: Vec2, b: Vec2): Double = atan2(abs(a cross b), a dot b)
