package com.spectralis.optics

/** Exact by definition of the metre, in m/s. */
public const val SPEED_OF_LIGHT: Double = 299_792_458.0

/** Light of a single frequency, identified by its wavelength in vacuum (metres). */
@JvmInline
public value class Wavelength(public val metres: Double) {
    init {
        require(metres.isFinite() && metres > 0.0) { "Wavelength must be positive" }
    }

    public val nanometres: Double get() = metres * 1e9

    /** Hertz. Unlike wavelength, this does not change when light enters another stationary medium. */
    public val frequency: Double get() = SPEED_OF_LIGHT / metres

    public companion object {
        public fun ofNanometres(nm: Double): Wavelength = Wavelength(nm * 1e-9)
    }
}
