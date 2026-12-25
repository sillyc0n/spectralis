# Physics model

Changing anything here is a breaking change: record it in [DECISIONS.md](DECISIONS.md).

## Conventions

- **Bench frame:** 2D, right-handed, origin at the bench centre, x right, y up.
- **Units:** SI in 64-bit floats: metres, radians, watts, hertz. Millimetres, nanometres and degrees are for display.
- **Angles:** counter-clockwise from +x, stored in [0, 2π).
- **Local frame:** the origin is a component's optical reference point; +x is the way it faces
  (emission direction for a source, outward normal for a surface).
- **Wavelength** always means the vacuum wavelength λ₀. Frequency ν = c / λ₀ is unchanged at a stationary boundary.

## In the code now

- Rigid transforms, housings, component parameters and validation.
- ν = c / λ₀, with c = 299 792 458 m/s exactly.
- Straight-line propagation and reflection, **r** = **d** − 2(**d**·**n**)**n**.
- Power: a mirror passes on P·R and absorbs P·(1 − R). Beams from different lasers add as power; there is no interference.
- Only a mirror's front reflects. Its back and edges, and every housing, absorb.

## To be implemented

| Law | Form | Milestone |
|---|---|---|
| Snell | n₁ sin θ₁ = n₂ sin θ₂, in vector form | 4 |
| Total internal reflection | n₁ > n₂ and sin θ₁ > n₂ / n₁ | 4 |
| Fresnel, unpolarised | R = (Rₛ + Rₚ) / 2, T = 1 − R | 4 |
| Phase velocity, wavelength in medium | v = c / n, λ = λ₀ / n | 4 |
| Absorption (Beer–Lambert) | P = P₀ e^(−αs) | 4 |
| Sellmeier dispersion | n² = 1 + Σ Bᵢλ₀² / (λ₀² − Cᵢ) | 5 |

## Idealisations

The app must label these wherever they matter to a lesson.

- A laser is one perfectly collimated, monochromatic ray: no width and no divergence.
- A default mirror reflects all light at every wavelength and angle.
- An obstacle absorbs everything.
- Treating each beam as unpolarised is only an approximation after an oblique reflection, which
  partly polarises real light. Lifting this needs polarisation state on each ray.
- Rays spreading in a plane thin out as 1/r. The real inverse-square law is three-dimensional, so
  lessons on distance and intensity need an explicit 3D formula, not ray counting.
