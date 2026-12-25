package com.spectralis.optics

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Something mounted on the bench. Components are immutable data describing geometry and material;
 * they never decide where light goes. Only the ray tracer applies physics.
 *
 * Local frame: the origin is the optical reference point and +x is the direction the
 * component faces (emission direction for sources, outward normal for surfaces).
 */
public sealed interface OpticalComponent {
    public val id: String
    public val pose: Pose

    /** Physical housing in the local frame. Used for selection and drawing. */
    public val housing: Polygon

    public fun withPose(pose: Pose): OpticalComponent

    /** Whether [local] lies inside the part. Exact, where [housing] may stand in for a curve. */
    public fun covers(local: Vec2): Boolean = local in housing
}

/** Light leaves along each of [rays], which share [emission] equally. */
public sealed interface LightSource : OpticalComponent {
    /** All the light of the source. */
    public val emission: List<Emission>

    /** In the local frame. Most sources send one beam from the origin along +x. */
    public val rays: List<SourceRay> get() = ONE_BEAM
}

/** Where a ray starts, and its angle from +x in radians. */
public data class SourceRay(val start: Vec2, val angle: Double)

private val ONE_BEAM = listOf(SourceRay(Vec2.Zero, 0.0))

/** Light of one wavelength; [power] is in watts. */
public data class Emission(val wavelength: Wavelength, val power: Double)

/** Emits one collimated monochromatic beam from the origin along +x. [power] is in watts. */
public data class LaserSource(
    override val id: String,
    override val pose: Pose,
    val wavelength: Wavelength = Wavelength.ofNanometres(589.0),
    val power: Double = 1e-3,
) : LightSource {
    init {
        require(power.isFinite() && power >= 0.0) { "Power must not be negative" }
    }

    override val emission: List<Emission> get() = listOf(Emission(wavelength, power))

    override val housing: Polygon get() = SOURCE_HOUSING

    override fun withPose(pose: Pose): LaserSource = copy(pose = pose)
}

/**
 * White light with equal power at every visible wavelength, as a collimated beam of [power] watts.
 * The continuous spectrum is represented by [SAMPLES] evenly spaced wavelengths.
 */
public data class WhiteLamp(
    override val id: String,
    override val pose: Pose,
    val power: Double = 1e-3,
) : LightSource {
    init {
        require(power.isFinite() && power >= 0.0) { "Power must not be negative" }
    }

    override val emission: List<Emission>
        get() = WAVELENGTHS.map { Emission(it, power / SAMPLES) }

    override val housing: Polygon get() = SOURCE_HOUSING

    override fun withPose(pose: Pose): WhiteLamp = copy(pose = pose)

    public companion object {
        public const val SAMPLES: Int = 31

        /** From 400 to 700 nm. */
        public val WAVELENGTHS: List<Wavelength> = List(SAMPLES) { Wavelength.ofNanometres(400.0 + 10.0 * it) }
    }
}

/** [count] parallel rays of one wavelength, spread evenly over [width], such as light from something far away. */
public data class RayBox(
    override val id: String,
    override val pose: Pose,
    val wavelength: Wavelength = Wavelength.ofNanometres(589.0),
    val power: Double = 1e-3,
    val count: Int = 5,
    val width: Double = 0.050,
) : LightSource {
    init {
        require(power.isFinite() && power >= 0.0) { "Power must not be negative" }
        require(count in 2..MAX_RAYS) { "A ray box needs 2 to $MAX_RAYS rays" }
        requireSize(width)
    }

    override val emission: List<Emission> get() = listOf(Emission(wavelength, power))
    override val rays: List<SourceRay>
        get() = List(count) { SourceRay(Vec2(0.0, width * (it.toDouble() / (count - 1) - 0.5)), 0.0) }

    override val housing: Polygon get() = Polygon.rectangle(minX = -DEPTH, maxX = 0.0, halfHeight = width / 2 + 0.008)

    override fun withPose(pose: Pose): RayBox = copy(pose = pose)

    public companion object {
        public const val MAX_RAYS: Int = 15
        public const val DEPTH: Double = 0.040
    }
}

