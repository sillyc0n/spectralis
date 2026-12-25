package com.spectralis.optics

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** A point or direction in the bench plane. Metres for positions; x right, y up. */
public data class Vec2(val x: Double, val y: Double) {
    public operator fun plus(o: Vec2): Vec2 = Vec2(x + o.x, y + o.y)
    public operator fun minus(o: Vec2): Vec2 = Vec2(x - o.x, y - o.y)
    public operator fun times(k: Double): Vec2 = Vec2(x * k, y * k)
    public operator fun unaryMinus(): Vec2 = Vec2(-x, -y)

    public infix fun dot(o: Vec2): Double = x * o.x + y * o.y

    /** z component of the 3D cross product: positive when [o] lies counter-clockwise of this. */
    public infix fun cross(o: Vec2): Double = x * o.y - y * o.x

    public val length: Double get() = hypot(x, y)

    /** Angle from +x, counter-clockwise, in (-π, π]. */
    public val angle: Double get() = atan2(y, x)

    public val isFinite: Boolean get() = x.isFinite() && y.isFinite()

    public fun rotated(radians: Double): Vec2 {
        val c = cos(radians)
        val s = sin(radians)
        return Vec2(x * c - y * s, x * s + y * c)
    }

    public fun distanceTo(o: Vec2): Double = (this - o).length

    public companion object {
        public val Zero: Vec2 = Vec2(0.0, 0.0)

        public fun fromAngle(radians: Double): Vec2 = Vec2(cos(radians), sin(radians))
    }
}

public object Angles {
    public const val TAU: Double = 2 * PI

    /** The equivalent angle in [0, 2π). */
    public fun normalize(radians: Double): Double {
        val wrapped = radians.mod(TAU)
        // mod can round up to exactly 2π for tiny negative inputs.
        return if (wrapped >= TAU) 0.0 else wrapped
    }

    public fun toDegrees(radians: Double): Double = radians * 180.0 / PI

    public fun toRadians(degrees: Double): Double = degrees * PI / 180.0
}

/**
 * Where a component sits: a rigid transform from its local frame to the bench frame.
 * [rotation] is counter-clockwise from the bench +x axis, always stored in [0, 2π).
 */
public class Pose(public val position: Vec2, rotation: Double = 0.0) {
    init {
        require(position.isFinite && rotation.isFinite()) { "Pose must be finite" }
    }

    public val rotation: Double = Angles.normalize(rotation)

    public fun toBench(local: Vec2): Vec2 = local.rotated(rotation) + position

    public fun toLocal(bench: Vec2): Vec2 = (bench - position).rotated(-rotation)

    /** The local +x axis in bench coordinates: emission direction or surface normal. */
    public val forward: Vec2 get() = Vec2.fromAngle(rotation)

    public fun at(newPosition: Vec2): Pose = Pose(newPosition, rotation)

    public fun turnedTo(newRotation: Double): Pose = Pose(position, newRotation)

    override fun equals(other: Any?): Boolean =
        other is Pose && other.position == position && other.rotation == rotation

    override fun hashCode(): Int = 31 * position.hashCode() + rotation.hashCode()

    override fun toString(): String = "Pose($position, ${Angles.toDegrees(rotation)}°)"
}

/** A simple closed polygon with vertices in order. */
public class Polygon(public val vertices: List<Vec2>) {
    init {
        require(vertices.size >= 3) { "A polygon needs at least three vertices" }
    }

    public operator fun contains(p: Vec2): Boolean {
        var inside = false
        var j = vertices.lastIndex
        for (i in vertices.indices) {
            val a = vertices[i]
            val b = vertices[j]
            if ((a.y > p.y) != (b.y > p.y) &&
                p.x < (b.x - a.x) * (p.y - a.y) / (b.y - a.y) + a.x
            ) {
                inside = !inside
            }
            j = i
        }
        return inside
    }

    /** Zero inside; otherwise the distance to the nearest edge. */
    public fun distanceTo(p: Vec2): Double =
        if (p in this) 0.0
        else vertices.indices.minOf { i -> distanceToSegment(p, vertices[i], vertices[(i + 1) % vertices.size]) }

    public companion object {
        public fun rectangle(minX: Double, maxX: Double, halfHeight: Double): Polygon = Polygon(
            listOf(
                Vec2(minX, -halfHeight), Vec2(maxX, -halfHeight),
                Vec2(maxX, halfHeight), Vec2(minX, halfHeight),
            ),
        )
    }
}

internal fun distanceToSegment(p: Vec2, a: Vec2, b: Vec2): Double {
    val ab = b - a
    val lengthSquared = ab dot ab
    if (abs(lengthSquared) == 0.0) return p.distanceTo(a)
    val t = (((p - a) dot ab) / lengthSquared).coerceIn(0.0, 1.0)
    return p.distanceTo(a + ab * t)
}
