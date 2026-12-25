package com.photonlab.optics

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
}

/** Emits one collimated monochromatic beam from the origin along +x. [power] is in watts. */
public data class LaserSource(
    override val id: String,
    override val pose: Pose,
    val wavelength: Wavelength = Wavelength.ofNanometres(589.0),
    val power: Double = 1e-3,
) : OpticalComponent {
    init {
        require(power.isFinite() && power >= 0.0) { "Power must not be negative" }
    }

    override val housing: Polygon get() = HOUSING

    override fun withPose(pose: Pose): LaserSource = copy(pose = pose)

    private companion object {
        val HOUSING = Polygon.rectangle(minX = -0.090, maxX = 0.0, halfHeight = 0.016)
    }
}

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

private fun requireSize(metres: Double) =
    require(metres.isFinite() && metres > 0.0) { "Size must be positive" }
