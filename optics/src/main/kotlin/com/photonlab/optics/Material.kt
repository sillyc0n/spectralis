package com.photonlab.optics

/**
 * What a transparent part is made of. Indices are for yellow light (589 nm) at about 20 °C, relative to
 * vacuum. Real indices vary with wavelength; until dispersion is added, every colour gets this one.
 */
public enum class Material(private val index: Double) {
    Water(1.333),
    Acrylic(1.491),

    /** Borosilicate crown, the most common optical glass (N-BK7). */
    Glass(1.5167),
    Diamond(2.417),
    ;

    @Suppress("UNUSED_PARAMETER") // The signature dispersion needs, so callers won't have to change.
    public fun refractiveIndex(wavelength: Wavelength): Double = index

    /** Phase velocity in m/s. */
    public fun speedOfLight(wavelength: Wavelength): Double = SPEED_OF_LIGHT / refractiveIndex(wavelength)

    /** Metres. Shorter than in vacuum, because the frequency is the same and the light is slower. */
    public fun wavelengthInside(wavelength: Wavelength): Double = wavelength.metres / refractiveIndex(wavelength)
}

/** The index of the air around the bench. Really about 1.0003; the difference is too small to see here. */
public const val AIR_INDEX: Double = 1.0
