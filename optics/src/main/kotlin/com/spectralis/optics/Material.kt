package com.spectralis.optics

import kotlin.math.sqrt

/**
 * What a transparent part is made of.
 *
 * The index comes from the Sellmeier equation, n² = 1 + Σ Bᵢλ² / (λ² − Cᵢ), with λ in micrometres and
 * published coefficients (listed with their sources in docs/PHYSICS_MODEL.md) for about 20 °C.
 */
public enum class Material(private vararg val terms: Term) {
    Water(
        Term(5.684027565e-1, 5.101829712e-3), Term(1.726177391e-1, 1.821153936e-2),
        Term(2.086189578e-2, 2.620722293e-2), Term(1.130748688e-1, 1.069792721e1),
    ),

    /** PMMA. */
    Acrylic(Term(0.99654, 0.00787), Term(0.18964, 0.02191), Term(0.00411, 3.85727)),

    /** Borosilicate crown, the most common optical glass (N-BK7). */
    Glass(
        Term(1.03961212, 0.00600069867), Term(0.231792344, 0.0200179144), Term(1.01046945, 103.560653),
    ),

    /** Dense flint (N-SF11), which spreads colours strongly. */
    Flint(
        Term(1.73759695, 0.013188707), Term(0.313747346, 0.0623068142), Term(1.89878101, 155.23629),
    ),
    Diamond(Term(0.3306, 0.1750 * 0.1750), Term(4.3356, 0.1060 * 0.1060)),
    ;

    /** The formulas are only valid near visible light; beyond 380–780 nm the nearest valid index is used. */
    public fun refractiveIndex(wavelength: Wavelength): Double {
        val micrometres = (wavelength.metres * 1e6).coerceIn(0.38, 0.78)
        val squared = micrometres * micrometres
        return sqrt(1 + terms.sumOf { it.strength * squared / (squared - it.resonance) })
    }

    /** Phase velocity in m/s. */
    public fun speedOfLight(wavelength: Wavelength): Double = SPEED_OF_LIGHT / refractiveIndex(wavelength)

    /** Metres. Shorter than in vacuum, because the frequency is the same and the light is slower. */
    public fun wavelengthInside(wavelength: Wavelength): Double = wavelength.metres / refractiveIndex(wavelength)

    /** [resonance] is in µm². */
    private class Term(val strength: Double, val resonance: Double)
}

/** The index of the air around the bench. Really about 1.0003; the difference is too small to see here. */
public const val AIR_INDEX: Double = 1.0