/** One glowing point. Of the light it sends everywhere, [count] rays are followed, spread evenly over [spread] radians. */
public data class PointLamp(
    override val id: String,
    override val pose: Pose,
    val wavelength: Wavelength = Wavelength.ofNanometres(589.0),
    val power: Double = 1e-3,
    val count: Int = 7,
    val spread: Double = Angles.toRadians(20.0),
) : LightSource {
    init {
        require(power.isFinite() && power >= 0.0) { "Power must not be negative" }
        require(count in 2..RayBox.MAX_RAYS) { "A point lamp needs 2 to ${RayBox.MAX_RAYS} rays" }
        require(spread > 0.0 && spread < Math.PI) { "The spread must be between 0 and 180°" }
    }

    override val emission: List<Emission> get() = listOf(Emission(wavelength, power))
    override val rays: List<SourceRay>
        get() = List(count) { SourceRay(Vec2.Zero, spread * (it.toDouble() / (count - 1) - 0.5)) }

    override val housing: Polygon get() = Polygon.rectangle(minX = -DEPTH, maxX = 0.0, halfHeight = 0.010)

    override fun withPose(pose: Pose): PointLamp = copy(pose = pose)

    public companion object {
        public const val DEPTH: Double = 0.026
    }
}

private val SOURCE_HOUSING = Polygon.rectangle(minX = -0.090, maxX = 0.0, halfHeight = 0.016)

/**
 * A flat front-surface mirror. The reflecting face is the segment x = 0, |y| ≤ length / 2.
 * [reflectance] is the fraction of incident power reflected; 1 is an ideal mirror.
 */
public data class PlaneMirror(
    override val id: String,
    override val pose: Pose,
    val length: Double = 0.075,
    val reflectance: Double = 1.0,
) : OpticalComponent {
    init {
        requireSize(length)
        require(reflectance in 0.0..1.0) { "Reflectance must be between 0 and 1" }
    }

    override val housing: Polygon get() = Polygon.rectangle(-THICKNESS, 0.0, length / 2)

    override fun withPose(pose: Pose): PlaneMirror = copy(pose = pose)

    public companion object {
        public const val THICKNESS: Double = 0.008
    }
}

/** Measures the power crossing its aperture, the segment x = 0, |y| ≤ aperture / 2. */
public data class Receiver(
    override val id: String,
    override val pose: Pose,
    val aperture: Double = 0.025,
) : OpticalComponent {
    init {
        requireSize(aperture)
    }

    override val housing: Polygon get() = Polygon.rectangle(-DEPTH, 0.0, aperture / 2 + RIM)

    override fun withPose(pose: Pose): Receiver = copy(pose = pose)

    public companion object {
        public const val DEPTH: Double = 0.030
        public const val RIM: Double = 0.006
    }
}

/** An opaque block centred on the origin that absorbs all light reaching it. */
public data class Obstacle(
    override val id: String,
    override val pose: Pose,
    val width: Double = 0.050,
    val height: Double = 0.050,
) : OpticalComponent {
    init {
        requireSize(width)
        requireSize(height)
    }

    override val housing: Polygon get() = Polygon.rectangle(-width / 2, width / 2, height / 2)

    override fun withPose(pose: Pose): Obstacle = copy(pose = pose)
}

/** A part that light can pass through. It absorbs nothing; light bends and partly reflects at its faces. */
public sealed interface TransparentComponent : OpticalComponent {
    public val material: Material

    public fun withMaterial(material: Material): TransparentComponent
}

