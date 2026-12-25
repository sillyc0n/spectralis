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
- Snell's law in vector form at every boundary between media, and total internal reflection where it has no solution.
- Fresnel reflectance for unpolarised light, R = (Rₛ + Rₚ) / 2 and T = 1 − R. Every boundary splits a ray in two.
- Phase velocity v = c / n and wavelength in a medium λ = λ₀ / n.
- Only a mirror's front reflects. Its back and edges, and every housing, absorb.

## To be implemented

| Law | Form | Milestone |
|---|---|---|
| Absorption (Beer–Lambert) | P = P₀ e^(−αs) | when a lesson needs it |
| Sellmeier dispersion | n² = 1 + Σ Bᵢλ₀² / (λ₀² − Cᵢ) | 5 |

## Idealisations

The app must label these wherever they matter to a lesson.

- A laser is one perfectly collimated, monochromatic ray: no width and no divergence.
- A default mirror reflects all light at every wavelength and angle.
- An obstacle absorbs everything.
- Transparent parts absorb nothing, and their index is the same for every colour until M5: water 1.333, acrylic
  1.491, borosilicate crown glass 1.5167, diamond 2.417 (589 nm, about 20 °C).
- Air has index 1 exactly. Its real value, about 1.0003, makes no visible difference here.
- Where transparent parts overlap, the one added last counts.
- Treating each beam as unpolarised is only an approximation after an oblique reflection, which
  partly polarises real light. Lifting this needs polarisation state on each ray.
- Rays spreading in a plane thin out as 1/r. The real inverse-square law is three-dimensional, so
  lessons on distance and intensity need an explicit 3D formula, not ray counting.