/** A rectangular block centred on the origin, [width] along the way it faces and [height] across. */
public data class GlassBlock(
    override val id: String,
    override val pose: Pose,
    override val material: Material = Material.Glass,
    val width: Double = 0.060,
    val height: Double = 0.100,
) : TransparentComponent {
    init {
        requireSize(width)
        requireSize(height)
    }

    override val housing: Polygon get() = Polygon.rectangle(-width / 2, width / 2, height / 2)

    override fun withPose(pose: Pose): GlassBlock = copy(pose = pose)

    override fun withMaterial(material: Material): GlassBlock = copy(material = material)
}

/**
 * A triangular prism with two equal sides of length [side] meeting at [apexAngle] (radians).
 * The apex points along +x and the origin is the centroid.
 */
public data class Prism(
    override val id: String,
    override val pose: Pose,
    override val material: Material = Material.Glass,
    val side: Double = 0.080,
    val apexAngle: Double = Angles.toRadians(60.0),
) : TransparentComponent {
    init {
        requireSize(side)
        require(apexAngle > 0.0 && apexAngle < Math.PI) { "Apex angle must be between 0 and 180°" }
    }

    override val housing: Polygon
        get() {
            val height = side * cos(apexAngle / 2)
            val halfBase = side * sin(apexAngle / 2)
            return Polygon(listOf(Vec2(-height / 3, -halfBase), Vec2(2 * height / 3, 0.0), Vec2(-height / 3, halfBase)))
        }

    override fun withPose(pose: Pose): Prism = copy(pose = pose)

    override fun withMaterial(material: Material): Prism = copy(material = material)
}

/**
 * A lens with two equal faces, each part of a circle of [radius] metres, centred on the origin and facing along x.
 * A positive radius bulges and gathers light; a negative one is hollow and spreads it. [height] is measured across.
 */
public data class Lens(
    override val id: String,
    override val pose: Pose,
    override val material: Material = Material.Glass,
    val radius: Double = 0.150,
    val height: Double = 0.080,
) : TransparentComponent {
    init {
        requireSize(height)
        require(radius.isFinite() && abs(radius) > height / 2) { "The faces must curve less than a half circle" }
    }

    /** How deep each face is curved. */
    internal val sag: Double get() = abs(radius) - sqrt(radius * radius - height * height / 4)

    /** Along the axis, from face to face. */
    public val thickness: Double get() = if (radius > 0) THINNEST + 2 * sag else THINNEST

    /** Half the thickness at the rim. */
    internal val halfRim: Double get() = if (radius > 0) THINNEST / 2 else THINNEST / 2 + sag

    /** The middle of the circle that the right face is part of; the left one mirrors it. */
    internal val centreX: Double get() = thickness / 2 - radius

    override val housing: Polygon
        get() {
            val half = height / 2
            val right = (0..FACETS).map { i ->
                val y = -half + height * i / FACETS
                Vec2(faceX(y), y)
            }
            return Polygon(right + right.asReversed().map { Vec2(-it.x, it.y) })
        }

    private fun faceX(y: Double): Double =
        sqrt((radius * radius - y * y).coerceAtLeast(0.0)).let { if (radius > 0) centreX + it else centreX - it }

    override fun covers(local: Vec2): Boolean = abs(local.y) <= height / 2 && abs(local.x) < faceX(local.y)

    /**
     * From the middle of the lens to where parallel light close to the axis meets; negative if it only seems to come
     * from there. The lensmaker's equation for a thick lens. For drawing and tests: rays are traced without it.
     */
    public fun focus(wavelength: Wavelength): Double {
        val n = material.refractiveIndex(wavelength)
        val t = thickness
        val power = (n - 1) * (2 / radius - (n - 1) * t / (n * radius * radius))
        return (1 - (n - 1) * t / (n * radius)) / power + t / 2
    }

    override fun withPose(pose: Pose): Lens = copy(pose = pose)

    override fun withMaterial(material: Material): Lens = copy(material = material)

    public companion object {
        /** Glass at the thinnest place, in metres. */
        public const val THINNEST: Double = 0.004
        private const val FACETS = 24
    }
}

private fun requireSize(metres: Double) =
    require(metres.isFinite() && metres > 0.0) { "Size must be positive" }
